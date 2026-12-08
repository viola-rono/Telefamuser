import SwiftUI
#if canImport(UIKit)
import UIKit
#endif

private func adaptiveColor(dark: (CGFloat, CGFloat, CGFloat), light: (CGFloat, CGFloat, CGFloat)) -> Color {
    #if os(iOS)
    return Color(UIColor { traits in
        let c = traits.userInterfaceStyle == .light ? light : dark
        return UIColor(red: c.0 / 255.0, green: c.1 / 255.0, blue: c.2 / 255.0, alpha: 1.0)
    })
    #else
    return Color(red: dark.0 / 255.0, green: dark.1 / 255.0, blue: dark.2 / 255.0)
    #endif
}

enum TelefamColors {
    static let black = adaptiveColor(dark: (0x07, 0x07, 0x09), light: (0xF6, 0xF6, 0xFA))
    static let surface = adaptiveColor(dark: (0x12, 0x12, 0x17), light: (0xFF, 0xFF, 0xFF))
    static let cardBg = adaptiveColor(dark: (0x15, 0x15, 0x1B), light: (0xFF, 0xFF, 0xFF))
    static let inputBg = adaptiveColor(dark: (0x11, 0x11, 0x16), light: (0xF0, 0xF0, 0xF5))
    static let inputBorder = adaptiveColor(dark: (0x2D, 0x2D, 0x37), light: (0xD9, 0xD9, 0xE4))
    static let cardBorder = adaptiveColor(dark: (0x2C, 0x23, 0x27), light: (0xE4, 0xDC, 0xDD))
    static let textPrimary = adaptiveColor(dark: (0xFF, 0xFF, 0xFF), light: (0x0E, 0x0E, 0x14))
    static let textSecondary = adaptiveColor(dark: (0xA7, 0xA7, 0xB3), light: (0x5D, 0x5D, 0x6B))
    static let divider = adaptiveColor(dark: (0x3A, 0x2E, 0x31), light: (0xDA, 0xDA, 0xE3))
    static let navBg = adaptiveColor(dark: (0x0B, 0x0B, 0x0F), light: (0xFF, 0xFF, 0xFF))
    static let navBorder = adaptiveColor(dark: (0x22, 0x22, 0x2A), light: (0xE5, 0xE5, 0xEE))
    static let iconBtnBg = adaptiveColor(dark: (0x17, 0x17, 0x1D), light: (0xFF, 0xFF, 0xFF))
    static let iconBtnBorder = adaptiveColor(dark: (0x28, 0x28, 0x32), light: (0xE0, 0xE0, 0xEA))

    static let crimsonBright = Color(red: 0xFF / 255.0, green: 0x24 / 255.0, blue: 0x28 / 255.0)
    static let crimson = Color(red: 0xE3 / 255.0, green: 0x12 / 255.0, blue: 0x17 / 255.0)
    static let crimsonDeep = Color(red: 0x9E / 255.0, green: 0x00 / 255.0, blue: 0x05 / 255.0)
    static let friendsGreen = Color(red: 0x22 / 255.0, green: 0xC5 / 255.0, blue: 0x5E / 255.0)
    static let friendsGreenDeep = Color(red: 0x15 / 255.0, green: 0x80 / 255.0, blue: 0x3D / 255.0)
}

struct TelefamBackdrop<Content: View>: View {
    @ViewBuilder let content: () -> Content

    var body: some View {
        ZStack {
            TelefamColors.black.ignoresSafeArea()
            GeometryReader { geo in
                let w = geo.size.width
                let h = geo.size.height

                Path { path in
                    path.move(to: .zero)
                    path.addLine(to: CGPoint(x: w * 0.72, y: 0))
                    path.addCurve(
                        to: CGPoint(x: 0, y: h * 0.14),
                        control1: CGPoint(x: w * 0.42, y: h * 0.07),
                        control2: CGPoint(x: w * 0.20, y: h * 0.09)
                    )
                    path.closeSubpath()
                }
                .fill(
                    LinearGradient(
                        colors: [Color(red: 0.28, green: 0, blue: 0.01), TelefamColors.crimson, TelefamColors.crimsonBright],
                        startPoint: .topLeading,
                        endPoint: .bottomTrailing
                    )
                )

                Path { path in
                    path.move(to: CGPoint(x: 0, y: h * 0.87))
                    path.addCurve(
                        to: CGPoint(x: w, y: h * 0.85),
                        control1: CGPoint(x: w * 0.34, y: h * 0.80),
                        control2: CGPoint(x: w * 0.68, y: h * 0.96)
                    )
                    path.addLine(to: CGPoint(x: w, y: h))
                    path.addLine(to: CGPoint(x: 0, y: h))
                    path.closeSubpath()
                }
                .fill(
                    LinearGradient(
                        colors: [TelefamColors.crimsonBright, TelefamColors.crimsonDeep, Color(red: 0.26, green: 0, blue: 0.01)],
                        startPoint: .topLeading,
                        endPoint: .bottomTrailing
                    )
                )
            }
            .ignoresSafeArea()

            content()
        }
    }
}

