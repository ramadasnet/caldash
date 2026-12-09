import SwiftUI

extension Color {
    init(rgb: UInt32) {
        self.init(red: Double((rgb >> 16) & 255) / 255, green: Double((rgb >> 8) & 255) / 255, blue: Double(rgb & 255) / 255)
    }
}

struct DashboardDesign {
    var theme: DashboardTheme = .glass
    var scale = 1.0
    var compact = false
    var spacing: CGFloat { compact ? 6 : 10 }
    var radius: CGFloat { theme == .paper ? 2 : 20 }
    var typography: Font.Design { theme == .paper || theme == .starlight ? .serif : .default }
    var accent: Color { theme == .paper ? .primary : Color(rgb: 0x2A786B) }

    func tint(_ rgb: UInt32) -> Color {
        guard theme == .paper else { return Color(rgb: rgb) }
        let r = Double((rgb >> 16) & 255), g = Double((rgb >> 8) & 255), b = Double(rgb & 255)
        let gray = (r * 0.21 + g * 0.72 + b * 0.07) / 255
        return Color(white: gray * 0.6 + 0.2)
    }
}

extension EnvironmentValues {
    @Entry var dashboardDesign = DashboardDesign()
}

struct DashboardBackdrop: View {
    @Environment(\.colorScheme) private var colorScheme
    @Environment(\.dashboardDesign) private var design
    var body: some View {
        let dark = colorScheme == .dark
        switch design.theme {
        case .glass:
            UnevenGlassBackdrop(dark: dark)
        case .system:
            Color(uiColor: .systemGroupedBackground).ignoresSafeArea()
        case .starlight:
            Color(rgb: dark ? 0x242237 : 0xE5E0F4).ignoresSafeArea()
        case .paper:
            Color(rgb: dark ? 0x211F1A : 0xF8F2E5).ignoresSafeArea()
        }
    }
}

private struct UnevenGlassBackdrop: View {
    let dark: Bool
    var body: some View {
        ZStack {
            Color(rgb: dark ? 0x132423 : 0xE6EEEB)
            RadialGradient(colors: [Color(rgb: dark ? 0x264641 : 0xB3DBD1), .clear],
                           center: .topLeading, startRadius: 50, endRadius: 870)
            RadialGradient(colors: [Color(rgb: dark ? 0x413826 : 0xEBD9B3), .clear],
                           center: .bottomTrailing, startRadius: 10, endRadius: 650)
        }
        .ignoresSafeArea()
    }
}

private struct Surface: ViewModifier {
    @Environment(\.dashboardDesign) private var design
    @Environment(\.colorScheme) private var scheme
    let glass: Bool
    func body(content: Content) -> some View {
        let shape = RoundedRectangle(cornerRadius: design.radius)
        if glass {
            content.glassEffect(.regular, in: shape)
        } else if design.theme == .glass {
            content.background(.thinMaterial, in: shape)
                .overlay(shape.strokeBorder(.primary.opacity(0.09)).allowsHitTesting(false))
        } else {
            content.background(scheme == .dark ? .white.opacity(0.07) : .white.opacity(0.72), in: shape)
                .overlay(shape.strokeBorder(.primary.opacity(design.theme == .paper ? 0.25 : 0.07)).allowsHitTesting(false))
        }
    }
}

extension View {
    func dashboardSurface(glass: Bool = false) -> some View { modifier(Surface(glass: glass)) }
}

extension DashboardPage {
    var title: LocalizedStringKey {
        switch self {
        case .caldash: "Caldash"
        case .month: "Month"
        case .nextDays: "Next days"
        case .schedule: "Schedule"
        case .perCalendar: "Per calendar"
        }
    }

    var icon: String {
        switch self {
        case .caldash: "rectangle.split.2x1"
        case .month: "calendar"
        case .nextDays: "rectangle.split.3x1"
        case .schedule: "list.bullet"
        case .perCalendar: "rectangle.grid.1x2"
        }
    }
}
