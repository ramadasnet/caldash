package net.ramadas.caldash

import android.Manifest
import android.accounts.Account
import android.accounts.AccountManager
import android.app.AlarmManager
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.ContentUris
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.CalendarContract
import android.provider.Settings as AndroidSettings
import android.view.MotionEvent
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.launch
import net.ramadas.caldash.data.CalendarEvent
import net.ramadas.caldash.data.CalendarInfo
import net.ramadas.caldash.data.settings.ReminderSound
import net.ramadas.caldash.data.tasks.GoogleTasksAuth
import net.ramadas.caldash.data.tasks.OpenTasksSource
import net.ramadas.caldash.demo.DemoOptions
import net.ramadas.caldash.system.CallAutoAnswerService
import net.ramadas.caldash.system.PhoneAutoAnswerReceiver
import net.ramadas.caldash.ui.CaldashRoot
import net.ramadas.caldash.ui.DashboardViewModel
import net.ramadas.caldash.ui.components.Formats
import net.ramadas.caldash.ui.components.LocalFormats
import net.ramadas.caldash.ui.settings.SettingsActions
import net.ramadas.caldash.ui.settings.SettingsEnv
import net.ramadas.caldash.ui.theme.Caldash
import net.ramadas.caldash.ui.theme.CaldashBackground
import net.ramadas.caldash.ui.theme.CaldashTheme
import java.time.Duration
import java.time.Instant
import kotlin.random.Random

class MainActivity : ComponentActivity() {
    private val vm: DashboardViewModel by viewModels()
    private val container get() = (application as CaldashApp).container
    private val env = mutableStateOf<SettingsEnv?>(null)
    private var lastTouch = 0L

