import Foundation

struct WeatherSnapshot: Codable {
    let temperature: Double
    let symbol: String
    let days: [DayWeather]
    let fetchedAt: Date

    func forecast(for date: Date) -> DayWeather? {
        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = .autoupdatingCurrent
        let parts = calendar.dateComponents([.year, .month, .day], from: date)
        let key = String(format: "%04d-%02d-%02d", parts.year ?? 0, parts.month ?? 0, parts.day ?? 0)
        return days.first { $0.date == key }
    }

    func temperatureText(fahrenheit: Bool) -> String {
        Self.degrees(temperature, fahrenheit: fahrenheit)
    }

    static func parse(current: Data, forecast: Data, fetchedAt: Date) throws -> Self {
        guard let current = try JSONSerialization.jsonObject(with: current) as? [String: Any],
              let temperature = number(current["temperature"]),
              let forecast = try JSONSerialization.jsonObject(with: forecast) as? [String: Any] else {
            throw URLError(.cannotParseResponse)
        }
        let days = (forecast["days"] as? [Any] ?? []).compactMap { raw -> DayWeather? in
            guard let day = raw as? [String: Any], let date = day["date"] as? String, date.count >= 10,
                  let low = number(day["temperatureMin"]), let high = number(day["temperatureMax"]) else { return nil }
            return DayWeather(date: String(date.prefix(10)), low: low, high: high, symbol: symbol(day, daylight: true))
        }
        return Self(temperature: temperature, symbol: symbol(current, daylight: current["isDay"] as? Bool ?? true),
                    days: days, fetchedAt: fetchedAt)
    }

    fileprivate static func degrees(_ celsius: Double, fahrenheit: Bool) -> String {
        (fahrenheit ? celsius * 1.8 + 32 : celsius).formatted(.number.precision(.fractionLength(0))) + "°"
    }

    private static func number(_ value: Any?) -> Double? {
        let result = value as? Double ?? (value as? String).flatMap(Double.init)
        return result?.isFinite == true ? result : nil
    }

    private static func symbol(_ weather: [String: Any], daylight: Bool) -> String {
        let clear = daylight ? "sun.max.fill" : "moon.stars.fill"
        let partial = daylight ? "cloud.sun.fill" : "cloud.moon.fill"
        switch weather["condition"] as? String {
        case "clear": return clear
        case "mostly-clear", "partly-cloudy": return partial
        case "cloudy": return "cloud.fill"
        case "fog": return "cloud.fog.fill"
        case "drizzle": return "cloud.drizzle.fill"
        case "rain", "heavy-rain": return "cloud.rain.fill"
        case "sleet", "snow", "heavy-snow": return "cloud.snow.fill"
        case "thunderstorm": return "cloud.bolt.rain.fill"
        default:
            let cover = number(weather["cloudCover"]) ?? 100
            return cover < 30 ? clear : cover < 70 ? partial : "cloud.fill"
        }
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
