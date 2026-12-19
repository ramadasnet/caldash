import EventKit
import SwiftUI
import UIKit
import WeatherKit

struct SettingsView: View {
    @Bindable var dashboard: Dashboard
    @Environment(\.dismiss) private var dismiss
    @Environment(\.openURL) private var openURL
    @Environment(\.colorScheme) private var colorScheme
    @State private var lead = 15
    @State private var paywall = false
    private let glass = DashboardDesign()

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 18) {
                    intro
                    sources(title: "Calendars", icon: "calendar", entity: .event)
                    sources(title: "Reminders", icon: "checklist", entity: .reminder)
                    layout
                    reminders
                    weather
                    pro
                }
                .padding(20)
                .frame(maxWidth: 680)
                .frame(maxWidth: .infinity)
            }
            .background { DashboardBackdrop() }
            .navigationTitle("Settings")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar { ToolbarItem(placement: .confirmationAction) { Button("Done") { dismiss() } } }
        }
        .overdueTaskReminder(dashboard.alerts)
        .environment(\.dashboardDesign, glass)
        .task { await dashboard.pro.loadProductsIfNeeded() }
        .alert(item: Binding(get: { dashboard.alerts.popup }, set: { value in
            if value == nil, let id = dashboard.alerts.popup?.id { dashboard.alerts.dismiss(id) }
        })) { notice in
            Alert(title: Text(notice.title), message: Text(notice.body), dismissButton: .default(Text("Dismiss")) {
                dashboard.alerts.dismiss(notice.id)
            })
        }
    }

    private var intro: some View {
        VStack(alignment: .leading, spacing: 6) {
            Label("CALDASH", systemImage: "calendar.day.timeline.left")
                .font(.caption.weight(.semibold)).tracking(2)
                .foregroundStyle(Color(rgb: 0x397F73))
            Text("Your dashboard").font(.largeTitle.bold())
            Text("Bring your household’s calendars and lists together.")
                .font(.callout).foregroundStyle(.secondary)
        }
        .padding(.vertical, 5)
        .accessibilityElement(children: .combine)
    }

    private func card<Content: View>(_ title: LocalizedStringKey, icon: String, @ViewBuilder content: () -> Content) -> some View {
        VStack(alignment: .leading, spacing: 12) {
            Label(title, systemImage: icon).font(.headline)
                .accessibilityAddTraits(.isHeader)
            Divider()
            content()
        }
        .padding(16)
        .frame(maxWidth: .infinity, alignment: .leading)
        .dashboardSurface(glass: true)
    }

    private func sources(title: LocalizedStringKey, icon: String, entity: EKEntityType) -> some View {
        let tasks = entity == .reminder
        let options = tasks ? dashboard.agenda.lists : dashboard.agenda.calendars
        let status = tasks ? dashboard.agenda.reminderAccess : dashboard.agenda.calendarAccess
        let chosen = tasks ? dashboard.chosenLists : dashboard.chosenCalendars
        return card(title, icon: icon) {
            if status != .fullAccess {
                accessButton(entity, status: status)
            } else if options.isEmpty {
                Text(tasks ? "No Reminders lists found." : "No calendars found. Add an account in Settings.")
                    .foregroundStyle(.secondary)
            }
            ForEach(options) { source in
                HStack(spacing: 9) {
                    ColorPicker("Choose colour for \(source.title)", selection: Binding(
                        get: { Color(rgb: dashboard.color(for: source.id)) },
                        set: { dashboard.preferences.colors[source.id] = UIColor($0).rgbHex }
                    ), supportsOpacity: false)
                    .labelsHidden()
                    .contextMenu {
                        Button("Reset colour") { dashboard.preferences.colors.removeValue(forKey: source.id) }
                    }
                    Toggle(isOn: Binding(
                        get: { chosen.contains(where: { $0.id == source.id }) },
                        set: { dashboard.choose(source, tasks: tasks, enabled: $0) }
                    )) {
                        VStack(alignment: .leading, spacing: 2) {
                            Text(source.title)
                            Text(source.account).font(.caption).foregroundStyle(.secondary)
                        }
                    }
                }
            }
            if tasks {
                Divider()
                Toggle("Show Tasks panel", isOn: $dashboard.preferences.showTasks)
                Toggle("Show tasks on the calendar", isOn: $dashboard.preferences.tasksOnCalendar)
                Toggle("Allow completing tasks", isOn: $dashboard.preferences.allowReminderCompletion)
                Stepper("Due within \(dashboard.preferences.horizon) days", value: $dashboard.preferences.horizon, in: 1...365)
            } else {
                Toggle("Allow editing events", isOn: $dashboard.preferences.allowEventEditing)
                if let error = dashboard.agenda.error { Text(error).font(.footnote).foregroundStyle(.red) }
            }
        }
    }

    private func accessButton(_ entity: EKEntityType, status: EKAuthorizationStatus) -> some View {
        Button {
            if status == .notDetermined || status == .writeOnly {
                Task { await dashboard.agenda.request(entity) }
            } else if let url = URL(string: UIApplication.openSettingsURLString) {
                openURL(url)
            }
        } label: {
            Text(status == .notDetermined || status == .writeOnly ? "Allow full access" : "Manage access in Settings")
        }.buttonStyle(.glass)
    }

    private func menuPicker<Value: Hashable, Content: View>(_ title: LocalizedStringKey, selection: Binding<Value>,
                                                           @ViewBuilder content: () -> Content) -> some View {
        HStack {
            Text(title)
                .accessibilityHidden(true)
            Spacer()
            Picker(title, selection: selection, content: content)
                .pickerStyle(.menu)
                .labelsHidden()
        }
    }

    private var layout: some View {
        card("Appearance & display", icon: "sparkles") {
            menuPicker("Default view", selection: $dashboard.preferences.defaultPage) {
                ForEach(DashboardPage.allCases) { Text($0.title).tag($0) }
            }
            menuPicker("Theme", selection: $dashboard.preferences.theme) {
                Text("Glass").tag(DashboardTheme.glass)
                Text("Classic").tag(DashboardTheme.system)
                Text("Starlight").tag(DashboardTheme.starlight)
                Text("Paper").tag(DashboardTheme.paper)
            }
            menuPicker("Appearance", selection: $dashboard.preferences.appearance) {
                Text("System").tag(Appearance.system)
                Text("Light").tag(Appearance.light)
                Text("Dark").tag(Appearance.dark)
            }
            menuPicker("Dashboard text size", selection: $dashboard.preferences.textSize) {
                Text("Small").tag(DashboardTextSize.small)
                Text("Default").tag(DashboardTextSize.standard)
                Text("Large").tag(DashboardTextSize.large)
            }
            Toggle("Compact layout", isOn: $dashboard.preferences.compact)
            Toggle("Clock before date", isOn: $dashboard.preferences.inlineClock)
            Toggle("Show calendar labels", isOn: $dashboard.preferences.showLabels)
                .onChange(of: dashboard.preferences.showLabels) { _, shown in
                    if !shown { dashboard.preferences.hiddenLabels.removeAll() }
                }
            Toggle("Transitions and effects", isOn: $dashboard.preferences.motion)
            Toggle("Auto-hide view and settings buttons", isOn: $dashboard.preferences.autoHideControls)
            menuPicker("Keep screen on", selection: $dashboard.preferences.screenMode) {
                Text("Always on").tag(ScreenMode.always)
                Text("Smart").tag(ScreenMode.smart)
                Text("Battery saver").tag(ScreenMode.batterySaver)
            }
            Text("Caldash can keep the screen on only while it’s open. It can’t lock or wake your device.")
                .font(.footnote).foregroundStyle(.secondary)
            Toggle("Allow automation (Home / Away)", isOn: $dashboard.preferences.allowsAutomation)
            Text("Lets caldash://away and caldash://home links switch Caldash to Away or Home. Any app or website can open these links. Caldash actions in Shortcuts work without this.")
                .font(.footnote).foregroundStyle(.secondary)
        }
    }

    private var reminders: some View {
        card("Event alerts", icon: "bell") {
            Toggle("Event reminders", isOn: $dashboard.preferences.eventAlerts)
            // A calendar can turn its alerts on while they are off globally, and then uses the settings below.
            if dashboard.preferences.anyEventAlerts(in: dashboard.chosenCalendars.map(\.id)) {
                Text("Minutes before an event").font(.subheadline).foregroundStyle(.secondary)
                Text("Events with their own alerts in Calendar use those instead.")
                    .font(.footnote).foregroundStyle(.secondary)
                ForEach(dashboard.preferences.leadTimes, id: \.self) { minutes in
                    HStack {
                        Text("\(minutes) min")
                        Spacer()
                        Button(role: .destructive) {
                            dashboard.preferences.leadTimes.removeAll { $0 == minutes }
                        } label: { Image(systemName: "minus.circle").accessibilityLabel("Remove \(minutes)-minute reminder") }
                        .buttonStyle(.glass)
                    }
                }
                if dashboard.preferences.leadTimes.count < 4 {
                    HStack {
                        Stepper("\(lead) min", value: $lead, in: 1...1440)
                        Button("Add") {
                            dashboard.preferences.leadTimes.append(lead)
                            dashboard.preferences.leadTimes.sort(by: >)
                        }
                        .buttonStyle(.glass)
                        .disabled(dashboard.preferences.leadTimes.contains(lead))
                    }
                }
                Toggle("Play alert sound", isOn: $dashboard.preferences.alertSound)
                if dashboard.preferences.alertSound {
                    menuPicker("Sound", selection: $dashboard.preferences.sound) {
                        ForEach(ReminderSound.allCases) { Text($0.title).tag($0) }
                    }
                }
                Toggle("Quiet hours", isOn: $dashboard.preferences.quietHours)
                if dashboard.preferences.quietHours {
                    DatePicker("From", selection: clock($dashboard.preferences.quietStart), displayedComponents: .hourAndMinute)
                    DatePicker("Until", selection: clock($dashboard.preferences.quietEnd), displayedComponents: .hourAndMinute)
                }
                Button("Enable system notifications") {
                    Task {
                        await dashboard.alerts.requestPermission()
                        await dashboard.alerts.schedule(dashboard.alertPlan, calendar: dashboard.calendar)
                    }
                }.buttonStyle(.glass)
                if let message = dashboard.alerts.permissionMessage { Text(message).font(.footnote).foregroundStyle(.secondary) }
                Button("Show a test reminder") {
                    dashboard.alerts.test(sound: dashboard.preferences.alertSound ? dashboard.preferences.sound : nil)
                }.buttonStyle(.glass)
                Text("iOS Focus settings can silence system notifications.")
                    .font(.footnote).foregroundStyle(.secondary)
            }
            if !dashboard.chosenCalendars.isEmpty { calendarAlerts }
        }
    }

    /// Chosen calendars; each can override the global alerts, sound or quiet hours.
    private var calendarAlerts: some View {
        VStack(alignment: .leading, spacing: 10) {
            Divider()
            Text("Per calendar").font(.subheadline.weight(.semibold))
            Text("Change the alerts, sound or quiet hours of a single calendar. Default uses the settings above.")
                .font(.footnote).foregroundStyle(.secondary)
            ForEach(dashboard.chosenCalendars) { source in
                let alerts = Binding {
                    dashboard.preferences.alerts(for: source.id)
                } set: {
                    dashboard.preferences.setAlerts($0, for: source.id)
                }
                DisclosureGroup {
                    VStack(alignment: .leading, spacing: 10) {
                        menuPicker("Event reminders", selection: alerts.eventAlerts) {
                            Text("Default").tag(Bool?.none)
                            Text("On").tag(Bool?.some(true))
                            Text("Off").tag(Bool?.some(false))
                        }
                        menuPicker("Sound", selection: soundChoice(alerts)) {
                            Text("Default").tag(SoundChoice.standard)
                            Text("Off").tag(SoundChoice.off)
                            ForEach(ReminderSound.allCases) { Text($0.title).tag(SoundChoice.sound($0)) }
                        }
                        menuPicker("Quiet hours", selection: alerts.quietHours) {
                            Text("Default").tag(Bool?.none)
                            Text("Off").tag(Bool?.some(false))
                            Text("Own hours").tag(Bool?.some(true))
                        }
                        if alerts.wrappedValue.quietHours == true {
                            DatePicker("From", selection: clock(alerts.quietStart), displayedComponents: .hourAndMinute)
                            DatePicker("Until", selection: clock(alerts.quietEnd), displayedComponents: .hourAndMinute)
                        }
                    }
                    .padding(.top, 6)
                } label: {
                    HStack(spacing: 9) {
                        Circle().fill(Color(rgb: dashboard.color(for: source.id))).frame(width: 12, height: 12)
                        VStack(alignment: .leading, spacing: 2) {
                            Text(source.title)
                            Text(alerts.wrappedValue.isDefault ? "Default settings" : "Own settings")
                                .font(.caption).foregroundStyle(.secondary)
                        }
                    }
                }
            }
        }
    }

    private enum SoundChoice: Hashable {
        case standard, off, sound(ReminderSound)
    }

    /// Default follows the global sound, Off mutes the calendar, a sound plays only for it (and previews once picked).
    private func soundChoice(_ alerts: Binding<CalendarAlerts>) -> Binding<SoundChoice> {
        Binding {
            switch (alerts.wrappedValue.alertSound, alerts.wrappedValue.sound) {
            case (nil, _): .standard
            case (false?, _): .off
            case (true?, let sound): sound.map(SoundChoice.sound) ?? .standard
            }
        } set: { choice in
            switch choice {
            case .standard: alerts.wrappedValue.alertSound = nil; alerts.wrappedValue.sound = nil
            case .off: alerts.wrappedValue.alertSound = false; alerts.wrappedValue.sound = nil
            case .sound(let sound):
                alerts.wrappedValue.alertSound = true
                alerts.wrappedValue.sound = sound
                dashboard.alerts.preview(sound)
            }
        }
    }

    private func clock(_ value: Binding<Int>) -> Binding<Date> {
        Binding {
            dashboard.calendar.date(bySettingHour: value.wrappedValue / 60, minute: value.wrappedValue % 60,
                                    second: 0, of: .now) ?? .now
        } set: { date in
            value.wrappedValue = dashboard.calendar.component(.hour, from: date) * 60 + dashboard.calendar.component(.minute, from: date)
        }
    }

    private var weather: some View {
        card("Weather", icon: "cloud.sun") {
            Toggle("Show local weather and forecast", isOn: $dashboard.preferences.weather)
                .disabled(!dashboard.pro.unlocked)
            Toggle("Use Fahrenheit", isOn: $dashboard.preferences.fahrenheit)
            if !dashboard.pro.unlocked { Text("Weather is included with Caldash PRO.").foregroundStyle(.secondary) }
            if let error = dashboard.weather.error { Text(error).font(.footnote).foregroundStyle(.secondary) }
            if let attribution = dashboard.weather.attribution {
                Link(destination: attribution.legalPageURL) {
                    HStack(spacing: 6) {
                        AsyncImage(url: colorScheme == .dark ? attribution.combinedMarkDarkURL : attribution.combinedMarkLightURL) { image in
                            image.resizable().scaledToFit()
                        } placeholder: {
                            Text(attribution.serviceName)
                        }
                        .frame(height: 14)
                        Text("Data sources").font(.footnote)
                    }
                }
                .accessibilityLabel("\(attribution.serviceName) data sources")
            }
        }
    }

    private var pro: some View {
        card("Caldash PRO", icon: "star") {
            switch dashboard.pro.phase {
            case .pro:
                Label("PRO unlocked", systemImage: "checkmark.seal.fill")
            case .trial(let end):
                Label("Free trial active until \(end.formatted(date: .abbreviated, time: .shortened))", systemImage: "clock")
            case .trialEnded:
                Text("Your free trial ended. Unlock unlimited calendars and lists, plus weather.")
                    .foregroundStyle(.secondary)
            case .free:
                Text("Unlock unlimited calendars and lists, plus weather. Try it free for \(ProStatus.trialDays) days.")
                    .foregroundStyle(.secondary)
            }
            if !dashboard.pro.purchased {
                Button(dashboard.pro.status.canStartTrial ? "Try PRO free" : "Unlock PRO") { paywall = true }
                    .buttonStyle(.glassProminent)
            }
            Button("Restore purchases") { Task { await dashboard.pro.restore() } }.buttonStyle(.glass)
            if let message = dashboard.pro.message { Text(message).font(.footnote).foregroundStyle(.secondary) }
            #if DEBUG
            Toggle("Simulate PRO (debug builds only)", isOn: Bindable(dashboard.pro).simulatePro)
            #endif
        }
        .sheet(isPresented: $paywall) { ProPaywall(pro: dashboard.pro) }
    }
}
