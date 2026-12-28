import EventKit
import SwiftUI
import UIKit

@main
struct CaldashApp: App {
    var body: some Scene {
        WindowGroup {
            DashboardView()
                .onOpenURL { url in
                    guard let action = IntegrationAction(url: url) else { return }
                    Task { @MainActor in
                        let dashboard = Dashboard.shared
                        guard action.acceptsURL(allowsAutomation: dashboard.preferences.allowsAutomation) else { return }
                        await dashboard.handleIntegration(action)
                    }
                }
        }
    }
}

@MainActor @Observable
final class Dashboard {
    static let shared = Dashboard()
    #if DEBUG
    /// Debug builds launched with `-CaldashDemo` show `DemoAgenda` sample data, for App Store screenshots.
    static let demo = ProcessInfo.processInfo.arguments.contains(DemoAgenda.argument)
    /// `-CaldashDemoPaywall` also opens the Caldash PRO screen on the free tier.
    static let demoPaywall = demo && ProcessInfo.processInfo.arguments.contains(DemoAgenda.paywallArgument)
    #else
    static let demo = false
    static let demoPaywall = false
    #endif

    let agenda = DeviceAgenda()
    let pro = ProAccess()
    let alerts = EventAlerts.shared
    let weather = WeatherService()
    var preferences: Preferences {
        didSet {
            guard !Self.demo else { return }
            UserDefaults.standard.set(try? JSONEncoder().encode(preferences), forKey: "dashboard.preferences")
        }
    }
    var page: DashboardPage
    var monthOffset = 0
    var timelineOffset = 0
    var calendarOffset = 0
    var now = Date()
    var lastTouch = Date()
    var calendar: Calendar { .autoupdatingCurrent }
    var today: Date { calendar.startOfDay(for: now) }
    var focus: Date {
        DashboardRules.focusedDay(now: now, events: agenda.events, tasks: calendarTasks, calendar: calendar)
    }
    var month: Date { calendar.date(byAdding: .month, value: monthOffset, to: calendar.monthStart(today)) ?? today }
    var timeline: Date { calendar.addDays(timelineOffset, to: focus) }
    var calendarDay: Date { calendar.addDays(calendarOffset, to: focus) }
    var showTaskPanel: Bool { preferences.showTasks && !preferences.tasksOnCalendar }
    var alertPlan: AlertPlan { AlertPlan(events: agenda.events, preferences: preferences) }

    init() {
        let saved = UserDefaults.standard.data(forKey: "dashboard.preferences")
        let settings = saved.flatMap { try? JSONDecoder().decode(Preferences.self, from: $0) } ?? Preferences()
        preferences = settings
        page = settings.defaultPage
        #if DEBUG
        if Self.demo { startDemo() }
        #endif
    }

    #if DEBUG
    private func startDemo() {
        let defaults = UserDefaults.standard
        preferences = DemoAgenda.preferences(page: defaults.string(forKey: "CaldashDemoPage"),
                                             theme: defaults.string(forKey: "CaldashDemoTheme"),
                                             appearance: defaults.string(forKey: "CaldashDemoAppearance"))
        preferences.allowsAutomation = defaults.bool(forKey: "CaldashDemoAutomation")
        page = preferences.defaultPage
        agenda.demo = true
        pro.demo = true
        pro.demoUnlocked = !Self.demoPaywall
        if Self.demoPaywall { pro.demoPrice = 2.99.formatted(.currency(code: "USD")) }
        weather.showDemo(DemoAgenda.weather(now: .now, calendar: calendar))
    }
    #endif

    var chosenCalendars: [AgendaSource] { chosen(agenda.calendars, with: preferences.calendars) }
    var chosenLists: [AgendaSource] { chosen(agenda.lists, with: preferences.reminderLists) }
    var displaySources: [AgendaSource] { chosenCalendars + (preferences.tasksOnCalendar ? chosenLists : []) }

    func handleIntegration(_ action: IntegrationAction) async {
        let current = Date()
        switch action {
        case .away:
            alerts.applyPresence(.away, now: current)
            lastTouch = .distantPast
            updateScreen(isActive: UIApplication.shared.applicationState == .active)
            await alerts.removePendingWhileAway()
        case .home:
            alerts.applyPresence(.home, now: current)
            now = current
            updateScreen(isActive: UIApplication.shared.applicationState == .active)
            let presence = alerts.presence
            if (preferences.calendars?.count ?? 0) > 1, !pro.unlocked { await pro.refresh() }
            guard alerts.presence == presence else { return }
            now = .now
            agenda.refreshSources()
            let selected = query
            agenda.refreshEvents(in: selected.ranges, ids: selected.ids)
            updateScreen(isActive: UIApplication.shared.applicationState == .active)
            await alerts.schedule(alertPlan, calendar: calendar)
        case .taskReminders:
            let presence = alerts.presence
            guard presence.permitsTaskReminders(now: current, preferences: preferences, calendar: calendar) else { return }
            if (preferences.reminderLists?.count ?? 0) > 1, !pro.unlocked { await pro.refresh() }
            guard alerts.presence == presence else { return }
            agenda.refreshSources()
            let ids = Set(chosenLists.map(\.id))
            let tasks = await agenda.incompleteReminders(ids: ids)
            let shownAt = Date()
            guard alerts.presence == presence, ids == Set(chosenLists.map(\.id)),
                  presence.permitsTaskReminders(now: shownAt, preferences: preferences, calendar: calendar),
                  let reminder = OverdueTaskReminder(reminders: tasks, selectedLists: ids, now: shownAt, calendar: calendar)
            else { return }
            lastTouch = shownAt
            now = shownAt
            alerts.showTaskReminder(reminder, sound: preferences.sound)
            updateScreen(isActive: UIApplication.shared.applicationState == .active)
        }
    }

    func updateScreen(isActive: Bool) {
        UIApplication.shared.isIdleTimerDisabled = isActive && !alerts.presence.isAway &&
            (alerts.taskReminder != nil || DashboardRules.keepsScreenOn(
                now: now, lastTouch: lastTouch, events: agenda.events, mode: preferences.screenMode))
    }

    var tasks: [ReminderItem] {
        let ids = Set(chosenLists.map(\.id))
        return DashboardRules.reminders(agenda.reminders.filter { ids.contains($0.sourceID) },
                                        now: now, horizon: preferences.horizon, calendar: calendar)
    }

    /// Tasks drawn on the calendar ("tasks on the calendar"). Hidden labels count too: like the events, they
    /// still appear in the Schedule and Per calendar boards, which aren't filtered by labels.
    var calendarTasks: [ReminderItem] { preferences.tasksOnCalendar ? tasks : [] }

    var events: [DayEntry] {
        guard preferences.tasksOnCalendar else { return agenda.events }
        return DashboardRules.calendarEntries(events: agenda.events, tasks: tasks, focus: focus, calendar: calendar)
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

    private func source(for id: String) -> AgendaSource? {
        agenda.calendars.first { $0.id == id } ?? agenda.lists.first { $0.id == id }
    }

    func title(for id: String) -> String {
        source(for: id)?.title ?? ""
    }

    func color(for id: String) -> UInt32 {
        preferences.colors[id] ?? source(for: id)?.color ?? 0x388C75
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
