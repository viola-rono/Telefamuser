import SwiftUI

private enum ApplePublicContentTab: String, CaseIterable {
    case posts = "Posts"
    case reels = "Reels"
    case repost = "Repost"

    var iconName: String {
        switch self {
        case .posts: return "square.grid.2x2"
        case .reels: return "play.rectangle"
        case .repost: return "arrow.2.squarepath"
        }
    }
}

struct TelefamPublicProfileView: View {
    @ObservedObject var viewModel: AppleAuthViewModel
    @State private var activeCoverIndex = 0
    @State private var activeTab: ApplePublicContentTab = .posts
    @State private var bioExpanded = false
    @State private var showFullAvatar = false
    @State private var showMoreSheet = false
    @State private var showNicknameSheet = false
    @State private var showBlockAlert = false
    @State private var showReportSheet = false
    @State private var comingSoonTitle: String?
    @State private var copiedLinkBanner = false

    private let coverTimer = Timer.publish(every: 5.0, on: .main, in: .common).autoconnect()

    var body: some View {
        let profile = viewModel.activePublicProfile
        let covers = profile?.coverImages ?? []
        let displayName = (profile?.displayName.isEmpty == false ? profile?.displayName : nil) ?? "telefamuser"
        let username = (profile?.username.isEmpty == false ? profile?.username : nil) ?? "telefamuser"
        let nickname = profile?.customNickname ?? ""
        let bio = profile?.bio ?? ""
        let initial = String(displayName.trimmingCharacters(in: .whitespacesAndNewlines).prefix(1)).uppercased()
        let countryObj = viewModel.countries.first(where: { $0.iso2.caseInsensitiveCompare(profile?.countryIso ?? "") == .orderedSame })

        ZStack {
            TelefamColors.black.ignoresSafeArea()

            if viewModel.isPublicProfileLoading && profile == nil {
                ProgressView()
                    .tint(TelefamColors.crimsonBright)
                    .scaleEffect(1.2)
            } else {
                ScrollView {
                    VStack(spacing: 0) {
                        ZStack(alignment: .bottomLeading) {
                            VStack(spacing: 0) {
                                ZStack {
                                    if covers.isEmpty {
                                        AppleSunsetMountainBanner()
                                    } else {
                                        let safeIdx = min(activeCoverIndex, covers.count - 1)
                                        let cover = covers[safeIdx]
                                        TelefamCachedImageView(
                                            localPath: cover.localPath,
                                            remoteUrl: cover.remoteUrl,
                                            platform: viewModel.platformName
                                        )
                                        .id(cover.id)
                                        .transition(.opacity)
                                        .animation(.easeInOut(duration: 0.75), value: activeCoverIndex)
                                    }

                                    LinearGradient(
                                        colors: [Color.black.opacity(0.28), .clear, Color.black.opacity(0.42)],
                                        startPoint: .top,
                                        endPoint: .bottom
                                    )

                                    VStack {
                                        HStack {
                                            Button {
                                                viewModel.popPublicProfile()
                                            } label: {
                                                Image(systemName: "chevron.left")
                                                    .font(.system(size: 16, weight: .bold))
                                                    .foregroundColor(.white)
                                                    .frame(width: 40, height: 40)
                                                    .background(Color(red: 0.21, green: 0.08, blue: 0.10).opacity(0.75))
                                                    .clipShape(Circle())
                                                    .overlay(Circle().stroke(Color.white.opacity(0.2), lineWidth: 1))
                                            }

                                            Spacer()

                                            Button {
                                                showMoreSheet = true
                                            } label: {
                                                Image(systemName: "ellipsis")
                                                    .font(.system(size: 16, weight: .bold))
                                                    .foregroundColor(.white)
                                                    .frame(width: 40, height: 40)
                                                    .background(Color(red: 0.21, green: 0.08, blue: 0.10).opacity(0.75))
                                                    .clipShape(Circle())
                                                    .overlay(Circle().stroke(Color.white.opacity(0.2), lineWidth: 1))
                                            }
                                        }
                                        .padding(.horizontal, 16)
                                        .padding(.top, 48)

                                        Spacer()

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
                                    }
                                }
                                .frame(height: 196)
                                .clipped()

                                // Name, @username, optional custom nickname next to avatar
                                VStack(alignment: .leading, spacing: 3) {
                                    Text(displayName)
                                        .font(.system(size: 25, weight: .medium))
                                        .foregroundColor(TelefamColors.textPrimary)
                                        .lineLimit(1)

                                    Text("@\(username)")
                                        .font(.system(size: 15))
                                        .foregroundColor(TelefamColors.textSecondary)
                                        .lineLimit(1)

                                    if !nickname.isEmpty {
                                        Text(nickname)
                                            .font(.system(size: 14, weight: .bold))
                                            .foregroundColor(TelefamColors.textPrimary)
                                            .lineLimit(1)
                                            .padding(.top, 1)
                                    }
                                }
                                .frame(maxWidth: .infinity, alignment: .leading)
                                .padding(.leading, 128)
                                .padding(.trailing, 16)
                                .padding(.top, 12)
                            }

                            // Clickable circular avatar overlapping bottom-left of banner
                            Button {
                                showFullAvatar = true
                            } label: {
                                ZStack {
                                    Circle()
                                        .fill(
                                            LinearGradient(
                                                colors: [TelefamColors.crimsonBright, TelefamColors.crimson, TelefamColors.crimsonDeep],
                                                startPoint: .topLeading,
                                                endPoint: .bottomTrailing
                                            )
                                        )
                                        .frame(width: 96, height: 96)

                                    if let p = profile, !p.avatarUrl.isEmpty {
                                        TelefamCachedImageView(
                                            localPath: "",
                                            remoteUrl: p.avatarUrl,
                                            platform: viewModel.platformName
                                        )
                                        .frame(width: 96, height: 96)
                                        .clipShape(Circle())
                                    } else {
                                        Text(initial.isEmpty ? "T" : initial)
                                            .font(.system(size: 40, weight: .bold))
                                            .foregroundColor(.white)
                                    }
                                }
                                .overlay(Circle().stroke(TelefamColors.black, lineWidth: 3.5))
                                .shadow(color: Color.black.opacity(0.28), radius: 8, y: 3)
                            }
                            .buttonStyle(.plain)
                            .padding(.leading, 16)
                            .padding(.bottom, 8)
                        }

                        // Flag + Long Bio with Read More
                        if !bio.isEmpty || (countryObj?.flag.isEmpty == false) {
                            VStack(alignment: .leading, spacing: 6) {
                                HStack(alignment: .top, spacing: 8) {
                                    if let flag = countryObj?.flag, !flag.isEmpty {
                                        Text(flag).font(.system(size: 16))
                                    }
                                    if !bio.isEmpty {
                                        Text(bio)
                                            .font(.system(size: 14))
                                            .foregroundColor(TelefamColors.textSecondary)
                                            .lineLimit(bioExpanded ? nil : 3)
                                    }
                                }
                                let isLong = bio.count > 105 || bio.filter({ $0 == "\n" }).count >= 2
                                if isLong {
                                    Button {
                                        bioExpanded.toggle()
                                    } label: {
                                        Text(bioExpanded ? "Read less" : "Read more")
                                            .font(.system(size: 13, weight: .semibold))
                                            .foregroundColor(TelefamColors.crimsonBright)
                                    }
                                }
                            }
                            .frame(maxWidth: .infinity, alignment: .leading)
                            .padding(.horizontal, 18)
                            .padding(.top, 12)
                        }

                        if copiedLinkBanner {
                            Text("Copied")
                                .font(.system(size: 12, weight: .semibold))
                                .foregroundColor(TelefamColors.crimsonBright)
                                .padding(.horizontal, 14)
                                .padding(.vertical, 6)
                                .background(TelefamColors.crimsonBright.opacity(0.14))
                                .clipShape(Capsule())
                                .padding(.top, 10)
                        }

                        if let err = viewModel.publicProfileErrorMessage, !err.isEmpty {
                            Text(err)
                                .font(.system(size: 12, weight: .medium))
                                .foregroundColor(TelefamColors.crimsonBright)
                                .padding(.horizontal, 18)
                                .padding(.top, 8)
                        }

                        if viewModel.isNetworkUnreachable {
                            Label("No internet connection", systemImage: "wifi.slash")
                                .font(.system(size: 12))
                                .foregroundColor(TelefamColors.textSecondary)
                                .padding(.top, 8)
                        }

                        // Clickable Stats Row: Followers | Following | Subscribers
                        HStack(spacing: 0) {
                            statButton(
                                count: profile?.followersCount ?? 0,
                                label: "Followers"
                            ) {
                                if let p = profile {
                                    viewModel.openConnectionsList(
                                        targetUserId: p.userId,
                                        kind: "followers",
                                        allowedByPrivacy: p.isSelf || p.privacyShowFollowers
                                    )
                                }
                            }

                            Rectangle().fill(TelefamColors.divider).frame(width: 1, height: 30)

                            statButton(
                                count: profile?.followingCount ?? 0,
                                label: "Following"
                            ) {
                                if let p = profile {
                                    viewModel.openConnectionsList(
                                        targetUserId: p.userId,
                                        kind: "following",
                                        allowedByPrivacy: p.isSelf || p.privacyShowFollowing
                                    )
                                }
                            }

                            Rectangle().fill(TelefamColors.divider).frame(width: 1, height: 30)

                            statButton(
                                count: profile?.subscribersCount ?? 0,
                                label: "Subscribers"
                            ) {
                                if let p = profile {
                                    viewModel.openConnectionsList(
                                        targetUserId: p.userId,
                                        kind: "subscribers",
                                        allowedByPrivacy: p.isSelf || p.privacyShowSubscribers
                                    )
                                }
                            }
                        }
                        .padding(.horizontal, 18)
                        .padding(.top, 22)

                        // Action Buttons Row: Follow/Following/Friends | Message | Subscribe
                        if profile?.isSelf != true {
                            let rel = TelefamCoreBridge.resolveFollowState(
                                withIFollow: profile?.iFollow ?? false,
                                theyFollowMe: profile?.followsMe ?? false
                            )
                            HStack(spacing: 10) {
                                Button {
                                    viewModel.toggleFollowOnActivePublicProfile()
                                } label: {
                                    followPillLabel(state: rel, isLoading: viewModel.isTogglingPublicFollow)
                                }
                                .disabled(viewModel.isTogglingPublicFollow)
                                .frame(maxWidth: .infinity)

                                Button {
                                    comingSoonTitle = "Message"
                                } label: {
                                    HStack(spacing: 6) {
                                        Image(systemName: "ellipsis.bubble")
                                            .font(.system(size: 14, weight: .semibold))
                                        Text("Message")
                                            .font(.system(size: 13, weight: .medium))
                                            .lineLimit(1)
                                    }
                                    .foregroundColor(TelefamColors.textPrimary)
                                    .frame(maxWidth: .infinity)
                                    .frame(height: 46)
                                    .background(TelefamColors.cardBg)
                                    .clipShape(Capsule())
                                    .overlay(Capsule().stroke(TelefamColors.inputBorder, lineWidth: 1))
                                }

                                Button {
                                    comingSoonTitle = "Subscribe"
                                } label: {
                                    HStack(spacing: 6) {
                                        Image(systemName: "crown")
                                            .font(.system(size: 14, weight: .semibold))
                                        Text("Subscribe")
                                            .font(.system(size: 13, weight: .semibold))
                                            .lineLimit(1)
                                    }
                                    .foregroundColor(.white)
                                    .frame(maxWidth: .infinity)
                                    .frame(height: 46)
                                    .background(
                                        LinearGradient(
                                            colors: [TelefamColors.crimsonBright, TelefamColors.crimson],
                                            startPoint: .leading,
                                            endPoint: .trailing
                                        )
                                    )
                                    .clipShape(Capsule())
                                }
                            }
                            .padding(.horizontal, 16)
                            .padding(.top, 22)
                        }

                        // Content Tabs: Posts | Reels | Repost
                        ScrollView(.horizontal, showsIndicators: false) {
                            HStack(spacing: 10) {
                                ForEach(ApplePublicContentTab.allCases, id: \.self) { tab in
                                    let selected = activeTab == tab
                                    VStack(spacing: 6) {
                                        Button {
                                            activeTab = tab
                                        } label: {
                                            HStack(spacing: 6) {
                                                Image(systemName: tab.iconName)
                                                    .font(.system(size: 13, weight: .semibold))
                                                Text(tab.rawValue)
                                                    .font(.system(size: 13, weight: selected ? .semibold : .medium))
                                            }
                                            .foregroundColor(selected ? .white : TelefamColors.textPrimary)
                                            .padding(.horizontal, 16)
                                            .frame(height: 42)
                                            .background(selected ? TelefamColors.crimson : TelefamColors.cardBg)
                                            .clipShape(Capsule())
                                            .overlay(
                                                Capsule().stroke(selected ? TelefamColors.crimson : TelefamColors.inputBorder, lineWidth: 1)
                                            )
                                        }

                                        if selected {
                                            Capsule()
                                                .fill(TelefamColors.crimson)
                                                .frame(width: 72, height: 2)
                                        } else {
                                            Color.clear.frame(width: 72, height: 2)
                                        }
                                    }
                                }
                            }
                            .padding(.horizontal, 16)
                        }
                        .padding(.top, 20)

                        // Clapperboard Coming Soon Center Section
                        VStack(spacing: 0) {
                            ZStack {
                                RoundedRectangle(cornerRadius: 12, style: .continuous)
                                    .fill(Color(red: 0.11, green: 0.13, blue: 0.18))
                                    .frame(width: 72, height: 54)
                                Image(systemName: "play.fill")
                                    .font(.system(size: 24))
                                    .foregroundColor(TelefamColors.crimsonBright)
                            }
                            .padding(.top, 36)

                            Text("Posts, Reels & Repost")
                                .font(.system(size: 22, weight: .semibold))
                                .foregroundColor(TelefamColors.textPrimary)
                                .padding(.top, 20)

                            Text("Coming Soon")
                                .font(.system(size: 20, weight: .semibold))
                                .foregroundColor(.white)
                                .padding(.horizontal, 28)
                                .frame(height: 48)
                                .background(
                                    LinearGradient(
                                        colors: [TelefamColors.crimsonBright, TelefamColors.crimson],
                                        startPoint: .top,
                                        endPoint: .bottom
                                    )
                                )
                                .clipShape(Capsule())
                                .padding(.top, 14)

                            Text("Stay tuned! Exciting content is on the way.")
                                .font(.system(size: 13))
                                .foregroundColor(TelefamColors.textSecondary)
                                .padding(.top, 14)

                            HStack(spacing: 12) {
                                Rectangle().fill(TelefamColors.divider).frame(height: 1)
                                Image(systemName: "heart.fill")
                                    .font(.system(size: 13))
                                    .foregroundColor(TelefamColors.crimson)
                                Rectangle().fill(TelefamColors.divider).frame(height: 1)
                            }
                            .padding(.horizontal, 48)
                            .padding(.top, 20)
                            .padding(.bottom, 32)
                        }
                    }
                    .frame(maxWidth: 680)
                    .frame(maxWidth: .infinity)
                }
                .ignoresSafeArea(edges: .top)
                .refreshable {
                    await viewModel.refreshActivePublicProfile()
                }
            }
        }
        .onReceive(coverTimer) { _ in
            let count = viewModel.activePublicProfile?.coverImages.count ?? 0
            if count > 1 {
                activeCoverIndex = (activeCoverIndex + 1) % count
            }
        }
        .fullScreenCover(isPresented: $showFullAvatar) {
            AppleFullScreenAvatarViewer(
                displayName: displayName,
                avatarUrl: profile?.avatarUrl ?? "",
                localAvatarPath: "",
                platformName: viewModel.platformName
            )
        }
        .sheet(isPresented: Binding(
            get: { viewModel.connectionsModalKind != nil },
            set: { if !$0 { viewModel.closeConnectionsList() } }
        )) {
            AppleConnectionsListSheet(viewModel: viewModel)
        }
        .confirmationDialog("Profile Options", isPresented: $showMoreSheet, titleVisibility: .hidden) {
            if profile?.isSelf != true {
                Button("Give Nickname") { showNicknameSheet = true }
            }
            Button("Copy Profile Link") {
                UIPasteboard.general.string = TelefamCoreBridge.buildPublicProfileLink(username)
                copiedLinkBanner = true
                DispatchQueue.main.asyncAfter(deadline: .now() + 2.0) {
                    copiedLinkBanner = false
                }
            }
            if profile?.isSelf != true {
                Button("Report User") {
                    viewModel.resetReportState()
                    showReportSheet = true
                }
                Button("Block User", role: .destructive) {
                    showBlockAlert = true
                }
            }
            Button("Cancel", role: .cancel) {}
        }
        .sheet(isPresented: $showNicknameSheet) {
            AppleNicknameSheet(
                initialNickname: nickname,
                isUpdating: viewModel.isUpdatingNickname
            ) { entered in
                viewModel.saveNicknameForActiveProfile(entered)
                showNicknameSheet = false
            }
        }
        .alert("Block user?", isPresented: $showBlockAlert) {
            Button("Cancel", role: .cancel) {}
            Button("Block", role: .destructive) {
                viewModel.blockActivePublicProfile()
            }
        } message: {
            Text("Removes all interactions and hides this user everywhere.")
        }
        .sheet(isPresented: $showReportSheet) {
            AppleReportUserSheet(viewModel: viewModel)
        }
        .sheet(item: Binding(
            get: { comingSoonTitle.map { AppleComingSoonPayload(title: $0) } },
            set: { comingSoonTitle = $0?.title }
        )) { payload in
            VStack(spacing: 12) {
                Text(payload.title)
                    .font(.system(size: 19, weight: .bold))
                    .foregroundColor(TelefamColors.textPrimary)
                Text("Coming Soon")
                    .font(.system(size: 13, weight: .bold, design: .monospaced))
                    .foregroundColor(TelefamColors.crimsonBright)
            }
            .frame(maxWidth: .infinity, maxHeight: .infinity)
            .background(TelefamColors.black)
            .presentationDetents([.height(200)])
        }
    }

