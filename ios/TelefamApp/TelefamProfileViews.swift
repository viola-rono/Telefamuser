import PhotosUI
import SwiftUI

enum AppleProfileContentTab: String, CaseIterable {
    case posts = "Posts"
    case reposts = "Reposts"
    case locked = "Locked"
    case saved = "Saved"

    var iconName: String {
        switch self {
        case .posts: return "square.grid.2x2"
        case .reposts: return "arrow.2.squarepath"
        case .locked: return "lock"
        case .saved: return "bookmark"
        }
    }
}

struct AppleOwnerProfileView: View {
    @ObservedObject var viewModel: AppleAuthViewModel
    @State private var activeCoverIndex = 0
    @State private var copiedUsername = false
    @State private var selectedAvatarPhoto: PhotosPickerItem?
    @State private var selectedCoverPhoto: PhotosPickerItem?
    @State private var showFullAvatar = false
    @State private var bioExpanded = false

    private let coverTimer = Timer.publish(every: 5.0, on: .main, in: .common).autoconnect()

    private var session: CachedAppleSession? { viewModel.session }

    var body: some View {
        let covers = session?.coverImages ?? []
        let displayName = (session?.displayName.isEmpty == false ? session?.displayName : nil) ?? "telefamuser"
        let username = (session?.username.isEmpty == false ? session?.username : nil) ?? "telefamuser"
        let initial = String(displayName.trimmingCharacters(in: .whitespacesAndNewlines).prefix(1)).uppercased()
        let countryObj = viewModel.countries.first(where: { $0.iso2.caseInsensitiveCompare(session?.countryIso ?? "") == .orderedSame })

        ScrollView {
            VStack(spacing: 0) {
                // Header: Full-bleed cover banner + overlapping avatar + Edit/Settings buttons
                ZStack(alignment: .bottomLeading) {
                    VStack(spacing: 0) {
                        ZStack(alignment: .bottom) {
                            if covers.isEmpty {
                                AppleDefaultProfileBanner()
                            } else {
                                let safeIdx = min(activeCoverIndex, covers.count - 1)
                                let activeCover = covers[safeIdx]
                                TelefamCachedImageView(
                                    localPath: activeCover.localPath,
                                    remoteUrl: activeCover.remoteUrl,
                                    platform: viewModel.platformName
                                )
                                .id(activeCover.id)
                                .transition(.opacity)
                                .animation(.easeInOut(duration: 0.7), value: activeCoverIndex)
                            }

                            LinearGradient(
                                colors: [.clear, Color.black.opacity(0.55)],
                                startPoint: .top,
                                endPoint: .bottom
                            )
                            .frame(height: 80)

                            if covers.count > 1 {
                                HStack(spacing: 5) {
                                    ForEach(Array(covers.enumerated()), id: \.offset) { idx, _ in
                                        Capsule()
                                            .fill(idx == activeCoverIndex ? Color.white : Color.white.opacity(0.45))
                                            .frame(width: idx == activeCoverIndex ? 16 : 6, height: 6)
                                    }
                                }
                                .padding(.bottom, 14)
                            }

                            HStack {
                                Spacer()
                                Button {
                                    viewModel.showCoverManager = true
                                } label: {
                                    HStack(spacing: 7) {
                                        Image(systemName: "camera")
                                            .font(.system(size: 13, weight: .semibold))
                                        Text("Change\nBackground")
                                            .font(.system(size: 11, weight: .semibold))
                                            .multilineTextAlignment(.leading)
                                    }
                                    .foregroundColor(.white)
                                    .padding(.horizontal, 12)
                                    .padding(.vertical, 8)
                                    .background(Color.black.opacity(0.74))
                                    .clipShape(RoundedRectangle(cornerRadius: 14, style: .continuous))
                                    .overlay(
                                        RoundedRectangle(cornerRadius: 14, style: .continuous)
                                            .stroke(Color.white.opacity(0.2), lineWidth: 1)
                                    )
                                }
                            }
                            .padding(.trailing, 14)
                            .padding(.bottom, 12)
                        }
                        .frame(height: 230)
                        .clipped()

                        // Edit Profile & Settings row aligned to the right of the avatar
                        HStack(spacing: 8) {
                            Spacer().frame(width: 112)

                            Button {
                                viewModel.showEditProfile = true
                            } label: {
                                HStack(spacing: 6) {
                                    Image(systemName: "pencil")
                                        .font(.system(size: 13, weight: .semibold))
                                    Text("Edit Profile")
                                        .font(.system(size: 13, weight: .semibold))
                                        .lineLimit(1)
                                }
                                .foregroundColor(TelefamColors.textPrimary)
                                .frame(maxWidth: .infinity)
                                .frame(height: 44)
                                .background(TelefamColors.cardBg)
                                .clipShape(Capsule())
                                .overlay(Capsule().stroke(TelefamColors.inputBorder, lineWidth: 1))
                            }

                            Button {
                                viewModel.openSettings()
                            } label: {
                                HStack(spacing: 6) {
                                    Image(systemName: "gearshape")
                                        .font(.system(size: 13, weight: .semibold))
                                    Text("Settings")
                                        .font(.system(size: 13, weight: .semibold))
                                        .lineLimit(1)
                                }
                                .foregroundColor(TelefamColors.textPrimary)
                                .frame(maxWidth: .infinity)
                                .frame(height: 44)
                                .background(TelefamColors.cardBg)
                                .clipShape(Capsule())
                                .overlay(Capsule().stroke(TelefamColors.inputBorder, lineWidth: 1))
                            }
                        }
                        .padding(.horizontal, 16)
                        .padding(.top, 12)
                    }

                    // Overlapping clickable circular avatar + camera badge
                    ZStack(alignment: .bottomTrailing) {
                        Button {
                            showFullAvatar = true
                        } label: {
                            ZStack {
                                Circle()
                                    .fill(LinearGradient(colors: [TelefamColors.crimsonBright, TelefamColors.crimsonDeep], startPoint: .top, endPoint: .bottom))
                                    .frame(width: 94, height: 94)

                                if let session, !session.localAvatarPath.isEmpty || !session.avatarUrl.isEmpty {
                                    TelefamCachedImageView(
                                        localPath: session.localAvatarPath,
                                        remoteUrl: session.avatarUrl,
                                        platform: viewModel.platformName
                                    )
                                    .frame(width: 88, height: 88)
                                    .clipShape(Circle())
                                } else {
                                    Text(initial.isEmpty ? "T" : initial)
                                        .font(.system(size: 36, weight: .heavy))
                                        .foregroundColor(.white)
                                }
                            }
                            .overlay(Circle().stroke(TelefamColors.cardBg, lineWidth: 3.5))
                            .shadow(color: Color.black.opacity(0.22), radius: 8, y: 3)
                        }
                        .buttonStyle(.plain)

                        PhotosPicker(selection: $selectedAvatarPhoto, matching: .images, photoLibrary: .shared()) {
                            Image(systemName: "camera")
                                .font(.system(size: 13, weight: .semibold))
                                .foregroundColor(TelefamColors.crimsonBright)
                                .frame(width: 32, height: 32)
                                .background(TelefamColors.cardBg)
                                .clipShape(Circle())
                                .overlay(Circle().stroke(TelefamColors.inputBorder, lineWidth: 1))
                                .shadow(color: Color.black.opacity(0.18), radius: 4, y: 2)
                        }
                        .offset(x: 2, y: 2)
                    }
                    .padding(.leading, 16)
                    .padding(.bottom, 6)
                }

                // Identity & bio section
                VStack(alignment: .leading, spacing: 6) {
                    Text(displayName)
                        .font(.system(size: 24, weight: .bold))
                        .foregroundColor(TelefamColors.textPrimary)

                    HStack(spacing: 8) {
                        Button {
                            UIPasteboard.general.string = "@\(username)"
                            copiedUsername = true
                            DispatchQueue.main.asyncAfter(deadline: .now() + 1.8) {
                                copiedUsername = false
                            }
                        } label: {
                            HStack(spacing: 5) {
                                Text("@\(username)")
                                    .font(.system(size: 15, weight: .medium))
                                    .foregroundColor(TelefamColors.textSecondary)
                                Image(systemName: copiedUsername ? "checkmark" : "doc.on.doc")
                                    .font(.system(size: 12))
                                    .foregroundColor(copiedUsername ? TelefamColors.crimsonBright : TelefamColors.textSecondary)
                            }
                        }

                        if copiedUsername {
                            Text("Copied")
                                .font(.system(size: 11, weight: .semibold))
                                .foregroundColor(TelefamColors.crimsonBright)
                                .padding(.horizontal, 8)
                                .padding(.vertical, 3)
                                .background(TelefamColors.crimsonBright.opacity(0.14))
                                .clipShape(Capsule())
                        }
                    }

                    let bioText = session?.bio ?? ""
                    let isLongBio = bioText.count > 105 || bioText.filter({ $0 == "\n" }).count >= 2
                    VStack(alignment: .leading, spacing: 6) {
                        HStack(alignment: .top, spacing: 8) {
                            Text("❝")
                                .font(.system(size: 16, weight: .heavy))
                                .foregroundColor(TelefamColors.textPrimary)

                            if !bioText.isEmpty {
                                Text(bioText)
                                    .font(.system(size: 14))
                                    .foregroundColor(TelefamColors.textPrimary)
                                    .lineLimit(bioExpanded ? nil : 3)
                            }

                            if let flag = countryObj?.flag, !flag.isEmpty {
                                Text(flag).font(.system(size: 16))
                            }
                        }

                        if isLongBio {
                            Button {
                                bioExpanded.toggle()
                            } label: {
                                Text(bioExpanded ? "Read less" : "Read more")
                                    .font(.system(size: 13, weight: .semibold))
                                    .foregroundColor(TelefamColors.crimsonBright)
                            }
                        }
                    }
                    .padding(.top, 4)

                    if let err = viewModel.profileErrorMessage, !err.isEmpty {
                        Text(err)
                            .font(.system(size: 12, weight: .medium))
                            .foregroundColor(TelefamColors.crimsonBright)
                            .padding(.horizontal, 12)
                            .padding(.vertical, 8)
                            .frame(maxWidth: .infinity, alignment: .leading)
                            .background(TelefamColors.crimsonBright.opacity(0.14))
                            .clipShape(RoundedRectangle(cornerRadius: 12))
                            .padding(.top, 6)
                    }

                    if viewModel.isNetworkUnreachable {
                        Label("No internet", systemImage: "wifi.slash")
                            .font(.system(size: 12, weight: .medium))
                            .foregroundColor(TelefamColors.textSecondary)
                            .padding(.top, 4)
                    }
                }
                .frame(maxWidth: .infinity, alignment: .leading)
                .padding(.horizontal, 16)
                .padding(.top, 12)

                // Clickable Stats + Share Profile crimson pill
                HStack(spacing: 8) {
                    ownerStatButton(count: session?.followersCount ?? 0, label: "Followers") {
                        if let uid = session?.userId, !uid.isEmpty {
                            viewModel.openConnectionsList(targetUserId: uid, kind: "followers", allowedByPrivacy: true)
                        }
                    }

                    Rectangle()
                        .fill(TelefamColors.divider)
                        .frame(width: 1, height: 30)

                    ownerStatButton(count: session?.followingCount ?? 0, label: "Following") {
                        if let uid = session?.userId, !uid.isEmpty {
                            viewModel.openConnectionsList(targetUserId: uid, kind: "following", allowedByPrivacy: true)
                        }
                    }

                    Rectangle()
                        .fill(TelefamColors.divider)
                        .frame(width: 1, height: 30)

                    ownerStatButton(count: session?.subscribersCount ?? 0, label: "Subscribers") {
                        if let uid = session?.userId, !uid.isEmpty {
                            viewModel.openConnectionsList(targetUserId: uid, kind: "subscribers", allowedByPrivacy: true)
                        }
                    }

                    Button {
                        viewModel.openShareProfile()
                    } label: {
                        HStack(spacing: 5) {
                            Image(systemName: "square.and.arrow.up")
                                .font(.system(size: 13, weight: .semibold))
                            Text("Share Profile")
                                .font(.system(size: 12, weight: .bold))
                                .lineLimit(1)
                                .minimumScaleFactor(0.85)
                        }
                        .foregroundColor(.white)
                        .padding(.horizontal, 12)
                        .frame(height: 44)
                        .background(
                            LinearGradient(
                                colors: [TelefamColors.crimsonBright, TelefamColors.crimson, TelefamColors.crimsonDeep],
                                startPoint: .leading,
                                endPoint: .trailing
                            )
                        )
                        .clipShape(Capsule())
                    }
                }
                .padding(.horizontal, 14)
                .padding(.top, 16)

                // Horizontal Profile Tabs
                ScrollView(.horizontal, showsIndicators: false) {
                    HStack(spacing: 8) {
                        ForEach(AppleProfileContentTab.allCases, id: \.self) { tab in
                            let selected = viewModel.profileTab == tab
                            Button {
                                viewModel.profileTab = tab
                            } label: {
                                HStack(spacing: 6) {
                                    Image(systemName: tab.iconName)
                                        .font(.system(size: 13, weight: .semibold))
                                    Text(tab.rawValue)
                                        .font(.system(size: 13, weight: selected ? .bold : .medium))
                                }
                                .foregroundColor(selected ? .white : TelefamColors.textPrimary)
                                .padding(.horizontal, 16)
                                .frame(height: 40)
                                .background(selected ? TelefamColors.crimsonBright : TelefamColors.cardBg)
                                .clipShape(Capsule())
                                .overlay(
                                    Capsule().stroke(selected ? TelefamColors.crimsonBright : TelefamColors.inputBorder, lineWidth: 1)
                                )
                            }
                        }
                    }
                    .padding(.horizontal, 16)
                }
                .padding(.top, 18)

                // Coming soon section card
                VStack(spacing: 10) {
                    ZStack {
                        Circle()
                            .fill(TelefamColors.crimsonBright.opacity(0.14))
                            .frame(width: 56, height: 56)
                        Image(systemName: viewModel.profileTab.iconName)
                            .font(.system(size: 22, weight: .semibold))
                            .foregroundColor(TelefamColors.crimsonBright)
                    }
                    Text(viewModel.profileTab.rawValue)
                        .font(.system(size: 17, weight: .bold))
                        .foregroundColor(TelefamColors.textPrimary)
                    Text("Coming soon")
                        .font(.system(size: 13))
                        .foregroundColor(TelefamColors.textSecondary)
                }
                .frame(maxWidth: .infinity)
                .padding(.vertical, 30)
                .background(TelefamColors.cardBg)
                .clipShape(RoundedRectangle(cornerRadius: 20, style: .continuous))
                .overlay(RoundedRectangle(cornerRadius: 20, style: .continuous).stroke(TelefamColors.cardBorder, lineWidth: 1))
                .padding(.horizontal, 16)
                .padding(.top, 16)
                .padding(.bottom, 24)
            }
            .frame(maxWidth: 680)
            .frame(maxWidth: .infinity)
        }
        .ignoresSafeArea(edges: .top)
        .refreshable {
            await viewModel.refreshProfilePullDown()
        }
        .onReceive(coverTimer) { _ in
            let count = session?.coverImages.count ?? 0
            if count > 1 {
                activeCoverIndex = (activeCoverIndex + 1) % count
            }
        }
        .onChange(of: selectedAvatarPhoto) { item in
            guard let item else { return }
            Task {
                await viewModel.loadPickedPhotoForCrop(item, isAvatar: true)
                selectedAvatarPhoto = nil
            }
        }
        .sheet(isPresented: $viewModel.showCoverManager) {
            AppleCoverManagerSheet(viewModel: viewModel, selectedCoverPhoto: $selectedCoverPhoto)
        }
        .sheet(isPresented: $viewModel.showEditProfile) {
            AppleEditProfileView(viewModel: viewModel)
        }
        .fullScreenCover(isPresented: $showFullAvatar) {
            AppleFullScreenAvatarViewer(
                displayName: displayName,
                avatarUrl: session?.avatarUrl ?? "",
                localAvatarPath: session?.localAvatarPath ?? "",
                platformName: viewModel.platformName
            )
        }
        .sheet(isPresented: Binding(
            get: { viewModel.connectionsModalKind != nil && viewModel.publicProfileStack.isEmpty },
            set: { if !$0 { viewModel.closeConnectionsList() } }
        )) {
            AppleConnectionsListSheet(viewModel: viewModel)
        }
        .fullScreenCover(isPresented: Binding(
            get: { viewModel.pendingCropImage != nil },
            set: { if !$0 { viewModel.pendingCropImage = nil } }
        )) {
            if let img = viewModel.pendingCropImage {
                TelefamImageCropperView(
                    image: img,
                    isAvatar: viewModel.pendingCropIsAvatar,
                    onCancel: { viewModel.pendingCropImage = nil },
                    onConfirm: { rect in
                        viewModel.confirmCroppedUpload(normalizedRect: rect)
                    }
                )
            }
        }
    }

