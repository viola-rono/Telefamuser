import Foundation
import Network
import Security

#if os(iOS) && canImport(BackgroundTasks)
import BackgroundTasks
#endif

enum TelefamApiError: Error {
    case networkUnreachable
    case sessionRevoked
    case rateLimited(inHourlyCooldown: Bool, retryAfter: Int64)
    case message(String)
}

enum AppleQueueSyncOutcome {
    case completed
    case retryLater
    case sessionRevoked
}

final class TelefamNetworkClient {
    static let shared = TelefamNetworkClient()
    static let bgTaskIdentifier = "com.developersforrum.company.app.profileSync"

    private let baseUrl = URL(string: ProcessInfo.processInfo.environment["TELEFAM_API_BASE_URL"] ?? "https://api.telefam.dev")!
    private let session: URLSession
    private let uploadSession: URLSession
    private let monitor = NWPathMonitor()
    private var hasNetworkPath = true
    var onConnectivityChanged: ((Bool) -> Void)?
    var onSessionUpdatedInBackground: ((CachedAppleSession) -> Void)?

    #if DEBUG
    private let isReleaseBuild = false
    #else
    private let isReleaseBuild = true
    #endif

    init() {
        let config = URLSessionConfiguration.ephemeral
        config.timeoutIntervalForRequest = 12
        config.timeoutIntervalForResource = 35
        config.tlsMinimumSupportedProtocolVersion = .TLSv12
        self.session = URLSession(configuration: config)

        let upConfig = URLSessionConfiguration.ephemeral
        upConfig.timeoutIntervalForRequest = 180
        upConfig.timeoutIntervalForResource = 600
        upConfig.tlsMinimumSupportedProtocolVersion = .TLSv12
        self.uploadSession = URLSession(configuration: upConfig)
        monitor.pathUpdateHandler = { [weak self] path in
            let online = (path.status == .satisfied)
            self?.hasNetworkPath = online
            DispatchQueue.main.async {
                self?.onConnectivityChanged?(online)
            }
        }
        monitor.start(queue: DispatchQueue(label: "telefam.network.monitor"))
    }

    func sendOtp(phoneE164: String, platform: String) async throws -> (resendAfter: Int64, inHourly: Bool) {
        let body = try JSONSerialization.data(withJSONObject: ["phone_e164": phoneE164])
        let (data, status) = try await performSignedRequest(path: "/api/v1/auth/otp/send", method: "POST", body: body, platform: platform)
        let json = (try? JSONSerialization.jsonObject(with: data) as? [String: Any]) ?? [:]
        if status == 200 {
            let resend = (json["resend_after_seconds"] as? NSNumber)?.int64Value ?? 60
            let hourly = (json["in_hourly_cooldown"] as? Bool) ?? false
            return (resend, hourly)
        }
        if status == 429 {
            let retry = (json["retry_after_seconds"] as? NSNumber)?.int64Value ?? 3600
            let hourly = (json["in_hourly_cooldown"] as? Bool) ?? (retry > 60)
            throw TelefamApiError.rateLimited(inHourlyCooldown: hourly, retryAfter: retry)
        }
        throw TelefamApiError.message(
            TelefamCoreBridge.sanitizeError(withIsRelease: isReleaseBuild, isUnreachable: false, httpStatus: status, rawMessage: "OTP send failed")
        )
    }

    func verifyOtp(phoneE164: String, formattedPhone: String, otp: String, platform: String) async throws -> (session: CachedAppleSession, accountRecovered: Bool) {
        let countryIso = AppleDeviceSignalDetector.detectCountryIsoSilently()
        let body = try JSONSerialization.data(withJSONObject: ["phone_e164": phoneE164, "otp": otp, "country_iso": countryIso])
        let (data, status) = try await performSignedRequest(path: "/api/v1/auth/otp/verify", method: "POST", body: body, platform: platform)
        return try handleSessionResponseWithRecovery(data: data, status: status, fallbackPhone: formattedPhone, defaultMethod: "phone")
    }

    func verifyAppleToken(idToken: String, nonce: String, platform: String) async throws -> (session: CachedAppleSession, accountRecovered: Bool) {
        let countryIso = AppleDeviceSignalDetector.detectCountryIsoSilently()
        let body = try JSONSerialization.data(withJSONObject: ["id_token": idToken, "nonce": nonce, "country_iso": countryIso])
        let (data, status) = try await performSignedRequest(path: "/api/v1/auth/apple/verify", method: "POST", body: body, platform: platform)
        return try handleSessionResponseWithRecovery(data: data, status: status, fallbackPhone: "", defaultMethod: "apple")
    }

    func verifyOrRefreshSession(platform: String) async throws -> CachedAppleSession {
        guard let current = KeychainVault.shared.loadSession() else {
            throw TelefamApiError.sessionRevoked
        }
        guard hasNetworkPath else {
            throw TelefamApiError.networkUnreachable
        }

        let now = Int64(Date().timeIntervalSince1970)
        let needsProactiveRefresh = current.accessExpiresAt > 0 && now >= (current.accessExpiresAt - 45)

        if !needsProactiveRefresh {
            let (data, status) = try await performSignedRequest(
                path: "/api/v1/profile/me",
                method: "GET",
                body: Data(),
                platform: platform,
                bearerToken: current.accessToken
            )
            if status == 200 {
                let rawJson = (try? JSONSerialization.jsonObject(with: data) as? [String: Any]) ?? [:]
                let json = (rawJson["profile"] as? [String: Any]) ?? rawJson
                let updated = mergeProfileJson(json, onto: current)
                KeychainVault.shared.saveSession(updated)
                return updated
            }
            if status != 401 && status != 403 {
                return current
            }
        }

        let refreshBody = try JSONSerialization.data(withJSONObject: ["refresh_token": current.refreshToken])
        let (rData, rStatus) = try await performSignedRequest(
            path: "/api/v1/auth/session/refresh",
            method: "POST",
            body: refreshBody,
            platform: platform
        )
        if rStatus == 200 {
            let refreshed = try handleSessionResponse(data: rData, status: rStatus, fallbackPhone: current.phone, defaultMethod: current.authMethod)
            if let (pData, pStatus) = try? await performSignedRequest(
                path: "/api/v1/profile/me",
                method: "GET",
                body: Data(),
                platform: platform,
                bearerToken: refreshed.accessToken
            ), pStatus == 200,
               let rawPJson = try? JSONSerialization.jsonObject(with: pData) as? [String: Any] {
                let pJson = (rawPJson["profile"] as? [String: Any]) ?? rawPJson
                let merged = mergeProfileJson(pJson, onto: refreshed)
                KeychainVault.shared.saveSession(merged)
                return merged
            }
            return refreshed
        }
        if rStatus == 401 || rStatus == 403 {
            KeychainVault.shared.clearTokens()
            throw TelefamApiError.sessionRevoked
        }
        return current
    }

    func updateProfileOfflineFirst(
        displayName: String,
        username: String,
        countryIso: String,
        gender: String,
        dateOfBirth: String,
        bio: String,
        platform: String
    ) async throws -> CachedAppleSession {
        guard let current = KeychainVault.shared.loadSession() else {
            throw TelefamApiError.sessionRevoked
        }

        let optimistic = CachedAppleSession(
            accessToken: current.accessToken,
            refreshToken: current.refreshToken,
            userId: current.userId,
            role: current.role,
            authMethod: current.authMethod,
            phone: current.phone,
            email: current.email,
            displayName: displayName,
            username: username,
            bio: bio,
            countryIso: countryIso,
            gender: gender,
            dateOfBirth: dateOfBirth,
            phoneVerified: current.phoneVerified,
            avatarUrl: current.avatarUrl,
            localAvatarPath: current.localAvatarPath,
            avatarFingerprint: current.avatarFingerprint,
            followersCount: current.followersCount,
            followingCount: current.followingCount,
            subscribersCount: current.subscribersCount,
            privacyShowFollowers: current.privacyShowFollowers,
            privacyShowFollowing: current.privacyShowFollowing,
            privacyShowSubscribers: current.privacyShowSubscribers,
            privateAccount: current.privateAccount,
            privacyViewProfile: current.privacyViewProfile,
            privacyMessageRequest: current.privacyMessageRequest,
            privacyCopyMessages: current.privacyCopyMessages,
            privacyDownloadMedia: current.privacyDownloadMedia,
            privacyForwardMessages: current.privacyForwardMessages,
            privacyScreenshotChats: current.privacyScreenshotChats,
            privacyFollowersScope: current.privacyFollowersScope,
            privacyFollowingScope: current.privacyFollowingScope,
            privacySubscribersScope: current.privacySubscribersScope,
            privacyOnlineIndicator: current.privacyOnlineIndicator,
            privacyTypingIndicator: current.privacyTypingIndicator,
            privacyLastSeen: current.privacyLastSeen,
            privacyReadReceipts: current.privacyReadReceipts,
            privacyDeliveryStatus: current.privacyDeliveryStatus,
            notifPush: current.notifPush,
            notifEmail: current.notifEmail,
            notifSms: current.notifSms,
            prefSuggestedContent: current.prefSuggestedContent,
            prefLanguage: current.prefLanguage,
            prefVideoQuality: current.prefVideoQuality,
            coverImages: current.coverImages,
            pendingAvatarUpload: current.pendingAvatarUpload,
            accessExpiresAt: current.accessExpiresAt
        )
        KeychainVault.shared.saveSession(optimistic)

        let bodyObj: [String: Any] = [
            "display_name": displayName,
            "username": username,
            "country_iso": countryIso,
            "gender": gender,
            "date_of_birth": dateOfBirth,
            "bio": bio
        ]
        let bodyData = try JSONSerialization.data(withJSONObject: bodyObj)
        let bodyStr = String(data: bodyData, encoding: .utf8) ?? "{}"

        if !hasNetworkPath {
            enqueueAndScheduleBg(
                PendingAppleSyncAction(
                    id: UUID().uuidString,
                    type: .updateProfile,
                    payloadJson: bodyStr,
                    filePath: "",
                    fingerprintSha256: "",
                    targetId: "",
                    createdAtEpoch: Int64(Date().timeIntervalSince1970),
                    attempts: 0
                )
            )
            return optimistic
        }

        do {
            let (data, status) = try await performSignedRequest(
                path: "/api/v1/profile/me",
                method: "PUT",
                body: bodyData,
                platform: platform,
                bearerToken: current.accessToken
            )
            if status == 200, let json = try? JSONSerialization.jsonObject(with: data) as? [String: Any] {
                let merged = mergeProfileJson((json["profile"] as? [String: Any]) ?? json, onto: optimistic)
                KeychainVault.shared.saveSession(merged)
                return merged
            }
            if status == 401 || status == 403 {
                KeychainVault.shared.clearTokens()
                throw TelefamApiError.sessionRevoked
            }
            if status >= 500 {
                enqueueAndScheduleBg(
                    PendingAppleSyncAction(
                        id: UUID().uuidString,
                        type: .updateProfile,
                        payloadJson: bodyStr,
                        filePath: "",
                        fingerprintSha256: "",
                        targetId: "",
                        createdAtEpoch: Int64(Date().timeIntervalSince1970),
                        attempts: 0
                    )
                )
                return optimistic
            }
            throw TelefamApiError.message(
                TelefamCoreBridge.sanitizeError(withIsRelease: isReleaseBuild, isUnreachable: false, httpStatus: status, rawMessage: "Profile update failed")
            )
        } catch TelefamApiError.networkUnreachable {
            enqueueAndScheduleBg(
                PendingAppleSyncAction(
                    id: UUID().uuidString,
                    type: .updateProfile,
                    payloadJson: bodyStr,
                    filePath: "",
                    fingerprintSha256: "",
                    targetId: "",
                    createdAtEpoch: Int64(Date().timeIntervalSince1970),
                    attempts: 0
                )
            )
            return optimistic
        }
    }

