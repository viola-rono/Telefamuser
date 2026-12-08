import Foundation
import Security

#if canImport(UIKit)
import UIKit
#endif

#if canImport(CoreTelephony)
import CoreTelephony
#endif

struct CachedAppleCoverImage: Codable, Hashable, Identifiable {
    let id: String
    let remoteUrl: String
    let localPath: String
    let fingerprintSha256: String
    let sortOrder: Int
    let pendingUpload: Bool
}

struct AppleAccountSettingsPayload: Codable, Equatable {
    var privateAccount: Bool
    var privacyViewProfile: String
    var privacyMessageRequest: String
    var privacyCopyMessages: String
    var privacyDownloadMedia: String
    var privacyForwardMessages: String
    var privacyScreenshotChats: String
    var privacyFollowersScope: String
    var privacyFollowingScope: String
    var privacySubscribersScope: String
    var privacyOnlineIndicator: Bool
    var privacyTypingIndicator: Bool
    var privacyLastSeen: String
    var privacyReadReceipts: Bool
    var privacyDeliveryStatus: Bool
    var notifPush: Bool
    var notifEmail: Bool
    var notifSms: Bool
    var prefSuggestedContent: Bool
    var prefLanguage: String
    var prefVideoQuality: String

    enum CodingKeys: String, CodingKey {
        case privateAccount = "private_account"
        case privacyViewProfile = "privacy_view_profile"
        case privacyMessageRequest = "privacy_message_request"
        case privacyCopyMessages = "privacy_copy_messages"
        case privacyDownloadMedia = "privacy_download_media"
        case privacyForwardMessages = "privacy_forward_messages"
        case privacyScreenshotChats = "privacy_screenshot_chats"
        case privacyFollowersScope = "privacy_followers_scope"
        case privacyFollowingScope = "privacy_following_scope"
        case privacySubscribersScope = "privacy_subscribers_scope"
        case privacyOnlineIndicator = "privacy_online_indicator"
        case privacyTypingIndicator = "privacy_typing_indicator"
        case privacyLastSeen = "privacy_last_seen"
        case privacyReadReceipts = "privacy_read_receipts"
        case privacyDeliveryStatus = "privacy_delivery_status"
        case notifPush = "notif_push"
        case notifEmail = "notif_email"
        case notifSms = "notif_sms"
        case prefSuggestedContent = "pref_suggested_content"
        case prefLanguage = "pref_language"
        case prefVideoQuality = "pref_video_quality"
    }

    static let `default` = AppleAccountSettingsPayload(
        privateAccount: false,
        privacyViewProfile: "anyone",
        privacyMessageRequest: "anyone",
        privacyCopyMessages: "anyone",
        privacyDownloadMedia: "anyone",
        privacyForwardMessages: "anyone",
        privacyScreenshotChats: "anyone",
        privacyFollowersScope: "anyone",
        privacyFollowingScope: "anyone",
        privacySubscribersScope: "anyone",
        privacyOnlineIndicator: true,
        privacyTypingIndicator: true,
        privacyLastSeen: "anyone",
        privacyReadReceipts: true,
        privacyDeliveryStatus: true,
        notifPush: true,
        notifEmail: true,
        notifSms: false,
        prefSuggestedContent: true,
        prefLanguage: "en",
        prefVideoQuality: "auto"
    )
}

struct CachedAppleSession: Codable, Equatable {
    let accessToken: String
    let refreshToken: String
    let userId: String
    let role: String
    let authMethod: String
    let phone: String
    let email: String
    let displayName: String
    let username: String
    let bio: String
    let countryIso: String
    let gender: String
    let dateOfBirth: String
    let phoneVerified: Bool
    let avatarUrl: String
    let localAvatarPath: String
    let avatarFingerprint: String
    let followersCount: Int
    let followingCount: Int
    let subscribersCount: Int
    let privacyShowFollowers: Bool
    let privacyShowFollowing: Bool
    let privacyShowSubscribers: Bool
    let privateAccount: Bool
    let privacyViewProfile: String
    let privacyMessageRequest: String
    let privacyCopyMessages: String
    let privacyDownloadMedia: String
    let privacyForwardMessages: String
    let privacyScreenshotChats: String
    let privacyFollowersScope: String
    let privacyFollowingScope: String
    let privacySubscribersScope: String
    let privacyOnlineIndicator: Bool
    let privacyTypingIndicator: Bool
    let privacyLastSeen: String
    let privacyReadReceipts: Bool
    let privacyDeliveryStatus: Bool
    let notifPush: Bool
    let notifEmail: Bool
    let notifSms: Bool
    let prefSuggestedContent: Bool
    let prefLanguage: String
    let prefVideoQuality: String
    let coverImages: [CachedAppleCoverImage]
    let pendingAvatarUpload: Bool
    let accessExpiresAt: Int64

