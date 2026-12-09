import Foundation

struct UpcomingAlert: Identifiable, Equatable {
    let id: String
    let title: String
    let fire: Date
    let minutes: Int
}

struct AlertPlan: Equatable {
    let events: [DayEntry]
    let preferences: Preferences
    var sound: ReminderSound? { preferences.alertSound ? preferences.sound : nil }

    static func == (lhs: Self, rhs: Self) -> Bool {
        lhs.events == rhs.events
            && lhs.preferences.eventAlerts == rhs.preferences.eventAlerts
            && lhs.preferences.leadTimes == rhs.preferences.leadTimes
            && lhs.preferences.quietHours == rhs.preferences.quietHours
            && lhs.preferences.quietStart == rhs.preferences.quietStart
            && lhs.preferences.quietEnd == rhs.preferences.quietEnd
            && lhs.sound == rhs.sound
    }

    func triggers(after earliest: Date, calendar: Calendar) -> [UpcomingAlert] {
        guard preferences.eventAlerts else { return [] }
        return events.filter { !$0.allDay && $0.reminder == nil && $0.start > earliest }
            .flatMap { event in
                preferences.leadTimes.compactMap { minutes -> UpcomingAlert? in
                    guard minutes > 0 else { return nil }
                    let fire = event.start.addingTimeInterval(TimeInterval(-60 * minutes))
                    guard fire >= earliest, !DashboardRules.isQuiet(fire, preferences: preferences, calendar: calendar) else { return nil }
                    return UpcomingAlert(id: "caldash.event.\(event.id).\(minutes)", title: event.title, fire: fire, minutes: minutes)
                }
            }
            .sorted { ($0.fire, $0.id) < ($1.fire, $1.id) }
    }
}
