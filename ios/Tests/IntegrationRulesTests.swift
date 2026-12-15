import Foundation
import XCTest
@testable import Caldash

final class IntegrationRulesTests: XCTestCase {
    private let now = Date(timeIntervalSince1970: 1_800_000_000)
    private var calendar: Calendar {
        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = TimeZone(secondsFromGMT: 0)!
        return calendar
    }

    func testParsesTheThreeIntegrationURLs() {
        XCTAssertEqual(IntegrationAction(url: URL(string: "caldash://away")!), .away)
        XCTAssertEqual(IntegrationAction(url: URL(string: "caldash://home")!), .home)
        XCTAssertEqual(IntegrationAction(url: URL(string: "caldash://task-reminders")!), .taskReminders)
    }

    func testRejectsUnsupportedURLs() {
        for url in ["https://away", "caldash:away", "caldash://", "caldash://unknown",
                    "caldash://home/away", "caldash://home?extra=1", "caldash://home#away",
                    "caldash://user@home", "caldash://home:12"] {
            XCTAssertNil(IntegrationAction(url: URL(string: url)!), url)
        }
    }

    func testAwayAndHomeURLsNeedAutomationToBeAllowed() {
        var preferences = Preferences()
        XCTAssertFalse(preferences.allowsAutomation)
        XCTAssertFalse(IntegrationAction.away.acceptsURL(allowsAutomation: preferences.allowsAutomation))
        XCTAssertFalse(IntegrationAction.home.acceptsURL(allowsAutomation: preferences.allowsAutomation))
        XCTAssertTrue(IntegrationAction.taskReminders.acceptsURL(allowsAutomation: preferences.allowsAutomation))
        preferences.allowsAutomation = true
        XCTAssertTrue(IntegrationAction.away.acceptsURL(allowsAutomation: preferences.allowsAutomation))
        XCTAssertTrue(IntegrationAction.home.acceptsURL(allowsAutomation: preferences.allowsAutomation))
    }

    func testPreferencesSavedBeforeAutomationStillDecode() throws {
        var saved = try XCTUnwrap(JSONSerialization.jsonObject(with: JSONEncoder().encode(Preferences())) as? [String: Any])
        saved.removeValue(forKey: "automation")
        let decoded = try JSONDecoder().decode(Preferences.self, from: JSONSerialization.data(withJSONObject: saved))
        XCTAssertFalse(decoded.allowsAutomation)
    }

    func testAwaySuppressesForegroundAlertsAndHomeSkipsMissedAlerts() {
        var presence = IntegrationPresence()
        let lastCheck = now.addingTimeInterval(-10)
        XCTAssertEqual(presence.foregroundAlertStart(since: lastCheck), lastCheck)
        XCTAssertTrue(presence.apply(.away, now: lastCheck))
        XCTAssertTrue(presence.isAway)
        XCTAssertNil(presence.foregroundAlertStart(since: lastCheck))
        XCTAssertFalse(presence.apply(.away, now: now))
        XCTAssertTrue(presence.apply(.home, now: now))
        XCTAssertFalse(presence.isAway)
        XCTAssertEqual(presence.foregroundAlertStart(since: lastCheck), now)
        XCTAssertFalse(presence.apply(.home, now: now.addingTimeInterval(1)))
        XCTAssertEqual(presence.foregroundAlertStart(since: lastCheck), now)
    }

    func testTaskRemindersAreBlockedWhileAwayOrInGlobalQuietHours() {
        var preferences = Preferences()
        XCTAssertTrue(IntegrationPresence().permitsTaskReminders(now: now, preferences: preferences, calendar: calendar))
        XCTAssertFalse(IntegrationPresence(isAway: true).permitsTaskReminders(now: now, preferences: preferences, calendar: calendar))
        preferences.quietHours = true
        preferences.quietStart = preferences.quietEnd
        XCTAssertFalse(IntegrationPresence().permitsTaskReminders(now: now, preferences: preferences, calendar: calendar))
    }

    func testPopupIncludesOnlyOverdueIncompleteRemindersInSelectedLists() throws {
        let yesterday = calendar.addDays(-1, to: now)
        let oldest = reminder("oldest", due: calendar.addDays(-3, to: now))
        let recent = reminder("recent", due: yesterday)
        let tasks = [recent, reminder("done", due: yesterday, completed: true), reminder("today", due: now),
                     reminder("later", due: calendar.addDays(1, to: now)), reminder("undated", due: nil),
                     reminder("unselected", due: yesterday, list: "other"), oldest]
        let popup = try XCTUnwrap(OverdueTaskReminder(reminders: tasks, selectedLists: ["selected"], now: now, calendar: calendar))
        XCTAssertEqual(popup.tasks, [oldest, recent])
        XCTAssertNil(OverdueTaskReminder(reminders: tasks, selectedLists: [], now: now, calendar: calendar))
        XCTAssertNil(OverdueTaskReminder(reminders: [], selectedLists: ["selected"], now: now, calendar: calendar))
    }

    func testPopupExpiresAfterThirtyMinutesOrAtTheNextEventReminder() throws {
        let task = reminder("due", due: calendar.addDays(-1, to: now))
        let popup = try XCTUnwrap(OverdueTaskReminder(reminders: [task], selectedLists: ["selected"], now: now, calendar: calendar))
        XCTAssertEqual(popup.expiresAt, now.addingTimeInterval(1800))
        XCTAssertTrue(popup.remainsVisible(now: now.addingTimeInterval(1799), eventReminderDue: false))
        XCTAssertFalse(popup.remainsVisible(now: popup.expiresAt, eventReminderDue: false))
        XCTAssertFalse(popup.remainsVisible(now: now.addingTimeInterval(15), eventReminderDue: true))
    }

    private func reminder(_ id: String, due: Date?, completed: Bool = false, list: String = "selected") -> ReminderItem {
        ReminderItem(id: id, sourceID: list, title: id, due: due, completed: completed, completedAt: nil)
    }
}
