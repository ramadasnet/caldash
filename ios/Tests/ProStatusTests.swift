import Foundation
import XCTest
@testable import Caldash

final class ProStatusTests: XCTestCase {
    private let start = Date(timeIntervalSince1970: 1_800_000_000)
    private let day: TimeInterval = 86400

    private func trial(_ date: Date) -> OwnedPurchase {
        OwnedPurchase(productID: ProStatus.trialProductID, purchaseDate: date)
    }

    func testNothingOwnedIsTheFreeTierAndOffersTheTrial() {
        let status = ProStatus(purchases: [])
        XCTAssertEqual(status.phase(at: start), .free)
        XCTAssertFalse(status.unlocked(at: start))
        XCTAssertTrue(status.canStartTrial)
    }

    func testTrialUnlocksProForThirtyDaysFromItsPurchase() {
        let status = ProStatus(purchases: [trial(start)])
        let end = start.addingTimeInterval(30 * day)
        XCTAssertEqual(status.trialEnd, end)
        XCTAssertFalse(status.canStartTrial)
        XCTAssertTrue(status.unlocked(at: start))
        XCTAssertTrue(status.unlocked(at: end.addingTimeInterval(-1)))
        XCTAssertEqual(status.phase(at: start.addingTimeInterval(3 * day)), .trial(ends: end))
        XCTAssertFalse(status.unlocked(at: end))
        XCTAssertEqual(status.phase(at: end.addingTimeInterval(day)), .trialEnded(end))
    }

    /// The trial used to last 14 days. A trial started before the change that had ended runs again until day 30.
    func testAnEndedFourteenDayTrialResumesUntilDayThirty() {
        let status = ProStatus(purchases: [trial(start)])
        let end = start.addingTimeInterval(30 * day)
        XCTAssertEqual(status.phase(at: start.addingTimeInterval(20 * day)), .trial(ends: end))
        XCTAssertTrue(status.unlocked(at: start.addingTimeInterval(20 * day)))
        XCTAssertFalse(status.canStartTrial)
        XCTAssertEqual(status.phase(at: start.addingTimeInterval(31 * day)), .trialEnded(end))
    }

    func testThePaidPurchaseUnlocksProForGood() {
        let status = ProStatus(purchases: [trial(start), OwnedPurchase(productID: ProStatus.proProductID, purchaseDate: start)])
        XCTAssertEqual(status.phase(at: start.addingTimeInterval(365 * day)), .pro)
        XCTAssertTrue(status.unlocked(at: start.addingTimeInterval(365 * day)))
        XCTAssertFalse(status.canStartTrial)
    }

    func testTheEarliestTrialPurchaseCountsAndOtherProductsAreIgnored() {
        let status = ProStatus(purchases: [trial(start.addingTimeInterval(5 * day)), trial(start),
                                           OwnedPurchase(productID: "other", purchaseDate: start)])
        XCTAssertEqual(status.trialStart, start)
        XCTAssertFalse(status.purchased)
        XCTAssertTrue(status.unlocked(at: start.addingTimeInterval(8 * day)))
        XCTAssertFalse(status.unlocked(at: start.addingTimeInterval(30 * day)))
    }
}
