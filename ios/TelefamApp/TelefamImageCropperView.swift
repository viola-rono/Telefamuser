import SwiftUI

struct TelefamImageCropperView: View {
    let image: UIImage
    let isAvatar: Bool
    let onCancel: () -> Void
    let onConfirm: (CGRect) -> Void

    @State private var userScale: CGFloat = 1.0
    @State private var steadyScale: CGFloat = 1.0
    @State private var offset: CGSize = .zero
    @State private var steadyOffset: CGSize = .zero

    var body: some View {
        ZStack {
            Color(red: 0.03, green: 0.03, blue: 0.04).ignoresSafeArea()

            VStack(spacing: 0) {
                // Top safe-area toolbar
                HStack {
                    Button(action: onCancel) {
                        Image(systemName: "xmark")
                            .font(.system(size: 16, weight: .semibold))
                            .foregroundColor(.white)
                            .frame(width: 44, height: 44)
                            .background(Color(white: 0.14))
                            .clipShape(Circle())
                    }
                    Spacer()
                    Text(isAvatar ? "1:1" : "16:9")
                        .font(.system(size: 13, weight: .bold, design: .monospaced))
                        .foregroundColor(.white)
                        .padding(.horizontal, 14)
                        .padding(.vertical, 6)
                        .background(Color(white: 0.14))
                        .clipShape(Capsule())
                    Spacer()
                    Color.clear.frame(width: 44, height: 44)
                }
                .padding(.horizontal, 16)
                .padding(.vertical, 10)

                GeometryReader { geo in
                    let cropSize = computeCropSize(in: geo.size)
                    let baseScale = computeBaseScale(imageSize: image.size, cropSize: cropSize)
                    let effectiveScale = baseScale * userScale

                    ZStack {
                        Image(uiImage: image)
                            .resizable()
                            .scaledToFit()
                            .frame(width: image.size.width * effectiveScale, height: image.size.height * effectiveScale)
                            .offset(offset)
                            .gesture(
                                DragGesture()
                                    .onChanged { val in
                                        let next = CGSize(
                                            width: steadyOffset.width + val.translation.width,
                                            height: steadyOffset.height + val.translation.height
                                        )
                                        offset = clampOffset(next, imageSize: image.size, effectiveScale: effectiveScale, cropSize: cropSize)
                                    }
                                    .onEnded { _ in
                                        steadyOffset = offset
                                    }
                            )
                            .simultaneousGesture(
                                MagnificationGesture()
                                    .onChanged { val in
                                        let next = min(max(steadyScale * val, 1.0), 4.0)
                                        userScale = next
                                        let nextEff = baseScale * next
                                        offset = clampOffset(offset, imageSize: image.size, effectiveScale: nextEff, cropSize: cropSize)
                                    }
                                    .onEnded { _ in
                                        steadyScale = userScale
                                        steadyOffset = offset
                                    }
                            )

                        CropMaskOverlay(cropSize: cropSize, isAvatar: isAvatar)
                            .allowsHitTesting(false)
                    }
                    .frame(maxWidth: .infinity, maxHeight: .infinity)
                    .clipped()
                }

                // Bottom non-overlapping control bar
                VStack(spacing: 12) {
                    HStack(spacing: 12) {
                        Text("-")
                            .foregroundColor(.white.opacity(0.75))
                            .font(.system(size: 18, weight: .bold))
                        Slider(value: $userScale, in: 1.0...4.0)
                            .tint(TelefamColors.crimsonBright)
                            .onChange(of: userScale) { newVal in
                                steadyScale = newVal
                            }
                        Text("+")
                            .foregroundColor(.white.opacity(0.75))
                            .font(.system(size: 18, weight: .bold))
                    }

                    HStack(spacing: 12) {
                        Button(action: onCancel) {
                            Text("Cancel")
                                .font(.system(size: 15, weight: .semibold))
                                .foregroundColor(.white)
                                .frame(maxWidth: .infinity)
                                .frame(height: 48)
                                .overlay(Capsule().stroke(Color(white: 0.3), lineWidth: 1))
                        }

                        GeometryReader { buttonGeo in
                            Color.clear
                        }
                        .frame(width: 0, height: 0)

                        Button {
                            let cropRect = computeNormalizedCropRect()
                            onConfirm(cropRect)
                        } label: {
                            HStack(spacing: 8) {
                                Image(systemName: "checkmark")
                                Text("Save")
                            }
                            .font(.system(size: 15, weight: .bold))
                            .foregroundColor(.white)
                            .frame(maxWidth: .infinity)
                            .frame(height: 48)
                            .background(TelefamColors.crimsonBright)
                            .clipShape(Capsule())
                        }
                    }
                }
                .padding(.horizontal, 20)
                .padding(.vertical, 14)
                .background(Color(red: 0.07, green: 0.07, blue: 0.09))
            }
        }
    }