    init(
        accessToken: String,
        refreshToken: String,
        userId: String,
        role: String,
        authMethod: String = "phone",
        phone: String,
        email: String,
        displayName: String,
        username: String,
        bio: String,
        countryIso: String,
        gender: String,
        dateOfBirth: String,
        phoneVerified: Bool,
        avatarUrl: String,
        localAvatarPath: String,
        avatarFingerprint: String,
        followersCount: Int,
        followingCount: Int,
        subscribersCount: Int = 0,
        privacyShowFollowers: Bool = true,
        privacyShowFollowing: Bool = true,
        privacyShowSubscribers: Bool = true,
        privateAccount: Bool = false,
        privacyViewProfile: String = "anyone",
        privacyMessageRequest: String = "anyone",
        privacyCopyMessages: String = "anyone",
        privacyDownloadMedia: String = "anyone",
        privacyForwardMessages: String = "anyone",
        privacyScreenshotChats: String = "anyone",
        privacyFollowersScope: String = "anyone",
        privacyFollowingScope: String = "anyone",
        privacySubscribersScope: String = "anyone",
        privacyOnlineIndicator: Bool = true,
        privacyTypingIndicator: Bool = true,
        privacyLastSeen: String = "anyone",
        privacyReadReceipts: Bool = true,
        privacyDeliveryStatus: Bool = true,
        notifPush: Bool = true,
        notifEmail: Bool = true,
        notifSms: Bool = false,
        prefSuggestedContent: Bool = true,
        prefLanguage: String = "en",
        prefVideoQuality: String = "auto",
        coverImages: [CachedAppleCoverImage],
        pendingAvatarUpload: Bool,
        accessExpiresAt: Int64
    ) {
        self.accessToken = accessToken
        self.refreshToken = refreshToken
        self.userId = userId
        self.role = role
        self.authMethod = authMethod
        self.phone = phone
        self.email = email
        self.displayName = displayName
        self.username = username
        self.bio = bio
        self.countryIso = countryIso
        self.gender = gender
        self.dateOfBirth = dateOfBirth
        self.phoneVerified = phoneVerified
        self.avatarUrl = avatarUrl
        self.localAvatarPath = localAvatarPath
        self.avatarFingerprint = avatarFingerprint
        self.followersCount = followersCount
        self.followingCount = followingCount
        self.subscribersCount = subscribersCount
        self.privacyShowFollowers = privacyShowFollowers
        self.privacyShowFollowing = privacyShowFollowing
        self.privacyShowSubscribers = privacyShowSubscribers
        self.privateAccount = privateAccount
        self.privacyViewProfile = privacyViewProfile
        self.privacyMessageRequest = privacyMessageRequest
        self.privacyCopyMessages = privacyCopyMessages
        self.privacyDownloadMedia = privacyDownloadMedia
        self.privacyForwardMessages = privacyForwardMessages
        self.privacyScreenshotChats = privacyScreenshotChats
        self.privacyFollowersScope = privacyFollowersScope
        self.privacyFollowingScope = privacyFollowingScope
        self.privacySubscribersScope = privacySubscribersScope
        self.privacyOnlineIndicator = privacyOnlineIndicator
        self.privacyTypingIndicator = privacyTypingIndicator
        self.privacyLastSeen = privacyLastSeen
        self.privacyReadReceipts = privacyReadReceipts
        self.privacyDeliveryStatus = privacyDeliveryStatus
        self.notifPush = notifPush
        self.notifEmail = notifEmail
        self.notifSms = notifSms
        self.prefSuggestedContent = prefSuggestedContent
        self.prefLanguage = prefLanguage
        self.prefVideoQuality = prefVideoQuality
        self.coverImages = coverImages
        self.pendingAvatarUpload = pendingAvatarUpload
        self.accessExpiresAt = accessExpiresAt
    }

    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        accessToken = try c.decode(String.self, forKey: .accessToken)
        refreshToken = try c.decode(String.self, forKey: .refreshToken)
        userId = try c.decode(String.self, forKey: .userId)
        role = try c.decodeIfPresent(String.self, forKey: .role) ?? "member"
        let decodedEmail = try c.decodeIfPresent(String.self, forKey: .email) ?? ""
        authMethod = try c.decodeIfPresent(String.self, forKey: .authMethod) ?? (decodedEmail.isEmpty ? "phone" : "apple")
        phone = try c.decodeIfPresent(String.self, forKey: .phone) ?? ""
        email = decodedEmail
        displayName = try c.decodeIfPresent(String.self, forKey: .displayName) ?? "telefamuser"
        username = try c.decodeIfPresent(String.self, forKey: .username) ?? "telefamuser"
        bio = try c.decodeIfPresent(String.self, forKey: .bio) ?? ""
        countryIso = try c.decodeIfPresent(String.self, forKey: .countryIso) ?? "KE"
        gender = try c.decodeIfPresent(String.self, forKey: .gender) ?? "prefer_not_to_say"
        dateOfBirth = try c.decodeIfPresent(String.self, forKey: .dateOfBirth) ?? ""
        phoneVerified = try c.decodeIfPresent(Bool.self, forKey: .phoneVerified) ?? false
        avatarUrl = try c.decodeIfPresent(String.self, forKey: .avatarUrl) ?? ""
        localAvatarPath = try c.decodeIfPresent(String.self, forKey: .localAvatarPath) ?? ""
        avatarFingerprint = try c.decodeIfPresent(String.self, forKey: .avatarFingerprint) ?? ""
        followersCount = try c.decodeIfPresent(Int.self, forKey: .followersCount) ?? 0
        followingCount = try c.decodeIfPresent(Int.self, forKey: .followingCount) ?? 0
        subscribersCount = try c.decodeIfPresent(Int.self, forKey: .subscribersCount) ?? 0
        privacyShowFollowers = try c.decodeIfPresent(Bool.self, forKey: .privacyShowFollowers) ?? true
        privacyShowFollowing = try c.decodeIfPresent(Bool.self, forKey: .privacyShowFollowing) ?? true
        privacyShowSubscribers = try c.decodeIfPresent(Bool.self, forKey: .privacyShowSubscribers) ?? true
        privateAccount = try c.decodeIfPresent(Bool.self, forKey: .privateAccount) ?? false
        privacyViewProfile = try c.decodeIfPresent(String.self, forKey: .privacyViewProfile) ?? "anyone"
        privacyMessageRequest = try c.decodeIfPresent(String.self, forKey: .privacyMessageRequest) ?? "anyone"
        privacyCopyMessages = try c.decodeIfPresent(String.self, forKey: .privacyCopyMessages) ?? "anyone"
        privacyDownloadMedia = try c.decodeIfPresent(String.self, forKey: .privacyDownloadMedia) ?? "anyone"
        privacyForwardMessages = try c.decodeIfPresent(String.self, forKey: .privacyForwardMessages) ?? "anyone"
        privacyScreenshotChats = try c.decodeIfPresent(String.self, forKey: .privacyScreenshotChats) ?? "anyone"
        privacyFollowersScope = try c.decodeIfPresent(String.self, forKey: .privacyFollowersScope) ?? (privacyShowFollowers ? "anyone" : "nobody")
        privacyFollowingScope = try c.decodeIfPresent(String.self, forKey: .privacyFollowingScope) ?? (privacyShowFollowing ? "anyone" : "nobody")
        privacySubscribersScope = try c.decodeIfPresent(String.self, forKey: .privacySubscribersScope) ?? (privacyShowSubscribers ? "anyone" : "nobody")
        privacyOnlineIndicator = try c.decodeIfPresent(Bool.self, forKey: .privacyOnlineIndicator) ?? true
        privacyTypingIndicator = try c.decodeIfPresent(Bool.self, forKey: .privacyTypingIndicator) ?? true
        privacyLastSeen = try c.decodeIfPresent(String.self, forKey: .privacyLastSeen) ?? "anyone"
        privacyReadReceipts = try c.decodeIfPresent(Bool.self, forKey: .privacyReadReceipts) ?? true
        privacyDeliveryStatus = try c.decodeIfPresent(Bool.self, forKey: .privacyDeliveryStatus) ?? true
        notifPush = try c.decodeIfPresent(Bool.self, forKey: .notifPush) ?? true
        notifEmail = try c.decodeIfPresent(Bool.self, forKey: .notifEmail) ?? true
        notifSms = try c.decodeIfPresent(Bool.self, forKey: .notifSms) ?? false
        prefSuggestedContent = try c.decodeIfPresent(Bool.self, forKey: .prefSuggestedContent) ?? true
        prefLanguage = try c.decodeIfPresent(String.self, forKey: .prefLanguage) ?? "en"
        prefVideoQuality = try c.decodeIfPresent(String.self, forKey: .prefVideoQuality) ?? "auto"
        coverImages = try c.decodeIfPresent([CachedAppleCoverImage].self, forKey: .coverImages) ?? []
        pendingAvatarUpload = try c.decodeIfPresent(Bool.self, forKey: .pendingAvatarUpload) ?? false
        accessExpiresAt = try c.decodeIfPresent(Int64.self, forKey: .accessExpiresAt) ?? 0
    }

    func toSettingsPayload() -> AppleAccountSettingsPayload {
        AppleAccountSettingsPayload(
            privateAccount: privateAccount,
            privacyViewProfile: privacyViewProfile,
            privacyMessageRequest: privacyMessageRequest,
            privacyCopyMessages: privacyCopyMessages,
            privacyDownloadMedia: privacyDownloadMedia,
            privacyForwardMessages: privacyForwardMessages,
            privacyScreenshotChats: privacyScreenshotChats,
            privacyFollowersScope: privacyFollowersScope,
            privacyFollowingScope: privacyFollowingScope,
            privacySubscribersScope: privacySubscribersScope,
            privacyOnlineIndicator: privacyOnlineIndicator,
            privacyTypingIndicator: privacyTypingIndicator,
            privacyLastSeen: privacyLastSeen,
            privacyReadReceipts: privacyReadReceipts,
            privacyDeliveryStatus: privacyDeliveryStatus,
            notifPush: notifPush,
            notifEmail: notifEmail,
            notifSms: notifSms,
            prefSuggestedContent: prefSuggestedContent,
            prefLanguage: prefLanguage,
            prefVideoQuality: prefVideoQuality
        )
    }

    func applyingSettings(_ s: AppleAccountSettingsPayload) -> CachedAppleSession {
        CachedAppleSession(
            accessToken: accessToken,
            refreshToken: refreshToken,
            userId: userId,
            role: role,
            authMethod: authMethod,
            phone: phone,
            email: email,
            displayName: displayName,
            username: username,
            bio: bio,
            countryIso: countryIso,
            gender: gender,
            dateOfBirth: dateOfBirth,
            phoneVerified: phoneVerified,
            avatarUrl: avatarUrl,
            localAvatarPath: localAvatarPath,
            avatarFingerprint: avatarFingerprint,
            followersCount: followersCount,
            followingCount: followingCount,
            subscribersCount: subscribersCount,
            privacyShowFollowers: s.privacyFollowersScope != "nobody",
            privacyShowFollowing: s.privacyFollowingScope != "nobody",
            privacyShowSubscribers: s.privacySubscribersScope != "nobody",
            privateAccount: s.privateAccount,
            privacyViewProfile: s.privacyViewProfile,
            privacyMessageRequest: s.privacyMessageRequest,
            privacyCopyMessages: s.privacyCopyMessages,
            privacyDownloadMedia: s.privacyDownloadMedia,
            privacyForwardMessages: s.privacyForwardMessages,
            privacyScreenshotChats: s.privacyScreenshotChats,
            privacyFollowersScope: s.privacyFollowersScope,
            privacyFollowingScope: s.privacyFollowingScope,
            privacySubscribersScope: s.privacySubscribersScope,
            privacyOnlineIndicator: s.privacyOnlineIndicator,
            privacyTypingIndicator: s.privacyTypingIndicator,
            privacyLastSeen: s.privacyLastSeen,
            privacyReadReceipts: s.privacyReadReceipts,
            privacyDeliveryStatus: s.privacyDeliveryStatus,
            notifPush: s.notifPush,
            notifEmail: s.notifEmail,
            notifSms: s.notifSms,
            prefSuggestedContent: s.prefSuggestedContent,
            prefLanguage: s.prefLanguage,
            prefVideoQuality: s.prefVideoQuality,
            coverImages: coverImages,
            pendingAvatarUpload: pendingAvatarUpload,
            accessExpiresAt: accessExpiresAt
        )
    }

    func updatingTokens(accessToken: String, refreshToken: String, expiresAt: Int64, role: String) -> CachedAppleSession {
        CachedAppleSession(
            accessToken: accessToken,
            refreshToken: refreshToken,
            userId: userId,
            role: role,
            authMethod: authMethod,
            phone: phone,
            email: email,
            displayName: displayName,
            username: username,
            bio: bio,
            countryIso: countryIso,
            gender: gender,
            dateOfBirth: dateOfBirth,
            phoneVerified: phoneVerified,
            avatarUrl: avatarUrl,
            localAvatarPath: localAvatarPath,
            avatarFingerprint: avatarFingerprint,
            followersCount: followersCount,
            followingCount: followingCount,
            subscribersCount: subscribersCount,
            privacyShowFollowers: privacyShowFollowers,
            privacyShowFollowing: privacyShowFollowing,
            privacyShowSubscribers: privacyShowSubscribers,
            privateAccount: privateAccount,
            privacyViewProfile: privacyViewProfile,
            privacyMessageRequest: privacyMessageRequest,
            privacyCopyMessages: privacyCopyMessages,
            privacyDownloadMedia: privacyDownloadMedia,
            privacyForwardMessages: privacyForwardMessages,
            privacyScreenshotChats: privacyScreenshotChats,
            privacyFollowersScope: privacyFollowersScope,
            privacyFollowingScope: privacyFollowingScope,
            privacySubscribersScope: privacySubscribersScope,
            privacyOnlineIndicator: privacyOnlineIndicator,
            privacyTypingIndicator: privacyTypingIndicator,
            privacyLastSeen: privacyLastSeen,
            privacyReadReceipts: privacyReadReceipts,
            privacyDeliveryStatus: privacyDeliveryStatus,
            notifPush: notifPush,
            notifEmail: notifEmail,
            notifSms: notifSms,
            prefSuggestedContent: prefSuggestedContent,
            prefLanguage: prefLanguage,
            prefVideoQuality: prefVideoQuality,
            coverImages: coverImages,
            pendingAvatarUpload: pendingAvatarUpload,
            accessExpiresAt: expiresAt
        )
    }
}

