import EventKit
import EventKitUI
import SwiftUI

enum DashboardSelection: Identifiable {
    case entry(DayEntry), task(ReminderItem), day(Date)
    var id: String {
        switch self {
        case .entry(let entry): "entry:" + entry.id
        case .task(let task): "task:" + task.id
        case .day(let date): "day:\(date.timeIntervalSinceReferenceDate)"
        }
    }
}

struct TasksBoard: View {
    let dashboard: Dashboard
    let open: (ReminderItem) -> Void
    let settings: () -> Void
    @Environment(\.dashboardDesign) private var design

    var body: some View {
        ScrollView {
            LazyVStack(alignment: .leading, spacing: design.spacing) {
                if dashboard.tasks.isEmpty {
                    ContentUnavailableView {
                        Label(dashboard.chosenLists.isEmpty ? "No Reminders lists selected" : "You’re all caught up",
                              systemImage: "checklist")
                    } actions: {
                        if dashboard.chosenLists.isEmpty { Button("Choose Reminders lists", action: settings).dashboardButton() }
                    }
                }
                ForEach(dashboard.tasks) { task in
                    HStack(spacing: 10) {
                        let tint = design.tint(dashboard.color(for: task.sourceID))
                        if dashboard.preferences.allowReminderCompletion && dashboard.chosenLists.contains(where: { $0.id == task.sourceID && $0.writable }) {
                            Button {
                                dashboard.agenda.toggleCompletion(of: task)
                            } label: {
                                Image(systemName: task.completed ? "checkmark.circle.fill" : "circle").foregroundStyle(tint)
                                    .frame(minWidth: 36, minHeight: 38)
                            }
                            .buttonStyle(.plain)
                            .accessibilityLabel(task.completed ? "Mark incomplete" : "Mark complete")
                        } else {
                            Image(systemName: task.completed ? "checkmark.circle.fill" : "circle").foregroundStyle(tint)
                                .accessibilityHidden(true)
                        }
                        Button { open(task) } label: {
                            HStack {
                                VStack(alignment: .leading, spacing: 3) {
                                    Text(task.title).strikethrough(task.completed)
                                        .font(.system(size: 15 * design.scale, weight: .medium, design: design.typography))
                                    Text(dashboard.title(for: task.sourceID)).font(.caption).foregroundStyle(.secondary)
                                }
                                Spacer(minLength: 2)
                                OverdueMark(dashboard: dashboard, task: task)
                                if let due = task.due {
                                    Text(due.formatted(.dateTime.month(.abbreviated).day()))
                                        .font(.caption).foregroundStyle(.secondary)
                                }
                            }.frame(maxWidth: .infinity, alignment: .leading).contentShape(Rectangle())
                        }.buttonStyle(.plain)
                    }
                    .padding(.vertical, 6)
                }
            }.padding(12)
        }
        .dashboardSurface()
    }
}

struct OverdueMark: View {
    let dashboard: Dashboard
    let task: ReminderItem
    var short = false
    var body: some View {
        let days = DashboardRules.overdue(task, today: dashboard.today, calendar: dashboard.calendar)
        if days > 0 {
            HStack(spacing: 2) {
                if !short { Image(systemName: "clock") }
                Text(days, format: .number)
            }
                .font(.caption2.weight(.semibold)).foregroundStyle(.primary)
                .padding(.horizontal, 3).background(.orange.opacity(0.27), in: Capsule())
                .accessibilityElement(children: .ignore)
                .accessibilityLabel(days == 1 ? Text("1 day overdue") : Text("\(days) days overdue"))
        }
    }
}

struct DetailView: View {
    let dashboard: Dashboard
    let selection: DashboardSelection
    let edit: (DayEntry) -> Void
    @Environment(\.dismiss) private var dismiss
    @Environment(\.dashboardDesign) private var design
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    /// Entries opened from a day list are pushed, so the system Back button returns to that day.
    @State private var path: [DayEntry] = []
    /// The task last marked complete here; the sheet then shows it done for a moment and fades out.
    @State private var completedTask: String?
    @State private var fading = false
    var body: some View {
        NavigationStack(path: $path) {
            page { content }
                .navigationDestination(for: DayEntry.self) { entry in
                    page { entryDetails(entry) }
                }
        }
        .opacity(fading ? 0 : 1)
        .task(id: closingTask) { await closeAfterCompletion() }
        // Going back from a pushed task to its day cancels the pending close, which would close the whole sheet.
        .onChange(of: path) {
            completedTask = nil
            fading = false
        }
    }

