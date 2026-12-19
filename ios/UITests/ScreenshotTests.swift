import StoreKitTest
import XCTest

/// App Store screenshots of the demo dashboard (`-CaldashDemo`, debug builds only).
/// Each PNG is attached to the test result and, when the test runner gets `CALDASH_SCREENSHOTS`
/// (pass `TEST_RUNNER_CALDASH_SCREENSHOTS=<dir>` to xcodebuild), also written to that folder.
/// iPad screenshots are taken in landscape (the workflow turns the PNGs upright), iPhone screenshots in portrait.
final class ScreenshotTests: XCTestCase {
    override func setUp() {
        continueAfterFailure = false
    }

    @MainActor func testDashboard() {
        capture("01-caldash")
    }

    @MainActor func testNextDaysStarlight() {
        capture("02-next-days", page: "nextDays", theme: "starlight")
    }

    @MainActor func testScheduleDark() {
        capture("03-schedule", page: "schedule", appearance: "dark")
    }

    @MainActor func testMonthPaper() {
        capture("04-month", page: "month", theme: "paper")
    }

    @MainActor func testProScreen() throws {
        // Serves both in-app purchases from Caldash.storekit, so the screen shows the trial and the local price.
        let session = try SKTestSession(configurationFileNamed: "Caldash")
        session.resetToDefaultState()
        session.disableDialogs = true
        session.clearTransactions()
        let app = launch(extra: ["-CaldashDemoPaywall"])
        XCTAssertTrue(app.navigationBars["Caldash PRO"].waitForExistence(timeout: 30))
        // Gives StoreKit time to load the products and their local prices.
        sleep(4)
        save("05-pro", app)
    }

    @MainActor private func capture(_ name: String, page: String? = nil, theme: String? = nil, appearance: String? = nil) {
        var extra: [String] = []
        if let page { extra += ["-CaldashDemoPage", page] }
        if let theme { extra += ["-CaldashDemoTheme", theme] }
        if let appearance { extra += ["-CaldashDemoAppearance", appearance] }
        let app = launch(extra: extra)
        XCTAssertTrue(app.buttons["Settings"].waitForExistence(timeout: 30))
        // Lets the sample events, weather and layout settle after the launch animation.
        sleep(3)
        save(name, app)
    }

    @MainActor private func launch(extra: [String]) -> XCUIApplication {
        XCUIDevice.shared.orientation = UIDevice.current.userInterfaceIdiom == .pad ? .landscapeLeft : .portrait
        let app = XCUIApplication()
        app.launchArguments = ["-CaldashDemo"] + extra
        app.launch()
        return app
    }

    @MainActor private func save(_ name: String, _ app: XCUIApplication) {
        let screenshot = XCUIScreen.main.screenshot()
        let device = UIDevice.current.userInterfaceIdiom == .pad ? "ipad" : "iphone"
        let attachment = XCTAttachment(screenshot: screenshot)
        attachment.name = "\(device)-\(name)"
        attachment.lifetime = .keepAlways
        add(attachment)
        guard let folder = ProcessInfo.processInfo.environment["CALDASH_SCREENSHOTS"], !folder.isEmpty else { return }
        let directory = URL(fileURLWithPath: folder, isDirectory: true)
        do {
            try FileManager.default.createDirectory(at: directory, withIntermediateDirectories: true)
            try screenshot.pngRepresentation.write(to: directory.appendingPathComponent("\(device)-\(name).png"))
        } catch {
            XCTFail("Could not save \(name): \(error)")
        }
    }
}