enum AppleSyncActionType: String, Codable {
    case updateProfile = "UPDATE_PROFILE"
    case uploadAvatar = "UPLOAD_AVATAR"
    case uploadCover = "UPLOAD_COVER"
    case deleteCover = "DELETE_COVER"
    case updateSettings = "UPDATE_SETTINGS"
    case submitTicket = "SUBMIT_TICKET"
}

struct PendingAppleSyncAction: Codable, Identifiable {
    let id: String
    let type: AppleSyncActionType
    let payloadJson: String
    let filePath: String
    let fingerprintSha256: String
    let targetId: String
    let createdAtEpoch: Int64
    var attempts: Int
}

struct CachedAppleCommunityMember: Codable, Identifiable, Equatable {
    let userId: String
    let displayName: String
    let username: String
    let avatarUrl: String
    let iFollow: Bool
    let followsMe: Bool

    var id: String { userId }
}

struct CachedApplePublicProfile: Codable, Equatable {
    let userId: String
    let displayName: String
    let username: String
    let customNickname: String
    let bio: String
    let countryIso: String
    let avatarUrl: String
    let coverImages: [CachedAppleCoverImage]
    let followersCount: Int
    let followingCount: Int
    let subscribersCount: Int
    let privacyShowFollowers: Bool
    let privacyShowFollowing: Bool
    let privacyShowSubscribers: Bool
    let iFollow: Bool
    let followsMe: Bool
    let isSelf: Bool
    let cachedAtEpoch: Int64
}