    private func statButton(count: Int, label: String, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            VStack(spacing: 3) {
                Text("\(count)")
                    .font(.system(size: 18, weight: .bold))
                    .foregroundColor(TelefamColors.textPrimary)
                Text(label)
                    .font(.system(size: 13))
                    .foregroundColor(TelefamColors.textSecondary)
            }
            .frame(maxWidth: .infinity)
            .padding(.vertical, 6)
        }
        .buttonStyle(.plain)
    }

    @ViewBuilder
    private func followPillLabel(state: String, isLoading: Bool) -> some View {
        let (title, icon, isGreen, isNeutral): (String, String, Bool, Bool) = {
            switch state {
            case "FRIENDS": return ("Friends", "person.fill.checkmark", true, false)
            case "FOLLOWING": return ("Following", "person.fill.checkmark", false, true)
            case "FOLLOW_BACK": return ("Follow Back", "person.badge.plus", false, false)
            default: return ("Follow", "person.badge.plus", false, false)
            }
        }()

        HStack(spacing: 6) {
            if isLoading {
                ProgressView()
                    .tint(isNeutral ? TelefamColors.textPrimary : .white)
                    .scaleEffect(0.85)
            } else {
                Image(systemName: icon)
                    .font(.system(size: 14, weight: .semibold))
                Text(title)
                    .font(.system(size: 13, weight: .medium))
                    .lineLimit(1)
            }
        }
        .foregroundColor(isNeutral ? TelefamColors.textPrimary : .white)
        .frame(maxWidth: .infinity)
        .frame(height: 46)
        .background(
            Group {
                if isGreen {
                    LinearGradient(colors: [TelefamColors.friendsGreen, TelefamColors.friendsGreenDeep], startPoint: .leading, endPoint: .trailing)
                } else if isNeutral {
                    TelefamColors.cardBg
                } else {
                    LinearGradient(colors: [TelefamColors.crimsonBright, TelefamColors.crimson], startPoint: .leading, endPoint: .trailing)
                }
            }
        )
        .clipShape(Capsule())
        .overlay(
            Capsule().stroke(isGreen ? TelefamColors.friendsGreen : (isNeutral ? TelefamColors.inputBorder : TelefamColors.crimsonBright), lineWidth: 1)
        )
    }
}

