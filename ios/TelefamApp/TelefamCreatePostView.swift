import AVKit
import PhotosUI
import SwiftUI
import UniformTypeIdentifiers

enum ApplePostAudience: String, CaseIterable {
    case `public` = "public"
    case friends = "friends"
    case subscribers = "subscribers"
    case nobody = "nobody"

    var label: String {
        switch self {
        case .public: return "Public"
        case .friends: return "Friends"
        case .subscribers: return "Subscribers"
        case .nobody: return "Nobody"
        }
    }

    var systemIcon: String {
        switch self {
        case .public: return "globe"
        case .friends: return "person.2"
        case .subscribers: return "star"
        case .nobody: return "lock"
        }
    }
}

enum ApplePostScreenMode {
    case composer
    case mediaReview
    case progress
}

enum ApplePostPublishStep {
    case idle
    case uploading
    case processing
    case posted
    case failed
}

enum ApplePostBackgroundKind {
    case imageArt
    case gradient
    case solid
}

struct ApplePostBackgroundPreset: Identifiable {
    let id: String
    let kind: ApplePostBackgroundKind
    let colors: [Color]
}

struct ApplePostFontOption: Identifiable {
    let id: String
    let label: String
    let fontName: String?
    let design: Font.Design
}

struct AppleSelectedPostPhoto: Identifiable {
    let id = UUID().uuidString
    let prepared: ApplePreparedPostPhoto
    var caption: String = ""
    let idempotencyKey: String = UUID().uuidString
    var uploadedAssetId: String? = nil
}

struct AppleSelectedPostVideo {
    let inspected: AppleInspectedVideo
    var trimStartMs: Int64 = 0
    var trimEndMs: Int64
    var suggestedThumbnails: [UIImage]
    var selectedThumbIndex: Int = 0
    var customThumbPrepared: ApplePreparedPostPhoto? = nil
    var subtitleFileUrl: URL? = nil
    var subtitleExt: String? = nil
    let idempotencyKey: String = UUID().uuidString
    var uploadedAssetId: String? = nil
}

struct ApplePostComposerState {
    var screenMode: ApplePostScreenMode = .composer
    var text: String = ""
    var description: String = ""
    var hashtagInput: String = ""
    var hashtags: [String] = []
    var audience: ApplePostAudience = .public
    var fontId: String = "plus_jakarta"
    var fontSizeSp: Int = 20
    var textColorHex: String = "#FFFFFF"
    var isBold: Bool = false
    var isItalic: Bool = false
    var isUnderline: Bool = false
    var backgroundId: String = "none"
    var photos: [AppleSelectedPostPhoto] = []
    var activePhotoIndex: Int = 0
    var video: AppleSelectedPostVideo? = nil
    var isPreparingMedia: Bool = false
    var mediaErrorMessage: String? = nil
    var publishStep: ApplePostPublishStep = .idle
    var uploadProgressPct: Int = 0
    var serverProgressPct: Int = 0
    var activePostId: String? = nil
    var publishErrorMessage: String? = nil
    var isNetworkUnreachable: Bool = false
}

enum ApplePostComposerCatalog {
    static let backgroundCharLimit = 160
    static let maxPostPhotos = 20

    static let worriedAutotypePrompts: [String] = [
        "Share your ideas,\ncode, or inspiration...",
        "Wait... what should I post today?",
        "Maybe a quick tip for the community...",
        "Draft your thoughts, trim a clip, or drop photos..."
    ]

    static let backgrounds: [ApplePostBackgroundPreset] = [
        ApplePostBackgroundPreset(id: "bg_sunset_peaks", kind: .imageArt, colors: [Color(red: 0.89, green: 0.11, blue: 0.14), Color(red: 1.0, green: 0.42, blue: 0.29), Color(red: 0.12, green: 0.08, blue: 0.15)]),
        ApplePostBackgroundPreset(id: "bg_violet_pulse", kind: .gradient, colors: [Color(red: 0.29, green: 0.0, blue: 0.88), Color(red: 0.56, green: 0.18, blue: 0.89), Color(red: 0.12, green: 0.04, blue: 0.22)]),
        ApplePostBackgroundPreset(id: "bg_ocean_surge", kind: .gradient, colors: [Color(red: 0.0, green: 0.32, blue: 0.83), Color(red: 0.26, green: 0.39, blue: 0.97), Color(red: 0.04, green: 0.12, blue: 0.27)]),
        ApplePostBackgroundPreset(id: "bg_obsidian_mesh", kind: .imageArt, colors: [Color(red: 0.08, green: 0.09, blue: 0.13), Color(red: 0.13, green: 0.16, blue: 0.21), Color(red: 0.03, green: 0.04, blue: 0.05)]),
        ApplePostBackgroundPreset(id: "bg_crimson_flare", kind: .gradient, colors: [Color(red: 0.70, green: 0.0, blue: 0.11), Color(red: 1.0, green: 0.14, blue: 0.16), Color(red: 0.20, green: 0.0, blue: 0.03)]),
        ApplePostBackgroundPreset(id: "bg_emerald_mist", kind: .gradient, colors: [Color(red: 0.04, green: 0.31, blue: 0.23), Color(red: 0.06, green: 0.73, blue: 0.51), Color(red: 0.02, green: 0.16, blue: 0.12)]),
        ApplePostBackgroundPreset(id: "bg_golden_hour", kind: .gradient, colors: [Color(red: 0.85, green: 0.47, blue: 0.02), Color(red: 0.96, green: 0.62, blue: 0.04), Color(red: 0.27, green: 0.10, blue: 0.01)]),
        ApplePostBackgroundPreset(id: "bg_midnight_indigo", kind: .imageArt, colors: [Color(red: 0.06, green: 0.09, blue: 0.16), Color(red: 0.12, green: 0.11, blue: 0.29), Color(red: 0.19, green: 0.18, blue: 0.51)]),
        ApplePostBackgroundPreset(id: "bg_aurora_wave", kind: .imageArt, colors: [Color(red: 0.03, green: 0.20, blue: 0.27), Color(red: 0.05, green: 0.58, blue: 0.53), Color(red: 0.01, green: 0.02, blue: 0.09)]),
        ApplePostBackgroundPreset(id: "bg_solid_charcoal", kind: .solid, colors: [Color(red: 0.12, green: 0.12, blue: 0.15), Color(red: 0.08, green: 0.08, blue: 0.10)]),
        ApplePostBackgroundPreset(id: "bg_solid_crimson", kind: .solid, colors: [Color(red: 0.83, green: 0.07, blue: 0.10), Color(red: 0.69, green: 0.05, blue: 0.07)]),
        ApplePostBackgroundPreset(id: "bg_solid_cobalt", kind: .solid, colors: [Color(red: 0.06, green: 0.16, blue: 0.26), Color(red: 0.04, green: 0.11, blue: 0.18)]),
        ApplePostBackgroundPreset(id: "bg_solid_forest", kind: .solid, colors: [Color(red: 0.08, green: 0.33, blue: 0.18), Color(red: 0.05, green: 0.23, blue: 0.12)]),
        ApplePostBackgroundPreset(id: "bg_solid_amber", kind: .solid, colors: [Color(red: 0.57, green: 0.25, blue: 0.05), Color(red: 0.42, green: 0.18, blue: 0.03)]),
        ApplePostBackgroundPreset(id: "bg_solid_plum", kind: .solid, colors: [Color(red: 0.29, green: 0.11, blue: 0.33), Color(red: 0.20, green: 0.07, blue: 0.23)])
    ]

