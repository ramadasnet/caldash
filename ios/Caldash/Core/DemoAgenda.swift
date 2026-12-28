#if DEBUG
import Foundation

/// Sample calendars, events, reminders and weather around today, for App Store screenshots.
/// Debug builds launched with `-CaldashDemo` show them instead of EventKit data and never touch saved settings.
/// Optional launch arguments: `-CaldashDemoPage <DashboardPage>`, `-CaldashDemoTheme <DashboardTheme>`,
/// `-CaldashDemoAppearance <Appearance>`, `-CaldashDemoAutomation YES` to allow Home and Away links, and
/// `-CaldashDemoPaywall` to open the PRO screen on the free tier.
enum DemoAgenda {
    static let argument = "-CaldashDemo"
    static let paywallArgument = "-CaldashDemoPaywall"

    static let calendars = [
        source("family", "Family", 0x2A9D8F),
        source("school", "School", 0xE76F51),
        source("sports", "Sports", 0xF4A261),
        source("work", "Work", 0x457B9D),
        source("holidays", "Holidays", 0x8E7DBE, holiday: true)
    ]

    static let lists = [
        AgendaSource(id: "reminder:demo.home", title: "Home", account: "iCloud", color: 0x2A9D8F, writable: true, isHoliday: false),
        AgendaSource(id: "reminder:demo.groceries", title: "Groceries", account: "iCloud", color: 0xE9A23B, writable: true, isHoliday: false)
    ]

    /// Demo settings: every sample source chosen, labels and weather on, event alerts off, and the page, theme and appearance
    /// from the launch arguments when they name a known value.
    static func preferences(page: String?, theme: String?, appearance: String?) -> Preferences {
        var preferences = Preferences()
        preferences.calendars = Set(calendars.map(\.id))
        preferences.reminderLists = Set(lists.map(\.id))
        preferences.showLabels = true
        preferences.weather = true
        // No countdown popup may cover a screenshot.
        preferences.eventAlerts = false
        preferences.defaultPage = page.flatMap(DashboardPage.init(rawValue:)) ?? .caldash
        preferences.theme = theme.flatMap(DashboardTheme.init(rawValue:)) ?? .glass
        preferences.appearance = appearance.flatMap(Appearance.init(rawValue:)) ?? .system
        return preferences
    }

    /// Events from 10 days before to 40 days after `now`, sorted like `DeviceAgenda.refreshEvents`.
    static func events(now: Date, calendar: Calendar) -> [DayEntry] {
        let today = calendar.startOfDay(for: now)
        var entries: [DayEntry] = []
        func add(_ day: Int, _ source: String, _ title: String, at hour: Double, minutes: Int, location: String? = nil) {
            let start = calendar.addDays(day, to: today).addingTimeInterval(hour * 3600)
            entries.append(DayEntry(id: "demo:\(entries.count)", sourceID: "event:demo." + source, title: title,
                                    start: start, end: start.addingTimeInterval(Double(minutes) * 60), allDay: false,
                                    location: location))
        }
        func allDay(_ day: Int, _ source: String, _ title: String, days: Int = 1) {
            let start = calendar.addDays(day, to: today)
            entries.append(DayEntry(id: "demo:\(entries.count)", sourceID: "event:demo." + source, title: title,
                                    start: start, end: calendar.addDays(days, to: start), allDay: true))
        }
        for day in -10...40 {
            switch calendar.component(.weekday, from: calendar.addDays(day, to: today)) {
            case 2: add(day, "sports", "Swim practice", at: 17, minutes: 60, location: "City Pool")
            case 3: add(day, "work", "Team meeting", at: 9.5, minutes: 60)
            case 4: add(day, "school", "Piano lesson", at: 16.5, minutes: 45)
            case 6: add(day, "family", "Pizza night", at: 19, minutes: 90)
            case 7: add(day, "sports", "Football match", at: 10, minutes: 90, location: "Riverside Park")
            default: break
            }
        }
        add(0, "family", "Dentist – Emma", at: 15, minutes: 45, location: "Smile Dental")
        add(0, "family", "Grocery pickup", at: 18, minutes: 30)
        add(0, "work", "Project review", at: 11, minutes: 60)
        add(1, "school", "Parent-teacher meeting", at: 17.5, minutes: 30, location: "Oak Hill School")
        add(1, "family", "Yoga", at: 7, minutes: 60)
        allDay(2, "family", "Grandma’s birthday")
        add(2, "family", "Birthday dinner", at: 19, minutes: 120, location: "Bella Vista")
        allDay(3, "school", "Museum field trip")
        allDay(5, "family", "Weekend at the lake", days: 3)
        add(4, "family", "Dentist – Leo", at: 14, minutes: 45, location: "Smile Dental")
        add(9, "family", "Car service", at: 8.5, minutes: 60)
        add(12, "family", "Book club", at: 20, minutes: 90)
        allDay(16, "holidays", "Public holiday")
        add(18, "school", "School concert", at: 18, minutes: 90, location: "Oak Hill School")
        add(-3, "family", "Movie night", at: 20, minutes: 120)
        allDay(-6, "school", "Sports day")
        return entries.sorted { ($0.start, $0.end, $0.id) < ($1.start, $1.end, $1.id) }
    }

    static func reminders(now: Date, calendar: Calendar) -> [ReminderItem] {
        let today = calendar.startOfDay(for: now)
        func item(_ list: String, _ title: String, day: Int?, hour: Double = 9, completed: Bool = false) -> ReminderItem {
            let due = day.map { calendar.addDays($0, to: today).addingTimeInterval(hour * 3600) }
            return ReminderItem(id: "demo-reminder:\(list).\(title)", sourceID: "reminder:demo." + list, title: title,
                                due: due, completed: completed, completedAt: completed ? due : nil)
        }
        return [
            item("home", "Water the plants", day: -1),
            item("home", "Pack swim bag", day: 0, hour: 16),
            item("home", "Sign field trip form", day: 1),
            item("home", "Book summer camp", day: 4),
            item("home", "Call the plumber", day: -1, completed: true),
            item("groceries", "Milk", day: 0, hour: 17),
            item("groceries", "Bananas", day: 0, hour: 17),
            item("groceries", "Birthday candles", day: 1, hour: 17)
        ]
    }

    /// Mild sample weather for today and the next five days.
    static func weather(now: Date, calendar: Calendar) -> WeatherSnapshot {
        let symbols = ["sun.max.fill", "cloud.sun.fill", "cloud.rain.fill", "cloud.sun.fill", "sun.max.fill", "cloud.fill"]
        let days = symbols.enumerated().map { index, symbol in
            DayWeather(date: WeatherSnapshot.dayKey(calendar.addDays(index, to: now), timeZone: calendar.timeZone),
                       low: Double(11 + index % 3), high: Double(19 + (index * 2) % 5), symbol: symbol)
        }
        return WeatherSnapshot(temperature: 18, symbol: "sun.max.fill", days: days, fetchedAt: now)
    }

    private static func source(_ id: String, _ title: String, _ color: UInt32, holiday: Bool = false) -> AgendaSource {
        AgendaSource(id: "event:demo." + id, title: title, account: "iCloud", color: color, writable: true, isHoliday: holiday)
    }
}
#endif
