import AuthenticationServices
import BackgroundTasks
import Combine
import PhotosUI
import Security
import SwiftUI
import UniformTypeIdentifiers

struct ApplePickedMovieFile: Transferable {
    let url: URL

    static var transferRepresentation: some TransferRepresentation {
        FileRepresentation(contentType: .movie) { movie in
            SentTransferredFile(movie.url)
        } importing: { received in
            let caches = FileManager.default.urls(for: .cachesDirectory, in: .userDomainMask).first
                ?? FileManager.default.temporaryDirectory
            let ext = received.file.pathExtension.isEmpty ? "mp4" : received.file.pathExtension.lowercased()
            let dest = caches.appendingPathComponent("tf_vid_\(UUID().uuidString).\(ext)")
            if FileManager.default.fileExists(atPath: dest.path) {
                try? FileManager.default.removeItem(at: dest)
            }
            try FileManager.default.copyItem(at: received.file, to: dest)
            return Self(url: dest)
        }
    }
}

enum AppleAuthStep {
    case phoneEntry
    case otpVerification
    case authenticated
}

@MainActor
final class AppleAuthViewModel: ObservableObject {
    @Published var step: AppleAuthStep = .phoneEntry
    @Published var selectedTab: AppleHomeTab = .home
    @Published var topAction: AppleTopAction = .none
    @Published var profileTab: AppleProfileContentTab = .posts
    @Published var countries: [TelefamCountryObj] = []
    @Published var selectedCountry: TelefamCountryObj?
    @Published var phoneInput: String = ""
    @Published var e164Phone: String = ""
    @Published var formattedPhone: String = ""
    @Published var otpCode: String = ""
    @Published var isLoading: Bool = false
    @Published var isNetworkUnreachable: Bool = false
    @Published var errorMessage: String?
    @Published var profileErrorMessage: String?
    @Published var cooldownFormatted: String = "00:00"
    @Published var remainingSeconds: Int64 = 0
    @Published var inHourlyCooldown: Bool = false
    @Published var currentAppleNonce: String = ""
    @Published var userRole: String = "member"
    @Published var cachedIdentity: String = ""
    @Published var session: CachedAppleSession?

    @Published var showEditProfile: Bool = false
    @Published var showSettingsModal: Bool = false
    @Published var showCoverManager: Bool = false
    @Published var pendingCropImage: UIImage?
    @Published var pendingCropIsAvatar: Bool = true

    @Published var isSavingProfile: Bool = false
    @Published var isProfileOtpSending: Bool = false
    @Published var isProfileOtpVerifying: Bool = false
    @Published var profileOtpSentPhone: String = ""
    @Published var profileOtpSentE164: String = ""

    @Published var communityTab: AppleCommunityTab = .all
    @Published var communitySort: AppleCommunitySort = .default
    @Published var communityQuery: String = ""
    @Published var communityMembers: [CachedAppleCommunityMember] = []
    @Published var isCommunityLoading: Bool = false
    @Published var togglingFollowUserIds: Set<String> = []
    @Published var communityErrorMessage: String?

    @Published var publicProfileStack: [String] = []
    @Published var activePublicProfile: CachedApplePublicProfile?
    @Published var isPublicProfileLoading: Bool = false
    @Published var isTogglingPublicFollow: Bool = false
    @Published var isUpdatingNickname: Bool = false
    @Published var isBlockingUser: Bool = false
    @Published var isSubmittingReport: Bool = false
    @Published var reportSubmitted: Bool = false
    @Published var publicProfileErrorMessage: String?

    @Published var connectionsModalKind: String?
    @Published var connectionsUsers: [CachedAppleCommunityMember] = []
    @Published var connectionsPrivacyRestricted: Bool = false
    @Published var isConnectionsLoading: Bool = false

    @Published var blockedUsers: [CachedAppleBlockedUser] = []
    @Published var isBlockedUsersLoading: Bool = false
    @Published var isSavingPrivacy: Bool = false
    @Published var pendingDeepLinkHandle: String?

    @Published var settingsRoute: AppleSettingsRoute? = nil
    @Published var settingsSearchQuery: String = ""
    @Published var pendingSyncCount: Int = 0
    @Published var savedAccounts: [SavedAppleAccountSummary] = []
    @Published var isAddingAccountFlow: Bool = false
    @Published var previousUserIdBeforeAddAccount: String? = nil
    @Published var qrHexColor: String = "#D30712"

    @Published var deleteStep: AppleDeleteAccountStep = .reason
    @Published var deleteReasonCode: String = "taking_break"
    @Published var deleteCustomNote: String = ""
    @Published var isExportingData: Bool = false
    @Published var isSendingDeleteOtp: Bool = false
    @Published var isDeletingAccount: Bool = false
    @Published var deleteErrorMessage: String?
    @Published var deleteScheduledPurgeAt: String = ""

    @Published var supportTickets: [CachedAppleSupportTicket] = []
    @Published var isSubmittingTicket: Bool = false
    @Published var ticketSubmitted: Bool = false
    @Published var ticketErrorMessage: String?
    @Published var accountRecoveredBanner: Bool = false
    @Published var postComposer = ApplePostComposerState()

    private var resendAtEpoch: Int64 = 0
    private var hourlyLockUntilEpoch: Int64 = 0
    private var timerTask: Task<Void, Never>?
    private var communitySearchTask: Task<Void, Never>?
    private var communityLoadTask: Task<Void, Never>?
    private var publicProfileLoadTask: Task<Void, Never>?
    private var postPublishTask: Task<Void, Never>?
    private var videoThumbTask: Task<Void, Never>?

    let platformName: String = {
        #if os(watchOS)
        return "watchos"
        #elseif os(iOS)
        return UIDevice.current.userInterfaceIdiom == .pad ? "ipados" : "ios"
        #else
        return "ios"
        #endif
    }()

    init() {
        let all = TelefamCoreBridge.allCountries()
        self.countries = all
        let detected = AppleDeviceSignalDetector.detectCountryIsoSilently()
        self.selectedCountry = all.first(where: { $0.iso2 == detected }) ?? all.first(where: { $0.iso2 == "KE" })

        self.qrHexColor = KeychainVault.shared.loadQrHexColor()
        self.savedAccounts = KeychainVault.shared.listSavedAccounts()
        self.pendingSyncCount = KeychainVault.shared.loadPendingSyncQueue().count
        self.supportTickets = KeychainVault.shared.loadCachedSupportTickets()

        if let saved = KeychainVault.shared.loadSession() {
            self.session = saved
            self.userRole = saved.role
            self.cachedIdentity = !saved.phone.isEmpty ? saved.phone : (!saved.email.isEmpty ? saved.email : saved.displayName)
            self.step = .authenticated
            Task {
                await syncSessionWithServer()
                _ = await TelefamNetworkClient.shared.processPendingSyncQueue(platform: platformName)
                self.pendingSyncCount = KeychainVault.shared.loadPendingSyncQueue().count
                self.savedAccounts = KeychainVault.shared.listSavedAccounts()
            }
        }

        TelefamNetworkClient.shared.onSessionUpdatedInBackground = { [weak self] updated in
            DispatchQueue.main.async {
                self?.session = updated
                self?.userRole = updated.role
                self?.cachedIdentity = !updated.phone.isEmpty ? updated.phone : (!updated.email.isEmpty ? updated.email : updated.displayName)
                self?.pendingSyncCount = KeychainVault.shared.loadPendingSyncQueue().count
                self?.savedAccounts = KeychainVault.shared.listSavedAccounts()
            }
        }

        TelefamNetworkClient.shared.onConnectivityChanged = { [weak self] online in
            guard let self else { return }
            if online {
                self.isNetworkUnreachable = false
                if self.step == .authenticated {
                    Task {
                        _ = await TelefamNetworkClient.shared.processPendingSyncQueue(platform: self.platformName)
                        await self.syncSessionWithServer()
                        if self.selectedTab == .communities {
                            self.loadCommunityMembers()
                        }
                    }
                }
            } else if self.step == .authenticated {
                self.isNetworkUnreachable = true
            }
        }
    }

    func syncSessionWithServer() async {
        do {
            let updated = try await TelefamNetworkClient.shared.verifyOrRefreshSession(platform: platformName)
            session = updated
            userRole = updated.role
            cachedIdentity = !updated.phone.isEmpty ? updated.phone : (!updated.email.isEmpty ? updated.email : updated.displayName)
            isNetworkUnreachable = false
        } catch TelefamApiError.sessionRevoked {
            session = nil
            step = .phoneEntry
        } catch TelefamApiError.networkUnreachable {
            isNetworkUnreachable = true
        } catch {
            // Stay logged in offline with cached profile
        }
    }

    func refreshProfilePullDown() async {
        profileErrorMessage = nil
        _ = await TelefamNetworkClient.shared.processPendingSyncQueue(platform: platformName)
        await syncSessionWithServer()
    }

    func selectCommunityTab(_ tab: AppleCommunityTab) {
        guard communityTab != tab else { return }
        communityTab = tab
        communityErrorMessage = nil
        loadCommunityMembers()
    }

    func selectCommunitySort(_ sort: AppleCommunitySort) {
        guard communitySort != sort else { return }
        communitySort = sort
        communityErrorMessage = nil
        loadCommunityMembers()
    }

    func scheduleCommunitySearch() {
        communitySearchTask?.cancel()
        communitySearchTask = Task {
            try? await Task.sleep(nanoseconds: 300_000_000)
            guard !Task.isCancelled else { return }
            loadCommunityMembers()
        }
    }

    func loadCommunityMembers() {
        communityLoadTask?.cancel()
        communityLoadTask = Task {
            await refreshCommunityAsync(isPullRefresh: false)
        }
    }

