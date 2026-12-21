package net.ramadas.caldash.data.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

class SettingsRepository(context: Context) {
    private val store = context.applicationContext.dataStore

    /** Settings of the debug demo mode: shown instead of the saved ones, and changes stay in memory. */
    private val demo = MutableStateFlow<Settings?>(null)

    // Saved settings read after the demo started are dropped, so they can't replace the demo's.
    private val saved = store.data.filter { demo.value == null }.map { it.toSettings() }

    @OptIn(ExperimentalCoroutinesApi::class)
    val settings: Flow<Settings> = demo.flatMapLatest { it?.let(::flowOf) ?: saved }

    fun startDemo(settings: Settings) {
        demo.value = settings
    }

    suspend fun update(transform: (Settings) -> Settings) {
        if (demo.value != null) {
            demo.update { it?.let(transform) }
            return
        }
        store.edit { prefs ->
            val old = prefs.toSettings()
            prefs.write(old, transform(old))
        }
    }

    private fun Preferences.toSettings(): Settings {
        val d = Settings()
        return Settings(
            selectedCalendarIds = this[K.calendars]?.mapNotNull { it.toLongOrNull() }?.toSet() ?: d.selectedCalendarIds,
            calendarColors = this[K.calendarColors]?.mapNotNull { entry ->
                val (id, color) = entry.split('=').takeIf { it.size == 2 } ?: return@mapNotNull null
                val l = id.toLongOrNull() ?: return@mapNotNull null
                val c = color.toLongOrNull()?.toInt() ?: return@mapNotNull null
                l to c
            }?.toMap() ?: d.calendarColors,
            selectedTaskListIds = this[K.taskLists] ?: d.selectedTaskListIds,
            googleTasksAccount = this[K.googleAccount],
            allowEventEditing = this[K.allowEventEditing] ?: d.allowEventEditing,
            allowTaskCompletion = this[K.allowTaskCompletion] ?: d.allowTaskCompletion,
            screenMode = enumOr(this[K.screenMode], d.screenMode),
            allowAutomation = this[K.allowAutomation] ?: d.allowAutomation,
            remindersEnabled = this[K.remindersEnabled] ?: d.remindersEnabled,
            reminderMinutes = this[K.reminderMinutes]?.split(',')?.mapNotNull { it.trim().toIntOrNull() }
                ?.filter { it in 1..Settings.MAX_REMINDER_MINUTES }?.distinct()?.sortedDescending()?.take(Settings.MAX_REMINDERS)
                ?: d.reminderMinutes,
            reminderSoundEnabled = this[K.reminderSoundEnabled] ?: d.reminderSoundEnabled,
            reminderSound = enumOr(this[K.reminderSound], d.reminderSound),
            dndEnabled = this[K.dndEnabled] ?: d.dndEnabled,
            dndStartMinute = this[K.dndStart]?.takeIf { it in 0 until MINUTES_PER_DAY } ?: d.dndStartMinute,
            dndEndMinute = this[K.dndEnd]?.takeIf { it in 0 until MINUTES_PER_DAY } ?: d.dndEndMinute,
            calendarAlerts = this[K.calendarAlerts]?.mapNotNull(::decodeAlerts)?.toMap() ?: d.calendarAlerts,
            animationsEnabled = this[K.animations] ?: d.animationsEnabled,
            fullScreen = this[K.fullScreen] ?: d.fullScreen,
            autoHideControls = this[K.autoHideControls] ?: d.autoHideControls,
            selectedLauncherApps = this[K.launcherApps] ?: d.selectedLauncherApps,
            autoAnswerEnabled = this[K.autoAnswer] ?: d.autoAnswerEnabled,
            autoAnswerDelaySeconds = this[K.autoAnswerDelay]?.takeIf { it in Settings.AUTO_ANSWER_DELAYS } ?: d.autoAnswerDelaySeconds,
            autoAnswerCallers = this[K.autoAnswerCallers] ?: d.autoAnswerCallers,
            weatherEnabled = this[K.weather] ?: d.weatherEnabled,
            temperatureUnit = enumOr(this[K.tempUnit], d.temperatureUnit),
            defaultView = enumOr(this[K.defaultView], d.defaultView),
            themeMode = enumOr(this[K.theme], d.themeMode),
            themeStyle = enumOr(this[K.themeStyle], d.themeStyle),
            fontSize = enumOr(this[K.fontSize], d.fontSize),
            density = enumOr(this[K.density], d.density),
            clockPosition = enumOr(this[K.clockPosition], d.clockPosition),
            showTasksPanel = this[K.showTasks] ?: d.showTasksPanel,
            showCalendarLabels = this[K.calendarLabels] ?: d.showCalendarLabels,
            hiddenCalendars = this[K.hiddenCalendars] ?: d.hiddenCalendars,
            tasksOnCalendar = this[K.tasksOnCalendar] ?: d.tasksOnCalendar,
            taskHorizonDays = this[K.taskHorizon]?.coerceIn(1, 3650) ?: d.taskHorizonDays,
            autoDeleteCompleted = this[K.autoDelete] ?: d.autoDeleteCompleted,
            autoDeleteAfterDays = this[K.autoDeleteDays]?.coerceIn(1, 3650) ?: d.autoDeleteAfterDays,
            proPurchased = this[K.pro] ?: d.proPurchased,
            debugForcePro = this[K.debugPro] ?: d.debugForcePro,
        )
    }