    static let fonts: [ApplePostFontOption] = [
        ApplePostFontOption(id: "plus_jakarta", label: "Jakarta", fontName: "PlusJakartaSans-Regular", design: .default),
        ApplePostFontOption(id: "poppins", label: "Poppins", fontName: "Poppins-Regular", design: .rounded),
        ApplePostFontOption(id: "inter", label: "Inter", fontName: "Inter-Regular", design: .default),
        ApplePostFontOption(id: "jetbrains_mono", label: "Mono", fontName: "JetBrainsMono-Regular", design: .monospaced),
        ApplePostFontOption(id: "playfair", label: "Playfair", fontName: "PlayfairDisplay-Regular", design: .serif),
        ApplePostFontOption(id: "montserrat", label: "Montserrat", fontName: "Montserrat-Regular", design: .default),
        ApplePostFontOption(id: "space_grotesk", label: "Grotesk", fontName: "SpaceGrotesk-Regular", design: .rounded),
        ApplePostFontOption(id: "pacifico", label: "Pacifico", fontName: "Pacifico-Regular", design: .serif),
        ApplePostFontOption(id: "lora", label: "Lora", fontName: "Lora-Regular", design: .serif),
        ApplePostFontOption(id: "oswald", label: "Oswald", fontName: "Oswald-Regular", design: .default)
    ]

    static let textColors: [(hex: String, color: Color)] = [
        ("#FFFFFF", Color.white),
        ("#FF2428", TelefamColors.crimsonBright),
        ("#FACC15", Color(red: 0.98, green: 0.80, blue: 0.08)),
        ("#22C55E", TelefamColors.friendsGreen),
        ("#38BDF8", Color(red: 0.22, green: 0.74, blue: 0.97)),
        ("#A855F7", Color(red: 0.66, green: 0.33, blue: 0.97)),
        ("#FB7185", Color(red: 0.98, green: 0.44, blue: 0.52)),
        ("#111116", Color(red: 0.07, green: 0.07, blue: 0.09))
    ]

    static func resolveFont(id: String, size: CGFloat, bold: Bool) -> Font {
        let opt = fonts.first(where: { $0.id == id }) ?? fonts[0]
        if let name = opt.fontName, UIFont(name: name, size: size) != nil {
            return Font.custom(name, size: size).weight(bold ? .bold : .regular)
        }
        return .system(size: size, weight: bold ? .bold : .regular, design: opt.design)
    }

    static func parseColor(_ hex: String, fallback: Color = TelefamColors.textPrimary) -> Color {
        let clean = hex.trimmingCharacters(in: CharacterSet.alphanumerics.inverted)
        guard clean.count == 6, let val = UInt64(clean, radix: 16) else { return fallback }
        return Color(
            red: Double((val >> 16) & 0xFF) / 255.0,
            green: Double((val >> 8) & 0xFF) / 255.0,
            blue: Double(val & 0xFF) / 255.0
        )
    }
}

struct ApplePostBackgroundArtwork: View {
    let preset: ApplePostBackgroundPreset

    var body: some View {
        ZStack {
            LinearGradient(colors: preset.colors, startPoint: .topLeading, endPoint: .bottomTrailing)
            if preset.kind == .imageArt || preset.kind == .gradient {
                Canvas { ctx, size in
                    let w = size.width
                    let h = size.height
                    switch preset.id {
                    case "bg_sunset_peaks":
                        let r = min(w, h) * 0.24
                        ctx.fill(Path(ellipseIn: CGRect(x: w * 0.56 - r, y: h * 0.34 - r, width: r * 2, height: r * 2)), with: .color(Color(red: 1.0, green: 0.88, blue: 0.51).opacity(0.6)))
                        var p1 = Path()
                        p1.move(to: CGPoint(x: 0, y: h))
                        p1.addLine(to: CGPoint(x: 0, y: h * 0.68))
                        p1.addLine(to: CGPoint(x: w * 0.32, y: h * 0.44))
                        p1.addLine(to: CGPoint(x: w * 0.65, y: h * 0.7))
                        p1.addLine(to: CGPoint(x: w, y: h * 0.48))
                        p1.addLine(to: CGPoint(x: w, y: h))
                        p1.closeSubpath()
                        ctx.fill(p1, with: .color(Color(red: 0.23, green: 0.11, blue: 0.16).opacity(0.73)))
                    case "bg_obsidian_mesh":
                        let r = min(w, h) * 0.26
                        let cx = w * 0.5
                        let cy = h * 0.5
                        var d = Path()
                        d.move(to: CGPoint(x: cx, y: cy - r))
                        d.addLine(to: CGPoint(x: cx + r, y: cy))
                        d.addLine(to: CGPoint(x: cx, y: cy + r))
                        d.addLine(to: CGPoint(x: cx - r, y: cy))
                        d.closeSubpath()
                        ctx.fill(d, with: .color(Color.white.opacity(0.18)))
                    case "bg_midnight_indigo":
                        var wave = Path()
                        wave.move(to: CGPoint(x: 0, y: h * 0.45))
                        wave.addCurve(to: CGPoint(x: w, y: h * 0.35), control1: CGPoint(x: w * 0.3, y: h * 0.2), control2: CGPoint(x: w * 0.65, y: h * 0.75))
                        wave.addLine(to: CGPoint(x: w, y: h))
                        wave.addLine(to: CGPoint(x: 0, y: h))
                        wave.closeSubpath()
                        ctx.fill(wave, with: .color(Color.teal.opacity(0.22)))
                    case "bg_aurora_wave":
                        let step = max(w, h) / 6.0
                        var x = step
                        while x < w {
                            var line = Path()
                            line.move(to: CGPoint(x: x, y: 0))
                            line.addLine(to: CGPoint(x: x, y: h))
                            ctx.stroke(line, with: .color(Color.cyan.opacity(0.16)), lineWidth: 1)
                            x += step
                        }
                    default:
                        var silk = Path()
                        silk.move(to: CGPoint(x: 0, y: h * 0.65))
                        silk.addQuadCurve(to: CGPoint(x: w, y: h * 0.55), control: CGPoint(x: w * 0.48, y: h * 0.25))
                        silk.addLine(to: CGPoint(x: w, y: h))
                        silk.addLine(to: CGPoint(x: 0, y: h))
                        silk.closeSubpath()
                        ctx.fill(silk, with: .color(Color.white.opacity(0.15)))
                    }
                }
            }
        }
    }
}

