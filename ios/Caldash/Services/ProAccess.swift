import Foundation
import Observation
import StoreKit

@MainActor @Observable
final class ProAccess {
    private static let productID = "caldash_pro"
    private(set) var product: Product?
    private(set) var purchased = false
    private(set) var trialEnd: Date?
    private(set) var message: String?
    private var checkedAt = Date()
    @ObservationIgnored private var loadingProduct = false

    var unlocked: Bool { purchased || simulated || (trialEnd ?? .distantPast) > checkedAt }

    /// Sideloaded debug builds have no App Store transaction, so they can simulate PRO, like Android debug builds.
    var simulatePro = UserDefaults.standard.bool(forKey: "debugSimulatePro") {
        didSet { UserDefaults.standard.set(simulatePro, forKey: "debugSimulatePro") }
    }

    private var simulated: Bool {
        #if DEBUG
        simulatePro
        #else
        false
        #endif
    }

    /// Listens for transaction updates from launch, while the initial refresh loads entitlements and the product.
    func observe() async {
        await withTaskGroup(of: Void.self) { group in
            group.addTask { await self.listenForUpdates() }
            group.addTask { await self.refresh() }
        }
    }

    private func listenForUpdates() async {
        for await update in Transaction.updates {
            if Task.isCancelled { return }
            if case .verified(let purchase) = update, purchase.productID == Self.productID {
                await refresh()
                await purchase.finish()
            }
        }
    }

    func refresh() async {
        checkedAt = .now
        if trialEnd == nil, let result = try? await AppTransaction.shared,
           case .verified(let install) = result {
            trialEnd = install.originalPurchaseDate.addingTimeInterval(7 * 86400)
        }
        var unlocked = false
        for await result in Transaction.currentEntitlements {
            if case .verified(let purchase) = result, purchase.productID == Self.productID, purchase.revocationDate == nil {
                unlocked = true
            }
        }
        purchased = unlocked
        await loadProductIfNeeded()
    }

    func loadProductIfNeeded() async {
        guard product == nil, !loadingProduct else { return }
        loadingProduct = true
        defer { loadingProduct = false }
        do {
            product = try await Product.products(for: [Self.productID]).first
            message = nil
        } catch {
            if !Task.isCancelled { message = error.localizedDescription }
        }
    }

    func tick(_ date: Date) {
        if let trialEnd, checkedAt < trialEnd && date >= trialEnd { checkedAt = date }
    }

    func purchase() async {
        guard let product else { return }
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

    func restore() async {
        do {
            try await AppStore.sync()
            await refresh()
            message = purchased ? nil : String(localized: "No PRO purchase was found.")
        } catch {
            message = error.localizedDescription
        }
    }
}