    /// The task completed here while it is still done, so marking it incomplete again cancels the close.
    private var closingTask: String? {
        completedTask.flatMap { id in dashboard.agenda.reminders.first { $0.id == id }?.completed == true ? id : nil }
    }

    private func closeAfterCompletion() async {
        guard let taskID = closingTask, (try? await Task.sleep(for: .seconds(2))) != nil, closingTask == taskID else { return }
        if dashboard.preferences.animates && !reduceMotion {
            withAnimation(.easeOut(duration: 0.35)) { fading = true }
            guard (try? await Task.sleep(for: .seconds(0.35))) != nil, closingTask == taskID else {
                fading = false
                return
            }
        }
        dismiss()
    }

    private func page<Content: View>(@ViewBuilder _ content: () -> Content) -> some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 15) {
                content()
            }
            .frame(maxWidth: 620, alignment: .leading)
            .padding(20)
            .dashboardSurface()
            .padding(16)
            .frame(maxWidth: .infinity)
        }
        .navigationTitle("Details")
        .navigationBarTitleDisplayMode(.inline)
        .toolbar { ToolbarItem(placement: .confirmationAction) { Button("Done") { dismiss() } } }
        .background { DashboardBackdrop() }
    }

    @ViewBuilder private var content: some View {
        switch selection {
        case .entry(let event):
            entryDetails(event)
        case .task(let task):
            taskDetails(task)
        case .day(let date):
            Text(date.formatted(date: .complete, time: .omitted)).font(.system(.title2, design: design.typography, weight: .bold))
            let items = dashboard.filteredEvents.filter { $0.occurs(on: date, calendar: dashboard.calendar) }
            if items.isEmpty { Text("Nothing scheduled").foregroundStyle(.secondary) }
            ForEach(items) { item in
                EntryRow(dashboard: dashboard, entry: item) { path.append($0) }
            }
        }
    }

    @ViewBuilder private func entryDetails(_ entry: DayEntry) -> some View {
        if let task = entry.reminder { taskDetails(task) }
        else { eventDetails(entry) }
    }

    @ViewBuilder private func eventDetails(_ snapshot: DayEntry) -> some View {
        if let event = DashboardRules.liveEvent(snapshot.id, in: dashboard.agenda.events) {
            headline(event.title, source: event.sourceID)
            if event.allDay {
                let last = event.end.addingTimeInterval(-1)
                if dashboard.calendar.isDate(event.start, inSameDayAs: last) {
                    Label(event.start.formatted(date: .complete, time: .omitted), systemImage: "calendar")
                } else {
                    Text(dateRange(from: event.start, to: max(event.start, last), includeTime: false))
                }
                Text("All day").foregroundStyle(.secondary)
            } else {
                Text(dateRange(from: event.start, to: event.end, includeTime: true))
            }
            if let location = event.location, !location.isEmpty { Label(location, systemImage: "location") }
            if !event.allDay { alerts(event) }
            notes(event.notes, event.url)
            if dashboard.preferences.allowEventEditing,
               dashboard.chosenCalendars.contains(where: { $0.id == event.sourceID && $0.writable }) {
                Button("Edit in Calendar", systemImage: "pencil") { edit(event) }.dashboardButton(prominent: true)
            }
        } else {
            ContentUnavailableView("Event no longer available", systemImage: "calendar.badge.exclamationmark")
        }
    }

    /// The event's own alerts or, when it has none, the Caldash lead times (only while event alerts are on).
    @ViewBuilder private func alerts(_ event: DayEntry) -> some View {
        let defaults = dashboard.preferences.eventAlerts(for: event.sourceID) ? dashboard.preferences.leadTimes.filter { $0 > 0 } : []
        let minutes = event.alertMinutes.isEmpty ? defaults : event.alertMinutes
        if !minutes.isEmpty {
            Label {
                VStack(alignment: .leading, spacing: 2) {
                    ForEach(minutes, id: \.self) { Text(alertText($0)) }
                    if event.alertMinutes.isEmpty {
                        Text("Caldash default times").font(.footnote).foregroundStyle(.secondary)
                    }
                }
            } icon: { Image(systemName: "bell") }
            .accessibilityElement(children: .combine)
        }
    }

    private func alertText(_ minutes: Int) -> String {
        guard minutes > 0 else { return String(localized: "At start of event") }
        let formatter = DateComponentsFormatter()
        formatter.allowedUnits = [.day, .hour, .minute]
        formatter.unitsStyle = .full
        let amount = formatter.string(from: TimeInterval(minutes * 60)) ?? "\(minutes)"
        return String(localized: "\(amount) before")
    }

    private func dateRange(from start: Date, to end: Date, includeTime: Bool) -> String {
        let formatter = DateIntervalFormatter()
        formatter.dateStyle = .medium
        formatter.timeStyle = includeTime ? .short : .none
        return formatter.string(from: start, to: end)
    }

    @ViewBuilder private func taskDetails(_ task: ReminderItem) -> some View {
        let item = dashboard.agenda.reminders.first { $0.id == task.id } ?? task
        headline(item.title, source: item.sourceID)
        HStack {
            if let due = item.due { Label(due.formatted(date: .complete, time: .omitted), systemImage: "calendar") }
            else { Label("No due date", systemImage: "calendar") }
            OverdueMark(dashboard: dashboard, task: item)
        }
        if item.completed { Label("Completed", systemImage: "checkmark.circle.fill") }
        notes(item.notes, item.url)
        if dashboard.preferences.allowReminderCompletion,
           dashboard.chosenLists.contains(where: { $0.id == item.sourceID && $0.writable }) {
            Button {
                completedTask = item.completed ? nil : item.id
                dashboard.agenda.toggleCompletion(of: item)
            } label: {
                Label(item.completed ? "Mark incomplete" : "Mark complete", systemImage: "checkmark.circle")
            }.dashboardButton(prominent: true)
        }
    }

    private func headline(_ title: String, source: String) -> some View {
        VStack(alignment: .leading, spacing: 7) {
            Text(title.isEmpty ? String(localized: "Untitled") : title)
                .font(.system(.largeTitle, design: design.typography, weight: .bold))
                .accessibilityAddTraits(.isHeader)
            // Only the dot uses the calendar colour; light colours such as yellow are unreadable as text.
            Label {
                Text(dashboard.title(for: source)).foregroundStyle(.secondary)
            } icon: {
                Image(systemName: "circle.fill").foregroundStyle(Color(rgb: dashboard.color(for: source)))
            }
            .font(.subheadline)
        }
    }

    @ViewBuilder private func notes(_ text: String?, _ url: URL?) -> some View {
        if let text, !text.isEmpty { Text(text).textSelection(.enabled) }
        if let url, ["https", "http"].contains(url.scheme?.lowercased() ?? "") { Link("Open link", destination: url) }
    }
}

struct EventEditor: UIViewControllerRepresentable {
    let store: EKEventStore
    let event: EKEvent
    let done: () -> Void

    func makeCoordinator() -> Coordinator { Coordinator(done: done) }
    func makeUIViewController(context: Context) -> EKEventEditViewController {
        let editor = EKEventEditViewController()
        editor.eventStore = store
        editor.event = event
        editor.editViewDelegate = context.coordinator
        return editor
    }
    func updateUIViewController(_ uiViewController: EKEventEditViewController, context: Context) {}

    final class Coordinator: NSObject, EKEventEditViewDelegate {
        let done: () -> Void
        init(done: @escaping () -> Void) { self.done = done }
        func eventEditViewController(_ controller: EKEventEditViewController, didCompleteWith action: EKEventEditViewAction) {
            done()
        }
    }
}