    func verifyAndLinkPhone(phoneE164: String, formattedPhone: String, otp: String, platform: String) async throws -> CachedAppleSession {
        guard let current = KeychainVault.shared.loadSession() else {
            throw TelefamApiError.sessionRevoked
        }
        let body = try JSONSerialization.data(withJSONObject: ["phone_e164": phoneE164, "otp": otp])
        let (data, status) = try await performSignedRequest(
            path: "/api/v1/profile/phone/verify-link",
            method: "POST",
            body: body,
            platform: platform,
            bearerToken: current.accessToken
        )
        if status == 200, let json = try? JSONSerialization.jsonObject(with: data) as? [String: Any] {
            var merged = mergeProfileJson((json["profile"] as? [String: Any]) ?? json, onto: current)
            if merged.phone.isEmpty {
                merged = mergeProfileJson(["phone": formattedPhone, "phone_verified": true], onto: merged)
            }
            KeychainVault.shared.saveSession(merged)
            return merged
        }
        throw TelefamApiError.message(
            TelefamCoreBridge.sanitizeError(withIsRelease: isReleaseBuild, isUnreachable: false, httpStatus: status, rawMessage: "Phone verification failed")
        )
    }

    func uploadAvatarOfflineFirst(fileUrl: URL, fingerprintSha256: String, platform: String) async throws -> CachedAppleSession {
        guard let current = KeychainVault.shared.loadSession() else {
            throw TelefamApiError.sessionRevoked
        }

        let optimistic = current.withMediaUpdate(
            localAvatarPath: fileUrl.path,
            avatarFingerprint: fingerprintSha256,
            coverImages: current.coverImages,
            pendingAvatarUpload: true
        )
        KeychainVault.shared.saveSession(optimistic)

        do {
            return try await performMediaUpload(fileUrl: fileUrl, fingerprintSha256: fingerprintSha256, isAvatar: true, localTempId: "", platform: platform, current: optimistic)
        } catch TelefamApiError.networkUnreachable {
            enqueueAndScheduleBg(
                PendingAppleSyncAction(
                    id: UUID().uuidString,
                    type: .uploadAvatar,
                    payloadJson: "",
                    filePath: fileUrl.path,
                    fingerprintSha256: fingerprintSha256,
                    targetId: "",
                    createdAtEpoch: Int64(Date().timeIntervalSince1970),
                    attempts: 0
                )
            )
            return optimistic
        }
    }

    func addCoverOfflineFirst(fileUrl: URL, fingerprintSha256: String, platform: String) async throws -> CachedAppleSession {
        guard let current = KeychainVault.shared.loadSession() else {
            throw TelefamApiError.sessionRevoked
        }
        guard current.coverImages.count < 5 else {
            throw TelefamApiError.message("Maximum 5 background photos allowed")
        }

        let tempId = "local_" + UUID().uuidString
        let newItem = CachedAppleCoverImage(
            id: tempId,
            remoteUrl: "",
            localPath: fileUrl.path,
            fingerprintSha256: fingerprintSha256,
            sortOrder: current.coverImages.count,
            pendingUpload: true
        )
        let optimistic = current.withMediaUpdate(
            localAvatarPath: current.localAvatarPath,
            avatarFingerprint: current.avatarFingerprint,
            coverImages: current.coverImages + [newItem],
            pendingAvatarUpload: current.pendingAvatarUpload
        )
        KeychainVault.shared.saveSession(optimistic)

        do {
            return try await performMediaUpload(fileUrl: fileUrl, fingerprintSha256: fingerprintSha256, isAvatar: false, localTempId: tempId, platform: platform, current: optimistic)
        } catch TelefamApiError.networkUnreachable {
            enqueueAndScheduleBg(
                PendingAppleSyncAction(
                    id: UUID().uuidString,
                    type: .uploadCover,
                    payloadJson: "",
                    filePath: fileUrl.path,
                    fingerprintSha256: fingerprintSha256,
                    targetId: tempId,
                    createdAtEpoch: Int64(Date().timeIntervalSince1970),
                    attempts: 0
                )
            )
            return optimistic
        }
    }

    func removeCoverOfflineFirst(coverId: String, platform: String) async throws -> CachedAppleSession {
        guard let current = KeychainVault.shared.loadSession() else {
            throw TelefamApiError.sessionRevoked
        }
        let filtered = current.coverImages.filter { $0.id != coverId }
        let optimistic = current.withMediaUpdate(
            localAvatarPath: current.localAvatarPath,
            avatarFingerprint: current.avatarFingerprint,
            coverImages: filtered,
            pendingAvatarUpload: current.pendingAvatarUpload
        )
        KeychainVault.shared.saveSession(optimistic)

        if coverId.hasPrefix("local_") {
            var q = KeychainVault.shared.loadPendingSyncQueue()
            q.removeAll { $0.type == .uploadCover && $0.targetId == coverId }
            KeychainVault.shared.savePendingSyncQueue(q)
            return optimistic
        }

        if !hasNetworkPath {
            enqueueAndScheduleBg(
                PendingAppleSyncAction(
                    id: UUID().uuidString,
                    type: .deleteCover,
                    payloadJson: "",
                    filePath: "",
                    fingerprintSha256: "",
                    targetId: coverId,
                    createdAtEpoch: Int64(Date().timeIntervalSince1970),
                    attempts: 0
                )
            )
            return optimistic
        }

        do {
            let (data, status) = try await performSignedRequest(
                path: "/api/v1/profile/media/cover/\(coverId)",
                method: "DELETE",
                body: Data(),
                platform: platform,
                bearerToken: current.accessToken
            )
            if status == 200, let json = try? JSONSerialization.jsonObject(with: data) as? [String: Any] {
                let merged = mergeProfileJson((json["profile"] as? [String: Any]) ?? json, onto: optimistic)
                KeychainVault.shared.saveSession(merged)
                return merged
            }
            return optimistic
        } catch TelefamApiError.networkUnreachable {
            enqueueAndScheduleBg(
                PendingAppleSyncAction(
                    id: UUID().uuidString,
                    type: .deleteCover,
                    payloadJson: "",
                    filePath: "",
                    fingerprintSha256: "",
                    targetId: coverId,
                    createdAtEpoch: Int64(Date().timeIntervalSince1970),
                    attempts: 0
                )
            )
            return optimistic
        }
    }

    func updateAllSettingsOfflineFirst(settings: AppleAccountSettingsPayload, platform: String) async throws -> CachedAppleSession {
        guard let current = KeychainVault.shared.loadSession() else {
            throw TelefamApiError.sessionRevoked
        }
        var normalized = settings
        normalized.privacyViewProfile = TelefamCoreBridge.normalizePrivacyScope(settings.privacyViewProfile)
        normalized.privacyMessageRequest = TelefamCoreBridge.normalizePrivacyScope(settings.privacyMessageRequest)
        normalized.privacyCopyMessages = TelefamCoreBridge.normalizePrivacyScope(settings.privacyCopyMessages)
        normalized.privacyDownloadMedia = TelefamCoreBridge.normalizePrivacyScope(settings.privacyDownloadMedia)
        normalized.privacyForwardMessages = TelefamCoreBridge.normalizePrivacyScope(settings.privacyForwardMessages)
        normalized.privacyScreenshotChats = TelefamCoreBridge.normalizeScreenshotScope(settings.privacyScreenshotChats)
        normalized.privacyFollowersScope = TelefamCoreBridge.normalizePrivacyScope(settings.privacyFollowersScope)
        normalized.privacyFollowingScope = TelefamCoreBridge.normalizePrivacyScope(settings.privacyFollowingScope)
        normalized.privacySubscribersScope = TelefamCoreBridge.normalizePrivacyScope(settings.privacySubscribersScope)
        normalized.privacyLastSeen = TelefamCoreBridge.normalizePrivacyScope(settings.privacyLastSeen)
        normalized.prefLanguage = TelefamCoreBridge.normalizeLanguageCode(settings.prefLanguage)
        normalized.prefVideoQuality = TelefamCoreBridge.normalizeVideoQuality(settings.prefVideoQuality)

        let optimistic = current.applyingSettings(normalized)
        KeychainVault.shared.saveSession(optimistic)

        let encodedData = (try? JSONEncoder().encode(normalized)) ?? Data()
        let encodedJson = String(data: encodedData, encoding: .utf8) ?? "{}"
        enqueueAndScheduleBg(
            PendingAppleSyncAction(
                id: UUID().uuidString,
                type: .updateSettings,
                payloadJson: encodedJson,
                filePath: "",
                fingerprintSha256: "",
                targetId: "",
                createdAtEpoch: Int64(Date().timeIntervalSince1970),
                attempts: 0
            )
        )
        if !hasNetworkPath {
            return optimistic
        }
        switch await processPendingSyncQueue(platform: platform) {
        case .sessionRevoked:
            throw TelefamApiError.sessionRevoked
        default:
            return KeychainVault.shared.loadSession() ?? optimistic
        }
    }

