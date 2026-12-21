import Foundation

enum DashboardPage: String, Codable, CaseIterable, Identifiable {
    case caldash, month, nextDays, schedule, perCalendar
    var id: Self { self }
}

enum ScreenMode: String, Codable, CaseIterable, Identifiable {
    case always, smart, batterySaver
    var id: Self { self }
}

enum Appearance: String, Codable, CaseIterable, Identifiable {
    case system, light, dark
    var id: Self { self }
}

enum DashboardTheme: String, Codable, CaseIterable, Identifiable {
    case glass, system, starlight, paper
    var id: Self { self }
}

enum DashboardTextSize: String, Codable, CaseIterable, Identifiable {
    case small, standard, large
    var id: Self { self }

    var scale: Double {
        switch self {
        case .small: 0.85
        case .standard: 1
        case .large: 1.2
        }
    }
}

enum ReminderSound: String, Codable, CaseIterable, Identifiable {
    case chime, marimba, bell, bubble, harp, kalimba, doorbell, twinkle, bowl, pizzicato
    var id: Self { self }
    var file: String { "sound_" + rawValue }
}

/// Alert overrides of one calendar. A nil field follows the global setting.
/// `alertSound` false mutes the calendar, true plays `sound` (or the global sound when nil).
/// `quietHours` false ignores quiet hours, true uses the calendar's own `quietStart` to `quietEnd`.
struct CalendarAlerts: Codable, Equatable {
    var eventAlerts: Bool? = nil
    var alertSound: Bool? = nil
    var sound: ReminderSound? = nil
    var quietHours: Bool? = nil
    var quietStart = 22 * 60
    var quietEnd = 7 * 60

    var isDefault: Bool { eventAlerts == nil && alertSound == nil && quietHours == nil }
}

struct Preferences: Codable, Equatable {
    var calendars: Set<String>? = nil
    var reminderLists: Set<String>? = nil
    var colors: [String: UInt32] = [:]
    var hiddenLabels: Set<String> = []
    var showLabels = false
    var allowEventEditing = false
    var allowReminderCompletion = false
    var screenMode: ScreenMode = .smart
    var defaultPage: DashboardPage = .caldash
    var appearance: Appearance = .system
    var theme: DashboardTheme = .glass
    var textSize: DashboardTextSize = .standard
    var compact = false
    var inlineClock = false
    var motion = true
    var autoHideControls = false
    var showTasks = true
    var tasksOnCalendar = false
    var horizon = 30
    var eventAlerts = true
    var leadTimes = [60, 30, 5]
    var alertSound = false
    var sound: ReminderSound = .chime
    var quietHours = false
    var quietStart = 22 * 60
    var quietEnd = 7 * 60
    /// Optional so settings saved before per-calendar alerts still decode.
    var calendarAlerts: [String: CalendarAlerts]? = nil
    var weather = false
    var fahrenheit = false
    /// Optional so settings saved before this option still decode; nil means off.
    var automation: Bool? = nil

    /// Lets `caldash://away` and `caldash://home` links switch Caldash to Away or Home. Off by default.
    var allowsAutomation: Bool {
        get { automation ?? false }
        set { automation = newValue }
    }

    /// Transitions are on, except with Paper, which imitates e-ink that redraws instantly instead of animating.
    var animates: Bool { motion && theme != .paper }

    func alerts(for source: String) -> CalendarAlerts { calendarAlerts?[source] ?? CalendarAlerts() }

    /// Stores `alerts` for `source`, dropping it once nothing differs from the global settings.
    mutating func setAlerts(_ alerts: CalendarAlerts, for source: String) {
        var all = calendarAlerts ?? [:]
        all[source] = alerts.isDefault ? nil : alerts
        calendarAlerts = all.isEmpty ? nil : all
    }

    func eventAlerts(for source: String) -> Bool { calendarAlerts?[source]?.eventAlerts ?? eventAlerts }

    /// Whether any of the chosen calendars `sources` gets alerts, globally or through its own override.
    /// Overrides of calendars that are no longer chosen are ignored.
    func anyEventAlerts(in sources: some Sequence<String>) -> Bool {
        eventAlerts || sources.contains { calendarAlerts?[$0]?.eventAlerts == true }
    }

    /// The sound for alerts of `source`, or nil when they are silent.
    func sound(for source: String) -> ReminderSound? {
        let own = calendarAlerts?[source]
        return (own?.alertSound ?? alertSound) ? (own?.sound ?? sound) : nil
    }
}
