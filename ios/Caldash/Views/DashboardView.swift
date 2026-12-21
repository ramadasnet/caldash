import Combine
import EventKit
import SwiftUI

struct DashboardView: View {
    @Environment(\.scenePhase) private var scene
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @Environment(\.accessibilityVoiceOverEnabled) private var voiceOver
    @State private var dashboard = Dashboard.shared
    @State private var settings = false
    @State private var paywall = Dashboard.demoPaywall
    @State private var selection: DashboardSelection?
    @State private var editor: DayEntry?
    @State private var storeRevision = 0
    @State private var lastAlertCheck = Date()
    @State private var sceneRevision = 0
    @State private var compactPanel: CompactPanel = .calendar
    @State private var widePanel: CompactPanel = .agenda
    private let ticker = Timer.publish(every: 5, on: .main, in: .common).autoconnect()

    private enum CompactPanel: Hashable {
        case calendar, agenda, tasks

        var title: LocalizedStringKey {
            switch self {
            case .calendar: "Month"
            case .agenda: "Schedule"
            case .tasks: "Tasks"
            }
        }
    }

    private var design: DashboardDesign {
        DashboardDesign(theme: dashboard.preferences.theme, scale: dashboard.preferences.textSize.scale,
                        compact: dashboard.preferences.compact)
    }
    private var controlsVisible: Bool {
        voiceOver || !dashboard.preferences.autoHideControls || dashboard.now.timeIntervalSince(dashboard.lastTouch) < 5
    }
    private var animated: Bool { dashboard.preferences.animates && !reduceMotion }
    private var eventChanges: EventChanges { EventChanges(query: dashboard.query, revision: storeRevision) }
    private var weatherEnabled: Bool { scene == .active && dashboard.pro.unlocked && dashboard.preferences.weather }
    /// iOS keeps only 64 pending notifications, so the capped schedule is refilled every 15 minutes and on scene changes.
    private var alertSchedule: AlertSchedule {
        AlertSchedule(plan: dashboard.alertPlan, window: Int(dashboard.now.timeIntervalSince1970 / 900), revision: sceneRevision)
    }
    private var visibleCompactPanel: CompactPanel {
        compactPanel == .tasks && !dashboard.showTaskPanel ? .calendar : compactPanel
    }

