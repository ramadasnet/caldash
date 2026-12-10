import Foundation

/// WCAG relative luminance and contrast for opaque 0xRRGGBB colours.
enum ColorContrast {
    static func luminance(_ rgb: UInt32) -> Double {
        func linear(_ shift: UInt32) -> Double {
            let value = Double((rgb >> shift) & 255) / 255
            return value <= 0.04045 ? value / 12.92 : pow((value + 0.055) / 1.055, 2.4)
        }
        return 0.2126 * linear(16) + 0.7152 * linear(8) + 0.0722 * linear(0)
    }

    /// Contrast ratio between two colours, 1...21.
    static func ratio(_ first: UInt32, _ second: UInt32) -> Double {
        let a = luminance(first), b = luminance(second)
        return (max(a, b) + 0.05) / (min(a, b) + 0.05)
    }

    /// Whichever of the two text colours reads better on the background, preferring `dark` on a tie.
    static func legible(on background: UInt32, dark: UInt32, light: UInt32 = 0xFFFFFF) -> UInt32 {
        ratio(dark, background) >= ratio(light, background) ? dark : light
    }
}
