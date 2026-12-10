import Foundation

struct WeatherSnapshot: Codable {
    let temperature: Double
    let symbol: String
    let days: [DayWeather]
    let fetchedAt: Date

    func forecast(for date: Date) -> DayWeather? {
        let key = Self.dayKey(date)
        return days.first { $0.date == key }
    }

    func temperatureText(fahrenheit: Bool) -> String {
        Self.degrees(temperature, fahrenheit: fahrenheit)
    }

    /// The local calendar day of a date, as yyyy-MM-dd.
    static func dayKey(_ date: Date, timeZone: TimeZone = .autoupdatingCurrent) -> String {
        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = timeZone
        let parts = calendar.dateComponents([.year, .month, .day], from: date)
        return String(format: "%04d-%02d-%02d", parts.year ?? 0, parts.month ?? 0, parts.day ?? 0)
    }

    /// The day key of a forecast day that starts at midnight in the forecast location's time zone.
    /// Midday of that day falls on the same date on the device as long as the two zones are less than
    /// 12 hours apart, so the key no longer shifts when the device's zone trails the location's.
    static func forecastDayKey(_ start: Date, timeZone: TimeZone = .autoupdatingCurrent) -> String {
        dayKey(start.addingTimeInterval(12 * 3600), timeZone: timeZone)
    }

    fileprivate static func degrees(_ celsius: Double, fahrenheit: Bool) -> String {
        (fahrenheit ? celsius * 1.8 + 32 : celsius).formatted(.number.precision(.fractionLength(0))) + "°"
    }
}

struct DayWeather: Codable {
    let date: String
    let low: Double
    let high: Double
    let symbol: String

    func temperatureText(fahrenheit: Bool, compact: Bool = false) -> String {
        let maximum = WeatherSnapshot.degrees(high, fahrenheit: fahrenheit)
        return compact ? maximum : WeatherSnapshot.degrees(low, fahrenheit: fahrenheit) + " / " + maximum
    }
}
