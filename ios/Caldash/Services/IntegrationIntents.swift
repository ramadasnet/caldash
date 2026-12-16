import AppIntents
import Foundation

struct AwayIntent: AppIntent {
    static let title: LocalizedStringResource = "No One Is Home"

    @MainActor
    func perform() async throws -> some IntentResult {
        await Dashboard.shared.handleIntegration(.away)
        return .result()
    }
}

struct HomeIntent: AppIntent {
    static let title: LocalizedStringResource = "Someone Arrived Home"

    @MainActor
    func perform() async throws -> some IntentResult {
        await Dashboard.shared.handleIntegration(.home)
        return .result()
    }
}

struct TaskRemindersIntent: AppIntent {
    static let title: LocalizedStringResource = "Show Overdue Tasks"
    static let supportedModes: IntentModes = .foreground(.immediate)

    @MainActor
    func perform() async throws -> some IntentResult {
        await Dashboard.shared.handleIntegration(.taskReminders)
        return .result()
    }
}

struct CaldashShortcuts: AppShortcutsProvider {
    static var appShortcuts: [AppShortcut] {
        AppShortcut(intent: AwayIntent(), phrases: ["No one is home in \(.applicationName)"],
                    shortTitle: "No One Is Home", systemImageName: "house")
        AppShortcut(intent: HomeIntent(), phrases: ["Someone arrived home in \(.applicationName)"],
                    shortTitle: "Someone Arrived Home", systemImageName: "house.fill")
        AppShortcut(intent: TaskRemindersIntent(), phrases: ["Show overdue tasks in \(.applicationName)"],
                    shortTitle: "Show Overdue Tasks", systemImageName: "checklist")
    }
}
