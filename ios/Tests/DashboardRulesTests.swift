import Foundation
import XCTest
@testable import Caldash

final class DashboardRulesTests: XCTestCase {
    private var calendar: Calendar {
        var result = Calendar(identifier: .gregorian)
        result.timeZone = TimeZone(secondsFromGMT: 0)!
        result.firstWeekday = 2
        return result
    }

    func testMonthGridStartsOnConfiguredWeekdayAndHasSixWeeks() {
        let days = calendar.monthGrid(date(14))
        XCTAssertEqual(days.count, 42)
        XCTAssertEqual(calendar.component(.weekday, from: days[0]), 2)
        XCTAssertTrue(days.contains(date(1)))
    }

    func testEntriesByDayPreservesOrderAcrossMidnightAndOmitsEmptyDays() {
        let overnight = event("late", start: date(13, 23), end: date(15, 1))
        let holiday = event("holiday", start: date(14), end: date(15), allDay: true)
        let next = event("next", start: date(17), end: date(17, 2))
        let grouped = DashboardRules.entriesByDay([holiday, overnight, next], days: [date(14), date(15), date(16)], calendar: calendar)
        XCTAssertEqual(grouped, [date(14): [holiday, overnight], date(15): [overnight]])
    }

    func testFocusUsesLastTimedEventAndIgnoresReminders() {
        let timed = event("concert", start: date(14, 18), end: date(14, 20))
        XCTAssertEqual(DashboardRules.focusedDay(now: date(14, 19), events: [timed], calendar: calendar), date(14))
        let task = reminder("todo")
        let taskEntry = DashboardRules.calendarEntry(task, focus: date(14), calendar: calendar)
        XCTAssertEqual(DashboardRules.focusedDay(now: date(14, 20), events: [timed, taskEntry], calendar: calendar), date(15))
    }

    func testOpenTasksDueByTodayHoldFocus() {
        let timed = event("concert", start: date(14, 9), end: date(14, 10))
        let overdue = [reminder("old", due: date(12))]
        XCTAssertEqual(DashboardRules.focusedDay(now: date(14, 18), events: [timed], tasks: overdue, calendar: calendar), date(14))
        let dueToday = [reminder("today", due: date(14, 12))]
        XCTAssertEqual(DashboardRules.focusedDay(now: date(14, 23), events: [], tasks: dueToday, calendar: calendar), date(14))
        // Done, undated and future tasks still let the focus move on.
        let other = [reminder("done", due: date(12), completed: true, completedAt: date(13)), reminder("anytime"),
                     reminder("later", due: date(15))]
        XCTAssertEqual(DashboardRules.focusedDay(now: date(14, 18), events: [timed], tasks: other, calendar: calendar), date(15))
    }

    func testAllDayEventHoldsFocusUntilNinePM() {
        let allDay = event("holiday", start: date(14), end: date(15), allDay: true)
        XCTAssertEqual(DashboardRules.focusedDay(now: date(14, 20), events: [allDay], calendar: calendar), date(14))
        XCTAssertEqual(DashboardRules.focusedDay(now: date(14, 21), events: [allDay], calendar: calendar), date(15))
    }

    func testAllDayEndNormalizesInclusiveAndExclusiveDates() {
        let start = date(14)
        let nextDay = date(15)
        XCTAssertEqual(DashboardRules.allDayEnd(start: start, end: nextDay.addingTimeInterval(-1), calendar: calendar), nextDay)
        XCTAssertEqual(DashboardRules.allDayEnd(start: start, end: nextDay, calendar: calendar), nextDay)
        let nextWeek = date(21)
        XCTAssertEqual(DashboardRules.allDayEnd(start: start, end: nextWeek.addingTimeInterval(-1), calendar: calendar), nextWeek)
        XCTAssertEqual(DashboardRules.allDayEnd(start: start, end: nextWeek, calendar: calendar), nextWeek)
    }