    func refreshCommunityAsync(isPullRefresh: Bool = true) async {
        let tab = communityTab
        if tab == .groups || tab == .channels {
            communityMembers = []
            isCommunityLoading = false
            communityErrorMessage = nil
            return
        }

        let cached = communityQuery.isEmpty ? KeychainVault.shared.loadCachedCommunity(tab: tab.rawValue) : []
        if !cached.isEmpty {
            communityMembers = cached
            isCommunityLoading = false
        } else if !isPullRefresh {
            if communityQuery.isEmpty { communityMembers = [] }
            isCommunityLoading = true
        }
        communityErrorMessage = nil

        do {
            let fresh = try await TelefamNetworkClient.shared.fetchCommunityMembers(
                tab: tab.rawValue,
                rawQuery: communityQuery,
                sort: communitySort.rawValue,
                platform: platformName
            )
            communityMembers = fresh
            isCommunityLoading = false
            isNetworkUnreachable = false
        } catch TelefamApiError.sessionRevoked {
            isCommunityLoading = false
            session = nil
            communityMembers = []
            step = .phoneEntry
        } catch TelefamApiError.networkUnreachable {
            isCommunityLoading = false
            isNetworkUnreachable = true
        } catch TelefamApiError.message(let msg) {
            isCommunityLoading = false
            communityErrorMessage = msg
        } catch {
            isCommunityLoading = false
            communityErrorMessage = "Error has occurred, try again"
        }
    }

    func toggleFollowMember(_ member: CachedAppleCommunityMember) {
        guard !togglingFollowUserIds.contains(member.userId) else { return }
        togglingFollowUserIds.insert(member.userId)
        communityErrorMessage = nil

        Task {
            defer { togglingFollowUserIds.remove(member.userId) }
            do {
                let res = try await TelefamNetworkClient.shared.toggleCommunityFollow(
                    targetUserId: member.userId,
                    currentlyFollowing: member.iFollow,
                    platform: platformName
                )
                isNetworkUnreachable = false
                if communityTab == .following && !res.iFollow {
                    communityMembers.removeAll { $0.userId == member.userId }
                } else {
                    communityMembers = communityMembers.map { item in
                        item.userId == member.userId
                            ? CachedAppleCommunityMember(
                                userId: item.userId,
                                displayName: item.displayName,
                                username: item.username,
                                avatarUrl: item.avatarUrl,
                                iFollow: res.iFollow,
                                followsMe: res.followsMe
                            )
                            : item
                    }
                }
            } catch TelefamApiError.sessionRevoked {
                session = nil
                communityMembers = []
                step = .phoneEntry
            } catch TelefamApiError.networkUnreachable {
                isNetworkUnreachable = true
            } catch TelefamApiError.message(let msg) {
                communityErrorMessage = msg
            } catch {
                communityErrorMessage = "Error has occurred, try again later"
            }
        }
    }

    func handleIncomingDeepLink(_ url: URL) {
        let handle = TelefamCoreBridge.parseProfileDeepLink(url.absoluteString)
        guard !handle.isEmpty else { return }
        if step == .authenticated && session != nil {
            openPublicProfile(lookup: handle)
        } else {
            pendingDeepLinkHandle = handle
        }
    }

    func openPublicProfile(lookup: String) {
        let clean = lookup.trimmingCharacters(in: .whitespacesAndNewlines).replacingOccurrences(of: "@", with: "")
        guard !clean.isEmpty else { return }
        if publicProfileStack.last?.caseInsensitiveCompare(clean) != .orderedSame {
            publicProfileStack.append(clean)
        }
        connectionsModalKind = nil
        connectionsUsers = []
        connectionsPrivacyRestricted = false
        publicProfileErrorMessage = nil
        reportSubmitted = false
        loadPublicProfileInternal(lookup: clean)
    }

    func refreshActivePublicProfile() async {
        guard let active = publicProfileStack.last else { return }
        await fetchPublicProfileAsync(lookup: active, isRefresh: true)
    }

    func popPublicProfile() {
        publicProfileLoadTask?.cancel()
        if publicProfileStack.count <= 1 {
            publicProfileStack = []
            activePublicProfile = nil
            isPublicProfileLoading = false
            publicProfileErrorMessage = nil
            connectionsModalKind = nil
            reportSubmitted = false
        } else {
            publicProfileStack.removeLast()
            if let prev = publicProfileStack.last {
                connectionsModalKind = nil
                publicProfileErrorMessage = nil
                reportSubmitted = false
                loadPublicProfileInternal(lookup: prev)
            }
        }
    }

    private func loadPublicProfileInternal(lookup: String) {
        publicProfileLoadTask?.cancel()
        publicProfileLoadTask = Task {
            await fetchPublicProfileAsync(lookup: lookup, isRefresh: false)
        }
    }

    private func fetchPublicProfileAsync(lookup: String, isRefresh: Bool) async {
        let cached = KeychainVault.shared.loadCachedPublicProfile(lookup: lookup)
        if !isRefresh {
            activePublicProfile = cached
            isPublicProfileLoading = (cached == nil)
        }
        publicProfileErrorMessage = nil

        do {
            let fresh = try await TelefamNetworkClient.shared.fetchPublicProfile(lookup: lookup, platform: platformName)
            activePublicProfile = fresh
            isPublicProfileLoading = false
            isNetworkUnreachable = false
        } catch TelefamApiError.sessionRevoked {
            isPublicProfileLoading = false
            session = nil
            publicProfileStack = []
            activePublicProfile = nil
            step = .phoneEntry
        } catch TelefamApiError.networkUnreachable {
            isPublicProfileLoading = false
            isNetworkUnreachable = true
        } catch TelefamApiError.message(let msg) {
            isPublicProfileLoading = false
            publicProfileErrorMessage = msg
        } catch {
            isPublicProfileLoading = false
            publicProfileErrorMessage = "Error has occurred, try again"
        }
    }

    func toggleFollowOnActivePublicProfile() {
        guard let profile = activePublicProfile, !profile.isSelf, !isTogglingPublicFollow else { return }
        isTogglingPublicFollow = true
        publicProfileErrorMessage = nil
        Task {
            defer { isTogglingPublicFollow = false }
            do {
                let res = try await TelefamNetworkClient.shared.toggleCommunityFollow(
                    targetUserId: profile.userId,
                    currentlyFollowing: profile.iFollow,
                    platform: platformName
                )
                let delta = (res.iFollow && !profile.iFollow) ? 1 : ((!res.iFollow && profile.iFollow) ? -1 : 0)
                let updated = CachedApplePublicProfile(
                    userId: profile.userId,
                    displayName: profile.displayName,
                    username: profile.username,
                    customNickname: profile.customNickname,
                    bio: profile.bio,
                    countryIso: profile.countryIso,
                    avatarUrl: profile.avatarUrl,
                    coverImages: profile.coverImages,
                    followersCount: max(0, profile.followersCount + delta),
                    followingCount: profile.followingCount,
                    subscribersCount: profile.subscribersCount,
                    privacyShowFollowers: profile.privacyShowFollowers,
                    privacyShowFollowing: profile.privacyShowFollowing,
                    privacyShowSubscribers: profile.privacyShowSubscribers,
                    iFollow: res.iFollow,
                    followsMe: res.followsMe,
                    isSelf: profile.isSelf,
                    cachedAtEpoch: Int64(Date().timeIntervalSince1970)
                )
                KeychainVault.shared.saveCachedPublicProfile(updated)
                activePublicProfile = updated
                isNetworkUnreachable = false
                communityMembers = communityMembers.map { item in
                    item.userId == profile.userId
                        ? CachedAppleCommunityMember(userId: item.userId, displayName: item.displayName, username: item.username, avatarUrl: item.avatarUrl, iFollow: res.iFollow, followsMe: res.followsMe)
                        : item
                }
            } catch TelefamApiError.sessionRevoked {
                session = nil
                publicProfileStack = []
                activePublicProfile = nil
                step = .phoneEntry
            } catch TelefamApiError.networkUnreachable {
                isNetworkUnreachable = true
            } catch TelefamApiError.message(let msg) {
                publicProfileErrorMessage = msg
            } catch {
                publicProfileErrorMessage = "Error has occurred, try again"
            }
        }
    }

    func openConnectionsList(targetUserId: String, kind: String, allowedByPrivacy: Bool) {
        if !allowedByPrivacy {
            connectionsModalKind = kind
            connectionsUsers = []
            connectionsPrivacyRestricted = true
            isConnectionsLoading = false
            return
        }
        connectionsModalKind = kind
        connectionsUsers = []
        connectionsPrivacyRestricted = false
        isConnectionsLoading = true
        Task {
            defer { isConnectionsLoading = false }
            do {
                let res = try await TelefamNetworkClient.shared.fetchProfileConnections(
                    targetUserId: targetUserId,
                    kind: kind,
                    platform: platformName
                )
                connectionsUsers = res.users
                connectionsPrivacyRestricted = res.privacyRestricted
                isNetworkUnreachable = false
            } catch TelefamApiError.sessionRevoked {
                connectionsModalKind = nil
                session = nil
                step = .phoneEntry
            } catch TelefamApiError.networkUnreachable {
                isNetworkUnreachable = true
            } catch {
                // Keep empty list quietly
            }
        }
    }

    func closeConnectionsList() {
        connectionsModalKind = nil
        connectionsUsers = []
        connectionsPrivacyRestricted = false
        isConnectionsLoading = false
    }

    func toggleFollowConnectionMember(_ member: CachedAppleCommunityMember) {
        guard !togglingFollowUserIds.contains(member.userId) else { return }
        togglingFollowUserIds.insert(member.userId)
        Task {
            defer { togglingFollowUserIds.remove(member.userId) }
            do {
                let res = try await TelefamNetworkClient.shared.toggleCommunityFollow(
                    targetUserId: member.userId,
                    currentlyFollowing: member.iFollow,
                    platform: platformName
                )
                connectionsUsers = connectionsUsers.map {
                    $0.userId == member.userId
                        ? CachedAppleCommunityMember(userId: $0.userId, displayName: $0.displayName, username: $0.username, avatarUrl: $0.avatarUrl, iFollow: res.iFollow, followsMe: res.followsMe)
                        : $0
                }
                communityMembers = communityMembers.map {
                    $0.userId == member.userId
                        ? CachedAppleCommunityMember(userId: $0.userId, displayName: $0.displayName, username: $0.username, avatarUrl: $0.avatarUrl, iFollow: res.iFollow, followsMe: res.followsMe)
                        : $0
                }
            } catch {
                // Handled gracefully
            }
        }
    }

