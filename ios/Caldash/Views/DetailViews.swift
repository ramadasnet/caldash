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
                        if dashboard.chosenLists.isEmpty { Button("Choose Reminders lists", action: settings).buttonStyle(.glass) }
                    }
                }
                ForEach(dashboard.tasks) { task in
                    HStack(spacing: 10) {
                        let tint = design.tint(dashboard.color(for: task.sourceID))
                        if dashboard.preferences.allowReminderCompletion && dashboard.chosenLists.contains(where: { $0.id == task.sourceID && $0.writable }) {
                            Button {
                                if dashboard.agenda.setCompleted(task) {
                                    Task { await dashboard.agenda.refreshReminders(ids: Set(dashboard.chosenLists.map(\.id))) }
                                }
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
                .accessibilityLabel("\(days) days overdue")
        }
    }
}

struct DetailView: View {
    let dashboard: Dashboard
    let selection: DashboardSelection
    let edit: (DayEntry) -> Void
    @Environment(\.dismiss) private var dismiss
    @State private var selected: DashboardSelection?
    @State private var taskOverride: ReminderItem?
    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 15) {
                    content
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
    }

    @ViewBuilder private var content: some View {
        switch selected ?? selection {
        case .entry(let event):
            if let task = event.reminder { taskDetails(taskOverride ?? task) }
            else {
                headline(event.title, source: event.sourceID)
                if event.allDay {
                    let last = dashboard.calendar.addDays(-1, to: event.end)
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
                notes(event.notes, event.url)
                if dashboard.preferences.allowEventEditing,
                   dashboard.chosenCalendars.contains(where: { $0.id == event.sourceID && $0.writable }) {
                    Button("Edit in Calendar", systemImage: "pencil") { edit(event) }.buttonStyle(.glassProminent)
                }
            }
        case .task(let task):
            taskDetails(taskOverride ?? task)
        case .day(let date):
            Text(date.formatted(date: .complete, time: .omitted)).font(.system(.title2, design: .serif))
            let items = dashboard.filteredEvents.filter { $0.occurs(on: date, calendar: dashboard.calendar) }
            if items.isEmpty { Text("Nothing scheduled").foregroundStyle(.secondary) }
            ForEach(items) { item in
                EntryRow(dashboard: dashboard, entry: item) { selected = .entry($0) }
            }
        }
    }

    private func dateRange(from start: Date, to end: Date, includeTime: Bool) -> String {
        let formatter = DateIntervalFormatter()
        formatter.dateStyle = .medium
        formatter.timeStyle = includeTime ? .short : .none
        return formatter.string(from: start, to: end)
    }

    @ViewBuilder private func taskDetails(_ item: ReminderItem) -> some View {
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
                if dashboard.agenda.setCompleted(item) {
                    Task {
                        await dashboard.agenda.refreshReminders(ids: Set(dashboard.chosenLists.map(\.id)))
                        taskOverride = dashboard.agenda.reminders.first { $0.id == item.id }
                    }
                }
            } label: {
                Label(item.completed ? "Mark incomplete" : "Mark complete", systemImage: "checkmark.circle")
            }.buttonStyle(.glassProminent)
        }
    }

    private func headline(_ title: String, source: String) -> some View {
        VStack(alignment: .leading, spacing: 7) {
            Text(title.isEmpty ? String(localized: "Untitled") : title)
                .font(.system(.largeTitle, design: .serif))
                .accessibilityAddTraits(.isHeader)
            Label(dashboard.title(for: source), systemImage: "circle.fill")
                .font(.subheadline).foregroundStyle(Color(rgb: dashboard.color(for: source)))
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