    /** Persists only changed fields, so untouched settings keep following the app defaults. */
    private fun MutablePreferences.write(old: Settings, new: Settings) {
        fun <T, P : Any> put(key: Preferences.Key<P>, get: (Settings) -> T, encode: (T) -> P) {
            if (get(old) != get(new)) this[key] = encode(get(new))
        }
        put(K.calendars, Settings::selectedCalendarIds) { ids -> ids.map { it.toString() }.toSet() }
        put(K.calendarColors, Settings::calendarColors) { m -> m.map { (id, c) -> "$id=${c.toLong() and 0xFFFFFFFFL}" }.toSet() }
        put(K.taskLists, Settings::selectedTaskListIds) { it }
        if (old.googleTasksAccount != new.googleTasksAccount) {
            if (new.googleTasksAccount != null) this[K.googleAccount] = new.googleTasksAccount else remove(K.googleAccount)
        }
        put(K.allowEventEditing, Settings::allowEventEditing) { it }
        put(K.allowTaskCompletion, Settings::allowTaskCompletion) { it }
        put(K.screenMode, Settings::screenMode) { it.name }
        put(K.allowAutomation, Settings::allowAutomation) { it }
        put(K.remindersEnabled, Settings::remindersEnabled) { it }
        put(K.reminderMinutes, Settings::reminderMinutes) { it.joinToString(",") }
        put(K.reminderSoundEnabled, Settings::reminderSoundEnabled) { it }
        put(K.reminderSound, Settings::reminderSound) { it.name }
        put(K.dndEnabled, Settings::dndEnabled) { it }
        put(K.dndStart, Settings::dndStartMinute) { it }
        put(K.dndEnd, Settings::dndEndMinute) { it }
        put(K.calendarAlerts, Settings::calendarAlerts) { m -> m.map { (id, a) -> encodeAlerts(id, a) }.toSet() }
        put(K.animations, Settings::animationsEnabled) { it }
        put(K.fullScreen, Settings::fullScreen) { it }
        put(K.autoHideControls, Settings::autoHideControls) { it }
        put(K.launcherApps, Settings::selectedLauncherApps) { it }
        put(K.autoAnswer, Settings::autoAnswerEnabled) { it }
        put(K.autoAnswerDelay, Settings::autoAnswerDelaySeconds) { it }
        put(K.autoAnswerCallers, Settings::autoAnswerCallers) { it }
        put(K.weather, Settings::weatherEnabled) { it }
        put(K.tempUnit, Settings::temperatureUnit) { it.name }
        put(K.defaultView, Settings::defaultView) { it.name }
        put(K.theme, Settings::themeMode) { it.name }
        put(K.themeStyle, Settings::themeStyle) { it.name }
        put(K.fontSize, Settings::fontSize) { it.name }
        put(K.density, Settings::density) { it.name }
        put(K.clockPosition, Settings::clockPosition) { it.name }
        put(K.showTasks, Settings::showTasksPanel) { it }
        put(K.calendarLabels, Settings::showCalendarLabels) { it }
        put(K.hiddenCalendars, Settings::hiddenCalendars) { it }
        put(K.tasksOnCalendar, Settings::tasksOnCalendar) { it }
        put(K.taskHorizon, Settings::taskHorizonDays) { it }
        put(K.autoDelete, Settings::autoDeleteCompleted) { it }
        put(K.autoDeleteDays, Settings::autoDeleteAfterDays) { it }
        put(K.pro, Settings::proPurchased) { it }
        put(K.debugPro, Settings::debugForcePro) { it }
    }