    func testTaskHorizonSortingAndOverduePlacement() {
        let tasks = [reminder("done", due: date(12), completed: true, completedAt: date(13)), reminder("later", due: date(16)),
                     reminder("old", due: date(12)), reminder("anytime"), reminder("tomorrow", due: date(15, 18))]
        let shown = DashboardRules.reminders(tasks, now: date(14), horizon: 1, calendar: calendar)
        XCTAssertEqual(shown.map(\.id), ["anytime", "old", "tomorrow", "done"])
        XCTAssertEqual(DashboardRules.overdue(shown[1], today: date(14), calendar: calendar), 2)
        XCTAssertEqual(DashboardRules.overdue(shown[3], today: date(14), calendar: calendar), 0)
        XCTAssertEqual(DashboardRules.calendarEntry(shown[1], focus: date(15), calendar: calendar).start, date(15))
        XCTAssertEqual(DashboardRules.calendarEntry(shown[3], focus: date(15), calendar: calendar).start, date(12))
    }

    func testCalendarTasksSortWithAllDayEvents() {
        let events = [event("meeting", start: date(14, 9), end: date(14, 10)),
                      event("holiday", start: date(14), end: date(15), allDay: true),
                      event("tomorrow", start: date(15, 8), end: date(15, 9))]
        let tasks = [reminder("pay bills", due: date(14, 12)), reminder("buy milk", due: date(14))]
        let entries = DashboardRules.calendarEntries(events: events, tasks: tasks, focus: date(14), calendar: calendar)
        XCTAssertEqual(entries.map(\.title), ["holiday", "buy milk", "pay bills", "meeting", "tomorrow"])
    }

    func testOnlyRecentlyCompletedTasksStayVisible() {
        let tasks = [reminder("recent", completed: true, completedAt: date(12, 9)),
                     reminder("stale", completed: true, completedAt: date(12, 9).addingTimeInterval(-1)),
                     reminder("undated", completed: true), reminder("open", due: date(1))]
        let shown = DashboardRules.reminders(tasks, now: date(14, 9), horizon: 0, calendar: calendar)
        XCTAssertEqual(shown.map(\.id), ["open", "recent"])
        XCTAssertEqual(DashboardRules.completedCutoff(now: date(14, 9)), date(12, 9))
    }

    func testEventQueryRangesMergeOverlapsAndStayUnderFourYears() {
        let today = date(14)..<date(20)
        let overlapping = date(18)..<date(25)
        let far = calendar.date(byAdding: .year, value: 10, to: date(1))!
        let distant = far..<calendar.addDays(42, to: far)
        let ranges = DashboardRules.queryRanges([distant, overlapping, today], calendar: calendar)
        XCTAssertEqual(ranges, [date(14)..<date(25), distant])

        let wide = date(1)..<calendar.date(byAdding: .year, value: 7, to: date(1))!
        let chunks = DashboardRules.queryRanges([wide], calendar: calendar)
        XCTAssertEqual(chunks.count, 3)
        XCTAssertEqual(chunks.first?.lowerBound, wide.lowerBound)
        XCTAssertEqual(chunks.last?.upperBound, wide.upperBound)
        XCTAssertTrue(zip(chunks, chunks.dropFirst()).allSatisfy { $0.upperBound == $1.lowerBound })
        XCTAssertTrue(chunks.allSatisfy { calendar.date(byAdding: .year, value: 4, to: $0.lowerBound)! > $0.upperBound })
    }

    func testLiveEventFollowsEditsAndReportsRemovals() {
        let moved = DayEntry(id: "abc:200", sourceID: "calendar", title: "Moved", start: date(14), end: date(15), allDay: false)
        XCTAssertEqual(DashboardRules.liveEvent("abc:100", in: [moved])?.title, "Moved")
        let repeats = DayEntry(id: "abc:300", sourceID: "calendar", title: "Again", start: date(15), end: date(16), allDay: false)
        XCTAssertNil(DashboardRules.liveEvent("abc:100", in: [moved, repeats]))
        XCTAssertEqual(DashboardRules.liveEvent("abc:300", in: [moved, repeats])?.title, "Again")
        XCTAssertNil(DashboardRules.liveEvent("gone:100", in: [moved]))
    }