struct TelefamCreatePostFlowView: View {
    @ObservedObject var viewModel: AppleAuthViewModel

    var body: some View {
        Group {
            switch viewModel.postComposer.screenMode {
            case .composer:
                AppleCreatePostComposerView(viewModel: viewModel)
            case .mediaReview:
                ApplePostMediaReviewView(viewModel: viewModel)
            case .progress:
                ApplePostPublishProgressView(viewModel: viewModel)
            }
        }
        .background(TelefamColors.black.ignoresSafeArea())
    }
}

private struct AppleCreatePostComposerView: View {
    @ObservedObject var viewModel: AppleAuthViewModel

    @State private var photoItems: [PhotosPickerItem] = []
    @State private var videoItem: PhotosPickerItem? = nil
    @State private var showFontsSheet = false
    @State private var showColorsSheet = false
    @State private var showBackgroundsSheet = false
    @State private var worriedPlaceholder = ""

    private var state: ApplePostComposerState { viewModel.postComposer }
    private var activeBg: ApplePostBackgroundPreset? {
        ApplePostComposerCatalog.backgrounds.first(where: { $0.id == state.backgroundId })
    }
    private var canProceed: Bool {
        !state.text.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty ||
        !state.photos.isEmpty ||
        state.video != nil
    }

    var body: some View {
        VStack(spacing: 0) {
            topHeaderBar

            ScrollView {
                VStack(alignment: .leading, spacing: 18) {
                    Text("Create Post")
                        .font(.system(size: 32, weight: .bold))
                        .foregroundColor(TelefamColors.textPrimary)

                    authorAndAudienceRow

                    editorCard

                    if let err = state.mediaErrorMessage {
                        HStack(spacing: 8) {
                            Image(systemName: "exclamationmark.triangle.fill")
                                .foregroundColor(TelefamColors.crimsonBright)
                            Text(err)
                                .font(.system(size: 13))
                                .foregroundColor(TelefamColors.textPrimary)
                        }
                        .padding(12)
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .background(TelefamColors.crimsonBright.opacity(0.14))
                        .clipShape(RoundedRectangle(cornerRadius: 12))
                    }

                    if !state.photos.isEmpty || state.video != nil {
                        attachedMediaBanner
                    }

                    if state.isPreparingMedia {
                        HStack(spacing: 10) {
                            ProgressView().tint(TelefamColors.crimsonBright)
                            Text("Preparing media...")
                                .font(.system(size: 13, weight: .medium))
                                .foregroundColor(TelefamColors.textSecondary)
                        }
                    }

                    bottomActionCardsRow
                }
                .padding(.horizontal, 18)
                .padding(.top, 10)
                .padding(.bottom, 28)
            }
        }
        .task(id: state.text.isEmpty) {
            await runWorriedAutotypeLoop()
        }
        .onChange(of: photoItems) { items in
            guard !items.isEmpty else { return }
            let picked = items
            photoItems = []
            viewModel.handlePostPhotosPicked(picked)
        }
        .onChange(of: videoItem) { item in
            guard let item else { return }
            videoItem = nil
            viewModel.handlePostVideoPicked(item)
        }
        .sheet(isPresented: $showFontsSheet) {
            ApplePostFontsSheet(
                selectedFontId: state.fontId,
                fontSizeSp: state.fontSizeSp,
                onSelectFont: { viewModel.selectPostFont($0) },
                onChangeSize: { viewModel.setPostFontSize($0) }
            )
            .presentationDetents([.medium])
        }
        .sheet(isPresented: $showColorsSheet) {
            ApplePostColorsSheet(
                selectedHex: state.textColorHex,
                onSelectHex: { viewModel.selectPostTextColor($0) }
            )
            .presentationDetents([.height(220)])
        }
        .sheet(isPresented: $showBackgroundsSheet) {
            ApplePostBackgroundsSheet(
                selectedBackgroundId: state.backgroundId,
                onSelectBackground: {
                    viewModel.selectPostBackground($0)
                    showBackgroundsSheet = false
                }
            )
            .presentationDetents([.medium, .large])
        }
    }

    private var topHeaderBar: some View {
        HStack {
            Button(action: viewModel.cancelPostComposerAndReturnHome) {
                Image(systemName: "chevron.left")
                    .font(.system(size: 20, weight: .semibold))
                    .foregroundColor(TelefamColors.crimsonBright)
                    .frame(width: 48, height: 48)
            }

            HStack(spacing: 0) {
                Text("Tele").foregroundColor(TelefamColors.textPrimary)
                Text("fam").foregroundColor(TelefamColors.crimsonBright)
            }
            .font(.system(size: 24, weight: .heavy, design: .rounded))

            Spacer()

            Button {
                if !state.photos.isEmpty || state.video != nil {
                    viewModel.setPostScreenMode(.mediaReview)
                } else {
                    viewModel.publishPost()
                }
            } label: {
                Text("Post")
                    .font(.system(size: 16, weight: .bold))
                    .foregroundColor(.white)
                    .padding(.horizontal, 26)
                    .frame(height: 44)
                    .background(
                        LinearGradient(
                            colors: canProceed ? [TelefamColors.crimsonBright, TelefamColors.crimson] : [TelefamColors.cardBorder, TelefamColors.inputBorder],
                            startPoint: .top,
                            endPoint: .bottom
                        )
                    )
                    .clipShape(Capsule())
            }
            .disabled(!canProceed || state.isPreparingMedia)
        }
        .padding(.horizontal, 12)
        .padding(.vertical, 8)
    }

    private var authorAndAudienceRow: some View {
        HStack(spacing: 12) {
            ZStack(alignment: .bottomTrailing) {
                if let local = viewModel.session?.localAvatarPath,
                   !local.isEmpty,
                   let img = UIImage(contentsOfFile: local) {
                    Image(uiImage: img)
                        .resizable()
                        .scaledToFill()
                        .frame(width: 48, height: 48)
                        .clipShape(Circle())
                } else {
                    Circle()
                        .fill(TelefamColors.crimson)
                        .frame(width: 48, height: 48)
                        .overlay(
                            Text(String((viewModel.session?.displayName.first ?? "T")).uppercased())
                                .font(.system(size: 20, weight: .bold))
                                .foregroundColor(.white)
                        )
                }

                Circle()
                    .fill(TelefamColors.friendsGreen)
                    .frame(width: 13, height: 13)
                    .overlay(Circle().stroke(TelefamColors.black, lineWidth: 2))
            }

            Text(viewModel.session?.displayName ?? "telefamuser")
                .font(.system(size: 16, weight: .bold))
                .foregroundColor(TelefamColors.textPrimary)
                .lineLimit(1)

            Menu {
                ForEach(ApplePostAudience.allCases, id: \.self) { audience in
                    Button {
                        viewModel.selectPostAudience(audience)
                    } label: {
                        Label(audience.label, systemImage: audience.systemIcon)
                    }
                }
            } label: {
                HStack(spacing: 6) {
                    Image(systemName: state.audience.systemIcon)
                        .font(.system(size: 13, weight: .semibold))
                    Text(state.audience.label)
                        .font(.system(size: 14, weight: .semibold))
                    Image(systemName: "chevron.down")
                        .font(.system(size: 11, weight: .semibold))
                }
                .foregroundColor(TelefamColors.textPrimary)
                .padding(.horizontal, 14)
                .frame(height: 36)
                .background(TelefamColors.inputBg)
                .clipShape(Capsule())
                .overlay(Capsule().stroke(TelefamColors.inputBorder, lineWidth: 1))
            }

            Spacer()
        }
    }