    func fetchSupportTickets(platform: String) async throws -> [CachedAppleSupportTicket] {
        guard let current = KeychainVault.shared.loadSession() else {
            throw TelefamApiError.sessionRevoked
        }
        guard hasNetworkPath else { throw TelefamApiError.networkUnreachable }

        let activeSession = (try? await verifyOrRefreshSession(platform: platform)) ?? current
        let (data, status) = try await performSignedRequest(
            path: "/api/v1/support/tickets",
            method: "GET",
            body: Data(),
            platform: platform,
            bearerToken: activeSession.accessToken
        )
        if status == 200,
           let json = try? JSONSerialization.jsonObject(with: data) as? [String: Any],
           let rawTickets = json["tickets"] as? [[String: Any]] {
            let pendingLocal = KeychainVault.shared.loadCachedSupportTickets().filter { $0.pendingUpload }
            let remote: [CachedAppleSupportTicket] = rawTickets.compactMap { item in
                guard let tid = item["ticket_id"] as? String else { return nil }
                return CachedAppleSupportTicket(
                    ticketId: tid,
                    kind: (item["kind"] as? String) ?? "help",
                    category: (item["category"] as? String) ?? "other",
                    subject: (item["subject"] as? String) ?? "",
                    details: (item["details"] as? String) ?? "",
                    status: (item["status"] as? String) ?? "open",
                    createdAtEpoch: (item["created_at_epoch"] as? NSNumber)?.int64Value ?? 0,
                    pendingUpload: false
                )
            }
            let merged = Array((pendingLocal + remote).prefix(50))
            KeychainVault.shared.saveCachedSupportTickets(merged)
            return merged
        }
        if status == 401 || status == 403 {
            KeychainVault.shared.clearTokens()
            throw TelefamApiError.sessionRevoked
        }
        throw TelefamApiError.message(
            TelefamCoreBridge.sanitizeError(withIsRelease: isReleaseBuild, isUnreachable: false, httpStatus: status, rawMessage: "Unable to load tickets")
        )
    }

    func submitSupportTicketOfflineFirst(
        kind: String,
        category: String,
        subject: String,
        details: String,
        platform: String
    ) async throws -> [CachedAppleSupportTicket] {
        guard KeychainVault.shared.loadSession() != nil else {
            throw TelefamApiError.sessionRevoked
        }
        let validation = TelefamCoreBridge.validateTicket(withKind: kind, category: category, subject: subject, details: details)
        guard validation.valid else {
            throw TelefamApiError.message(
                TelefamCoreBridge.sanitizeError(withIsRelease: isReleaseBuild, isUnreachable: false, httpStatus: 400, rawMessage: validation.errorCode)
            )
        }
        let now = Int64(Date().timeIntervalSince1970)
        let localId = "local_" + UUID().uuidString
        let localTicket = CachedAppleSupportTicket(
            ticketId: localId,
            kind: validation.kind,
            category: validation.category,
            subject: validation.subject,
            details: validation.details,
            status: "queued",
            createdAtEpoch: now,
            pendingUpload: true
        )
        let updated = Array(([localTicket] + KeychainVault.shared.loadCachedSupportTickets()).prefix(50))
        KeychainVault.shared.saveCachedSupportTickets(updated)

        let payloadObj: [String: Any] = [
            "kind": validation.kind,
            "category": validation.category,
            "subject": validation.subject,
            "details": validation.details
        ]
        let bodyData = (try? JSONSerialization.data(withJSONObject: payloadObj)) ?? Data()
        let bodyStr = String(data: bodyData, encoding: .utf8) ?? "{}"
        enqueueAndScheduleBg(
            PendingAppleSyncAction(
                id: UUID().uuidString,
                type: .submitTicket,
                payloadJson: bodyStr,
                filePath: "",
                fingerprintSha256: "",
                targetId: localId,
                createdAtEpoch: now,
                attempts: 0
            )
        )
        if !hasNetworkPath {
            return updated
        }
        switch await processPendingSyncQueue(platform: platform) {
        case .sessionRevoked:
            throw TelefamApiError.sessionRevoked
        default:
            return KeychainVault.shared.loadCachedSupportTickets()
        }
    }

    func exportUserDataJson(platform: String) async throws -> String {
        guard let current = KeychainVault.shared.loadSession() else {
            throw TelefamApiError.sessionRevoked
        }
        if hasNetworkPath {
            if let activeSession = try? await verifyOrRefreshSession(platform: platform),
               let (data, status) = try? await performSignedRequest(
                path: "/api/v1/account/data-export",
                method: "POST",
                body: Data(),
                platform: platform,
                bearerToken: activeSession.accessToken
               ),
               status == 200,
               let raw = String(data: data, encoding: .utf8),
               !raw.isEmpty {
                return raw
            }
        }
        // Fallback offline redacted export from encrypted Keychain cache
        let redacted = current.updatingTokens(accessToken: "[redacted]", refreshToken: "[redacted]", expiresAt: 0, role: current.role)
        if let data = try? JSONEncoder().encode(redacted),
           let raw = String(data: data, encoding: .utf8) {
            return raw
        }
        return "{}"
    }

    func sendDeleteAccountOtp(platform: String) async throws -> (resendAfter: Int64, inHourly: Bool) {
        guard let current = KeychainVault.shared.loadSession() else {
            throw TelefamApiError.sessionRevoked
        }
        guard hasNetworkPath else { throw TelefamApiError.networkUnreachable }

        let activeSession = (try? await verifyOrRefreshSession(platform: platform)) ?? current
        let (data, status) = try await performSignedRequest(
            path: "/api/v1/account/delete/send-otp",
            method: "POST",
            body: Data(),
            platform: platform,
            bearerToken: activeSession.accessToken
        )
        let json = (try? JSONSerialization.jsonObject(with: data) as? [String: Any]) ?? [:]
        if status == 200 {
            let resend = (json["resend_after_seconds"] as? NSNumber)?.int64Value ?? 60
            let hourly = (json["in_hourly_cooldown"] as? Bool) ?? false
            return (resend, hourly)
        }
        if status == 429 {
            let retry = (json["retry_after_seconds"] as? NSNumber)?.int64Value ?? 3600
            let hourly = (json["in_hourly_cooldown"] as? Bool) ?? (retry > 60)
            throw TelefamApiError.rateLimited(inHourlyCooldown: hourly, retryAfter: retry)
        }
        if status == 401 || status == 403 {
            KeychainVault.shared.clearTokens()
            throw TelefamApiError.sessionRevoked
        }
        throw TelefamApiError.message(
            TelefamCoreBridge.sanitizeError(withIsRelease: isReleaseBuild, isUnreachable: false, httpStatus: status, rawMessage: "OTP send failed")
        )
    }

    func verifyAndScheduleDeleteAccount(
        reason: String,
        otp: String?,
        idToken: String?,
        nonce: String?,
        platform: String
    ) async throws -> AppleDeleteAccountResult {
        guard let current = KeychainVault.shared.loadSession() else {
            throw TelefamApiError.sessionRevoked
        }
        guard hasNetworkPath else { throw TelefamApiError.networkUnreachable }

        let activeSession = (try? await verifyOrRefreshSession(platform: platform)) ?? current
        var payload: [String: Any] = ["reason": reason]
        if let otp, !otp.isEmpty { payload["otp"] = otp }
        if let idToken, !idToken.isEmpty { payload["id_token"] = idToken }
        if let nonce, !nonce.isEmpty { payload["nonce"] = nonce }
        let body = try JSONSerialization.data(withJSONObject: payload)

        let (data, status) = try await performSignedRequest(
            path: "/api/v1/account/delete/verify-and-schedule",
            method: "POST",
            body: body,
            platform: platform,
            bearerToken: activeSession.accessToken
        )
        if status == 200, let json = try? JSONSerialization.jsonObject(with: data) as? [String: Any] {
            let res = AppleDeleteAccountResult(
                status: (json["status"] as? String) ?? "scheduled_for_deletion",
                purgeAfterDays: (json["purge_after_days"] as? NSNumber)?.intValue ?? 30,
                scheduledPurgeAt: (json["scheduled_purge_at"] as? String) ?? "",
                scheduledPurgeEpoch: (json["scheduled_purge_epoch"] as? NSNumber)?.int64Value ?? 0
            )
            KeychainVault.shared.clearTokens()
            return res
        }
        throw TelefamApiError.message(
            TelefamCoreBridge.sanitizeError(withIsRelease: isReleaseBuild, isUnreachable: false, httpStatus: status, rawMessage: "Ownership verification failed")
        )
    }

