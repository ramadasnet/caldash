import SwiftUI
import UIKit

extension Color {
    init(rgb: UInt32) {
        self.init(red: Double((rgb >> 16) & 255) / 255, green: Double((rgb >> 8) & 255) / 255, blue: Double(rgb & 255) / 255)
    }

    /// A colour that follows the light or dark appearance.
    init(light: UInt32, dark: UInt32) {
        self.init(uiColor: UIColor { UIColor(Color(rgb: $0.userInterfaceStyle == .dark ? dark : light)) })
    }
}

/// Perceived lightness of an RGB colour, 0...1.
private func lightness(_ rgb: UInt32) -> Double {
    (Double((rgb >> 16) & 255) * 0.21 + Double((rgb >> 8) & 255) * 0.72 + Double(rgb & 255) * 0.07) / 255
}

/// Dashboard styling per theme. Colours follow the Android palettes of the same themes.
struct DashboardDesign {
    var theme: DashboardTheme = .glass
    var scale = 1.0
    var compact = false
    var spacing: CGFloat { compact ? 6 : 10 }

    var radius: CGFloat {
        switch theme {
        case .glass: 20
        case .system: 14
        case .starlight: 28
        case .paper: 4
        }
    }

    /// Starlight is soft and rounded, Paper reads like print.
    var typography: Font.Design {
        switch theme {
        case .glass, .system: .default
        case .starlight: .rounded
        case .paper: .serif
        }
    }

    var accent: Color {
        switch theme {
        case .glass: Color(rgb: 0x2A786B)
        case .system: Color(light: 0x2F6F73, dark: 0x7CC4C4)
        // Light Starlight is a shade deeper than Android's 0x7C5CFC so white button text reaches 4.8:1 (WCAG AA).
        case .starlight: Color(light: 0x7554F8, dark: 0xA28BFF)
        case .paper: Color(light: 0x1E1E1E, dark: 0xE8E6E0)
        }
    }

    /// Text on accent fills: the pastel dark-mode accents of Classic and Starlight need dark text.
    var onAccent: Color {
        switch theme {
        case .glass: .white
        case .system: Color(light: 0xFFFFFF, dark: 0x1E1E1E)
        case .starlight: Color(light: 0xFFFFFF, dark: 0x231F35)
        case .paper: Color(light: 0xF4F2EC, dark: 0x1E1E1E)
        }
    }

    /// Current-time line.
    var now: Color {
        switch theme {
        case .glass: .red
        case .system: Color(light: 0xE76F51, dark: 0xF08A6C)
        case .starlight: Color(light: 0xFF7A59, dark: 0xFF8F73)
        case .paper: accent
        }
    }

    var canvas: Color {
        switch theme {
        case .glass: .clear
        case .system: Color(uiColor: .systemGroupedBackground)
        case .starlight: Color(light: 0xF4F1FE, dark: 0x14121E)
        case .paper: Color(light: 0xEFEDE6, dark: 0x1E1E1C)
        }
    }

    /// Opaque card colour for the themes without glass.
    var card: Color {
        switch theme {
        case .glass, .system: Color(uiColor: .secondarySystemGroupedBackground)
        case .starlight: Color(light: 0xFFFFFF, dark: 0x1F1C2D)
        case .paper: Color(light: 0xF4F2EC, dark: 0x232321)
        }
    }

    /// Grid lines: barely darker than the card, ruled more firmly on Paper.
    var line: Color { .primary.opacity(theme == .paper ? 0.16 : 0.06) }

    var border: Color? { theme == .paper ? Color(light: 0x3A3A3A, dark: 0x8A8780) : nil }

    var shadow: (color: Color, radius: CGFloat, y: CGFloat) {
        switch theme {
        case .glass, .paper: (.clear, 0, 0)
        case .system: (.black.opacity(0.06), 3, 1)
        case .starlight: (Color(light: 0x7C5CFC, dark: 0x000000).opacity(0.12), 14, 5)
        }
    }

    func tint(_ rgb: UInt32) -> Color {
        guard theme == .paper else { return Color(rgb: rgb) }
        return Color(white: lightness(rgb) * 0.6 + 0.2)
    }