    private var editorCard: some View {
        let baseTextColor: Color = activeBg != nil && state.textColorHex == "#111116"
            ? .white
            : (activeBg != nil && state.textColorHex == "#FFFFFF" ? .white : ApplePostComposerCatalog.parseColor(state.textColorHex))

        return VStack(spacing: 0) {
            ZStack(alignment: activeBg == nil ? .topLeading : .center) {
                if let bg = activeBg {
                    ApplePostBackgroundArtwork(preset: bg)
                }

                if state.text.isEmpty {
                    Text(worriedPlaceholder)
                        .font(ApplePostComposerCatalog.resolveFont(id: state.fontId, size: CGFloat(state.fontSizeSp), bold: state.isBold))
                        .foregroundColor((activeBg != nil ? Color.white : TelefamColors.textSecondary).opacity(0.65))
                        .multilineTextAlignment(activeBg == nil ? .leading : .center)
                        .padding(18)
                        .allowsHitTesting(false)
                }

                TextEditor(text: Binding(
                    get: { state.text },
                    set: { viewModel.updatePostText($0) }
                ))
                .scrollContentBackground(.hidden)
                .font(ApplePostComposerCatalog.resolveFont(id: state.fontId, size: CGFloat(state.fontSizeSp), bold: state.isBold))
                .italic(state.isItalic)
                .underline(state.isUnderline)
                .foregroundColor(baseTextColor)
                .multilineTextAlignment(activeBg == nil ? .leading : .center)
                .padding(12)
                .frame(minHeight: activeBg == nil ? 170 : 210)
            }
            .frame(minHeight: activeBg == nil ? 170 : 210)
            .clipShape(RoundedRectangle(cornerRadius: 18, style: .continuous))

            Divider().background(TelefamColors.cardBorder)

            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 8) {
                    formatToggleButton(label: "B", active: state.isBold, action: viewModel.togglePostBold)
                    formatToggleButton(label: "I", active: state.isItalic, italic: true, action: viewModel.togglePostItalic)
                    formatToggleButton(label: "U", active: state.isUnderline, underline: true, action: viewModel.togglePostUnderline)

                    Button(action: viewModel.cyclePostFontSize) {
                        Text("Aa")
                            .font(.system(size: 14, weight: .bold))
                            .foregroundColor(TelefamColors.textPrimary)
                            .frame(width: 40, height: 40)
                            .background(TelefamColors.inputBg)
                            .clipShape(RoundedRectangle(cornerRadius: 12))
                            .overlay(RoundedRectangle(cornerRadius: 12).stroke(TelefamColors.inputBorder, lineWidth: 1))
                    }

                    Button { showColorsSheet = true } label: {
                        Image(systemName: "paintpalette.fill")
                            .font(.system(size: 16))
                            .foregroundColor(ApplePostComposerCatalog.parseColor(state.textColorHex))
                            .frame(width: 40, height: 40)
                            .background(TelefamColors.inputBg)
                            .clipShape(RoundedRectangle(cornerRadius: 12))
                            .overlay(RoundedRectangle(cornerRadius: 12).stroke(TelefamColors.inputBorder, lineWidth: 1))
                    }

                    ForEach(ApplePostComposerCatalog.backgrounds) { bg in
                        let selected = state.backgroundId == bg.id
                        Button {
                            viewModel.selectPostBackground(selected ? "none" : bg.id)
                        } label: {
                            ApplePostBackgroundArtwork(preset: bg)
                                .frame(width: 40, height: 40)
                                .clipShape(RoundedRectangle(cornerRadius: 10, style: .continuous))
                                .overlay(
                                    RoundedRectangle(cornerRadius: 10, style: .continuous)
                                        .stroke(selected ? TelefamColors.crimsonBright : Color.clear, lineWidth: 2)
                                )
                        }
                    }

                    Button { showBackgroundsSheet = true } label: {
                        Image(systemName: "ellipsis")
                            .font(.system(size: 16, weight: .bold))
                            .foregroundColor(TelefamColors.textPrimary)
                            .frame(width: 40, height: 40)
                            .background(TelefamColors.inputBg)
                            .clipShape(RoundedRectangle(cornerRadius: 12))
                            .overlay(RoundedRectangle(cornerRadius: 12).stroke(TelefamColors.inputBorder, lineWidth: 1))
                    }
                }
                .padding(.horizontal, 12)
                .padding(.vertical, 10)
            }
        }
        .background(TelefamColors.cardBg)
        .clipShape(RoundedRectangle(cornerRadius: 22, style: .continuous))
        .overlay(RoundedRectangle(cornerRadius: 22, style: .continuous).stroke(TelefamColors.cardBorder, lineWidth: 1))
    }

    private func formatToggleButton(
        label: String,
        active: Bool,
        italic: Bool = false,
        underline: Bool = false,
        action: @escaping () -> Void
    ) -> some View {
        Button(action: action) {
            Text(label)
                .font(.system(size: 15, weight: .bold))
                .italic(italic)
                .underline(underline)
                .foregroundColor(active ? TelefamColors.crimsonBright : TelefamColors.textPrimary)
                .frame(width: 40, height: 40)
                .background(active ? TelefamColors.crimsonBright.opacity(0.16) : TelefamColors.inputBg)
                .clipShape(RoundedRectangle(cornerRadius: 12))
                .overlay(
                    RoundedRectangle(cornerRadius: 12)
                        .stroke(active ? TelefamColors.crimsonBright : TelefamColors.inputBorder, lineWidth: 1)
                )
        }
    }

    private var attachedMediaBanner: some View {
        Button {
            viewModel.setPostScreenMode(.mediaReview)
        } label: {
            HStack {
                Image(systemName: state.video != nil ? "video.fill" : "photo.stack.fill")
                    .foregroundColor(TelefamColors.crimsonBright)
                Text(state.video != nil ? "Edit Video, Trim & Cover" : "\(state.photos.count) Photo(s) Ready • Review")
                    .font(.system(size: 14, weight: .semibold))
                    .foregroundColor(TelefamColors.textPrimary)
                Spacer()
                Image(systemName: "chevron.right")
                    .foregroundColor(TelefamColors.textSecondary)
            }
            .padding(14)
            .background(TelefamColors.cardBg)
            .clipShape(RoundedRectangle(cornerRadius: 16))
            .overlay(RoundedRectangle(cornerRadius: 16).stroke(TelefamColors.crimsonBright.opacity(0.4), lineWidth: 1))
        }
    }

    private var bottomActionCardsRow: some View {
        HStack(spacing: 12) {
            PhotosPicker(
                selection: $photoItems,
                maxSelectionCount: ApplePostComposerCatalog.maxPostPhotos,
                matching: .images,
                photoLibrary: .shared()
            ) {
                actionCard(icon: "photo.on.rectangle.angled", label: "Add Photo", iconTint: TelefamColors.textPrimary)
            }

            PhotosPicker(
                selection: $videoItem,
                matching: .videos,
                photoLibrary: .shared()
            ) {
                actionCard(icon: "play.circle", label: "Add Video", iconTint: TelefamColors.textPrimary)
            }

            Button { showFontsSheet = true } label: {
                VStack(spacing: 8) {
                    Text("Aa")
                        .font(.system(size: 24, weight: .heavy))
                        .foregroundColor(TelefamColors.crimsonBright)
                    Text("Fonts")
                        .font(.system(size: 13, weight: .semibold))
                        .foregroundColor(TelefamColors.textPrimary)
                }
                .frame(maxWidth: .infinity)
                .frame(height: 86)
                .background(TelefamColors.cardBg)
                .clipShape(RoundedRectangle(cornerRadius: 18, style: .continuous))
                .overlay(RoundedRectangle(cornerRadius: 18, style: .continuous).stroke(TelefamColors.cardBorder, lineWidth: 1))
            }
        }
    }

    private func actionCard(icon: String, label: String, iconTint: Color) -> some View {
        VStack(spacing: 8) {
            Image(systemName: icon)
                .font(.system(size: 22, weight: .medium))
                .foregroundColor(iconTint)
            Text(label)
                .font(.system(size: 13, weight: .semibold))
                .foregroundColor(TelefamColors.textPrimary)
        }
        .frame(maxWidth: .infinity)
        .frame(height: 86)
        .background(TelefamColors.cardBg)
        .clipShape(RoundedRectangle(cornerRadius: 18, style: .continuous))
        .overlay(RoundedRectangle(cornerRadius: 18, style: .continuous).stroke(TelefamColors.cardBorder, lineWidth: 1))
    }

    private func runWorriedAutotypeLoop() async {
        guard state.text.isEmpty else {
            worriedPlaceholder = ""
            return
        }
        var idx = 0
        while !Task.isCancelled && state.text.isEmpty {
            let prompt = ApplePostComposerCatalog.worriedAutotypePrompts[idx % ApplePostComposerCatalog.worriedAutotypePrompts.count]
            for i in 1...prompt.count {
                if Task.isCancelled || !state.text.isEmpty { return }
                worriedPlaceholder = String(prompt.prefix(i))
                try? await Task.sleep(nanoseconds: 42_000_000)
            }
            try? await Task.sleep(nanoseconds: 1_150_000_000)
            for i in stride(from: prompt.count, through: 0, by: -1) {
                if Task.isCancelled || !state.text.isEmpty { return }
                worriedPlaceholder = String(prompt.prefix(i))
                try? await Task.sleep(nanoseconds: 24_000_000)
            }
            try? await Task.sleep(nanoseconds: 250_000_000)
            idx += 1
        }
    }
}

