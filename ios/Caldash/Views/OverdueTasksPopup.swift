import SwiftUI

private struct OverdueTasksPopup: View {
    @Environment(\.dashboardDesign) private var design
    let tasks: [ReminderItem]
    let dismiss: @MainActor () -> Void

    var body: some View {
        VStack(spacing: 16) {
            Image(systemName: "checklist")
                .font(.title)
                .foregroundStyle(design.accent)
                .accessibilityHidden(true)
            Text("Overdue Tasks")
                .font(.system(.largeTitle, design: design.typography, weight: .semibold))
                .accessibilityAddTraits(.isHeader)
            ScrollView {
                VStack(alignment: .leading, spacing: 12) {
                    ForEach(tasks) { task in
                        VStack(alignment: .leading, spacing: 2) {
                            Text(task.title)
                                .font(.system(.headline, design: design.typography))
                            if let due = task.due {
                                Text(due, format: .dateTime.month().day())
                                    .font(.subheadline)
                                    .foregroundStyle(.secondary)
                            }
                        }
                    }
                }
                .frame(maxWidth: .infinity, alignment: .leading)
            }
            .frame(maxHeight: 300)
            Button("Dismiss") { dismiss() }
                .dashboardButton(prominent: true)
                .keyboardShortcut(.cancelAction)
        }
        .padding(24)
        .frame(maxWidth: 540)
        .dashboardSurface(glass: true)
        .padding(16)
    }
}

extension View {
    @MainActor
    func overdueTaskReminder(_ alerts: EventAlerts) -> some View {
        allowsHitTesting(alerts.taskReminder == nil)
            .accessibilityHidden(alerts.taskReminder != nil)
            .overlay {
                if let reminder = alerts.taskReminder {
                    ZStack {
                        Color.black.opacity(0.38).ignoresSafeArea().accessibilityHidden(true)
                        OverdueTasksPopup(tasks: reminder.tasks, dismiss: alerts.dismissTaskReminder)
                    }
                }
            }
    }
}