    @discardableResult
    func processPendingSyncQueue(platform: String) async -> AppleQueueSyncOutcome {
        let queue = KeychainVault.shared.loadPendingSyncQueue()
        if queue.isEmpty { return .completed }
        guard hasNetworkPath else { return .retryLater }

        var sessionNow: CachedAppleSession
        do {
            sessionNow = try await verifyOrRefreshSession(platform: platform)
        } catch TelefamApiError.sessionRevoked {
            return .sessionRevoked
        } catch {
            return .retryLater
        }

        var remaining: [PendingAppleSyncAction] = []
        var sawTransientFailure = false

        for var item in queue {
            if sawTransientFailure {
                remaining.append(item)
                continue
            }

            do {
                switch item.type {
                case .updateProfile:
                    let bodyData = item.payloadJson.data(using: .utf8) ?? Data()
                    let (data, status) = try await performSignedRequest(
                        path: "/api/v1/profile/me",
                        method: "PUT",
                        body: bodyData,
                        platform: platform,
                        bearerToken: sessionNow.accessToken
                    )
                    if status == 200, let json = try? JSONSerialization.jsonObject(with: data) as? [String: Any] {
                        sessionNow = mergeProfileJson((json["profile"] as? [String: Any]) ?? json, onto: sessionNow)
                        KeychainVault.shared.saveSession(sessionNow)
                    } else if status == 401 || status == 403 {
                        KeychainVault.shared.clearTokens()
                        return .sessionRevoked
                    } else if status >= 500 {
                        sawTransientFailure = true
                        item.attempts += 1
                        remaining.append(item)
                    }
                case .uploadAvatar:
                    let url = URL(fileURLWithPath: item.filePath)
                    if FileManager.default.fileExists(atPath: url.path) {
                        sessionNow = try await performMediaUpload(
                            fileUrl: url,
                            fingerprintSha256: item.fingerprintSha256,
                            isAvatar: true,
                            localTempId: "",
                            platform: platform,
                            current: sessionNow
                        )
                    }
                case .uploadCover:
                    let url = URL(fileURLWithPath: item.filePath)
                    if FileManager.default.fileExists(atPath: url.path) {
                        sessionNow = try await performMediaUpload(
                            fileUrl: url,
                            fingerprintSha256: item.fingerprintSha256,
                            isAvatar: false,
                            localTempId: item.targetId,
                            platform: platform,
                            current: sessionNow
                        )
                    }
                case .deleteCover:
                    let (data, status) = try await performSignedRequest(
                        path: "/api/v1/profile/media/cover/\(item.targetId)",
                        method: "DELETE",
                        body: Data(),
                        platform: platform,
                        bearerToken: sessionNow.accessToken
                    )
                    if status == 200, let json = try? JSONSerialization.jsonObject(with: data) as? [String: Any] {
                        sessionNow = mergeProfileJson((json["profile"] as? [String: Any]) ?? json, onto: sessionNow)
                        KeychainVault.shared.saveSession(sessionNow)
                    } else if status >= 500 {
                        sawTransientFailure = true
                        item.attempts += 1
                        remaining.append(item)
                    }
                case .updateSettings:
                    let bodyData = item.payloadJson.data(using: .utf8) ?? Data()
                    let (data, status) = try await performSignedRequest(
                        path: "/api/v1/settings/all",
                        method: "PUT",
                        body: bodyData,
                        platform: platform,
                        bearerToken: sessionNow.accessToken
                    )
                    if status == 200, let json = try? JSONSerialization.jsonObject(with: data) as? [String: Any] {
                        sessionNow = mergeProfileJson((json["profile"] as? [String: Any]) ?? json, onto: sessionNow)
                        KeychainVault.shared.saveSession(sessionNow)
                    } else if status == 401 || status == 403 {
                        KeychainVault.shared.clearTokens()
                        return .sessionRevoked
                    } else if status >= 500 {
                        sawTransientFailure = true
                        item.attempts += 1
                        remaining.append(item)
                    }
                case .submitTicket:
                    let bodyData = item.payloadJson.data(using: .utf8) ?? Data()
                    let (data, status) = try await performSignedRequest(
                        path: "/api/v1/support/tickets",
                        method: "POST",
                        body: bodyData,
                        platform: platform,
                        bearerToken: sessionNow.accessToken
                    )
                    if status == 200,
                       let json = try? JSONSerialization.jsonObject(with: data) as? [String: Any],
                       let ticketMap = json["ticket"] as? [String: Any],
                       let tid = ticketMap["ticket_id"] as? String {
                        let synced = CachedAppleSupportTicket(
                            ticketId: tid,
                            kind: (ticketMap["kind"] as? String) ?? "help",
                            category: (ticketMap["category"] as? String) ?? "other",
                            subject: (ticketMap["subject"] as? String) ?? "",
                            details: (ticketMap["details"] as? String) ?? "",
                            status: (ticketMap["status"] as? String) ?? "open",
                            createdAtEpoch: (ticketMap["created_at_epoch"] as? NSNumber)?.int64Value ?? item.createdAtEpoch,
                            pendingUpload: false
                        )
                        var currentTickets = KeychainVault.shared.loadCachedSupportTickets()
                        currentTickets.removeAll { $0.ticketId == item.targetId || $0.ticketId == synced.ticketId }
                        KeychainVault.shared.saveCachedSupportTickets(Array(([synced] + currentTickets).prefix(50)))
                    } else if status == 401 || status == 403 {
                        KeychainVault.shared.clearTokens()
                        return .sessionRevoked
                    } else if status >= 500 {
                        sawTransientFailure = true
                        item.attempts += 1
                        remaining.append(item)
                    }
                }
            } catch TelefamApiError.sessionRevoked {
                return .sessionRevoked
            } catch TelefamApiError.networkUnreachable {
                sawTransientFailure = true
                item.attempts += 1
                remaining.append(item)
            } catch {
                if item.attempts < 5 {
                    item.attempts += 1
                    remaining.append(item)
                }
            }
        }

        KeychainVault.shared.savePendingSyncQueue(remaining)
        onSessionUpdatedInBackground?(sessionNow)
        if !remaining.isEmpty {
            scheduleBackgroundSyncIfNeeded()
            return .retryLater
        }
        return .completed
    }

    func resolveMediaUrl(_ relativeOrFull: String) -> String {
        guard !relativeOrFull.isEmpty else { return "" }
        if relativeOrFull.hasPrefix("http://") || relativeOrFull.hasPrefix("https://") {
            return relativeOrFull
        }
        let clean = relativeOrFull.hasPrefix("/") ? String(relativeOrFull.dropFirst()) : relativeOrFull
        return baseUrl.appendingPathComponent(clean).absoluteString
    }

    func downloadAuthenticatedMediaData(remoteUrl: String, platform: String) async -> Data? {
        let resolved = resolveMediaUrl(remoteUrl)
        guard !resolved.isEmpty,
              let token = KeychainVault.shared.loadAccessToken(),
              let url = URL(string: resolved) else { return nil }
        let path = url.path
        let (deviceId, secret) = KeychainVault.shared.stableDeviceIdentity()
        let ts = String(Int64(Date().timeIntervalSince1970))
        let nonce = randomNonce()
        let sig = TelefamCoreBridge.signEnvelope(
            withMethod: "GET",
            path: path,
            timestampSec: ts,
            nonce: nonce,
            deviceId: deviceId,
            bodyData: Data(),
            secret: secret
        )
        var req = URLRequest(url: url)
        req.httpMethod = "GET"
        req.setValue(platform, forHTTPHeaderField: "X-Platform")
        req.setValue(deviceId, forHTTPHeaderField: "X-Device-Id")
        req.setValue(ts, forHTTPHeaderField: "X-Telefam-Timestamp")
        req.setValue(nonce, forHTTPHeaderField: "X-Telefam-Nonce")
        req.setValue(sig, forHTTPHeaderField: "X-Telefam-Signature")
        req.setValue("Bearer \(token)", forHTTPHeaderField: "Authorization")

        guard let (data, resp) = try? await session.data(for: req),
              (resp as? HTTPURLResponse)?.statusCode == 200 else {
            return nil
        }
        return data
    }

    func scheduleBackgroundSyncIfNeeded() {
        #if os(iOS) && canImport(BackgroundTasks)
        guard !KeychainVault.shared.loadPendingSyncQueue().isEmpty else { return }
        let request = BGAppRefreshTaskRequest(identifier: Self.bgTaskIdentifier)
        request.earliestBeginDate = Date(timeIntervalSinceNow: 15)
        try? BGTaskScheduler.shared.submit(request)
        #endif
    }

    func fetchCommunityMembers(
        tab: String,
        rawQuery: String,
        sort: String,
        limit: Int = 60,
        offset: Int = 0,
        platform: String
    ) async throws -> [CachedAppleCommunityMember] {
        guard let current = KeychainVault.shared.loadSession() else {
            throw TelefamApiError.sessionRevoked
        }
        guard hasNetworkPath else {
            throw TelefamApiError.networkUnreachable
        }

        let activeSession = (try? await verifyOrRefreshSession(platform: platform)) ?? current
        let cleanQuery = TelefamCoreBridge.sanitizeCommunityQuery(rawQuery)
        let queryItems = [
            URLQueryItem(name: "tab", value: tab),
            URLQueryItem(name: "q", value: cleanQuery),
            URLQueryItem(name: "sort", value: sort),
            URLQueryItem(name: "limit", value: String(limit)),
            URLQueryItem(name: "offset", value: String(offset))
        ]

        let (data, status) = try await performSignedRequest(
            path: "/api/v1/community/users",
            method: "GET",
            body: Data(),
            platform: platform,
            bearerToken: activeSession.accessToken,
            queryItems: queryItems
        )

        if status == 200,
           let json = try? JSONSerialization.jsonObject(with: data) as? [String: Any],
           let rawUsers = json["users"] as? [[String: Any]] {
            let members = rawUsers.compactMap { item -> CachedAppleCommunityMember? in
                guard let uid = item["user_id"] as? String else { return nil }
                let displayName = (item["display_name"] as? String).flatMap { $0.isEmpty ? nil : $0 } ?? "telefamuser"
                let username = (item["username"] as? String).flatMap { $0.isEmpty ? nil : $0 } ?? "telefamuser"
                let avatarRaw = (item["avatar_url"] as? String) ?? ""
                return CachedAppleCommunityMember(
                    userId: uid,
                    displayName: displayName,
                    username: username,
                    avatarUrl: resolveMediaUrl(avatarRaw),
                    iFollow: (item["i_follow"] as? Bool) ?? false,
                    followsMe: (item["follows_me"] as? Bool) ?? false
                )
            }
            if cleanQuery.isEmpty && offset == 0 {
                KeychainVault.shared.saveCachedCommunity(tab: tab, members: members)
            }
            return members
        }

        if status == 401 || status == 403 {
            KeychainVault.shared.clearTokens()
            throw TelefamApiError.sessionRevoked
        }

        throw TelefamApiError.message(
            TelefamCoreBridge.sanitizeError(withIsRelease: isReleaseBuild, isUnreachable: false, httpStatus: status, rawMessage: "Unable to load community")
        )
    }

    func toggleCommunityFollow(
        targetUserId: String,
        currentlyFollowing: Bool,
        platform: String
    ) async throws -> (iFollow: Bool, followsMe: Bool, ownerFollowingCount: Int) {
        guard let current = KeychainVault.shared.loadSession() else {
            throw TelefamApiError.sessionRevoked
        }

        let nowMs = Int64(Date().timeIntervalSince1970 * 1000.0)
        guard KeychainVault.shared.checkAndRecordFollowTap(nowMs: nowMs) else {
            throw TelefamApiError.message(
                TelefamCoreBridge.sanitizeError(withIsRelease: isReleaseBuild, isUnreachable: false, httpStatus: 429, rawMessage: "rate_limit_or_risk_blocked")
            )
        }

        guard hasNetworkPath else {
            throw TelefamApiError.networkUnreachable
        }

        let activeSession = (try? await verifyOrRefreshSession(platform: platform)) ?? current
        let action = currentlyFollowing ? "unfollow" : "follow"
        let body = try JSONSerialization.data(withJSONObject: [
            "target_user_id": targetUserId,
            "action": action
        ])

        let (data, status) = try await performSignedRequest(
            path: "/api/v1/community/follow",
            method: "POST",
            body: body,
            platform: platform,
            bearerToken: activeSession.accessToken
        )

        if status == 200, let json = try? JSONSerialization.jsonObject(with: data) as? [String: Any] {
            let iFollow = (json["i_follow"] as? Bool) ?? !currentlyFollowing
            let followsMe = (json["follows_me"] as? Bool) ?? false
            let ownerFollowingCount = (json["owner_following_count"] as? NSNumber)?.intValue ?? activeSession.followingCount
            KeychainVault.shared.updateMemberFollowStateInCache(targetUserId: targetUserId, iFollow: iFollow, followsMe: followsMe)
            let updatedSession = mergeProfileJson(["following_count": ownerFollowingCount], onto: activeSession)
            KeychainVault.shared.saveSession(updatedSession)
            onSessionUpdatedInBackground?(updatedSession)
            return (iFollow, followsMe, ownerFollowingCount)
        }

        if status == 429 {
            throw TelefamApiError.message(
                TelefamCoreBridge.sanitizeError(withIsRelease: isReleaseBuild, isUnreachable: false, httpStatus: 429, rawMessage: "rate_limit_or_risk_blocked")
            )
        }
        if status == 401 || status == 403 {
            KeychainVault.shared.clearTokens()
            throw TelefamApiError.sessionRevoked
        }
        throw TelefamApiError.message(
            TelefamCoreBridge.sanitizeError(withIsRelease: isReleaseBuild, isUnreachable: false, httpStatus: status, rawMessage: "rate_limit_or_risk_blocked")
        )
    }