private struct ApplePostMediaReviewView: View {
    @ObservedObject var viewModel: AppleAuthViewModel
    @State private var addMorePhotos: [PhotosPickerItem] = []
    @State private var customThumbItem: PhotosPickerItem? = nil
    @State private var showSubtitleImporter = false
    @State private var player: AVPlayer? = nil

    private var state: ApplePostComposerState { viewModel.postComposer }

    var body: some View {
        VStack(spacing: 0) {
            HStack {
                Button {
                    viewModel.setPostScreenMode(.composer)
                } label: {
                    Image(systemName: "chevron.left")
                        .font(.system(size: 20, weight: .semibold))
                        .foregroundColor(TelefamColors.crimsonBright)
                        .frame(width: 48, height: 48)
                }
                Text("Media & Details")
                    .font(.system(size: 18, weight: .bold))
                    .foregroundColor(TelefamColors.textPrimary)
                Spacer()
                Button(action: viewModel.publishPost) {
                    Text("Post")
                        .font(.system(size: 15, weight: .bold))
                        .foregroundColor(.white)
                        .padding(.horizontal, 24)
                        .frame(height: 40)
                        .background(TelefamColors.crimsonBright)
                        .clipShape(Capsule())
                }
            }
            .padding(.horizontal, 12)
            .padding(.vertical, 8)

            ScrollView {
                VStack(alignment: .leading, spacing: 18) {
                    if !state.photos.isEmpty {
                        photosSection
                    }
                    if let video = state.video {
                        videoSection(video)
                    }

                    descriptionSection
                    hashtagsSection
                }
                .padding(.horizontal, 18)
                .padding(.bottom, 32)
            }
        }
        .onChange(of: addMorePhotos) { items in
            guard !items.isEmpty else { return }
            let picked = items
            addMorePhotos = []
            viewModel.handlePostPhotosPicked(picked)
        }
        .onChange(of: customThumbItem) { item in
            guard let item else { return }
            customThumbItem = nil
            viewModel.handleCustomVideoThumbnailPicked(item)
        }
        .fileImporter(
            isPresented: $showSubtitleImporter,
            allowedContentTypes: [.plainText, UTType(filenameExtension: "vtt") ?? .plainText, UTType(filenameExtension: "srt") ?? .plainText]
        ) { result in
            if case .success(let url) = result {
                viewModel.attachVideoSubtitle(url: url)
            }
        }
    }

