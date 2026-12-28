import EventKit
import Observation
import UIKit

@MainActor @Observable
final class DeviceAgenda {
    let store = EKEventStore()
    private(set) var calendars: [AgendaSource] = []
    private(set) var lists: [AgendaSource] = []
    private(set) var events: [DayEntry] = []
    private(set) var reminders: [ReminderItem] = []
    private(set) var calendarAccess: EKAuthorizationStatus = .notDetermined
    private(set) var reminderAccess: EKAuthorizationStatus = .notDetermined
    var error: String?
    @ObservationIgnored private var eventObjects: [String: EKEvent] = [:]
    @ObservationIgnored private var reminderRequest = 0
    #if DEBUG
    /// Shows `DemoAgenda` sample data instead of EventKit (debug builds launched with `-CaldashDemo`).
    @ObservationIgnored var demo = false
    #endif

    func request(_ entity: EKEntityType) async {
        do {
            if entity == .event { _ = try await store.requestFullAccessToEvents() }
            else { _ = try await store.requestFullAccessToReminders() }
            self.error = nil
        } catch {
            self.error = error.localizedDescription
        }
        refreshSources()
    }

    func refreshSources() {
        #if DEBUG
        if demo {
            calendarAccess = .fullAccess
            reminderAccess = .fullAccess
            calendars = DemoAgenda.calendars
            lists = DemoAgenda.lists
            return
        }
        #endif
        calendarAccess = EKEventStore.authorizationStatus(for: .event)
        reminderAccess = EKEventStore.authorizationStatus(for: .reminder)
        calendars = sourceObjects(.event).map { source($0, entity: .event) }.sorted {
            if $0.isHoliday != $1.isHoliday { return !$0.isHoliday }
            return $0.title.localizedStandardCompare($1.title) == .orderedAscending
        }
        lists = sourceObjects(.reminder).map { source($0, entity: .reminder) }.sorted {
            $0.title.localizedStandardCompare($1.title) == .orderedAscending
        }
    }

    /// Each range must be shorter than EventKit's four-year predicate limit; see `DashboardRules.queryRanges`.
    func refreshEvents(in ranges: [Range<Date>], ids: Set<String>) {
        #if DEBUG
        if demo {
            events = DemoAgenda.events(now: .now, calendar: .autoupdatingCurrent).filter { event in
                ids.contains(event.sourceID) && ranges.contains { $0.overlaps(event.start..<event.end) }
            }
            return
        }
        #endif
        let deviceCalendar = Calendar.autoupdatingCurrent
        let sources = sourceObjects(.event).filter { ids.contains(sourceID($0, .event)) }
        let found = sources.isEmpty ? [] : ranges.flatMap { range in
            store.events(matching: store.predicateForEvents(withStart: range.lowerBound, end: range.upperBound, calendars: sources))
        }
        var objects: [String: EKEvent] = [:]
        events = found.compactMap { event in
            guard let start = event.startDate, let end = event.endDate, let calendar = event.calendar else { return nil }
            let id = "\(event.eventIdentifier ?? event.calendarItemIdentifier):\(start.timeIntervalSinceReferenceDate)"
            guard objects[id] == nil else { return nil }
            objects[id] = event
            let endBoundary = event.isAllDay ? DashboardRules.allDayEnd(start: start, end: end, calendar: deviceCalendar)
                : max(end, start.addingTimeInterval(1))
            return DayEntry(id: id, sourceID: sourceID(calendar, .event), title: event.title ?? "",
                            start: start, end: endBoundary, allDay: event.isAllDay,
                            location: event.location, notes: event.notes, url: event.url,
                            alertMinutes: Self.alertMinutes(event, start: start))
        }.sorted { ($0.start, $0.end, $0.id) < ($1.start, $1.end, $1.id) }
        eventObjects = objects
    }

    func refreshReminders(ids: Set<String>) async {
        reminderRequest += 1
        let request = reminderRequest
        #if DEBUG
        if demo {
            reminders = DemoAgenda.reminders(now: .now, calendar: .autoupdatingCurrent).filter { ids.contains($0.sourceID) }
            return
        }
        #endif
        let sources = reminderSources(ids: ids)
        guard !sources.isEmpty else {
            reminders = []
            return
        }
        let calendar = Calendar.autoupdatingCurrent
        let cutoff = DashboardRules.completedCutoff(now: .now)
        let open = await incompleteReminders(in: sources, calendar: calendar)
        let done = await fetchReminders(store.predicateForCompletedReminders(
            withCompletionDateStarting: cutoff, ending: nil, calendars: sources), calendar: calendar)
        guard !Task.isCancelled, reminderRequest == request else { return }
        var seen = Set<String>()
        reminders = (open + done).filter { seen.insert($0.id).inserted }
    }