struct PaperPlaneShape: Shape {
    func path(in rect: CGRect) -> Path {
        let w = rect.width
        let h = rect.height
        var p = Path()
        p.move(to: CGPoint(x: w * 0.90, y: h * 0.14))
        p.addLine(to: CGPoint(x: w * 0.10, y: h * 0.48))
        p.addLine(to: CGPoint(x: w * 0.34, y: h * 0.60))
        p.addLine(to: CGPoint(x: w * 0.36, y: h * 0.85))
        p.addLine(to: CGPoint(x: w * 0.45, y: h * 0.66))
        p.addLine(to: CGPoint(x: w * 0.70, y: h * 0.86))
        p.closeSubpath()
        return p
    }
}

struct TelefamLogoMark: View {
    var size: CGFloat = 40

    var body: some View {
        ZStack {
            RoundedRectangle(cornerRadius: size * 0.26, style: .continuous)
                .fill(
                    LinearGradient(
                        colors: [TelefamColors.crimsonBright, TelefamColors.crimson, TelefamColors.crimsonDeep],
                        startPoint: .topLeading,
                        endPoint: .bottomTrailing
                    )
                )
                .frame(width: size, height: size)
                .shadow(color: TelefamColors.crimsonBright.opacity(0.45), radius: size * 0.2, y: 3)

            PaperPlaneShape()
                .fill(Color.white)
                .frame(width: size * 0.60, height: size * 0.60)
        }
    }
}

struct TelefamBrandHeader: View {
    var logoSize: CGFloat = 72

    var body: some View {
        VStack(spacing: 8) {
            TelefamLogoMark(size: logoSize)

            HStack(spacing: 0) {
                Text("Tele").foregroundColor(TelefamColors.textPrimary)
                Text("fam").foregroundColor(TelefamColors.crimsonBright)
            }
            .font(.system(size: logoSize * 0.50, weight: .heavy, design: .rounded))

            HStack(spacing: 10) {
                Rectangle().fill(TelefamColors.crimson).frame(width: 30, height: 1.5)
                Text("Connect • Learn • Grow")
                    .font(.system(size: 13, weight: .semibold))
                    .foregroundColor(TelefamColors.textPrimary)
                Rectangle().fill(TelefamColors.crimson).frame(width: 30, height: 1.5)
            }
        }
    }
}

struct GlossyRedPillButton<TrailingIcon: View>: View {
    let title: String
    let isLoading: Bool
    let isDisabled: Bool
    let action: () -> Void
    @ViewBuilder let trailingIcon: () -> TrailingIcon

    var body: some View {
        Button(action: action) {
            ZStack {
                Capsule()
                    .fill(
                        LinearGradient(
                            colors: [TelefamColors.crimsonBright, TelefamColors.crimson, TelefamColors.crimsonDeep],
                            startPoint: .top,
                            endPoint: .bottom
                        )
                    )
                    .overlay(Capsule().stroke(Color.white.opacity(0.28), lineWidth: 1))
                    .shadow(color: TelefamColors.crimsonBright.opacity(isDisabled ? 0.1 : 0.45), radius: 12, y: 4)

                if isLoading {
                    ProgressView().tint(.white)
                } else {
                    HStack(spacing: 10) {
                        Text(title)
                            .font(.system(size: 16, weight: .semibold))
                            .foregroundColor(.white)
                        trailingIcon()
                    }
                }
            }
            .frame(height: 52)
        }
        .disabled(isDisabled || isLoading)
        .opacity(isDisabled ? 0.55 : 1.0)
    }
}