    var body: some View {
        GeometryReader { geometry in
            let wide = geometry.size.width >= 940
            let columns = geometry.size.width >= 680 ? 5 : 3
            VStack(spacing: design.spacing) {
                header(wide: wide)
                if dashboard.agenda.calendarAccess != .fullAccess && dashboard.chosenLists.isEmpty {
                    permissionPrompt
                } else {
                    periodBar(columns: columns)
                    content(wide: wide, columns: columns, width: geometry.size.width)
                        .frame(maxHeight: .infinity)
                        .simultaneousGesture(DragGesture(minimumDistance: 52).onEnded { value in
                            guard dashboard.page != .schedule,
                                  !(dashboard.page == .caldash && !wide && visibleCompactPanel != .calendar),
                                  abs(value.translation.width) > abs(value.translation.height) * 1.75 else { return }
                            dashboard.shift(value.translation.width < 0 ? 1 : -1, columns: columns)
                        }, including: dashboard.page == .perCalendar ? .subviews : .all)
                }
            }
            .padding(wide ? 20 : 12)
        }
        .background { DashboardBackdrop().environment(\.dashboardDesign, design) }
        .overdueTaskReminder(dashboard.alerts)
        .environment(\.dashboardDesign, design)
        .tint(design.accent)
        .preferredColorScheme(dashboard.preferences.appearance == .system ? nil :
                              dashboard.preferences.appearance == .dark ? .dark : .light)
        .transaction { if !animated { $0.animation = nil; $0.disablesAnimations = true } }
        .animation(animated ? .easeInOut(duration: 0.2) : nil, value: controlsVisible)
        .simultaneousGesture(DragGesture(minimumDistance: 0).onEnded { _ in touched() })
        .sheet(isPresented: $settings) { SettingsView(dashboard: dashboard) }
        .sheet(isPresented: $paywall) { ProPaywall(pro: dashboard.pro) }
        .sheet(item: $selection, onDismiss: openEditor) { item in
            themed {
                DetailView(dashboard: dashboard, selection: item) { entry in
                    editor = entry
                    selection = nil
                }
            }
        }
        .fullScreenCover(item: $presentedEditor) { entry in
            themed {
                if let event = dashboard.agenda.event(for: entry) {
                    EventEditor(store: dashboard.agenda.store, event: event) {
                        presentedEditor = nil
                        storeRevision += 1
                    }.ignoresSafeArea()
                } else {
                    ContentUnavailableView("Event no longer available", systemImage: "calendar.badge.exclamationmark")
                        .safeAreaInset(edge: .top) { Button("Done") { presentedEditor = nil }.dashboardButton() }
                }
            }
        }
        .alert(item: Binding(get: { settings ? nil : dashboard.alerts.popup }, set: { value in
            if value == nil, !settings, let id = dashboard.alerts.popup?.id { dashboard.alerts.dismiss(id) }
        })) { notice in
            Alert(title: Text(notice.title), message: Text(notice.body), dismissButton: .default(Text("Dismiss")) {
                dashboard.alerts.dismiss(notice.id)
            })
        }
        .task { await dashboard.pro.observe() }
        .task(id: eventChanges) { refreshEvents() }
        .task(id: ReminderQuery(ids: Set(dashboard.chosenLists.map(\.id)), revision: storeRevision)) {
            await dashboard.agenda.refreshReminders(ids: Set(dashboard.chosenLists.map(\.id)))
        }
        .task(id: alertSchedule) {
            await dashboard.alerts.schedule(dashboard.alertPlan, calendar: dashboard.calendar)
        }
        .task(id: weatherEnabled) {
            guard weatherEnabled else { return }
            await dashboard.weather.run()
        }
        .onReceive(ticker) { date in
            guard scene == .active else { return }
            dashboard.alerts.tick(dashboard.alertPlan, since: lastAlertCheck, now: date, calendar: dashboard.calendar)
            lastAlertCheck = date
            dashboard.pro.tick(date)
            dashboard.now = date
            updateScreen()
        }
        .onReceive(NotificationCenter.default.publisher(for: .EKEventStoreChanged, object: dashboard.agenda.store)
            .receive(on: RunLoop.main)) { _ in refreshSources() }
        .onChange(of: scene, initial: true) { _, newValue in
            if newValue != .inactive { sceneRevision += 1 }
            if newValue == .active {
                touched()
                dashboard.pro.tick(dashboard.now)
                lastAlertCheck = dashboard.now
                refreshSources()
                Task { await dashboard.alerts.checkDeliveredEventReminders() }
            }
            updateScreen()
        }
        .onChange(of: dashboard.preferences.screenMode) { _, _ in updateScreen() }
        .onChange(of: dashboard.alerts.taskReminder?.shownAt) { _, _ in updateScreen() }
    }

    @State private var presentedEditor: DayEntry?

    /// Sheets and full-screen covers don't inherit the dashboard modifiers, so presented content gets the theme again.
    private func themed<Content: View>(@ViewBuilder _ content: () -> Content) -> some View {
        content()
            .overdueTaskReminder(dashboard.alerts)
            .environment(\.dashboardDesign, design)
            .tint(design.accent)
            .transaction { if !animated { $0.animation = nil; $0.disablesAnimations = true } }
    }

    private func openEditor() {
        presentedEditor = editor
        editor = nil
    }

    private func updateScreen() {
        dashboard.updateScreen(isActive: scene == .active)
    }

    private func touched() {
        dashboard.lastTouch = .now
        dashboard.now = dashboard.lastTouch
        updateScreen()
    }

    private func refreshSources() {
        dashboard.agenda.refreshSources()
        storeRevision += 1
    }

    private func refreshEvents() {
        let query = dashboard.query
        dashboard.agenda.refreshEvents(in: query.ranges, ids: query.ids)
    }

    private func header(wide: Bool) -> some View {
        HStack(alignment: .center, spacing: 12) {
            ViewThatFits(in: .horizontal) {
                if dashboard.preferences.inlineClock {
                    HStack(alignment: .firstTextBaseline, spacing: 9) { clock(inline: true); dateLine }
                }
                VStack(alignment: .leading, spacing: 1) { clock(inline: false); dateLine }
            }
            Spacer(minLength: 0)
            GlassEffectContainer(spacing: 8) {
                HStack(spacing: 8) {
                    Menu {
                        ForEach(DashboardPage.allCases) { page in
                            Button {
                                dashboard.page = page
                            } label: {
                                Label(page.title, systemImage: dashboard.page == page ? "checkmark" : page.icon)
                            }
                        }
                    } label: {
                        if wide { Label(dashboard.page.title, systemImage: dashboard.page.icon) }
                        else { Image(systemName: dashboard.page.icon) }
                    }
                    .dashboardButton()
                    .accessibilityLabel("Choose dashboard view")
                    Button { settings = true } label: { Image(systemName: "gearshape") }
                        .dashboardButton()
                        .accessibilityLabel("Settings")
                }
            }
            .opacity(controlsVisible ? 1 : 0)
            .allowsHitTesting(controlsVisible)
            .accessibilityHidden(!controlsVisible)
        }
        .padding(.bottom, 3)
    }