    func saveNicknameForActiveProfile(_ rawNickname: String) {
        guard let profile = activePublicProfile, !profile.isSelf, !isUpdatingNickname else { return }
        isUpdatingNickname = true
        publicProfileErrorMessage = nil
        Task {
            defer { isUpdatingNickname = false }
            do {
                let saved = try await TelefamNetworkClient.shared.setUserNickname(
                    targetUserId: profile.userId,
                    nickname: rawNickname,
                    platform: platformName
                )
                if let current = activePublicProfile {
                    activePublicProfile = CachedApplePublicProfile(
                        userId: current.userId,
                        displayName: current.displayName,
                        username: current.username,
                        customNickname: saved,
                        bio: current.bio,
                        countryIso: current.countryIso,
                        avatarUrl: current.avatarUrl,
                        coverImages: current.coverImages,
                        followersCount: current.followersCount,
                        followingCount: current.followingCount,
                        subscribersCount: current.subscribersCount,
                        privacyShowFollowers: current.privacyShowFollowers,
                        privacyShowFollowing: current.privacyShowFollowing,
                        privacyShowSubscribers: current.privacyShowSubscribers,
                        iFollow: current.iFollow,
                        followsMe: current.followsMe,
                        isSelf: current.isSelf,
                        cachedAtEpoch: Int64(Date().timeIntervalSince1970)
                    )
                }
                isNetworkUnreachable = false
            } catch TelefamApiError.networkUnreachable {
                isNetworkUnreachable = true
            } catch TelefamApiError.message(let msg) {
                publicProfileErrorMessage = msg
            } catch {
                publicProfileErrorMessage = "Error has occurred, try again"
            }
        }
    }

    func blockActivePublicProfile() {
        guard let profile = activePublicProfile, !profile.isSelf, !isBlockingUser else { return }
        isBlockingUser = true
        publicProfileErrorMessage = nil
        Task {
            defer { isBlockingUser = false }
            do {
                try await TelefamNetworkClient.shared.blockUser(
                    targetUserId: profile.userId,
                    displayName: profile.displayName,
                    username: profile.username,
                    avatarUrl: profile.avatarUrl,
                    platform: platformName
                )
                blockedUsers = KeychainVault.shared.loadCachedBlockedUsers()
                communityMembers.removeAll { $0.userId == profile.userId }
                connectionsUsers.removeAll { $0.userId == profile.userId }
                popPublicProfile()
                await syncSessionWithServer()
            } catch TelefamApiError.networkUnreachable {
                isNetworkUnreachable = true
            } catch TelefamApiError.message(let msg) {
                publicProfileErrorMessage = msg
            } catch {
                publicProfileErrorMessage = "Error has occurred, try again"
            }
        }
    }

    func loadBlockedUsersInSettings() {
        let cached = KeychainVault.shared.loadCachedBlockedUsers()
        blockedUsers = cached
        isBlockedUsersLoading = cached.isEmpty
        Task {
            defer { isBlockedUsersLoading = false }
            do {
                blockedUsers = try await TelefamNetworkClient.shared.fetchBlockedUsers(platform: platformName)
                isNetworkUnreachable = false
            } catch TelefamApiError.networkUnreachable {
                isNetworkUnreachable = true
            } catch {
                // Keep cached
            }
        }
    }

    func unblockUserFromSettings(targetUserId: String) {
        Task {
            do {
                blockedUsers = try await TelefamNetworkClient.shared.unblockUser(targetUserId: targetUserId, platform: platformName)
                isNetworkUnreachable = false
                if selectedTab == .communities {
                    loadCommunityMembers()
                }
            } catch TelefamApiError.networkUnreachable {
                isNetworkUnreachable = true
            } catch {
                // Ignore
            }
        }
    }

    func submitReportForActiveProfile(category: String, details: String) {
        guard let profile = activePublicProfile, !profile.isSelf, !isSubmittingReport else { return }
        isSubmittingReport = true
        publicProfileErrorMessage = nil
        Task {
            defer { isSubmittingReport = false }
            do {
                try await TelefamNetworkClient.shared.submitUserReport(
                    targetUserId: profile.userId,
                    category: category,
                    details: details,
                    platform: platformName
                )
                reportSubmitted = true
                isNetworkUnreachable = false
            } catch TelefamApiError.networkUnreachable {
                isNetworkUnreachable = true
            } catch TelefamApiError.message(let msg) {
                publicProfileErrorMessage = msg
            } catch {
                publicProfileErrorMessage = "Error has occurred, try again"
            }
        }
    }

    func resetReportState() {
        reportSubmitted = false
        isSubmittingReport = false
    }

    func openSettings() {
        savedAccounts = KeychainVault.shared.listSavedAccounts()
        pendingSyncCount = KeychainVault.shared.loadPendingSyncQueue().count
        qrHexColor = KeychainVault.shared.loadQrHexColor()
        settingsSearchQuery = ""
        settingsRoute = .main
        loadBlockedUsersInSettings()
        loadSupportTickets()
    }

    func openShareProfile() {
        qrHexColor = KeychainVault.shared.loadQrHexColor()
        settingsRoute = .shareProfile
    }

    func navigateSettingsTo(_ route: AppleSettingsRoute) {
        if route == .deleteAccount {
            deleteStep = .reason
            deleteErrorMessage = nil
            deleteScheduledPurgeAt = ""
        } else if route == .reportProblem || route == .helpSupport {
            ticketSubmitted = false
            ticketErrorMessage = nil
        } else if route == .addAccount {
            savedAccounts = KeychainVault.shared.listSavedAccounts()
        }
        settingsRoute = route
    }

    func navigateSettingsBack() {
        guard let current = settingsRoute else { return }
        if current == .main {
            settingsRoute = nil
            settingsSearchQuery = ""
        } else {
            settingsRoute = .main
        }
    }

    func startAddAccountFlow() {
        previousUserIdBeforeAddAccount = KeychainVault.shared.suspendActiveSessionForAddAccount()
        isAddingAccountFlow = true
        settingsRoute = nil
        otpCode = ""
        errorMessage = nil
        step = .phoneEntry
    }

    func cancelAddAccountFlow() {
        if let prevId = previousUserIdBeforeAddAccount,
           let restored = KeychainVault.shared.restoreActiveAccount(userId: prevId) {
            session = restored
            userRole = restored.role
            cachedIdentity = !restored.phone.isEmpty ? restored.phone : (!restored.email.isEmpty ? restored.email : restored.displayName)
            isAddingAccountFlow = false
            previousUserIdBeforeAddAccount = nil
            step = .authenticated
            settingsRoute = .addAccount
            savedAccounts = KeychainVault.shared.listSavedAccounts()
            return
        }
        isAddingAccountFlow = false
        previousUserIdBeforeAddAccount = nil
    }

    func switchSavedAccount(userId: String) {
        guard let switched = KeychainVault.shared.switchActiveAccount(userId: userId) else { return }
        session = switched
        userRole = switched.role
        cachedIdentity = !switched.phone.isEmpty ? switched.phone : (!switched.email.isEmpty ? switched.email : switched.displayName)
        savedAccounts = KeychainVault.shared.listSavedAccounts()
        pendingSyncCount = KeychainVault.shared.loadPendingSyncQueue().count
        blockedUsers = KeychainVault.shared.loadCachedBlockedUsers()
        supportTickets = KeychainVault.shared.loadCachedSupportTickets()
        communityMembers = []
        publicProfileStack = []
        activePublicProfile = nil
        settingsRoute = nil
        selectedTab = .home
        Task {
            await syncSessionWithServer()
            _ = await TelefamNetworkClient.shared.processPendingSyncQueue(platform: platformName)
            self.pendingSyncCount = KeychainVault.shared.loadPendingSyncQueue().count
        }
    }

    func removeSavedAccount(userId: String) {
        let activeBefore = session?.userId
        let next = KeychainVault.shared.removeSavedAccount(userId: userId)
        savedAccounts = KeychainVault.shared.listSavedAccounts()
        if activeBefore == userId {
            if let next {
                session = next
                userRole = next.role
                cachedIdentity = !next.phone.isEmpty ? next.phone : (!next.email.isEmpty ? next.email : next.displayName)
            } else {
                session = nil
                settingsRoute = nil
                step = .phoneEntry
            }
        }
    }

    func updateAllSettings(_ payload: AppleAccountSettingsPayload) {
        Task {
            do {
                let updated = try await TelefamNetworkClient.shared.updateAllSettingsOfflineFirst(settings: payload, platform: platformName)
                session = updated
                pendingSyncCount = KeychainVault.shared.loadPendingSyncQueue().count
                savedAccounts = KeychainVault.shared.listSavedAccounts()
                isNetworkUnreachable = false
            } catch TelefamApiError.sessionRevoked {
                settingsRoute = nil
                session = nil
                step = .phoneEntry
            } catch TelefamApiError.networkUnreachable {
                isNetworkUnreachable = true
                pendingSyncCount = KeychainVault.shared.loadPendingSyncQueue().count
            } catch {
                // Saved optimistically in encrypted vault
            }
        }
    }

    func selectQrColor(_ hex: String) {
        let clean = TelefamCoreBridge.validateQrHexColor(hex)
        KeychainVault.shared.saveQrHexColor(clean)
        qrHexColor = clean
    }

    func resetQrColor() {
        KeychainVault.shared.saveQrHexColor("#D30712")
        qrHexColor = "#D30712"
    }