private struct AppleComingSoonPayload: Identifiable {
    let title: String
    var id: String { title }
}

private struct AppleSunsetMountainBanner: View {
    var body: some View {
        GeometryReader { geo in
            ZStack {
                LinearGradient(
                    colors: [
                        Color(red: 0.70, green: 0.04, blue: 0.22),
                        Color(red: 0.89, green: 0.26, blue: 0.27),
                        Color(red: 0.98, green: 0.56, blue: 0.18)
                    ],
                    startPoint: .top,
                    endPoint: .bottom
                )
                Circle()
                    .fill(Color(red: 1.0, green: 0.92, blue: 0.35))
                    .frame(width: min(geo.size.width, geo.size.height) * 0.62)
                Path { p in
                    let w = geo.size.width
                    let h = geo.size.height
                    p.move(to: CGPoint(x: 0, y: h * 0.62))
                    p.addLine(to: CGPoint(x: w * 0.28, y: h * 0.44))
                    p.addLine(to: CGPoint(x: w * 0.58, y: h * 0.78))
                    p.addLine(to: CGPoint(x: w * 0.85, y: h * 0.42))
                    p.addLine(to: CGPoint(x: w, y: h * 0.58))
                    p.addLine(to: CGPoint(x: w, y: h))
                    p.addLine(to: CGPoint(x: 0, y: h))
                    p.closeSubpath()
                }
                .fill(Color(red: 0.10, green: 0.13, blue: 0.22))
            }
        }
    }
}