    func incompleteReminders(ids: Set<String>) async -> [ReminderItem] {
        #if DEBUG
        if demo {
            return DemoAgenda.reminders(now: .now, calendar: .autoupdatingCurrent)
                .filter { ids.contains($0.sourceID) && !$0.completed }
        }
        #endif
        let sources = reminderSources(ids: ids)
        guard !sources.isEmpty else { return [] }
        return await incompleteReminders(in: sources, calendar: .autoupdatingCurrent)
    }

    private func reminderSources(ids: Set<String>) -> [EKCalendar] {
        sourceObjects(.reminder).filter { ids.contains(sourceID($0, .reminder)) }
    }

    private func incompleteReminders(in sources: [EKCalendar], calendar: Calendar) async -> [ReminderItem] {
        await fetchReminders(store.predicateForIncompleteReminders(
            withDueDateStarting: nil, ending: nil, calendars: sources), calendar: calendar)
    }

    private func fetchReminders(_ predicate: NSPredicate, calendar: Calendar) async -> [ReminderItem] {
        await withCheckedContinuation { continuation in
            _ = store.fetchReminders(matching: predicate) { items in
                continuation.resume(returning: (items ?? []).compactMap { Self.reminderItem($0, calendar: calendar) })
            }
        }
    }

    func event(for entry: DayEntry) -> EKEvent? { eventObjects[entry.id] }

    /// The event's own alerts in minutes before its start. Location alerts and alerts after the start are skipped.
    /// EventKit posts `EKEventStoreChanged` when a sync changes them, so they refresh without polling.
    private static func alertMinutes(_ event: EKEvent, start: Date) -> [Int] {
        let minutes = (event.alarms ?? []).compactMap { alarm -> Int? in
            guard alarm.structuredLocation == nil else { return nil }
            let offset = alarm.absoluteDate.map { start.timeIntervalSince($0) } ?? -alarm.relativeOffset
            return offset >= 0 ? Int((offset / 60).rounded()) : nil
        }
        return Set(minutes).sorted(by: >)
    }

    func toggleCompletion(of reminder: ReminderItem) {
        guard reminderAccess == .fullAccess,
              let item = store.calendarItem(withIdentifier: reminder.id) as? EKReminder,
              item.calendar?.allowsContentModifications == true else { return }
        item.isCompleted.toggle()
        do {
            try store.save(item, commit: true)
            self.error = nil
            if let updated = Self.reminderItem(item, calendar: .autoupdatingCurrent),
               let index = reminders.firstIndex(where: { $0.id == updated.id }) {
                reminderRequest += 1
                reminders[index] = updated
            }
        } catch {
            self.error = error.localizedDescription
        }
    }

    private nonisolated static func reminderItem(_ item: EKReminder, calendar: Calendar) -> ReminderItem? {
        guard let source = item.calendar else { return nil }
        let due = item.dueDateComponents.flatMap { components in
            (components.calendar ?? calendar).date(from: components)
        }
        return ReminderItem(id: item.calendarItemIdentifier, sourceID: "reminder:" + source.calendarIdentifier,
                            title: item.title ?? "", due: due, completed: item.isCompleted,
                            completedAt: item.completionDate, notes: item.notes, url: item.url)
    }

    private func sourceObjects(_ entity: EKEntityType) -> [EKCalendar] {
        guard EKEventStore.authorizationStatus(for: entity) == .fullAccess else { return [] }
        return store.calendars(for: entity)
    }

    private func sourceID(_ calendar: EKCalendar, _ entity: EKEntityType) -> String {
        (entity == .event ? "event:" : "reminder:") + calendar.calendarIdentifier
    }

    private func source(_ calendar: EKCalendar, entity: EKEntityType) -> AgendaSource {
        let holidays = ["holidays", "feiertage", "feestdagen", "jours fériés", "festivos", "feriados"]
        let color = calendar.cgColor.map { UIColor(cgColor: $0).rgbHex } ?? 0x388C75
        return AgendaSource(id: sourceID(calendar, entity), title: calendar.title, account: calendar.source.title,
                            color: color, writable: calendar.allowsContentModifications,
                            isHoliday: entity == .event && holidays.contains { calendar.title.localizedCaseInsensitiveContains($0) })
    }
}

extension UIColor {
    var rgbHex: UInt32 {
        var red: CGFloat = 0
        var green: CGFloat = 0
        var blue: CGFloat = 0
        var alpha: CGFloat = 0
        if !getRed(&red, green: &green, blue: &blue, alpha: &alpha) {
            // CMYK or Lab colours (e.g. synced from macOS or CalDAV) need converting to sRGB first.
            guard let sRGB = CGColorSpace(name: CGColorSpace.sRGB),
                  let converted = cgColor.converted(to: sRGB, intent: .defaultIntent, options: nil),
                  UIColor(cgColor: converted).getRed(&red, green: &green, blue: &blue, alpha: &alpha)
            else { return 0x388C75 }
        }
        func channel(_ value: CGFloat) -> UInt32 {
            UInt32((min(max(0, value), 1) * 255).rounded())
        }
        return channel(red) << 16 | channel(green) << 8 | channel(blue)
    }
}
