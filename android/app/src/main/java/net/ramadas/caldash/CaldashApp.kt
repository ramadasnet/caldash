package net.ramadas.caldash

import android.app.Application
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.serialization.json.Json
import net.ramadas.caldash.billing.BillingManager
import net.ramadas.caldash.billing.Entitlement
import net.ramadas.caldash.data.calendar.CalendarRepository
import net.ramadas.caldash.data.settings.Settings
import net.ramadas.caldash.data.settings.SettingsRepository
import net.ramadas.caldash.data.tasks.GoogleTasksAuth
import net.ramadas.caldash.data.tasks.GoogleTasksSource
import net.ramadas.caldash.data.tasks.OpenTasksSource
import net.ramadas.caldash.data.tasks.TasksRepository
import net.ramadas.caldash.data.weather.WeatherRepository
import net.ramadas.caldash.demo.DemoAgenda
import net.ramadas.caldash.demo.DemoOptions
import net.ramadas.caldash.system.AlarmScheduler
import net.ramadas.caldash.system.DashboardCoordinator
import net.ramadas.caldash.system.LauncherManager
import net.ramadas.caldash.system.ScreenWaker
import net.ramadas.caldash.system.SoundPlayer
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ProcessLifecycleOwner
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import okhttp3.OkHttpClient
import java.time.Instant
import java.util.concurrent.TimeUnit

class CaldashApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        container.coordinator.start()
    }
}

class AppContainer(app: Application) {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val http = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .callTimeout(30, TimeUnit.SECONDS)
        .build()
    private val json = Json { ignoreUnknownKeys = true; explicitNulls = false }

    val settingsRepository = SettingsRepository(app)
    val calendarRepository = CalendarRepository(app)
    val googleAuth = GoogleTasksAuth(app)
    val tasksRepository = TasksRepository(app, googleAuth, GoogleTasksSource(http, json), OpenTasksSource(app))
    val weatherRepository = WeatherRepository(app, http)

    /**
     * True while Caldash is on screen. The activity stops when the screen turns off, so for this
     * always-in-front dashboard it doubles as "the screen is on". Used to pause network refreshes.
     */
    val visible: StateFlow<Boolean> = ProcessLifecycleOwner.get().lifecycle.currentStateFlow
        .map { it.isAtLeast(Lifecycle.State.STARTED) }
        .distinctUntilChanged()
        .stateIn(scope, SharingStarted.Eagerly, false)
    val launcher = LauncherManager(app)
    val screenWaker = ScreenWaker(app)
    val sounds = SoundPlayer(app)

    val settings: StateFlow<Settings?> = settingsRepository.settings.stateIn(scope, SharingStarted.Eagerly, null)

    /** Ticks at each wall-clock minute boundary. */
    val clock: StateFlow<Instant> = flow {
        while (true) {
            emit(Instant.now())
            delay(60_000 - System.currentTimeMillis() % 60_000 + 50)
        }
    }.stateIn(scope, SharingStarted.Eagerly, Instant.now())

    private val firstInstall: Instant = Instant.ofEpochMilli(
        app.packageManager.getPackageInfo(app.packageName, 0).firstInstallTime,
    )

    fun entitlementFor(settings: Settings?, now: Instant = Instant.now()): Entitlement {
        val purchased = settings?.proPurchased == true || (BuildConfig.DEBUG && settings?.debugForcePro == true)
        return Entitlement.of(purchased, firstInstall, now)
    }

    val entitlement: StateFlow<Entitlement> = combine(settings, clock, ::entitlementFor)
        .stateIn(scope, SharingStarted.Eagerly, Entitlement.of(false, firstInstall))

    val billing = BillingManager(app, scope) { owned ->
        settingsRepository.update { it.copy(proPurchased = owned) }
    }

    /**
     * Debug builds only: shows the [DemoAgenda] sample calendars, tasks and weather instead of the device's,
     * with settings kept in memory. Stays on until the process ends.
     */
    fun startDemo(options: DemoOptions) {
        if (!BuildConfig.DEBUG) return
        val demo = DemoAgenda(options)
        settingsRepository.startDemo(demo.settings)
        calendarRepository.startDemo(demo.calendars, demo.events)
        tasksRepository.startDemo(demo.tasksState)
        weatherRepository.startDemo(demo.weather)
    }

    val coordinator = DashboardCoordinator(
        context = app,
        scope = scope,
        settingsFlow = settings,
        entitlement = entitlement,
        clock = clock,
        calendars = calendarRepository,
        tasks = tasksRepository,
        alarms = AlarmScheduler(app),
        waker = screenWaker,
        sounds = sounds,
    )
}