    private val calendarPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { refreshEnv() }
    private val multiPermission = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { refreshEnv() }
    private var pendingGoogleAccount: String? = null
    private val googleConsent = registerForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        handleGoogleResult(container.googleAuth.handleConsentResult(result.data, pendingGoogleAccount))
    }
    private val googleAccountPicker = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val name = result.data?.getStringExtra(AccountManager.KEY_ACCOUNT_NAME) ?: return@registerForActivityResult
        pendingGoogleAccount = name
        lifecycleScope.launch { handleGoogleResult(container.googleAuth.authorize(name)) }
    }
    private var pendingSync: CalendarInfo? = null
    private val writeCalendarPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val cal = pendingSync
        pendingSync = null
        if (granted && cal != null) startCalendarSync(cal)
    }
    private val deviceAdmin = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { refreshEnv() }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        // Before the view model first reads settings and data (refreshEnv creates it).
        val demo = if (BuildConfig.DEBUG) DemoOptions.fromIntent(intent) else null
        demo?.let(container::startDemo)
        refreshEnv()
        // The view model may have picked the saved default view before the demo settings arrived.
        demo?.let { vm.selectView(it.view) }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            // As a dashboard / home screen, back at the root should never close the app.
            override fun handleOnBackPressed() = Unit
        })

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    container.coordinator.keepScreenOn.collect { on ->
                        if (on) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                        else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    }
                }
                launch { container.settings.collect { s -> s?.let { applyFullScreen(it.fullScreen) } } }
            }
        }

        if (!container.calendarRepository.hasPermission() && savedInstanceState == null) {
            calendarPermission.launch(Manifest.permission.READ_CALENDAR)
        }

        setContent {
            val settings by vm.settings.collectAsStateWithLifecycle()
            val s = settings ?: return@setContent
            val config = LocalConfiguration.current
            val formats = remember(config) { Formats(this) }
            CaldashTheme(s.themeMode, s.themeStyle, s.animationsEnabled) {
                CompositionLocalProvider(LocalFormats provides formats) {
                    CaldashBackground {
                        val e = env.value
                        if (e != null) CaldashRoot(vm, s, e, actions, ::editEvent)
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        container.coordinator.activityVisible = true
        container.coordinator.onInteraction()
        container.billing.connect()
        refreshEnv()
    }

    override fun onPause() {
        container.coordinator.activityVisible = false
        super.onPause()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) container.settings.value?.let { applyFullScreen(it.fullScreen) }
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        val t = System.currentTimeMillis()
        if (t - lastTouch > 5_000) {
            lastTouch = t
            container.coordinator.onInteraction()
        }
        return super.dispatchTouchEvent(ev)
    }

    private fun applyFullScreen(full: Boolean) {
        WindowCompat.getInsetsController(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            if (full) hide(WindowInsetsCompat.Type.systemBars()) else show(WindowInsetsCompat.Type.systemBars())
        }
    }

    private fun granted(p: String) = ContextCompat.checkSelfPermission(this, p) == PackageManager.PERMISSION_GRANTED

    private fun refreshEnv() {
        env.value = SettingsEnv(
            calendarPermission = granted(Manifest.permission.READ_CALENDAR),
            locationPermission = granted(Manifest.permission.ACCESS_COARSE_LOCATION),
            notificationPermission = Build.VERSION.SDK_INT < 33 || granted(Manifest.permission.POST_NOTIFICATIONS),
            callNotificationAccess = CallAutoAnswerService.hasAccess(this),
            canMakePhoneCalls = packageManager.hasSystemFeature(PackageManager.FEATURE_TELEPHONY),
            phoneCallPermissions = PhoneAutoAnswerReceiver.hasPermissions(this),
            screenOffAllowed = container.screenWaker.canTurnOff(),
            homeEnabled = container.launcher.isHomeAliasEnabled(),
            isDefaultHome = container.launcher.isDefaultHome(),
            exactAlarms = getSystemService(AlarmManager::class.java).canScheduleExactAlarms(),
            weatherConfigured = container.weatherRepository.isConfigured(),
            price = container.billing.price.value,
        )
        vm.onPermissionsChanged()
    }

    private fun editEvent(e: CalendarEvent) {
        val uri = ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, e.eventId)
        val extras = { i: Intent ->
            i.putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, e.start.toEpochMilli())
                .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, e.end.toEpochMilli())
        }
        val attempts = listOf(extras(Intent(Intent.ACTION_EDIT, uri)), extras(Intent(Intent.ACTION_VIEW, uri)))
        for (intent in attempts) {
            try {
                startActivity(intent)
                vm.openEvent(null)
                return
            } catch (_: ActivityNotFoundException) {
            }
        }
        Toast.makeText(this, R.string.no_calendar_app, Toast.LENGTH_LONG).show()
    }

    private fun startCalendarSync(cal: CalendarInfo) {
        lifecycleScope.launch {
            val ok = container.calendarRepository.enableSync(cal)
            val msg = if (ok) R.string.calendar_sync_started else R.string.calendar_sync_failed
            Toast.makeText(this@MainActivity, getString(msg, cal.name), Toast.LENGTH_LONG).show()
        }
    }

    private fun handleGoogleResult(result: GoogleTasksAuth.Result) {
        when (result) {
            is GoogleTasksAuth.Result.Token -> vm.connectGoogleAccount(result.email.orEmpty())
            is GoogleTasksAuth.Result.NeedsUserConsent ->
                googleConsent.launch(IntentSenderRequest.Builder(result.pendingIntent.intentSender).build())
            is GoogleTasksAuth.Result.Failed ->
                Toast.makeText(this, getString(R.string.google_connect_failed, result.error.localizedMessage ?: ""), Toast.LENGTH_LONG).show()
        }
    }

    private val actions = object : SettingsActions {
        override fun requestCalendarPermission() {
            if (shouldShowRequestPermissionRationale(Manifest.permission.READ_CALENDAR) || !granted(Manifest.permission.READ_CALENDAR)) {
                calendarPermission.launch(Manifest.permission.READ_CALENDAR)
            }
        }

        override fun syncCalendar(calendar: CalendarInfo) {
            if (container.calendarRepository.hasWritePermission()) {
                startCalendarSync(calendar)
            } else {
                pendingSync = calendar
                writeCalendarPermission.launch(Manifest.permission.WRITE_CALENDAR)
            }
        }

        override fun requestTasksPermission() = multiPermission.launch(OpenTasksSource.PERMISSIONS)

        override fun requestLocationPermission() = multiPermission.launch(arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION))

        override fun requestNotificationPermission() {
            if (Build.VERSION.SDK_INT >= 33) multiPermission.launch(arrayOf(Manifest.permission.POST_NOTIFICATIONS))
        }

        override fun openCallNotificationSettings() {
            val listener = ComponentName(this@MainActivity, CallAutoAnswerService::class.java)
            val attempts = listOf(
                Intent(AndroidSettings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
                    .putExtra(AndroidSettings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, listener.flattenToString()),
                Intent(AndroidSettings.ACTION_NOTIFICATION_LISTENER_SETTINGS),
            )
            if (attempts.none { runCatching { startActivity(it) }.isSuccess }) {
                Toast.makeText(this@MainActivity, R.string.call_notification_settings_unavailable, Toast.LENGTH_LONG).show()
            }
        }

        override fun requestPhoneCallPermissions() {
            val permissions = PhoneAutoAnswerReceiver.permissions
            val missing = permissions.filterNot(::granted)
            val prefs = getSharedPreferences(PERMISSION_PREFS, MODE_PRIVATE)
            // After repeated denials Android stops showing the prompt (no rationale either), so send people to
            // the app's settings page instead of launching a request that returns without any visible response.
            if (missing.isNotEmpty() && prefs.getBoolean(PHONE_PERMISSIONS_REQUESTED, false) &&
                missing.none(::shouldShowRequestPermissionRationale)
            ) {
                runCatching {
                    startActivity(Intent(AndroidSettings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))
                }
                Toast.makeText(this@MainActivity, R.string.call_phone_permission_settings, Toast.LENGTH_LONG).show()
                return
            }
            prefs.edit { putBoolean(PHONE_PERMISSIONS_REQUESTED, true) }
            multiPermission.launch(permissions)
        }

        override fun connectGoogleTasks() {
            val current = container.settings.value?.googleTasksAccount?.takeIf { it.isNotBlank() }
            val intent = AccountManager.newChooseAccountIntent(
                current?.let { Account(it, GoogleTasksAuth.ACCOUNT_TYPE) }, null,
                arrayOf(GoogleTasksAuth.ACCOUNT_TYPE), null, null, null, null,
            )
            googleAccountPicker.launch(intent)
        }

        override fun disconnectGoogleTasks() = vm.disconnectGoogleAccount()

        override fun setScreenOffAllowed(allowed: Boolean) {
            if (allowed) deviceAdmin.launch(container.screenWaker.adminRequestIntent())
            else container.screenWaker.removeAdmin().also { refreshEnv() }
        }

        override fun setHomeApp(enabled: Boolean) {
            container.launcher.setHomeAliasEnabled(enabled)
            refreshEnv()
            if (enabled) openHomeSettings()
        }

        override fun openHomeSettings() {
            runCatching { startActivity(container.launcher.homeSettingsIntent()) }
        }

        override fun openExactAlarmSettings() {
            runCatching {
                startActivity(Intent(AndroidSettings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, android.net.Uri.parse("package:$packageName")))
            }
        }

        override fun previewSound(sound: ReminderSound) = container.sounds.play(sound)

        override fun testReminder() {
            vm.openSettings(false)
            val start = Instant.now().plus(Duration.ofMinutes(5)).plusSeconds(30)
            container.coordinator.previewReminder(
                CalendarEvent(
                    key = "preview-${Random.nextInt()}", eventId = -1, calendarId = -1,
                    calendarName = getString(R.string.app_name), title = getString(R.string.sample_event_title),
                    start = start, end = start.plus(Duration.ofHours(1)), allDay = false,
                    startDate = java.time.LocalDate.now(), endDate = java.time.LocalDate.now(),
                    location = null, description = null, organizer = null, color = 0xFFE76F51.toInt(),
                ),
            )
        }

        override fun buyPro() {
            if (!container.billing.launchPurchase(this@MainActivity)) {
                Toast.makeText(this@MainActivity, R.string.buy_pro_unavailable, Toast.LENGTH_LONG).show()
            }
        }
    }

    private companion object {
        const val PERMISSION_PREFS = "permissions"
        const val PHONE_PERMISSIONS_REQUESTED = "phone_permissions_requested"
    }
}
