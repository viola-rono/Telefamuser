package com.developersforrum.company.app.security

import android.annotation.SuppressLint
import android.content.Context
import android.provider.Settings
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.developersforrum.company.app.nativecore.NativeAuthEngine
import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.flow.first
import java.io.File
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

private val Context.secureAuthDataStore by preferencesDataStore(name = "telefam_secure_vault")

@JsonClass(generateAdapter = true)
data class CachedCoverImage(
    val id: String,
    val remoteUrl: String = "",
    val localPath: String = "",
    val fingerprintSha256: String = "",
    val pendingUpload: Boolean = false
)

@JsonClass(generateAdapter = true)
data class AccountSettingsPayload(
    @Json(name = "private_account") val privateAccount: Boolean = false,
    @Json(name = "privacy_view_profile") val privacyViewProfile: String = "anyone",
    @Json(name = "privacy_message_request") val privacyMessageRequest: String = "anyone",
    @Json(name = "privacy_copy_messages") val privacyCopyMessages: String = "anyone",
    @Json(name = "privacy_download_media") val privacyDownloadMedia: String = "anyone",
    @Json(name = "privacy_forward_messages") val privacyForwardMessages: String = "anyone",
    @Json(name = "privacy_screenshot_chats") val privacyScreenshotChats: String = "anyone",
    @Json(name = "privacy_followers_scope") val privacyFollowersScope: String = "anyone",
    @Json(name = "privacy_following_scope") val privacyFollowingScope: String = "anyone",
    @Json(name = "privacy_subscribers_scope") val privacySubscribersScope: String = "anyone",
    @Json(name = "privacy_online_indicator") val privacyOnlineIndicator: Boolean = true,
    @Json(name = "privacy_typing_indicator") val privacyTypingIndicator: Boolean = true,
    @Json(name = "privacy_last_seen") val privacyLastSeen: String = "anyone",
    @Json(name = "privacy_read_receipts") val privacyReadReceipts: Boolean = true,
    @Json(name = "privacy_delivery_status") val privacyDeliveryStatus: Boolean = true,
    @Json(name = "notif_push") val notifPush: Boolean = true,
    @Json(name = "notif_email") val notifEmail: Boolean = true,
    @Json(name = "notif_sms") val notifSms: Boolean = false,
    @Json(name = "pref_suggested_content") val prefSuggestedContent: Boolean = true,
    @Json(name = "pref_language") val prefLanguage: String = "en",
    @Json(name = "pref_video_quality") val prefVideoQuality: String = "auto"
)