    private func ownerStatButton(count: Int, label: String, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            VStack(spacing: 2) {
                Text("\(count)")
                    .font(.system(size: 16, weight: .bold))
                    .foregroundColor(TelefamColors.textPrimary)
                Text(label)
                    .font(.system(size: 11))
                    .foregroundColor(TelefamColors.textSecondary)
                    .lineLimit(1)
            }
            .frame(maxWidth: .infinity)
            .padding(.vertical, 6)
        }
        .buttonStyle(.plain)
    }
}

struct AppleEditProfileView: View {
    @ObservedObject var viewModel: AppleAuthViewModel
    @Environment(\.dismiss) private var dismiss

    @State private var displayName = ""
    @State private var username = ""
    @State private var selectedCountry: TelefamCountryObj?
    @State private var gender = "prefer_not_to_say"
    @State private var dobString = ""
    @State private var bio = ""

    @State private var showCountryPicker = false
    @State private var showDobPicker = false
    @State private var pickedDate = Date()

    @State private var showPhoneVerify = false
    @State private var phoneCountry: TelefamCountryObj?
    @State private var showPhoneCountryPicker = false
    @State private var phoneRaw = ""
    @State private var otpCode = ""

    private let genderOptions: [(String, String)] = [
        ("male", "Male"),
        ("female", "Female"),
        ("non_binary", "Non-binary"),
        ("prefer_not_to_say", "Prefer not to say")
    ]

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 14) {
                    if let err = viewModel.profileErrorMessage, !err.isEmpty {
                        Text(err)
                            .font(.system(size: 13, weight: .medium))
                            .foregroundColor(TelefamColors.crimsonBright)
                            .padding(12)
                            .frame(maxWidth: .infinity, alignment: .leading)
                            .background(TelefamColors.crimsonBright.opacity(0.14))
                            .clipShape(RoundedRectangle(cornerRadius: 12))
                    }

                    fieldGroup(title: "Display Name") {
                        TextField("telefamuser", text: $displayName)
                            .textFieldStyle(.plain)
                            .padding(12)
                            .background(TelefamColors.inputBg)
                            .clipShape(RoundedRectangle(cornerRadius: 12))
                            .overlay(RoundedRectangle(cornerRadius: 12).stroke(TelefamColors.inputBorder, lineWidth: 1))
                    }

                    fieldGroup(title: "Username") {
                        HStack {
                            Text("@").foregroundColor(TelefamColors.crimsonBright).bold()
                            TextField("tele13939313", text: $username)
                                .textInputAutocapitalization(.never)
                                .autocorrectionDisabled()
                                .onChange(of: username) { val in
                                    username = String(val.lowercased().filter { $0.isLetter || $0.isNumber || $0 == "_" }.prefix(24))
                                }
                        }
                        .padding(12)
                        .background(TelefamColors.inputBg)
                        .clipShape(RoundedRectangle(cornerRadius: 12))
                        .overlay(RoundedRectangle(cornerRadius: 12).stroke(TelefamColors.inputBorder, lineWidth: 1))
                    }

                    fieldGroup(title: "Country") {
                        Button { showCountryPicker = true } label: {
                            HStack {
                                Text(selectedCountry?.flag ?? "🏳️")
                                Text(selectedCountry?.name ?? "Select country")
                                    .foregroundColor(TelefamColors.textPrimary)
                                Spacer()
                                Image(systemName: "chevron.down")
                                    .foregroundColor(TelefamColors.textSecondary)
                            }
                            .padding(12)
                            .background(TelefamColors.inputBg)
                            .clipShape(RoundedRectangle(cornerRadius: 12))
                            .overlay(RoundedRectangle(cornerRadius: 12).stroke(TelefamColors.inputBorder, lineWidth: 1))
                        }
                    }

                    fieldGroup(title: "Gender") {
                        ScrollView(.horizontal, showsIndicators: false) {
                            HStack(spacing: 8) {
                                ForEach(genderOptions, id: \.0) { code, label in
                                    let active = gender == code
                                    Button {
                                        gender = code
                                    } label: {
                                        Text(label)
                                            .font(.system(size: 13, weight: active ? .bold : .regular))
                                            .foregroundColor(active ? .white : TelefamColors.textPrimary)
                                            .padding(.horizontal, 14)
                                            .frame(height: 40)
                                            .background(active ? TelefamColors.crimsonBright : TelefamColors.inputBg)
                                            .clipShape(Capsule())
                                            .overlay(Capsule().stroke(active ? TelefamColors.crimsonBright : TelefamColors.inputBorder, lineWidth: 1))
                                    }
                                }
                            }
                        }
                    }

                    fieldGroup(title: "Date of Birth") {
                        Button { showDobPicker.toggle() } label: {
                            HStack {
                                Image(systemName: "calendar").foregroundColor(TelefamColors.textSecondary)
                                Text(dobString.isEmpty ? "YYYY-MM-DD" : dobString)
                                    .foregroundColor(dobString.isEmpty ? TelefamColors.textSecondary : TelefamColors.textPrimary)
                                Spacer()
                            }
                            .padding(12)
                            .background(TelefamColors.inputBg)
                            .clipShape(RoundedRectangle(cornerRadius: 12))
                            .overlay(RoundedRectangle(cornerRadius: 12).stroke(TelefamColors.inputBorder, lineWidth: 1))
                        }

                        if showDobPicker {
                            DatePicker("", selection: $pickedDate, in: ...Date(), displayedComponents: .date)
                                .datePickerStyle(.graphical)
                                .onChange(of: pickedDate) { date in
                                    let fmt = DateFormatter()
                                    fmt.dateFormat = "yyyy-MM-dd"
                                    dobString = fmt.string(from: date)
                                }
                        }
                    }

                    fieldGroup(title: "Bio") {
                        TextEditor(text: $bio)
                            .frame(minHeight: 84)
                            .scrollContentBackground(.hidden)
                            .padding(8)
                            .background(TelefamColors.inputBg)
                            .clipShape(RoundedRectangle(cornerRadius: 12))
                            .overlay(RoundedRectangle(cornerRadius: 12).stroke(TelefamColors.inputBorder, lineWidth: 1))
                    }

                    // Phone verification block
                    VStack(alignment: .leading, spacing: 10) {
                        HStack {
                            Text("Phone Number")
                                .font(.system(size: 13, weight: .semibold))
                                .foregroundColor(TelefamColors.textSecondary)
                            Spacer()
                            if viewModel.session?.phoneVerified == true {
                                HStack(spacing: 4) {
                                    Image(systemName: "checkmark.shield.fill")
                                    Text("Verified")
                                }
                                .font(.system(size: 12, weight: .bold))
                                .foregroundColor(TelefamColors.crimsonBright)
                            }
                        }

                        if let p = viewModel.session?.phone, !p.isEmpty {
                            Text(p)
                                .font(.system(size: 15, weight: .semibold))
                                .foregroundColor(TelefamColors.textPrimary)
                        }

                        if viewModel.session?.phoneVerified != true {
                            if !showPhoneVerify {
                                Button("Verify Phone Number") {
                                    showPhoneVerify = true
                                }
                                .font(.system(size: 14, weight: .bold))
                                .foregroundColor(TelefamColors.crimsonBright)
                                .padding(.horizontal, 14)
                                .frame(height: 44)
                                .overlay(Capsule().stroke(TelefamColors.crimsonBright, lineWidth: 1))
                            } else {
                                HStack(spacing: 8) {
                                    Button { showPhoneCountryPicker = true } label: {
                                        Text("\(phoneCountry?.flag ?? "🇰🇪") \(phoneCountry?.dialCode ?? "+254")")
                                            .font(.system(size: 14, weight: .semibold))
                                            .foregroundColor(TelefamColors.textPrimary)
                                            .padding(.horizontal, 12)
                                            .frame(height: 44)
                                            .background(TelefamColors.inputBg)
                                            .clipShape(RoundedRectangle(cornerRadius: 12))
                                            .overlay(RoundedRectangle(cornerRadius: 12).stroke(TelefamColors.inputBorder, lineWidth: 1))
                                    }

                                    TextField("Phone number", text: $phoneRaw)
                                        .keyboardType(.phonePad)
                                        .padding(10)
                                        .frame(height: 44)
                                        .background(TelefamColors.inputBg)
                                        .clipShape(RoundedRectangle(cornerRadius: 12))
                                        .overlay(RoundedRectangle(cornerRadius: 12).stroke(TelefamColors.inputBorder, lineWidth: 1))
                                }

                                Button {
                                    Task {
                                        await viewModel.sendProfilePhoneOtp(
                                            countryIso: phoneCountry?.iso2 ?? "KE",
                                            rawPhone: phoneRaw
                                        )
                                    }
                                } label: {
                                    Text(viewModel.isProfileOtpSending ? "Sending..." : "Send OTP")
                                        .font(.system(size: 14, weight: .bold))
                                        .foregroundColor(.white)
                                        .frame(maxWidth: .infinity)
                                        .frame(height: 44)
                                        .background(TelefamColors.crimsonBright)
                                        .clipShape(Capsule())
                                }
                                .disabled(phoneRaw.isEmpty || viewModel.isProfileOtpSending)

                                if !viewModel.profileOtpSentE164.isEmpty {
                                    TextField("Enter 6-digit OTP", text: $otpCode)
                                        .keyboardType(.numberPad)
                                        .onChange(of: otpCode) { val in
                                            otpCode = String(val.filter(\.isNumber).prefix(6))
                                        }
                                        .padding(10)
                                        .frame(height: 44)
                                        .background(TelefamColors.inputBg)
                                        .clipShape(RoundedRectangle(cornerRadius: 12))
                                        .overlay(RoundedRectangle(cornerRadius: 12).stroke(TelefamColors.inputBorder, lineWidth: 1))

                                    Button {
                                        Task {
                                            await viewModel.verifyProfilePhoneOtp(otpCode)
                                        }
                                    } label: {
                                        Text(viewModel.isProfileOtpVerifying ? "Verifying..." : "Verify OTP")
                                            .font(.system(size: 14, weight: .bold))
                                            .foregroundColor(.white)
                                            .frame(maxWidth: .infinity)
                                            .frame(height: 44)
                                            .background(TelefamColors.crimsonBright)
                                            .clipShape(Capsule())
                                    }
                                    .disabled(otpCode.count != 6 || viewModel.isProfileOtpVerifying)
                                }
                            }
                        }
                    }
                    .padding(14)
                    .background(TelefamColors.cardBg)
                    .clipShape(RoundedRectangle(cornerRadius: 16))
                    .overlay(RoundedRectangle(cornerRadius: 16).stroke(TelefamColors.cardBorder, lineWidth: 1))
                }
                .padding(18)
            }
            .background(TelefamColors.black)
            .navigationTitle("Edit Profile")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("Cancel") { dismiss() }
                        .foregroundColor(TelefamColors.textPrimary)
                }
            }
            .safeAreaInset(edge: .bottom) {
                VStack(spacing: 0) {
                    Rectangle().fill(TelefamColors.divider).frame(height: 1)
                    Button {
                        Task {
                            await viewModel.saveEditedProfile(
                                displayName: displayName,
                                username: username,
                                countryIso: selectedCountry?.iso2 ?? "KE",
                                gender: gender,
                                dateOfBirth: dobString,
                                bio: bio
                            )
                        }
                    } label: {
                        HStack {
                            if viewModel.isSavingProfile {
                                ProgressView().tint(.white)
                            } else {
                                Text("Save Changes").font(.system(size: 15, weight: .bold))
                            }
                        }
                        .foregroundColor(.white)
                        .frame(maxWidth: .infinity)
                        .frame(height: 50)
                        .background(TelefamColors.crimsonBright)
                        .clipShape(Capsule())
                    }
                    .disabled(viewModel.isSavingProfile)
                    .padding(.horizontal, 18)
                    .padding(.vertical, 12)
                }
                .background(TelefamColors.black)
            }
            .onAppear {
                if let s = viewModel.session {
                    displayName = s.displayName.isEmpty ? "telefamuser" : s.displayName
                    username = s.username.isEmpty ? "telefamuser" : s.username
                    gender = s.gender.isEmpty ? "prefer_not_to_say" : s.gender
                    dobString = s.dateOfBirth
                    bio = s.bio
                    let matched = viewModel.countries.first(where: { $0.iso2.caseInsensitiveCompare(s.countryIso) == .orderedSame }) ?? viewModel.selectedCountry
                    selectedCountry = matched
                    phoneCountry = matched
                }
            }
            .sheet(isPresented: $showCountryPicker) {
                AppleCountryPickerSheet(
                    countries: viewModel.countries,
                    selectedIso: selectedCountry?.iso2 ?? "KE"
                ) { chosen in
                    selectedCountry = chosen
                    showCountryPicker = false
                }
            }
            .sheet(isPresented: $showPhoneCountryPicker) {
                AppleCountryPickerSheet(
                    countries: viewModel.countries,
                    selectedIso: phoneCountry?.iso2 ?? "KE"
                ) { chosen in
                    phoneCountry = chosen
                    showPhoneCountryPicker = false
                }
            }
        }
    }

    @ViewBuilder
    private func fieldGroup<Content: View>(title: String, @ViewBuilder content: () -> Content) -> some View {
        VStack(alignment: .leading, spacing: 6) {
            Text(title)
                .font(.system(size: 12, weight: .semibold))
                .foregroundColor(TelefamColors.textSecondary)
            content()
        }
    }
}

