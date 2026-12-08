package com.developersforrum.company.app.data.repository

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import com.developersforrum.company.app.BuildConfig
import com.developersforrum.company.app.data.remote.AuthSessionResponse
import com.developersforrum.company.app.data.remote.BlockUserRequest
import com.developersforrum.company.app.data.remote.CreateTicketRequest
import com.developersforrum.company.app.data.remote.DeleteAccountRequest
import com.developersforrum.company.app.data.remote.DeleteAccountResponse
import com.developersforrum.company.app.data.remote.FollowToggleRequest
import com.developersforrum.company.app.data.remote.GoogleVerifyRequest
import com.developersforrum.company.app.data.remote.NetworkClientFactory
import com.developersforrum.company.app.data.remote.NicknameUpdateRequest
import com.developersforrum.company.app.data.remote.OtpSendRequest
import com.developersforrum.company.app.data.remote.OtpSendResponse
import com.developersforrum.company.app.data.remote.OtpVerifyRequest
import com.developersforrum.company.app.data.remote.PrivacySettingsRequest
import com.developersforrum.company.app.data.remote.ProfileUpdateRequest
import com.developersforrum.company.app.data.remote.PublicProfileDto
import com.developersforrum.company.app.data.remote.RefreshRequest
import com.developersforrum.company.app.data.remote.ReportUserRequest
import com.developersforrum.company.app.data.remote.TelefamAuthApi
import com.developersforrum.company.app.data.remote.UserProfileResponse
import com.developersforrum.company.app.data.sync.ProfileSyncWorker
import com.developersforrum.company.app.data.sync.SessionSyncBus
import com.developersforrum.company.app.nativecore.FollowRelationshipState
import com.developersforrum.company.app.nativecore.NativeAuthEngine
import com.developersforrum.company.app.security.AccountSettingsPayload
import com.developersforrum.company.app.security.CachedBlockedUser
import com.developersforrum.company.app.security.CachedCommunityMember
import com.developersforrum.company.app.security.CachedCoverImage
import com.developersforrum.company.app.security.CachedPublicProfile
import com.developersforrum.company.app.security.CachedSupportTicket
import com.developersforrum.company.app.security.DeviceSignalDetector
import com.developersforrum.company.app.security.KeystoreVault
import com.developersforrum.company.app.security.PendingSyncAction
import com.developersforrum.company.app.security.PendingSyncType
import com.developersforrum.company.app.security.PersistedRateLimit
import com.developersforrum.company.app.security.SavedAccountSummary
import com.developersforrum.company.app.security.StoredSession
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.withContext
import android.net.Uri
import com.developersforrum.company.app.data.remote.CreatePostRequest
import com.developersforrum.company.app.data.remote.CreatePostResponse
import com.developersforrum.company.app.data.remote.MediaUploadResponse
import com.developersforrum.company.app.data.remote.PostAttachmentDto
import com.developersforrum.company.app.data.remote.PostStatusResponse
import com.developersforrum.company.app.security.MediaProcessor
import okhttp3.MediaType
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okio.BufferedSink
import java.io.File
import java.io.IOException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.security.SecureRandom
import java.util.UUID

sealed interface RepoResult<out T> {
    data class Success<T>(val data: T) : RepoResult<T>
    data class RateLimited(val inHourlyCooldown: Boolean, val retryAfterSeconds: Long) : RepoResult<Nothing>
    data class Error(
        val message: String,
        val isNetworkUnreachable: Boolean = false,
        val sessionRevoked: Boolean = false
    ) : RepoResult<Nothing>
}

sealed interface QueueSyncOutcome {
    data object Completed : QueueSyncOutcome
    data object RetryLater : QueueSyncOutcome
    data object SessionRevoked : QueueSyncOutcome
}

data class FollowToggleResult(
    val targetUserId: String,
    val iFollow: Boolean,
    val followsMe: Boolean,
    val relationshipState: FollowRelationshipState,
    val ownerFollowingCount: Int
)

data class PublicProfileConnectionsResult(
    val users: List<CachedCommunityMember>,
    val privacyRestricted: Boolean = false
)

data class AuthLoginOutcome(
    val session: StoredSession,
    val accountRecovered: Boolean = false
)

class AuthRepository(private val context: Context) {

    private val vault = KeystoreVault(context)
    private val moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
    private val otpSendAdapter = moshi.adapter(OtpSendResponse::class.java)

    @Volatile
    private var cachedDevicePair: Pair<String, String>? = null

    @Volatile
    private var cachedBearerToken: String? = null

    @Volatile
    private var cachedActiveUserId: String? = null

    private val api: TelefamAuthApi by lazy {
        NetworkClientFactory.createApi(
            deviceIdProvider = { cachedDevicePair ?: ("pending_device_init" to "pending_secret") },
            bearerTokenProvider = { cachedBearerToken }
        )
    }

    private val uploadApi: TelefamAuthApi by lazy {
        NetworkClientFactory.createUploadApi(
            deviceIdProvider = { cachedDevicePair ?: ("pending_device_init" to "pending_secret") },
            bearerTokenProvider = { cachedBearerToken }
        )
    }

    fun authenticatedImageClient(): OkHttpClient {
        return NetworkClientFactory.createOkHttpClient(
            deviceIdProvider = { cachedDevicePair ?: ("pending_device_init" to "pending_secret") },
            bearerTokenProvider = { cachedBearerToken }
        )
    }

    fun observeConnectivity(): Flow<Boolean> = callbackFlow {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        if (cm == null) {
            trySend(false)
            close()
            return@callbackFlow
        }

        trySend(hasNetworkTransport())

        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                trySend(true)
            }

            override fun onLost(network: Network) {
                trySend(hasNetworkTransport())
            }