@JsonClass(generateAdapter = true)
data class StoredSession(
    val accessToken: String,
    val refreshToken: String,
    val userId: String,
    val role: String,
    val authMethod: String = "phone",
    val phoneDisplay: String,
    val phoneVerified: Boolean = false,
    val email: String = "",
    val displayName: String = "",
    val username: String = "",
    val bio: String = "",
    val countryIso: String = "",
    val gender: String = "prefer_not_to_say",
    val dateOfBirth: String = "",
    val avatarUrl: String = "",
    val localAvatarPath: String = "",
    val coverImages: List<CachedCoverImage> = emptyList(),
    val followersCount: Int = 0,
    val followingCount: Int = 0,
    val subscribersCount: Int = 0,
    val privacyShowFollowers: Boolean = true,
    val privacyShowFollowing: Boolean = true,
    val privacyShowSubscribers: Boolean = true,
    val privateAccount: Boolean = false,
    val privacyViewProfile: String = "anyone",
    val privacyMessageRequest: String = "anyone",
    val privacyCopyMessages: String = "anyone",
    val privacyDownloadMedia: String = "anyone",
    val privacyForwardMessages: String = "anyone",
    val privacyScreenshotChats: String = "anyone",
    val privacyFollowersScope: String = "anyone",
    val privacyFollowingScope: String = "anyone",
    val privacySubscribersScope: String = "anyone",
    val privacyOnlineIndicator: Boolean = true,
    val privacyTypingIndicator: Boolean = true,
    val privacyLastSeen: String = "anyone",
    val privacyReadReceipts: Boolean = true,
    val privacyDeliveryStatus: Boolean = true,
    val notifPush: Boolean = true,
    val notifEmail: Boolean = true,
    val notifSms: Boolean = false,
    val prefSuggestedContent: Boolean = true,
    val prefLanguage: String = "en",
    val prefVideoQuality: String = "auto",
    val accessTokenExpiresAtEpoch: Long = 0L,
    val cachedAtEpoch: Long = 0L
) {
    fun toSettingsPayload(): AccountSettingsPayload = AccountSettingsPayload(
        privateAccount = privateAccount,
        privacyViewProfile = privacyViewProfile,
        privacyMessageRequest = privacyMessageRequest,
        privacyCopyMessages = privacyCopyMessages,
        privacyDownloadMedia = privacyDownloadMedia,
        privacyForwardMessages = privacyForwardMessages,
        privacyScreenshotChats = privacyScreenshotChats,
        privacyFollowersScope = privacyFollowersScope,
        privacyFollowingScope = privacyFollowingScope,
        privacySubscribersScope = privacySubscribersScope,
        privacyOnlineIndicator = privacyOnlineIndicator,
        privacyTypingIndicator = privacyTypingIndicator,
        privacyLastSeen = privacyLastSeen,
        privacyReadReceipts = privacyReadReceipts,
        privacyDeliveryStatus = privacyDeliveryStatus,
        notifPush = notifPush,
        notifEmail = notifEmail,
        notifSms = notifSms,
        prefSuggestedContent = prefSuggestedContent,
        prefLanguage = prefLanguage,
        prefVideoQuality = prefVideoQuality
    )
}

enum class PendingSyncType {
    UPDATE_PROFILE,
    UPLOAD_AVATAR,
    UPLOAD_COVER,
    DELETE_COVER,
    UPDATE_SETTINGS,
    SUBMIT_TICKET
}

@JsonClass(generateAdapter = true)
data class PendingSyncAction(
    val actionId: String,
    val type: PendingSyncType,
    val createdAtEpoch: Long,
    val displayName: String = "",
    val username: String = "",
    val countryIso: String = "",
    val gender: String = "prefer_not_to_say",
    val dateOfBirth: String = "",
    val bio: String = "",
    val localFilePath: String = "",
    val declaredExt: String = "jpg",
    val targetMediaId: String = "",
    val fingerprintSha256: String = "",
    val settingsSnapshot: AccountSettingsPayload? = null,
    val ticketKind: String = "",
    val ticketCategory: String = "",
    val ticketSubject: String = "",
    val ticketDetails: String = "",
    val localTicketId: String = ""
)

@JsonClass(generateAdapter = true)
data class CachedCommunityMember(
    val userId: String,
    val displayName: String,
    val username: String,
    val avatarUrl: String = "",
    val iFollow: Boolean = false,
    val followsMe: Boolean = false
)

@JsonClass(generateAdapter = true)
data class CachedPublicProfile(
    val userId: String,
    val displayName: String,
    val username: String,
    val customNickname: String = "",
    val bio: String = "",
    val countryIso: String = "",
    val avatarUrl: String = "",
    val coverImages: List<CachedCoverImage> = emptyList(),
    val followersCount: Int = 0,
    val followingCount: Int = 0,
    val subscribersCount: Int = 0,
    val privacyShowFollowers: Boolean = true,
    val privacyShowFollowing: Boolean = true,
    val privacyShowSubscribers: Boolean = true,
    val iFollow: Boolean = false,
    val followsMe: Boolean = false,
    val isSelf: Boolean = false,
    val cachedAtEpoch: Long = 0L
)

@JsonClass(generateAdapter = true)
data class CachedBlockedUser(
    val userId: String,
    val displayName: String,
    val username: String,
    val avatarUrl: String = "",
    val blockedAtEpoch: Long = 0L
)