struct AppleCoverManagerSheet: View {
    @ObservedObject var viewModel: AppleAuthViewModel
    @Binding var selectedCoverPhoto: PhotosPickerItem?

    var body: some View {
        let covers = viewModel.session?.coverImages ?? []
        NavigationStack {
            VStack(spacing: 16) {
                HStack {
                    Text("\(covers.count)/5")
                        .font(.system(size: 14, weight: .bold, design: .monospaced))
                        .foregroundColor(TelefamColors.crimsonBright)
                    Spacer()
                }

                if !covers.isEmpty {
                    ScrollView(.horizontal, showsIndicators: false) {
                        HStack(spacing: 10) {
                            ForEach(covers) { cover in
                                ZStack(alignment: .topTrailing) {
                                    TelefamCachedImageView(
                                        localPath: cover.localPath,
                                        remoteUrl: cover.remoteUrl,
                                        platform: viewModel.platformName
                                    )
                                    .frame(width: 140, height: 84)
                                    .clipShape(RoundedRectangle(cornerRadius: 12))

                                    Button {
                                        Task { await viewModel.deleteCoverImage(cover.id) }
                                    } label: {
                                        Image(systemName: "trash.fill")
                                            .font(.system(size: 11))
                                            .foregroundColor(.white)
                                            .frame(width: 26, height: 26)
                                            .background(TelefamColors.crimsonBright)
                                            .clipShape(Circle())
                                    }
                                    .padding(5)
                                }
                            }
                        }
                    }
                }

                PhotosPicker(selection: $selectedCoverPhoto, matching: .images, photoLibrary: .shared()) {
                    HStack(spacing: 8) {
                        Image(systemName: "plus")
                        Text("Add Photo")
                    }
                    .font(.system(size: 15, weight: .bold))
                    .foregroundColor(.white)
                    .frame(maxWidth: .infinity)
                    .frame(height: 48)
                    .background(covers.count < 5 ? TelefamColors.crimsonBright : Color.gray.opacity(0.4))
                    .clipShape(Capsule())
                }
                .disabled(covers.count >= 5)

                Spacer()
            }
            .padding(20)
            .background(TelefamColors.black)
            .navigationTitle("Background")
            .navigationBarTitleDisplayMode(.inline)
            .onChange(of: selectedCoverPhoto) { item in
                guard let item else { return }
                viewModel.showCoverManager = false
                Task {
                    await viewModel.loadPickedPhotoForCrop(item, isAvatar: false)
                    selectedCoverPhoto = nil
                }
            }
        }
        .presentationDetents([.medium])
    }
}

private struct AppleDefaultProfileBanner: View {
    var body: some View {
        LinearGradient(
            colors: [TelefamColors.crimson, Color(red: 0.92, green: 0.45, blue: 0.16), Color(red: 0.15, green: 0.16, blue: 0.24)],
            startPoint: .top,
            endPoint: .bottom
        )
    }
}

struct TelefamCachedImageView: View {
    let localPath: String
    let remoteUrl: String
    let platform: String
    @State private var loadedImage: UIImage?

    var body: some View {
        Group {
            if let img = loadedImage {
                Image(uiImage: img)
                    .resizable()
                    .scaledToFill()
            } else {
                AppleDefaultProfileBanner()
            }
        }
        .task(id: "\(localPath)|\(remoteUrl)") {
            if !localPath.isEmpty, let img = UIImage(contentsOfFile: localPath) {
                loadedImage = img
                return
            }
            if !remoteUrl.isEmpty,
               let data = await TelefamNetworkClient.shared.downloadAuthenticatedMediaData(remoteUrl: remoteUrl, platform: platform),
               let img = UIImage(data: data) {
                loadedImage = img
            }
        }
    }
}
