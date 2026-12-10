import EventKit
import SwiftUI

@main
struct CaldashApp: App {
    var body: some Scene {
        WindowGroup {
            DashboardView()
        }
    }
}

@MainActor @Observable
final class Dashboard {
    let agenda = DeviceAgenda()
    let pro = ProAccess()
    let alerts = EventAlerts.shared
    let weather = WeatherService()
    var preferences: Preferences {
        didSet { UserDefaults.standard.set(try? JSONEncoder().encode(preferences), forKey: "dashboard.preferences") }
    }
    var page: DashboardPage
    var monthOffset = 0
    var timelineOffset = 0
    var calendarOffset = 0
    var now = Date()
    var lastTouch = Date()
    var calendar: Calendar { .autoupdatingCurrent }
    var today: Date { calendar.startOfDay(for: now) }
    var focus: Date { DashboardRules.focusedDay(now: now, events: agenda.events, calendar: calendar) }
    var month: Date { calendar.date(byAdding: .month, value: monthOffset, to: calendar.monthStart(today)) ?? today }
    var timeline: Date { calendar.addDays(timelineOffset, to: focus) }
    var calendarDay: Date { calendar.addDays(calendarOffset, to: focus) }
    var showTaskPanel: Bool { preferences.showTasks && !preferences.tasksOnCalendar }

    init() {
        let saved = UserDefaults.standard.data(forKey: "dashboard.preferences")
        let settings = saved.flatMap { try? JSONDecoder().decode(Preferences.self, from: $0) } ?? Preferences()
        preferences = settings
        page = settings.defaultPage
    }

    var chosenCalendars: [AgendaSource] { chosen(agenda.calendars, with: preferences.calendars) }
    var chosenLists: [AgendaSource] { chosen(agenda.lists, with: preferences.reminderLists) }
    var displaySources: [AgendaSource] { chosenCalendars + (preferences.tasksOnCalendar ? chosenLists : []) }
    var tasks: [ReminderItem] {
        let ids = Set(chosenLists.map(\.id))
        return DashboardRules.reminders(agenda.reminders.filter { ids.contains($0.sourceID) },
                                        today: today, horizon: preferences.horizon, calendar: calendar)
    }

    var events: [DayEntry] {
        var entries = agenda.events
        if preferences.tasksOnCalendar {
            entries += tasks.map { DashboardRules.calendarEntry($0, focus: focus, calendar: calendar) }
        }
        return entries
    }

    var filteredEvents: [DayEntry] {
        preferences.showLabels ? events.filter { !preferences.hiddenLabels.contains($0.sourceID) } : events
    }

    var query: EventQuery {
        let day = today
        let monthStart = calendar.monthGrid(month)[0]
        let timelineStart = calendar.addDays(timelineOffset, to: day)
        let single = calendar.addDays(calendarOffset, to: day)
        let windows = [monthStart..<calendar.addDays(42, to: monthStart),
                       timelineStart..<calendar.addDays(7, to: timelineStart),
                       single..<calendar.addDays(2, to: single),
                       calendar.addDays(-1, to: day)..<calendar.addDays(47, to: day)]
        return EventQuery(ranges: DashboardRules.queryRanges(windows, calendar: calendar), ids: Set(chosenCalendars.map(\.id)))
    }

    func title(for id: String) -> String {
        (agenda.calendars + agenda.lists).first { $0.id == id }?.title ?? ""
    }

    func color(for id: String) -> UInt32 {
        preferences.colors[id] ?? (agenda.calendars + agenda.lists).first { $0.id == id }?.color ?? 0x388C75
    }

    func choose(_ source: AgendaSource, tasks: Bool, enabled: Bool) {
        var ids = Set((tasks ? chosenLists : chosenCalendars).map(\.id))
        if enabled {
            if !pro.unlocked { ids.removeAll() }
            ids.insert(source.id)
        } else {
            ids.remove(source.id)
        }
        if tasks { preferences.reminderLists = ids } else { preferences.calendars = ids }
    }

    func shift(_ change: Int, columns: Int) {
        switch page {
        case .caldash, .month: monthOffset += change
        case .nextDays: timelineOffset += change * columns
        case .perCalendar: calendarOffset += change
        case .schedule: break
        }
    }

    func resetDates() {
        monthOffset = 0
        timelineOffset = 0
        calendarOffset = 0
    }

    private func chosen(_ sources: [AgendaSource], with ids: Set<String>?) -> [AgendaSource] {
        let selected = ids.map { ids in sources.filter { ids.contains($0.id) } } ?? Array(sources.prefix(1))
        return pro.unlocked ? selected : Array(selected.prefix(1))
    }
}

struct EventQuery: Equatable {
    let ranges: [Range<Date>]
    let ids: Set<String>
}