struct CachedAppleBlockedUser: Codable, Identifiable, Equatable {
    let userId: String
    let displayName: String
    let username: String
    let avatarUrl: String
    let blockedAtEpoch: Int64

    var id: String { userId }
}

struct CachedAppleSupportTicket: Codable, Identifiable, Equatable {
    let ticketId: String
    let kind: String
    let category: String
    let subject: String
    let details: String
    let status: String
    let createdAtEpoch: Int64
    let pendingUpload: Bool

    var id: String { ticketId }
}

struct SavedAppleAccountSummary: Identifiable, Equatable {
    let userId: String
    let displayName: String
    let username: String
    let avatarUrl: String
    let localAvatarPath: String
    let authMethod: String
    let phone: String
    let email: String
    let isActive: Bool

    var id: String { userId }
}

struct AppleDeleteAccountResult: Equatable {
    let status: String
    let purgeAfterDays: Int
    let scheduledPurgeAt: String
    let scheduledPurgeEpoch: Int64
}

private struct AppleVaultSlot: Codable {
    var session: CachedAppleSession
    var pendingSyncQueue: [PendingAppleSyncAction] = []
    var communityCache: [String: [CachedAppleCommunityMember]] = [:]
    var publicProfilesCache: [String: CachedApplePublicProfile] = [:]
    var blockedUsersCache: [CachedAppleBlockedUser] = []
    var supportTicketsCache: [CachedAppleSupportTicket] = []
}