struct AppleFullScreenAvatarViewer: View {
    let displayName: String
    let avatarUrl: String
    let localAvatarPath: String
    let platformName: String
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        let initial = String(displayName.trimmingCharacters(in: .whitespacesAndNewlines).prefix(1)).uppercased()
        ZStack {
            Color.black.ignoresSafeArea().onTapGesture { dismiss() }

            ZStack {
                Circle()
                    .fill(
                        LinearGradient(colors: [TelefamColors.crimsonBright, TelefamColors.crimson, TelefamColors.crimsonDeep], startPoint: .topLeading, endPoint: .bottomTrailing)
                    )
                if !localAvatarPath.isEmpty || !avatarUrl.isEmpty {
                    TelefamCachedImageView(localPath: localAvatarPath, remoteUrl: avatarUrl, platform: platformName)
                        .clipShape(Circle())
                } else {
                    Text(initial.isEmpty ? "T" : initial)
                        .font(.system(size: 100, weight: .bold))
                        .foregroundColor(.white)
                }
            }
            .frame(width: 280, height: 280)
            .overlay(Circle().stroke(Color.white.opacity(0.28), lineWidth: 2))

            VStack {
                HStack {
                    Spacer()
                    Button { dismiss() } label: {
                        Image(systemName: "xmark")
                            .font(.system(size: 18, weight: .bold))
                            .foregroundColor(.white)
                            .frame(width: 44, height: 44)
                            .background(Color.white.opacity(0.18))
                            .clipShape(Circle())
                    }
                    .padding(20)
                }
                Spacer()
            }
        }
    }
}

