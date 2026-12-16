package net.ramadas.caldash.data.settings

enum class DashboardView { CALDASH, MONTH, FIVE_DAYS, SCHEDULE, PER_CALENDAR }

enum class ScreenMode { ALWAYS_ON, SMART, BATTERY_SAVER }

enum class ThemeMode { SYSTEM, LIGHT, DARK }

enum class ThemeStyle { MATERIAL, GLASS, STARLIGHT, PAPER }

enum class TemperatureUnit { CELSIUS, FAHRENHEIT }

/** Text size of the dashboard content (calendar, tasks, clock, weather). Navigation keeps the standard size. */
enum class FontSize(val scale: Float) { SMALL(0.85f), DEFAULT(1f), LARGE(1.2f) }

/** Spacing of the dashboard: [spacing] multiplies paddings and gaps. Compact is the tight original layout. */
enum class LayoutDensity(val spacing: Float) { DEFAULT(1.5f), COMPACT(1f) }

/** Where the clock sits relative to the date. */
enum class ClockPosition { ABOVE_DATE, BEFORE_DATE }

enum class ReminderSound(val resName: String) {
    CHIME("sound_chime"), MARIMBA("sound_marimba"), BELL("sound_bell"), BUBBLE("sound_bubble"), HARP("sound_harp"),
    KALIMBA("sound_kalimba"), DOORBELL("sound_doorbell"), TWINKLE("sound_twinkle"), BOWL("sound_bowl"), PIZZICATO("sound_pizzicato"),
}

/**
 * Reminder overrides of one calendar. A null field follows the global setting.
 * - [soundEnabled] false mutes the calendar; true plays [sound] (or the global sound when it is null).
 * - [dnd] false ignores Do not disturb; true uses the calendar's own [dndStartMinute] to [dndEndMinute].
 */
data class CalendarAlerts(
    val popup: Boolean? = null,
    val soundEnabled: Boolean? = null,
    val sound: ReminderSound? = null,
    val dnd: Boolean? = null,
    val dndStartMinute: Int = Settings.DEFAULT_DND_START,
    val dndEndMinute: Int = Settings.DEFAULT_DND_END,
) {
    val isDefault: Boolean get() = popup == null && soundEnabled == null && dnd == null
}