private struct MultiAccountAppleVaultEnvelope: Codable {
    var activeUserId: String?
    var accounts: [AppleVaultSlot]
}

final class KeychainVault {
    static let shared = KeychainVault()
    private let service = "com.developersforrum.company.app.vault"
    private let lock = NSLock()
    private let envelopeKey = "multi_account_envelope_v3"

    private func write(key: String, value: String) {
        guard let data = value.data(using: .utf8) else { return }
        let query: [String: Any] = [
            kSecClass as String: kSecClassGenericPassword,
            kSecAttrService as String: service,
            kSecAttrAccount as String: key
        ]
        SecItemDelete(query as CFDictionary)
        var attrs = query
        attrs[kSecValueData as String] = data
        attrs[kSecAttrAccessible as String] = kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly
        SecItemAdd(attrs as CFDictionary, nil)
    }

    private func read(key: String) -> String? {
        let query: [String: Any] = [
            kSecClass as String: kSecClassGenericPassword,
            kSecAttrService as String: service,
            kSecAttrAccount as String: key,
            kSecReturnData as String: true,
            kSecMatchLimit as String: kSecMatchLimitOne
        ]
        var result: AnyObject?
        guard SecItemCopyMatching(query as CFDictionary, &result) == errSecSuccess,
              let data = result as? Data,
              let str = String(data: data, encoding: .utf8) else {
            return nil
        }
        return str
    }

    private func delete(key: String) {
        let query: [String: Any] = [
            kSecClass as String: kSecClassGenericPassword,
            kSecAttrService as String: service,
            kSecAttrAccount as String: key
        ]
        SecItemDelete(query as CFDictionary)
    }

    func stableDeviceIdentity() -> (deviceId: String, secret: String) {
        lock.lock()
        defer { lock.unlock() }

        let secret: String
        if let existing = read(key: "install_secret"), !existing.isEmpty {
            secret = existing
        } else {
            var bytes = [UInt8](repeating: 0, count: 32)
            _ = SecRandomCopyBytes(kSecRandomDefault, bytes.count, &bytes)
            secret = Data(bytes).base64EncodedString()
            write(key: "install_secret", value: secret)
        }

        let vendorId: String
        #if os(iOS)
        vendorId = UIDevice.current.identifierForVendor?.uuidString ?? "ios_vendor_fallback"
        #else
        vendorId = "watchos_keychain_bound"
        #endif

        let bundleId = Bundle.main.bundleIdentifier ?? "com.developersforrum.company.app"
        let deviceId = TelefamCoreBridge.deriveStableDeviceId(
            withVendorId: vendorId,
            keychainSecret: secret,
            bundleId: bundleId
        )
        return (deviceId, secret)
    }

