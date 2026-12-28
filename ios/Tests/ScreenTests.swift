#if canImport(UIKit)
import UIKit
import XCTest
@testable import Caldash

/// `Dashboard` and the idle timer, which only exist in the app that hosts these tests.
final class ScreenTests: XCTestCase {
    @MainActor func testScreenStaysOnUnlessAwayOrInTheBackground() async {
        let dashboard = Dashboard.shared
        func staysOn(isActive: Bool = true) -> Bool {
            dashboard.now = .now
            dashboard.lastTouch = dashboard.now
            dashboard.updateScreen(isActive: isActive)
            return UIApplication.shared.isIdleTimerDisabled
        }
        await dashboard.handleIntegration(.home)
        XCTAssertTrue(staysOn())
        XCTAssertFalse(staysOn(isActive: false))
        // Coming back to the app counts as a touch, which must not end Away.
        await dashboard.handleIntegration(.away)
        XCTAssertFalse(staysOn())
        await dashboard.handleIntegration(.home)
        XCTAssertTrue(staysOn())
    }
}
#endif
