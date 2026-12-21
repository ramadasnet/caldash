import Foundation
import Observation
import StoreKit

/// PRO through StoreKit: the paid non-consumable `caldash_pro`, or the free "14-day Trial" non-consumable
/// `caldash_trial`, which unlocks PRO for 14 days after the user starts it. See `ProStatus`.
@MainActor @Observable
final class ProAccess {
    private(set) var product: Product?
    private(set) var trialProduct: Product?
    private(set) var status = ProStatus()
    private(set) var message: String?
    private(set) var checkedAt = Date()
    private(set) var loadingProducts = false
    #if DEBUG
    /// Skips StoreKit calls and ignores the saved Simulate PRO switch (debug builds launched with `-CaldashDemo`).
    @ObservationIgnored var demo = false
    #endif

    var purchased: Bool { status.purchased }
    /// The local App Store price of PRO, once the product has loaded.
    var proPrice: String? { product?.displayPrice ?? demoPrice }
    var trialAvailable: Bool { (trialProduct != nil && product != nil) || demoPrice != nil }
    var unlocked: Bool { status.unlocked(at: checkedAt) || simulated }
    var phase: ProStatus.Phase { status.phase(at: checkedAt) }

    /// Sideloaded debug builds have no App Store transaction, so they can simulate PRO, like Android debug builds.
    var simulatePro = UserDefaults.standard.bool(forKey: "debugSimulatePro") {
        didSet { UserDefaults.standard.set(simulatePro, forKey: "debugSimulatePro") }
    }

    /// Demo mode (debug builds only) unlocks PRO without touching the saved Simulate PRO switch.
    var demoUnlocked = false
    /// Demo mode's sample price: UI tests can't serve StoreKit test products to the app.
    var demoPrice: String?

    private var simulated: Bool {
        #if DEBUG
        demo ? demoUnlocked : simulatePro
        #else
        false
        #endif
    }

    /// Listens for transaction updates from launch, while the initial refresh loads entitlements and the products.
    func observe() async {
        #if DEBUG
        if demo { return }
        #endif
        await withTaskGroup(of: Void.self) { group in
            group.addTask { await self.listenForUpdates() }
            group.addTask { await self.refresh() }
        }
    }

    private func listenForUpdates() async {
        for await update in Transaction.updates {
            if Task.isCancelled { return }
            if case .verified(let purchase) = update, ProStatus.productIDs.contains(purchase.productID) {
                message = nil
                await refresh()
                await purchase.finish()
            }
        }
    }

    func refresh() async {
        #if DEBUG
        if demo { return }
        #endif
        var owned: [OwnedPurchase] = []
        for await result in Transaction.currentEntitlements {
            if case .verified(let purchase) = result, purchase.revocationDate == nil,
               ProStatus.productIDs.contains(purchase.productID) {
                // A restored transaction keeps the original date, so restoring on a new device can't restart the trial.
                owned.append(OwnedPurchase(productID: purchase.productID,
                                           purchaseDate: min(purchase.purchaseDate, purchase.originalPurchaseDate)))
            }
        }
        status = ProStatus(purchases: owned)
        checkedAt = .now
        await loadProductsIfNeeded()
    }

    func loadProductsIfNeeded() async {
        #if DEBUG
        if demo { return }
        #endif
        guard product == nil || trialProduct == nil, !loadingProducts else { return }
        loadingProducts = true
        defer { loadingProducts = false }
        do {
            let products = try await Product.products(for: ProStatus.productIDs)
            product = products.first { $0.id == ProStatus.proProductID && $0.type == .nonConsumable }
            trialProduct = products.first {
                $0.id == ProStatus.trialProductID && $0.type == .nonConsumable && $0.price == 0
            }
            message = nil
        } catch {
            if !Task.isCancelled { message = error.localizedDescription }
        }
    }

    func tick(_ date: Date) {
        if let trialEnd = status.trialEnd, checkedAt < trialEnd && date >= trialEnd { checkedAt = date }
    }

    func buyPro() async {
        guard let product else { return }
        await purchase(product)
    }

    /// "Buys" the free 14-day Trial product. The trial runs from that transaction's purchase date.
    func startTrial() async {
        guard let trialProduct, trialAvailable, status.canStartTrial else { return }
        await purchase(trialProduct)
    }

    private func purchase(_ product: Product) async {
        message = nil
        do {
            switch try await product.purchase() {
            case .success(let result):
                switch result {
                case .verified(let transaction):
                    await refresh()
                    await transaction.finish()
                case .unverified:
                    message = String(localized: "This purchase could not be verified.")
                }
            case .pending:
                message = String(localized: "Purchase is awaiting approval.")
            default: break
            }
        } catch {
            message = error.localizedDescription
        }
    }

    /// Restores PRO and the trial. A restored trial keeps its first start date.
    func restore() async {
        #if DEBUG
        if demo { return }
        #endif
        do {
            try await AppStore.sync()
            await refresh()
            message = status.purchased || status.trialStart != nil ? nil
                : String(localized: "No PRO purchase or free trial was found.")
        } catch {
            message = error.localizedDescription
        }
    }
}