    private func loadEnvelopeUnsafe() -> MultiAccountAppleVaultEnvelope {
        if let raw = read(key: envelopeKey),
           let data = raw.data(using: .utf8),
           let env = try? JSONDecoder().decode(MultiAccountAppleVaultEnvelope.self, from: data) {
            return env
        }

        // Transparent one-time migration from v2 single-account Keychain layout
        if let rawJson = read(key: "session_json_v2"),
           let data = rawJson.data(using: .utf8),
           let legacySession = try? JSONDecoder().decode(CachedAppleSession.self, from: data) {
            let legacyQueue: [PendingAppleSyncAction] = {
                guard let qRaw = read(key: "pending_sync_queue_v1"),
                      let qData = qRaw.data(using: .utf8),
                      let decoded = try? JSONDecoder().decode([PendingAppleSyncAction].self, from: qData) else { return [] }
                return decoded
            }()
            let legacyCommunity: [String: [CachedAppleCommunityMember]] = {
                guard let cRaw = read(key: "community_cache_v1"),
                      let cData = cRaw.data(using: .utf8),
                      let decoded = try? JSONDecoder().decode([String: [CachedAppleCommunityMember]].self, from: cData) else { return [:] }
                return decoded
            }()
            let legacyProfiles: [String: CachedApplePublicProfile] = {
                guard let pRaw = read(key: "public_profile_cache_v1"),
                      let pData = pRaw.data(using: .utf8),
                      let decoded = try? JSONDecoder().decode([String: CachedApplePublicProfile].self, from: pData) else { return [:] }
                return decoded
            }()
            let legacyBlocked: [CachedAppleBlockedUser] = {
                guard let bRaw = read(key: "blocked_users_cache_v1"),
                      let bData = bRaw.data(using: .utf8),
                      let decoded = try? JSONDecoder().decode([CachedAppleBlockedUser].self, from: bData) else { return [] }
                return decoded
            }()
            let slot = AppleVaultSlot(
                session: legacySession,
                pendingSyncQueue: legacyQueue,
                communityCache: legacyCommunity,
                publicProfilesCache: legacyProfiles,
                blockedUsersCache: legacyBlocked,
                supportTicketsCache: []
            )
            let migrated = MultiAccountAppleVaultEnvelope(activeUserId: legacySession.userId, accounts: [slot])
            saveEnvelopeUnsafe(migrated)
            return migrated
        }

        return MultiAccountAppleVaultEnvelope(activeUserId: nil, accounts: [])
    }

    private func saveEnvelopeUnsafe(_ env: MultiAccountAppleVaultEnvelope) {
        if let data = try? JSONEncoder().encode(env),
           let raw = String(data: data, encoding: .utf8) {
            write(key: envelopeKey, value: raw)
        }
    }

    private func activeSlotUnsafe() -> AppleVaultSlot? {
        let env = loadEnvelopeUnsafe()
        guard let activeId = env.activeUserId else { return nil }
        return env.accounts.first(where: { $0.session.userId == activeId })
    }

    private func mutateActiveSlotUnsafe(_ transform: (inout AppleVaultSlot) -> Void) {
        var env = loadEnvelopeUnsafe()
        guard let activeId = env.activeUserId,
              let idx = env.accounts.firstIndex(where: { $0.session.userId == activeId }) else { return }
        var slot = env.accounts[idx]
        transform(&slot)
        env.accounts[idx] = slot
        saveEnvelopeUnsafe(env)
    }

    func saveSession(_ session: CachedAppleSession) {
        lock.lock()
        defer { lock.unlock() }

        var env = loadEnvelopeUnsafe()
        if let idx = env.accounts.firstIndex(where: { $0.session.userId == session.userId }) {
            env.accounts[idx].session = session
        } else {
            env.accounts.append(AppleVaultSlot(session: session))
            if env.accounts.count > 8 {
                env.accounts = Array(env.accounts.suffix(8))
            }
        }
        env.activeUserId = session.userId
        saveEnvelopeUnsafe(env)
        write(key: "access_token", value: session.accessToken)
        write(key: "refresh_token", value: session.refreshToken)
        write(key: "user_id", value: session.userId)
        write(key: "role", value: session.role)
    }

    func loadSession() -> CachedAppleSession? {
        lock.lock()
        defer { lock.unlock() }
        return activeSlotUnsafe()?.session
    }

    func listSavedAccounts() -> [SavedAppleAccountSummary] {
        lock.lock()
        defer { lock.unlock() }
        let env = loadEnvelopeUnsafe()
        return env.accounts.map { slot in
            let s = slot.session
            return SavedAppleAccountSummary(
                userId: s.userId,
                displayName: s.displayName.isEmpty ? "telefamuser" : s.displayName,
                username: s.username.isEmpty ? "telefamuser" : s.username,
                avatarUrl: s.avatarUrl,
                localAvatarPath: s.localAvatarPath,
                authMethod: s.authMethod,
                phone: s.phone,
                email: s.email,
                isActive: s.userId == env.activeUserId
            )
        }
    }

    func switchActiveAccount(userId: String) -> CachedAppleSession? {
        lock.lock()
        defer { lock.unlock() }
        var env = loadEnvelopeUnsafe()
        guard let target = env.accounts.first(where: { $0.session.userId == userId }) else { return nil }
        env.activeUserId = target.session.userId
        saveEnvelopeUnsafe(env)
        write(key: "access_token", value: target.session.accessToken)
        write(key: "refresh_token", value: target.session.refreshToken)
        write(key: "user_id", value: target.session.userId)
        write(key: "role", value: target.session.role)
        return target.session
    }

    func suspendActiveSessionForAddAccount() -> String? {
        lock.lock()
        defer { lock.unlock() }
        var env = loadEnvelopeUnsafe()
        let prev = env.activeUserId
        if prev != nil {
            env.activeUserId = nil
            saveEnvelopeUnsafe(env)
        }
        return prev
    }

    func restoreActiveAccount(userId: String) -> CachedAppleSession? {
        switchActiveAccount(userId: userId)
    }