    private var photosSection: some View {
        let idx = min(state.activePhotoIndex, max(0, state.photos.count - 1))
        return VStack(alignment: .leading, spacing: 12) {
            TabView(selection: Binding(
                get: { idx },
                set: { viewModel.selectPostPhotoIndex($0) }
            )) {
                ForEach(Array(state.photos.enumerated()), id: \.element.id) { index, photo in
                    Image(uiImage: photo.prepared.previewImage)
                        .resizable()
                        .scaledToFill()
                        .frame(maxWidth: .infinity, height: 280)
                        .clipped()
                        .tag(index)
                }
            }
            .tabViewStyle(.page(indexDisplayMode: .automatic))
            .frame(height: 280)
            .clipShape(RoundedRectangle(cornerRadius: 20, style: .continuous))

            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 10) {
                    ForEach(Array(state.photos.enumerated()), id: \.element.id) { index, photo in
                        ZStack(alignment: .topTrailing) {
                            Image(uiImage: photo.prepared.previewImage)
                                .resizable()
                                .scaledToFill()
                                .frame(width: 64, height: 64)
                                .clipShape(RoundedRectangle(cornerRadius: 12))
                                .overlay(
                                    RoundedRectangle(cornerRadius: 12)
                                        .stroke(index == idx ? TelefamColors.crimsonBright : Color.clear, lineWidth: 2)
                                )
                                .onTapGesture { viewModel.selectPostPhotoIndex(index) }

                            Button {
                                viewModel.removePostPhoto(at: index)
                            } label: {
                                Image(systemName: "xmark.circle.fill")
                                    .foregroundColor(.white)
                                    .background(Circle().fill(Color.black.opacity(0.75)))
                            }
                            .offset(x: 4, y: -4)
                        }
                    }

                    if state.photos.count < ApplePostComposerCatalog.maxPostPhotos {
                        PhotosPicker(
                            selection: $addMorePhotos,
                            maxSelectionCount: ApplePostComposerCatalog.maxPostPhotos - state.photos.count,
                            matching: .images,
                            photoLibrary: .shared()
                        ) {
                            VStack {
                                Image(systemName: "plus")
                                    .font(.system(size: 20, weight: .bold))
                                    .foregroundColor(TelefamColors.crimsonBright)
                            }
                            .frame(width: 64, height: 64)
                            .background(TelefamColors.cardBg)
                            .clipShape(RoundedRectangle(cornerRadius: 12))
                            .overlay(RoundedRectangle(cornerRadius: 12).stroke(TelefamColors.cardBorder, lineWidth: 1))
                        }
                    }
                }
            }

            if idx < state.photos.count {
                TextField("Photo caption (optional)", text: Binding(
                    get: { state.photos[idx].caption },
                    set: { viewModel.updatePostPhotoCaption(at: idx, caption: $0) }
                ))
                .padding(14)
                .foregroundColor(TelefamColors.textPrimary)
                .background(TelefamColors.inputBg)
                .clipShape(RoundedRectangle(cornerRadius: 14))
                .overlay(RoundedRectangle(cornerRadius: 14).stroke(TelefamColors.inputBorder, lineWidth: 1))
            }
        }
    }

    private func videoSection(_ video: AppleSelectedPostVideo) -> some View {
        let totalSec = max(1.0, Double(video.inspected.durationMs) / 1000.0)
        return VStack(alignment: .leading, spacing: 14) {
            ZStack(alignment: .topTrailing) {
                VideoPlayer(player: player)
                    .frame(height: 240)
                    .clipShape(RoundedRectangle(cornerRadius: 20, style: .continuous))
                    .onAppear {
                        let p = AVPlayer(url: video.inspected.fileUrl)
                        player = p
                    }

                Button(action: viewModel.removePostVideo) {
                    Image(systemName: "trash.circle.fill")
                        .font(.system(size: 28))
                        .foregroundColor(.white)
                        .padding(10)
                }
            }

            VStack(alignment: .leading, spacing: 8) {
                HStack {
                    Label("Trim", systemImage: "scissors")
                        .font(.system(size: 14, weight: .bold))
                        .foregroundColor(TelefamColors.textPrimary)
                    Spacer()
                    Text("\(formatMs(video.trimStartMs)) - \(formatMs(video.trimEndMs))")
                        .font(.system(size: 13, design: .monospaced))
                        .foregroundColor(TelefamColors.crimsonBright)
                }

                Slider(
                    value: Binding(
                        get: { Double(video.trimStartMs) / 1000.0 },
                        set: { newStart in
                            let clamped = min(newStart, max(0, (Double(video.trimEndMs) / 1000.0) - 0.5))
                            let ms = Int64(clamped * 1000.0)
                            viewModel.updateVideoTrim(startMs: ms, endMs: video.trimEndMs)
                            player?.seek(to: CMTime(value: ms, timescale: 1000))
                        }
                    ),
                    in: 0...totalSec,
                    onEditingChanged: { editing in if !editing { viewModel.refreshVideoThumbnails() } }
                )
                .tint(TelefamColors.crimsonBright)

                Slider(
                    value: Binding(
                        get: { Double(video.trimEndMs) / 1000.0 },
                        set: { newEnd in
                            let clamped = max(newEnd, (Double(video.trimStartMs) / 1000.0) + 0.5)
                            viewModel.updateVideoTrim(startMs: video.trimStartMs, endMs: min(video.inspected.durationMs, Int64(clamped * 1000.0)))
                        }
                    ),
                    in: 0...totalSec,
                    onEditingChanged: { editing in if !editing { viewModel.refreshVideoThumbnails() } }
                )
                .tint(TelefamColors.crimsonBright)
            }
            .padding(14)
            .background(TelefamColors.cardBg)
            .clipShape(RoundedRectangle(cornerRadius: 16))

            VStack(alignment: .leading, spacing: 8) {
                Text("Cover Thumbnail")
                    .font(.system(size: 14, weight: .bold))
                    .foregroundColor(TelefamColors.textPrimary)

                ScrollView(.horizontal, showsIndicators: false) {
                    HStack(spacing: 10) {
                        ForEach(Array(video.suggestedThumbnails.enumerated()), id: \.offset) { idx, img in
                            let selected = video.customThumbPrepared == nil && video.selectedThumbIndex == idx
                            Image(uiImage: img)
                                .resizable()
                                .scaledToFill()
                                .frame(width: 72, height: 72)
                                .clipShape(RoundedRectangle(cornerRadius: 12))
                                .overlay(
                                    RoundedRectangle(cornerRadius: 12)
                                        .stroke(selected ? TelefamColors.crimsonBright : Color.clear, lineWidth: 2.5)
                                )
                                .onTapGesture { viewModel.selectVideoSuggestedThumbnail(idx) }
                        }

                        PhotosPicker(selection: $customThumbItem, matching: .images, photoLibrary: .shared()) {
                            ZStack {
                                if let custom = video.customThumbPrepared {
                                    Image(uiImage: custom.previewImage)
                                        .resizable()
                                        .scaledToFill()
                                        .frame(width: 72, height: 72)
                                        .clipShape(RoundedRectangle(cornerRadius: 12))
                                        .overlay(RoundedRectangle(cornerRadius: 12).stroke(TelefamColors.crimsonBright, lineWidth: 2.5))
                                } else {
                                    VStack(spacing: 4) {
                                        Image(systemName: "plus")
                                            .font(.system(size: 18, weight: .bold))
                                            .foregroundColor(TelefamColors.crimsonBright)
                                        Text("Upload")
                                            .font(.system(size: 11, weight: .semibold))
                                            .foregroundColor(TelefamColors.textSecondary)
                                    }
                                    .frame(width: 72, height: 72)
                                    .background(TelefamColors.cardBg)
                                    .clipShape(RoundedRectangle(cornerRadius: 12))
                                    .overlay(RoundedRectangle(cornerRadius: 12).stroke(TelefamColors.cardBorder, lineWidth: 1))
                                }
                            }
                        }
                    }
                }
            }

            Button { showSubtitleImporter = true } label: {
                HStack(spacing: 10) {
                    Image(systemName: "captions.bubble")
                        .foregroundColor(TelefamColors.crimsonBright)
                    Text(video.subtitleExt != nil ? "Subtitles attached (.\(video.subtitleExt!))" : "Attach subtitles (.vtt / .srt)")
                        .font(.system(size: 14, weight: .semibold))
                        .foregroundColor(TelefamColors.textPrimary)
                    Spacer()
                }
                .padding(14)
                .background(TelefamColors.cardBg)
                .clipShape(RoundedRectangle(cornerRadius: 14))
                .overlay(RoundedRectangle(cornerRadius: 14).stroke(TelefamColors.cardBorder, lineWidth: 1))
            }
        }
    }

    private var descriptionSection: some View {
        VStack(alignment: .leading, spacing: 8) {
            Text("Description")
                .font(.system(size: 14, weight: .bold))
                .foregroundColor(TelefamColors.textPrimary)
            TextEditor(text: Binding(
                get: { state.description },
                set: { viewModel.updatePostDescription($0) }
            ))
            .scrollContentBackground(.hidden)
            .foregroundColor(TelefamColors.textPrimary)
            .padding(10)
            .frame(minHeight: 96)
            .background(TelefamColors.inputBg)
            .clipShape(RoundedRectangle(cornerRadius: 14))
            .overlay(RoundedRectangle(cornerRadius: 14).stroke(TelefamColors.inputBorder, lineWidth: 1))
        }
    }

    private var hashtagsSection: some View {
        VStack(alignment: .leading, spacing: 10) {
            Text("Hashtags")
                .font(.system(size: 14, weight: .bold))
                .foregroundColor(TelefamColors.textPrimary)

            HStack(spacing: 8) {
                TextField("#tag", text: Binding(
                    get: { state.hashtagInput },
                    set: { viewModel.updatePostHashtagInput($0) }
                ))
                .autocorrectionDisabled()
                .textInputAutocapitalization(.never)
                .foregroundColor(TelefamColors.textPrimary)
                .padding(.horizontal, 14)
                .frame(height: 46)
                .background(TelefamColors.inputBg)
                .clipShape(Capsule())
                .overlay(Capsule().stroke(TelefamColors.inputBorder, lineWidth: 1))

                Button(action: viewModel.commitPendingHashtag) {
                    Image(systemName: "plus")
                        .font(.system(size: 16, weight: .bold))
                        .foregroundColor(.white)
                        .frame(width: 46, height: 46)
                        .background(TelefamColors.crimsonBright)
                        .clipShape(Circle())
                }
            }

            if !state.hashtags.isEmpty {
                ScrollView(.horizontal, showsIndicators: false) {
                    HStack(spacing: 8) {
                        ForEach(state.hashtags, id: \.self) { tag in
                            HStack(spacing: 6) {
                                Text("#\(tag)")
                                    .font(.system(size: 13, weight: .semibold))
                                    .foregroundColor(TelefamColors.crimsonBright)
                                Button { viewModel.removePostHashtag(tag) } label: {
                                    Image(systemName: "xmark")
                                        .font(.system(size: 11, weight: .bold))
                                        .foregroundColor(TelefamColors.textSecondary)
                                }
                            }
                            .padding(.horizontal, 12)
                            .padding(.vertical, 8)
                            .background(TelefamColors.crimsonBright.opacity(0.14))
                            .clipShape(Capsule())
                        }
                    }
                }
            }
        }
    }

    private func formatMs(_ ms: Int64) -> String {
        let total = max(0, Int(ms / 1000))
        return String(format: "%d:%02d", total / 60, total % 60)
    }
}