    private func clock(inline: Bool) -> some View {
        Text(dashboard.now.formatted(date: .omitted, time: .shortened))
            .font(.system(size: (inline ? 21 : 38) * design.scale, weight: .medium, design: design.typography))
            .monospacedDigit()
            .lineLimit(1)
            .minimumScaleFactor(0.7)
            .accessibilityLabel(Text(dashboard.now, style: .time))
    }

    private var dateLine: some View {
        HStack(spacing: 8) {
            Text(dashboard.now.formatted(.dateTime.weekday(.wide).month(.wide).day()))
            if weatherEnabled, let weather = dashboard.weather.snapshot {
                WeatherMark(symbol: weather.symbol, text: weather.temperatureText(fahrenheit: dashboard.preferences.fahrenheit))
            }
        }
        .font(.system(size: 16 * design.scale, weight: .medium, design: design.typography))
        .lineLimit(1)
        .minimumScaleFactor(0.65)
    }

    private var permissionPrompt: some View {
        VStack(spacing: 12) {
            Image(systemName: "calendar.badge.checkmark").font(.system(size: 42, weight: .light))
            Text("Make it yours").font(.system(.largeTitle, design: design.typography, weight: .bold))
            Text("See the calendars and Reminders already on this device, together on one dashboard.")
                .multilineTextAlignment(.center).foregroundStyle(.secondary)
            if dashboard.agenda.calendarAccess == .notDetermined || dashboard.agenda.calendarAccess == .writeOnly {
                Button("Allow calendar access") { Task { await dashboard.agenda.request(.event); refreshSources() } }
                    .dashboardButton(prominent: true)
            }
            Button("Open Caldash settings") { settings = true }.dashboardButton()
        }
        .padding(28)
        .frame(maxWidth: 430)
        .dashboardSurface(glass: true)
        .frame(maxWidth: .infinity, maxHeight: .infinity)
    }

    private func periodBar(columns: Int) -> some View {
        VStack(alignment: .leading, spacing: 7) {
            HStack {
                Text(periodTitle(columns: columns))
                    .font(.system(.title3, design: design.typography).weight(.semibold))
                    .lineLimit(1)
                    .minimumScaleFactor(0.6)
                    .accessibilityAddTraits(.isHeader)
                if dashboard.page == .perCalendar { forecast(dashboard.calendarDay) }
                Spacer(minLength: 2)
                if dashboard.page != .schedule {
                    GlassEffectContainer(spacing: 5) {
                        HStack(spacing: 5) {
                            periodButton("chevron.left", title: "Previous period") { dashboard.shift(-1, columns: columns) }
                            Button("Today") { dashboard.resetDates() }.dashboardButton()
                            periodButton("chevron.right", title: "Next period") { dashboard.shift(1, columns: columns) }
                        }
                    }
                    .controlSize(.small)
                }
            }
            if dashboard.preferences.showLabels, [.caldash, .month, .nextDays].contains(dashboard.page) {
                ScrollView(.horizontal, showsIndicators: false) {
                    HStack(spacing: 6) {
                        ForEach(dashboard.displaySources) { source in
                            let hidden = dashboard.preferences.hiddenLabels.contains(source.id)
                            Button {
                                if hidden { dashboard.preferences.hiddenLabels.remove(source.id) }
                                else { dashboard.preferences.hiddenLabels.insert(source.id) }
                            } label: {
                                Label(source.title, systemImage: hidden ? "circle" : "circle.fill")
                                    .font(.caption.weight(.medium))
                                    .padding(.horizontal, 8).padding(.vertical, 5)
                                    .background(design.tint(dashboard.color(for: source.id)).opacity(0.20), in: Capsule())
                                    .opacity(hidden ? 0.55 : 1)
                            }
                            .buttonStyle(.plain)
                            .accessibilityAddTraits(hidden ? [] : .isSelected)
                        }
                    }
                }
            }
        }
    }