@JsonClass(generateAdapter = true)
data class CachedSupportTicket(
    val ticketId: String,
    val kind: String,
    val category: String,
    val subject: String,
    val details: String,
    val status: String = "open",
    val createdAtEpoch: Long = 0L,
    val pendingUpload: Boolean = false
)

@JsonClass(generateAdapter = true)
data class SavedAccountSummary(
    val userId: String,
    val displayName: String,
    val username: String,
    val avatarUrl: String = "",
    val localAvatarPath: String = "",
    val authMethod: String = "phone",
    val phoneDisplay: String = "",
    val email: String = "",
    val isActive: Boolean = false
)

@JsonClass(generateAdapter = true)
data class AccountVaultSlot(
    val session: StoredSession,
    val pendingSyncQueue: List<PendingSyncAction> = emptyList(),
    val communityCache: Map<String, List<CachedCommunityMember>> = emptyMap(),
    val publicProfilesCache: Map<String, CachedPublicProfile> = emptyMap(),
    val blockedUsersCache: List<CachedBlockedUser> = emptyList(),
    val supportTicketsCache: List<CachedSupportTicket> = emptyList()
)

@JsonClass(generateAdapter = true)
data class MultiAccountVaultEnvelope(
    val activeUserId: String? = null,
    val accounts: List<AccountVaultSlot> = emptyList()
)

data class PersistedRateLimit(
    val resendAvailableAtEpoch: Long = 0L,
    val hourlyLockUntilEpoch: Long = 0L,
    val attemptsInWindow: Int = 0
)

class KeystoreVault(private val context: Context) {

    private val moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
    private val envelopeAdapter = moshi.adapter(MultiAccountVaultEnvelope::class.java)
    private val sessionAdapter = moshi.adapter(StoredSession::class.java)
    private val queueType = Types.newParameterizedType(List::class.java, PendingSyncAction::class.java)
    private val queueAdapter = moshi.adapter<List<PendingSyncAction>>(queueType)
    private val communityType = Types.newParameterizedType(List::class.java, CachedCommunityMember::class.java)
    private val communityMapType = Types.newParameterizedType(Map::class.java, String::class.java, communityType)
    private val communityMapAdapter = moshi.adapter<Map<String, List<CachedCommunityMember>>>(communityMapType)
    private val longListType = Types.newParameterizedType(List::class.java, Long::class.javaObjectType)
    private val longListAdapter = moshi.adapter<List<Long>>(longListType)
    private val publicProfileMapType = Types.newParameterizedType(Map::class.java, String::class.java, CachedPublicProfile::class.java)
    private val publicProfileMapAdapter = moshi.adapter<Map<String, CachedPublicProfile>>(publicProfileMapType)
    private val blockedListType = Types.newParameterizedType(List::class.java, CachedBlockedUser::class.java)
    private val blockedListAdapter = moshi.adapter<List<CachedBlockedUser>>(blockedListType)

    companion object {
        private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
        private const val KEY_ALIAS = "telefam_aes256_gcm_master"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_IV_BYTES = 12
        private const val GCM_TAG_BITS = 128

        private val KEY_INSTALL_SECRET = stringPreferencesKey("enc_install_secret")
        private val KEY_ACCOUNTS_ENVELOPE = stringPreferencesKey("enc_accounts_envelope_v1")
        // Legacy keys kept only for one-time transparent migration
        private val KEY_SESSION_BLOB = stringPreferencesKey("enc_session_json_v2")
        private val KEY_PENDING_SYNC_QUEUE = stringPreferencesKey("enc_pending_sync_queue_v1")
        private val KEY_COMMUNITY_CACHE = stringPreferencesKey("enc_community_cache_v1")
        private val KEY_FOLLOW_BURST_LOG = stringPreferencesKey("enc_follow_burst_log_v1")
        private val KEY_PUBLIC_PROFILES_CACHE = stringPreferencesKey("enc_public_profiles_cache_v1")
        private val KEY_BLOCKED_USERS_CACHE = stringPreferencesKey("enc_blocked_users_cache_v1")
        private val KEY_RESEND_AT = longPreferencesKey("rl_resend_at")
        private val KEY_HOURLY_LOCK = longPreferencesKey("rl_hourly_lock")
        private val KEY_ATTEMPTS = intPreferencesKey("rl_attempts")
    }