    private func computeCropSize(in container: CGSize) -> CGSize {
        let maxW = max(120, container.width - 40)
        let maxH = max(120, container.height - 40)
        if isAvatar {
            let side = min(maxW, maxH)
            return CGSize(width: side, height: side)
        } else {
            let w = maxW
            let h = w * 9.0 / 16.0
            if h <= maxH {
                return CGSize(width: w, height: h)
            } else {
                let adjH = maxH
                return CGSize(width: adjH * 16.0 / 9.0, height: adjH)
            }
        }
    }

    private func computeBaseScale(imageSize: CGSize, cropSize: CGSize) -> CGFloat {
        guard imageSize.width > 0, imageSize.height > 0 else { return 1.0 }
        return max(cropSize.width / imageSize.width, cropSize.height / imageSize.height)
    }

    private func clampOffset(_ raw: CGSize, imageSize: CGSize, effectiveScale: CGFloat, cropSize: CGSize) -> CGSize {
        let dispW = imageSize.width * effectiveScale
        let dispH = imageSize.height * effectiveScale
        let maxDx = max(0, (dispW - cropSize.width) / 2.0)
        let maxDy = max(0, (dispH - cropSize.height) / 2.0)
        return CGSize(
            width: min(max(raw.width, -maxDx), maxDx),
            height: min(max(raw.height, -maxDy), maxDy)
        )
    }

    private func computeNormalizedCropRect() -> CGRect {
        let screenW = UIScreen.main.bounds.width
        let approxViewport = CGSize(width: screenW, height: max(280, UIScreen.main.bounds.height * 0.62))
        let cropSize = computeCropSize(in: approxViewport)
        let baseScale = computeBaseScale(imageSize: image.size, cropSize: cropSize)
        let effectiveScale = max(baseScale * userScale, 0.0001)
        let dispW = image.size.width * effectiveScale
        let dispH = image.size.height * effectiveScale

        let leftPx = (dispW - cropSize.width) / 2.0 - offset.width
        let topPx = (dispH - cropSize.height) / 2.0 - offset.height

        let nx = max(0.0, min(leftPx / dispW, 0.95))
        let ny = max(0.0, min(topPx / dispH, 0.95))
        let nw = max(0.05, min(cropSize.width / dispW, 1.0 - nx))
        let nh = max(0.05, min(cropSize.height / dispH, 1.0 - ny))
        return CGRect(x: nx, y: ny, width: nw, height: nh)
    }
}

private struct CropMaskOverlay: View {
    let cropSize: CGSize
    let isAvatar: Bool

    var body: some View {
        ZStack {
            Color.black.opacity(0.62)
                .mask(
                    Rectangle()
                        .overlay(
                            Group {
                                if isAvatar {
                                    Circle().frame(width: cropSize.width, height: cropSize.height)
                                } else {
                                    RoundedRectangle(cornerRadius: 16, style: .continuous)
                                        .frame(width: cropSize.width, height: cropSize.height)
                                }
                            }
                            .blendMode(.destinationOut)
                        )
                )
                .compositingGroup()

            if isAvatar {
                Circle()
                    .stroke(Color.white, lineWidth: 2)
                    .frame(width: cropSize.width, height: cropSize.height)
            } else {
                RoundedRectangle(cornerRadius: 16, style: .continuous)
                    .stroke(Color.white, lineWidth: 2)
                    .frame(width: cropSize.width, height: cropSize.height)
            }
        }
    }
}