    func fetchPublicProfile(lookup: String, platform: String) async throws -> CachedApplePublicProfile {
        guard let current = KeychainVault.shared.loadSession() else {
            throw TelefamApiError.sessionRevoked
        }
        guard hasNetworkPath else { throw TelefamApiError.networkUnreachable }

        let activeSession = (try? await verifyOrRefreshSession(platform: platform)) ?? current
        let clean = lookup.trimmingCharacters(in: .whitespacesAndNewlines).replacingOccurrences(of: "@", with: "")
        let encoded = clean.addingPercentEncoding(withAllowedCharacters: .urlPathAllowed) ?? clean
        let (data, status) = try await performSignedRequest(
            path: "/api/v1/profile/user/\(encoded)",
            method: "GET",
            body: Data(),
            platform: platform,
            bearerToken: activeSession.accessToken
        )

        if status == 200,
           let rawJson = try? JSONSerialization.jsonObject(with: data) as? [String: Any] {
            let json = (rawJson["profile"] as? [String: Any]) ?? rawJson
            if let uid = json["user_id"] as? String {
                let rawCovers = (json["cover_images"] as? [[String: Any]]) ?? []
                let covers: [CachedAppleCoverImage] = rawCovers.compactMap { item in
                    guard let mid = (item["id"] as? String) ?? (item["media_id"] as? String) else { return nil }
                    return CachedAppleCoverImage(
                        id: mid,
                        remoteUrl: resolveMediaUrl((item["url"] as? String) ?? ""),
                        localPath: "",
                        fingerprintSha256: (item["fingerprint_sha256"] as? String) ?? "",
                        sortOrder: (item["sort_order"] as? NSNumber)?.intValue ?? 0,
                        pendingUpload: false
                    )
                }
                let profile = CachedApplePublicProfile(
                    userId: uid,
                    displayName: (json["display_name"] as? String).flatMap { $0.isEmpty ? nil : $0 } ?? "telefamuser",
                    username: (json["username"] as? String).flatMap { $0.isEmpty ? nil : $0 } ?? "telefamuser",
                    customNickname: (json["custom_nickname"] as? String) ?? "",
                    bio: (json["bio"] as? String) ?? "",
                    countryIso: (json["country_iso"] as? String) ?? "",
                    avatarUrl: resolveMediaUrl((json["avatar_url"] as? String) ?? ""),
                    coverImages: covers,
                    followersCount: (json["followers_count"] as? NSNumber)?.intValue ?? 0,
                    followingCount: (json["following_count"] as? NSNumber)?.intValue ?? 0,
                    subscribersCount: (json["subscribers_count"] as? NSNumber)?.intValue ?? 0,
                    privacyShowFollowers: (json["privacy_show_followers"] as? Bool) ?? true,
                    privacyShowFollowing: (json["privacy_show_following"] as? Bool) ?? true,
                    privacyShowSubscribers: (json["privacy_show_subscribers"] as? Bool) ?? true,
                    iFollow: (json["i_follow"] as? Bool) ?? false,
                    followsMe: (json["follows_me"] as? Bool) ?? false,
                    isSelf: (json["is_self"] as? Bool) ?? false,
                    cachedAtEpoch: Int64(Date().timeIntervalSince1970)
                )
                KeychainVault.shared.saveCachedPublicProfile(profile)
                return profile
            }
        }
        if status == 401 || status == 403 {
            KeychainVault.shared.clearTokens()
            throw TelefamApiError.sessionRevoked
        }
        throw TelefamApiError.message(
            TelefamCoreBridge.sanitizeError(withIsRelease: isReleaseBuild, isUnreachable: false, httpStatus: status, rawMessage: "Profile unavailable")
        )
    }

    func fetchProfileConnections(
        targetUserId: String,
        kind: String,
        platform: String
    ) async throws -> (users: [CachedAppleCommunityMember], privacyRestricted: Bool) {
        guard let current = KeychainVault.shared.loadSession() else {
            throw TelefamApiError.sessionRevoked
        }
        guard hasNetworkPath else { throw TelefamApiError.networkUnreachable }

        let activeSession = (try? await verifyOrRefreshSession(platform: platform)) ?? current
        let (data, status) = try await performSignedRequest(
            path: "/api/v1/profile/user/\(targetUserId)/connections",
            method: "GET",
            body: Data(),
            platform: platform,
            bearerToken: activeSession.accessToken,
            queryItems: [URLQueryItem(name: "kind", value: kind), URLQueryItem(name: "limit", value: "80"), URLQueryItem(name: "offset", value: "0")]
        )

        if status == 200, let json = try? JSONSerialization.jsonObject(with: data) as? [String: Any] {
            let restricted = (json["privacy_restricted"] as? Bool) ?? false
            let rawUsers = (json["users"] as? [[String: Any]]) ?? []
            let list: [CachedAppleCommunityMember] = rawUsers.compactMap { item in
                guard let uid = item["user_id"] as? String else { return nil }
                return CachedAppleCommunityMember(
                    userId: uid,
                    displayName: (item["display_name"] as? String).flatMap { $0.isEmpty ? nil : $0 } ?? "telefamuser",
                    username: (item["username"] as? String).flatMap { $0.isEmpty ? nil : $0 } ?? "telefamuser",
                    avatarUrl: resolveMediaUrl((item["avatar_url"] as? String) ?? ""),
                    iFollow: (item["i_follow"] as? Bool) ?? false,
                    followsMe: (item["follows_me"] as? Bool) ?? false
                )
            }
            return (list, restricted)
        }
        if status == 403 {
            return ([], true)
        }
        if status == 401 {
            KeychainVault.shared.clearTokens()
            throw TelefamApiError.sessionRevoked
        }
        throw TelefamApiError.message(
            TelefamCoreBridge.sanitizeError(withIsRelease: isReleaseBuild, isUnreachable: false, httpStatus: status, rawMessage: "Unable to load list")
        )
    }

    func setUserNickname(targetUserId: String, nickname: String, platform: String) async throws -> String {
        guard let current = KeychainVault.shared.loadSession() else {
            throw TelefamApiError.sessionRevoked
        }
        guard hasNetworkPath else { throw TelefamApiError.networkUnreachable }

        let clean = TelefamCoreBridge.sanitizeNickname(nickname)
        let activeSession = (try? await verifyOrRefreshSession(platform: platform)) ?? current
        let body = try JSONSerialization.data(withJSONObject: ["target_user_id": targetUserId, "nickname": clean])
        let (data, status) = try await performSignedRequest(
            path: "/api/v1/profile/nickname",
            method: "PUT",
            body: body,
            platform: platform,
            bearerToken: activeSession.accessToken
        )

        if status == 200, let json = try? JSONSerialization.jsonObject(with: data) as? [String: Any] {
            let saved = (json["custom_nickname"] as? String) ?? (json["nickname"] as? String) ?? clean
            if let existing = KeychainVault.shared.loadCachedPublicProfile(lookup: targetUserId) {
                let updated = CachedApplePublicProfile(
                    userId: existing.userId,
                    displayName: existing.displayName,
                    username: existing.username,
                    customNickname: saved,
                    bio: existing.bio,
                    countryIso: existing.countryIso,
                    avatarUrl: existing.avatarUrl,
                    coverImages: existing.coverImages,
                    followersCount: existing.followersCount,
                    followingCount: existing.followingCount,
                    subscribersCount: existing.subscribersCount,
                    privacyShowFollowers: existing.privacyShowFollowers,
                    privacyShowFollowing: existing.privacyShowFollowing,
                    privacyShowSubscribers: existing.privacyShowSubscribers,
                    iFollow: existing.iFollow,
                    followsMe: existing.followsMe,
                    isSelf: existing.isSelf,
                    cachedAtEpoch: Int64(Date().timeIntervalSince1970)
                )
                KeychainVault.shared.saveCachedPublicProfile(updated)
            }
            return saved
        }
        if status == 401 || status == 403 {
            KeychainVault.shared.clearTokens()
            throw TelefamApiError.sessionRevoked
        }
        throw TelefamApiError.message(
            TelefamCoreBridge.sanitizeError(withIsRelease: isReleaseBuild, isUnreachable: false, httpStatus: status, rawMessage: "Unable to save nickname")
        )
    }

    func blockUser(
        targetUserId: String,
        displayName: String,
        username: String,
        avatarUrl: String,
        platform: String
    ) async throws {
        guard let current = KeychainVault.shared.loadSession() else {
            throw TelefamApiError.sessionRevoked
        }
        guard hasNetworkPath else { throw TelefamApiError.networkUnreachable }

        let activeSession = (try? await verifyOrRefreshSession(platform: platform)) ?? current
        let body = try JSONSerialization.data(withJSONObject: ["target_user_id": targetUserId])
        let (_, status) = try await performSignedRequest(
            path: "/api/v1/profile/block",
            method: "POST",
            body: body,
            platform: platform,
            bearerToken: activeSession.accessToken
        )

        if status == 200 {
            KeychainVault.shared.removeUserFromCaches(userId: targetUserId)
            var currentBlocked = KeychainVault.shared.loadCachedBlockedUsers().filter { $0.userId != targetUserId }
            currentBlocked.insert(
                CachedAppleBlockedUser(
                    userId: targetUserId,
                    displayName: displayName,
                    username: username,
                    avatarUrl: avatarUrl,
                    blockedAtEpoch: Int64(Date().timeIntervalSince1970)
                ),
                at: 0
            )
            KeychainVault.shared.saveCachedBlockedUsers(currentBlocked)
            return
        }
        if status == 401 || status == 403 {
            KeychainVault.shared.clearTokens()
            throw TelefamApiError.sessionRevoked
        }
        throw TelefamApiError.message(
            TelefamCoreBridge.sanitizeError(withIsRelease: isReleaseBuild, isUnreachable: false, httpStatus: status, rawMessage: "Block failed")
        )
    }