    func testQuietHoursAcrossMidnightAndAlertExclusions() {
        var settings = Preferences()
        settings.quietHours = true
        let early = event("breakfast", start: date(15, 8), end: date(15, 9))
        let late = event("late", start: date(14, 23), end: date(15))
        let holiday = event("holiday", start: date(15), end: date(16), allDay: true)
        let plan = AlertPlan(events: [early, late, holiday], preferences: settings)
        XCTAssertTrue(DashboardRules.isQuiet(date(15, 6), preferences: settings, calendar: calendar))
        XCTAssertFalse(DashboardRules.isQuiet(date(15, 7), preferences: settings, calendar: calendar))
        XCTAssertEqual(plan.triggers(after: date(14, 19), calendar: calendar).map(\.title), ["breakfast", "breakfast", "breakfast"])
    }

    func testCalendarAlertsOverrideGlobalSettings() throws {
        var settings = Preferences()
        settings.quietHours = true
        settings.alertSound = true
        settings.setAlerts(CalendarAlerts(alertSound: true, sound: .kalimba, quietHours: false), for: "kids")
        settings.setAlerts(CalendarAlerts(eventAlerts: false), for: "work")
        let kids = DayEntry(id: "kids", sourceID: "kids", title: "Kids", start: date(15, 6), end: date(15, 7), allDay: false)
        let work = DayEntry(id: "work", sourceID: "work", title: "Work", start: date(15, 10), end: date(15, 11), allDay: false)
        let home = event("home", start: date(15, 6), end: date(15, 7))
        let alerts = AlertPlan(events: [kids, work, home], preferences: settings).triggers(after: date(15, 4), calendar: calendar)
        // Kids ignores the global quiet hours with its own sound, work has no alerts, home stays quiet before 7:00.
        XCTAssertEqual(alerts.map(\.id), ["caldash.event.kids.60", "caldash.event.kids.30", "caldash.event.kids.5"])
        XCTAssertEqual(Set(alerts.map(\.sound)), [.kalimba])
        XCTAssertEqual(settings.sound(for: "home"), .chime)
        // A calendar can have alerts while they are off globally.
        settings.eventAlerts = false
        XCTAssertFalse(settings.anyEventAlerts(in: ["kids", "work", "home"]))
        settings.setAlerts(CalendarAlerts(eventAlerts: true), for: "work")
        XCTAssertTrue(settings.anyEventAlerts(in: ["kids", "work", "home"]) && settings.eventAlerts(for: "work") && !settings.eventAlerts(for: "home"))
        // Overrides of calendars that are no longer chosen are ignored.
        XCTAssertFalse(settings.anyEventAlerts(in: ["kids", "home"]))
        // Back to all defaults removes the override.
        settings.setAlerts(CalendarAlerts(), for: "work")
        XCTAssertEqual(settings.calendarAlerts.map { Set($0.keys) }, ["kids"])
        // Settings saved before per-calendar alerts still decode.
        var old = try JSONSerialization.jsonObject(with: JSONEncoder().encode(Preferences())) as! [String: Any]
        old.removeValue(forKey: "calendarAlerts")
        XCTAssertNoThrow(try JSONDecoder().decode(Preferences.self, from: JSONSerialization.data(withJSONObject: old)))
    }

    func testEventAlertsReplaceLeadTimes() {
        var own = event("own", start: date(15, 10), end: date(15, 11))
        own.alertMinutes = [10, 0]
        let plain = event("plain", start: date(15, 12), end: date(15, 13))
        let plan = AlertPlan(events: [own, plain], preferences: Preferences())
        XCTAssertEqual(plan.triggers(after: date(15, 8), calendar: calendar).map(\.id), [
            "caldash.event.own.10", "caldash.event.own.0",
            "caldash.event.plain.60", "caldash.event.plain.30", "caldash.event.plain.5",
        ])
    }

    func testNewForegroundAlertBatchReplacesUnshownReminders() {
        let first = UpcomingAlert(id: "first", title: "First", fire: date(14, 8), minutes: 5)
        let old = UpcomingAlert(id: "old", title: "Old", fire: date(14, 8), minutes: 60)
        let next = UpcomingAlert(id: "next", title: "Next", fire: date(14, 9), minutes: 5)
        let last = UpcomingAlert(id: "last", title: "Last", fire: date(14, 9), minutes: 30)
        var queue = ForegroundAlertQueue()
        queue.replace(with: [old, first])
        XCTAssertEqual(queue.next(), first)
        queue.replace(with: [last, next])
        XCTAssertEqual(queue.next(), next)
        XCTAssertEqual(queue.next(), last)
        XCTAssertNil(queue.next())
    }