    func removeSavedAccount(userId: String) -> CachedAppleSession? {
        lock.lock()
        defer { lock.unlock() }
        var env = loadEnvelopeUnsafe()
        env.accounts.removeAll { $0.session.userId == userId }
        if env.activeUserId == userId {
            env.activeUserId = env.accounts.first?.session.userId
        }
        saveEnvelopeUnsafe(env)
        let userDir = privateMediaDirUnsafe(for: userId)
        try? FileManager.default.removeItem(at: userDir)
        if let active = env.activeUserId,
           let slot = env.accounts.first(where: { $0.session.userId == active }) {
            return slot.session
        }
        return nil
    }

    func loadAccessToken() -> String? {
        loadSession()?.accessToken
    }

    func loadRole() -> String {
        loadSession()?.role ?? "member"
    }

    func loadPendingSyncQueue() -> [PendingAppleSyncAction] {
        lock.lock()
        defer { lock.unlock() }
        return activeSlotUnsafe()?.pendingSyncQueue ?? []
    }

    func savePendingSyncQueue(_ items: [PendingAppleSyncAction]) {
        lock.lock()
        defer { lock.unlock() }
        mutateActiveSlotUnsafe { slot in
            slot.pendingSyncQueue = items
        }
    }

    func enqueueSyncAction(_ action: PendingAppleSyncAction) {
        lock.lock()
        defer { lock.unlock() }
        mutateActiveSlotUnsafe { slot in
            if action.type == .updateProfile {
                slot.pendingSyncQueue.removeAll { $0.type == .updateProfile }
            } else if action.type == .uploadAvatar {
                slot.pendingSyncQueue.removeAll { $0.type == .uploadAvatar }
            } else if action.type == .updateSettings {
                slot.pendingSyncQueue.removeAll { $0.type == .updateSettings }
            } else if action.type == .deleteCover && !action.targetId.isEmpty {
                slot.pendingSyncQueue.removeAll { $0.type == .uploadCover && $0.targetId == action.targetId }
            }
            slot.pendingSyncQueue.append(action)
        }
    }

    func privateMediaDir(for userId: String? = nil) -> URL {
        lock.lock()
        let activeId = userId ?? activeSlotUnsafe()?.session.userId ?? "default"
        lock.unlock()
        return privateMediaDirUnsafe(for: activeId)
    }

