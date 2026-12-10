import XCTest
@testable import Caldash

final class ColorContrastTests: XCTestCase {
    func testRatioMatchesWCAG() {
        XCTAssertEqual(ColorContrast.ratio(0x000000, 0xFFFFFF), 21, accuracy: 0.01)
        XCTAssertEqual(ColorContrast.ratio(0x00AA00, 0xFFFFFF), 3.11, accuracy: 0.01)
    }

    func testLegiblePicksTheHigherContrastText() {
        // Saturated green looks dark by weighted RGB but needs dark text by luminance.
        XCTAssertEqual(ColorContrast.legible(on: 0x00AA00, dark: 0x231F35), 0x231F35)
        XCTAssertEqual(ColorContrast.legible(on: 0x1E3A8A, dark: 0x231F35), 0xFFFFFF)
        for background: UInt32 in [0x00AA00, 0xFFEB3B, 0x1E3A8A, 0x00BCD4] {
            let text = ColorContrast.legible(on: background, dark: 0x231F35)
            XCTAssertGreaterThanOrEqual(ColorContrast.ratio(text, background), 4.5)
        }
    }

    func testLightStarlightButtonMeetsAA() {
        // Prominent buttons: white text on the light Starlight accent (Design.swift).
        XCTAssertGreaterThanOrEqual(ColorContrast.ratio(0xFFFFFF, 0x7554F8), 4.5)
        XCTAssertLessThan(ColorContrast.ratio(0xFFFFFF, 0x7C5CFC), 4.5)
    }
}