    func testTimelineClustersOnlyOverlappingEvents() {
        let items = [event("a", start: date(14, 8), end: date(14, 10)),
                     event("b", start: date(14, 9), end: date(14, 10)),
                     event("c", start: date(14, 10), end: date(14, 11))]
        let placed = TimelinePlacement.place(items)
        XCTAssertEqual(placed.map(\.column), [0, 1, 0])
        XCTAssertEqual(placed.map(\.columns), [2, 2, 1])
    }

    func testTimelineUsesRenderedBoundsForBackToBackChips() {
        let items = [event("a", start: date(14, 8), end: date(14, 9)),
                     event("b", start: date(14, 9), end: date(14, 10)),
                     event("c", start: date(14, 10), end: date(14, 11))]
        let placed = TimelinePlacement.place(items) { event in
            let start = event.start.timeIntervalSince(self.date(14, 8)) / 360
            return (start, start + 20)
        }
        XCTAssertEqual(placed.map(\.column), [0, 1, 0])
        XCTAssertEqual(placed.map(\.columns), [2, 2, 2])
    }

    func testScreenModesIgnoreAllDayEventsAndUseTouchWindow() {
        let allDay = event("holiday", start: date(14), end: date(15), allDay: true)
        let meeting = event("meeting", start: date(14, 12), end: date(14, 13))
        let now = date(14, 14)
        XCTAssertFalse(DashboardRules.keepsScreenOn(now: now, lastTouch: date(14, 13), events: [allDay, meeting], mode: .smart))
        XCTAssertTrue(DashboardRules.keepsScreenOn(now: now, lastTouch: now.addingTimeInterval(-100), events: [], mode: .batterySaver))
        XCTAssertTrue(DashboardRules.keepsScreenOn(now: now, lastTouch: date(14), events: [], mode: .always))
    }

    func testWeatherForecastMatchesLocalDay() {
        // Both sides use the device time zone, so the day key lookup matches whatever zone the test machine uses.
        let day = DayWeather(date: WeatherSnapshot.dayKey(date(14, 12)), low: 10, high: 22, symbol: "cloud.rain.fill")
        let snapshot = WeatherSnapshot(temperature: 16, symbol: "sun.max.fill", days: [day], fetchedAt: date(14))
        XCTAssertEqual(snapshot.forecast(for: date(14, 12))?.high, 22)
        XCTAssertNil(snapshot.forecast(for: date(16, 12)))
        XCTAssertEqual(day.temperatureText(fahrenheit: true, compact: true), "72°")
    }

    func testForecastDayKeyKeepsLocationDayWhenDeviceZoneTrails() {
        // WeatherKit days start at midnight where the forecast is: 14 August in Berlin is 13 August 22:00 UTC.
        let berlinMidnight = date(13, 22)
        let newYork = TimeZone(identifier: "America/New_York")!
        XCTAssertEqual(WeatherSnapshot.dayKey(berlinMidnight, timeZone: newYork), "2026-08-13")
        XCTAssertEqual(WeatherSnapshot.forecastDayKey(berlinMidnight, timeZone: newYork), "2026-08-14")
        // A device ahead of the location, and one in the same zone, keep the day as well.
        let newYorkMidnight = date(14, 4)
        XCTAssertEqual(WeatherSnapshot.forecastDayKey(newYorkMidnight, timeZone: TimeZone(identifier: "Europe/Berlin")!), "2026-08-14")
        XCTAssertEqual(WeatherSnapshot.forecastDayKey(newYorkMidnight, timeZone: newYork), "2026-08-14")
    }

    private func date(_ day: Int, _ hour: Int = 0) -> Date {
        calendar.date(from: DateComponents(year: 2026, month: 8, day: day, hour: hour))!
    }

    private func event(_ title: String, start: Date, end: Date, allDay: Bool = false) -> DayEntry {
        DayEntry(id: title, sourceID: "calendar", title: title, start: start, end: end, allDay: allDay)
    }

    private func reminder(_ title: String, due: Date? = nil, completed: Bool = false, completedAt: Date? = nil) -> ReminderItem {
        ReminderItem(id: title, sourceID: "list", title: title, due: due, completed: completed, completedAt: completedAt)
    }
}
