import XCTest

/// Cold launches, `caldash://` links and trips to the background, on the demo dashboard (`-CaldashDemo`, debug builds only),
/// so nothing here needs an account, a permission or the network. An overdue sample task makes
/// `caldash://task-reminders` show its popup, except while Caldash is Away, which is otherwise invisible.
final class LifecycleTests: XCTestCase {
    @MainActor private var app: XCUIApplication { XCUIApplication() }
    @MainActor private var popup: XCUIElement { app.staticTexts["Water the plants"].firstMatch }

    override func setUp() {
        continueAfterFailure = false
    }

    @MainActor func testOverdueTasksLinkFromColdLaunchAndOverSettings() {
        openCold("task-reminders", arguments: ["-integration.isAway", "NO"])
        XCTAssertTrue(popup.waitForExistence(timeout: 30), "The link that launched the app was lost")
        goHome()
        app.activate()
        dismissPopup()

        tap(app.buttons["Settings"])
        let done = app.navigationBars["Settings"].buttons["Done"]
        XCTAssertTrue(done.waitForExistence(timeout: 10))
        goHome()
        open("task-reminders")
        dismissPopup()

        goHome()
        app.activate()
        tap(done)
        XCTAssertTrue(app.buttons["Settings"].wait(for: \.isHittable, toEqual: true, timeout: 10))
    }

    @MainActor func testOverdueTasksLinkOverProScreen() {
        let app = configured(["-integration.isAway", "NO", "-CaldashDemoPaywall"])
        app.launch()
        let done = app.navigationBars["Caldash PRO"].buttons["Done"]
        XCTAssertTrue(done.waitForExistence(timeout: 30))
        goHome()
        open("task-reminders")
        dismissPopup()
        XCTAssertTrue(done.wait(for: \.isHittable, toEqual: true, timeout: 10))
    }

    @MainActor func testAwayLinkIsIgnoredWhileAutomationIsOff() {
        openCold("away", arguments: ["-integration.isAway", "NO"])
        XCTAssertTrue(app.buttons["Settings"].waitForExistence(timeout: 30))
        open("task-reminders")
        dismissPopup()
    }

    @MainActor func testAwayLinkFromColdLaunchLastsUntilHomeLink() {
        let automation = ["-CaldashDemoAutomation", "YES"]
        openCold("away", arguments: automation + ["-integration.isAway", "NO"])
        XCTAssertTrue(app.buttons["Settings"].waitForExistence(timeout: 30))
        openCold("task-reminders", arguments: automation)
        XCTAssertTrue(app.buttons["Settings"].waitForExistence(timeout: 30))
        XCTAssertFalse(popup.waitForExistence(timeout: 2), "Away was lost, or didn't stop the overdue tasks popup")

        open("home")
        open("task-reminders")
        dismissPopup()
    }

    @MainActor private func configured(_ arguments: [String]) -> XCUIApplication {
        let app = app
        app.launchArguments = ["-CaldashDemo"] + arguments
        return app
    }

    /// Launches the app through a link, as a tap on it in another app does while Caldash isn't running.
    @MainActor private func openCold(_ link: String, arguments: [String]) {
        let app = configured(arguments)
        app.terminate()
        XCTAssertTrue(app.wait(for: .notRunning, timeout: 10))
        app.open(URL(string: "caldash://\(link)")!)
    }

    /// Opens a link in the already-running app, as another app or Shortcut does.
    @MainActor private func open(_ link: String) {
        XCUIDevice.shared.system.open(URL(string: "caldash://\(link)")!)
    }

    @MainActor private func goHome() {
        XCUIDevice.shared.press(.home)
        XCTAssertTrue(app.wait(for: .runningBackground, timeout: 10))
    }

    /// The popup must be on top: under a sheet its button exists on the covered dashboard, not on the sheet.
    @MainActor private func dismissPopup() {
        XCTAssertTrue(popup.waitForExistence(timeout: 10), "No overdue tasks popup")
        let deadline = Date().addingTimeInterval(10)
        var button: XCUIElement?
        while Date() < deadline {
            if let visible = app.buttons.matching(identifier: "Dismiss").allElementsBoundByIndex.first(where: \.isHittable) {
                button = visible
                break
            }
            RunLoop.current.run(until: Date().addingTimeInterval(0.1))
        }
        guard let button else {
            XCTFail("No hittable Dismiss button; popup is covered by another view")
            return
        }
        button.tap()
        XCTAssertTrue(popup.waitForNonExistence(timeout: 10))
    }

    @MainActor private func tap(_ element: XCUIElement) {
        XCTAssertTrue(element.wait(for: \.isHittable, toEqual: true, timeout: 10), "\(element) can't be tapped")
        element.tap()
    }
}
