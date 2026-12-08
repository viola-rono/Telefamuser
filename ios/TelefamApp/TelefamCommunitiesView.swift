import SwiftUI

enum AppleCommunityTab: String, CaseIterable {
    case all = "all"
    case followers = "followers"
    case following = "following"
    case groups = "groups"
    case channels = "channels"

    var label: String {
        switch self {
        case .all: return "All"
        case .followers: return "Followers"
        case .following: return "Following"
        case .groups: return "Groups"
        case .channels: return "Channels"
        }
    }

    var iconName: String {
        switch self {
        case .all: return "person.2.fill"
        case .followers: return "star.fill"
        case .following: return "person.badge.plus"
        case .groups: return "person.3.fill"
        case .channels: return "paperplane.fill"
        }
    }
}

enum AppleCommunitySort: String, CaseIterable {
    case `default` = "default"
    case suggested = "suggested"
    case followers = "followers"
    case newest = "newest"

    var label: String {
        switch self {
        case .default: return "Default"
        case .suggested: return "Suggested"
        case .followers: return "Followers"
        case .newest: return "Newest"
        }
    }
}

struct TelefamCommunitiesView: View {
    @ObservedObject var viewModel: AppleAuthViewModel
    @State private var shimmerPhase = false

    var body: some View {
        VStack(spacing: 0) {
            subtitleTabsRow
                .padding(.top, 4)

            searchAndFilterRow
                .padding(.top, 10)
                .padding(.horizontal, 16)

            if viewModel.communityTab == .groups || viewModel.communityTab == .channels {
                Spacer()
                comingSoonCard
                Spacer()
            } else {
                discoverHeaderRow
                    .padding(.top, 14)
                    .padding(.horizontal, 16)

                if let err = viewModel.communityErrorMessage, !err.isEmpty {
                    errorBanner(text: err)
                        .padding(.horizontal, 16)
                        .padding(.top, 8)
                } else if viewModel.isNetworkUnreachable && !viewModel.communityMembers.isEmpty {
                    Label("No internet connection", systemImage: "wifi.slash")
                        .font(.system(size: 12))
                        .foregroundColor(TelefamColors.textSecondary)
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .padding(.horizontal, 16)
                        .padding(.top, 6)
                }

                contentBody
            }
        }
        .frame(maxWidth: 680)
        .frame(maxWidth: .infinity, maxHeight: .infinity)
        .background(TelefamColors.black)
        .onAppear {
            if viewModel.communityMembers.isEmpty {
                viewModel.loadCommunityMembers()
            }
        }
    }

    private var subtitleTabsRow: some View {
        ScrollView(.horizontal, showsIndicators: false) {
            HStack(spacing: 8) {
                ForEach(AppleCommunityTab.allCases, id: \.self) { tab in
                    let selected = viewModel.communityTab == tab
                    Button {
                        viewModel.selectCommunityTab(tab)
                    } label: {
                        VStack(spacing: 4) {
                            Image(systemName: tab.iconName)
                                .font(.system(size: 15, weight: .semibold))
                            Text(tab.label)
                                .font(.system(size: 12, weight: selected ? .bold : .medium))
                        }
                        .foregroundColor(selected ? .white : TelefamColors.textPrimary)
                        .padding(.horizontal, 14)
                        .frame(height: 58)
                        .background(
                            Group {
                                if selected {
                                    LinearGradient(
                                        colors: [TelefamColors.crimsonBright, TelefamColors.crimson],
                                        startPoint: .top,
                                        endPoint: .bottom
                                    )
                                } else {
                                    TelefamColors.inputBg
                                }
                            }
                        )
                        .clipShape(RoundedRectangle(cornerRadius: 14, style: .continuous))
                        .overlay(
                            RoundedRectangle(cornerRadius: 14, style: .continuous)
                                .stroke(selected ? TelefamColors.crimsonBright : TelefamColors.inputBorder, lineWidth: 1)
                        )
                    }
                    .buttonStyle(.plain)
                }
            }
            .padding(.horizontal, 16)
            .padding(.vertical, 4)
        }
    }

