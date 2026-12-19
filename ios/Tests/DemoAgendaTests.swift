#if DEBUG
import Foundation
import XCTest
@testable import Caldash

final class DemoAgendaTests: XCTestCase {
    private let now = Date(timeIntervalSince1970: 1_800_000_000)
    private var calendar: Calendar {
        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = TimeZone(secondsFromGMT: 0)!
        return calendar
    }

    func testSampleDataUsesOnlyTheDemoSources() {
        let calendarIDs = Set(DemoAgenda.calendars.map(\.id))
        let listIDs = Set(DemoAgenda.lists.map(\.id))
        let events = DemoAgenda.events(now: now, calendar: calendar)
        XCTAssertTrue(events.allSatisfy { calendarIDs.contains($0.sourceID) && $0.end > $0.start })
        XCTAssertEqual(Set(events.map(\.id)).count, events.count)
        XCTAssertTrue(DemoAgenda.reminders(now: now, calendar: calendar).allSatisfy { listIDs.contains($0.sourceID) })
    }

    func testTodayHasEventsAndTheForecastCoversTheComingDays() {
        let events = DemoAgenda.events(now: now, calendar: calendar)
        XCTAssertGreaterThanOrEqual(events.filter { $0.occurs(on: now, calendar: calendar) }.count, 3)
        let weather = DemoAgenda.weather(now: now, calendar: calendar)
        for day in 0..<6 {
            XCTAssertNotNil(weather.days.first { $0.date == WeatherSnapshot.dayKey(calendar.addDays(day, to: now), timeZone: calendar.timeZone) })
        }
    }

    func testPreferencesChooseEverySourceAndReadKnownLaunchValues() {
        let preferences = DemoAgenda.preferences(page: "schedule", theme: "starlight", appearance: "nonsense")
        XCTAssertEqual(preferences.calendars, Set(DemoAgenda.calendars.map(\.id)))
        XCTAssertEqual(preferences.reminderLists, Set(DemoAgenda.lists.map(\.id)))
        XCTAssertTrue(preferences.weather)
        XCTAssertFalse(preferences.eventAlerts)
        XCTAssertEqual(preferences.defaultPage, .schedule)
        XCTAssertEqual(preferences.theme, .starlight)
        XCTAssertEqual(preferences.appearance, .system)
    }
}
#endif
