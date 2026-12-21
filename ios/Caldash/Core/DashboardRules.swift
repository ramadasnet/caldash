import Foundation

struct DayEntry: Identifiable, Hashable {
    let id: String
    let sourceID: String
    let title: String
    let start: Date
    let end: Date
    let allDay: Bool
    var location: String? = nil
    var notes: String? = nil
    var url: URL? = nil
    var reminder: ReminderItem? = nil
    /// Minutes before the start of the event's own alerts in Calendar; empty uses Caldash's lead times.
    var alertMinutes: [Int] = []

    func occurs(on day: Date, calendar: Calendar) -> Bool {
        let startOfDay = calendar.startOfDay(for: day)
        return start < calendar.addDays(1, to: startOfDay) && end > startOfDay
    }
}

struct ReminderItem: Identifiable, Hashable {
    let id: String
    let sourceID: String
    let title: String
    let due: Date?
    let completed: Bool
    let completedAt: Date?
    var notes: String? = nil
    var url: URL? = nil
}

/// A calendar or Reminders list on the device.
struct AgendaSource: Identifiable, Equatable {
    let id: String
    let title: String
    let account: String
    let color: UInt32
    let writable: Bool
    let isHoliday: Bool
}

extension Calendar {
    func addDays(_ count: Int, to date: Date) -> Date {
        self.date(byAdding: .day, value: count, to: date) ?? date
    }

    func monthStart(_ date: Date) -> Date {
        dateInterval(of: .month, for: date)?.start ?? startOfDay(for: date)
    }

    func monthGrid(_ date: Date) -> [Date] {
        let first = monthStart(date)
        let offset = (component(.weekday, from: first) - firstWeekday + 7) % 7
        return (0..<42).map { addDays($0 - offset, to: first) }
    }
}

enum DashboardRules {
    static func allDayEnd(start: Date, end: Date, calendar: Calendar) -> Date {
        let first = calendar.startOfDay(for: start)
        let last = calendar.startOfDay(for: end)
        if end == last && last > first { return last }
        return calendar.addDays(1, to: max(first, last))
    }

    /// Compute local day boundaries once per column, preserving display order and exclusive event ends.
    static func entriesByDay(_ entries: [DayEntry], days: [Date], calendar: Calendar) -> [Date: [DayEntry]] {
        var result: [Date: [DayEntry]] = [:]
        for day in days {
            guard let interval = calendar.dateInterval(of: .day, for: day) else { continue }
            let items = entries.filter { $0.start < interval.end && $0.end > interval.start }
            if !items.isEmpty { result[day] = items }
        }
        return result
    }

    /// Today until its last event ends (all-day events until 21:00), then tomorrow. Open `tasks` due today or
    /// earlier keep today all day, so overdue tasks aren't listed under tomorrow; undated tasks don't count.
    static func focusedDay(now: Date, events: [DayEntry], tasks: [ReminderItem] = [], calendar: Calendar) -> Date {
        let today = calendar.startOfDay(for: now)
        let tomorrow = calendar.addDays(1, to: today)
        if tasks.contains(where: { task in !task.completed && task.due.map { $0 < tomorrow } == true }) { return today }
        let atNight = calendar.date(bySettingHour: 21, minute: 0, second: 0, of: today) ?? today
        let remaining = events.contains {
            $0.reminder == nil && $0.start < tomorrow && $0.end > today && now < ($0.allDay ? atNight : $0.end)
        }
        return remaining ? today : tomorrow
    }

    /// Completed reminders stay visible for this many days so they can be reverted, matching Android.
    static let completedDays = 2

    static func completedCutoff(now: Date) -> Date {
        now.addingTimeInterval(-Double(completedDays) * 24 * 60 * 60)
    }

    static func reminders(_ reminders: [ReminderItem], now: Date, horizon: Int, calendar: Calendar) -> [ReminderItem] {
        let limit = calendar.addDays(horizon + 1, to: calendar.startOfDay(for: now))
        let completedSince = completedCutoff(now: now)
        return reminders.filter { reminder in
            if reminder.completed && (reminder.completedAt.map { $0 < completedSince } ?? true) { return false }
            return reminder.due.map { $0 < limit } ?? true
        }.sorted {
            if $0.completed != $1.completed { return !$0.completed }
            if $0.due != $1.due { return ($0.due ?? .distantPast) < ($1.due ?? .distantPast) }
            return $0.title.localizedStandardCompare($1.title) == .orderedAscending
        }
    }

    /// Merges overlapping windows and splits long ones, as EventKit silently truncates event queries over four years.
    static func queryRanges(_ windows: [Range<Date>], calendar: Calendar, maxYears: Int = 3) -> [Range<Date>] {
        var merged: [Range<Date>] = []
        for window in windows.filter({ !$0.isEmpty }).sorted(by: { $0.lowerBound < $1.lowerBound }) {
            if let last = merged.last, window.lowerBound <= last.upperBound {
                merged[merged.count - 1] = last.lowerBound..<max(last.upperBound, window.upperBound)
            } else {
                merged.append(window)
            }
        }
        return merged.flatMap { window -> [Range<Date>] in
            var chunks: [Range<Date>] = []
            var start = window.lowerBound
            while start < window.upperBound {
                let next = calendar.date(byAdding: .year, value: maxYears, to: start) ?? window.upperBound
                let end = min(max(next, start.addingTimeInterval(1)), window.upperBound)
                chunks.append(start..<end)
                start = end
            }
            return chunks
        }
    }

