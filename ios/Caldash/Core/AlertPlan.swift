import Foundation

struct UpcomingAlert: Identifiable, Equatable {
    let id: String
    let title: String
    let fire: Date
    let minutes: Int

    var eventStart: Date { fire.addingTimeInterval(TimeInterval(60 * minutes)) }
}

struct ForegroundAlertQueue {
    private var pending: [UpcomingAlert] = []

    mutating func replace(with due: [UpcomingAlert]) {
        pending = due.sorted { ($0.eventStart, $0.id) < ($1.eventStart, $1.id) }
    }

    mutating func next() -> UpcomingAlert? {
        pending.isEmpty ? nil : pending.removeFirst()
    }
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
                // The event's own alerts replace the lead times, which apply only to events without any.
                (event.alertMinutes.isEmpty ? preferences.leadTimes.filter { $0 > 0 } : event.alertMinutes).compactMap { minutes -> UpcomingAlert? in
                    let fire = event.start.addingTimeInterval(TimeInterval(-60 * minutes))
                    guard fire >= earliest, !DashboardRules.isQuiet(fire, preferences: preferences, calendar: calendar) else { return nil }
                    return UpcomingAlert(id: "caldash.event.\(event.id).\(minutes)", title: event.title, fire: fire, minutes: minutes)
                }
            }
            .sorted { ($0.fire, $0.id) < ($1.fire, $1.id) }
    }
}