data class Settings(
    val selectedCalendarIds: Set<Long> = emptySet(),
    val calendarColors: Map<Long, Int> = emptyMap(),
    val selectedTaskListIds: Set<String> = emptySet(),
    val googleTasksAccount: String? = null,
    val allowEventEditing: Boolean = false,
    val allowTaskCompletion: Boolean = false,
    val screenMode: ScreenMode = ScreenMode.SMART,
    /** Lets other apps send the Home, Away and task reminder broadcasts of [net.ramadas.caldash.system.IntegrationReceiver]. */
    val allowAutomation: Boolean = false,
    val remindersEnabled: Boolean = true,
    val reminderMinutes: List<Int> = DEFAULT_REMINDERS,
    val reminderSoundEnabled: Boolean = false,
    val reminderSound: ReminderSound = ReminderSound.CHIME,
    /** No reminder popups or sounds from [dndStartMinute] until [dndEndMinute] (minutes after local midnight). */
    val dndEnabled: Boolean = false,
    val dndStartMinute: Int = DEFAULT_DND_START,
    val dndEndMinute: Int = DEFAULT_DND_END,
    /** Per calendar overrides of the reminder popup, sound and Do not disturb. */
    val calendarAlerts: Map<Long, CalendarAlerts> = emptyMap(),
    val animationsEnabled: Boolean = true,
    val fullScreen: Boolean = true,
    /** Hide the header buttons (apps, view, settings) when idle; a touch on the dashboard shows them again. */
    val autoHideControls: Boolean = false,
    val selectedLauncherApps: Set<String> = emptySet(),
    val autoAnswerEnabled: Boolean = false,
    val autoAnswerDelaySeconds: Int = 3,
    val autoAnswerCallers: Set<String> = emptySet(),
    val weatherEnabled: Boolean = false,
    val temperatureUnit: TemperatureUnit = TemperatureUnit.CELSIUS,
    val defaultView: DashboardView = DashboardView.CALDASH,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val themeStyle: ThemeStyle = ThemeStyle.MATERIAL,
    val fontSize: FontSize = FontSize.DEFAULT,
    val density: LayoutDensity = LayoutDensity.DEFAULT,
    val clockPosition: ClockPosition = ClockPosition.ABOVE_DATE,
    val showTasksPanel: Boolean = true,
    val showCalendarLabels: Boolean = false,
    /** Calendars hidden by tapping their label. Keys are calendar ids, or task list ids for tasks on the calendar. */
    val hiddenCalendars: Set<String> = emptySet(),
    val tasksOnCalendar: Boolean = false,
    /** Tasks due more than this many days ahead are hidden. */
    val taskHorizonDays: Int = DEFAULT_TASK_HORIZON,
    /** Permanently delete completed tasks without a due date after [autoDeleteAfterDays]. */
    val autoDeleteCompleted: Boolean = false,
    val autoDeleteAfterDays: Int = DEFAULT_AUTO_DELETE_DAYS,
    val proPurchased: Boolean = false,
    val debugForcePro: Boolean = false,
) {
    fun alertsFor(calendarId: Long): CalendarAlerts = calendarAlerts[calendarId] ?: CalendarAlerts()

    /** Stores [alerts] for [calendarId], dropping it once nothing differs from the global settings. */
    fun withCalendarAlerts(calendarId: Long, alerts: CalendarAlerts): Settings =
        copy(calendarAlerts = if (alerts.isDefault) calendarAlerts - calendarId else calendarAlerts + (calendarId to alerts))

    fun popupFor(calendarId: Long): Boolean = calendarAlerts[calendarId]?.popup ?: remindersEnabled

    /** Whether any selected calendar gets reminder popups, globally or through its own override. */
    val anyPopups: Boolean get() = remindersEnabled || calendarAlerts.any { (id, a) -> a.popup == true && id in selectedCalendarIds }

    /** The sound for reminders of [calendarId], or null when they are silent. */
    fun soundFor(calendarId: Long): ReminderSound? {
        val o = calendarAlerts[calendarId]
        return if (o?.soundEnabled ?: reminderSoundEnabled) o?.sound ?: reminderSound else null
    }

    /** Adds a reminder [minutes] before events, unless it is out of range, already there, or the list is full. */
    fun withReminder(minutes: Int): Settings =
        if (minutes !in 1..MAX_REMINDER_MINUTES || minutes in reminderMinutes || reminderMinutes.size >= MAX_REMINDERS) this
        else copy(reminderMinutes = (reminderMinutes + minutes).sortedDescending())

    /** Selects the only list of a newly connected Google account. Free users keep an existing selection. */
    fun withSingleGoogleList(googleListIds: List<String>, unlocked: Boolean): Settings =
        if (googleListIds.size != 1 || (!unlocked && selectedTaskListIds.isNotEmpty())) this
        else copy(selectedTaskListIds = selectedTaskListIds + googleListIds.single())

    /** Same as [withSingleGoogleList], guarded so a stale refresh cannot write after disconnect or account switch. */
    fun withSingleGoogleListFor(account: String, googleListIds: List<String>, unlocked: Boolean): Settings =
        if (googleTasksAccount != account) this else withSingleGoogleList(googleListIds, unlocked)

    fun withAvailableLauncherApps(available: Set<String>): Settings =
        copy(selectedLauncherApps = selectedLauncherApps intersect available)

    companion object {
        val AUTO_ANSWER_DELAYS = listOf(1, 3, 5)
        val DEFAULT_REMINDERS = listOf(60, 30, 5)
        const val MAX_REMINDERS = 4
        const val MAX_REMINDER_MINUTES = 1440
        const val DEFAULT_TASK_HORIZON = 30
        const val DEFAULT_AUTO_DELETE_DAYS = 30
        const val DEFAULT_DND_START = 22 * 60
        const val DEFAULT_DND_END = 7 * 60
    }
}