private struct ApplePostPublishProgressView: View {
    @ObservedObject var viewModel: AppleAuthViewModel

    private var state: ApplePostComposerState { viewModel.postComposer }

    var body: some View {
        VStack(spacing: 24) {
            Spacer()

            VStack(spacing: 20) {
                stepRow(
                    title: "Uploading",
                    icon: "arrow.up.circle.fill",
                    state: uploadingState,
                    progress: Double(state.uploadProgressPct) / 100.0
                )

                stepRow(
                    title: "Processing",
                    icon: "cpu.fill",
                    state: processingState,
                    progress: Double(state.serverProgressPct) / 100.0
                )

                stepRow(
                    title: "Posted",
                    icon: "checkmark.circle.fill",
                    state: postedState,
                    progress: state.publishStep == .posted ? 1.0 : 0.0
                )
            }
            .padding(22)
            .background(TelefamColors.cardBg)
            .clipShape(RoundedRectangle(cornerRadius: 24, style: .continuous))
            .overlay(RoundedRectangle(cornerRadius: 24, style: .continuous).stroke(TelefamColors.cardBorder, lineWidth: 1))
            .padding(.horizontal, 20)

            if state.publishStep == .failed {
                VStack(spacing: 12) {
                    Text(state.isNetworkUnreachable ? "No internet connection" : (state.publishErrorMessage ?? "Error has occurred, try again"))
                        .font(.system(size: 14, weight: .medium))
                        .foregroundColor(TelefamColors.crimsonBright)
                        .multilineTextAlignment(.center)

                    HStack(spacing: 12) {
                        Button {
                            viewModel.setPostScreenMode(state.photos.isEmpty && state.video == nil ? .composer : .mediaReview)
                        } label: {
                            Text("Back")
                                .font(.system(size: 15, weight: .semibold))
                                .foregroundColor(TelefamColors.textPrimary)
                                .padding(.horizontal, 22)
                                .frame(height: 46)
                                .background(TelefamColors.inputBg)
                                .clipShape(Capsule())
                        }

                        Button(action: viewModel.publishPost) {
                            Text("Retry")
                                .font(.system(size: 15, weight: .bold))
                                .foregroundColor(.white)
                                .padding(.horizontal, 28)
                                .frame(height: 46)
                                .background(TelefamColors.crimsonBright)
                                .clipShape(Capsule())
                        }
                    }
                }
                .padding(.horizontal, 20)
            } else if state.publishStep == .posted {
                Button(action: viewModel.cancelPostComposerAndReturnHome) {
                    Text("Done")
                        .font(.system(size: 16, weight: .bold))
                        .foregroundColor(.white)
                        .frame(maxWidth: .infinity)
                        .frame(height: 50)
                        .background(TelefamColors.friendsGreenDeep)
                        .clipShape(Capsule())
                }
                .padding(.horizontal, 20)
            }

            Spacer()
        }
    }