    private func periodButton(_ icon: String, title: String, action: @escaping () -> Void) -> some View {
        Button(action: action) { Image(systemName: icon) }.dashboardButton().accessibilityLabel(title)
    }

    private func periodTitle(columns: Int) -> String {
        switch dashboard.page {
        case .caldash, .month: dashboard.month.formatted(.dateTime.month(.wide).year())
        case .nextDays:
            "\(dashboard.timeline.formatted(.dateTime.month(.abbreviated).day())) – \(dashboard.calendar.addDays(columns - 1, to: dashboard.timeline).formatted(.dateTime.month(.abbreviated).day()))"
        case .schedule: String(localized: "Upcoming")
        case .perCalendar: dashboard.calendarDay.formatted(.dateTime.weekday(.wide).month(.abbreviated).day())
        }
    }

    @ViewBuilder
    private func content(wide: Bool, columns: Int, width: CGFloat) -> some View {
        switch dashboard.page {
        case .caldash:
            if wide {
                HStack(alignment: .top, spacing: design.spacing) {
                    month.frame(maxWidth: .infinity)
                    VStack(spacing: 7) {
                        if dashboard.showTaskPanel {
                            panelSwitcher([.agenda, .tasks], selection: $widePanel)
                        }
                        if widePanel == .tasks && dashboard.showTaskPanel { taskPanel }
                        else { upcoming }
                    }.frame(width: width > 1100 ? 340 : 280)
                }
            } else {
                VStack(spacing: 7) {
                    panelSwitcher(dashboard.showTaskPanel ? [.calendar, .agenda, .tasks] : [.calendar, .agenda],
                                  selection: $compactPanel,
                                  fallback: .calendar)
                    switch visibleCompactPanel {
                    case .calendar: month
                    case .agenda: upcoming
                    case .tasks: taskPanel
                    }
                }
            }
        case .month: month
        case .nextDays: timeline(start: dashboard.timeline, count: columns)
        case .schedule:
            ScheduleBoard(dashboard: dashboard) { selection = .entry($0) }
        case .perCalendar:
            PerCalendarBoard(dashboard: dashboard) { selection = .entry($0) }
        }
    }

    private func panelSwitcher(_ panels: [CompactPanel], selection: Binding<CompactPanel>,
                               fallback: CompactPanel = .agenda) -> some View {
        let current = panels.contains(selection.wrappedValue) ? selection.wrappedValue : fallback
        return HStack(spacing: 2) {
            ForEach(panels, id: \.self) { panel in
                Button {
                    selection.wrappedValue = panel
                } label: {
                    Text(panel.title)
                        .font(.subheadline.weight(current == panel ? .semibold : .regular))
                        .frame(maxWidth: .infinity, minHeight: 40)
                        .background(current == panel ? AnyShapeStyle(.background) : AnyShapeStyle(.clear), in: Capsule())
                        .contentShape(Rectangle())
                }
                .buttonStyle(.plain)
                .accessibilityAddTraits(current == panel ? .isSelected : [])
            }
        }
        .padding(2)
        .background(.primary.opacity(0.08), in: Capsule())
        .accessibilityElement(children: .contain)
        .accessibilityLabel("Caldash panel")
    }

    private var month: some View {
        MonthBoard(dashboard: dashboard, open: { selection = .entry($0) }, openDay: { selection = .day($0) })
    }

    private var taskPanel: some View {
        TasksBoard(dashboard: dashboard, open: { selection = .task($0) }, settings: { settings = true })
    }

    /// The Caldash side panel: the schedule for the next five days, as on Android.
    private var upcoming: some View {
        ScheduleBoard(dashboard: dashboard, days: 5, filtered: true) { selection = .entry($0) }
    }

    private func timeline(start: Date, count: Int) -> some View {
        TimelineBoard(dashboard: dashboard, start: start, count: count) { selection = .entry($0) }
    }

    @ViewBuilder private func forecast(_ date: Date) -> some View {
        if weatherEnabled, let forecast = dashboard.weather.snapshot?.forecast(for: date) {
            WeatherMark(symbol: forecast.symbol, text: forecast.temperatureText(fahrenheit: dashboard.preferences.fahrenheit))
                .font(.caption)
        }
    }
}

private struct ReminderQuery: Equatable {
    let ids: Set<String>
    let revision: Int
}

private struct AlertSchedule: Equatable {
    let plan: AlertPlan
    let window: Int
    let revision: Int
}

private struct EventChanges: Equatable {
    let query: EventQuery
    let revision: Int
}