    private func privateMediaDirUnsafe(for userId: String) -> URL {
        let safeUid = userId.filter { $0.isLetter || $0.isNumber || $0 == "-" || $0 == "_" }
        let folder = safeUid.isEmpty ? "default" : safeUid
        let docs = FileManager.default.urls(for: .applicationSupportDirectory, in: .userDomainMask).first
            ?? FileManager.default.temporaryDirectory
        var dir = docs.appendingPathComponent("telefam_private_media/\(folder)", isDirectory: true)
        if !FileManager.default.fileExists(atPath: dir.path) {
            try? FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)
        }
        var res = URLResourceValues()
        res.isExcludedFromBackup = true
        try? dir.setResourceValues(res)
        return dir
    }

    func loadCachedCommunity(tab: String) -> [CachedAppleCommunityMember] {
        lock.lock()
        defer { lock.unlock() }
        return activeSlotUnsafe()?.communityCache[tab] ?? []
    }

    func saveCachedCommunity(tab: String, members: [CachedAppleCommunityMember]) {
        lock.lock()
        defer { lock.unlock() }
        mutateActiveSlotUnsafe { slot in
            slot.communityCache[tab] = Array(members.prefix(120))
        }
    }

    func updateMemberFollowStateInCache(targetUserId: String, iFollow: Bool, followsMe: Bool) {
        lock.lock()
        defer { lock.unlock() }
        mutateActiveSlotUnsafe { slot in
            guard !slot.communityCache.isEmpty else { return }
            for key in slot.communityCache.keys {
                let current = slot.communityCache[key] ?? []
                if key == "following" {
                    if iFollow {
                        if current.contains(where: { $0.userId == targetUserId }) {
                            slot.communityCache[key] = current.map { item in
                                item.userId == targetUserId
                                    ? CachedAppleCommunityMember(userId: item.userId, displayName: item.displayName, username: item.username, avatarUrl: item.avatarUrl, iFollow: true, followsMe: followsMe)
                                    : item
                            }
                        } else if let fromAll = (slot.communityCache["all"] ?? slot.communityCache["followers"] ?? []).first(where: { $0.userId == targetUserId }) {
                            let inserted = CachedAppleCommunityMember(userId: fromAll.userId, displayName: fromAll.displayName, username: fromAll.username, avatarUrl: fromAll.avatarUrl, iFollow: true, followsMe: followsMe)
                            slot.communityCache[key] = [inserted] + current
                        }
                    } else {
                        slot.communityCache[key] = current.filter { $0.userId != targetUserId }
                    }
                } else {
                    slot.communityCache[key] = current.map { item in
                        item.userId == targetUserId
                            ? CachedAppleCommunityMember(userId: item.userId, displayName: item.displayName, username: item.username, avatarUrl: item.avatarUrl, iFollow: iFollow, followsMe: followsMe)
                            : item
                    }
                }
            }
        }
    }

    func checkAndRecordFollowTap(nowMs: Int64) -> Bool {
        lock.lock()
        defer { lock.unlock() }
        let existing: [Int64]
        if let raw = read(key: "follow_burst_log_v1"),
           let data = raw.data(using: .utf8),
           let decoded = try? JSONDecoder().decode([Int64].self, from: data) {
            existing = decoded.filter { (nowMs - $0) >= 0 && (nowMs - $0) <= 60_000 }.sorted()
        } else {
            existing = []
        }
        let msSinceLast = existing.last.map { nowMs - $0 } ?? 10_000
        let risk = TelefamCoreBridge.evaluateFollowBurst(withTapsInMinute: existing.count, msSinceLastTap: msSinceLast)
        let next = Array((existing + [nowMs]).suffix(20))
        if let data = try? JSONEncoder().encode(next),
           let raw = String(data: data, encoding: .utf8) {
            write(key: "follow_burst_log_v1", value: raw)
        }
        return risk.allowed
    }

    func saveCachedPublicProfile(_ profile: CachedApplePublicProfile) {
        lock.lock()
        defer { lock.unlock() }
        mutateActiveSlotUnsafe { slot in
            slot.publicProfilesCache[profile.userId.lowercased()] = profile
            if !profile.username.isEmpty {
                slot.publicProfilesCache[profile.username.lowercased()] = profile
            }
            if slot.publicProfilesCache.count > 90 {
                let trimmed = slot.publicProfilesCache.sorted { $0.value.cachedAtEpoch > $1.value.cachedAtEpoch }.prefix(80)
                slot.publicProfilesCache = Dictionary(uniqueKeysWithValues: trimmed.map { ($0.key, $0.value) })
            }
        }
    }

    func loadCachedPublicProfile(lookup: String) -> CachedApplePublicProfile? {
        lock.lock()
        defer { lock.unlock() }
        let key = lookup.trimmingCharacters(in: .whitespacesAndNewlines)
            .replacingOccurrences(of: "@", with: "")
            .lowercased()
        guard !key.isEmpty else { return nil }
        return activeSlotUnsafe()?.publicProfilesCache[key]
    }

    func removeUserFromCaches(userId: String) {
        lock.lock()
        defer { lock.unlock() }
        mutateActiveSlotUnsafe { slot in
            for k in slot.communityCache.keys {
                slot.communityCache[k] = (slot.communityCache[k] ?? []).filter { $0.userId != userId }
            }
            slot.publicProfilesCache = slot.publicProfilesCache.filter { $0.value.userId != userId }
        }
    }

    func saveCachedBlockedUsers(_ users: [CachedAppleBlockedUser]) {
        lock.lock()
        defer { lock.unlock() }
        mutateActiveSlotUnsafe { slot in
            slot.blockedUsersCache = Array(users.prefix(200))
        }
    }

    func loadCachedBlockedUsers() -> [CachedAppleBlockedUser] {
        lock.lock()
        defer { lock.unlock() }
        return activeSlotUnsafe()?.blockedUsersCache ?? []
    }

    func saveCachedSupportTickets(_ tickets: [CachedAppleSupportTicket]) {
        lock.lock()
        defer { lock.unlock() }
        mutateActiveSlotUnsafe { slot in
            slot.supportTicketsCache = Array(tickets.prefix(50))
        }
    }

    func loadCachedSupportTickets() -> [CachedAppleSupportTicket] {
        lock.lock()
        defer { lock.unlock() }
        return activeSlotUnsafe()?.supportTicketsCache ?? []
    }

    func saveQrHexColor(_ hex: String) {
        lock.lock()
        defer { lock.unlock() }
        let clean = TelefamCoreBridge.validateQrHexColor(hex)
        write(key: "qr_hex_color_v1", value: clean)
    }

    func loadQrHexColor() -> String {
        lock.lock()
        defer { lock.unlock() }
        let stored = read(key: "qr_hex_color_v1") ?? "#D30712"
        return TelefamCoreBridge.validateQrHexColor(stored)
    }

    func clearTokens() {
        lock.lock()
        defer { lock.unlock() }
        var env = loadEnvelopeUnsafe()
        if let activeId = env.activeUserId {
            env.accounts.removeAll { $0.session.userId == activeId }
            env.activeUserId = nil
            saveEnvelopeUnsafe(env)
            let dir = privateMediaDirUnsafe(for: activeId)
            try? FileManager.default.removeItem(at: dir)
        }
        [
            "session_json_v2",
            "pending_sync_queue_v1",
            "community_cache_v1",
            "public_profile_cache_v1",
            "blocked_users_cache_v1",
            "follow_burst_log_v1",
            "access_token",
            "refresh_token",
            "user_id",
            "role",
            "phone",
            "email",
            "display_name",
            "access_expires_at"
        ].forEach(delete(key:))
    }
}

enum AppleDeviceSignalDetector {
    static func detectCountryIsoSilently() -> String {
        var networkIso = ""
        var simIso = ""
        #if os(iOS) && canImport(CoreTelephony)
        let info = CTTelephonyNetworkInfo()
        if let carriers = info.serviceSubscriberCellularProviders?.values {
            for carrier in carriers {
                if let iso = carrier.isoCountryCode, !iso.isEmpty {
                    simIso = iso
                    networkIso = iso
                    break
                }
            }
        }
        #endif
        let localeIso = Locale.current.region?.identifier ?? ""
        let timezoneId = TimeZone.current.identifier
        return TelefamCoreBridge.inferCountryIso(
            withNetwork: networkIso,
            sim: simIso,
            locale: localeIso,
            timezone: timezoneId
        )
    }
}