    private enum StepVisual { case waiting, active, complete, failed }

    private var uploadingState: StepVisual {
        switch state.publishStep {
        case .uploading: return .active
        case .processing, .posted: return .complete
        case .failed: return state.uploadProgressPct >= 100 ? .complete : .failed
        case .idle: return .waiting
        }
    }

    private var processingState: StepVisual {
        switch state.publishStep {
        case .uploading, .idle: return .waiting
        case .processing: return .active
        case .posted: return .complete
        case .failed: return state.uploadProgressPct >= 100 ? .failed : .waiting
        }
    }

    private var postedState: StepVisual {
        state.publishStep == .posted ? .complete : .waiting
    }

    private func stepRow(title: String, icon: String, state visual: StepVisual, progress: Double) -> some View {
        let tint: Color = switch visual {
        case .waiting: TelefamColors.textSecondary
        case .active: TelefamColors.crimsonBright
        case .complete: TelefamColors.friendsGreen
        case .failed: TelefamColors.crimsonBright
        }

        return VStack(alignment: .leading, spacing: 8) {
            HStack(spacing: 12) {
                Image(systemName: icon)
                    .font(.system(size: 22))
                    .foregroundColor(tint)
                Text(title)
                    .font(.system(size: 16, weight: .bold))
                    .foregroundColor(visual == .waiting ? TelefamColors.textSecondary : TelefamColors.textPrimary)
                Spacer()
                if visual == .active {
                    Text("\(Int(progress * 100))%")
                        .font(.system(size: 13, weight: .bold, design: .monospaced))
                        .foregroundColor(TelefamColors.crimsonBright)
                } else if visual == .complete {
                    Image(systemName: "checkmark")
                        .font(.system(size: 14, weight: .bold))
                        .foregroundColor(TelefamColors.friendsGreen)
                }
            }

            if visual == .active {
                ProgressView(value: progress)
                    .tint(TelefamColors.crimsonBright)
            }
        }
    }
}

private struct ApplePostFontsSheet: View {
    let selectedFontId: String
    let fontSizeSp: Int
    let onSelectFont: (String) -> Void
    let onChangeSize: (Int) -> Void

    var body: some View {
        NavigationStack {
            VStack(spacing: 16) {
                HStack {
                    Text("Size: \(fontSizeSp)pt")
                        .font(.system(size: 14, weight: .semibold))
                        .foregroundColor(TelefamColors.textSecondary)
                    Slider(
                        value: Binding(
                            get: { Double(fontSizeSp) },
                            set: { onChangeSize(Int($0)) }
                        ),
                        in: 14...32,
                        step: 1
                    )
                    .tint(TelefamColors.crimsonBright)
                }
                .padding(.horizontal, 18)

                ScrollView {
                    LazyVGrid(columns: [GridItem(.flexible()), GridItem(.flexible())], spacing: 12) {
                        ForEach(ApplePostComposerCatalog.fonts) { opt in
                            let selected = opt.id == selectedFontId
                            Button {
                                onSelectFont(opt.id)
                            } label: {
                                Text(opt.label)
                                    .font(ApplePostComposerCatalog.resolveFont(id: opt.id, size: 17, bold: false))
                                    .foregroundColor(selected ? .white : TelefamColors.textPrimary)
                                    .frame(maxWidth: .infinity)
                                    .frame(height: 52)
                                    .background(selected ? TelefamColors.crimsonBright : TelefamColors.cardBg)
                                    .clipShape(RoundedRectangle(cornerRadius: 14))
                                    .overlay(
                                        RoundedRectangle(cornerRadius: 14)
                                            .stroke(selected ? TelefamColors.crimsonBright : TelefamColors.cardBorder, lineWidth: 1)
                                    )
                            }
                        }
                    }
                    .padding(.horizontal, 18)
                }
            }
            .padding(.top, 16)
            .background(TelefamColors.black)
            .navigationTitle("Fonts")
            .navigationBarTitleDisplayMode(.inline)
        }
    }
}

private struct ApplePostColorsSheet: View {
    let selectedHex: String
    let onSelectHex: (String) -> Void

    var body: some View {
        VStack(spacing: 16) {
            Text("Text Color")
                .font(.system(size: 16, weight: .bold))
                .foregroundColor(TelefamColors.textPrimary)
            HStack(spacing: 14) {
                ForEach(ApplePostComposerCatalog.textColors, id: \.hex) { item in
                    let selected = item.hex.caseInsensitiveCompare(selectedHex) == .orderedSame
                    Button {
                        onSelectHex(item.hex)
                    } label: {
                        Circle()
                            .fill(item.color)
                            .frame(width: 34, height: 34)
                            .overlay(Circle().stroke(selected ? TelefamColors.crimsonBright : TelefamColors.inputBorder, lineWidth: selected ? 3 : 1))
                    }
                }
            }
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity)
        .background(TelefamColors.black)
    }
}

private struct ApplePostBackgroundsSheet: View {
    let selectedBackgroundId: String
    let onSelectBackground: (String) -> Void

    var body: some View {
        NavigationStack {
            ScrollView {
                LazyVGrid(columns: [GridItem(.flexible()), GridItem(.flexible()), GridItem(.flexible())], spacing: 12) {
                    Button {
                        onSelectBackground("none")
                    } label: {
                        Text("None")
                            .font(.system(size: 14, weight: .semibold))
                            .foregroundColor(TelefamColors.textPrimary)
                            .frame(maxWidth: .infinity)
                            .frame(height: 82)
                            .background(TelefamColors.cardBg)
                            .clipShape(RoundedRectangle(cornerRadius: 14))
                            .overlay(
                                RoundedRectangle(cornerRadius: 14)
                                    .stroke(selectedBackgroundId == "none" ? TelefamColors.crimsonBright : TelefamColors.cardBorder, lineWidth: 2)
                            )
                    }

                    ForEach(ApplePostComposerCatalog.backgrounds) { bg in
                        let selected = bg.id == selectedBackgroundId
                        Button {
                            onSelectBackground(bg.id)
                        } label: {
                            ApplePostBackgroundArtwork(preset: bg)
                                .frame(maxWidth: .infinity)
                                .frame(height: 82)
                                .clipShape(RoundedRectangle(cornerRadius: 14))
                                .overlay(
                                    RoundedRectangle(cornerRadius: 14)
                                        .stroke(selected ? TelefamColors.crimsonBright : Color.clear, lineWidth: 2.5)
                                )
                        }
                    }
                }
                .padding(18)
            }
            .background(TelefamColors.black)
            .navigationTitle("Backgrounds")
            .navigationBarTitleDisplayMode(.inline)
        }
    }
}
