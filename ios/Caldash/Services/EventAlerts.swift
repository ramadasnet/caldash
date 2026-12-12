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
    private(set) var popup: AlertPopup?
    var permissionMessage: String?
    @ObservationIgnored private let center = UNUserNotificationCenter.current()
    @ObservationIgnored private var fired: [String: Date] = [:]
    @ObservationIgnored private var queue = ForegroundAlertQueue()
    @ObservationIgnored private var player: AVAudioPlayer?
    @ObservationIgnored private var latestSchedule = 0
    @ObservationIgnored private var presentation: Task<Void, Never>?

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
            if let sound = alert.sound {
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
        // Quiet hours depend on each alert's calendar.
        let quiet = { (alert: UpcomingAlert) in DashboardRules.isQuiet(now, preferences: plan.preferences, calendar: calendar, source: alert.source) }
        queue.removeAll(where: quiet)
        fired = fired.filter { now.timeIntervalSince($0.value) < 86400 }
        let due = plan.triggers(after: max(since, now.addingTimeInterval(-10)), calendar: calendar)
            .filter { $0.fire <= now && ($0.minutes == 0 || $0.eventStart > now) && fired[$0.id] == nil && !quiet($0) }
        guard !due.isEmpty else { return }
        for alert in due { fired[alert.id] = now }
        queue.replace(with: due)
        showNext()
    }

    /// Called by the alert button and by the alert binding when SwiftUI dismisses the popup; repeats are ignored.
    func dismiss(_ id: String) {
        guard popup?.id == id else { return }
        showNext()
    }

    func test(sound: ReminderSound?) {
        queue.replace(with: [])
        present(AlertPopup(id: UUID().uuidString, title: String(localized: "Test reminder"),
                           body: String(localized: "Family dinner starts in 5 minutes.")), sound: sound)
    }

    /// Plays `sound` once, e.g. when it is picked in Settings.
    func preview(_ sound: ReminderSound) {
        play(sound)
    }

    private func showNext() {
        guard let alert = queue.next() else {
            present(nil, sound: nil)
            return
        }
        present(AlertPopup(id: alert.id, title: String(localized: "Upcoming event"), body: message(alert)), sound: alert.sound)
    }

    /// SwiftUI only presents a new alert cleanly after the previous one is gone, so a replacement first clears
    /// `popup` and appears once the old alert has had time to dismiss.
    private func present(_ next: AlertPopup?, sound: ReminderSound?) {
        let replacing = popup != nil || presentation != nil
        presentation?.cancel()
        presentation = nil
        guard let next else {
            popup = nil
            return
        }
        guard replacing else {
            popup = next
            play(sound)
            return
        }
        popup = nil
        presentation = Task { [weak self] in
            try? await Task.sleep(for: .milliseconds(400))
            guard let self, !Task.isCancelled else { return }
            presentation = nil
            popup = next
            play(sound)
        }
    }

    private func message(_ alert: UpcomingAlert) -> String {
        let title = alert.title.isEmpty ? String(localized: "Event") : alert.title
        return alert.minutes == 0 ? String(localized: "\(title) starts now.")
            : String(localized: "\(title) starts in \(alert.minutes) minutes.")
    }

    private func play(_ sound: ReminderSound?) {
        guard let sound, let url = Bundle.main.url(forResource: sound.file, withExtension: "wav") else { return }
        player = try? AVAudioPlayer(contentsOf: url)
        player?.play()
    }
}