    private fun getOrCreateMasterKey(): SecretKey {
        val keyStore = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setRandomizedEncryptionRequired(true)
            .build()

        val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }

    private fun encrypt(plainText: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateMasterKey())
        val iv = cipher.iv
        val cipherBytes = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
        val combined = ByteArray(iv.size + cipherBytes.size)
        System.arraycopy(iv, 0, combined, 0, iv.size)
        System.arraycopy(cipherBytes, 0, combined, iv.size, cipherBytes.size)
        return Base64.encodeToString(combined, Base64.NO_WRAP)
    }

    private fun decrypt(encoded: String): String? {
        return try {
            val combined = Base64.decode(encoded, Base64.NO_WRAP)
            if (combined.size <= GCM_IV_BYTES) return null
            val iv = combined.copyOfRange(0, GCM_IV_BYTES)
            val cipherBytes = combined.copyOfRange(GCM_IV_BYTES, combined.size)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateMasterKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
            String(cipher.doFinal(cipherBytes), Charsets.UTF_8)
        } catch (_: Exception) {
            null
        }
    }

    fun privateMediaDir(userId: String? = null): File {
        val safeUser = userId?.replace(Regex("[^a-zA-Z0-9_-]"), "").orEmpty().ifBlank { "shared" }
        return File(File(context.filesDir, "telefam_media_cache"), safeUser).apply {
            if (!exists()) mkdirs()
        }
    }

    @SuppressLint("HardwareIds")
    suspend fun getOrCreateStableDeviceId(): Pair<String, String> {
        val androidId = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ANDROID_ID
        ).orEmpty()

        val prefs = context.secureAuthDataStore.data.first()
        var secret = prefs[KEY_INSTALL_SECRET]?.let { decrypt(it) }
        if (secret.isNullOrBlank()) {
            val bytes = ByteArray(32)
            SecureRandom().nextBytes(bytes)
            secret = Base64.encodeToString(bytes, Base64.NO_WRAP or Base64.URL_SAFE or Base64.NO_PADDING)
            val encryptedSecret = encrypt(secret)
            context.secureAuthDataStore.edit { it[KEY_INSTALL_SECRET] = encryptedSecret }
        }

        val stableId = NativeAuthEngine.deriveStableDeviceId(
            androidId = androidId,
            keystoreSecret = secret,
            packageName = context.packageName
        )
        return stableId to secret
    }

    private suspend fun loadEnvelope(): MultiAccountVaultEnvelope {
        val prefs = context.secureAuthDataStore.data.first()
        val rawEnvelope = prefs[KEY_ACCOUNTS_ENVELOPE]?.let(::decrypt)
        if (rawEnvelope != null) {
            val parsed = runCatching { envelopeAdapter.fromJson(rawEnvelope) }.getOrNull()
            if (parsed != null) return parsed
        }

        // Transparent migration from single-account keys
        val legacySessionRaw = prefs[KEY_SESSION_BLOB]?.let(::decrypt)
        val legacySession = legacySessionRaw?.let { runCatching { sessionAdapter.fromJson(it) }.getOrNull() }
        if (legacySession != null) {
            val queue = prefs[KEY_PENDING_SYNC_QUEUE]?.let(::decrypt)
                ?.let { runCatching { queueAdapter.fromJson(it) }.getOrNull() }.orEmpty()
            val community = prefs[KEY_COMMUNITY_CACHE]?.let(::decrypt)
                ?.let { runCatching { communityMapAdapter.fromJson(it) }.getOrNull() }.orEmpty()
            val publicProfiles = prefs[KEY_PUBLIC_PROFILES_CACHE]?.let(::decrypt)
                ?.let { runCatching { publicProfileMapAdapter.fromJson(it) }.getOrNull() }.orEmpty()
            val blocked = prefs[KEY_BLOCKED_USERS_CACHE]?.let(::decrypt)
                ?.let { runCatching { blockedListAdapter.fromJson(it) }.getOrNull() }.orEmpty()

            val migrated = MultiAccountVaultEnvelope(
                activeUserId = legacySession.userId,
                accounts = listOf(
                    AccountVaultSlot(
                        session = legacySession,
                        pendingSyncQueue = queue,
                        communityCache = community,
                        publicProfilesCache = publicProfiles,
                        blockedUsersCache = blocked
                    )
                )
            )
            saveEnvelope(migrated)
            context.secureAuthDataStore.edit { editPrefs ->
                editPrefs.remove(KEY_SESSION_BLOB)
                editPrefs.remove(KEY_PENDING_SYNC_QUEUE)
                editPrefs.remove(KEY_COMMUNITY_CACHE)
                editPrefs.remove(KEY_PUBLIC_PROFILES_CACHE)
                editPrefs.remove(KEY_BLOCKED_USERS_CACHE)
            }
            return migrated
        }
        return MultiAccountVaultEnvelope()
    }

    private suspend fun saveEnvelope(envelope: MultiAccountVaultEnvelope) {
        val encrypted = encrypt(envelopeAdapter.toJson(envelope))
        context.secureAuthDataStore.edit { prefs ->
            prefs[KEY_ACCOUNTS_ENVELOPE] = encrypted
        }
    }

    private suspend fun mutateActiveSlot(transform: (AccountVaultSlot) -> AccountVaultSlot) {
        val env = loadEnvelope()
        val activeId = env.activeUserId ?: return
        val updated = env.accounts.map { slot ->
            if (slot.session.userId == activeId) transform(slot) else slot
        }
        saveEnvelope(env.copy(accounts = updated))
    }

    private suspend fun activeSlot(): AccountVaultSlot? {
        val env = loadEnvelope()
        val activeId = env.activeUserId ?: return null
        return env.accounts.firstOrNull { it.session.userId == activeId }
    }

    suspend fun saveSession(session: StoredSession) {
        val env = loadEnvelope()
        val existingIdx = env.accounts.indexOfFirst { it.session.userId == session.userId }
        val nextAccounts = if (existingIdx >= 0) {
            env.accounts.toMutableList().apply {
                this[existingIdx] = this[existingIdx].copy(session = session)
            }
        } else {
            (env.accounts + AccountVaultSlot(session = session)).takeLast(8)
        }
        saveEnvelope(env.copy(activeUserId = session.userId, accounts = nextAccounts))
    }

    suspend fun loadSession(): StoredSession? = activeSlot()?.session

    suspend fun listSavedAccounts(): List<SavedAccountSummary> {
        val env = loadEnvelope()
        return env.accounts.map { slot ->
            val s = slot.session
            SavedAccountSummary(
                userId = s.userId,
                displayName = s.displayName.ifBlank { "telefamuser" },
                username = s.username.ifBlank { "telefamuser" },
                avatarUrl = s.avatarUrl,
                localAvatarPath = s.localAvatarPath,
                authMethod = s.authMethod,
                phoneDisplay = s.phoneDisplay,
                email = s.email,
                isActive = s.userId == env.activeUserId
            )
        }
    }

    suspend fun switchActiveAccount(targetUserId: String): StoredSession? {
        val env = loadEnvelope()
        val target = env.accounts.firstOrNull { it.session.userId == targetUserId } ?: return null
        saveEnvelope(env.copy(activeUserId = target.session.userId))
        return target.session
    }

    suspend fun suspendActiveSessionForAddAccount(): String? {
        val env = loadEnvelope()
        val prev = env.activeUserId
        if (prev != null) {
            saveEnvelope(env.copy(activeUserId = null))
        }
        return prev
    }

    suspend fun restoreActiveAccount(userId: String): StoredSession? {
        return switchActiveAccount(userId)
    }

    suspend fun removeSavedAccount(targetUserId: String): MultiAccountVaultEnvelope {
        val env = loadEnvelope()
        val remaining = env.accounts.filterNot { it.session.userId == targetUserId }
        val nextActive = when {
            env.activeUserId != targetUserId -> env.activeUserId
            else -> remaining.firstOrNull()?.session?.userId
        }
        val nextEnv = env.copy(activeUserId = nextActive, accounts = remaining)
        saveEnvelope(nextEnv)
        runCatching { privateMediaDir(targetUserId).deleteRecursively() }
        return nextEnv
    }

    suspend fun clearSession() {
        val env = loadEnvelope()
        val activeId = env.activeUserId
        if (activeId == null) {
            saveEnvelope(env.copy(activeUserId = null))
            return
        }
        val remaining = env.accounts.filterNot { it.session.userId == activeId }
        saveEnvelope(env.copy(activeUserId = null, accounts = remaining))
        runCatching { privateMediaDir(activeId).deleteRecursively() }
    }

    suspend fun loadPendingSyncQueue(): List<PendingSyncAction> = activeSlot()?.pendingSyncQueue.orEmpty()

    suspend fun savePendingSyncQueue(actions: List<PendingSyncAction>) {
        mutateActiveSlot { it.copy(pendingSyncQueue = actions) }
    }

    suspend fun enqueueSyncAction(action: PendingSyncAction) {
        val existing = loadPendingSyncQueue().toMutableList()
        when (action.type) {
            PendingSyncType.UPDATE_PROFILE -> existing.removeAll { it.type == PendingSyncType.UPDATE_PROFILE }
            PendingSyncType.UPLOAD_AVATAR -> existing.removeAll { it.type == PendingSyncType.UPLOAD_AVATAR }
            PendingSyncType.UPDATE_SETTINGS -> existing.removeAll { it.type == PendingSyncType.UPDATE_SETTINGS }
            else -> Unit
        }
        existing.add(action)
        savePendingSyncQueue(existing)
    }

    suspend fun saveRateLimit(state: PersistedRateLimit) {
        context.secureAuthDataStore.edit { prefs ->
            prefs[KEY_RESEND_AT] = state.resendAvailableAtEpoch
            prefs[KEY_HOURLY_LOCK] = state.hourlyLockUntilEpoch
            prefs[KEY_ATTEMPTS] = state.attemptsInWindow
        }
    }

    suspend fun loadRateLimit(): PersistedRateLimit {
        val prefs = context.secureAuthDataStore.data.first()
        return PersistedRateLimit(
            resendAvailableAtEpoch = prefs[KEY_RESEND_AT] ?: 0L,
            hourlyLockUntilEpoch = prefs[KEY_HOURLY_LOCK] ?: 0L,
            attemptsInWindow = prefs[KEY_ATTEMPTS] ?: 0
        )
    }

    suspend fun loadCachedCommunity(tab: String): List<CachedCommunityMember> {
        return activeSlot()?.communityCache?.get(tab).orEmpty()
    }

    suspend fun saveCachedCommunity(tab: String, members: List<CachedCommunityMember>) {
        mutateActiveSlot { slot ->
            val updated = slot.communityCache.toMutableMap().apply {
                this[tab] = members.take(120)
            }
            slot.copy(communityCache = updated)
        }
    }

    suspend fun updateMemberFollowStateInCache(targetUserId: String, iFollow: Boolean, followsMe: Boolean) {
        mutateActiveSlot { slot ->
            val allTabs = slot.communityCache.toMutableMap()
            if (allTabs.isEmpty()) return@mutateActiveSlot slot
            allTabs.keys.toList().forEach { key ->
                val currentList = allTabs[key].orEmpty()
                val updatedList = when (key) {
                    "following" -> {
                        val exists = currentList.any { it.userId == targetUserId }
                        if (iFollow) {
                            if (exists) {
                                currentList.map { if (it.userId == targetUserId) it.copy(iFollow = true, followsMe = followsMe) else it }
                            } else {
                                val fromAll = allTabs["all"].orEmpty().firstOrNull { it.userId == targetUserId }
                                    ?: allTabs["followers"].orEmpty().firstOrNull { it.userId == targetUserId }
                                if (fromAll != null) {
                                    listOf(fromAll.copy(iFollow = true, followsMe = followsMe)) + currentList
                                } else {
                                    currentList
                                }
                            }
                        } else {
                            currentList.filterNot { it.userId == targetUserId }
                        }
                    }
                    else -> currentList.map {
                        if (it.userId == targetUserId) it.copy(iFollow = iFollow, followsMe = followsMe) else it
                    }
                }
                allTabs[key] = updatedList
            }
            slot.copy(communityCache = allTabs)
        }
    }

    suspend fun checkAndRecordFollowTap(nowMs: Long): Boolean {
        val prefs = context.secureAuthDataStore.data.first()
        val raw = prefs[KEY_FOLLOW_BURST_LOG]?.let(::decrypt)
        val recent = raw?.let { runCatching { longListAdapter.fromJson(it) }.getOrNull() }
            .orEmpty()
            .filter { nowMs - it in 0L..60_000L }
            .sorted()

        val msSinceLast = recent.lastOrNull()?.let { nowMs - it } ?: 10_000L
        val risk = NativeAuthEngine.evaluateFollowBurst(
            tapsInLastMinute = recent.size,
            msSinceLastTap = msSinceLast
        )
        val next = (recent + nowMs).takeLast(20)
        val encrypted = encrypt(longListAdapter.toJson(next))
        context.secureAuthDataStore.edit { editPrefs ->
            editPrefs[KEY_FOLLOW_BURST_LOG] = encrypted
        }
        return risk.allowed
    }

    suspend fun removeUserFromCommunityCache(targetUserId: String) {
        mutateActiveSlot { slot ->
            val allTabs = slot.communityCache.mapValues { (_, list) ->
                list.filterNot { it.userId == targetUserId }
            }
            slot.copy(communityCache = allTabs)
        }
    }

    suspend fun loadCachedPublicProfile(targetLookup: String): CachedPublicProfile? {
        val key = targetLookup.trim().removePrefix("@").lowercase()
        if (key.isBlank()) return null
        val all = activeSlot()?.publicProfilesCache.orEmpty()
        return all[key] ?: all.values.firstOrNull {
            it.userId.equals(key, ignoreCase = true) || it.username.equals(key, ignoreCase = true)
        }
    }

    suspend fun saveCachedPublicProfile(profile: CachedPublicProfile) {
        mutateActiveSlot { slot ->
            val all = slot.publicProfilesCache.toMutableMap()
            all[profile.userId.lowercase()] = profile
            if (profile.username.isNotBlank()) {
                all[profile.username.lowercase()] = profile
            }
            val trimmed = if (all.size > 80) {
                all.entries.sortedByDescending { it.value.cachedAtEpoch }.take(80).associate { it.toPair() }
            } else {
                all
            }
            slot.copy(publicProfilesCache = trimmed)
        }
    }

    suspend fun removePublicProfileFromCache(targetUserId: String) {
        mutateActiveSlot { slot ->
            val all = slot.publicProfilesCache.toMutableMap()
            all.entries.removeAll { it.value.userId.equals(targetUserId, ignoreCase = true) }
            slot.copy(publicProfilesCache = all)
        }
    }

    suspend fun loadCachedBlockedUsers(): List<CachedBlockedUser> =
        activeSlot()?.blockedUsersCache.orEmpty()

    suspend fun saveCachedBlockedUsers(users: List<CachedBlockedUser>) {
        mutateActiveSlot { it.copy(blockedUsersCache = users.take(200)) }
    }

    suspend fun loadCachedSupportTickets(): List<CachedSupportTicket> =
        activeSlot()?.supportTicketsCache.orEmpty()

    suspend fun saveCachedSupportTickets(tickets: List<CachedSupportTicket>) {
        mutateActiveSlot { it.copy(supportTicketsCache = tickets.take(50)) }
    }
}