    private var searchAndFilterRow: some View {
        HStack(spacing: 10) {
            HStack(spacing: 10) {
                Image(systemName: "magnifyingglass")
                    .font(.system(size: 16))
                    .foregroundColor(TelefamColors.textSecondary)

                TextField("Search users, groups or channels...", text: $viewModel.communityQuery)
                    .font(.system(size: 14))
                    .foregroundColor(TelefamColors.textPrimary)
                    .autocorrectionDisabled(true)
                    .textInputAutocapitalization(.never)
                    .onChange(of: viewModel.communityQuery) { _ in
                        viewModel.scheduleCommunitySearch()
                    }

                if !viewModel.communityQuery.isEmpty {
                    Button {
                        viewModel.communityQuery = ""
                        viewModel.loadCommunityMembers()
                    } label: {
                        Image(systemName: "xmark")
                            .font(.system(size: 13, weight: .semibold))
                            .foregroundColor(TelefamColors.textSecondary)
                            .frame(width: 28, height: 28)
                    }
                }
            }
            .padding(.horizontal, 14)
            .frame(height: 48)
            .background(TelefamColors.inputBg)
            .clipShape(Capsule())
            .overlay(Capsule().stroke(TelefamColors.inputBorder, lineWidth: 1))

            Menu {
                ForEach(AppleCommunitySort.allCases, id: \.self) { sort in
                    Button {
                        viewModel.selectCommunitySort(sort)
                    } label: {
                        if viewModel.communitySort == sort {
                            Label(sort.label, systemImage: "checkmark")
                        } else {
                            Text(sort.label)
                        }
                    }
                }
            } label: {
                Image(systemName: "slider.horizontal.3")
                    .font(.system(size: 17, weight: .semibold))
                    .foregroundColor(TelefamColors.textPrimary)
                    .frame(width: 48, height: 48)
                    .background(TelefamColors.inputBg)
                    .clipShape(Circle())
                    .overlay(Circle().stroke(TelefamColors.inputBorder, lineWidth: 1))
            }
        }
    }

    private var discoverHeaderRow: some View {
        HStack {
            Text("Discover People")
                .font(.system(size: 18, weight: .bold))
                .foregroundColor(TelefamColors.textPrimary)

            Spacer()

            Menu {
                ForEach(AppleCommunitySort.allCases, id: \.self) { sort in
                    Button {
                        viewModel.selectCommunitySort(sort)
                    } label: {
                        if viewModel.communitySort == sort {
                            Label(sort.label, systemImage: "checkmark")
                        } else {
                            Text(sort.label)
                        }
                    }
                }
            } label: {
                HStack(spacing: 4) {
                    Text("Sort by: \(viewModel.communitySort.label)")
                        .font(.system(size: 13, weight: .medium))
                    Image(systemName: "chevron.down")
                        .font(.system(size: 11, weight: .semibold))
                }
                .foregroundColor(TelefamColors.textSecondary)
                .frame(minHeight: 44)
            }
        }
    }

    @ViewBuilder
    private var contentBody: some View {
        if viewModel.isCommunityLoading && viewModel.communityMembers.isEmpty {
            skeletonList
        } else if viewModel.isNetworkUnreachable && viewModel.communityMembers.isEmpty {
            Spacer()
            VStack(spacing: 14) {
                Image(systemName: "wifi.slash")
                    .font(.system(size: 32))
                    .foregroundColor(TelefamColors.textSecondary)
                Text("No internet connection")
                    .font(.system(size: 15, weight: .semibold))
                    .foregroundColor(TelefamColors.textPrimary)
                Button {
                    viewModel.loadCommunityMembers()
                } label: {
                    Label("Retry", systemImage: "arrow.clockwise")
                        .font(.system(size: 14, weight: .semibold))
                        .foregroundColor(.white)
                        .padding(.horizontal, 20)
                        .frame(height: 46)
                        .background(
                            LinearGradient(colors: [TelefamColors.crimsonBright, TelefamColors.crimson], startPoint: .top, endPoint: .bottom)
                        )
                        .clipShape(RoundedRectangle(cornerRadius: 14, style: .continuous))
                }
            }
            Spacer()
        } else if viewModel.communityMembers.isEmpty {
            Spacer()
            Text("No users found")
                .font(.system(size: 15))
                .foregroundColor(TelefamColors.textSecondary)
            Spacer()
        } else {
            ScrollView {
                LazyVStack(spacing: 4) {
                    ForEach(viewModel.communityMembers) { member in
                        AppleCommunityUserRow(
                            member: member,
                            platformName: viewModel.platformName,
                            isToggling: viewModel.togglingFollowUserIds.contains(member.userId),
                            onOpenProfile: {
                                viewModel.openPublicProfile(lookup: member.username.isEmpty ? member.userId : member.username)
                            },
                            onToggleFollow: {
                                viewModel.toggleFollowMember(member)
                            }
                        )
                    }
                }
                .padding(.top, 6)
                .padding(.bottom, 18)
            }
            .refreshable {
                await viewModel.refreshCommunityAsync()
            }
        }
    }