    func exportUserDataJson() async -> String? {
        isExportingData = true
        deleteErrorMessage = nil
        defer { isExportingData = false }
        return try? await TelefamNetworkClient.shared.exportUserDataJson(platform: platformName)
    }

    func sendDeleteAccountOtp() {
        guard !isSendingDeleteOtp else { return }
        isSendingDeleteOtp = true
        deleteErrorMessage = nil
        Task {
            defer { isSendingDeleteOtp = false }
            do {
                let (resendSec, hourly) = try await TelefamNetworkClient.shared.sendDeleteAccountOtp(platform: platformName)
                let now = Int64(Date().timeIntervalSince1970)
                resendAtEpoch = now + resendSec
                hourlyLockUntilEpoch = hourly ? now + resendSec : 0
                startCountdown()
            } catch TelefamApiError.rateLimited(let hourly, let retryAfter) {
                let now = Int64(Date().timeIntervalSince1970)
                resendAtEpoch = now + retryAfter
                hourlyLockUntilEpoch = hourly ? now + retryAfter : 0
                startCountdown()
            } catch TelefamApiError.networkUnreachable {
                isNetworkUnreachable = true
                deleteErrorMessage = "No internet connection"
            } catch TelefamApiError.message(let msg) {
                deleteErrorMessage = msg
            } catch {
                deleteErrorMessage = "Error has occurred, try again"
            }
        }
    }

    func confirmDeleteWithPhone(otp: String) {
        guard TelefamCoreBridge.validateOtp(otp), !isDeletingAccount else {
            deleteErrorMessage = "Enter 6-digit code"
            return
        }
        isDeletingAccount = true
        deleteErrorMessage = nil
        let sanitizedReason = TelefamCoreBridge.sanitizeDeletionReason(deleteReasonCode, customNote: deleteCustomNote)
        Task {
            defer { isDeletingAccount = false }
            do {
                let res = try await TelefamNetworkClient.shared.verifyAndScheduleDeleteAccount(
                    reason: sanitizedReason,
                    otp: otp,
                    idToken: nil,
                    nonce: nil,
                    platform: platformName
                )
                deleteScheduledPurgeAt = res.scheduledPurgeAt
                deleteStep = .scheduledDone
                savedAccounts = KeychainVault.shared.listSavedAccounts()
            } catch TelefamApiError.networkUnreachable {
                isNetworkUnreachable = true
                deleteErrorMessage = "No internet connection"
            } catch TelefamApiError.message(let msg) {
                deleteErrorMessage = msg
            } catch {
                deleteErrorMessage = "Error has occurred, try again"
            }
        }
    }

    func confirmDeleteWithApple(_ result: Result<ASAuthorization, Error>) {
        switch result {
        case .success(let auth):
            guard let cred = auth.credential as? ASAuthorizationAppleIDCredential,
                  let tokenData = cred.identityToken,
                  let idToken = String(data: tokenData, encoding: .utf8) else {
                deleteErrorMessage = "Verification failed"
                return
            }
            isDeletingAccount = true
            deleteErrorMessage = nil
            let sanitizedReason = TelefamCoreBridge.sanitizeDeletionReason(deleteReasonCode, customNote: deleteCustomNote)
            Task {
                defer { isDeletingAccount = false }
                do {
                    let res = try await TelefamNetworkClient.shared.verifyAndScheduleDeleteAccount(
                        reason: sanitizedReason,
                        otp: nil,
                        idToken: idToken,
                        nonce: currentAppleNonce,
                        platform: platformName
                    )
                    deleteScheduledPurgeAt = res.scheduledPurgeAt
                    deleteStep = .scheduledDone
                    savedAccounts = KeychainVault.shared.listSavedAccounts()
                } catch TelefamApiError.networkUnreachable {
                    isNetworkUnreachable = true
                    deleteErrorMessage = "No internet connection"
                } catch TelefamApiError.message(let msg) {
                    deleteErrorMessage = msg
                } catch {
                    deleteErrorMessage = "Error has occurred, try again"
                }
            }
        case .failure:
            break
        }
    }

    func completeScheduledDeletionFlow() {
        let nextSaved = savedAccounts.first
        if let nextSaved {
            switchSavedAccount(userId: nextSaved.userId)
            deleteStep = .reason
            settingsRoute = nil
            step = .authenticated
        } else {
            session = nil
            settingsRoute = nil
            deleteStep = .reason
            step = .phoneEntry
        }
    }

    func loadSupportTickets() {
        supportTickets = KeychainVault.shared.loadCachedSupportTickets()
        Task {
            if let fresh = try? await TelefamNetworkClient.shared.fetchSupportTickets(platform: platformName) {
                supportTickets = fresh
            }
        }
    }

    func submitSupportTicket(kind: String, category: String, subject: String, details: String) {
        guard !isSubmittingTicket else { return }
        isSubmittingTicket = true
        ticketErrorMessage = nil
        ticketSubmitted = false
        Task {
            defer { isSubmittingTicket = false }
            do {
                supportTickets = try await TelefamNetworkClient.shared.submitSupportTicketOfflineFirst(
                    kind: kind,
                    category: category,
                    subject: subject,
                    details: details,
                    platform: platformName
                )
                pendingSyncCount = KeychainVault.shared.loadPendingSyncQueue().count
                ticketSubmitted = true
            } catch TelefamApiError.sessionRevoked {
                settingsRoute = nil
                session = nil
                step = .phoneEntry
            } catch TelefamApiError.message(let msg) {
                ticketErrorMessage = msg
            } catch {
                ticketErrorMessage = "Error has occurred, try again"
            }
        }
    }

    func updatePrivacySettings(showFollowers: Bool, showFollowing: Bool, showSubscribers: Bool) {
        guard !isSavingPrivacy else { return }
        isSavingPrivacy = true
        Task {
            defer { isSavingPrivacy = false }
            do {
                let updated = try await TelefamNetworkClient.shared.updatePrivacySettings(
                    showFollowers: showFollowers,
                    showFollowing: showFollowing,
                    showSubscribers: showSubscribers,
                    platform: platformName
                )
                session = updated
                isNetworkUnreachable = false
            } catch TelefamApiError.networkUnreachable {
                isNetworkUnreachable = true
            } catch {
                // Ignore
            }
        }
    }

    func loadPickedPhotoForCrop(_ item: PhotosPickerItem, isAvatar: Bool) async {
        profileErrorMessage = nil
        guard let data = try? await item.loadTransferable(type: Data.self) else {
            profileErrorMessage = "Unsupported media"
            return
        }
        let ext = item.supportedContentTypes.first?.preferredFilenameExtension ?? "jpg"
        switch TelefamMediaProcessor.validateAndDecodePick(data: data, declaredExtension: ext) {
        case .ready(let image):
            pendingCropIsAvatar = isAvatar
            pendingCropImage = image
        case .rejected(let code):
            profileErrorMessage = code == "FILE_TOO_LARGE" ? "Max 10 MB per photo" : "Unsupported media"
        }
    }

    func confirmCroppedUpload(normalizedRect: CGRect) {
        guard let image = pendingCropImage else { return }
        let isAvatar = pendingCropIsAvatar
        pendingCropImage = nil
        profileErrorMessage = nil

        guard let prepared = TelefamMediaProcessor.cropStripExifAndSave(
            source: image,
            normalizedCropRect: normalizedRect,
            isAvatar: isAvatar,
            outputDir: KeychainVault.shared.privateMediaDir()
        ) else {
            profileErrorMessage = "Unsupported media"
            return
        }

        Task {
            do {
                let updated: CachedAppleSession
                if isAvatar {
                    updated = try await TelefamNetworkClient.shared.uploadAvatarOfflineFirst(
                        fileUrl: prepared.fileUrl,
                        fingerprintSha256: prepared.fingerprintSha256,
                        platform: platformName
                    )
                } else {
                    updated = try await TelefamNetworkClient.shared.addCoverOfflineFirst(
                        fileUrl: prepared.fileUrl,
                        fingerprintSha256: prepared.fingerprintSha256,
                        platform: platformName
                    )
                }
                session = updated
                isNetworkUnreachable = false
            } catch TelefamApiError.sessionRevoked {
                session = nil
                step = .phoneEntry
            } catch TelefamApiError.networkUnreachable {
                isNetworkUnreachable = true
                session = KeychainVault.shared.loadSession()
            } catch TelefamApiError.message(let msg) {
                profileErrorMessage = msg
                session = KeychainVault.shared.loadSession()
            } catch {
                profileErrorMessage = "Error has occurred, try again"
            }
        }
    }

    func deleteCoverImage(_ coverId: String) async {
        profileErrorMessage = nil
        do {
            let updated = try await TelefamNetworkClient.shared.removeCoverOfflineFirst(coverId: coverId, platform: platformName)
            session = updated
        } catch TelefamApiError.sessionRevoked {
            session = nil
            step = .phoneEntry
        } catch {
            profileErrorMessage = "Error has occurred, try again"
        }
    }

    func saveEditedProfile(
        displayName: String,
        username: String,
        countryIso: String,
        gender: String,
        dateOfBirth: String,
        bio: String
    ) async {
        profileErrorMessage = nil
        let year = Calendar.current.component(.year, from: Date())
        let validation = TelefamCoreBridge.validateProfile(
            withDisplayName: displayName,
            username: username,
            countryIso: countryIso,
            gender: gender,
            dateOfBirth: dateOfBirth,
            bio: bio,
            currentYear: year
        )
        guard validation.valid else {
            profileErrorMessage = TelefamCoreBridge.sanitizeError(
                withIsRelease: false,
                isUnreachable: false,
                httpStatus: 400,
                rawMessage: validation.errorCode
            )
            return
        }

        isSavingProfile = true
        defer { isSavingProfile = false }
        do {
            let updated = try await TelefamNetworkClient.shared.updateProfileOfflineFirst(
                displayName: validation.displayName,
                username: validation.username,
                countryIso: validation.countryIso,
                gender: validation.gender,
                dateOfBirth: validation.dateOfBirth,
                bio: validation.bio,
                platform: platformName
            )
            session = updated
            cachedIdentity = !updated.phone.isEmpty ? updated.phone : (!updated.email.isEmpty ? updated.email : updated.displayName)
            showEditProfile = false
        } catch TelefamApiError.sessionRevoked {
            showEditProfile = false
            session = nil
            step = .phoneEntry
        } catch TelefamApiError.message(let msg) {
            profileErrorMessage = msg
        } catch {
            profileErrorMessage = "Error has occurred, try again"
        }
    }

