import SwiftUI

enum AppleHomeTab: String, CaseIterable {
    case home = "Home"
    case communities = "Communities"
    case post = "Post"
    case chats = "Chats"
    case profile = "Profile"

    var iconName: String {
        switch self {
        case .home: return "house.fill"
        case .communities: return "person.2"
        case .post: return "plus"
        case .chats: return "ellipsis.bubble"
        case .profile: return "person"
        }
    }
}

enum AppleTopAction: String {
    case none
    case search = "Search"
    case notifications = "Notifications"
    case reels = "Reels"
}

struct TelefamHomeView: View {
    @ObservedObject var viewModel: AppleAuthViewModel
    @Environment(\.horizontalSizeClass) private var horizontalSizeClass

    var body: some View {
        let showingSettings = viewModel.settingsRoute != nil
        let showingPublicProfile = !showingSettings && !viewModel.publicProfileStack.isEmpty
        let showingCreatePost = (!showingSettings && !showingPublicProfile && viewModel.selectedTab == .post && viewModel.topAction == .none)
        let showingFullBleedProfile = (!showingSettings && !showingPublicProfile && !showingCreatePost && viewModel.selectedTab == .profile && viewModel.topAction == .none)
        let showingCommunities = (!showingSettings && !showingPublicProfile && !showingCreatePost && viewModel.selectedTab == .communities && viewModel.topAction == .none)
        ZStack {
            TelefamColors.black.ignoresSafeArea()

            if showingSettings {
                AppleSettingsRootView(viewModel: viewModel)
            } else if showingCreatePost {
                TelefamCreatePostFlowView(viewModel: viewModel)
            } else if horizontalSizeClass == .regular {
                HStack(spacing: 0) {
                    ipadSidebar
                    Rectangle().fill(TelefamColors.navBorder).frame(width: 1)
                    if showingPublicProfile {
                        TelefamPublicProfileView(viewModel: viewModel)
                    } else if showingFullBleedProfile {
                        AppleOwnerProfileView(viewModel: viewModel)
                    } else if showingCommunities {
                        VStack(spacing: 0) {
                            topBar
                            TelefamCommunitiesView(viewModel: viewModel)
                        }
                    } else {
                        VStack(spacing: 0) {
                            topBar
                            Spacer()
                            comingSoonStage
                            Spacer()
                        }
                    }
                }
            } else {
                VStack(spacing: 0) {
                    if showingPublicProfile {
                        TelefamPublicProfileView(viewModel: viewModel)
                    } else if showingFullBleedProfile {
                        AppleOwnerProfileView(viewModel: viewModel)
                    } else if showingCommunities {
                        topBar
                        TelefamCommunitiesView(viewModel: viewModel)
                    } else {
                        topBar
                        Spacer()
                        comingSoonStage
                        Spacer()
                    }
                    bottomBar
                }
            }

            if viewModel.accountRecoveredBanner {
                VStack {
                    Button {
                        viewModel.accountRecoveredBanner = false
                    } label: {
                        HStack(spacing: 8) {
                            Image(systemName: "checkmark.circle.fill")
                            Text("Account restored")
                                .font(.system(size: 13.5, weight: .semibold))
                        }
                        .foregroundColor(.white)
                        .padding(.horizontal, 16)
                        .padding(.vertical, 10)
                        .background(TelefamColors.friendsGreenDeep)
                        .clipShape(Capsule())
                        .shadow(radius: 8)
                    }
                    .padding(.top, 16)
                    Spacer()
                }
            }
        }
    }

    private var topBar: some View {
        HStack {
            HStack(spacing: 10) {
                TelefamLogoMark(size: 38)
                HStack(spacing: 0) {
                    Text("Tele").foregroundColor(TelefamColors.textPrimary)
                    Text("fam").foregroundColor(TelefamColors.crimsonBright)
                }
                .font(.system(size: 26, weight: .heavy, design: .rounded))
            }

            Spacer()

            HStack(spacing: 10) {
                topCircleButton(systemName: "magnifyingglass", action: .search, isReels: false)
                topCircleButton(systemName: "bell", action: .notifications, isReels: false)
                topCircleButton(systemName: "film", action: .reels, isReels: true)
            }
        }
        .padding(.horizontal, 16)
        .padding(.vertical, 12)
        .background(TelefamColors.black)
    }

    private func topCircleButton(systemName: String, action: AppleTopAction, isReels: Bool) -> some View {
        let selected = viewModel.topAction == action
        return Button {
            viewModel.topAction = selected ? .none : action
        } label: {
            Image(systemName: systemName)
                .font(.system(size: 17, weight: .semibold))
                .foregroundColor(selected ? .white : (isReels ? TelefamColors.crimsonBright : TelefamColors.textPrimary))
                .frame(width: 42, height: 42)
                .background(selected ? TelefamColors.crimsonBright : TelefamColors.iconBtnBg)
                .clipShape(Circle())
                .overlay(
                    Circle().stroke(
                        selected ? TelefamColors.crimsonBright : (isReels ? TelefamColors.crimson.opacity(0.65) : TelefamColors.iconBtnBorder),
                        lineWidth: 1
                    )
                )
        }
    }