    private var skeletonList: some View {
        ScrollView {
            VStack(spacing: 10) {
                ForEach(0..<7, id: \.self) { _ in
                    HStack(spacing: 12) {
                        Circle()
                            .fill(TelefamColors.textSecondary.opacity(shimmerPhase ? 0.30 : 0.14))
                            .frame(width: 48, height: 48)
                        VStack(alignment: .leading, spacing: 8) {
                            RoundedRectangle(cornerRadius: 6)
                                .fill(TelefamColors.textSecondary.opacity(shimmerPhase ? 0.30 : 0.14))
                                .frame(width: 140, height: 14)
                            RoundedRectangle(cornerRadius: 6)
                                .fill(TelefamColors.textSecondary.opacity(shimmerPhase ? 0.30 : 0.14))
                                .frame(width: 96, height: 11)
                        }
                        Spacer()
                        RoundedRectangle(cornerRadius: 12)
                            .fill(TelefamColors.textSecondary.opacity(shimmerPhase ? 0.30 : 0.14))
                            .frame(width: 92, height: 36)
                    }
                    .padding(.horizontal, 16)
                    .padding(.vertical, 8)
                }
            }
            .padding(.top, 8)
        }
        .onAppear {
            withAnimation(.easeInOut(duration: 0.85).repeatForever(autoreverses: true)) {
                shimmerPhase = true
            }
        }
    }

    private func errorBanner(text: String) -> some View {
        HStack {
            Image(systemName: "checkmark.shield.fill")
                .foregroundColor(TelefamColors.crimsonBright)
            Text(text)
                .font(.system(size: 13, weight: .medium))
                .foregroundColor(TelefamColors.textPrimary)
            Spacer()
            Button {
                viewModel.communityErrorMessage = nil
            } label: {
                Image(systemName: "xmark")
                    .font(.system(size: 12, weight: .semibold))
                    .foregroundColor(TelefamColors.textSecondary)
            }
        }
        .padding(.horizontal, 14)
        .padding(.vertical, 10)
        .background(TelefamColors.crimson.opacity(0.14))
        .clipShape(RoundedRectangle(cornerRadius: 12, style: .continuous))
        .overlay(RoundedRectangle(cornerRadius: 12, style: .continuous).stroke(TelefamColors.crimson.opacity(0.4), lineWidth: 1))
    }

    private var comingSoonCard: some View {
        let tab = viewModel.communityTab
        return VStack(spacing: 14) {
            ZStack {
                Circle()
                    .fill(TelefamColors.crimsonBright.opacity(0.14))
                    .frame(width: 58, height: 58)
                    .overlay(Circle().stroke(TelefamColors.crimsonBright.opacity(0.35), lineWidth: 1))
                Image(systemName: tab.iconName)
                    .font(.system(size: 24, weight: .semibold))
                    .foregroundColor(TelefamColors.crimsonBright)
            }
            Text(tab.label)
                .font(.system(size: 20, weight: .bold))
                .foregroundColor(TelefamColors.textPrimary)
            Text("Coming soon")
                .font(.system(size: 13, weight: .bold, design: .monospaced))
                .foregroundColor(TelefamColors.crimsonBright)
                .padding(.horizontal, 16)
                .padding(.vertical, 6)
                .background(TelefamColors.crimsonBright.opacity(0.14))
                .clipShape(Capsule())
                .overlay(Capsule().stroke(TelefamColors.crimsonBright.opacity(0.4), lineWidth: 1))
        }
        .padding(.horizontal, 24)
        .padding(.vertical, 30)
        .frame(maxWidth: 380)
        .background(TelefamColors.cardBg)
        .clipShape(RoundedRectangle(cornerRadius: 24, style: .continuous))
        .overlay(RoundedRectangle(cornerRadius: 24, style: .continuous).stroke(TelefamColors.cardBorder, lineWidth: 1))
        .padding(.horizontal, 20)
    }
}

