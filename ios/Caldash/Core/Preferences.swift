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

enum ReminderSound: String, Codable {
    case chime, marimba, bell, bubble, harp
    var file: String { "sound_" + rawValue }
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
    var weather = false
    var fahrenheit = false
}