struct AppleConnectionsListSheet: View {
    @ObservedObject var viewModel: AppleAuthViewModel

    private var titleText: String {
        switch viewModel.connectionsModalKind {
        case "following": return "Following"
        case "subscribers": return "Subscribers"
        default: return "Followers"
        }
    }

    var body: some View {
        NavigationStack {
            Group {
                if viewModel.connectionsPrivacyRestricted {
                    VStack(spacing: 12) {
                        Image(systemName: "lock.fill")
                            .font(.system(size: 30))
                            .foregroundColor(TelefamColors.textSecondary)
                        Text("List is private")
                            .font(.system(size: 15))
                            .foregroundColor(TelefamColors.textSecondary)
                    }
                    .frame(maxWidth: .infinity, maxHeight: .infinity)
                } else if viewModel.isConnectionsLoading {
                    ProgressView().tint(TelefamColors.crimsonBright)
                        .frame(maxWidth: .infinity, maxHeight: .infinity)
                } else if viewModel.connectionsUsers.isEmpty {
                    Text("No users found")
                        .foregroundColor(TelefamColors.textSecondary)
                        .frame(maxWidth: .infinity, maxHeight: .infinity)
                } else {
                    List(viewModel.connectionsUsers) { member in
                        let rel = TelefamCoreBridge.resolveFollowState(withIFollow: member.iFollow, theyFollowMe: member.followsMe)
                        HStack(spacing: 12) {
                            HStack(spacing: 12) {
                                ZStack {
                                    Circle().fill(LinearGradient(colors: [TelefamColors.crimsonBright, TelefamColors.crimsonDeep], startPoint: .top, endPoint: .bottom))
                                    Text(String(member.displayName.prefix(1)).uppercased()).foregroundColor(.white).bold()
                                    if !member.avatarUrl.isEmpty {
                                        TelefamCachedImageView(localPath: "", remoteUrl: member.avatarUrl, platform: viewModel.platformName)
                                            .clipShape(Circle())
                                    }
                                }
                                .frame(width: 42, height: 42)
                                .clipShape(Circle())

                                VStack(alignment: .leading, spacing: 2) {
                                    Text(member.displayName).font(.system(size: 15, weight: .bold)).foregroundColor(TelefamColors.textPrimary)
                                    Text("@\(member.username)").font(.system(size: 13)).foregroundColor(TelefamColors.textSecondary)
                                }
                            }
                            .contentShape(Rectangle())
                            .onTapGesture {
                                viewModel.openPublicProfile(lookup: member.username.isEmpty ? member.userId : member.username)
                            }

                            Spacer()

                            let isBusy = viewModel.togglingFollowUserIds.contains(member.userId)
                            Button {
                                viewModel.toggleFollowConnectionMember(member)
                            } label: {
                                Text(rel == "FRIENDS" ? "Friends" : (rel == "FOLLOWING" ? "Following" : (rel == "FOLLOW_BACK" ? "Follow Back" : "Follow")))
                                    .font(.system(size: 12, weight: .semibold))
                                    .foregroundColor(rel == "FOLLOWING" ? TelefamColors.textPrimary : .white)
                                    .padding(.horizontal, 12)
                                    .frame(height: 34)
                                    .background(rel == "FRIENDS" ? TelefamColors.friendsGreen : (rel == "FOLLOWING" ? TelefamColors.inputBg : TelefamColors.crimson))
                                    .clipShape(RoundedRectangle(cornerRadius: 10))
                            }
                            .disabled(isBusy)
                            .buttonStyle(.plain)
                        }
                        .listRowBackground(TelefamColors.cardBg)
                    }
                    .scrollContentBackground(.hidden)
                }
            }
            .background(TelefamColors.black)
            .navigationTitle(titleText)
            .navigationBarTitleDisplayMode(.inline)
        }
        .presentationDetents([.medium, .large])
    }
}