    func sendProfilePhoneOtp(countryIso: String, rawPhone: String) async {
        profileErrorMessage = nil
        let validation = TelefamCoreBridge.validatePhone(withIso: countryIso, rawInput: rawPhone)
        guard validation.valid else {
            profileErrorMessage = "Enter a valid phone number"
            return
        }
        isProfileOtpSending = true
        defer { isProfileOtpSending = false }
        do {
            _ = try await TelefamNetworkClient.shared.sendOtp(phoneE164: validation.e164, platform: platformName)
            profileOtpSentE164 = validation.e164
            profileOtpSentPhone = validation.formatted
        } catch TelefamApiError.rateLimited(_, _) {
            profileOtpSentE164 = validation.e164
            profileOtpSentPhone = validation.formatted
        } catch TelefamApiError.networkUnreachable {
            isNetworkUnreachable = true
        } catch TelefamApiError.message(let msg) {
            profileErrorMessage = msg
        } catch {
            profileErrorMessage = "Error has occurred, try again"
        }
    }

    func verifyProfilePhoneOtp(_ otp: String) async {
        profileErrorMessage = nil
        guard TelefamCoreBridge.validateOtp(otp), !profileOtpSentE164.isEmpty else {
            profileErrorMessage = "Enter 6-digit code"
            return
        }
        isProfileOtpVerifying = true
        defer { isProfileOtpVerifying = false }
        do {
            let updated = try await TelefamNetworkClient.shared.verifyAndLinkPhone(
                phoneE164: profileOtpSentE164,
                formattedPhone: profileOtpSentPhone,
                otp: otp,
                platform: platformName
            )
            session = updated
            profileOtpSentE164 = ""
            profileOtpSentPhone = ""
        } catch TelefamApiError.networkUnreachable {
            isNetworkUnreachable = true
        } catch TelefamApiError.message(let msg) {
            profileErrorMessage = msg
        } catch {
            profileErrorMessage = "Error has occurred, try again"
        }
    }

    func prepareAppleSignInRequest(_ request: ASAuthorizationAppleIDRequest) {
        var bytes = [UInt8](repeating: 0, count: 32)
        _ = SecRandomCopyBytes(kSecRandomDefault, bytes.count, &bytes)
        let rawNonce = Data(bytes).base64EncodedString()
            .replacingOccurrences(of: "+", with: "-")
            .replacingOccurrences(of: "/", with: "_")
            .replacingOccurrences(of: "=", with: "")
        currentAppleNonce = rawNonce
        request.requestedScopes = [.fullName, .email]
        request.nonce = TelefamCoreBridge.sha256Hex(rawNonce)
    }

    func handleAppleSignInCompletion(_ result: Result<ASAuthorization, Error>) {
        switch result {
        case .success(let auth):
            guard let cred = auth.credential as? ASAuthorizationAppleIDCredential,
                  let tokenData = cred.identityToken,
                  let idToken = String(data: tokenData, encoding: .utf8) else {
                errorMessage = "Error has occurred, try again"
                return
            }
            Task {
                isLoading = true
                isNetworkUnreachable = false
                errorMessage = nil
                do {
                    let (cached, recovered) = try await TelefamNetworkClient.shared.verifyAppleToken(
                        idToken: idToken,
                        nonce: currentAppleNonce,
                        platform: platformName
                    )
                    session = cached
                    userRole = cached.role
                    cachedIdentity = !cached.email.isEmpty ? cached.email : cached.displayName
                    isAddingAccountFlow = false
                    previousUserIdBeforeAddAccount = nil
                    savedAccounts = KeychainVault.shared.listSavedAccounts()
                    pendingSyncCount = KeychainVault.shared.loadPendingSyncQueue().count
                    accountRecoveredBanner = recovered
                    selectedTab = .home
                    topAction = .none
                    step = .authenticated
                    if let queued = pendingDeepLinkHandle, !queued.isEmpty {
                        pendingDeepLinkHandle = nil
                        openPublicProfile(lookup: queued)
                    }
                } catch TelefamApiError.networkUnreachable {
                    isNetworkUnreachable = true
                } catch TelefamApiError.message(let msg) {
                    errorMessage = msg
                } catch {
                    errorMessage = "Error has occurred, try again"
                }
                isLoading = false
            }
        case .failure:
            break
        }
    }

    func submitPhone() {
        guard let country = selectedCountry else { return }
        let validation = TelefamCoreBridge.validatePhone(withIso: country.iso2, rawInput: phoneInput)
        guard validation.valid else {
            errorMessage = "Error has occurred, try again"
            return
        }
        e164Phone = validation.e164
        formattedPhone = validation.formatted

        Task {
            isLoading = true
            isNetworkUnreachable = false
            errorMessage = nil
            do {
                let (resendSec, hourly) = try await TelefamNetworkClient.shared.sendOtp(phoneE164: e164Phone, platform: platformName)
                let now = Int64(Date().timeIntervalSince1970)
                resendAtEpoch = now + resendSec
                hourlyLockUntilEpoch = hourly ? now + resendSec : 0
                otpCode = ""
                step = .otpVerification
                startCountdown()
            } catch TelefamApiError.rateLimited(let hourly, let retryAfter) {
                let now = Int64(Date().timeIntervalSince1970)
                resendAtEpoch = now + retryAfter
                hourlyLockUntilEpoch = hourly ? now + retryAfter : 0
                step = .otpVerification
                startCountdown()
            } catch TelefamApiError.networkUnreachable {
                isNetworkUnreachable = true
            } catch TelefamApiError.message(let msg) {
                errorMessage = msg
            } catch {
                errorMessage = "Error has occurred, try again"
            }
            isLoading = false
        }
    }

    func verifyOtp() {
        guard TelefamCoreBridge.validateOtp(otpCode) else {
            errorMessage = "Error has occurred, try again"
            return
        }
        Task {
            isLoading = true
            isNetworkUnreachable = false
            errorMessage = nil
            do {
                let (cached, recovered) = try await TelefamNetworkClient.shared.verifyOtp(
                    phoneE164: e164Phone,
                    formattedPhone: formattedPhone,
                    otp: otpCode,
                    platform: platformName
                )
                session = cached
                userRole = cached.role
                cachedIdentity = cached.phone
                isAddingAccountFlow = false
                previousUserIdBeforeAddAccount = nil
                savedAccounts = KeychainVault.shared.listSavedAccounts()
                pendingSyncCount = KeychainVault.shared.loadPendingSyncQueue().count
                accountRecoveredBanner = recovered
                selectedTab = .home
                topAction = .none
                timerTask?.cancel()
                step = .authenticated
                if let queued = pendingDeepLinkHandle, !queued.isEmpty {
                    pendingDeepLinkHandle = nil
                    openPublicProfile(lookup: queued)
                }
            } catch TelefamApiError.networkUnreachable {
                isNetworkUnreachable = true
            } catch TelefamApiError.message(let msg) {
                errorMessage = msg
            } catch {
                errorMessage = "Error has occurred, try again"
            }
            isLoading = false
        }
    }

    func signOut() {
        Task {
            await TelefamNetworkClient.shared.logout(platform: platformName)
            savedAccounts = KeychainVault.shared.listSavedAccounts()
            otpCode = ""
            showSettingsModal = false
            showEditProfile = false
            showCoverManager = false
            pendingCropImage = nil
            communityMembers = []
            communityQuery = ""
            communityErrorMessage = nil
            publicProfileStack = []
            activePublicProfile = nil
            publicProfileErrorMessage = nil
            connectionsModalKind = nil
            connectionsUsers = []
            blockedUsers = []
            supportTickets = []
            settingsRoute = nil
            selectedTab = .home
            topAction = .none
            if let next = savedAccounts.first, let switched = KeychainVault.shared.switchActiveAccount(userId: next.userId) {
                session = switched
                userRole = switched.role
                cachedIdentity = !switched.phone.isEmpty ? switched.phone : (!switched.email.isEmpty ? switched.email : switched.displayName)
                savedAccounts = KeychainVault.shared.listSavedAccounts()
                step = .authenticated
            } else {
                session = nil
                cachedIdentity = ""
                step = .phoneEntry
            }
        }
    }

    private func startCountdown() {
        timerTask?.cancel()
        timerTask = Task {
            while !Task.isCancelled {
                let now = Int64(Date().timeIntervalSince1970)
                let snap = TelefamCoreBridge.evaluateCooldown(
                    atEpoch: now,
                    resendAvailableAt: resendAtEpoch,
                    hourlyLockUntil: hourlyLockUntilEpoch,
                    attempts: 1
                )
                inHourlyCooldown = snap.inHourlyCooldown
                remainingSeconds = snap.remainingSeconds
                cooldownFormatted = snap.formatted
                if snap.remainingSeconds <= 0 { break }
                try? await Task.sleep(nanoseconds: 1_000_000_000)
            }
        }
    }

    // MARK: - Create Post & Media Publishing

    private func privatePostMediaDir() -> URL {
        let base = FileManager.default.urls(for: .applicationSupportDirectory, in: .userDomainMask).first
            ?? FileManager.default.temporaryDirectory
        return base.appendingPathComponent("telefam_post_media", isDirectory: true)
    }

    func setPostScreenMode(_ mode: ApplePostScreenMode) {
        postComposer.screenMode = mode
        postComposer.mediaErrorMessage = nil
    }

