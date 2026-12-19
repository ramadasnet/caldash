import Foundation

/// A verified, unrevoked in-app purchase the user owns.
struct OwnedPurchase: Equatable {
    let productID: String
    let purchaseDate: Date
}

/// PRO access from the purchases the user owns. PRO is the paid non-consumable `caldash_pro`.
/// The free non-consumable `caldash_trial` ("7-day Trial") unlocks PRO for seven days from its purchase,
/// as App Store Review Guideline 3.1.1 allows for apps without subscriptions.
struct ProStatus: Equatable {
    static let proProductID = "caldash_pro"
    static let trialProductID = "caldash_trial"
    static let productIDs = [proProductID, trialProductID]
    static let trialDays = 7
    static let trialLength: TimeInterval = Double(trialDays) * 86400

    enum Phase: Equatable {
        /// PRO was bought.
        case pro
        /// The free trial runs until `ends`.
        case trial(ends: Date)
        /// The free trial ended at `ended` and PRO was not bought.
        case trialEnded(Date)
        /// Neither PRO nor the trial was ever started.
        case free
    }

    var purchased = false
    /// When the trial was "bought", or nil when it was never started.
    var trialStart: Date? = nil

    init(purchased: Bool = false, trialStart: Date? = nil) {
        self.purchased = purchased
        self.trialStart = trialStart
    }

    /// Other product IDs are ignored. The earliest trial purchase counts, so a restore can't restart the trial.
    init(purchases: some Sequence<OwnedPurchase>) {
        for purchase in purchases {
            switch purchase.productID {
            case Self.proProductID: purchased = true
            case Self.trialProductID: trialStart = min(trialStart ?? purchase.purchaseDate, purchase.purchaseDate)
            default: break
            }
        }
    }

    var trialEnd: Date? { trialStart.map { $0.addingTimeInterval(Self.trialLength) } }

    /// The trial can be started once, and only before PRO is bought.
    var canStartTrial: Bool { !purchased && trialStart == nil }

    func unlocked(at date: Date) -> Bool {
        switch phase(at: date) {
        case .pro, .trial: true
        case .trialEnded, .free: false
        }
    }

    func phase(at date: Date) -> Phase {
        if purchased { return .pro }
        guard let end = trialEnd else { return .free }
        return date < end ? .trial(ends: end) : .trialEnded(end)
    }
}
