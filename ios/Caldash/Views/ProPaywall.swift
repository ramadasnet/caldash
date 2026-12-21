import StoreKit
import SwiftUI

/// What PRO adds, the free 14-day trial and the one-time PRO purchase. Before the trial starts it states its length,
/// what stops working when it ends and what PRO costs afterwards (App Store Review Guideline 3.1.1).
struct ProPaywall: View {
    let pro: ProAccess
    @Environment(\.dismiss) private var dismiss
    @State private var busy = false
    private let glass = DashboardDesign()

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 18) {
                    header
                    features
                    offer
                    VStack(alignment: .leading, spacing: 8) {
                        Button("Restore purchases") { run { await pro.restore() } }
                            .buttonStyle(.glass)
                            .disabled(busy)
                        Text("Restore PRO or your trial with the same Apple Account. A restored trial keeps its original end date.")
                            .font(.footnote).foregroundStyle(.secondary)
                        if let message = pro.message { Text(message).font(.footnote).foregroundStyle(.secondary) }
                    }
                }
                .padding(20)
                .frame(maxWidth: 560)
                .frame(maxWidth: .infinity)
            }
            .background { DashboardBackdrop() }
            .navigationTitle("Caldash PRO")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar { ToolbarItem(placement: .confirmationAction) { Button("Done") { dismiss() } } }
        }
        .environment(\.dashboardDesign, glass)
        .tint(glass.accent)
        .task { await pro.loadProductsIfNeeded() }
    }

    private var header: some View {
        VStack(alignment: .leading, spacing: 6) {
            Image(systemName: "star.circle.fill")
                .font(.system(size: 44))
                .foregroundStyle(glass.accent)
                .accessibilityHidden(true)
            Text("Caldash PRO").font(.largeTitle.bold())
            Text("The whole household on one dashboard.")
                .font(.callout).foregroundStyle(.secondary)
        }
        .accessibilityElement(children: .combine)
    }

    private var features: some View {
        VStack(alignment: .leading, spacing: 14) {
            feature("calendar", title: "Every calendar", detail: "Show all the calendars you choose. The free version shows one.")
            feature("checklist", title: "Every Reminders list", detail: "Show all your Reminders lists. The free version shows one.")
            feature("cloud.sun", title: "Weather", detail: "Current conditions and the daily forecast from Apple Weather.")
        }
        .padding(16)
        .frame(maxWidth: .infinity, alignment: .leading)
        .dashboardSurface(glass: true)
    }

    private func feature(_ icon: String, title: LocalizedStringKey, detail: LocalizedStringKey) -> some View {
        HStack(alignment: .top, spacing: 12) {
            Image(systemName: icon)
                .font(.title3)
                .foregroundStyle(glass.accent)
                .frame(width: 30)
                .accessibilityHidden(true)
            VStack(alignment: .leading, spacing: 2) {
                Text(title).font(.headline)
                Text(detail).font(.subheadline).foregroundStyle(.secondary)
            }
        }
        .accessibilityElement(children: .combine)
    }

    private var offer: some View {
        VStack(alignment: .leading, spacing: 12) {
            switch pro.phase {
            case .pro:
                Label("PRO unlocked. Thank you!", systemImage: "checkmark.seal.fill").font(.headline)
            case .trial(let end):
                Label("Free trial active until \(end.formatted(date: .abbreviated, time: .shortened))", systemImage: "clock")
                    .font(.headline)
                lockNotice(trialRunning: true)
                buyButton
            case .trialEnded(let end):
                Label("Your free trial ended on \(end.formatted(date: .abbreviated, time: .omitted)).", systemImage: "clock.badge.xmark")
                    .font(.headline)
                buyButton
            case .free:
                trialOffer
                Divider()
                buyButton
            }
            if !pro.purchased && (pro.proPrice == nil || (pro.status.canStartTrial && !pro.trialAvailable)) {
                if pro.loadingProducts {
                    ProgressView("Loading App Store prices…")
                } else {
                    Button("Retry loading prices") { run { await pro.loadProductsIfNeeded() } }
                        .disabled(busy)
                }
            }
        }
        .padding(16)
        .frame(maxWidth: .infinity, alignment: .leading)
        .dashboardSurface(glass: true)
    }

    private var trialOffer: some View {
        VStack(alignment: .leading, spacing: 10) {
            Text("Try PRO free for \(ProStatus.trialDays) days").font(.headline)
            Text("Confirm the free purchase in the App Store to start. The trial ends automatically. You won’t be charged.")
                .font(.subheadline)
            lockNotice(trialRunning: false)
            if pro.trialAvailable, let price = pro.proPrice {
                Text("Keep PRO with a one-time purchase of \(price). No subscription.")
                    .font(.footnote).foregroundStyle(.secondary)
                Button { run { await pro.startTrial() } } label: {
                    Text("Start \(ProStatus.trialDays)-day free trial").frame(maxWidth: .infinity)
                }
                .buttonStyle(.glassProminent)
                .controlSize(.large)
                .disabled(busy)
            } else if !pro.loadingProducts {
                Text("The free trial isn’t available right now.").font(.footnote).foregroundStyle(.secondary)
            }
        }
    }

    private func lockNotice(trialRunning: Bool) -> some View {
        Text(trialRunning
             ? "When it ends, Caldash goes back to one calendar and one Reminders list, without weather, until you buy PRO. Your settings are kept."
             : "When the trial ends, Caldash goes back to one calendar and one Reminders list, without weather, until you buy PRO. Your settings are kept.")
            .font(.subheadline).foregroundStyle(.secondary)
    }

    @ViewBuilder private var buyButton: some View {
        if let price = pro.proPrice {
            VStack(alignment: .leading, spacing: 8) {
                let buy = Button { run { await pro.buyPro() } } label: {
                    Text("Unlock PRO · \(price)").frame(maxWidth: .infinity)
                }
                .controlSize(.large)
                .disabled(busy)
                // The trial button is the prominent one while it's on offer.
                if pro.status.canStartTrial && pro.trialAvailable {
                    buy.buttonStyle(.glass)
                } else {
                    buy.buttonStyle(.glassProminent)
                    Text("PRO is a one-time purchase of \(price). No subscription and no renewals.")
                        .font(.footnote).foregroundStyle(.secondary)
                }
            }
        } else if !pro.loadingProducts {
            Text("Purchase not available right now.").font(.footnote).foregroundStyle(.secondary)
        }
    }

    private func run(_ action: @escaping () async -> Void) {
        Task {
            busy = true
            defer { busy = false }
            await action()
        }
    }
}
