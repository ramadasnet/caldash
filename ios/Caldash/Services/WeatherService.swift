import CoreLocation
import CryptoKit
import Foundation
import Observation

@MainActor @Observable
final class WeatherService: NSObject, @preconcurrency CLLocationManagerDelegate {
    private struct Configuration {
        let url: URL
        let client: String
        let key: String

        init?() {
            let bundle = Bundle.main
            guard let raw = bundle.object(forInfoDictionaryKey: "CaldashWeatherURL") as? String,
                  let url = URL(string: raw), url.scheme == "https",
                  let client = bundle.object(forInfoDictionaryKey: "CaldashWeatherClientID") as? String, !client.isEmpty,
                  let key = bundle.object(forInfoDictionaryKey: "CaldashWeatherKey") as? String, !key.isEmpty else { return nil }
            self.url = url
            self.client = client
            self.key = key
        }
    }

    private let config = Configuration()
    @ObservationIgnored private let manager = CLLocationManager()
    @ObservationIgnored private var coordinates: CLLocationCoordinate2D?
    @ObservationIgnored private var locationRequestPending = false
    @ObservationIgnored private var nextLocationAttempt = Date.distantPast
    @ObservationIgnored private var unknownLocationFailures = 0
    private var cached = UserDefaults.standard.data(forKey: "weather.cache").flatMap {
        try? JSONDecoder().decode(WeatherSnapshot.self, from: $0)
    }
    private(set) var error: String?

    var configured: Bool { config != nil }
    var snapshot: WeatherSnapshot? {
        guard let cached, Date.now.timeIntervalSince(cached.fetchedAt) < 6 * 3600 else { return nil }
        return cached
    }

    override init() {
        super.init()
        manager.desiredAccuracy = kCLLocationAccuracyKilometer
        manager.delegate = self
    }

    func run() async {
        guard let config else { return }
        while !Task.isCancelled {
            let delay = await refreshIfNeeded(config)
            do { try await Task.sleep(for: .seconds(delay)) } catch { return }
        }
    }

    private func refreshIfNeeded(_ config: Configuration) async -> Double {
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
            async let now = Self.fetch(config, endpoint: "now", coordinates: coordinates)
            async let forecast = Self.fetch(config, endpoint: "forecast", coordinates: coordinates)
            let weather = try await WeatherSnapshot.parse(current: now, forecast: forecast, fetchedAt: .now)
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

    private nonisolated static func fetch(_ config: Configuration, endpoint: String,
                                          coordinates: CLLocationCoordinate2D) async throws -> Data {
        guard var components = URLComponents(url: config.url.appending(path: endpoint), resolvingAgainstBaseURL: false) else {
            throw URLError(.badURL)
        }
        let locale = Locale(identifier: "en_US_POSIX")
        components.queryItems = [
            URLQueryItem(name: "lat", value: String(format: "%.2f", locale: locale, coordinates.latitude)),
            URLQueryItem(name: "lon", value: String(format: "%.2f", locale: locale, coordinates.longitude))
        ] + (endpoint == "forecast" ? [URLQueryItem(name: "days", value: "6")] : [])
        guard let url = components.url else { throw URLError(.badURL) }
        let path = components.percentEncodedPath + "?" + (components.percentEncodedQuery ?? "")
        func send(timestamp: Int) async throws -> (Data, HTTPURLResponse) {
            let message = Data("\(timestamp)\nGET\n\(path)".utf8)
            let tag = HMAC<SHA256>.authenticationCode(for: message, using: SymmetricKey(data: Data(config.key.utf8)))
            var request = URLRequest(url: url, timeoutInterval: 20)
            request.setValue(config.client, forHTTPHeaderField: "X-Client-Id")
            request.setValue(String(timestamp), forHTTPHeaderField: "X-Timestamp")
            request.setValue(tag.map { String(format: "%02x", $0) }.joined(), forHTTPHeaderField: "X-Signature")
            request.setValue("Ramadas.net / Caldash iOS", forHTTPHeaderField: "User-Agent")
            let (data, response) = try await URLSession.shared.data(for: request)
            guard let http = response as? HTTPURLResponse else { throw URLError(.badServerResponse) }
            return (data, http)
        }
        let timestamp = Int(Date.now.timeIntervalSince1970)
        var (data, response) = try await send(timestamp: timestamp)
        if [401, 403].contains(response.statusCode), let server = response.value(forHTTPHeaderField: "Date") {
            let formatter = DateFormatter()
            formatter.locale = locale
            formatter.dateFormat = "EEE, dd MMM yyyy HH:mm:ss zzz"
            if let reported = formatter.date(from: server), abs(reported.timeIntervalSince1970 - Double(timestamp)) > 30 {
                (data, response) = try await send(timestamp: Int(reported.timeIntervalSince1970))
            }
        }
        guard (200..<300).contains(response.statusCode) else { throw URLError(.badServerResponse) }
        return data
    }
}