    func unblockUser(targetUserId: String, platform: String) async throws -> [CachedAppleBlockedUser] {
        guard let current = KeychainVault.shared.loadSession() else {
            throw TelefamApiError.sessionRevoked
        }
        guard hasNetworkPath else { throw TelefamApiError.networkUnreachable }

        let activeSession = (try? await verifyOrRefreshSession(platform: platform)) ?? current
        let (_, status) = try await performSignedRequest(
            path: "/api/v1/profile/block/\(targetUserId)",
            method: "DELETE",
            body: Data(),
            platform: platform,
            bearerToken: activeSession.accessToken
        )
        if status == 200 {
            let next = KeychainVault.shared.loadCachedBlockedUsers().filter { $0.userId != targetUserId }
            KeychainVault.shared.saveCachedBlockedUsers(next)
            return next
        }
        if status == 401 || status == 403 {
            KeychainVault.shared.clearTokens()
            throw TelefamApiError.sessionRevoked
        }
        throw TelefamApiError.message(
            TelefamCoreBridge.sanitizeError(withIsRelease: isReleaseBuild, isUnreachable: false, httpStatus: status, rawMessage: "Unblock failed")
        )
    }

    func fetchBlockedUsers(platform: String) async throws -> [CachedAppleBlockedUser] {
        guard let current = KeychainVault.shared.loadSession() else {
            throw TelefamApiError.sessionRevoked
        }
        guard hasNetworkPath else { throw TelefamApiError.networkUnreachable }

        let activeSession = (try? await verifyOrRefreshSession(platform: platform)) ?? current
        let (data, status) = try await performSignedRequest(
            path: "/api/v1/profile/blocked",
            method: "GET",
            body: Data(),
            platform: platform,
            bearerToken: activeSession.accessToken
        )
        if status == 200,
           let json = try? JSONSerialization.jsonObject(with: data) as? [String: Any],
           let rawList = (json["blocked_users"] as? [[String: Any]]) ?? (json["blocked"] as? [[String: Any]]) {
            let list: [CachedAppleBlockedUser] = rawList.compactMap { item in
                guard let uid = item["user_id"] as? String else { return nil }
                return CachedAppleBlockedUser(
                    userId: uid,
                    displayName: (item["display_name"] as? String).flatMap { $0.isEmpty ? nil : $0 } ?? "telefamuser",
                    username: (item["username"] as? String).flatMap { $0.isEmpty ? nil : $0 } ?? "telefamuser",
                    avatarUrl: resolveMediaUrl((item["avatar_url"] as? String) ?? ""),
                    blockedAtEpoch: (item["blocked_at_epoch"] as? NSNumber)?.int64Value ?? Int64(Date().timeIntervalSince1970)
                )
            }
            KeychainVault.shared.saveCachedBlockedUsers(list)
            return list
        }
        if status == 401 || status == 403 {
            KeychainVault.shared.clearTokens()
            throw TelefamApiError.sessionRevoked
        }
        throw TelefamApiError.message(
            TelefamCoreBridge.sanitizeError(withIsRelease: isReleaseBuild, isUnreachable: false, httpStatus: status, rawMessage: "Unable to load blocked list")
        )
    }

    func submitUserReport(targetUserId: String, category: String, details: String, platform: String) async throws {
        guard let current = KeychainVault.shared.loadSession() else {
            throw TelefamApiError.sessionRevoked
        }
        guard hasNetworkPath else { throw TelefamApiError.networkUnreachable }

        let validation = TelefamCoreBridge.validateReport(withCategory: category, details: details)
        guard validation.valid else {
            throw TelefamApiError.message("Invalid report input")
        }

        let activeSession = (try? await verifyOrRefreshSession(platform: platform)) ?? current
        let body = try JSONSerialization.data(withJSONObject: [
            "target_user_id": targetUserId,
            "category": validation.category,
            "details": validation.details
        ])
        let (_, status) = try await performSignedRequest(
            path: "/api/v1/profile/report",
            method: "POST",
            body: body,
            platform: platform,
            bearerToken: activeSession.accessToken
        )
        if status == 200 { return }
        if status == 401 || status == 403 {
            KeychainVault.shared.clearTokens()
            throw TelefamApiError.sessionRevoked
        }
        throw TelefamApiError.message(
            TelefamCoreBridge.sanitizeError(withIsRelease: isReleaseBuild, isUnreachable: false, httpStatus: status, rawMessage: "Report failed")
        )
    }

    func updatePrivacySettings(
        showFollowers: Bool,
        showFollowing: Bool,
        showSubscribers: Bool,
        platform: String
    ) async throws -> CachedAppleSession {
        guard let current = KeychainVault.shared.loadSession() else {
            throw TelefamApiError.sessionRevoked
        }
        var payload = current.toSettingsPayload()
        payload.privacyFollowersScope = showFollowers ? "anyone" : "nobody"
        payload.privacyFollowingScope = showFollowing ? "anyone" : "nobody"
        payload.privacySubscribersScope = showSubscribers ? "anyone" : "nobody"
        return try await updateAllSettingsOfflineFirst(settings: payload, platform: platform)
    }

    func uploadPostMedia(
        fileUrl: URL,
        mediaKind: String,
        declaredExt: String,
        mimeType: String,
        idempotencyKey: String,
        trimStartMs: Int64 = 0,
        trimEndMs: Int64 = 0,
        platform: String,
        onProgress: @escaping @Sendable (Double) -> Void
    ) async throws -> AppleMediaUploadResponse {
        guard hasNetworkPath else { throw TelefamApiError.networkUnreachable }
        guard let current = KeychainVault.shared.loadSession() else {
            throw TelefamApiError.sessionRevoked
        }
        let activeSession = (try? await verifyOrRefreshSession(platform: platform)) ?? current
        let path = "/api/v1/media/upload"
        let url = baseUrl.appendingPathComponent("api/v1/media/upload")

        var req = URLRequest(url: url)
        req.httpMethod = "POST"
        req.setValue(mimeType, forHTTPHeaderField: "Content-Type")
        req.setValue("application/json", forHTTPHeaderField: "Accept")
        req.setValue(platform, forHTTPHeaderField: "X-Platform")
        req.setValue(mediaKind, forHTTPHeaderField: "X-Media-Kind")
        req.setValue(declaredExt, forHTTPHeaderField: "X-Media-Ext")
        req.setValue(idempotencyKey, forHTTPHeaderField: "X-Idempotency-Key")
        req.setValue(String(trimStartMs), forHTTPHeaderField: "X-Trim-Start-Ms")
        req.setValue(String(trimEndMs), forHTTPHeaderField: "X-Trim-End-Ms")
        req.setValue("Bearer \(activeSession.accessToken)", forHTTPHeaderField: "Authorization")

        let (deviceId, secret) = KeychainVault.shared.stableDeviceIdentity()
        let ts = String(Int64(Date().timeIntervalSince1970))
        let nonce = randomNonce()
        // Sign metadata envelope with empty body digest for /api/v1/media/upload so 200 MB never buffers in RAM
        let sig = TelefamCoreBridge.signEnvelope(
            withMethod: "POST",
            path: path,
            timestampSec: ts,
            nonce: nonce,
            deviceId: deviceId,
            bodyData: Data(),
            secret: secret
        )
        req.setValue(deviceId, forHTTPHeaderField: "X-Device-Id")
        req.setValue(ts, forHTTPHeaderField: "X-Telefam-Timestamp")
        req.setValue(nonce, forHTTPHeaderField: "X-Telefam-Nonce")
        req.setValue(sig, forHTTPHeaderField: "X-Telefam-Signature")

        let delegate = TelefamUploadProgressDelegate(onProgress: onProgress)
        do {
            let (data, response) = try await uploadSession.upload(for: req, fromFile: fileUrl, delegate: delegate)
            let status = (response as? HTTPURLResponse)?.statusCode ?? 500
            if status == 200,
               let json = try? JSONSerialization.jsonObject(with: data) as? [String: Any],
               let assetId = json["asset_id"] as? String {
                onProgress(1.0)
                return AppleMediaUploadResponse(
                    assetId: assetId,
                    kind: (json["kind"] as? String) ?? mediaKind,
                    status: (json["status"] as? String) ?? "uploaded",
                    fingerprintSha256: (json["fingerprint_sha256"] as? String) ?? "",
                    dHash64: (json["dhash64"] as? String) ?? "",
                    pHash64: (json["phash64"] as? String) ?? "",
                    reusedExisting: (json["reused_existing"] as? Bool) ?? false
                )
            }
            if status == 401 || status == 403 {
                KeychainVault.shared.clearTokens()
                throw TelefamApiError.sessionRevoked
            }
            throw TelefamApiError.message(
                TelefamCoreBridge.sanitizeError(withIsRelease: isReleaseBuild, isUnreachable: false, httpStatus: status, rawMessage: "Media upload failed")
            )
        } catch let apiErr as TelefamApiError {
            throw apiErr
        } catch let urlErr as URLError {
            let unreachableCodes: Set<URLError.Code> = [
                .notConnectedToInternet, .networkConnectionLost,
                .cannotFindHost, .cannotConnectToHost, .timedOut, .dnsLookupFailed
            ]
            if unreachableCodes.contains(urlErr.code) {
                throw TelefamApiError.networkUnreachable
            }
            throw TelefamApiError.message(
                TelefamCoreBridge.sanitizeError(withIsRelease: isReleaseBuild, isUnreachable: false, httpStatus: 0, rawMessage: urlErr.localizedDescription)
            )
        }
    }