    func updatePostText(_ newText: String) {
        postComposer.text = newText
        if postComposer.backgroundId != "none" && TelefamCoreBridge.shouldAutoRemoveBackground(postComposer.backgroundId, text: newText) {
            postComposer.backgroundId = "none"
        }
    }

    func updatePostDescription(_ newDesc: String) {
        postComposer.description = String(newDesc.prefix(2200))
    }

    func updatePostHashtagInput(_ raw: String) {
        if raw.contains(" ") || raw.contains(",") || raw.contains("\n") {
            let candidate = raw.replacingOccurrences(of: "#", with: "")
                .trimmingCharacters(in: .whitespacesAndNewlines)
                .lowercased()
                .filter { $0.isLetter || $0.isNumber || $0 == "_" }
            if candidate.count >= 2 && postComposer.hashtags.count < 15 && !postComposer.hashtags.contains(candidate) {
                postComposer.hashtags.append(String(candidate.prefix(32)))
            }
            postComposer.hashtagInput = ""
        } else {
            postComposer.hashtagInput = String(raw.prefix(34))
        }
    }

    func commitPendingHashtag() {
        let candidate = postComposer.hashtagInput.replacingOccurrences(of: "#", with: "")
            .trimmingCharacters(in: .whitespacesAndNewlines)
            .lowercased()
            .filter { $0.isLetter || $0.isNumber || $0 == "_" }
        if candidate.count >= 2 && postComposer.hashtags.count < 15 && !postComposer.hashtags.contains(candidate) {
            postComposer.hashtags.append(String(candidate.prefix(32)))
        }
        postComposer.hashtagInput = ""
    }

    func removePostHashtag(_ tag: String) {
        postComposer.hashtags.removeAll { $0 == tag }
    }

    func selectPostAudience(_ audience: ApplePostAudience) {
        postComposer.audience = audience
    }

    func togglePostBold() {
        postComposer.isBold.toggle()
    }

    func togglePostItalic() {
        postComposer.isItalic.toggle()
    }

    func togglePostUnderline() {
        postComposer.isUnderline.toggle()
    }

    func cyclePostFontSize() {
        let sizes = [16, 20, 24, 28, 32]
        let next = sizes.first(where: { $0 > postComposer.fontSizeSp }) ?? sizes[0]
        postComposer.fontSizeSp = next
    }

    func setPostFontSize(_ sp: Int) {
        postComposer.fontSizeSp = max(13, min(34, sp))
    }

    func selectPostFont(_ fontId: String) {
        postComposer.fontId = TelefamCoreBridge.normalizePostFontId(fontId)
    }

    func selectPostTextColor(_ hex: String) {
        postComposer.textColorHex = hex
    }

    func selectPostBackground(_ backgroundId: String) {
        let normalized = TelefamCoreBridge.normalizePostBackgroundId(backgroundId)
        if normalized != "none" && TelefamCoreBridge.shouldAutoRemoveBackground(normalized, text: postComposer.text) {
            postComposer.backgroundId = "none"
        } else {
            postComposer.backgroundId = normalized
        }
    }

    func handlePostPhotosPicked(_ items: [PhotosPickerItem]) {
        guard !items.isEmpty else { return }
        let remainingSlots = max(0, ApplePostComposerCatalog.maxPostPhotos - postComposer.photos.count)
        let batch = Array(items.prefix(remainingSlots))
        guard !batch.isEmpty else { return }

        postComposer.isPreparingMedia = true
        postComposer.mediaErrorMessage = nil

        Task {
            let outDir = privatePostMediaDir()
            var preparedList: [AppleSelectedPostPhoto] = []
            for item in batch {
                if let data = try? await item.loadTransferable(type: Data.self) {
                    let ext = item.supportedContentTypes.first?.preferredFilenameExtension ?? "jpg"
                    if let prep = TelefamMediaProcessor.preparePostPhoto(data: data, declaredExtension: ext, outputDir: outDir) {
                        preparedList.append(AppleSelectedPostPhoto(prepared: prep))
                    }
                }
            }
            postComposer.isPreparingMedia = false
            if preparedList.isEmpty {
                postComposer.mediaErrorMessage = TelefamCoreBridge.sanitizeError(withIsRelease: false, isUnreachable: false, httpStatus: 422, rawMessage: "Unsupported photo format or exceeds 10 MB")
                return
            }
            let combined = Array((postComposer.photos + preparedList).prefix(ApplePostComposerCatalog.maxPostPhotos))
            postComposer.photos = combined
            postComposer.video = nil
            postComposer.backgroundId = "none"
            postComposer.screenMode = .mediaReview
        }
    }

    func selectPostPhotoIndex(_ idx: Int) {
        guard !postComposer.photos.isEmpty else { return }
        postComposer.activePhotoIndex = max(0, min(idx, postComposer.photos.count - 1))
    }

    func updatePostPhotoCaption(at idx: Int, caption: String) {
        guard idx >= 0, idx < postComposer.photos.count else { return }
        postComposer.photos[idx].caption = String(caption.prefix(300))
    }

    func removePostPhoto(at idx: Int) {
        guard idx >= 0, idx < postComposer.photos.count else { return }
        postComposer.photos.remove(at: idx)
        if postComposer.photos.isEmpty {
            postComposer.activePhotoIndex = 0
            if postComposer.video == nil {
                postComposer.screenMode = .composer
            }
        } else {
            postComposer.activePhotoIndex = min(postComposer.activePhotoIndex, postComposer.photos.count - 1)
        }
    }

    func handlePostVideoPicked(_ item: PhotosPickerItem) {
        postComposer.isPreparingMedia = true
        postComposer.mediaErrorMessage = nil

        Task {
            guard let picked = try? await item.loadTransferable(type: ApplePickedMovieFile.self),
                  let inspected = await TelefamMediaProcessor.inspectPostVideo(fileUrl: picked.url) else {
                postComposer.isPreparingMedia = false
                postComposer.mediaErrorMessage = "Video must be valid and under 200 MB"
                return
            }
            postComposer.isPreparingMedia = false
            postComposer.photos = []
            postComposer.backgroundId = "none"
            postComposer.video = AppleSelectedPostVideo(
                inspected: inspected,
                trimStartMs: 0,
                trimEndMs: inspected.durationMs,
                suggestedThumbnails: inspected.suggestedThumbnails
            )
            postComposer.screenMode = .mediaReview
        }
    }

    func updateVideoTrim(startMs: Int64, endMs: Int64) {
        guard var vid = postComposer.video else { return }
        let safeStart = max(0, min(startMs, vid.inspected.durationMs - 500))
        let safeEnd = max(safeStart + 500, min(endMs, vid.inspected.durationMs))
        vid.trimStartMs = safeStart
        vid.trimEndMs = safeEnd
        postComposer.video = vid
    }

    func refreshVideoThumbnails() {
        guard let vid = postComposer.video else { return }
        videoThumbTask?.cancel()
        videoThumbTask = Task {
            let thumbs = await TelefamMediaProcessor.extractVideoThumbnails(
                fileUrl: vid.inspected.fileUrl,
                startMs: vid.trimStartMs,
                endMs: vid.trimEndMs,
                count: 5
            )
            if !thumbs.isEmpty, var cur = postComposer.video {
                cur.suggestedThumbnails = thumbs
                cur.selectedThumbIndex = min(cur.selectedThumbIndex, thumbs.count - 1)
                postComposer.video = cur
            }
        }
    }

    func selectVideoSuggestedThumbnail(_ index: Int) {
        guard var vid = postComposer.video else { return }
        vid.selectedThumbIndex = max(0, min(index, max(0, vid.suggestedThumbnails.count - 1)))
        vid.customThumbPrepared = nil
        postComposer.video = vid
    }

    func handleCustomVideoThumbnailPicked(_ item: PhotosPickerItem) {
        Task {
            guard let data = try? await item.loadTransferable(type: Data.self) else { return }
            let ext = item.supportedContentTypes.first?.preferredFilenameExtension ?? "jpg"
            guard let prep = TelefamMediaProcessor.preparePostPhoto(data: data, declaredExtension: ext, outputDir: privatePostMediaDir()),
                  var vid = postComposer.video else {
                postComposer.mediaErrorMessage = "Invalid cover image"
                return
            }
            vid.customThumbPrepared = prep
            postComposer.video = vid
        }
    }

    func attachVideoSubtitle(url: URL) {
        guard let res = TelefamMediaProcessor.prepareSubtitleFile(from: url, outputDir: privatePostMediaDir()),
              var vid = postComposer.video else {
            postComposer.mediaErrorMessage = "Unsupported subtitle file"
            return
        }
        vid.subtitleFileUrl = res.fileUrl
        vid.subtitleExt = res.ext
        postComposer.video = vid
    }

    func removePostVideo() {
        postComposer.video = nil
        if postComposer.photos.isEmpty {
            postComposer.screenMode = .composer
        }
    }

    func cancelPostComposerAndReturnHome() {
        postPublishTask?.cancel()
        postComposer = ApplePostComposerState()
        selectedTab = .home
    }