            override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
                trySend(caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET))
            }
        }

        val req = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .build()
        runCatching { cm.registerNetworkCallback(req, callback) }
        awaitClose { runCatching { cm.unregisterNetworkCallback(callback) } }
    }.distinctUntilChanged()

    suspend fun ensureDeviceIdentity(): String = withContext(Dispatchers.IO) {
        val pair = cachedDevicePair ?: vault.getOrCreateStableDeviceId().also { cachedDevicePair = it }
        pair.first
    }

    suspend fun loadSavedSession(): StoredSession? = withContext(Dispatchers.IO) {
        ensureDeviceIdentity()
        vault.loadSession()?.also {
            cachedBearerToken = it.accessToken
            cachedActiveUserId = it.userId
        }
    }

    suspend fun loadPendingSyncCount(): Int = withContext(Dispatchers.IO) {
        vault.loadPendingSyncQueue().size
    }

    suspend fun loadRateLimit(): PersistedRateLimit = withContext(Dispatchers.IO) {
        vault.loadRateLimit()
    }

    fun privateMediaDir(): File = vault.privateMediaDir(cachedActiveUserId)

    suspend fun listSavedAccounts(): List<SavedAccountSummary> = withContext(Dispatchers.IO) {
        ensureDeviceIdentity()
        vault.listSavedAccounts()
    }

    suspend fun switchAccount(targetUserId: String): StoredSession? = withContext(Dispatchers.IO) {
        ensureDeviceIdentity()
        val switched = vault.switchActiveAccount(targetUserId) ?: return@withContext null
        cachedBearerToken = switched.accessToken
        cachedActiveUserId = switched.userId
        SessionSyncBus.emit(switched)
        switched
    }

    suspend fun removeSavedAccount(targetUserId: String): Pair<StoredSession?, List<SavedAccountSummary>> =
        withContext(Dispatchers.IO) {
            ensureDeviceIdentity()
            val env = vault.removeSavedAccount(targetUserId)
            val active = env.accounts.firstOrNull { it.session.userId == env.activeUserId }?.session
            cachedBearerToken = active?.accessToken
            cachedActiveUserId = active?.userId
            active?.let { SessionSyncBus.emit(it) }
            active to vault.listSavedAccounts()
        }

    suspend fun prepareAddAccount(): String? = withContext(Dispatchers.IO) {
        ensureDeviceIdentity()
        val prev = vault.suspendActiveSessionForAddAccount()
        cachedBearerToken = null
        cachedActiveUserId = null
        prev
    }

    suspend fun cancelAddAccount(previousUserId: String): StoredSession? = withContext(Dispatchers.IO) {
        ensureDeviceIdentity()
        val restored = vault.restoreActiveAccount(previousUserId) ?: return@withContext null
        cachedBearerToken = restored.accessToken
        cachedActiveUserId = restored.userId
        SessionSyncBus.emit(restored)
        restored
    }

    suspend fun checkServerReachability(): Boolean = withContext(Dispatchers.IO) {
        if (!hasNetworkTransport()) return@withContext false
        return@withContext try {
            ensureDeviceIdentity()
            val response = api.health()
            response.code() in 200..499
        } catch (e: Exception) {
            !isUnreachableException(e)
        }
    }

    suspend fun sendOtp(e164Phone: String): RepoResult<PersistedRateLimit> = withContext(Dispatchers.IO) {
        ensureDeviceIdentity()
        val now = System.currentTimeMillis() / 1000L
        val currentRl = vault.loadRateLimit()
        val localSnapshot = NativeAuthEngine.evaluateCooldown(
            nowEpochSeconds = now,
            resendAvailableAtEpoch = currentRl.resendAvailableAtEpoch,
            hourlyLockUntilEpoch = currentRl.hourlyLockUntilEpoch,
            attemptsInWindow = currentRl.attemptsInWindow
        )
        if (localSnapshot.remainingSeconds > 0) {
            return@withContext RepoResult.RateLimited(
                inHourlyCooldown = localSnapshot.inHourlyCooldown,
                retryAfterSeconds = localSnapshot.remainingSeconds
            )
        }

        if (!hasNetworkTransport()) {
            return@withContext RepoResult.Error(
                message = NativeAuthEngine.sanitizeError(!BuildConfig.DEBUG, true, 0, ""),
                isNetworkUnreachable = true
            )
        }

        try {
            val response = api.sendOtp(OtpSendRequest(e164Phone))
            val nowAfter = System.currentTimeMillis() / 1000L
            if (response.isSuccessful) {
                val body = response.body()
                val resendSec = (body?.resendAfterSeconds ?: 60).toLong()
                val nextAttempts = currentRl.attemptsInWindow + 1
                val updated = PersistedRateLimit(
                    resendAvailableAtEpoch = nowAfter + resendSec,
                    hourlyLockUntilEpoch = if (body?.inHourlyCooldown == true) nowAfter + 3600L else 0L,
                    attemptsInWindow = nextAttempts
                )
                vault.saveRateLimit(updated)
                RepoResult.Success(updated)
            } else if (response.code() == 429) {
                val errorJson = response.errorBody()?.string().orEmpty()
                val parsed = runCatching { otpSendAdapter.fromJson(errorJson) }.getOrNull()
                val retryAfter = (parsed?.retryAfterSeconds ?: 3600).toLong()
                val inHourly = parsed?.inHourlyCooldown ?: (retryAfter > 60)
                val updated = PersistedRateLimit(
                    resendAvailableAtEpoch = nowAfter + retryAfter,
                    hourlyLockUntilEpoch = if (inHourly) nowAfter + retryAfter else 0L,
                    attemptsInWindow = currentRl.attemptsInWindow
                )
                vault.saveRateLimit(updated)
                RepoResult.RateLimited(inHourly, retryAfter)
            } else {
                RepoResult.Error(
                    message = NativeAuthEngine.sanitizeError(!BuildConfig.DEBUG, false, response.code(), "Failed to send OTP")
                )
            }
        } catch (e: Exception) {
            val unreachable = isUnreachableException(e)
            RepoResult.Error(
                message = NativeAuthEngine.sanitizeError(!BuildConfig.DEBUG, unreachable, 0, e.message.orEmpty()),
                isNetworkUnreachable = unreachable
            )
        }
    }

    suspend fun verifyOtp(
        e164Phone: String,
        formattedPhone: String,
        otp: String
    ): RepoResult<AuthLoginOutcome> = withContext(Dispatchers.IO) {
        ensureDeviceIdentity()
        if (!hasNetworkTransport()) {
            return@withContext RepoResult.Error(
                message = NativeAuthEngine.sanitizeError(!BuildConfig.DEBUG, true, 0, ""),
                isNetworkUnreachable = true
            )
        }
        try {
            val response = api.verifyOtp(OtpVerifyRequest(e164Phone, otp))
            val body = response.body()
            if (response.isSuccessful && body != null) {
                val session = buildSessionFromAuth(body, fallbackPhone = formattedPhone, isGoogleLogin = false)
                cachedBearerToken = session.accessToken
                cachedActiveUserId = session.userId
                vault.saveSession(session)
                vault.saveRateLimit(PersistedRateLimit())
                SessionSyncBus.emit(session)
                RepoResult.Success(AuthLoginOutcome(session, body.accountRecovered == true))
            } else {
                RepoResult.Error(
                    message = NativeAuthEngine.sanitizeError(!BuildConfig.DEBUG, false, response.code(), "Invalid code")
                )
            }
        } catch (e: Exception) {
            val unreachable = isUnreachableException(e)
            RepoResult.Error(
                message = NativeAuthEngine.sanitizeError(!BuildConfig.DEBUG, unreachable, 0, e.message.orEmpty()),
                isNetworkUnreachable = unreachable
            )
        }
    }

    suspend fun verifyGoogleToken(idToken: String, nonce: String): RepoResult<AuthLoginOutcome> =
        withContext(Dispatchers.IO) {
            ensureDeviceIdentity()
            if (!hasNetworkTransport()) {
                return@withContext RepoResult.Error(
                    message = NativeAuthEngine.sanitizeError(!BuildConfig.DEBUG, true, 0, ""),
                    isNetworkUnreachable = true
                )
            }
            try {
                val response = api.verifyGoogle(GoogleVerifyRequest(idToken, nonce))
                val body = response.body()
                if (response.isSuccessful && body != null) {
                    val session = buildSessionFromAuth(body, fallbackPhone = "", isGoogleLogin = true)
                    cachedBearerToken = session.accessToken
                    cachedActiveUserId = session.userId
                    vault.saveSession(session)
                    SessionSyncBus.emit(session)
                    RepoResult.Success(AuthLoginOutcome(session, body.accountRecovered == true))
                } else {
                    RepoResult.Error(
                        message = NativeAuthEngine.sanitizeError(!BuildConfig.DEBUG, false, response.code(), "Google verification failed")
                    )
                }
            } catch (e: Exception) {
                val unreachable = isUnreachableException(e)
                RepoResult.Error(
                    message = NativeAuthEngine.sanitizeError(!BuildConfig.DEBUG, unreachable, 0, e.message.orEmpty()),
                    isNetworkUnreachable = unreachable
                )
            }
        }

    suspend fun verifyAndLinkPhone(
        e164Phone: String,
        formattedPhone: String,
        otp: String
    ): RepoResult<StoredSession> = withContext(Dispatchers.IO) {
        ensureDeviceIdentity()
        val current = vault.loadSession() ?: return@withContext RepoResult.Error("Unauthorized", sessionRevoked = true)
        if (!hasNetworkTransport()) {
            return@withContext RepoResult.Error(
                message = NativeAuthEngine.sanitizeError(!BuildConfig.DEBUG, true, 0, ""),
                isNetworkUnreachable = true
            )
        }
        try {
            val freshSession = when (val refreshRes = verifyOrRefreshSession()) {
                is RepoResult.Success -> refreshRes.data
                is RepoResult.Error -> {
                    if (refreshRes.sessionRevoked || refreshRes.isNetworkUnreachable) return@withContext refreshRes
                    current
                }
                is RepoResult.RateLimited -> current
            }
            val response = api.verifyPhoneLink("Bearer ${freshSession.accessToken}", OtpVerifyRequest(e164Phone, otp))
            val body = response.body()
            if (response.isSuccessful && body != null) {
                val updated = mergeProfileIntoSession(freshSession, body).copy(
                    phoneDisplay = formattedPhone.ifBlank { body.phone ?: freshSession.phoneDisplay },
                    phoneVerified = true
                )
                vault.saveSession(updated)
                vault.saveRateLimit(PersistedRateLimit())
                SessionSyncBus.emit(updated)
                RepoResult.Success(updated)
            } else {
                val msg = if (response.code() == 409 && BuildConfig.DEBUG) "Phone already linked" else ""
                RepoResult.Error(
                    message = NativeAuthEngine.sanitizeError(!BuildConfig.DEBUG, false, response.code(), msg.ifBlank { "Verification failed" })
                )
            }
        } catch (e: Exception) {
            val unreachable = isUnreachableException(e)
            RepoResult.Error(
                message = NativeAuthEngine.sanitizeError(!BuildConfig.DEBUG, unreachable, 0, e.message.orEmpty()),
                isNetworkUnreachable = unreachable
            )
        }
    }

    /**
     * Offline-first profile update:
     * Saves immediately in encrypted local KeystoreVault, updates UI immediately,
     * enqueues background sync, attempts immediate network push, and schedules WorkManager if offline/deferred.
     */
    suspend fun updateProfileOfflineFirst(
        displayName: String,
        username: String,
        countryIso: String,
        gender: String,
        dateOfBirth: String,
        bio: String
    ): RepoResult<StoredSession> = withContext(Dispatchers.IO) {
        ensureDeviceIdentity()
        val current = vault.loadSession() ?: return@withContext RepoResult.Error("No session", sessionRevoked = true)
        val now = System.currentTimeMillis() / 1000L
        val localUpdated = current.copy(
            displayName = displayName,
            username = username,
            countryIso = countryIso,
            gender = gender,
            dateOfBirth = dateOfBirth,
            bio = bio,
            cachedAtEpoch = now
        )
        vault.saveSession(localUpdated)
        SessionSyncBus.emit(localUpdated)

        vault.enqueueSyncAction(
            PendingSyncAction(
                actionId = UUID.randomUUID().toString(),
                type = PendingSyncType.UPDATE_PROFILE,
                createdAtEpoch = now,
                displayName = displayName,
                username = username,
                countryIso = countryIso,
                gender = gender,
                dateOfBirth = dateOfBirth,
                bio = bio
            )
        )
        ProfileSyncWorker.schedule(context)

        if (!hasNetworkTransport()) {
            return@withContext RepoResult.Success(localUpdated)
        }

        return@withContext when (processPendingSyncQueue()) {
            QueueSyncOutcome.Completed -> RepoResult.Success(vault.loadSession() ?: localUpdated)
            QueueSyncOutcome.SessionRevoked -> RepoResult.Error("Session expired", sessionRevoked = true)
            QueueSyncOutcome.RetryLater -> RepoResult.Success(vault.loadSession() ?: localUpdated)
        }
    }

    suspend fun uploadAvatarOfflineFirst(
        localFile: File,
        fingerprintSha256: String
    ): RepoResult<StoredSession> = withContext(Dispatchers.IO) {
        ensureDeviceIdentity()
        val current = vault.loadSession() ?: return@withContext RepoResult.Error("No session", sessionRevoked = true)
        val now = System.currentTimeMillis() / 1000L
        val updated = current.copy(localAvatarPath = localFile.absolutePath, cachedAtEpoch = now)
        vault.saveSession(updated)
        SessionSyncBus.emit(updated)

        vault.enqueueSyncAction(
            PendingSyncAction(
                actionId = UUID.randomUUID().toString(),
                type = PendingSyncType.UPLOAD_AVATAR,
                createdAtEpoch = now,
                localFilePath = localFile.absolutePath,
                declaredExt = "jpg",
                fingerprintSha256 = fingerprintSha256
            )
        )
        ProfileSyncWorker.schedule(context)

        if (!hasNetworkTransport()) {
            return@withContext RepoResult.Success(updated)
        }

        return@withContext when (processPendingSyncQueue()) {
            QueueSyncOutcome.Completed -> RepoResult.Success(vault.loadSession() ?: updated)
            QueueSyncOutcome.SessionRevoked -> RepoResult.Error("Session expired", sessionRevoked = true)
            QueueSyncOutcome.RetryLater -> RepoResult.Success(vault.loadSession() ?: updated)
        }
    }

    suspend fun addCoverOfflineFirst(
        localFile: File,
        fingerprintSha256: String
    ): RepoResult<StoredSession> = withContext(Dispatchers.IO) {
        ensureDeviceIdentity()
        val current = vault.loadSession() ?: return@withContext RepoResult.Error("No session", sessionRevoked = true)
        if (current.coverImages.size >= 5) {
            return@withContext RepoResult.Error(
                NativeAuthEngine.sanitizeError(!BuildConfig.DEBUG, false, 409, "Maximum 5 background images allowed")
            )
        }
        val now = System.currentTimeMillis() / 1000L
        val localId = "local_${UUID.randomUUID()}"
        val updatedCovers = current.coverImages + CachedCoverImage(
            id = localId,
            remoteUrl = "",
            localPath = localFile.absolutePath,
            fingerprintSha256 = fingerprintSha256,
            pendingUpload = true
        )
        val updated = current.copy(coverImages = updatedCovers, cachedAtEpoch = now)
        vault.saveSession(updated)
        SessionSyncBus.emit(updated)

        vault.enqueueSyncAction(
            PendingSyncAction(
                actionId = UUID.randomUUID().toString(),
                type = PendingSyncType.UPLOAD_COVER,
                createdAtEpoch = now,
                localFilePath = localFile.absolutePath,
                declaredExt = "jpg",
                targetMediaId = localId,
                fingerprintSha256 = fingerprintSha256
            )
        )
        ProfileSyncWorker.schedule(context)

        if (!hasNetworkTransport()) {
            return@withContext RepoResult.Success(updated)
        }

        return@withContext when (processPendingSyncQueue()) {
            QueueSyncOutcome.Completed -> RepoResult.Success(vault.loadSession() ?: updated)
            QueueSyncOutcome.SessionRevoked -> RepoResult.Error("Session expired", sessionRevoked = true)
            QueueSyncOutcome.RetryLater -> RepoResult.Success(vault.loadSession() ?: updated)
        }
    }

    suspend fun removeCoverOfflineFirst(coverId: String): RepoResult<StoredSession> = withContext(Dispatchers.IO) {
        ensureDeviceIdentity()
        val current = vault.loadSession() ?: return@withContext RepoResult.Error("No session", sessionRevoked = true)
        val removed = current.coverImages.firstOrNull { it.id == coverId }
        val updated = current.copy(
            coverImages = current.coverImages.filterNot { it.id == coverId },
            cachedAtEpoch = System.currentTimeMillis() / 1000L
        )
        vault.saveSession(updated)
        SessionSyncBus.emit(updated)

        if (coverId.startsWith("local_")) {
            val queue = vault.loadPendingSyncQueue().filterNot {
                it.type == PendingSyncType.UPLOAD_COVER && it.targetMediaId == coverId
            }
            vault.savePendingSyncQueue(queue)
            removed?.localPath?.takeIf { it.isNotBlank() }?.let { runCatching { File(it).delete() } }
            return@withContext RepoResult.Success(updated)
        }

        vault.enqueueSyncAction(
            PendingSyncAction(
                actionId = UUID.randomUUID().toString(),
                type = PendingSyncType.DELETE_COVER,
                createdAtEpoch = System.currentTimeMillis() / 1000L,
                targetMediaId = coverId
            )
        )
        ProfileSyncWorker.schedule(context)

        if (!hasNetworkTransport()) {
            return@withContext RepoResult.Success(updated)
        }

        return@withContext when (processPendingSyncQueue()) {
            QueueSyncOutcome.Completed -> RepoResult.Success(vault.loadSession() ?: updated)
            QueueSyncOutcome.SessionRevoked -> RepoResult.Error("Session expired", sessionRevoked = true)
            QueueSyncOutcome.RetryLater -> RepoResult.Success(vault.loadSession() ?: updated)
        }
    }

    suspend fun processPendingSyncQueue(): QueueSyncOutcome = withContext(Dispatchers.IO) {
        ensureDeviceIdentity()
        val queue = vault.loadPendingSyncQueue().toMutableList()
        if (queue.isEmpty()) return@withContext QueueSyncOutcome.Completed
        if (!hasNetworkTransport()) return@withContext QueueSyncOutcome.RetryLater

        var activeSession = when (val refresh = verifyOrRefreshSession()) {
            is RepoResult.Success -> refresh.data
            is RepoResult.Error -> {
                if (refresh.sessionRevoked) return@withContext QueueSyncOutcome.SessionRevoked
                return@withContext QueueSyncOutcome.RetryLater
            }
            is RepoResult.RateLimited -> return@withContext QueueSyncOutcome.RetryLater
        }

        val iterator = queue.iterator()
        while (iterator.hasNext()) {
            val action = iterator.next()
            try {
                val bearer = "Bearer ${activeSession.accessToken}"
                if (action.type == PendingSyncType.UPDATE_SETTINGS) {
                    val settingsPayload = action.settingsSnapshot
                    if (settingsPayload == null) {
                        iterator.remove()
                        vault.savePendingSyncQueue(queue)
                        continue
                    }
                    val resp = api.updateAllSettings(bearer, settingsPayload)
                    if (resp.isSuccessful) {
                        resp.body()?.profile?.let { prof ->
                            activeSession = mergeProfileIntoSession(activeSession, prof)
                            vault.saveSession(activeSession)
                            SessionSyncBus.emit(activeSession)
                        }
                        iterator.remove()
                        vault.savePendingSyncQueue(queue)
                    } else if (resp.code() in listOf(400, 404, 409, 413, 422)) {
                        iterator.remove()
                        vault.savePendingSyncQueue(queue)
                    } else {
                        return@withContext QueueSyncOutcome.RetryLater
                    }
                    continue
                }
                if (action.type == PendingSyncType.SUBMIT_TICKET) {
                    val resp = api.createSupportTicket(
                        bearer = bearer,
                        body = CreateTicketRequest(
                            kind = action.ticketKind,
                            category = action.ticketCategory,
                            subject = action.ticketSubject,
                            details = action.ticketDetails
                        )
                    )
                    val ticketDto = resp.body()?.ticket
                    if (resp.isSuccessful && ticketDto != null) {
                        val updatedTickets = vault.loadCachedSupportTickets()
                            .filterNot { it.ticketId == action.localTicketId }
                        val serverTicket = CachedSupportTicket(
                            ticketId = ticketDto.ticketId,
                            kind = ticketDto.kind,
                            category = ticketDto.category,
                            subject = ticketDto.subject,
                            details = ticketDto.details,
                            status = ticketDto.status,
                            createdAtEpoch = ticketDto.createdAtEpoch,
                            pendingUpload = false
                        )
                        vault.saveCachedSupportTickets(listOf(serverTicket) + updatedTickets)
                        iterator.remove()
                        vault.savePendingSyncQueue(queue)
                    } else if (resp.code() in listOf(400, 404, 409, 413, 422)) {
                        iterator.remove()
                        vault.savePendingSyncQueue(queue)
                    } else {
                        return@withContext QueueSyncOutcome.RetryLater
                    }
                    continue
                }

                val resp = when (action.type) {
                    PendingSyncType.UPDATE_PROFILE -> {
                        api.updateProfileMe(
                            bearer,
                            ProfileUpdateRequest(
                                displayName = action.displayName,
                                username = action.username,
                                countryIso = action.countryIso,
                                gender = action.gender,
                                dateOfBirth = action.dateOfBirth,
                                bio = action.bio
                            )
                        )
                    }
                    PendingSyncType.UPLOAD_AVATAR -> {
                        val file = File(action.localFilePath)
                        if (!file.exists()) {
                            iterator.remove()
                            vault.savePendingSyncQueue(queue)
                            continue
                        }
                        val bytes = file.readBytes()
                        api.uploadAvatar(
                            bearer,
                            action.declaredExt,
                            bytes.toRequestBody("image/jpeg".toMediaType())
                        )
                    }
                    PendingSyncType.UPLOAD_COVER -> {
                        val file = File(action.localFilePath)
                        if (!file.exists()) {
                            iterator.remove()
                            vault.savePendingSyncQueue(queue)
                            continue
                        }
                        val bytes = file.readBytes()
                        api.uploadCover(
                            bearer,
                            action.declaredExt,
                            bytes.toRequestBody("image/jpeg".toMediaType())
                        )
                    }
                    PendingSyncType.DELETE_COVER -> {
                        api.deleteCover(bearer, action.targetMediaId)
                    }
                    PendingSyncType.UPDATE_SETTINGS, PendingSyncType.SUBMIT_TICKET -> continue
                }

                if (resp.isSuccessful) {
                    resp.body()?.let { body ->
                        activeSession = mergeProfileIntoSession(activeSession, body)
                        vault.saveSession(activeSession)
                        SessionSyncBus.emit(activeSession)
                    }
                    iterator.remove()
                    vault.savePendingSyncQueue(queue)
                } else if (resp.code() in listOf(400, 404, 409, 413, 422)) {
                    iterator.remove()
                    vault.savePendingSyncQueue(queue)
                } else if (resp.code() == 401 || resp.code() == 403) {
                    return@withContext QueueSyncOutcome.RetryLater
                } else {
                    return@withContext QueueSyncOutcome.RetryLater
                }
            } catch (_: Exception) {
                return@withContext QueueSyncOutcome.RetryLater
            }
        }
        QueueSyncOutcome.Completed
    }

    /**
     * Validates or refreshes the encrypted cached session & syncs latest profile from PostgreSQL.
     * - When offline or server unreachable: keeps cached session alive (user stays logged in!).
     * - When online and access token is expired/near-expiry (or /profile/me returns 401): rotates refresh token seamlessly.
     * - Only clears local session when server explicitly rejects the refresh token (401/403).
     */
    suspend fun verifyOrRefreshSession(): RepoResult<StoredSession> = withContext(Dispatchers.IO) {
        ensureDeviceIdentity()
        val current = vault.loadSession()
            ?: return@withContext RepoResult.Error(
                message = NativeAuthEngine.sanitizeError(!BuildConfig.DEBUG, false, 401, "No session"),
                sessionRevoked = true
            )
        cachedBearerToken = current.accessToken

        if (!hasNetworkTransport()) {
            return@withContext RepoResult.Error(
                message = NativeAuthEngine.sanitizeError(!BuildConfig.DEBUG, true, 0, ""),
                isNetworkUnreachable = true,
                sessionRevoked = false
            )
        }

        val now = System.currentTimeMillis() / 1000L
        val needsProactiveRefresh = current.accessTokenExpiresAtEpoch > 0L &&
            now >= (current.accessTokenExpiresAtEpoch - 45L)

        try {
            if (!needsProactiveRefresh) {
                val profResp = api.getProfileMe("Bearer ${current.accessToken}")
                val profBody = profResp.body()
                if (profResp.isSuccessful && profBody != null) {
                    val refreshedCache = mergeProfileIntoSession(current, profBody).copy(cachedAtEpoch = now)
                    vault.saveSession(refreshedCache)
                    SessionSyncBus.emit(refreshedCache)
                    return@withContext RepoResult.Success(refreshedCache)
                }
                if (profResp.code() !in listOf(401, 403)) {
                    return@withContext RepoResult.Success(current)
                }
            }

            val refreshResp = api.refreshSession(RefreshRequest(current.refreshToken))
            val refreshed = refreshResp.body()
            if (refreshResp.isSuccessful && refreshed != null) {
                val updated = mergeAuthIntoSession(current, refreshed, now)
                cachedBearerToken = updated.accessToken
                vault.saveSession(updated)
                SessionSyncBus.emit(updated)
                return@withContext RepoResult.Success(updated)
            }

            if (refreshResp.code() == 401 || refreshResp.code() == 403) {
                cachedBearerToken = null
                vault.clearSession()
                return@withContext RepoResult.Error(
                    message = NativeAuthEngine.sanitizeError(!BuildConfig.DEBUG, false, refreshResp.code(), "Session expired"),
                    sessionRevoked = true
                )
            }

            RepoResult.Success(current)
        } catch (e: Exception) {
            val unreachable = isUnreachableException(e)
            RepoResult.Error(
                message = NativeAuthEngine.sanitizeError(!BuildConfig.DEBUG, unreachable, 0, e.message.orEmpty()),
                isNetworkUnreachable = unreachable,
                sessionRevoked = false
            )
        }
    }

    suspend fun loadCachedCommunityMembers(tab: String): List<CachedCommunityMember> =
        withContext(Dispatchers.IO) {
            ensureDeviceIdentity()
            vault.loadCachedCommunity(tab)
        }

    suspend fun fetchCommunityMembers(
        tab: String,
        rawQuery: String,
        sort: String,
        limit: Int = 60,
        offset: Int = 0
    ): RepoResult<List<CachedCommunityMember>> = withContext(Dispatchers.IO) {
        ensureDeviceIdentity()
        val current = vault.loadSession() ?: return@withContext RepoResult.Error(
            message = NativeAuthEngine.sanitizeError(!BuildConfig.DEBUG, false, 401, "Session expired"),
            sessionRevoked = true
        )
        val cleanQuery = NativeAuthEngine.sanitizeCommunityQuery(rawQuery)

        if (!hasNetworkTransport()) {
            return@withContext RepoResult.Error(
                message = NativeAuthEngine.sanitizeError(!BuildConfig.DEBUG, true, 0, ""),
                isNetworkUnreachable = true
            )
        }

        try {
            val freshSession = when (val refresh = verifyOrRefreshSession()) {
                is RepoResult.Success -> refresh.data
                is RepoResult.Error -> {
                    if (refresh.sessionRevoked || refresh.isNetworkUnreachable) return@withContext refresh
                    current
                }
                is RepoResult.RateLimited -> current
            }
            val resp = api.getCommunityUsers(
                bearer = "Bearer ${freshSession.accessToken}",
                tab = tab,
                query = cleanQuery,
                sort = sort,
                limit = limit,
                offset = offset
            )
            val body = resp.body()
            if (resp.isSuccessful && body != null) {
                val mapped = body.users.map { dto ->
                    CachedCommunityMember(
                        userId = dto.userId,
                        displayName = dto.displayName.ifBlank { "telefamuser" },
                        username = dto.username.ifBlank { "telefamuser" },
                        avatarUrl = NetworkClientFactory.resolveMediaUrl(dto.avatarUrl),
                        iFollow = dto.iFollow,
                        followsMe = dto.followsMe
                    )
                }
                if (cleanQuery.isBlank() && offset == 0) {
                    vault.saveCachedCommunity(tab, mapped)
                }
                RepoResult.Success(mapped)
            } else if (resp.code() == 401 || resp.code() == 403) {
                cachedBearerToken = null
                vault.clearSession()
                RepoResult.Error(
                    message = NativeAuthEngine.sanitizeError(!BuildConfig.DEBUG, false, resp.code(), "Session expired"),
                    sessionRevoked = true
                )
            } else {
                RepoResult.Error(
                    message = NativeAuthEngine.sanitizeError(!BuildConfig.DEBUG, false, resp.code(), "Unable to load community")
                )
            }
        } catch (e: Exception) {
            val unreachable = isUnreachableException(e)
            RepoResult.Error(
                message = NativeAuthEngine.sanitizeError(!BuildConfig.DEBUG, unreachable, 0, e.message.orEmpty()),
                isNetworkUnreachable = unreachable
            )
        }
    }

    suspend fun toggleCommunityFollow(
        targetUserId: String,
        currentlyFollowing: Boolean
    ): RepoResult<FollowToggleResult> = withContext(Dispatchers.IO) {
        ensureDeviceIdentity()
        val current = vault.loadSession() ?: return@withContext RepoResult.Error(
            message = NativeAuthEngine.sanitizeError(!BuildConfig.DEBUG, false, 401, "Session expired"),
            sessionRevoked = true
        )

        val allowedLocally = vault.checkAndRecordFollowTap(System.currentTimeMillis())
        if (!allowedLocally) {
            return@withContext RepoResult.Error(
                message = NativeAuthEngine.sanitizeError(!BuildConfig.DEBUG, false, 429, "rate_limit_or_risk_blocked")
            )
        }

        if (!hasNetworkTransport()) {
            return@withContext RepoResult.Error(
                message = NativeAuthEngine.sanitizeError(!BuildConfig.DEBUG, true, 0, ""),
                isNetworkUnreachable = true
            )
        }

        try {
            val freshSession = when (val refresh = verifyOrRefreshSession()) {
                is RepoResult.Success -> refresh.data
                is RepoResult.Error -> {
                    if (refresh.sessionRevoked || refresh.isNetworkUnreachable) return@withContext refresh
                    current
                }
                is RepoResult.RateLimited -> current
            }
            val desiredAction = if (currentlyFollowing) "unfollow" else "follow"
            val resp = api.toggleCommunityFollow(
                bearer = "Bearer ${freshSession.accessToken}",
                body = FollowToggleRequest(targetUserId = targetUserId, action = desiredAction)
            )
            val body = resp.body()
            if (resp.isSuccessful && body != null) {
                val relState = NativeAuthEngine.resolveFollowState(body.iFollow, body.followsMe)
                vault.updateMemberFollowStateInCache(body.targetUserId, body.iFollow, body.followsMe)
                val updatedSession = freshSession.copy(
                    followingCount = body.ownerFollowingCount,
                    cachedAtEpoch = System.currentTimeMillis() / 1000L
                )
                vault.saveSession(updatedSession)
                SessionSyncBus.emit(updatedSession)
                RepoResult.Success(
                    FollowToggleResult(
                        targetUserId = body.targetUserId,
                        iFollow = body.iFollow,
                        followsMe = body.followsMe,
                        relationshipState = relState,
                        ownerFollowingCount = body.ownerFollowingCount
                    )
                )
            } else if (resp.code() == 429) {
                RepoResult.Error(
                    message = NativeAuthEngine.sanitizeError(!BuildConfig.DEBUG, false, 429, "rate_limit_or_risk_blocked")
                )
            } else if (resp.code() == 401 || resp.code() == 403) {
                cachedBearerToken = null
                vault.clearSession()
                RepoResult.Error(
                    message = NativeAuthEngine.sanitizeError(!BuildConfig.DEBUG, false, resp.code(), "Session expired"),
                    sessionRevoked = true
                )
            } else {
                RepoResult.Error(
                    message = NativeAuthEngine.sanitizeError(!BuildConfig.DEBUG, false, resp.code(), "rate_limit_or_risk_blocked")
                )
            }
        } catch (e: Exception) {
            val unreachable = isUnreachableException(e)
            RepoResult.Error(
                message = NativeAuthEngine.sanitizeError(!BuildConfig.DEBUG, unreachable, 0, e.message.orEmpty()),
                isNetworkUnreachable = unreachable
            )
        }
    }

    suspend fun loadCachedPublicProfile(targetLookup: String): CachedPublicProfile? =
        withContext(Dispatchers.IO) {
            ensureDeviceIdentity()
            vault.loadCachedPublicProfile(targetLookup)
        }

    suspend fun fetchPublicProfile(targetLookup: String): RepoResult<CachedPublicProfile> =
        withContext(Dispatchers.IO) {
            ensureDeviceIdentity()
            val current = vault.loadSession() ?: return@withContext RepoResult.Error(
                message = NativeAuthEngine.sanitizeError(!BuildConfig.DEBUG, false, 401, "Session expired"),
                sessionRevoked = true
            )
            val cleanLookup = targetLookup.trim().removePrefix("@")
            if (cleanLookup.isBlank()) {
                return@withContext RepoResult.Error(
                    message = NativeAuthEngine.sanitizeError(!BuildConfig.DEBUG, false, 400, "Invalid target")
                )
            }
            if (!hasNetworkTransport()) {
                return@withContext RepoResult.Error(
                    message = NativeAuthEngine.sanitizeError(!BuildConfig.DEBUG, true, 0, ""),
                    isNetworkUnreachable = true
                )
            }
            try {
                val freshSession = when (val refresh = verifyOrRefreshSession()) {
                    is RepoResult.Success -> refresh.data
                    is RepoResult.Error -> {
                        if (refresh.sessionRevoked || refresh.isNetworkUnreachable) return@withContext refresh
                        current
                    }
                    is RepoResult.RateLimited -> current
                }
                val resp = api.getPublicProfile("Bearer ${freshSession.accessToken}", cleanLookup)
                val body = resp.body()
                if (resp.isSuccessful && body != null) {
                    val mapped = mapPublicProfileDto(body.profile)
                    vault.saveCachedPublicProfile(mapped)
                    RepoResult.Success(mapped)
                } else if (resp.code() == 401 || resp.code() == 403) {
                    cachedBearerToken = null
                    vault.clearSession()
                    RepoResult.Error(
                        message = NativeAuthEngine.sanitizeError(!BuildConfig.DEBUG, false, resp.code(), "Session expired"),
                        sessionRevoked = true
                    )
                } else {
                    RepoResult.Error(
                        message = NativeAuthEngine.sanitizeError(!BuildConfig.DEBUG, false, resp.code(), "Profile unavailable")
                    )
                }
            } catch (e: Exception) {
                val unreachable = isUnreachableException(e)
                RepoResult.Error(
                    message = NativeAuthEngine.sanitizeError(!BuildConfig.DEBUG, unreachable, 0, e.message.orEmpty()),
                    isNetworkUnreachable = unreachable
                )
            }
        }

    suspend fun fetchProfileConnections(
        targetUserId: String,
        kind: String
    ): RepoResult<PublicProfileConnectionsResult> = withContext(Dispatchers.IO) {
        ensureDeviceIdentity()
        val current = vault.loadSession() ?: return@withContext RepoResult.Error(
            message = NativeAuthEngine.sanitizeError(!BuildConfig.DEBUG, false, 401, "Session expired"),
            sessionRevoked = true
        )
        if (!hasNetworkTransport()) {
            return@withContext RepoResult.Error(
                message = NativeAuthEngine.sanitizeError(!BuildConfig.DEBUG, true, 0, ""),
                isNetworkUnreachable = true
            )
        }
        try {
            val freshSession = when (val refresh = verifyOrRefreshSession()) {
                is RepoResult.Success -> refresh.data
                is RepoResult.Error -> {
                    if (refresh.sessionRevoked || refresh.isNetworkUnreachable) return@withContext refresh
                    current
                }
                is RepoResult.RateLimited -> current
            }
            val resp = api.getProfileConnections("Bearer ${freshSession.accessToken}", targetUserId, kind)
            val body = resp.body()
            if (resp.isSuccessful && body != null) {
                val mapped = body.users.map { dto ->
                    CachedCommunityMember(
                        userId = dto.userId,
                        displayName = dto.displayName.ifBlank { "telefamuser" },
                        username = dto.username.ifBlank { "telefamuser" },
                        avatarUrl = NetworkClientFactory.resolveMediaUrl(dto.avatarUrl),
                        iFollow = dto.iFollow,
                        followsMe = dto.followsMe
                    )
                }
                RepoResult.Success(PublicProfileConnectionsResult(mapped, privacyRestricted = false))
            } else if (resp.code() == 403) {
                RepoResult.Success(PublicProfileConnectionsResult(emptyList(), privacyRestricted = true))
            } else if (resp.code() == 401) {
                cachedBearerToken = null
                vault.clearSession()
                RepoResult.Error(
                    message = NativeAuthEngine.sanitizeError(!BuildConfig.DEBUG, false, 401, "Session expired"),
                    sessionRevoked = true
                )
            } else {
                RepoResult.Error(
                    message = NativeAuthEngine.sanitizeError(!BuildConfig.DEBUG, false, resp.code(), "Unable to load list")
                )
            }
        } catch (e: Exception) {
            val unreachable = isUnreachableException(e)
            RepoResult.Error(
                message = NativeAuthEngine.sanitizeError(!BuildConfig.DEBUG, unreachable, 0, e.message.orEmpty()),
                isNetworkUnreachable = unreachable
            )
        }
    }

    suspend fun setUserNickname(
        targetUserId: String,
        rawNickname: String
    ): RepoResult<String> = withContext(Dispatchers.IO) {
        ensureDeviceIdentity()
        val current = vault.loadSession() ?: return@withContext RepoResult.Error("Session expired", sessionRevoked = true)
        val cleanNick = NativeAuthEngine.sanitizeNickname(rawNickname)
        if (!hasNetworkTransport()) {
            return@withContext RepoResult.Error(
                message = NativeAuthEngine.sanitizeError(!BuildConfig.DEBUG, true, 0, ""),
                isNetworkUnreachable = true
            )
        }
        try {
            val freshSession = when (val refresh = verifyOrRefreshSession()) {
                is RepoResult.Success -> refresh.data
                is RepoResult.Error -> {
                    if (refresh.sessionRevoked || refresh.isNetworkUnreachable) return@withContext refresh
                    current
                }
                is RepoResult.RateLimited -> current
            }
            val resp = api.setUserNickname(
                bearer = "Bearer ${freshSession.accessToken}",
                body = NicknameUpdateRequest(targetUserId = targetUserId, nickname = cleanNick)
            )
            val body = resp.body()
            if (resp.isSuccessful && body != null) {
                vault.loadCachedPublicProfile(targetUserId)?.let { cached ->
                    vault.saveCachedPublicProfile(
                        cached.copy(
                            customNickname = body.customNickname,
                            cachedAtEpoch = System.currentTimeMillis() / 1000L
                        )
                    )
                }
                RepoResult.Success(body.customNickname)
            } else if (resp.code() == 401 || resp.code() == 403) {
                cachedBearerToken = null
                vault.clearSession()
                RepoResult.Error(
                    message = NativeAuthEngine.sanitizeError(!BuildConfig.DEBUG, false, resp.code(), "Session expired"),
                    sessionRevoked = true
                )
            } else {
                RepoResult.Error(
                    message = NativeAuthEngine.sanitizeError(!BuildConfig.DEBUG, false, resp.code(), "Unable to save nickname")
                )
            }
        } catch (e: Exception) {
            val unreachable = isUnreachableException(e)
            RepoResult.Error(
                message = NativeAuthEngine.sanitizeError(!BuildConfig.DEBUG, unreachable, 0, e.message.orEmpty()),
                isNetworkUnreachable = unreachable
            )
        }
    }

    suspend fun blockUser(
        targetUserId: String,
        displayName: String,
        username: String,
        avatarUrl: String
    ): RepoResult<Unit> = withContext(Dispatchers.IO) {
        ensureDeviceIdentity()
        val current = vault.loadSession() ?: return@withContext RepoResult.Error("Session expired", sessionRevoked = true)
        if (!hasNetworkTransport()) {
            return@withContext RepoResult.Error(
                message = NativeAuthEngine.sanitizeError(!BuildConfig.DEBUG, true, 0, ""),
                isNetworkUnreachable = true
            )
        }
        try {
            val freshSession = when (val refresh = verifyOrRefreshSession()) {
                is RepoResult.Success -> refresh.data
                is RepoResult.Error -> {
                    if (refresh.sessionRevoked || refresh.isNetworkUnreachable) return@withContext refresh
                    current
                }
                is RepoResult.RateLimited -> current
            }
            val resp = api.blockUser("Bearer ${freshSession.accessToken}", BlockUserRequest(targetUserId))
            if (resp.isSuccessful) {
                vault.removeUserFromCommunityCache(targetUserId)
                vault.removePublicProfileFromCache(targetUserId)
                val now = System.currentTimeMillis() / 1000L
                val blocked = (listOf(
                    CachedBlockedUser(
                        userId = targetUserId,
                        displayName = displayName,
                        username = username,
                        avatarUrl = avatarUrl,
                        blockedAtEpoch = now
                    )
                ) + vault.loadCachedBlockedUsers().filterNot { it.userId == targetUserId })
                vault.saveCachedBlockedUsers(blocked)
                RepoResult.Success(Unit)
            } else if (resp.code() == 401 || resp.code() == 403) {
                cachedBearerToken = null
                vault.clearSession()
                RepoResult.Error(
                    message = NativeAuthEngine.sanitizeError(!BuildConfig.DEBUG, false, resp.code(), "Session expired"),
                    sessionRevoked = true
                )
            } else {
                RepoResult.Error(
                    message = NativeAuthEngine.sanitizeError(!BuildConfig.DEBUG, false, resp.code(), "Unable to block user")
                )
            }
        } catch (e: Exception) {
            val unreachable = isUnreachableException(e)
            RepoResult.Error(
                message = NativeAuthEngine.sanitizeError(!BuildConfig.DEBUG, unreachable, 0, e.message.orEmpty()),
                isNetworkUnreachable = unreachable
            )
        }
    }

    suspend fun unblockUser(targetUserId: String): RepoResult<List<CachedBlockedUser>> =
        withContext(Dispatchers.IO) {
            ensureDeviceIdentity()
            val current = vault.loadSession() ?: return@withContext RepoResult.Error("Session expired", sessionRevoked = true)
            if (!hasNetworkTransport()) {
                return@withContext RepoResult.Error(
                    message = NativeAuthEngine.sanitizeError(!BuildConfig.DEBUG, true, 0, ""),
                    isNetworkUnreachable = true
                )
            }
            try {
                val freshSession = when (val refresh = verifyOrRefreshSession()) {
                    is RepoResult.Success -> refresh.data
                    is RepoResult.Error -> {
                        if (refresh.sessionRevoked || refresh.isNetworkUnreachable) return@withContext refresh
                        current
                    }
                    is RepoResult.RateLimited -> current
                }
                val resp = api.unblockUser("Bearer ${freshSession.accessToken}", targetUserId)
                if (resp.isSuccessful) {
                    val updated = vault.loadCachedBlockedUsers().filterNot { it.userId == targetUserId }
                    vault.saveCachedBlockedUsers(updated)
                    RepoResult.Success(updated)
                } else if (resp.code() == 401 || resp.code() == 403) {
                    cachedBearerToken = null
                    vault.clearSession()
                    RepoResult.Error(
                        message = NativeAuthEngine.sanitizeError(!BuildConfig.DEBUG, false, resp.code(), "Session expired"),
                        sessionRevoked = true
                    )
                } else {
                    RepoResult.Error(
                        message = NativeAuthEngine.sanitizeError(!BuildConfig.DEBUG, false, resp.code(), "Unable to unblock user")
                    )
                }
            } catch (e: Exception) {
                val unreachable = isUnreachableException(e)
                RepoResult.Error(
                    message = NativeAuthEngine.sanitizeError(!BuildConfig.DEBUG, unreachable, 0, e.message.orEmpty()),
                    isNetworkUnreachable = unreachable
                )
            }
        }

    suspend fun loadCachedBlockedUsers(): List<CachedBlockedUser> =
        withContext(Dispatchers.IO) {
            ensureDeviceIdentity()
            vault.loadCachedBlockedUsers()
        }

    suspend fun fetchBlockedUsers(): RepoResult<List<CachedBlockedUser>> =
        withContext(Dispatchers.IO) {
            ensureDeviceIdentity()
            val current = vault.loadSession() ?: return@withContext RepoResult.Error("Session expired", sessionRevoked = true)
            if (!hasNetworkTransport()) {
                return@withContext RepoResult.Error(
                    message = NativeAuthEngine.sanitizeError(!BuildConfig.DEBUG, true, 0, ""),
                    isNetworkUnreachable = true
                )
            }
            try {
                val freshSession = when (val refresh = verifyOrRefreshSession()) {
                    is RepoResult.Success -> refresh.data
                    is RepoResult.Error -> {
                        if (refresh.sessionRevoked || refresh.isNetworkUnreachable) return@withContext refresh
                        current
                    }
                    is RepoResult.RateLimited -> current
                }
                val resp = api.getBlockedUsers("Bearer ${freshSession.accessToken}")
                val body = resp.body()
                if (resp.isSuccessful && body != null) {
                    val mapped = body.blockedUsers.map {
                        CachedBlockedUser(
                            userId = it.userId,
                            displayName = it.displayName,
                            username = it.username,
                            avatarUrl = NetworkClientFactory.resolveMediaUrl(it.avatarUrl),
                            blockedAtEpoch = it.blockedAtEpoch
                        )
                    }
                    vault.saveCachedBlockedUsers(mapped)
                    RepoResult.Success(mapped)
                } else {
                    RepoResult.Error(
                        message = NativeAuthEngine.sanitizeError(!BuildConfig.DEBUG, false, resp.code(), "Unable to load blocked users")
                    )
                }
            } catch (e: Exception) {
                val unreachable = isUnreachableException(e)
                RepoResult.Error(
                    message = NativeAuthEngine.sanitizeError(!BuildConfig.DEBUG, unreachable, 0, e.message.orEmpty()),
                    isNetworkUnreachable = unreachable
                )
            }
        }

    suspend fun submitUserReport(
        targetUserId: String,
        category: String,
        details: String
    ): RepoResult<String> = withContext(Dispatchers.IO) {
        ensureDeviceIdentity()
        val current = vault.loadSession() ?: return@withContext RepoResult.Error("Session expired", sessionRevoked = true)
        val validated = NativeAuthEngine.validateReport(category, details)
        if (!validated.valid) {
            return@withContext RepoResult.Error(
                message = NativeAuthEngine.sanitizeError(!BuildConfig.DEBUG, false, 400, "Invalid report category")
            )
        }
        if (!hasNetworkTransport()) {
            return@withContext RepoResult.Error(
                message = NativeAuthEngine.sanitizeError(!BuildConfig.DEBUG, true, 0, ""),
                isNetworkUnreachable = true
            )
        }
        try {
            val freshSession = when (val refresh = verifyOrRefreshSession()) {
                is RepoResult.Success -> refresh.data
                is RepoResult.Error -> {
                    if (refresh.sessionRevoked || refresh.isNetworkUnreachable) return@withContext refresh
                    current
                }
                is RepoResult.RateLimited -> current
            }
            val resp = api.submitUserReport(
                bearer = "Bearer ${freshSession.accessToken}",
                body = ReportUserRequest(
                    targetUserId = targetUserId,
                    category = validated.category,
                    details = validated.details
                )
            )
            val body = resp.body()
            if (resp.isSuccessful && body != null) {
                RepoResult.Success(body.status)
            } else {
                RepoResult.Error(
                    message = NativeAuthEngine.sanitizeError(!BuildConfig.DEBUG, false, resp.code(), "Report failed")
                )
            }
        } catch (e: Exception) {
            val unreachable = isUnreachableException(e)
            RepoResult.Error(
                message = NativeAuthEngine.sanitizeError(!BuildConfig.DEBUG, unreachable, 0, e.message.orEmpty()),
                isNetworkUnreachable = unreachable
            )
        }
    }

    suspend fun updatePrivacySettings(
        showFollowers: Boolean,
        showFollowing: Boolean,
        showSubscribers: Boolean
    ): RepoResult<StoredSession> = withContext(Dispatchers.IO) {
        ensureDeviceIdentity()
        val current = vault.loadSession() ?: return@withContext RepoResult.Error("Session expired", sessionRevoked = true)
        val optimistic = current.copy(
            privacyShowFollowers = showFollowers,
            privacyShowFollowing = showFollowing,
            privacyShowSubscribers = showSubscribers,
            cachedAtEpoch = System.currentTimeMillis() / 1000L
        )
        vault.saveSession(optimistic)
        SessionSyncBus.emit(optimistic)

        if (!hasNetworkTransport()) {
            return@withContext RepoResult.Error(
                message = NativeAuthEngine.sanitizeError(!BuildConfig.DEBUG, true, 0, ""),
                isNetworkUnreachable = true
            )
        }
        try {
            val freshSession = when (val refresh = verifyOrRefreshSession()) {
                is RepoResult.Success -> refresh.data
                is RepoResult.Error -> {
                    if (refresh.sessionRevoked || refresh.isNetworkUnreachable) return@withContext refresh
                    optimistic
                }
                is RepoResult.RateLimited -> optimistic
            }
            val resp = api.updatePrivacySettings(
                bearer = "Bearer ${freshSession.accessToken}",
                body = PrivacySettingsRequest(
                    privacyShowFollowers = showFollowers,
                    privacyShowFollowing = showFollowing,
                    privacyShowSubscribers = showSubscribers
                )
            )
            val body = resp.body()
            if (resp.isSuccessful && body != null) {
                val merged = mergeProfileIntoSession(optimistic, body.profile)
                vault.saveSession(merged)
                SessionSyncBus.emit(merged)
                RepoResult.Success(merged)
            } else {
                RepoResult.Error(
                    message = NativeAuthEngine.sanitizeError(!BuildConfig.DEBUG, false, resp.code(), "Privacy update failed")
                )
            }
        } catch (e: Exception) {
            val unreachable = isUnreachableException(e)
            RepoResult.Error(
                message = NativeAuthEngine.sanitizeError(!BuildConfig.DEBUG, unreachable, 0, e.message.orEmpty()),
                isNetworkUnreachable = unreachable
            )
        }
    }

    suspend fun updateAllSettingsOfflineFirst(
        settings: AccountSettingsPayload
    ): RepoResult<StoredSession> = withContext(Dispatchers.IO) {
        ensureDeviceIdentity()
        val current = vault.loadSession() ?: return@withContext RepoResult.Error("Session expired", sessionRevoked = true)
        val normalized = settings.copy(
            privacyViewProfile = NativeAuthEngine.normalizePrivacyScope(settings.privacyViewProfile),
            privacyMessageRequest = NativeAuthEngine.normalizePrivacyScope(settings.privacyMessageRequest),
            privacyCopyMessages = NativeAuthEngine.normalizePrivacyScope(settings.privacyCopyMessages),
            privacyDownloadMedia = NativeAuthEngine.normalizePrivacyScope(settings.privacyDownloadMedia),
            privacyForwardMessages = NativeAuthEngine.normalizePrivacyScope(settings.privacyForwardMessages),
            privacyScreenshotChats = NativeAuthEngine.normalizeScreenshotScope(settings.privacyScreenshotChats),
            privacyFollowersScope = NativeAuthEngine.normalizePrivacyScope(settings.privacyFollowersScope),
            privacyFollowingScope = NativeAuthEngine.normalizePrivacyScope(settings.privacyFollowingScope),
            privacySubscribersScope = NativeAuthEngine.normalizePrivacyScope(settings.privacySubscribersScope),
            privacyLastSeen = NativeAuthEngine.normalizePrivacyScope(settings.privacyLastSeen),
            prefLanguage = NativeAuthEngine.normalizeLanguageCode(settings.prefLanguage),
            prefVideoQuality = NativeAuthEngine.normalizeVideoQuality(settings.prefVideoQuality)
        )
        val now = System.currentTimeMillis() / 1000L
        val localUpdated = applySettingsPayloadToSession(current, normalized).copy(cachedAtEpoch = now)
        vault.saveSession(localUpdated)
        SessionSyncBus.emit(localUpdated)

        vault.enqueueSyncAction(
            PendingSyncAction(
                actionId = UUID.randomUUID().toString(),
                type = PendingSyncType.UPDATE_SETTINGS,
                createdAtEpoch = now,
                settingsSnapshot = normalized
            )
        )
        ProfileSyncWorker.schedule(context)

        if (!hasNetworkTransport()) {
            return@withContext RepoResult.Success(localUpdated)
        }
        return@withContext when (processPendingSyncQueue()) {
            QueueSyncOutcome.Completed -> RepoResult.Success(vault.loadSession() ?: localUpdated)
            QueueSyncOutcome.SessionRevoked -> RepoResult.Error("Session expired", sessionRevoked = true)
            QueueSyncOutcome.RetryLater -> RepoResult.Success(vault.loadSession() ?: localUpdated)
        }
    }

    suspend fun loadCachedSupportTickets(): List<CachedSupportTicket> =
        withContext(Dispatchers.IO) {
            ensureDeviceIdentity()
            vault.loadCachedSupportTickets()
        }

    suspend fun fetchSupportTickets(): RepoResult<List<CachedSupportTicket>> =
        withContext(Dispatchers.IO) {
            ensureDeviceIdentity()
            val current = vault.loadSession() ?: return@withContext RepoResult.Error("Session expired", sessionRevoked = true)
            if (!hasNetworkTransport()) {
                return@withContext RepoResult.Error(
                    message = NativeAuthEngine.sanitizeError(!BuildConfig.DEBUG, true, 0, ""),
                    isNetworkUnreachable = true
                )
            }
            try {
                val freshSession = when (val refresh = verifyOrRefreshSession()) {
                    is RepoResult.Success -> refresh.data
                    is RepoResult.Error -> {
                        if (refresh.sessionRevoked || refresh.isNetworkUnreachable) return@withContext refresh
                        current
                    }
                    is RepoResult.RateLimited -> current
                }
                val resp = api.getSupportTickets("Bearer ${freshSession.accessToken}")
                val body = resp.body()
                if (resp.isSuccessful && body != null) {
                    val pendingLocal = vault.loadCachedSupportTickets().filter { it.pendingUpload }
                    val remote = body.tickets.map {
                        CachedSupportTicket(
                            ticketId = it.ticketId,
                            kind = it.kind,
                            category = it.category,
                            subject = it.subject,
                            details = it.details,
                            status = it.status,
                            createdAtEpoch = it.createdAtEpoch,
                            pendingUpload = false
                        )
                    }
                    val merged = (pendingLocal + remote).take(50)
                    vault.saveCachedSupportTickets(merged)
                    RepoResult.Success(merged)
                } else {
                    RepoResult.Error(
                        message = NativeAuthEngine.sanitizeError(!BuildConfig.DEBUG, false, resp.code(), "Unable to load tickets")
                    )
                }
            } catch (e: Exception) {
                val unreachable = isUnreachableException(e)
                RepoResult.Error(
                    message = NativeAuthEngine.sanitizeError(!BuildConfig.DEBUG, unreachable, 0, e.message.orEmpty()),
                    isNetworkUnreachable = unreachable
                )
            }
        }

    suspend fun submitSupportTicketOfflineFirst(
        kind: String,
        category: String,
        subject: String,
        details: String
    ): RepoResult<List<CachedSupportTicket>> = withContext(Dispatchers.IO) {
        ensureDeviceIdentity()
        val validation = NativeAuthEngine.validateTicket(kind, category, subject, details)
        if (!validation.valid) {
            return@withContext RepoResult.Error(
                message = NativeAuthEngine.sanitizeError(!BuildConfig.DEBUG, false, 400, validation.errorCode)
            )
        }
        val now = System.currentTimeMillis() / 1000L
        val localId = "local_${UUID.randomUUID()}"
        val localTicket = CachedSupportTicket(
            ticketId = localId,
            kind = validation.kind,
            category = validation.category,
            subject = validation.subject,
            details = validation.details,
            status = "queued",
            createdAtEpoch = now,
            pendingUpload = true
        )
        val updatedList = (listOf(localTicket) + vault.loadCachedSupportTickets()).take(50)
        vault.saveCachedSupportTickets(updatedList)

        vault.enqueueSyncAction(
            PendingSyncAction(
                actionId = UUID.randomUUID().toString(),
                type = PendingSyncType.SUBMIT_TICKET,
                createdAtEpoch = now,
                ticketKind = validation.kind,
                ticketCategory = validation.category,
                ticketSubject = validation.subject,
                ticketDetails = validation.details,
                localTicketId = localId
            )
        )
        ProfileSyncWorker.schedule(context)

        if (!hasNetworkTransport()) {
            return@withContext RepoResult.Success(updatedList)
        }
        when (processPendingSyncQueue()) {
            QueueSyncOutcome.SessionRevoked -> RepoResult.Error("Session expired", sessionRevoked = true)
            else -> RepoResult.Success(vault.loadCachedSupportTickets())
        }
    }

    suspend fun exportUserDataJson(): RepoResult<String> = withContext(Dispatchers.IO) {
        ensureDeviceIdentity()
        val current = vault.loadSession() ?: return@withContext RepoResult.Error("Session expired", sessionRevoked = true)
        if (hasNetworkTransport()) {
            try {
                val freshSession = when (val refresh = verifyOrRefreshSession()) {
                    is RepoResult.Success -> refresh.data
                    is RepoResult.Error -> {
                        if (refresh.sessionRevoked) return@withContext refresh
                        current
                    }
                    is RepoResult.RateLimited -> current
                }
                val resp = api.exportAccountData("Bearer ${freshSession.accessToken}")
                val raw = resp.body()?.string()
                if (resp.isSuccessful && !raw.isNullOrBlank()) {
                    return@withContext RepoResult.Success(raw)
                }
            } catch (_: Exception) {
                // Fall back cleanly to encrypted cached account export below when server unreachable
            }
        }
        val fallbackAdapter = moshi.adapter(StoredSession::class.java)
        RepoResult.Success(fallbackAdapter.toJson(current.copy(accessToken = "[redacted]", refreshToken = "[redacted]")))
    }

    suspend fun sendDeleteAccountOtp(): RepoResult<PersistedRateLimit> = withContext(Dispatchers.IO) {
        ensureDeviceIdentity()
        val current = vault.loadSession() ?: return@withContext RepoResult.Error("Session expired", sessionRevoked = true)
        val now = System.currentTimeMillis() / 1000L
        val currentRl = vault.loadRateLimit()
        val localSnapshot = NativeAuthEngine.evaluateCooldown(
            nowEpochSeconds = now,
            resendAvailableAtEpoch = currentRl.resendAvailableAtEpoch,
            hourlyLockUntilEpoch = currentRl.hourlyLockUntilEpoch,
            attemptsInWindow = currentRl.attemptsInWindow
        )
        if (localSnapshot.remainingSeconds > 0) {
            return@withContext RepoResult.RateLimited(
                inHourlyCooldown = localSnapshot.inHourlyCooldown,
                retryAfterSeconds = localSnapshot.remainingSeconds
            )
        }
        if (!hasNetworkTransport()) {
            return@withContext RepoResult.Error(
                message = NativeAuthEngine.sanitizeError(!BuildConfig.DEBUG, true, 0, ""),
                isNetworkUnreachable = true
            )
        }
        try {
            val freshSession = when (val refresh = verifyOrRefreshSession()) {
                is RepoResult.Success -> refresh.data
                is RepoResult.Error -> {
                    if (refresh.sessionRevoked || refresh.isNetworkUnreachable) return@withContext refresh
                    current
                }
                is RepoResult.RateLimited -> current
            }
            val resp = api.sendDeleteAccountOtp("Bearer ${freshSession.accessToken}")
            val nowAfter = System.currentTimeMillis() / 1000L
            if (resp.isSuccessful) {
                val body = resp.body()
                val resendSec = (body?.resendAfterSeconds ?: 60).toLong()
                val updated = PersistedRateLimit(
                    resendAvailableAtEpoch = nowAfter + resendSec,
                    hourlyLockUntilEpoch = if (body?.inHourlyCooldown == true) nowAfter + 3600L else 0L,
                    attemptsInWindow = currentRl.attemptsInWindow + 1
                )
                vault.saveRateLimit(updated)
                RepoResult.Success(updated)
            } else if (resp.code() == 429) {
                val errorJson = resp.errorBody()?.string().orEmpty()
                val parsed = runCatching { otpSendAdapter.fromJson(errorJson) }.getOrNull()
                val retryAfter = (parsed?.retryAfterSeconds ?: 3600).toLong()
                val inHourly = parsed?.inHourlyCooldown ?: (retryAfter > 60)
                val updated = PersistedRateLimit(
                    resendAvailableAtEpoch = nowAfter + retryAfter,
                    hourlyLockUntilEpoch = if (inHourly) nowAfter + retryAfter else 0L,
                    attemptsInWindow = currentRl.attemptsInWindow
                )
                vault.saveRateLimit(updated)
                RepoResult.RateLimited(inHourly, retryAfter)
            } else {
                RepoResult.Error(
                    message = NativeAuthEngine.sanitizeError(!BuildConfig.DEBUG, false, resp.code(), "Failed to send verification code")
                )
            }
        } catch (e: Exception) {
            val unreachable = isUnreachableException(e)
            RepoResult.Error(
                message = NativeAuthEngine.sanitizeError(!BuildConfig.DEBUG, unreachable, 0, e.message.orEmpty()),
                isNetworkUnreachable = unreachable
            )
        }
    }

    suspend fun verifyAndScheduleDeleteAccount(
        reason: String,
        otp: String?,
        idToken: String?,
        nonce: String?
    ): RepoResult<DeleteAccountResponse> = withContext(Dispatchers.IO) {
        ensureDeviceIdentity()
        val current = vault.loadSession() ?: return@withContext RepoResult.Error("Session expired", sessionRevoked = true)
        if (!hasNetworkTransport()) {
            return@withContext RepoResult.Error(
                message = NativeAuthEngine.sanitizeError(!BuildConfig.DEBUG, true, 0, ""),
                isNetworkUnreachable = true
            )
        }
        try {
            val freshSession = when (val refresh = verifyOrRefreshSession()) {
                is RepoResult.Success -> refresh.data
                is RepoResult.Error -> {
                    if (refresh.sessionRevoked || refresh.isNetworkUnreachable) return@withContext refresh
                    current
                }
                is RepoResult.RateLimited -> current
            }
            val resp = api.verifyAndScheduleDelete(
                bearer = "Bearer ${freshSession.accessToken}",
                body = DeleteAccountRequest(
                    reason = reason,
                    otp = otp,
                    idToken = idToken,
                    nonce = nonce
                )
            )
            val body = resp.body()
            if (resp.isSuccessful && body != null) {
                cachedBearerToken = null
                cachedActiveUserId = null
                vault.clearSession()
                RepoResult.Success(body)
            } else {
                RepoResult.Error(
                    message = NativeAuthEngine.sanitizeError(!BuildConfig.DEBUG, false, resp.code(), "Ownership verification failed")
                )
            }
        } catch (e: Exception) {
            val unreachable = isUnreachableException(e)
            RepoResult.Error(
                message = NativeAuthEngine.sanitizeError(!BuildConfig.DEBUG, unreachable, 0, e.message.orEmpty()),
                isNetworkUnreachable = unreachable
            )
        }
    }

    suspend fun uploadPostMediaFromFile(
        file: File,
        mediaKind: String,
        declaredExt: String,
        mimeType: String,
        idempotencyKey: String,
        trimStartMs: Long = 0L,
        trimEndMs: Long = 0L,
        onProgress: (Float) -> Unit
    ): RepoResult<MediaUploadResponse> = withContext(Dispatchers.IO) {
        val totalLen = file.length().coerceAtLeast(1L)
        val body = StreamingProgressRequestBody(
            contentType = mimeType.toMediaType(),
            expectedBytes = totalLen,
            streamOpener = { file.inputStream() },
            onProgress = onProgress
        )
        executeUploadMedia(mediaKind, declaredExt, idempotencyKey, trimStartMs, trimEndMs, body)
    }

    suspend fun uploadPostMediaFromUri(
        uri: Uri,
        mediaKind: String,
        declaredExt: String,
        mimeType: String,
        idempotencyKey: String,
        trimStartMs: Long = 0L,
        trimEndMs: Long = 0L,
        onProgress: (Float) -> Unit
    ): RepoResult<MediaUploadResponse> = withContext(Dispatchers.IO) {
        val totalLen = MediaProcessor.queryUriSize(context, uri).coerceAtLeast(1L)
        val body = StreamingProgressRequestBody(
            contentType = mimeType.toMediaType(),
            expectedBytes = totalLen,
            streamOpener = {
                context.contentResolver.openInputStream(uri)
                    ?: throw IOException("Unable to open media stream")
            },
            onProgress = onProgress
        )
        executeUploadMedia(mediaKind, declaredExt, idempotencyKey, trimStartMs, trimEndMs, body)
    }

    private suspend fun executeUploadMedia(
        mediaKind: String,
        declaredExt: String,
        idempotencyKey: String,
        trimStartMs: Long,
        trimEndMs: Long,
        body: RequestBody
    ): RepoResult<MediaUploadResponse> {
        ensureDeviceIdentity()
        val current = vault.loadSession() ?: return RepoResult.Error("Session expired", sessionRevoked = true)
        if (!hasNetworkTransport()) {
            return RepoResult.Error(
                message = NativeAuthEngine.sanitizeError(!BuildConfig.DEBUG, true, 0, ""),
                isNetworkUnreachable = true
            )
        }
        return try {
            val freshSession = when (val refresh = verifyOrRefreshSession()) {
                is RepoResult.Success -> refresh.data
                is RepoResult.Error -> {
                    if (refresh.sessionRevoked || refresh.isNetworkUnreachable) return refresh
                    current
                }
                is RepoResult.RateLimited -> current
            }
            val resp = uploadApi.uploadPostMedia(
                bearer = "Bearer ${freshSession.accessToken}",
                mediaKind = mediaKind,
                declaredExt = declaredExt,
                idempotencyKey = idempotencyKey,
                trimStartMs = trimStartMs,
                trimEndMs = trimEndMs,
                payload = body
            )
            val respBody = resp.body()
            if (resp.isSuccessful && respBody != null) {
                RepoResult.Success(respBody)
            } else {
                RepoResult.Error(
                    message = NativeAuthEngine.sanitizeError(!BuildConfig.DEBUG, false, resp.code(), "Upload failed")
                )
            }
        } catch (e: Exception) {
            val unreachable = isUnreachableException(e)
            RepoResult.Error(
                message = NativeAuthEngine.sanitizeError(!BuildConfig.DEBUG, unreachable, 0, e.message.orEmpty()),
                isNetworkUnreachable = unreachable
            )
        }
    }

    suspend fun createPost(request: CreatePostRequest): RepoResult<CreatePostResponse> = withContext(Dispatchers.IO) {
        ensureDeviceIdentity()
        val current = vault.loadSession() ?: return@withContext RepoResult.Error("Session expired", sessionRevoked = true)
        if (!hasNetworkTransport()) {
            return@withContext RepoResult.Error(
                message = NativeAuthEngine.sanitizeError(!BuildConfig.DEBUG, true, 0, ""),
                isNetworkUnreachable = true
            )
        }
        try {
            val freshSession = when (val refresh = verifyOrRefreshSession()) {
                is RepoResult.Success -> refresh.data
                is RepoResult.Error -> {
                    if (refresh.sessionRevoked || refresh.isNetworkUnreachable) return@withContext refresh
                    current
                }
                is RepoResult.RateLimited -> current
            }
            val resp = api.createPost("Bearer ${freshSession.accessToken}", request)
            val body = resp.body()
            if (resp.isSuccessful && body != null) {
                RepoResult.Success(body)
            } else {
                RepoResult.Error(
                    message = NativeAuthEngine.sanitizeError(!BuildConfig.DEBUG, false, resp.code(), "Failed to create post")
                )
            }
        } catch (e: Exception) {
            val unreachable = isUnreachableException(e)
            RepoResult.Error(
                message = NativeAuthEngine.sanitizeError(!BuildConfig.DEBUG, unreachable, 0, e.message.orEmpty()),
                isNetworkUnreachable = unreachable
            )
        }
    }

    suspend fun getPostStatus(postId: String): RepoResult<PostStatusResponse> = withContext(Dispatchers.IO) {
        ensureDeviceIdentity()
        val current = vault.loadSession() ?: return@withContext RepoResult.Error("Session expired", sessionRevoked = true)
        if (!hasNetworkTransport()) {
            return@withContext RepoResult.Error(
                message = NativeAuthEngine.sanitizeError(!BuildConfig.DEBUG, true, 0, ""),
                isNetworkUnreachable = true
            )
        }
        try {
            val resp = api.getPostStatus("Bearer ${current.accessToken}", postId)
            val body = resp.body()
            if (resp.isSuccessful && body != null) {
                RepoResult.Success(body)
            } else {
                RepoResult.Error(
                    message = NativeAuthEngine.sanitizeError(!BuildConfig.DEBUG, false, resp.code(), "Status check failed")
                )
            }
        } catch (e: Exception) {
            val unreachable = isUnreachableException(e)
            RepoResult.Error(
                message = NativeAuthEngine.sanitizeError(!BuildConfig.DEBUG, unreachable, 0, e.message.orEmpty()),
                isNetworkUnreachable = unreachable
            )
        }
    }

    private class StreamingProgressRequestBody(
        private val contentType: MediaType,
        private val expectedBytes: Long,
        private val streamOpener: () -> java.io.InputStream,
        private val onProgress: (Float) -> Unit
    ) : RequestBody() {
        override fun contentType(): MediaType = contentType
        override fun contentLength(): Long = expectedBytes
        override fun writeTo(sink: BufferedSink) {
            val buf = ByteArray(65536)
            var uploaded = 0L
            streamOpener().use { input ->
                while (true) {
                    val read = input.read(buf)
                    if (read <= 0) break
                    sink.write(buf, 0, read)
                    uploaded += read
                    val pct = (uploaded.toFloat() / expectedBytes.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
                    onProgress(pct)
                }
            }
            sink.flush()
        }
    }

    private fun mapPublicProfileDto(dto: PublicProfileDto): CachedPublicProfile {
        val now = System.currentTimeMillis() / 1000L
        return CachedPublicProfile(
            userId = dto.userId,
            displayName = dto.displayName.ifBlank { "telefamuser" },
            username = dto.username.ifBlank { "telefamuser" },
            customNickname = dto.customNickname,
            bio = dto.bio,
            countryIso = dto.countryIso,
            avatarUrl = NetworkClientFactory.resolveMediaUrl(dto.avatarUrl),
            coverImages = dto.coverImages.map {
                CachedCoverImage(
                    id = it.id,
                    remoteUrl = NetworkClientFactory.resolveMediaUrl(it.url),
                    localPath = "",
                    fingerprintSha256 = it.fingerprintSha256,
                    pendingUpload = false
                )
            },
            followersCount = dto.followersCount,
            followingCount = dto.followingCount,
            subscribersCount = dto.subscribersCount,
            privacyShowFollowers = dto.privacyShowFollowers,
            privacyShowFollowing = dto.privacyShowFollowing,
            privacyShowSubscribers = dto.privacyShowSubscribers,
            iFollow = dto.iFollow,
            followsMe = dto.followsMe,
            isSelf = dto.isSelf,
            cachedAtEpoch = now
        )
    }

    suspend fun logout() = withContext(Dispatchers.IO) {
        ensureDeviceIdentity()
        val session = vault.loadSession()
        if (session != null && hasNetworkTransport()) {
            runCatching { api.logout("Bearer ${session.accessToken}") }
        }
        cachedBearerToken = null
        cachedActiveUserId = null
        vault.clearSession()
    }

    private fun applySettingsPayloadToSession(
        current: StoredSession,
        s: AccountSettingsPayload
    ): StoredSession {
        return current.copy(
            privateAccount = s.privateAccount,
            privacyViewProfile = s.privacyViewProfile,
            privacyMessageRequest = s.privacyMessageRequest,
            privacyCopyMessages = s.privacyCopyMessages,
            privacyDownloadMedia = s.privacyDownloadMedia,
            privacyForwardMessages = s.privacyForwardMessages,
            privacyScreenshotChats = s.privacyScreenshotChats,
            privacyFollowersScope = s.privacyFollowersScope,
            privacyFollowingScope = s.privacyFollowingScope,
            privacySubscribersScope = s.privacySubscribersScope,
            privacyShowFollowers = s.privacyFollowersScope != "nobody",
            privacyShowFollowing = s.privacyFollowingScope != "nobody",
            privacyShowSubscribers = s.privacySubscribersScope != "nobody",
            privacyOnlineIndicator = s.privacyOnlineIndicator,
            privacyTypingIndicator = s.privacyTypingIndicator,
            privacyLastSeen = s.privacyLastSeen,
            privacyReadReceipts = s.privacyReadReceipts,
            privacyDeliveryStatus = s.privacyDeliveryStatus,
            notifPush = s.notifPush,
            notifEmail = s.notifEmail,
            notifSms = s.notifSms,
            prefSuggestedContent = s.prefSuggestedContent,
            prefLanguage = s.prefLanguage,
            prefVideoQuality = s.prefVideoQuality
        )
    }

    private fun buildSessionFromAuth(
        body: AuthSessionResponse,
        fallbackPhone: String,
        isGoogleLogin: Boolean
    ): StoredSession {
        val now = System.currentTimeMillis() / 1000L
        val email = body.email.orEmpty()
        val rawName = body.displayName.orEmpty()
        val resolvedName = NativeAuthEngine.deriveDefaultDisplayName(email, rawName)
        val randomBits = SecureRandom().nextLong()
        val resolvedUsername = body.username?.takeIf { it.isNotBlank() }
            ?: NativeAuthEngine.formatRandomUsername(randomBits)
        val detectedCountry = if (isGoogleLogin && body.countryIso.isNullOrBlank()) {
            DeviceSignalDetector.detectCountryIsoSilently(context)
        } else {
            body.countryIso.orEmpty()
        }

        val covers = body.coverImages.orEmpty().map {
            CachedCoverImage(
                id = it.id,
                remoteUrl = NetworkClientFactory.resolveMediaUrl(it.url),
                localPath = "",
                fingerprintSha256 = it.fingerprintSha256,
                pendingUpload = false
            )
        }

        val folScope = body.privacyFollowersScope ?: if (body.privacyShowFollowers == false) "nobody" else "anyone"
        val fingScope = body.privacyFollowingScope ?: if (body.privacyShowFollowing == false) "nobody" else "anyone"
        val subsScope = body.privacySubscribersScope ?: if (body.privacyShowSubscribers == false) "nobody" else "anyone"

        return StoredSession(
            accessToken = body.accessToken,
            refreshToken = body.refreshToken,
            userId = body.userId,
            role = body.role,
            authMethod = body.authMethod?.takeIf { it.isNotBlank() } ?: if (isGoogleLogin) "google" else "phone",
            phoneDisplay = fallbackPhone.ifBlank { body.phone.orEmpty() },
            phoneVerified = body.phoneVerified ?: fallbackPhone.isNotBlank(),
            email = email,
            displayName = resolvedName,
            username = resolvedUsername,
            bio = body.bio.orEmpty(),
            countryIso = detectedCountry,
            gender = body.gender?.takeIf { it.isNotBlank() } ?: "prefer_not_to_say",
            dateOfBirth = body.dateOfBirth.orEmpty(),
            avatarUrl = body.avatarUrl?.let { NetworkClientFactory.resolveMediaUrl(it) }.orEmpty(),
            localAvatarPath = "",
            coverImages = covers,
            followersCount = body.followersCount ?: 0,
            followingCount = body.followingCount ?: 0,
            subscribersCount = body.subscribersCount ?: 0,
            privacyShowFollowers = body.privacyShowFollowers ?: (folScope != "nobody"),
            privacyShowFollowing = body.privacyShowFollowing ?: (fingScope != "nobody"),
            privacyShowSubscribers = body.privacyShowSubscribers ?: (subsScope != "nobody"),
            privateAccount = body.privateAccount ?: false,
            privacyViewProfile = body.privacyViewProfile ?: "anyone",
            privacyMessageRequest = body.privacyMessageRequest ?: "anyone",
            privacyCopyMessages = body.privacyCopyMessages ?: "anyone",
            privacyDownloadMedia = body.privacyDownloadMedia ?: "anyone",
            privacyForwardMessages = body.privacyForwardMessages ?: "anyone",
            privacyScreenshotChats = body.privacyScreenshotChats ?: "anyone",
            privacyFollowersScope = folScope,
            privacyFollowingScope = fingScope,
            privacySubscribersScope = subsScope,
            privacyOnlineIndicator = body.privacyOnlineIndicator ?: true,
            privacyTypingIndicator = body.privacyTypingIndicator ?: true,
            privacyLastSeen = body.privacyLastSeen ?: "anyone",
            privacyReadReceipts = body.privacyReadReceipts ?: true,
            privacyDeliveryStatus = body.privacyDeliveryStatus ?: true,
            notifPush = body.notifPush ?: true,
            notifEmail = body.notifEmail ?: true,
            notifSms = body.notifSms ?: false,
            prefSuggestedContent = body.prefSuggestedContent ?: true,
            prefLanguage = body.prefLanguage ?: "en",
            prefVideoQuality = body.prefVideoQuality ?: "auto",
            accessTokenExpiresAtEpoch = now + body.expiresIn.toLong(),
            cachedAtEpoch = now
        )
    }

    private fun mergeAuthIntoSession(
        current: StoredSession,
        body: AuthSessionResponse,
        now: Long
    ): StoredSession {
        val covers = body.coverImages?.map { dto ->
            val existingLocal = current.coverImages.firstOrNull { it.id == dto.id }?.localPath.orEmpty()
            CachedCoverImage(
                id = dto.id,
                remoteUrl = NetworkClientFactory.resolveMediaUrl(dto.url),
                localPath = existingLocal,
                fingerprintSha256 = dto.fingerprintSha256,
                pendingUpload = false
            )
        } ?: current.coverImages

        val pendingLocalCovers = current.coverImages.filter { it.pendingUpload }
        return current.copy(
            accessToken = body.accessToken,
            refreshToken = body.refreshToken,
            role = body.role,
            userId = body.userId,
            authMethod = body.authMethod?.takeIf { it.isNotBlank() } ?: current.authMethod,
            phoneDisplay = body.phone?.takeIf { it.isNotBlank() } ?: current.phoneDisplay,
            phoneVerified = body.phoneVerified ?: current.phoneVerified,
            email = body.email?.takeIf { it.isNotBlank() } ?: current.email,
            displayName = body.displayName?.takeIf { it.isNotBlank() } ?: current.displayName,
            username = body.username?.takeIf { it.isNotBlank() } ?: current.username,
            bio = body.bio ?: current.bio,
            countryIso = body.countryIso?.takeIf { it.isNotBlank() } ?: current.countryIso,
            gender = body.gender?.takeIf { it.isNotBlank() } ?: current.gender,
            dateOfBirth = body.dateOfBirth ?: current.dateOfBirth,
            avatarUrl = body.avatarUrl?.let { NetworkClientFactory.resolveMediaUrl(it) }?.takeIf { it.isNotBlank() } ?: current.avatarUrl,
            coverImages = (covers + pendingLocalCovers).take(5),
            followersCount = body.followersCount ?: current.followersCount,
            followingCount = body.followingCount ?: current.followingCount,
            subscribersCount = body.subscribersCount ?: current.subscribersCount,
            privacyShowFollowers = body.privacyShowFollowers ?: current.privacyShowFollowers,
            privacyShowFollowing = body.privacyShowFollowing ?: current.privacyShowFollowing,
            privacyShowSubscribers = body.privacyShowSubscribers ?: current.privacyShowSubscribers,
            privateAccount = body.privateAccount ?: current.privateAccount,
            privacyViewProfile = body.privacyViewProfile ?: current.privacyViewProfile,
            privacyMessageRequest = body.privacyMessageRequest ?: current.privacyMessageRequest,
            privacyCopyMessages = body.privacyCopyMessages ?: current.privacyCopyMessages,
            privacyDownloadMedia = body.privacyDownloadMedia ?: current.privacyDownloadMedia,
            privacyForwardMessages = body.privacyForwardMessages ?: current.privacyForwardMessages,
            privacyScreenshotChats = body.privacyScreenshotChats ?: current.privacyScreenshotChats,
            privacyFollowersScope = body.privacyFollowersScope ?: current.privacyFollowersScope,
            privacyFollowingScope = body.privacyFollowingScope ?: current.privacyFollowingScope,
            privacySubscribersScope = body.privacySubscribersScope ?: current.privacySubscribersScope,
            privacyOnlineIndicator = body.privacyOnlineIndicator ?: current.privacyOnlineIndicator,
            privacyTypingIndicator = body.privacyTypingIndicator ?: current.privacyTypingIndicator,
            privacyLastSeen = body.privacyLastSeen ?: current.privacyLastSeen,
            privacyReadReceipts = body.privacyReadReceipts ?: current.privacyReadReceipts,
            privacyDeliveryStatus = body.privacyDeliveryStatus ?: current.privacyDeliveryStatus,
            notifPush = body.notifPush ?: current.notifPush,
            notifEmail = body.notifEmail ?: current.notifEmail,
            notifSms = body.notifSms ?: current.notifSms,
            prefSuggestedContent = body.prefSuggestedContent ?: current.prefSuggestedContent,
            prefLanguage = body.prefLanguage ?: current.prefLanguage,
            prefVideoQuality = body.prefVideoQuality ?: current.prefVideoQuality,
            accessTokenExpiresAtEpoch = now + body.expiresIn.toLong(),
            cachedAtEpoch = now
        )
    }

    private fun mergeProfileIntoSession(
        current: StoredSession,
        body: UserProfileResponse
    ): StoredSession {
        val serverCovers = body.coverImages?.map { dto ->
            val existingLocal = current.coverImages.firstOrNull { it.id == dto.id }?.localPath.orEmpty()
            CachedCoverImage(
                id = dto.id,
                remoteUrl = NetworkClientFactory.resolveMediaUrl(dto.url),
                localPath = existingLocal,
                fingerprintSha256 = dto.fingerprintSha256,
                pendingUpload = false
            )
        } ?: emptyList()

        val pendingLocalCovers = current.coverImages.filter { it.pendingUpload }
        val mergedCovers = if (body.coverImages != null) {
            (serverCovers + pendingLocalCovers).take(5)
        } else {
            current.coverImages
        }

        return current.copy(
            userId = body.userId,
            role = body.role,
            authMethod = body.authMethod?.takeIf { it.isNotBlank() } ?: current.authMethod,
            phoneDisplay = body.phone?.takeIf { it.isNotBlank() } ?: current.phoneDisplay,
            phoneVerified = body.phoneVerified ?: current.phoneVerified,
            email = body.email?.takeIf { it.isNotBlank() } ?: current.email,
            displayName = body.displayName?.takeIf { it.isNotBlank() } ?: current.displayName,
            username = body.username?.takeIf { it.isNotBlank() } ?: current.username,
            bio = body.bio ?: current.bio,
            countryIso = body.countryIso?.takeIf { it.isNotBlank() } ?: current.countryIso,
            gender = body.gender?.takeIf { it.isNotBlank() } ?: current.gender,
            dateOfBirth = body.dateOfBirth ?: current.dateOfBirth,
            avatarUrl = body.avatarUrl?.let { NetworkClientFactory.resolveMediaUrl(it) }?.takeIf { it.isNotBlank() } ?: current.avatarUrl,
            coverImages = mergedCovers,
            followersCount = body.followersCount ?: current.followersCount,
            followingCount = body.followingCount ?: current.followingCount,
            subscribersCount = body.subscribersCount ?: current.subscribersCount,
            privacyShowFollowers = body.privacyShowFollowers ?: current.privacyShowFollowers,
            privacyShowFollowing = body.privacyShowFollowing ?: current.privacyShowFollowing,
            privacyShowSubscribers = body.privacyShowSubscribers ?: current.privacyShowSubscribers,
            privateAccount = body.privateAccount ?: current.privateAccount,
            privacyViewProfile = body.privacyViewProfile ?: current.privacyViewProfile,
            privacyMessageRequest = body.privacyMessageRequest ?: current.privacyMessageRequest,
            privacyCopyMessages = body.privacyCopyMessages ?: current.privacyCopyMessages,
            privacyDownloadMedia = body.privacyDownloadMedia ?: current.privacyDownloadMedia,
            privacyForwardMessages = body.privacyForwardMessages ?: current.privacyForwardMessages,
            privacyScreenshotChats = body.privacyScreenshotChats ?: current.privacyScreenshotChats,
            privacyFollowersScope = body.privacyFollowersScope ?: current.privacyFollowersScope,
            privacyFollowingScope = body.privacyFollowingScope ?: current.privacyFollowingScope,
            privacySubscribersScope = body.privacySubscribersScope ?: current.privacySubscribersScope,
            privacyOnlineIndicator = body.privacyOnlineIndicator ?: current.privacyOnlineIndicator,
            privacyTypingIndicator = body.privacyTypingIndicator ?: current.privacyTypingIndicator,
            privacyLastSeen = body.privacyLastSeen ?: current.privacyLastSeen,
            privacyReadReceipts = body.privacyReadReceipts ?: current.privacyReadReceipts,
            privacyDeliveryStatus = body.privacyDeliveryStatus ?: current.privacyDeliveryStatus,
            notifPush = body.notifPush ?: current.notifPush,
            notifEmail = body.notifEmail ?: current.notifEmail,
            notifSms = body.notifSms ?: current.notifSms,
            prefSuggestedContent = body.prefSuggestedContent ?: current.prefSuggestedContent,
            prefLanguage = body.prefLanguage ?: current.prefLanguage,
            prefVideoQuality = body.prefVideoQuality ?: current.prefVideoQuality
        )
    }

    private fun hasNetworkTransport(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val active = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(active) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    private fun isUnreachableException(t: Throwable): Boolean {
        return t is UnknownHostException ||
            t is ConnectException ||
            t is NoRouteToHostException ||
            t is SocketTimeoutException ||
            t is SocketException ||
            (t is IOException && t.cause?.let(::isUnreachableException) == true)
    }
}