    private companion object {
        const val MINUTES_PER_DAY = 24 * 60
    }

    /** `id=popup;soundEnabled;sound;dnd;start;end`, with empty fields for "follow the global setting". */
    private fun encodeAlerts(id: Long, a: CalendarAlerts): String {
        fun flag(b: Boolean?) = when (b) { null -> ""; true -> "1"; false -> "0" }
        return "$id=" + listOf(flag(a.popup), flag(a.soundEnabled), a.sound?.name.orEmpty(), flag(a.dnd), a.dndStartMinute, a.dndEndMinute).joinToString(";")
    }

    private fun decodeAlerts(entry: String): Pair<Long, CalendarAlerts>? {
        val (id, value) = entry.split('=').takeIf { it.size == 2 } ?: return null
        val f = value.split(';').takeIf { it.size == 6 } ?: return null
        fun flag(v: String) = when (v) { "1" -> true; "0" -> false; else -> null }
        fun minute(v: String, default: Int) = v.toIntOrNull()?.takeIf { it in 0 until MINUTES_PER_DAY } ?: default
        val d = CalendarAlerts()
        return (id.toLongOrNull() ?: return null) to CalendarAlerts(
            popup = flag(f[0]),
            soundEnabled = flag(f[1]),
            sound = f[2].takeIf { it.isNotEmpty() }?.let { runCatching { enumValueOf<ReminderSound>(it) }.getOrNull() },
            dnd = flag(f[3]),
            dndStartMinute = minute(f[4], d.dndStartMinute),
            dndEndMinute = minute(f[5], d.dndEndMinute),
        )
    }

    private inline fun <reified E : Enum<E>> enumOr(value: String?, default: E): E =
        value?.let { runCatching { enumValueOf<E>(it) }.getOrNull() } ?: default

    private object K {
        val calendars = stringSetPreferencesKey("calendars")
        val calendarColors = stringSetPreferencesKey("calendar_colors")
        val taskLists = stringSetPreferencesKey("task_lists")
        val googleAccount = stringPreferencesKey("google_account")
        val allowEventEditing = booleanPreferencesKey("allow_event_editing")
        val allowTaskCompletion = booleanPreferencesKey("allow_task_completion")
        val allowAutomation = booleanPreferencesKey("allow_automation")
        val screenMode = stringPreferencesKey("screen_mode")
        val remindersEnabled = booleanPreferencesKey("reminders_enabled")
        val reminderMinutes = stringPreferencesKey("reminder_minutes")
        val reminderSoundEnabled = booleanPreferencesKey("reminder_sound_enabled")
        val reminderSound = stringPreferencesKey("reminder_sound")
        val dndEnabled = booleanPreferencesKey("dnd_enabled")
        val dndStart = intPreferencesKey("dnd_start_minute")
        val dndEnd = intPreferencesKey("dnd_end_minute")
        val calendarAlerts = stringSetPreferencesKey("calendar_alerts")
        val animations = booleanPreferencesKey("animations")
        val fullScreen = booleanPreferencesKey("full_screen")
        val autoHideControls = booleanPreferencesKey("auto_hide_controls")
        val launcherApps = stringSetPreferencesKey("launcher_apps")
        val autoAnswer = booleanPreferencesKey("auto_answer")
        val autoAnswerDelay = intPreferencesKey("auto_answer_delay_seconds")
        val autoAnswerCallers = stringSetPreferencesKey("auto_answer_callers")
        val weather = booleanPreferencesKey("weather")
        val tempUnit = stringPreferencesKey("temp_unit")
        val defaultView = stringPreferencesKey("default_view")
        val theme = stringPreferencesKey("theme")
        val themeStyle = stringPreferencesKey("theme_style")
        val fontSize = stringPreferencesKey("font_size")
        val density = stringPreferencesKey("ui_density")
        val clockPosition = stringPreferencesKey("clock_position")
        val showTasks = booleanPreferencesKey("show_tasks")
        val calendarLabels = booleanPreferencesKey("show_calendar_labels")
        val hiddenCalendars = stringSetPreferencesKey("hidden_calendars")
        val tasksOnCalendar = booleanPreferencesKey("tasks_on_calendar")
        val taskHorizon = intPreferencesKey("task_horizon_days")
        val autoDelete = booleanPreferencesKey("auto_delete_completed")
        val autoDeleteDays = intPreferencesKey("auto_delete_after_days")
        val pro = booleanPreferencesKey("pro")
        val debugPro = booleanPreferencesKey("debug_pro")
    }
}
