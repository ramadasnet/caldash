import Foundation

struct UpcomingAlert: Identifiable, Equatable {
    let id: String
    let title: String
    let fire: Date
    let minutes: Int
    var source = ""
    var sound: ReminderSound? = nil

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

    mutating func removeAll(where drop: (UpcomingAlert) -> Bool) {
        pending.removeAll(where: drop)
    }
}

struct AlertPlan: Equatable {
    let events: [DayEntry]
    let preferences: Preferences

    static func == (lhs: Self, rhs: Self) -> Bool {
        lhs.events == rhs.events
            && lhs.preferences.eventAlerts == rhs.preferences.eventAlerts
            && lhs.preferences.leadTimes == rhs.preferences.leadTimes
            && lhs.preferences.quietHours == rhs.preferences.quietHours
            && lhs.preferences.quietStart == rhs.preferences.quietStart
            && lhs.preferences.quietEnd == rhs.preferences.quietEnd
            && lhs.preferences.alertSound == rhs.preferences.alertSound
            && lhs.preferences.sound == rhs.preferences.sound
            && lhs.preferences.calendarAlerts == rhs.preferences.calendarAlerts
    }

    /// Each calendar can override the global alerts, sound and quiet hours.
    func triggers(after earliest: Date, calendar: Calendar) -> [UpcomingAlert] {
        events.filter { !$0.allDay && $0.reminder == nil && $0.start > earliest && preferences.eventAlerts(for: $0.sourceID) }
            .flatMap { event in
                // The event's own alerts replace the lead times, which apply only to events without any.
                (event.alertMinutes.isEmpty ? preferences.leadTimes.filter { $0 > 0 } : event.alertMinutes).compactMap { minutes -> UpcomingAlert? in
                    let fire = event.start.addingTimeInterval(TimeInterval(-60 * minutes))
                    guard fire >= earliest,
                          !DashboardRules.isQuiet(fire, preferences: preferences, calendar: calendar, source: event.sourceID) else { return nil }
                    return UpcomingAlert(id: "caldash.event.\(event.id).\(minutes)", title: event.title, fire: fire, minutes: minutes,
                                         source: event.sourceID, sound: preferences.sound(for: event.sourceID))
                }
            }
            .sorted { ($0.fire, $0.id) < ($1.fire, $1.id) }
    }
}
