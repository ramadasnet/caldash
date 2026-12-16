import Foundation

enum IntegrationAction: String {
    case away, home
    case taskReminders = "task-reminders"

    init?(url: URL) {
        guard let parts = URLComponents(url: url, resolvingAgainstBaseURL: false),
              parts.scheme?.lowercased() == "caldash", let host = parts.host,
              parts.user == nil, parts.password == nil, parts.port == nil,
              parts.path.isEmpty, parts.query == nil, parts.fragment == nil else { return nil }
        self.init(rawValue: host.lowercased())
    }

    /// Any app or web link can open a URL, so Away and Home URLs need "Allow automation".
    /// Shortcuts actions call the App Intents directly and don't come through here.
    func acceptsURL(allowsAutomation: Bool) -> Bool {
        switch self {
        case .away, .home: allowsAutomation
        case .taskReminders: true
        }
    }
}

struct IntegrationPresence: Equatable {
    private(set) var isAway: Bool
    private(set) var resumedAt: Date?

    init(isAway: Bool = false, resumedAt: Date? = nil) {
        self.isAway = isAway
        self.resumedAt = resumedAt
    }

    @discardableResult
    mutating func apply(_ action: IntegrationAction, now: Date) -> Bool {
        switch action {
        case .away where !isAway:
            isAway = true
            resumedAt = nil
        case .home where isAway:
            isAway = false
            resumedAt = now
        default:
            return false
        }
        return true
    }

    func foregroundAlertStart(since: Date) -> Date? {
        guard !isAway else { return nil }
        return max(since, resumedAt ?? since)
    }

    func permitsTaskReminders(now: Date, preferences: Preferences, calendar: Calendar) -> Bool {
        !isAway && !DashboardRules.isQuiet(now, preferences: preferences, calendar: calendar)
    }
}

struct OverdueTaskReminder {
    let tasks: [ReminderItem]
    let shownAt: Date
    let expiresAt: Date

    init?(reminders: [ReminderItem], selectedLists: Set<String>, now: Date, calendar: Calendar) {
        let overdue = reminders.filter {
            selectedLists.contains($0.sourceID) && DashboardRules.overdue($0, today: now, calendar: calendar) > 0
        }.sorted { ($0.due ?? .distantFuture, $0.id) < ($1.due ?? .distantFuture, $1.id) }
        guard !overdue.isEmpty else { return nil }
        tasks = overdue
        shownAt = now
        expiresAt = now.addingTimeInterval(30 * 60)
    }

    func remainsVisible(now: Date, eventReminderDue: Bool) -> Bool {
        !eventReminderDue && now < expiresAt
    }
}