/// Backgroundless user row: avatar, display name, @username only (no bio, no badge)
private struct AppleCommunityUserRow: View {
    let member: CachedAppleCommunityMember
    let platformName: String
    let isToggling: Bool
    let onOpenProfile: () -> Void
    let onToggleFollow: () -> Void

    @State private var avatarImage: UIImage?

    var body: some View {
        let rel = TelefamCoreBridge.resolveFollowState(withIFollow: member.iFollow, theyFollowMe: member.followsMe)

        HStack(spacing: 12) {
            HStack(spacing: 12) {
                ZStack {
                    Circle()
                        .fill(
                            LinearGradient(colors: [TelefamColors.crimsonBright, TelefamColors.crimsonDeep], startPoint: .top, endPoint: .bottom)
                        )
                    Text(String(member.displayName.prefix(1)).uppercased())
                        .font(.system(size: 18, weight: .bold))
                        .foregroundColor(.white)
                    if let img = avatarImage {
                        Image(uiImage: img)
                            .resizable()
                            .scaledToFill()
                            .clipShape(Circle())
                    }
                }
                .frame(width: 48, height: 48)
                .clipShape(Circle())

                VStack(alignment: .leading, spacing: 2) {
                    Text(member.displayName)
                        .font(.system(size: 16, weight: .bold))
                        .foregroundColor(TelefamColors.textPrimary)
                        .lineLimit(1)
                    Text("@\(member.username)")
                        .font(.system(size: 13))
                        .foregroundColor(TelefamColors.textSecondary)
                        .lineLimit(1)
                }

                Spacer(minLength: 8)
            }
            .contentShape(Rectangle())
            .onTapGesture(perform: onOpenProfile)

            Button(action: onToggleFollow) {
                actionButtonLabel(state: rel)
            }
            .disabled(isToggling)
            .buttonStyle(.plain)
            .frame(minHeight: 48)
        }
        .padding(.horizontal, 16)
        .padding(.vertical, 8)
        .task(id: member.avatarUrl) {
            guard !member.avatarUrl.isEmpty else { return }
            if let data = await TelefamNetworkClient.shared.downloadAuthenticatedMediaData(remoteUrl: member.avatarUrl, platform: platformName),
               let img = UIImage(data: data) {
                avatarImage = img
            }
        }
    }

    @ViewBuilder
    private func actionButtonLabel(state: String) -> some View {
        let (title, icon, isGreen, isFollowingOnly): (String, String, Bool, Bool) = {
            switch state {
            case "FRIENDS": return ("Friends", "person.fill.checkmark", true, false)
            case "FOLLOWING": return ("Following", "person.fill.checkmark", false, true)
            case "FOLLOW_BACK": return ("Follow Back", "person.badge.plus", false, false)
            default: return ("Follow", "person.badge.plus", false, false)
            }
        }()

        HStack(spacing: 6) {
            if isToggling {
                ProgressView()
                    .tint(isFollowingOnly ? TelefamColors.textPrimary : .white)
                    .scaleEffect(0.8)
            } else {
                Image(systemName: icon)
                    .font(.system(size: 13, weight: .semibold))
                Text(title)
                    .font(.system(size: 13, weight: .semibold))
            }
        }
        .foregroundColor(isFollowingOnly ? TelefamColors.textPrimary : .white)
        .padding(.horizontal, 14)
        .frame(height: 36)
        .background(
            Group {
                if isGreen {
                    LinearGradient(colors: [TelefamColors.friendsGreen, TelefamColors.friendsGreenDeep], startPoint: .top, endPoint: .bottom)
                } else if isFollowingOnly {
                    TelefamColors.inputBg
                } else {
                    LinearGradient(colors: [TelefamColors.crimsonBright, TelefamColors.crimson], startPoint: .top, endPoint: .bottom)
                }
            }
        )
        .clipShape(RoundedRectangle(cornerRadius: 12, style: .continuous))
        .overlay(
            RoundedRectangle(cornerRadius: 12, style: .continuous)
                .stroke(
                    isGreen ? TelefamColors.friendsGreen : (isFollowingOnly ? TelefamColors.inputBorder : TelefamColors.crimsonBright),
                    lineWidth: 1
                )
        )
    }
}