    func publishPost() {
        commitPendingHashtag()
        let snap = postComposer
        let hashtagCsv = snap.hashtags.joined(separator: ",")
        let validation = TelefamCoreBridge.validatePost(
            withText: snap.text,
            description: snap.description,
            hashtags: hashtagCsv,
            audience: snap.audience.rawValue,
            fontId: snap.fontId,
            fontSizeSp: snap.fontSizeSp,
            backgroundId: snap.backgroundId,
            photoCount: snap.photos.count,
            hasVideo: snap.video != nil,
            trimStartMs: snap.video?.trimStartMs ?? 0,
            trimEndMs: snap.video?.trimEndMs ?? 0
        )

        guard (validation["valid"] as? Bool) == true else {
            postComposer.mediaErrorMessage = "Please add text or media before posting"
            return
        }

        let cleanText = (validation["sanitizedText"] as? String) ?? snap.text
        let cleanDesc = (validation["sanitizedDescription"] as? String) ?? snap.description
        let cleanTags = (validation["hashtags"] as? [String]) ?? snap.hashtags
        let cleanAudience = (validation["audience"] as? String) ?? snap.audience.rawValue
        let cleanFontId = (validation["fontId"] as? String) ?? snap.fontId
        let cleanFontSize = (validation["fontSizeSp"] as? NSNumber)?.intValue ?? snap.fontSizeSp
        let cleanBgId = (validation["backgroundId"] as? String) ?? snap.backgroundId

        postPublishTask?.cancel()
        postPublishTask = Task {
            postComposer.screenMode = .progress
            postComposer.publishStep = .uploading
            postComposer.uploadProgressPct = 0
            postComposer.serverProgressPct = 0
            postComposer.publishErrorMessage = nil
            postComposer.isNetworkUnreachable = false

            var attachments: [ApplePostAttachmentPayload] = []
            let totalPhotoBytes = postComposer.photos.reduce(Int64(0)) { $0 + Int64($1.prepared.byteSize) }
            let vidBytes = postComposer.video?.inspected.byteSize ?? 0
            let thumbBytes = Int64(postComposer.video?.customThumbPrepared?.byteSize ?? 0)
            let safeTotal = max(Int64(1), totalPhotoBytes + vidBytes + thumbBytes)
            var completedBytes: Int64 = 0

            do {
                for idx in postComposer.photos.indices {
                    let photo = postComposer.photos[idx]
                    let fLen = Int64(photo.prepared.byteSize)
                    var assetId = photo.uploadedAssetId ?? ""
                    if assetId.isEmpty {
                        let baseCompleted = completedBytes
                        let up = try await TelefamNetworkClient.shared.uploadPostMedia(
                            fileUrl: photo.prepared.fileUrl,
                            mediaKind: "image",
                            declaredExt: "jpg",
                            mimeType: "image/jpeg",
                            idempotencyKey: photo.idempotencyKey,
                            platform: platformName
                        ) { ratio in
                            let overall = Int(((baseCompleted + Int64(Double(fLen) * ratio)) * 100) / safeTotal)
                            DispatchQueue.main.async {
                                self.postComposer.uploadProgressPct = min(99, max(0, overall))
                            }
                        }
                        assetId = up.assetId
                        postComposer.photos[idx].uploadedAssetId = assetId
                    }
                    completedBytes += fLen
                    attachments.append(ApplePostAttachmentPayload(assetId: assetId, thumbnailAssetId: "", selectedThumbIndex: 0, caption: photo.caption))
                }

                if var vid = postComposer.video {
                    var customThumbAssetId = ""
                    if let cThumb = vid.customThumbPrepared {
                        let baseCompleted = completedBytes
                        let tLen = Int64(cThumb.byteSize)
                        let upThumb = try await TelefamNetworkClient.shared.uploadPostMedia(
                            fileUrl: cThumb.fileUrl,
                            mediaKind: "image",
                            declaredExt: "jpg",
                            mimeType: "image/jpeg",
                            idempotencyKey: "\(vid.idempotencyKey)_thumb",
                            platform: platformName
                        ) { ratio in
                            let overall = Int(((baseCompleted + Int64(Double(tLen) * ratio)) * 100) / safeTotal)
                            DispatchQueue.main.async {
                                self.postComposer.uploadProgressPct = min(99, max(0, overall))
                            }
                        }
                        customThumbAssetId = upThumb.assetId
                        completedBytes += tLen
                    }

                    var vidAssetId = vid.uploadedAssetId ?? ""
                    if vidAssetId.isEmpty {
                        let baseCompleted = completedBytes
                        let upVid = try await TelefamNetworkClient.shared.uploadPostMedia(
                            fileUrl: vid.inspected.fileUrl,
                            mediaKind: "video",
                            declaredExt: vid.inspected.canonicalExt,
                            mimeType: vid.inspected.mimeType,
                            idempotencyKey: vid.idempotencyKey,
                            trimStartMs: vid.trimStartMs,
                            trimEndMs: vid.trimEndMs,
                            platform: platformName
                        ) { ratio in
                            let overall = Int(((baseCompleted + Int64(Double(vid.inspected.byteSize) * ratio)) * 100) / safeTotal)
                            DispatchQueue.main.async {
                                self.postComposer.uploadProgressPct = min(99, max(0, overall))
                            }
                        }
                        vidAssetId = upVid.assetId
                        vid.uploadedAssetId = vidAssetId
                        postComposer.video = vid
                    }
                    completedBytes += vid.inspected.byteSize

                    if let subUrl = vid.subtitleFileUrl, let subExt = vid.subtitleExt {
                        let subMime = subExt == "vtt" ? "text/vtt" : "application/x-subrip"
                        _ = try? await TelefamNetworkClient.shared.uploadPostMedia(
                            fileUrl: subUrl,
                            mediaKind: "subtitle",
                            declaredExt: subExt,
                            mimeType: subMime,
                            idempotencyKey: "\(vid.idempotencyKey)_sub",
                            platform: platformName
                        ) { _ in }
                    }

                    attachments.append(
                        ApplePostAttachmentPayload(
                            assetId: vidAssetId,
                            thumbnailAssetId: customThumbAssetId,
                            selectedThumbIndex: vid.selectedThumbIndex,
                            caption: ""
                        )
                    )
                }

                postComposer.uploadProgressPct = 100
                postComposer.publishStep = .processing

                let created = try await TelefamNetworkClient.shared.createPost(
                    text: cleanText,
                    description: cleanDesc,
                    hashtags: cleanTags,
                    audience: cleanAudience,
                    fontId: cleanFontId,
                    fontSizeSp: cleanFontSize,
                    textColorHex: postComposer.textColorHex,
                    isBold: postComposer.isBold,
                    isItalic: postComposer.isItalic,
                    isUnderline: postComposer.isUnderline,
                    backgroundId: cleanBgId,
                    trimStartMs: postComposer.video?.trimStartMs ?? 0,
                    trimEndMs: postComposer.video?.trimEndMs ?? 0,
                    attachments: attachments,
                    platform: platformName
                )
                postComposer.activePostId = created.postId
                if created.stage == "posted" {
                    postComposer.serverProgressPct = 100
                    postComposer.publishStep = .posted
                    return
                }

                postComposer.serverProgressPct = max(10, min(95, created.progressPct))
                for _ in 0..<90 {
                    try? await Task.sleep(nanoseconds: 1_000_000_000)
                    if Task.isCancelled { return }
                    let status = try await TelefamNetworkClient.shared.getPostStatus(postId: created.postId, platform: platformName)
                    if status.stage == "posted" {
                        postComposer.serverProgressPct = 100
                        postComposer.publishStep = .posted
                        return
                    }
                    if status.stage == "failed" {
                        postComposer.publishStep = .failed
                        postComposer.publishErrorMessage = "Error has occurred, try again"
                        return
                    }
                    postComposer.serverProgressPct = max(15, min(95, status.progressPct))
                }

                postComposer.publishStep = .failed
                postComposer.publishErrorMessage = "Error has occurred, try again"
            } catch TelefamApiError.sessionRevoked {
                session = nil
                postComposer = ApplePostComposerState()
                step = .phoneEntry
            } catch TelefamApiError.networkUnreachable {
                postComposer.publishStep = .failed
                postComposer.isNetworkUnreachable = true
            } catch TelefamApiError.message(let msg) {
                postComposer.publishStep = .failed
                postComposer.publishErrorMessage = msg
            } catch {
                postComposer.publishStep = .failed
                postComposer.publishErrorMessage = "Error has occurred, try again"
            }
        }
    }
}

@main
struct TelefamIOSApp: App {
    @StateObject private var viewModel = AppleAuthViewModel()

    init() {
        BGTaskScheduler.shared.register(forTaskWithIdentifier: TelefamNetworkClient.bgTaskIdentifier, using: nil) { task in
            guard let refreshTask = task as? BGAppRefreshTask else {
                task.setTaskCompleted(success: false)
                return
            }
            let syncTask = Task {
                let outcome = await TelefamNetworkClient.shared.processPendingSyncQueue(platform: "ios")
                refreshTask.setTaskCompleted(success: outcome == .completed)
            }
            refreshTask.expirationHandler = {
                syncTask.cancel()
            }
        }
    }

    var body: some Scene {
        WindowGroup {
            TelefamRootView(viewModel: viewModel)
                .onOpenURL { url in
                    viewModel.handleIncomingDeepLink(url)
                }
        }
    }
}

struct TelefamRootView: View {
    @ObservedObject var viewModel: AppleAuthViewModel
    @Environment(\.horizontalSizeClass) private var horizontalSizeClass
    @State private var showCountryPicker = false

