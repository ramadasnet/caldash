import AVFoundation
import Observation
import UserNotifications

struct AlertPopup: Identifiable {
    let id: String
    let title: String
    let body: String
}

@MainActor @Observable
final class EventAlerts {
    static let shared = EventAlerts()
    var popup: AlertPopup?
    var permissionMessage: String?
    @ObservationIgnored private let center = UNUserNotificationCenter.current()
    @ObservationIgnored private var displayed: [String: Date] = [:]
    @ObservationIgnored private var player: AVAudioPlayer?
    @ObservationIgnored private var latestSchedule = 0

    func requestPermission() async {
        do {
            let allowed = try await center.requestAuthorization(options: [.alert, .sound, .badge])
            permissionMessage = allowed ? nil : String(localized: "Notifications are off. You can enable them in the Settings app.")
        } catch {
            permissionMessage = error.localizedDescription
        }
    }

    func schedule(_ plan: AlertPlan, calendar: Calendar) async {
        latestSchedule += 1
        let generation = latestSchedule
        let existing = await center.pendingNotificationRequests()
        let settings = await center.notificationSettings()
        guard generation == latestSchedule, !Task.isCancelled else { return }
        let now = Date()
        let enabled = [.authorized, .provisional, .ephemeral].contains(settings.authorizationStatus)
        let triggers = enabled ? Array(plan.triggers(after: now, calendar: calendar).prefix(60)) : []
        let identifiers = Set(triggers.map(\.id))
        let obsolete = existing.map(\.identifier).filter { $0.hasPrefix("caldash.event.") && !identifiers.contains($0) }
        center.removePendingNotificationRequests(withIdentifiers: obsolete)
        for alert in triggers {
            guard generation == latestSchedule, !Task.isCancelled else { return }
            let content = UNMutableNotificationContent()
            content.title = String(localized: "Upcoming event")
            content.body = message(alert)
            content.userInfo["caldashEvent"] = true
            if let sound = plan.sound {
                content.sound = UNNotificationSound(named: UNNotificationSoundName(rawValue: sound.file + ".wav"))
            }
            let trigger = UNTimeIntervalNotificationTrigger(timeInterval: max(1, alert.fire.timeIntervalSinceNow), repeats: false)
            do {
                try await center.add(UNNotificationRequest(identifier: alert.id, content: content, trigger: trigger))
            } catch {
                permissionMessage = error.localizedDescription
            }
        }
    }

    func tick(_ plan: AlertPlan, since: Date, now: Date, calendar: Calendar) {
        guard !DashboardRules.isQuiet(now, preferences: plan.preferences, calendar: calendar) else { return }
        displayed = displayed.filter { now.timeIntervalSince($0.value) < 86400 }
        for alert in plan.triggers(after: max(since, now.addingTimeInterval(-10)), calendar: calendar)
            where alert.fire <= now && displayed[alert.id] == nil {
            displayed[alert.id] = now
            if popup == nil {
                popup = AlertPopup(id: alert.id, title: String(localized: "Upcoming event"), body: message(alert))
                play(plan.sound)
            }
        }
    }

    func test(sound: ReminderSound?) {
        popup = AlertPopup(id: UUID().uuidString, title: String(localized: "Test reminder"),
                           body: String(localized: "Family dinner starts in 5 minutes."))
        play(sound)
    }

    private func message(_ alert: UpcomingAlert) -> String {
        let title = alert.title.isEmpty ? String(localized: "Event") : alert.title
        return String(localized: "\(title) starts in \(alert.minutes) minutes.")
    }

    private func play(_ sound: ReminderSound?) {
        guard let sound, let url = Bundle.main.url(forResource: sound.file, withExtension: "wav") else { return }
        player = try? AVAudioPlayer(contentsOf: url)
        player?.play()
    }
}