    private var bottomBar: some View {
        VStack(spacing: 0) {
            Rectangle().fill(TelefamColors.navBorder).frame(height: 1)
            HStack(spacing: 0) {
                tabButton(.home)
                tabButton(.communities)
                postTabButton
                tabButton(.chats)
                tabButton(.profile)
            }
            .frame(height: 68)
            .padding(.horizontal, 6)
            .background(TelefamColors.navBg)
        }
    }

    private func tabButton(_ tab: AppleHomeTab) -> some View {
        let selected = viewModel.selectedTab == tab
        let iconName = (tab == .home && !selected) ? "house" : tab.iconName
        return Button {
            viewModel.publicProfileStack = []
            viewModel.activePublicProfile = nil
            viewModel.selectedTab = tab
            viewModel.topAction = .none
        } label: {
            VStack(spacing: 4) {
                Image(systemName: iconName)
                    .font(.system(size: 20, weight: selected ? .semibold : .regular))
                Text(tab.rawValue)
                    .font(.system(size: 11, weight: selected ? .semibold : .regular))
            }
            .foregroundColor(selected ? TelefamColors.crimsonBright : TelefamColors.textPrimary)
            .frame(maxWidth: .infinity)
        }
    }

    private var postTabButton: some View {
        let selected = viewModel.selectedTab == .post
        return Button {
            viewModel.publicProfileStack = []
            viewModel.activePublicProfile = nil
            viewModel.selectedTab = .post
            viewModel.topAction = .none
        } label: {
            VStack(spacing: 3) {
                ZStack {
                    Circle()
                        .fill(LinearGradient(colors: [TelefamColors.crimsonBright, TelefamColors.crimson, TelefamColors.crimsonDeep], startPoint: .top, endPoint: .bottom))
                        .frame(width: 44, height: 44)
                        .shadow(color: TelefamColors.crimsonBright.opacity(0.45), radius: 10, y: 3)
                    Image(systemName: "plus")
                        .font(.system(size: 20, weight: .bold))
                        .foregroundColor(.white)
                }
                .offset(y: -4)
                Text("Post")
                    .font(.system(size: 11, weight: selected ? .semibold : .medium))
                    .foregroundColor(selected ? TelefamColors.crimsonBright : TelefamColors.textPrimary)
            }
            .frame(maxWidth: .infinity)
        }
    }

    private var ipadSidebar: some View {
        VStack(spacing: 22) {
            tabButton(.home)
            tabButton(.communities)
            postTabButton
            tabButton(.chats)
            tabButton(.profile)
            Spacer()
        }
        .padding(.top, 24)
        .frame(width: 92)
        .background(TelefamColors.navBg)
    }

    private var comingSoonStage: some View {
        let activeTitle: String
        let activeIcon: String
        if viewModel.topAction != .none {
            activeTitle = viewModel.topAction.rawValue
            switch viewModel.topAction {
            case .search: activeIcon = "magnifyingglass"
            case .notifications: activeIcon = "bell"
            case .reels: activeIcon = "film"
            case .none: activeIcon = "house.fill"
            }
        } else {
            activeTitle = viewModel.selectedTab.rawValue
            activeIcon = viewModel.selectedTab.iconName
        }

        return VStack(spacing: 14) {
            ZStack {
                Circle()
                    .fill(TelefamColors.crimsonBright.opacity(0.14))
                    .frame(width: 64, height: 64)
                    .overlay(Circle().stroke(TelefamColors.crimsonBright.opacity(0.35), lineWidth: 1))
                Image(systemName: activeIcon)
                    .font(.system(size: 26, weight: .semibold))
                    .foregroundColor(TelefamColors.crimsonBright)
            }

            Text(activeTitle)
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

            if viewModel.topAction == .none && viewModel.selectedTab == .profile {
                if !viewModel.cachedIdentity.isEmpty {
                    Text(viewModel.cachedIdentity)
                        .font(.system(size: 14))
                        .foregroundColor(TelefamColors.textSecondary)
                }

                Button(action: viewModel.signOut) {
                    Image(systemName: "rectangle.portrait.and.arrow.right")
                        .foregroundColor(TelefamColors.textPrimary)
                        .frame(width: 48, height: 48)
                        .background(TelefamColors.inputBg)
                        .clipShape(Circle())
                        .overlay(Circle().stroke(TelefamColors.crimson, lineWidth: 1.2))
                }
                .padding(.top, 6)
            }

            if viewModel.isNetworkUnreachable {
                Label("No internet connection", systemImage: "wifi.slash")
                    .font(.system(size: 12))
                    .foregroundColor(TelefamColors.textSecondary)
                    .padding(.top, 4)
            }
        }
        .padding(.horizontal, 24)
        .padding(.vertical, 32)
        .frame(maxWidth: 420)
        .background(TelefamColors.cardBg)
        .clipShape(RoundedRectangle(cornerRadius: 24, style: .continuous))
        .overlay(RoundedRectangle(cornerRadius: 24, style: .continuous).stroke(TelefamColors.cardBorder, lineWidth: 1))
        .padding(.horizontal, 20)
    }
}