    var body: some View {
        Group {
            if viewModel.step == .authenticated {
                TelefamHomeView(viewModel: viewModel)
            } else {
                TelefamBackdrop {
                    ScrollView {
                        VStack(spacing: 0) {
                            if viewModel.isAddingAccountFlow {
                                HStack {
                                    Button(action: viewModel.cancelAddAccountFlow) {
                                        Image(systemName: "chevron.left")
                                            .font(.system(size: 18, weight: .semibold))
                                            .foregroundColor(TelefamColors.textPrimary)
                                            .frame(width: 44, height: 44)
                                            .background(TelefamColors.cardBg.opacity(0.85))
                                            .clipShape(Circle())
                                    }
                                    Spacer()
                                }
                                .padding(.top, 8)
                            }
                            Group {
                            switch viewModel.step {
                            case .phoneEntry:
                                if horizontalSizeClass == .regular {
                                    HStack(spacing: 44) {
                                        VStack(spacing: 16) {
                                            TelefamBrandHeader(logoSize: 84)
                                            Text("Join our developer community\nand be part of something bigger!")
                                                .font(.system(size: 20, weight: .bold))
                                                .foregroundColor(TelefamColors.textPrimary)
                                                .multilineTextAlignment(.center)
                                        }
                                        .frame(maxWidth: .infinity)

                                        phoneEntryCard
                                            .frame(maxWidth: 440)
                                    }
                                    .frame(maxWidth: 960)
                                    .padding(.top, 56)
                                } else {
                                    VStack(spacing: 16) {
                                        TelefamBrandHeader(logoSize: 72)
                                        Text("Join our developer community\nand be part of something bigger!")
                                            .font(.system(size: 18, weight: .bold))
                                            .foregroundColor(TelefamColors.textPrimary)
                                            .multilineTextAlignment(.center)
                                        Capsule().fill(TelefamColors.crimsonBright).frame(width: 48, height: 3)
                                        phoneEntryCard
                                            .frame(maxWidth: 440)
                                    }
                                    .padding(.top, 18)
                                }
                            case .otpVerification:
                                otpCard
                                    .frame(maxWidth: 440)
                                    .padding(.top, 24)
                            case .authenticated:
                                EmptyView()
                            }
                        }
                        }
                        .padding(.horizontal, 20)
                        .padding(.bottom, 32)
                    }
                }
                .sheet(isPresented: $showCountryPicker) {
                    AppleCountryPickerSheet(
                        countries: viewModel.countries,
                        selectedIso: viewModel.selectedCountry?.iso2 ?? "KE"
                    ) { chosen in
                        viewModel.selectedCountry = chosen
                        showCountryPicker = false
                    }
                }
            }
        }
    }

    private var phoneEntryCard: some View {
        VStack(spacing: 16) {
            HStack(spacing: 12) {
                ZStack {
                    Circle()
                        .fill(LinearGradient(colors: [TelefamColors.crimsonBright, TelefamColors.crimsonDeep], startPoint: .topLeading, endPoint: .bottomTrailing))
                        .frame(width: 44, height: 44)
                    Image(systemName: "phone.fill")
                        .foregroundColor(.white)
                }
                VStack(alignment: .leading, spacing: 2) {
                    Text("Enter Your Phone Number")
                        .font(.system(size: 16, weight: .bold))
                        .foregroundColor(TelefamColors.textPrimary)
                    Text("We'll send a verification code to your number")
                        .font(.system(size: 12))
                        .foregroundColor(TelefamColors.textSecondary)
                }
                Spacer()
            }

            HStack(spacing: 10) {
                Button { showCountryPicker = true } label: {
                    HStack(spacing: 6) {
                        Text(viewModel.selectedCountry?.flag ?? "🇰🇪")
                        Text(viewModel.selectedCountry?.dialCode ?? "+254")
                            .font(.system(size: 15, weight: .semibold))
                            .foregroundColor(TelefamColors.textPrimary)
                        Image(systemName: "chevron.down")
                            .font(.system(size: 12, weight: .semibold))
                            .foregroundColor(TelefamColors.textSecondary)
                    }
                    .padding(.horizontal, 14)
                    .frame(height: 50)
                    .background(TelefamColors.inputBg)
                    .clipShape(Capsule())
                    .overlay(Capsule().stroke(TelefamColors.inputBorder, lineWidth: 1))
                }

                HStack(spacing: 10) {
                    Image(systemName: "person")
                        .foregroundColor(TelefamColors.textSecondary)
                    TextField("Phone number", text: $viewModel.phoneInput)
                        .keyboardType(.phonePad)
                        .foregroundColor(TelefamColors.textPrimary)
                }
                .padding(.horizontal, 14)
                .frame(height: 50)
                .background(TelefamColors.inputBg)
                .clipShape(Capsule())
                .overlay(Capsule().stroke(TelefamColors.inputBorder, lineWidth: 1))
            }

            statusAlertView

            GlossyRedPillButton(
                title: "Send OTP",
                isLoading: viewModel.isLoading,
                isDisabled: viewModel.phoneInput.isEmpty,
                action: viewModel.submitPhone
            ) {
                PaperPlaneShape().fill(.white).frame(width: 18, height: 18)
            }

            HStack {
                Rectangle().fill(TelefamColors.divider).frame(height: 1)
                Text("OR").font(.system(size: 12, weight: .semibold)).foregroundColor(TelefamColors.textPrimary)
                Rectangle().fill(TelefamColors.divider).frame(height: 1)
            }

            SignInWithAppleButton(.continue) { request in
                viewModel.prepareAppleSignInRequest(request)
            } onCompletion: { result in
                viewModel.handleAppleSignInCompletion(result)
            }
            .signInWithAppleButtonStyle(.black)
            .frame(height: 50)
            .clipShape(Capsule())
            .overlay(Capsule().stroke(TelefamColors.crimson, lineWidth: 1.4))
        }
        .padding(18)
        .background(TelefamColors.cardBg.opacity(0.95))
        .clipShape(RoundedRectangle(cornerRadius: 24, style: .continuous))
        .overlay(RoundedRectangle(cornerRadius: 24, style: .continuous).stroke(TelefamColors.cardBorder, lineWidth: 1))
    }

    private var otpCard: some View {
        VStack(spacing: 18) {
            TelefamBrandHeader(logoSize: 72)

            VStack(spacing: 4) {
                Text("We've sent a verification code to")
                    .font(.system(size: 15))
                    .foregroundColor(TelefamColors.textPrimary)
                Text(viewModel.formattedPhone)
                    .font(.system(size: 21, weight: .bold))
                    .foregroundColor(TelefamColors.crimsonBright)
            }

            ZStack {
                TextField("", text: $viewModel.otpCode)
                    .keyboardType(.numberPad)
                    .opacity(0.01)
                    .onChange(of: viewModel.otpCode) { newVal in
                        viewModel.otpCode = String(newVal.filter(\.isNumber).prefix(6))
                    }

                HStack(spacing: 8) {
                    ForEach(0..<6, id: \.self) { idx in
                        let filled = idx < viewModel.otpCode.count
                        ZStack {
                            RoundedRectangle(cornerRadius: 12, style: .continuous)
                                .fill(TelefamColors.inputBg)
                                .overlay(
                                    RoundedRectangle(cornerRadius: 12, style: .continuous)
                                        .stroke(idx == viewModel.otpCode.count ? TelefamColors.crimsonBright : TelefamColors.inputBorder, lineWidth: 1.2)
                                )
                                .frame(height: 54)
                            if filled {
                                Circle().fill(TelefamColors.textPrimary).frame(width: 9, height: 9)
                            }
                        }
                    }
                }
            }

            statusAlertView

            GlossyRedPillButton(
                title: "Verify OTP",
                isLoading: viewModel.isLoading,
                isDisabled: viewModel.otpCode.count != 6,
                action: viewModel.verifyOtp
            ) {
                Image(systemName: "checkmark").font(.system(size: 16, weight: .bold)).foregroundColor(.white)
            }

            if viewModel.remainingSeconds > 0 {
                HStack(spacing: 6) {
                    Text(viewModel.inHourlyCooldown ? "Try again in" : "Resend code in").foregroundColor(TelefamColors.textPrimary)
                    Text(viewModel.cooldownFormatted).foregroundColor(TelefamColors.crimsonBright).bold().monospacedDigit()
                }
                .font(.system(size: 14))
            } else {
                Button("Resend code", action: viewModel.submitPhone)
                    .foregroundColor(TelefamColors.crimsonBright)
                    .font(.system(size: 14, weight: .semibold))
            }

            Button {
                viewModel.step = .phoneEntry
                viewModel.otpCode = ""
            } label: {
                HStack(spacing: 8) {
                    Image(systemName: "arrow.triangle.2.circlepath")
                    Text("Change phone number")
                }
                .foregroundColor(TelefamColors.crimsonBright)
                .font(.system(size: 15, weight: .semibold))
            }

            HStack(spacing: 12) {
                Image(systemName: "checkmark.shield.fill")
                    .font(.system(size: 28))
                    .foregroundColor(TelefamColors.crimsonBright)
                Text("Your information is secure\nand never shared.")
                    .font(.system(size: 13))
                    .foregroundColor(TelefamColors.textPrimary)
            }
            .padding(.top, 12)
        }
    }

    @ViewBuilder
    private var statusAlertView: some View {
        if viewModel.isNetworkUnreachable {
            Label("No internet connection", systemImage: "wifi.slash")
                .font(.system(size: 13, weight: .medium))
                .foregroundColor(TelefamColors.textPrimary)
                .padding(10)
                .frame(maxWidth: .infinity)
                .background(TelefamColors.crimsonBright.opacity(0.16))
                .clipShape(RoundedRectangle(cornerRadius: 12))
        } else if let err = viewModel.errorMessage {
            Text(err)
                .font(.system(size: 13, weight: .medium))
                .foregroundColor(TelefamColors.textPrimary)
                .padding(10)
                .frame(maxWidth: .infinity)
                .background(TelefamColors.crimsonBright.opacity(0.16))
                .clipShape(RoundedRectangle(cornerRadius: 12))
        }
    }
}

struct AppleCountryPickerSheet: View {
    let countries: [TelefamCountryObj]
    let selectedIso: String
    let onSelect: (TelefamCountryObj) -> Void
    @State private var query = ""

    private var filtered: [TelefamCountryObj] {
        let q = query.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
        guard !q.isEmpty else { return countries }
        return countries.filter {
            $0.name.lowercased().contains(q) || $0.dialCode.contains(q) || $0.iso2.lowercased() == q
        }
    }

    var body: some View {
        NavigationStack {
            List(filtered, id: \.iso2) { item in
                Button { onSelect(item) } label: {
                    HStack {
                        Text(item.flag)
                        Text(item.name).foregroundColor(TelefamColors.textPrimary)
                        Spacer()
                        Text(item.dialCode).foregroundColor(item.iso2 == selectedIso ? TelefamColors.crimsonBright : TelefamColors.textSecondary)
                    }
                }
                .listRowBackground(TelefamColors.cardBg)
            }
            .scrollContentBackground(.hidden)
            .background(TelefamColors.black)
            .searchable(text: $query, prompt: "Search country or code")
        }
    }
}