    /// Finds the current copy of an open event. Event IDs end in the occurrence start, so an event moved elsewhere
    /// still matches when it is the only occurrence left with the same EventKit identifier.
    static func liveEvent(_ id: String, in events: [DayEntry]) -> DayEntry? {
        if let match = events.first(where: { $0.id == id }) { return match }
        guard let separator = id.lastIndex(of: ":") else { return nil }
        let prefix = id[...separator]
        let matches = events.filter { $0.reminder == nil && $0.id.hasPrefix(prefix) }
        return matches.count == 1 ? matches[0] : nil
    }

    static func overdue(_ reminder: ReminderItem, today: Date, calendar: Calendar) -> Int {
        guard !reminder.completed, let due = reminder.due else { return 0 }
        return max(0, calendar.dateComponents([.day], from: calendar.startOfDay(for: due),
                                              to: calendar.startOfDay(for: today)).day ?? 0)
    }

    static func calendarEntry(_ reminder: ReminderItem, focus: Date, calendar: Calendar) -> DayEntry {
        let date = reminder.completed ? (reminder.due ?? reminder.completedAt ?? focus) : max(reminder.due ?? focus, focus)
        let start = calendar.startOfDay(for: date)
        return DayEntry(id: reminder.id, sourceID: reminder.sourceID, title: reminder.title, start: start,
                        end: calendar.addDays(1, to: start), allDay: true, notes: reminder.notes,
                        url: reminder.url, reminder: reminder)
    }

    /// Merges tasks into the calendar entries, sorted like Android: by day, all-day first, events before tasks,
    /// then start time and title, so all-day tasks sit with the all-day events at the top of each day.
    static func calendarEntries(events: [DayEntry], tasks: [ReminderItem], focus: Date, calendar: Calendar) -> [DayEntry] {
        let entries = events + tasks.map { calendarEntry($0, focus: focus, calendar: calendar) }
        return entries.sorted { a, b in
            let dayA = calendar.startOfDay(for: a.start)
            let dayB = calendar.startOfDay(for: b.start)
            if dayA != dayB { return dayA < dayB }
            if a.allDay != b.allDay { return a.allDay }
            if (a.reminder == nil) != (b.reminder == nil) { return a.reminder == nil }
            if a.start != b.start { return a.start < b.start }
            return a.title.localizedStandardCompare(b.title) == .orderedAscending
        }
    }

    /// Quiet hours of `source`: its own override, or the global setting when it has none.
    static func isQuiet(_ date: Date, preferences: Preferences, calendar: Calendar, source: String? = nil) -> Bool {
        let own = source.flatMap { preferences.calendarAlerts?[$0] }
        guard own?.quietHours ?? preferences.quietHours else { return false }
        // Reaching here with an override means the calendar has its own hours.
        let custom = own?.quietHours ?? false
        let start = custom ? own?.quietStart ?? preferences.quietStart : preferences.quietStart
        let end = custom ? own?.quietEnd ?? preferences.quietEnd : preferences.quietEnd
        let minute = calendar.component(.hour, from: date) * 60 + calendar.component(.minute, from: date)
        if start == end { return true }
        return start < end ? (start..<end).contains(minute) : minute >= start || minute < end
    }

    static func keepsScreenOn(now: Date, lastTouch: Date, events: [DayEntry], mode: ScreenMode) -> Bool {
        guard mode != .always else { return true }
        let touchWindow: TimeInterval = mode == .smart ? 30 * 60 : 2 * 60
        let eventWindow: TimeInterval = mode == .smart ? 30 * 60 : 60
        return now.timeIntervalSince(lastTouch) < touchWindow || events.contains {
            !$0.allDay && now >= $0.start.addingTimeInterval(-eventWindow) && now <= $0.end.addingTimeInterval(eventWindow)
        }
    }
}

struct TimelinePlacement: Identifiable {
    let entry: DayEntry
    let column: Int
    let columns: Int
    var id: String { entry.id }

    static func place(_ entries: [DayEntry], bounds: (DayEntry) -> (start: Double, end: Double) = {
        ($0.start.timeIntervalSinceReferenceDate, $0.end.timeIntervalSinceReferenceDate)
    }) -> [Self] {
        var result: [Self] = []
        var group: [(DayEntry, Int)] = []
        var ends: [Double] = []
        let spans = entries.map { (entry: $0, bounds: bounds($0)) }
        for (entry, span) in spans.sorted(by: {
            ($0.bounds.start, $0.bounds.end, $0.entry.id) < ($1.bounds.start, $1.bounds.end, $1.entry.id)
        }) {
            if !ends.isEmpty && ends.allSatisfy({ $0 <= span.start }) {
                result += group.map { Self(entry: $0.0, column: $0.1, columns: ends.count) }
                group.removeAll()
                ends.removeAll()
            }
            let column = ends.firstIndex { $0 <= span.start } ?? ends.endIndex
            if column == ends.endIndex { ends.append(span.end) } else { ends[column] = span.end }
            group.append((entry, column))
        }
        return result + group.map { Self(entry: $0.0, column: $0.1, columns: ends.count) }
    }
}