private struct AppleNicknameSheet: View {
    let initialNickname: String
    let isUpdating: Bool
    let onSave: (String) -> Void
    @State private var text = ""

    var body: some View {
        NavigationStack {
            VStack(spacing: 16) {
                TextField("Enter nickname", text: $text)
                    .padding(14)
                    .background(TelefamColors.inputBg)
                    .clipShape(RoundedRectangle(cornerRadius: 14))
                    .overlay(RoundedRectangle(cornerRadius: 14).stroke(TelefamColors.inputBorder, lineWidth: 1))
                    .onChange(of: text) { val in
                        text = String(val.filter { $0 != "<" && $0 != ">" && $0 != "\n" }.prefix(32))
                    }

                HStack(spacing: 10) {
                    if !initialNickname.isEmpty {
                        Button("Clear") { onSave("") }
                            .frame(maxWidth: .infinity)
                            .frame(height: 46)
                            .overlay(Capsule().stroke(TelefamColors.inputBorder, lineWidth: 1))
                    }
                    Button {
                        onSave(text)
                    } label: {
                        Text("Save")
                            .fontWeight(.semibold)
                            .foregroundColor(.white)
                            .frame(maxWidth: .infinity)
                            .frame(height: 46)
                            .background(TelefamColors.crimsonBright)
                            .clipShape(Capsule())
                    }
                    .disabled(isUpdating)
                }
                Spacer()
            }
            .padding(20)
            .background(TelefamColors.black)
            .navigationTitle("Give Nickname")
            .navigationBarTitleDisplayMode(.inline)
            .onAppear { text = initialNickname }
        }
        .presentationDetents([.height(240)])
    }
}

