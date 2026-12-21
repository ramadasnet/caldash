import CoreLocation
import Foundation
import Observation
import UIKit
import WeatherKit

@MainActor @Observable
final class WeatherService: NSObject, @preconcurrency CLLocationManagerDelegate {
    @ObservationIgnored private let manager = CLLocationManager()
    @ObservationIgnored private var coordinates: CLLocationCoordinate2D?
    @ObservationIgnored private var locationRequestPending = false
    @ObservationIgnored private var nextLocationAttempt = Date.distantPast
    @ObservationIgnored private var unknownLocationFailures = 0
    @ObservationIgnored private var nextAttributionAttempt = Date.distantPast
    @ObservationIgnored private var attributionFailures = 0
    #if DEBUG
    @ObservationIgnored private var demo = false
    #endif
    private var cached = UserDefaults.standard.data(forKey: "weather.cache").flatMap {
        try? JSONDecoder().decode(WeatherSnapshot.self, from: $0)
    }
    private(set) var error: String?
    /// Apple Weather mark and legal link, which WeatherKit requires the app to show.
    private(set) var attribution: WeatherAttribution?
    var snapshot: WeatherSnapshot? {
        guard let cached, Date.now.timeIntervalSince(cached.fetchedAt) < 6 * 3600 else { return nil }
        return cached
    }

    override init() {
        super.init()
        manager.desiredAccuracy = kCLLocationAccuracyKilometer
        manager.delegate = self
    }

    #if DEBUG
    /// Demo mode shows sample weather and never asks for location or calls WeatherKit.
    func showDemo(_ snapshot: WeatherSnapshot) {
        demo = true
        cached = snapshot
    }
    #endif

    func run() async {
        #if DEBUG
        if demo { return }
        #endif
        var nextRefresh = Date.distantPast
        while !Task.isCancelled {
            await loadAttributionIfNeeded()
            if nextRefresh <= .now {
                let delay = await refreshIfNeeded()
                nextRefresh = .now.addingTimeInterval(delay)
            }
            // A missing attribution is retried on its own schedule, without refreshing the weather early.
            let wake = attribution == nil ? min(nextRefresh, nextAttributionAttempt) : nextRefresh
            do { try await Task.sleep(for: .seconds(max(1, wake.timeIntervalSinceNow))) } catch { return }
        }
    }

    /// WeatherKit requires its attribution next to the data, so a failed fetch is retried (30 s, doubling up to 1 h).
    private func loadAttributionIfNeeded() async {
        guard attribution == nil, nextAttributionAttempt <= .now else { return }
        do {
            attribution = try await WeatherKit.WeatherService.shared.attribution
            attributionFailures = 0
        } catch {
            let delay = min(3600, 30 * pow(2, Double(min(attributionFailures, 7))))
            attributionFailures += 1
            nextAttributionAttempt = .now.addingTimeInterval(delay)
        }
    }

    private func refreshIfNeeded() async -> Double {
        if let cached, Date.now.timeIntervalSince(cached.fetchedAt) < 3600 {
            return max(1, 3600 - Date.now.timeIntervalSince(cached.fetchedAt))
        }
        switch manager.authorizationStatus {
        case .notDetermined:
            manager.requestWhenInUseAuthorization()
            return 5
        case .denied, .restricted:
            locationRequestPending = false
            coordinates = nil
            error = String(localized: "Allow location access in Settings to show weather.")
            return 60
        case .authorizedAlways, .authorizedWhenInUse:
            if coordinates == nil {
                let wait = nextLocationAttempt.timeIntervalSinceNow
                if wait > 0 { return wait }
                if !locationRequestPending {
                    locationRequestPending = true
                    manager.requestLocation()
                }
                return 5
            }
        @unknown default: return 60
        }
        guard let coordinates else { return 5 }
        do {
            let weather = try await Self.fetch(coordinates)
            try Task.checkCancellation()
            cached = weather
            error = nil
            self.coordinates = nil
            UserDefaults.standard.set(try? JSONEncoder().encode(weather), forKey: "weather.cache")
            return 3600
        } catch {
            // Ask for a fresh location on the next attempt instead of reusing a possibly stale fix.
            self.coordinates = nil
            if !Task.isCancelled { self.error = error.localizedDescription }
            return 900
        }
    }

    func locationManager(_ manager: CLLocationManager, didUpdateLocations locations: [CLLocation]) {
        locationRequestPending = false
        nextLocationAttempt = .distantPast
        unknownLocationFailures = 0
        coordinates = locations.last?.coordinate
    }

    func locationManager(_ manager: CLLocationManager, didFailWithError error: Error) {
        locationRequestPending = false
        // A fix is often unavailable just after launch, so retry soon (15 s, doubling up to 15 min).
        if (error as? CLError)?.code == .locationUnknown {
            let delay = min(900, 15 * pow(2, Double(min(unknownLocationFailures, 6))))
            unknownLocationFailures += 1
            nextLocationAttempt = .now.addingTimeInterval(delay)
            if delay >= 900 { self.error = error.localizedDescription }
            return
        }
        unknownLocationFailures = 0
        nextLocationAttempt = .now.addingTimeInterval(900)
        self.error = error.localizedDescription
    }

    /// Asks WeatherKit for current conditions and six days of forecast. Coordinates are rounded to about 1 km first.
    private nonisolated static func fetch(_ coordinates: CLLocationCoordinate2D) async throws -> WeatherSnapshot {
        let location = CLLocation(latitude: (coordinates.latitude * 100).rounded() / 100,
                                  longitude: (coordinates.longitude * 100).rounded() / 100)
        let (current, daily) = try await WeatherKit.WeatherService.shared.weather(for: location, including: .current, .daily)
        let days = daily.forecast.prefix(6).map { day in
            DayWeather(date: WeatherSnapshot.forecastDayKey(day.date), low: celsius(day.lowTemperature),
                       high: celsius(day.highTemperature), symbol: filled(day.symbolName))
        }
        return WeatherSnapshot(temperature: celsius(current.temperature), symbol: filled(current.symbolName),
                               days: Array(days), fetchedAt: .now)
    }

    private nonisolated static func celsius(_ value: Measurement<UnitTemperature>) -> Double {
        value.converted(to: .celsius).value
    }

    /// WeatherKit names outline symbols; the filled variant, where one exists, shows the multicolour rendering.
    private nonisolated static func filled(_ symbol: String) -> String {
        UIImage(systemName: symbol + ".fill") == nil ? symbol : symbol + ".fill"
    }
}