    /// Event chips: translucent on Glass and System, solid on Starlight, washed and outlined on Paper.
    func chip(_ rgb: UInt32) -> (fill: Color, text: Color, mark: Color, border: Color?) {
        let tint = tint(rgb)
        switch theme {
        case .glass, .system: return (tint.opacity(0.19), .primary, tint, nil)
        case .starlight:
            let text = Color(rgb: ColorContrast.legible(on: rgb, dark: 0x231F35))
            return (tint, text, text, nil)
        case .paper: return (tint.opacity(0.3), .primary, tint, .primary.opacity(0.55))
        }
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
        case .paper:
            design.canvas
                .overlay {
                    Image(uiImage: paperGrain).resizable(resizingMode: .tile)
                        .colorInvert(dark)
                        .opacity(dark ? 0.6 : 1)
                }
                .ignoresSafeArea()
        case .system, .starlight:
            design.canvas.ignoresSafeArea()
        }
    }
}

/// A random-noise tile that gives Paper a printed texture, like the Android version.
private let paperGrain: UIImage = {
    let size = 160
    let format = UIGraphicsImageRendererFormat()
    format.scale = 1
    return UIGraphicsImageRenderer(size: CGSize(width: size, height: size), format: format).image { context in
        for y in 0..<size {
            for x in 0..<size {
                UIColor(white: 0, alpha: .random(in: 0..<0.086)).setFill()
                context.fill(CGRect(x: x, y: y, width: 1, height: 1))
            }
        }
    }
}()

private extension View {
    @ViewBuilder func colorInvert(_ active: Bool) -> some View {
        if active { colorInvert() } else { self }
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
    let glass: Bool
    func body(content: Content) -> some View {
        let shape = RoundedRectangle(cornerRadius: design.radius)
        let content = content.clipShape(shape)
        if design.theme == .glass {
            if glass {
                content.glassEffect(.regular, in: shape)
            } else {
                content.background(.thinMaterial, in: shape)
                    .overlay(shape.strokeBorder(.primary.opacity(0.09)).allowsHitTesting(false))
            }
        } else {
            let shadow = design.shadow
            content.background(design.card, in: shape)
                .overlay(shape.strokeBorder(design.border ?? .clear).allowsHitTesting(false))
                .shadow(color: shadow.color, radius: shadow.radius, y: shadow.y)
        }
    }
}

/// Buttons on the dashboard: Liquid Glass on Glass, solid buttons in the other themes.
private struct DashboardButton: ViewModifier {
    @Environment(\.dashboardDesign) private var design
    let prominent: Bool
    func body(content: Content) -> some View {
        if design.theme != .glass {
            content.buttonStyle(ThemedButtonStyle(design: design, prominent: prominent))
        } else if prominent {
            content.buttonStyle(.glassProminent)
        } else {
            // Primary labels stay legible over glass; the accent tint did not.
            content.buttonStyle(.glass).tint(.primary)
        }
    }
}

private struct ThemedButtonStyle: ButtonStyle {
    let design: DashboardDesign
    let prominent: Bool
    func makeBody(configuration: Configuration) -> some View {
        let shape = RoundedRectangle(cornerRadius: design.theme == .paper ? design.radius : 100)
        let shadow = design.shadow
        configuration.label
            .font(.system(.callout, design: design.typography, weight: .semibold))
            .foregroundStyle(prominent ? design.onAccent : .primary)
            .padding(.horizontal, 12)
            .frame(minWidth: 36, minHeight: 36)
            .background(prominent ? design.accent : design.card, in: shape)
            .overlay(shape.strokeBorder(design.border ?? .clear))
            .shadow(color: shadow.color, radius: shadow.radius / 2, y: shadow.y / 2)
            .opacity(configuration.isPressed ? 0.6 : 1)
            .contentShape(shape)
    }
}

extension View {
    func dashboardSurface(glass: Bool = false) -> some View { modifier(Surface(glass: glass)) }
    func dashboardButton(prominent: Bool = false) -> some View { modifier(DashboardButton(prominent: prominent)) }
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

extension ReminderSound {
    var title: LocalizedStringKey {
        switch self {
        case .chime: "Chime"
        case .marimba: "Marimba"
        case .bell: "Bell"
        case .bubble: "Bubbles"
        case .harp: "Harp"
        case .kalimba: "Kalimba"
        case .doorbell: "Doorbell"
        case .twinkle: "Twinkle"
        case .bowl: "Singing bowl"
        case .pizzicato: "Pizzicato"
        }
    }
}