    func createPost(
        text: String,
        description: String,
        hashtags: [String],
        audience: String,
        fontId: String,
        fontSizeSp: Int,
        textColorHex: String,
        isBold: Bool,
        isItalic: Bool,
        isUnderline: Bool,
        backgroundId: String,
        trimStartMs: Int64,
        trimEndMs: Int64,
        attachments: [ApplePostAttachmentPayload],
        platform: String
    ) async throws -> AppleCreatePostResponse {
        guard hasNetworkPath else { throw TelefamApiError.networkUnreachable }
        guard let current = KeychainVault.shared.loadSession() else {
            throw TelefamApiError.sessionRevoked
        }
        let activeSession = (try? await verifyOrRefreshSession(platform: platform)) ?? current
        let attList: [[String: Any]] = attachments.map { item in
            [
                "asset_id": item.assetId,
                "thumbnail_asset_id": item.thumbnailAssetId,
                "selected_thumb_index": item.selectedThumbIndex,
                "caption": item.caption
            ]
        }
        let bodyObj: [String: Any] = [
            "text": text,
            "description": description,
            "hashtags": hashtags,
            "audience": audience,
            "font_id": fontId,
            "font_size_sp": fontSizeSp,
            "text_color_hex": textColorHex,
            "is_bold": isBold,
            "is_italic": isItalic,
            "is_underline": isUnderline,
            "background_id": backgroundId,
            "trim_start_ms": trimStartMs,
            "trim_end_ms": trimEndMs,
            "attachments": attList
        ]
        let bodyData = try JSONSerialization.data(withJSONObject: bodyObj)
        let (data, status) = try await performSignedRequest(
            path: "/api/v1/posts",
            method: "POST",
            body: bodyData,
            platform: platform,
            bearerToken: activeSession.accessToken
        )
        if (status == 200 || status == 201),
           let json = try? JSONSerialization.jsonObject(with: data) as? [String: Any],
           let postId = json["post_id"] as? String {
            return AppleCreatePostResponse(
                postId: postId,
                stage: (json["stage"] as? String) ?? "processing",
                progressPct: (json["progress_pct"] as? NSNumber)?.intValue ?? 0,
                failureCode: (json["failure_code"] as? String) ?? ""
            )
        }
        if status == 401 || status == 403 {
            KeychainVault.shared.clearTokens()
            throw TelefamApiError.sessionRevoked
        }
        throw TelefamApiError.message(
            TelefamCoreBridge.sanitizeError(withIsRelease: isReleaseBuild, isUnreachable: false, httpStatus: status, rawMessage: "Post creation failed")
        )
    }

    func getPostStatus(postId: String, platform: String) async throws -> ApplePostStatusResponse {
        guard hasNetworkPath else { throw TelefamApiError.networkUnreachable }
        guard let current = KeychainVault.shared.loadSession() else {
            throw TelefamApiError.sessionRevoked
        }
        let (data, status) = try await performSignedRequest(
            path: "/api/v1/posts/\(postId)/status",
            method: "GET",
            body: Data(),
            platform: platform,
            bearerToken: current.accessToken
        )
        if status == 200,
           let json = try? JSONSerialization.jsonObject(with: data) as? [String: Any] {
            return ApplePostStatusResponse(
                postId: (json["post_id"] as? String) ?? postId,
                stage: (json["stage"] as? String) ?? "processing",
                progressPct: (json["progress_pct"] as? NSNumber)?.intValue ?? 0,
                failureCode: (json["failure_code"] as? String) ?? ""
            )
        }
        if status == 401 || status == 403 {
            KeychainVault.shared.clearTokens()
            throw TelefamApiError.sessionRevoked
        }
        throw TelefamApiError.message(
            TelefamCoreBridge.sanitizeError(withIsReleaseBuild: isReleaseBuild, isUnreachable: false, httpStatus: status, rawMessage: "Post status failed")
        )
    }

    func logout(platform: String) async {
        if let token = KeychainVault.shared.loadAccessToken() {
            _ = try? await performSignedRequest(
                path: "/api/v1/auth/logout",
                method: "POST",
                body: Data(),
                platform: platform,
                bearerToken: token
            )
        }
        KeychainVault.shared.clearTokens()
    }

    private func enqueueAndScheduleBg(_ action: PendingAppleSyncAction) {
        KeychainVault.shared.enqueueSyncAction(action)
        scheduleBackgroundSyncIfNeeded()
    }

    private func performMediaUpload(
        fileUrl: URL,
        fingerprintSha256: String,
        isAvatar: Bool,
        localTempId: String,
        platform: String,
        current: CachedAppleSession
    ) async throws -> CachedAppleSession {
        let bytes = try Data(contentsOf: fileUrl)
        guard bytes.count <= 10 * 1024 * 1024 else {
            throw TelefamApiError.message("Max 10 MB per photo")
        }
        let path = isAvatar ? "/api/v1/profile/media/avatar" : "/api/v1/profile/media/cover"
        let (data, status) = try await performSignedRequest(
            path: path,
            method: "POST",
            body: bytes,
            platform: platform,
            bearerToken: current.accessToken,
            contentType: "image/jpeg",
            extraHeaders: [
                "X-Media-Ext": "jpg",
                "X-Media-Fingerprint": fingerprintSha256
            ]
        )
        if status == 200, let json = try? JSONSerialization.jsonObject(with: data) as? [String: Any] {
            var cleanedCovers = current.coverImages
            if !isAvatar && !localTempId.isEmpty {
                cleanedCovers.removeAll { $0.id == localTempId }
            }
            let base = current.withMediaUpdate(
                localAvatarPath: current.localAvatarPath,
                avatarFingerprint: current.avatarFingerprint,
                coverImages: cleanedCovers,
                pendingAvatarUpload: isAvatar ? false : current.pendingAvatarUpload
            )
            let merged = mergeProfileJson((json["profile"] as? [String: Any]) ?? json, onto: base)
            KeychainVault.shared.saveSession(merged)
            return merged
        }
        if status == 401 || status == 403 {
            KeychainVault.shared.clearTokens()
            throw TelefamApiError.sessionRevoked
        }
        throw TelefamApiError.message(
            TelefamCoreBridge.sanitizeError(withIsRelease: isReleaseBuild, isUnreachable: false, httpStatus: status, rawMessage: "Media upload failed")
        )
    }

    private func handleSessionResponse(
        data: Data,
        status: Int,
        fallbackPhone: String,
        defaultMethod: String = "phone"
    ) throws -> CachedAppleSession {
        try handleSessionResponseWithRecovery(data: data, status: status, fallbackPhone: fallbackPhone, defaultMethod: defaultMethod).session
    }

    private func handleSessionResponseWithRecovery(
        data: Data,
        status: Int,
        fallbackPhone: String,
        defaultMethod: String = "phone"
    ) throws -> (session: CachedAppleSession, accountRecovered: Bool) {
        let json = (try? JSONSerialization.jsonObject(with: data) as? [String: Any]) ?? [:]
        guard status == 200,
              let access = json["access_token"] as? String,
              let refresh = json["refresh_token"] as? String,
              let userId = json["user_id"] as? String else {
            throw TelefamApiError.message(
                TelefamCoreBridge.sanitizeError(withIsRelease: isReleaseBuild, isUnreachable: false, httpStatus: status, rawMessage: "Verification failed")
            )
        }
        let now = Int64(Date().timeIntervalSince1970)
        let expiresIn = (json["expires_in"] as? NSNumber)?.int64Value ?? 900
        let existing = KeychainVault.shared.loadSession()?.userId == userId ? KeychainVault.shared.loadSession() : nil

        let email = (json["email"] as? String) ?? existing?.email ?? ""
        let rawName = (json["display_name"] as? String) ?? existing?.displayName ?? ""
        let defaultName = TelefamCoreBridge.deriveDefaultDisplayName(withEmail: email, rawName: rawName)
        let method = ((json["auth_method"] as? String).flatMap { $0.isEmpty ? nil : $0 }) ?? existing?.authMethod ?? defaultMethod

        let seedSession = CachedAppleSession(
            accessToken: access,
            refreshToken: refresh,
            userId: userId,
            role: (json["role"] as? String) ?? "member",
            authMethod: method,
            phone: ((json["phone"] as? String).flatMap { $0.isEmpty ? nil : $0 }) ?? fallbackPhone,
            email: email,
            displayName: defaultName,
            username: ((json["username"] as? String).flatMap { $0.isEmpty ? nil : $0 }) ?? existing?.username ?? "telefamuser",
            bio: existing?.bio ?? "",
            countryIso: existing?.countryIso ?? AppleDeviceSignalDetector.detectCountryIsoSilently(),
            gender: existing?.gender ?? "prefer_not_to_say",
            dateOfBirth: existing?.dateOfBirth ?? "",
            phoneVerified: !fallbackPhone.isEmpty || (json["phone_verified"] as? Bool ?? false),
            avatarUrl: existing?.avatarUrl ?? "",
            localAvatarPath: existing?.localAvatarPath ?? "",
            avatarFingerprint: existing?.avatarFingerprint ?? "",
            followersCount: existing?.followersCount ?? 0,
            followingCount: existing?.followingCount ?? 0,
            subscribersCount: existing?.subscribersCount ?? 0,
            privacyShowFollowers: existing?.privacyShowFollowers ?? true,
            privacyShowFollowing: existing?.privacyShowFollowing ?? true,
            privacyShowSubscribers: existing?.privacyShowSubscribers ?? true,
            privateAccount: existing?.privateAccount ?? false,
            privacyViewProfile: existing?.privacyViewProfile ?? "anyone",
            privacyMessageRequest: existing?.privacyMessageRequest ?? "anyone",
            privacyCopyMessages: existing?.privacyCopyMessages ?? "anyone",
            privacyDownloadMedia: existing?.privacyDownloadMedia ?? "anyone",
            privacyForwardMessages: existing?.privacyForwardMessages ?? "anyone",
            privacyScreenshotChats: existing?.privacyScreenshotChats ?? "anyone",
            privacyFollowersScope: existing?.privacyFollowersScope ?? "anyone",
            privacyFollowingScope: existing?.privacyFollowingScope ?? "anyone",
            privacySubscribersScope: existing?.privacySubscribersScope ?? "anyone",
            privacyOnlineIndicator: existing?.privacyOnlineIndicator ?? true,
            privacyTypingIndicator: existing?.privacyTypingIndicator ?? true,
            privacyLastSeen: existing?.privacyLastSeen ?? "anyone",
            privacyReadReceipts: existing?.privacyReadReceipts ?? true,
            privacyDeliveryStatus: existing?.privacyDeliveryStatus ?? true,
            notifPush: existing?.notifPush ?? true,
            notifEmail: existing?.notifEmail ?? true,
            notifSms: existing?.notifSms ?? false,
            prefSuggestedContent: existing?.prefSuggestedContent ?? true,
            prefLanguage: existing?.prefLanguage ?? "en",
            prefVideoQuality: existing?.prefVideoQuality ?? "auto",
            coverImages: existing?.coverImages ?? [],
            pendingAvatarUpload: existing?.pendingAvatarUpload ?? false,
            accessExpiresAt: now + expiresIn
        )
        let merged = mergeProfileJson(json, onto: seedSession)
        KeychainVault.shared.saveSession(merged)
        let recovered = (json["account_recovered"] as? Bool) ?? false
        return (merged, recovered)
    }