private struct AppleReportUserSheet: View {
    @ObservedObject var viewModel: AppleAuthViewModel
    @Environment(\.dismiss) private var dismiss
    @State private var step = 1
    @State private var selectedCategory = "spam"
    @State private var details = ""

    private let categories: [(String, String)] = [
        ("spam", "Spam"),
        ("harassment", "Harassment"),
        ("impersonation", "Impersonation"),
        ("inappropriate", "Inappropriate content"),
        ("scam", "Scam or fraud"),
        ("other", "Other")
    ]

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 14) {
                    if viewModel.reportSubmitted {
                        VStack(spacing: 14) {
                            Image(systemName: "checkmark.circle.fill")
                                .font(.system(size: 46))
                                .foregroundColor(TelefamColors.friendsGreen)
                            Text("Submitted")
                                .font(.system(size: 20, weight: .bold))
                                .foregroundColor(TelefamColors.textPrimary)
                            Text("Thank you. Our team will review this report.")
                                .font(.system(size: 13))
                                .foregroundColor(TelefamColors.textSecondary)
                                .multilineTextAlignment(.center)
                            Button("Done") { dismiss() }
                                .fontWeight(.semibold)
                                .foregroundColor(.white)
                                .frame(maxWidth: .infinity)
                                .frame(height: 48)
                                .background(TelefamColors.crimsonBright)
                                .clipShape(Capsule())
                        }
                        .frame(maxWidth: .infinity)
                        .padding(.top, 16)
                    } else if step == 1 {
                        Text("Reason")
                            .font(.system(size: 13, weight: .semibold))
                            .foregroundColor(TelefamColors.textSecondary)

                        ForEach(categories, id: \.0) { code, label in
                            let selected = selectedCategory == code
                            Button {
                                selectedCategory = code
                            } label: {
                                HStack {
                                    Text(label)
                                        .foregroundColor(TelefamColors.textPrimary)
                                    Spacer()
                                    if selected {
                                        Image(systemName: "checkmark")
                                            .foregroundColor(TelefamColors.crimsonBright)
                                    }
                                }
                                .padding(14)
                                .background(selected ? TelefamColors.crimsonBright.opacity(0.14) : TelefamColors.inputBg)
                                .clipShape(RoundedRectangle(cornerRadius: 12))
                                .overlay(
                                    RoundedRectangle(cornerRadius: 12)
                                        .stroke(selected ? TelefamColors.crimsonBright : TelefamColors.inputBorder, lineWidth: 1)
                                )
                            }
                        }

                        Button("Next") { step = 2 }
                            .fontWeight(.semibold)
                            .foregroundColor(.white)
                            .frame(maxWidth: .infinity)
                            .frame(height: 48)
                            .background(TelefamColors.crimsonBright)
                            .clipShape(Capsule())
                            .padding(.top, 8)
                    } else {
                        Text("Details")
                            .font(.system(size: 13, weight: .semibold))
                            .foregroundColor(TelefamColors.textSecondary)

                        TextEditor(text: $details)
                            .frame(minHeight: 110)
                            .scrollContentBackground(.hidden)
                            .padding(10)
                            .background(TelefamColors.inputBg)
                            .clipShape(RoundedRectangle(cornerRadius: 14))
                            .overlay(RoundedRectangle(cornerRadius: 14).stroke(TelefamColors.inputBorder, lineWidth: 1))
                            .onChange(of: details) { val in
                                details = String(val.filter { $0 != "<" && $0 != ">" }.prefix(400))
                            }

                        HStack(spacing: 10) {
                            Button("Back") { step = 1 }
                                .frame(maxWidth: .infinity)
                                .frame(height: 48)
                                .overlay(Capsule().stroke(TelefamColors.inputBorder, lineWidth: 1))

                            Button {
                                viewModel.submitReportForActiveProfile(category: selectedCategory, details: details)
                            } label: {
                                if viewModel.isSubmittingReport {
                                    ProgressView().tint(.white)
                                } else {
                                    Text("Submit").fontWeight(.semibold)
                                }
                            }
                            .foregroundColor(.white)
                            .frame(maxWidth: .infinity)
                            .frame(height: 48)
                            .background(TelefamColors.crimsonBright)
                            .clipShape(Capsule())
                            .disabled(viewModel.isSubmittingReport)
                        }
                    }
                }
                .padding(20)
            }
            .background(TelefamColors.black)
            .navigationTitle("Report User")
            .navigationBarTitleDisplayMode(.inline)
        }
        .presentationDetents([.medium, .large])
    }
}