    private func mergeProfileJson(_ json: [String: Any], onto base: CachedAppleSession) -> CachedAppleSession {
        let localPendingCovers = base.coverImages.filter { $0.pendingUpload }
        var serverCovers: [CachedAppleCoverImage] = []
        if let rawList = json["cover_images"] as? [[String: Any]] {
            serverCovers = rawList.compactMap { item in
                guard let id = (item["media_id"] as? String) ?? (item["id"] as? String) else { return nil }
                let existingLocal = base.coverImages.first(where: { $0.id == id })?.localPath ?? ""
                return CachedAppleCoverImage(
                    id: id,
                    remoteUrl: resolveMediaUrl((item["url"] as? String) ?? ""),
                    localPath: existingLocal,
                    fingerprintSha256: (item["fingerprint_sha256"] as? String) ?? "",
                    sortOrder: (item["sort_order"] as? NSNumber)?.intValue ?? 0,
                    pendingUpload: false
                )
            }
        } else {
            serverCovers = base.coverImages.filter { !$0.pendingUpload }
        }
        let mergedCovers = Array((serverCovers + localPendingCovers).prefix(5))

        let folScope = (json["privacy_followers_scope"] as? String) ?? base.privacyFollowersScope
        let fingScope = (json["privacy_following_scope"] as? String) ?? base.privacyFollowingScope
        let subsScope = (json["privacy_subscribers_scope"] as? String) ?? base.privacySubscribersScope

        return CachedAppleSession(
            accessToken: base.accessToken,
            refreshToken: base.refreshToken,
            userId: (json["user_id"] as? String) ?? base.userId,
            role: (json["role"] as? String) ?? base.role,
            authMethod: ((json["auth_method"] as? String).flatMap { $0.isEmpty ? nil : $0 }) ?? base.authMethod,
            phone: ((json["phone"] as? String).flatMap { $0.isEmpty ? nil : $0 }) ?? base.phone,
            email: ((json["email"] as? String).flatMap { $0.isEmpty ? nil : $0 }) ?? base.email,
            displayName: ((json["display_name"] as? String).flatMap { $0.isEmpty ? nil : $0 }) ?? base.displayName,
            username: ((json["username"] as? String).flatMap { $0.isEmpty ? nil : $0 }) ?? base.username,
            bio: (json["bio"] as? String) ?? base.bio,
            countryIso: ((json["country_iso"] as? String).flatMap { $0.isEmpty ? nil : $0 }) ?? base.countryIso,
            gender: ((json["gender"] as? String).flatMap { $0.isEmpty ? nil : $0 }) ?? base.gender,
            dateOfBirth: (json["date_of_birth"] as? String) ?? base.dateOfBirth,
            phoneVerified: (json["phone_verified"] as? Bool) ?? base.phoneVerified,
            avatarUrl: ((json["avatar_url"] as? String).flatMap { $0.isEmpty ? nil : resolveMediaUrl($0) }) ?? base.avatarUrl,
            localAvatarPath: base.localAvatarPath,
            avatarFingerprint: ((json["avatar_fingerprint"] as? String).flatMap { $0.isEmpty ? nil : $0 }) ?? base.avatarFingerprint,
            followersCount: (json["followers_count"] as? NSNumber)?.intValue ?? base.followersCount,
            followingCount: (json["following_count"] as? NSNumber)?.intValue ?? base.followingCount,
            subscribersCount: (json["subscribers_count"] as? NSNumber)?.intValue ?? base.subscribersCount,
            privacyShowFollowers: (json["privacy_show_followers"] as? Bool) ?? (folScope != "nobody"),
            privacyShowFollowing: (json["privacy_show_following"] as? Bool) ?? (fingScope != "nobody"),
            privacyShowSubscribers: (json["privacy_show_subscribers"] as? Bool) ?? (subsScope != "nobody"),
            privateAccount: (json["private_account"] as? Bool) ?? base.privateAccount,
            privacyViewProfile: (json["privacy_view_profile"] as? String) ?? base.privacyViewProfile,
            privacyMessageRequest: (json["privacy_message_request"] as? String) ?? base.privacyMessageRequest,
            privacyCopyMessages: (json["privacy_copy_messages"] as? String) ?? base.privacyCopyMessages,
            privacyDownloadMedia: (json["privacy_download_media"] as? String) ?? base.privacyDownloadMedia,
            privacyForwardMessages: (json["privacy_forward_messages"] as? String) ?? base.privacyForwardMessages,
            privacyScreenshotChats: (json["privacy_screenshot_chats"] as? String) ?? base.privacyScreenshotChats,
            privacyFollowersScope: folScope,
            privacyFollowingScope: fingScope,
            privacySubscribersScope: subsScope,
            privacyOnlineIndicator: (json["privacy_online_indicator"] as? Bool) ?? base.privacyOnlineIndicator,
            privacyTypingIndicator: (json["privacy_typing_indicator"] as? Bool) ?? base.privacyTypingIndicator,
            privacyLastSeen: (json["privacy_last_seen"] as? String) ?? base.privacyLastSeen,
            privacyReadReceipts: (json["privacy_read_receipts"] as? Bool) ?? base.privacyReadReceipts,
            privacyDeliveryStatus: (json["privacy_delivery_status"] as? Bool) ?? base.privacyDeliveryStatus,
            notifPush: (json["notif_push"] as? Bool) ?? base.notifPush,
            notifEmail: (json["notif_email"] as? Bool) ?? base.notifEmail,
            notifSms: (json["notif_sms"] as? Bool) ?? base.notifSms,
            prefSuggestedContent: (json["pref_suggested_content"] as? Bool) ?? base.prefSuggestedContent,
            prefLanguage: (json["pref_language"] as? String) ?? base.prefLanguage,
            prefVideoQuality: (json["pref_video_quality"] as? String) ?? base.prefVideoQuality,
            coverImages: mergedCovers,
            pendingAvatarUpload: base.pendingAvatarUpload,
            accessExpiresAt: base.accessExpiresAt
        )
    }

    private func performSignedRequest(
        path: String,
        method: String,
        body: Data,
        platform: String,
        bearerToken: String? = nil,
        contentType: String = "application/json",
        extraHeaders: [String: String] = [:],
        queryItems: [URLQueryItem] = []
    ) async throws -> (Data, Int) {
        guard hasNetworkPath else { throw TelefamApiError.networkUnreachable }
        let cleanPath = path.hasPrefix("/") ? String(path.dropFirst()) : path
        let baseEndpoint = baseUrl.appendingPathComponent(cleanPath)
        let url: URL
        if queryItems.isEmpty {
            url = baseEndpoint
        } else {
            var comps = URLComponents(url: baseEndpoint, resolvingAgainstBaseURL: false)
            comps?.queryItems = queryItems
            url = comps?.url ?? baseEndpoint
        }
        var req = URLRequest(url: url)
        req.httpMethod = method
        req.httpBody = body.isEmpty ? nil : body
        req.setValue(contentType, forHTTPHeaderField: "Content-Type")
        req.setValue("application/json", forHTTPHeaderField: "Accept")
        req.setValue(platform, forHTTPHeaderField: "X-Platform")

        let (deviceId, secret) = KeychainVault.shared.stableDeviceIdentity()
        let ts = String(Int64(Date().timeIntervalSince1970))
        let nonce = randomNonce()
        let sig = TelefamCoreBridge.signEnvelope(
            withMethod: method,
            path: path,
            timestampSec: ts,
            nonce: nonce,
            deviceId: deviceId,
            bodyData: body,
            secret: secret
        )

        req.setValue(deviceId, forHTTPHeaderField: "X-Device-Id")
        req.setValue(ts, forHTTPHeaderField: "X-Telefam-Timestamp")
        req.setValue(nonce, forHTTPHeaderField: "X-Telefam-Nonce")
        req.setValue(sig, forHTTPHeaderField: "X-Telefam-Signature")
        if let bearer = bearerToken {
            req.setValue("Bearer \(bearer)", forHTTPHeaderField: "Authorization")
        }
        for (k, v) in extraHeaders {
            req.setValue(v, forHTTPHeaderField: k)
        }

        do {
            let (data, response) = try await session.data(for: req)
            let status = (response as? HTTPURLResponse)?.statusCode ?? 500
            return (data, status)
        } catch let urlErr as URLError {
            let unreachableCodes: Set<URLError.Code> = [
                .notConnectedToInternet, .networkConnectionLost,
                .cannotFindHost, .cannotConnectToHost, .timedOut, .dnsLookupFailed
            ]
            if unreachableCodes.contains(urlErr.code) {
                throw TelefamApiError.networkUnreachable
            }
            throw TelefamApiError.message(
                TelefamCoreBridge.sanitizeError(withIsRelease: isReleaseBuild, isUnreachable: false, httpStatus: 0, rawMessage: urlErr.localizedDescription)
            )
        }
    }

    private func randomNonce() -> String {
        var bytes = [UInt8](repeating: 0, count: 16)
        _ = SecRandomCopyBytes(kSecRandomDefault, bytes.count, &bytes)
        return Data(bytes).base64EncodedString()
            .replacingOccurrences(of: "+", with: "-")
            .replacingOccurrences(of: "/", with: "_")
            .replacingOccurrences(of: "=", with: "")
    }
}

private extension CachedAppleSession {
    func withMediaUpdate(
        localAvatarPath: String,
        avatarFingerprint: String,
        coverImages: [CachedAppleCoverImage],
        pendingAvatarUpload: Bool
    ) -> CachedAppleSession {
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
            accessExpiresAt: accessExpiresAt
        )
    }
}

struct AppleMediaUploadResponse {
    let assetId: String
    let kind: String
    let status: String
    let fingerprintSha256: String
    let dHash64: String
    let pHash64: String
    let reusedExisting: Bool
}

struct ApplePostAttachmentPayload {
    let assetId: String
    let thumbnailAssetId: String
    let selectedThumbIndex: Int
    let caption: String
}

struct AppleCreatePostResponse {
    let postId: String
    let stage: String
    let progressPct: Int
    let failureCode: String
}

struct ApplePostStatusResponse {
    let postId: String
    let stage: String
    let progressPct: Int
    let failureCode: String
}

private final class TelefamUploadProgressDelegate: NSObject, URLSessionTaskDelegate, @unchecked Sendable {
    private let onProgress: @Sendable (Double) -> Void

    init(onProgress: @escaping @Sendable (Double) -> Void) {
        self.onProgress = onProgress
    }

    func urlSession(
        _ session: URLSession,
        task: URLSessionTask,
        didSendBodyData bytesSent: Int64,
        totalBytesSent: Int64,
        totalBytesExpectedToSend: Int64
    ) {
        guard totalBytesExpectedToSend > 0 else { return }
        let ratio = min(0.99, max(0.0, Double(totalBytesSent) / Double(totalBytesExpectedToSend)))
        onProgress(ratio)
    }
}

