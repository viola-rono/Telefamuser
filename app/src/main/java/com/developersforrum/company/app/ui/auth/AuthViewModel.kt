package com.developersforrum.company.app.ui.auth

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.graphics.RectF
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.developersforrum.company.app.BuildConfig
import com.developersforrum.company.app.data.repository.AuthRepository
import com.developersforrum.company.app.data.repository.QueueSyncOutcome
import com.developersforrum.company.app.data.repository.RepoResult
import com.developersforrum.company.app.data.sync.ProfileSyncWorker
import com.developersforrum.company.app.data.sync.SessionSyncBus
import com.developersforrum.company.app.nativecore.CountryItem
import com.developersforrum.company.app.nativecore.NativeAuthEngine
import com.developersforrum.company.app.security.AccountSettingsPayload
import com.developersforrum.company.app.security.CachedBlockedUser
import com.developersforrum.company.app.security.CachedCommunityMember
import com.developersforrum.company.app.security.CachedPublicProfile
import com.developersforrum.company.app.security.CachedSupportTicket
import com.developersforrum.company.app.security.DecodedPickResult
import com.developersforrum.company.app.security.DeviceSignalDetector
import com.developersforrum.company.app.security.GoogleAuthOutcome
import com.developersforrum.company.app.security.GoogleSignInHelper
import com.developersforrum.company.app.security.MediaProcessor
import com.developersforrum.company.app.security.PersistedRateLimit
import com.developersforrum.company.app.security.SavedAccountSummary
import com.developersforrum.company.app.security.StoredSession
import com.developersforrum.company.app.data.remote.CreatePostRequest
import com.developersforrum.company.app.data.remote.PostAttachmentDto
import com.developersforrum.company.app.security.VideoPickResult
import com.developersforrum.company.app.ui.post.PostAudience
import com.developersforrum.company.app.ui.post.PostComposerCatalog
import com.developersforrum.company.app.ui.post.PostComposerState
import com.developersforrum.company.app.ui.post.PostPublishStep
import com.developersforrum.company.app.ui.post.PostScreenMode
import com.developersforrum.company.app.ui.post.SelectedPostPhoto
import com.developersforrum.company.app.ui.post.SelectedPostVideo
import com.developersforrum.company.app.ui.post.toHexRgb
import androidx.compose.ui.graphics.Color
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import java.util.Calendar
import java.util.UUID

enum class AuthStep {
    PHONE_ENTRY,
    OTP_VERIFICATION,
    AUTHENTICATED
}

enum class HomeTab {
    HOME,
    COMMUNITIES,
    POST,
    CHATS,
    PROFILE
}

enum class TopOverlayAction {
    NONE,
    SEARCH,
    NOTIFICATIONS,
    REELS
}

enum class ProfileContentTab {
    POSTS,
    REPOSTS,
    LOCKED,
    SAVED
}

enum class CommunityTab(val apiKey: String) {
    ALL("all"),
    FOLLOWERS("followers"),
    FOLLOWING("following"),
    GROUPS("groups"),
    CHANNELS("channels")
}

enum class CommunitySort(val apiKey: String) {
    DEFAULT("default"),
    SUGGESTED("suggested"),
    FOLLOWERS("followers"),
    NEWEST("newest")
}

enum class SettingsRoute {
    MAIN,
    ADD_ACCOUNT,
    DELETE_ACCOUNT,
    ACCOUNT_PRIVACY,
    SHARE_PROFILE,
    NOTIFICATIONS,
    CONTENT_PREFERENCES,
    PRIVACY_SECURITY,
    BLOCKED_ACCOUNTS,
    REPORT_PROBLEM,
    SAFETY_CENTER,
    HELP_SUPPORT,
    TERMS_POLICIES,
    ABOUT
}

enum class DeleteAccountStep {
    REASON,
    DATA_EXPORT,
    VERIFY_OWNERSHIP,
    SCHEDULED_DONE
}

data class PendingCropRequest(
    val bitmap: Bitmap,
    val isAvatar: Boolean
)

data class AuthUiState(
    val step: AuthStep = AuthStep.PHONE_ENTRY,
    val selectedTab: HomeTab = HomeTab.HOME,
    val topOverlay: TopOverlayAction = TopOverlayAction.NONE,
    val profileTab: ProfileContentTab = ProfileContentTab.POSTS,
    val countries: List<CountryItem> = emptyList(),
    val selectedCountry: CountryItem = CountryItem("KE", "+254", "Kenya", "\uD83C\uDDF0\uD83C\uDDEA", 9, 9),
    val phoneInput: String = "",
    val e164Phone: String = "",
    val formattedPhone: String = "",
    val otpCode: String = "",
    val isLoading: Boolean = false,
    val isGoogleLoading: Boolean = false,
    val isProfileRefreshing: Boolean = false,
    val isSavingProfile: Boolean = false,
    val isProcessingMedia: Boolean = false,
    val isNetworkUnreachable: Boolean = false,
    val pendingSyncCount: Int = 0,
    val errorMessage: String? = null,
    val profileErrorMessage: String? = null,
    val cooldownFormatted: String = "00:00",
    val remainingCooldownSeconds: Long = 0L,
    val inHourlyCooldown: Boolean = false,
    val session: StoredSession? = null,
    val stableDeviceId: String = "",
    val showEditProfile: Boolean = false,
    val showSettingsModal: Boolean = false,
    val settingsRoute: SettingsRoute? = null,
    val settingsOpenedDirectly: Boolean = false,
    val settingsSearchQuery: String = "",
    val savedAccounts: List<SavedAccountSummary> = emptyList(),
    val isAddingAccountFlow: Boolean = false,
    val previousAccountUserIdBeforeAdd: String? = null,
    val accountRecoveredBanner: Boolean = false,
    val qrHexColor: String = "#D30712",
    val supportTickets: List<CachedSupportTicket> = emptyList(),
    val isTicketsLoading: Boolean = false,
    val isSubmittingTicket: Boolean = false,
    val ticketSubmitted: Boolean = false,
    val ticketErrorMessage: String? = null,
    val deleteStep: DeleteAccountStep = DeleteAccountStep.REASON,
    val deleteReasonCode: String = "taking_break",
    val deleteCustomNote: String = "",
    val exportedDataJson: String? = null,
    val isExportingData: Boolean = false,
    val deleteOtpSent: Boolean = false,
    val isSendingDeleteOtp: Boolean = false,
    val isDeletingAccount: Boolean = false,
    val deleteErrorMessage: String? = null,
    val deleteScheduledPurgeAt: String = "",
    val showCoverManager: Boolean = false,
    val pendingCrop: PendingCropRequest? = null,
    val profileOtpSentPhone: String = "",
    val profileOtpSentE164: String = "",
    val isProfileOtpSending: Boolean = false,
    val isProfileOtpVerifying: Boolean = false,
    val communityTab: CommunityTab = CommunityTab.ALL,
    val communitySort: CommunitySort = CommunitySort.DEFAULT,
    val communityQuery: String = "",
    val communityMembers: List<CachedCommunityMember> = emptyList(),
    val isCommunityLoading: Boolean = false,
    val isCommunityRefreshing: Boolean = false,
    val togglingFollowUserIds: Set<String> = emptySet(),
    val communityErrorMessage: String? = null,
    val publicProfileStack: List<String> = emptyList(),
    val activePublicProfile: CachedPublicProfile? = null,
    val isPublicProfileLoading: Boolean = false,
    val isTogglingPublicFollow: Boolean = false,
    val isUpdatingNickname: Boolean = false,
    val isBlockingUser: Boolean = false,
    val isSubmittingReport: Boolean = false,
    val reportSubmitted: Boolean = false,
    val publicProfileErrorMessage: String? = null,
    val connectionsModalKind: String? = null,
    val connectionsUsers: List<CachedCommunityMember> = emptyList(),
    val connectionsPrivacyRestricted: Boolean = false,
    val isConnectionsLoading: Boolean = false,
    val blockedUsers: List<CachedBlockedUser> = emptyList(),
    val isBlockedUsersLoading: Boolean = false,
    val isSavingPrivacy: Boolean = false,
    val pendingDeepLinkHandle: String? = null,
    val postComposer: PostComposerState = PostComposerState()
)

class AuthViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = AuthRepository(application.applicationContext)
    private val _uiState = MutableStateFlow(AuthUiState())
    val uiState: StateFlow<AuthUiState> = _uiState.asStateFlow()

    val authenticatedOkHttpClient: OkHttpClient by lazy {
        repository.authenticatedImageClient()
    }

    private var rateLimitState = PersistedRateLimit()
    private var countdownJob: Job? = null
    private var communityLoadJob: Job? = null
    private var communitySearchJob: Job? = null
    private var publicProfileLoadJob: Job? = null
    private var postPublishJob: Job? = null
    private var videoThumbJob: Job? = null

    init {
        bootstrap()
        observeNetworkRecovery()
        observeSessionSyncBus()
    }

    private fun bootstrap() {
        viewModelScope.launch {
            val context = getApplication<Application>().applicationContext
            val allCountries = NativeAuthEngine.allCountries
            val detectedIso = DeviceSignalDetector.detectCountryIsoSilently(context)
            val initialCountry = allCountries.firstOrNull { it.iso2 == detectedIso }
                ?: allCountries.firstOrNull { it.iso2 == "KE" }
                ?: _uiState.value.selectedCountry

            val deviceId = repository.ensureDeviceIdentity()
            rateLimitState = repository.loadRateLimit()
            val savedSession = repository.loadSavedSession()?.let { sess ->
                if (sess.countryIso.isBlank()) sess.copy(countryIso = detectedIso) else sess
            }
            val pendingCount = repository.loadPendingSyncCount()
            val savedAccounts = repository.listSavedAccounts()

            _uiState.update { state ->
                state.copy(
                    countries = allCountries,
                    selectedCountry = initialCountry,
                    stableDeviceId = deviceId,
                    session = savedSession,
                    savedAccounts = savedAccounts,
                    pendingSyncCount = pendingCount,
                    step = if (savedSession != null) AuthStep.AUTHENTICATED else AuthStep.PHONE_ENTRY
                )
            }

            syncCountdownLoop()

            if (savedSession != null) {
                syncSessionWithServer()
                if (pendingCount > 0) {
                    ProfileSyncWorker.schedule(context)
                }
                val queuedHandle = _uiState.value.pendingDeepLinkHandle
                if (!queuedHandle.isNullOrBlank()) {
                    _uiState.update { it.copy(pendingDeepLinkHandle = null) }
                    openPublicProfile(queuedHandle)
                }
            }
        }
    }

    private fun observeNetworkRecovery() {
        viewModelScope.launch {
            repository.observeConnectivity().collectLatest { online ->
                if (online) {
                    _uiState.update { it.copy(isNetworkUnreachable = false) }
                    if (_uiState.value.session != null) {
                        syncSessionWithServer()
                        if (repository.loadPendingSyncCount() > 0) {
                            when (repository.processPendingSyncQueue()) {
                                QueueSyncOutcome.Completed -> {
                                    _uiState.update { it.copy(pendingSyncCount = 0) }
                                }
                                QueueSyncOutcome.SessionRevoked -> {
                                    _uiState.update {
                                        it.copy(session = null, step = AuthStep.PHONE_ENTRY, pendingSyncCount = 0)
                                    }
                                }
                                QueueSyncOutcome.RetryLater -> {
                                    ProfileSyncWorker.schedule(getApplication())
                                }
                            }
                        }
                        if (_uiState.value.selectedTab == HomeTab.COMMUNITIES) {
                            loadCommunityMembers(isPullRefresh = false)
                        }
                    }
                }
            }
        }
    }

    private fun observeSessionSyncBus() {
        viewModelScope.launch {
            SessionSyncBus.sessionUpdates.collectLatest { updatedSession ->
                val count = repository.loadPendingSyncCount()
                _uiState.update {
                    it.copy(
                        session = updatedSession,
                        pendingSyncCount = count,
                        step = AuthStep.AUTHENTICATED
                    )
                }
            }
        }
    }

    private suspend fun syncSessionWithServer() {
        when (val res = repository.verifyOrRefreshSession()) {
            is RepoResult.Success -> {
                val pending = repository.loadPendingSyncCount()
                _uiState.update {
                    it.copy(
                        session = res.data,
                        step = AuthStep.AUTHENTICATED,
                        pendingSyncCount = pending,
                        isNetworkUnreachable = false
                    )
                }
            }
            is RepoResult.Error -> {
                if (res.sessionRevoked) {
                    _uiState.update {
                        it.copy(
                            session = null,
                            step = AuthStep.PHONE_ENTRY,
                            isNetworkUnreachable = false
                        )
                    }
                } else if (res.isNetworkUnreachable) {
                    _uiState.update { it.copy(isNetworkUnreachable = true) }
                }
            }
            is RepoResult.RateLimited -> Unit
        }
    }

    fun refreshProfilePullDown() {
        if (_uiState.value.isProfileRefreshing) return
        viewModelScope.launch {
            _uiState.update { it.copy(isProfileRefreshing = true, profileErrorMessage = null) }
            repository.processPendingSyncQueue()
            syncSessionWithServer()
            val pending = repository.loadPendingSyncCount()
            _uiState.update { it.copy(isProfileRefreshing = false, pendingSyncCount = pending) }
        }
    }

    fun selectHomeTab(tab: HomeTab) {
        _uiState.update {
            it.copy(
                selectedTab = tab,
                topOverlay = TopOverlayAction.NONE,
                publicProfileStack = emptyList(),
                activePublicProfile = null,
                publicProfileErrorMessage = null,
                connectionsModalKind = null
            )
        }
        if (tab == HomeTab.COMMUNITIES) {
            loadCommunityMembers(isPullRefresh = false)
        }
    }

    fun selectCommunityTab(tab: CommunityTab) {
        if (_uiState.value.communityTab == tab) return
        _uiState.update {
            it.copy(
                communityTab = tab,
                communityErrorMessage = null
            )
        }
        loadCommunityMembers(isPullRefresh = false)
    }

    fun selectCommunitySort(sort: CommunitySort) {
        if (_uiState.value.communitySort == sort) return
        _uiState.update { it.copy(communitySort = sort, communityErrorMessage = null) }
        loadCommunityMembers(isPullRefresh = false)
    }

    fun updateCommunityQuery(rawInput: String) {
        val cleaned = rawInput.filterNot { it == '\n' || it == '\r' || it == '%' || it == '<' || it == '>' }.take(48)
        _uiState.update { it.copy(communityQuery = cleaned, communityErrorMessage = null) }
        communitySearchJob?.cancel()
        communitySearchJob = viewModelScope.launch {
            delay(300L)
            loadCommunityMembers(isPullRefresh = false)
        }
    }

    fun refreshCommunityPullDown() {
        loadCommunityMembers(isPullRefresh = true)
    }

    fun dismissCommunityError() {
        _uiState.update { it.copy(communityErrorMessage = null) }
    }

    fun toggleFollowMember(member: CachedCommunityMember) {
        val current = _uiState.value
        if (current.togglingFollowUserIds.contains(member.userId)) return

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    togglingFollowUserIds = it.togglingFollowUserIds + member.userId,
                    communityErrorMessage = null
                )
            }
            when (val res = repository.toggleCommunityFollow(member.userId, member.iFollow)) {
                is RepoResult.Success -> {
                    val result = res.data
                    _uiState.update { state ->
                        val updatedMembers = if (state.communityTab == CommunityTab.FOLLOWING && !result.iFollow) {
                            state.communityMembers.filterNot { it.userId == result.targetUserId }
                        } else {
                            state.communityMembers.map { item ->
                                if (item.userId == result.targetUserId) {
                                    item.copy(iFollow = result.iFollow, followsMe = result.followsMe)
                                } else {
                                    item
                                }
                            }
                        }
                        state.copy(
                            communityMembers = updatedMembers,
                            togglingFollowUserIds = state.togglingFollowUserIds - member.userId,
                            isNetworkUnreachable = false
                        )
                    }
                }
                is RepoResult.Error -> {
                    if (res.sessionRevoked) {
                        _uiState.update {
                            it.copy(
                                togglingFollowUserIds = it.togglingFollowUserIds - member.userId,
                                session = null,
                                step = AuthStep.PHONE_ENTRY,
                                communityMembers = emptyList()
                            )
                        }
                    } else {
                        _uiState.update {
                            it.copy(
                                togglingFollowUserIds = it.togglingFollowUserIds - member.userId,
                                isNetworkUnreachable = res.isNetworkUnreachable,
                                communityErrorMessage = if (res.isNetworkUnreachable) null else res.message
                            )
                        }
                    }
                }
                is RepoResult.RateLimited -> {
                    _uiState.update {
                        it.copy(
                            togglingFollowUserIds = it.togglingFollowUserIds - member.userId,
                            communityErrorMessage = NativeAuthEngine.sanitizeError(
                                isReleaseBuild = !BuildConfig.DEBUG,
                                isUnreachable = false,
                                httpStatus = 429,
                                rawMessage = "rate_limit_or_risk_blocked"
                            )
                        )
                    }
                }
            }
        }
    }

    private fun loadCommunityMembers(isPullRefresh: Boolean) {
        val state = _uiState.value
        val tab = state.communityTab
        if (tab == CommunityTab.GROUPS || tab == CommunityTab.CHANNELS) {
            communityLoadJob?.cancel()
            _uiState.update {
                it.copy(
                    isCommunityLoading = false,
                    isCommunityRefreshing = false,
                    communityMembers = emptyList(),
                    communityErrorMessage = null
                )
            }
            return
        }

        communityLoadJob?.cancel()
        communityLoadJob = viewModelScope.launch {
            val cached = if (state.communityQuery.isBlank()) {
                repository.loadCachedCommunityMembers(tab.apiKey)
            } else {
                emptyList()
            }
            _uiState.update { current ->
                current.copy(
                    communityMembers = if (cached.isNotEmpty()) cached else if (state.communityQuery.isBlank()) emptyList() else current.communityMembers,
                    isCommunityLoading = !isPullRefresh && cached.isEmpty(),
                    isCommunityRefreshing = isPullRefresh,
                    communityErrorMessage = null
                )
            }

            when (val res = repository.fetchCommunityMembers(
                tab = tab.apiKey,
                rawQuery = _uiState.value.communityQuery,
                sort = _uiState.value.communitySort.apiKey
            )) {
                is RepoResult.Success -> {
                    _uiState.update {
                        it.copy(
                            communityMembers = res.data,
                            isCommunityLoading = false,
                            isCommunityRefreshing = false,
                            isNetworkUnreachable = false,
                            communityErrorMessage = null
                        )
                    }
                }
                is RepoResult.Error -> {
                    if (res.sessionRevoked) {
                        _uiState.update {
                            it.copy(
                                isCommunityLoading = false,
                                isCommunityRefreshing = false,
                                session = null,
                                step = AuthStep.PHONE_ENTRY,
                                communityMembers = emptyList()
                            )
                        }
                    } else {
                        _uiState.update {
                            it.copy(
                                isCommunityLoading = false,
                                isCommunityRefreshing = false,
                                isNetworkUnreachable = res.isNetworkUnreachable,
                                communityErrorMessage = if (res.isNetworkUnreachable) null else res.message
                            )
                        }
                    }
                }
                is RepoResult.RateLimited -> {
                    _uiState.update {
                        it.copy(isCommunityLoading = false, isCommunityRefreshing = false)
                    }
                }
            }
        }
    }

    fun selectTopAction(action: TopOverlayAction) {
        _uiState.update { state ->
            state.copy(
                topOverlay = if (state.topOverlay == action) TopOverlayAction.NONE else action
            )
        }
    }

    fun selectProfileContentTab(tab: ProfileContentTab) {
        _uiState.update { it.copy(profileTab = tab) }
    }

    fun openEditProfile(open: Boolean) {
        _uiState.update {
            it.copy(
                showEditProfile = open,
                profileErrorMessage = null,
                profileOtpSentPhone = "",
                profileOtpSentE164 = ""
            )
        }
    }

    fun openSettingsModal(open: Boolean) {
        if (open) {
            _uiState.update {
                it.copy(
                    showSettingsModal = true,
                    settingsRoute = SettingsRoute.MAIN,
                    settingsOpenedDirectly = false,
                    settingsSearchQuery = ""
                )
            }
            loadBlockedUsersInSettings()
            refreshSavedAccountsList()
        } else {
            _uiState.update {
                it.copy(
                    showSettingsModal = false,
                    settingsRoute = null,
                    settingsOpenedDirectly = false,
                    settingsSearchQuery = ""
                )
            }
        }
    }

    fun openShareProfileDirect() {
        _uiState.update {
            it.copy(
                showSettingsModal = true,
                settingsRoute = SettingsRoute.SHARE_PROFILE,
                settingsOpenedDirectly = true,
                settingsSearchQuery = ""
            )
        }
    }

    fun navigateSettingsRoute(route: SettingsRoute) {
        _uiState.update {
            it.copy(
                showSettingsModal = true,
                settingsRoute = route,
                ticketSubmitted = false,
                ticketErrorMessage = null,
                deleteErrorMessage = null
            )
        }
        when (route) {
            SettingsRoute.ADD_ACCOUNT -> refreshSavedAccountsList()
            SettingsRoute.BLOCKED_ACCOUNTS -> loadBlockedUsersInSettings()
            SettingsRoute.REPORT_PROBLEM, SettingsRoute.HELP_SUPPORT -> loadSupportTickets()
            SettingsRoute.DELETE_ACCOUNT -> {
                _uiState.update {
                    it.copy(
                        deleteStep = DeleteAccountStep.REASON,
                        deleteOtpSent = false,
                        deleteErrorMessage = null
                    )
                }
            }
            else -> Unit
        }
    }

    fun navigateSettingsBack() {
        val current = _uiState.value
        val route = current.settingsRoute ?: return
        if (route == SettingsRoute.MAIN || current.settingsOpenedDirectly) {
            openSettingsModal(false)
        } else {
            _uiState.update {
                it.copy(
                    settingsRoute = SettingsRoute.MAIN,
                    ticketErrorMessage = null,
                    deleteErrorMessage = null
                )
            }
        }
    }

    fun updateSettingsSearchQuery(query: String) {
        _uiState.update { it.copy(settingsSearchQuery = query.take(40)) }
    }

    fun selectQrColor(hexColor: String) {
        val valid = NativeAuthEngine.validateQrColor(hexColor)
        _uiState.update { it.copy(qrHexColor = valid) }
    }

    fun resetQrColor() {
        _uiState.update { it.copy(qrHexColor = "#D30712") }
    }

    private fun refreshSavedAccountsList() {
        viewModelScope.launch {
            val list = repository.listSavedAccounts()
            _uiState.update { it.copy(savedAccounts = list) }
        }
    }

    fun switchAccount(targetUserId: String) {
        viewModelScope.launch {
            val switched = repository.switchAccount(targetUserId) ?: return@launch
            val saved = repository.listSavedAccounts()
            val pending = repository.loadPendingSyncCount()
            _uiState.update {
                it.copy(
                    session = switched,
                    savedAccounts = saved,
                    pendingSyncCount = pending,
                    step = AuthStep.AUTHENTICATED,
                    selectedTab = HomeTab.HOME,
                    topOverlay = TopOverlayAction.NONE,
                    showSettingsModal = false,
                    settingsRoute = null,
                    settingsOpenedDirectly = false,
                    showEditProfile = false,
                    showCoverManager = false,
                    pendingCrop = null,
                    communityMembers = emptyList(),
                    communityQuery = "",
                    communityErrorMessage = null,
                    publicProfileStack = emptyList(),
                    activePublicProfile = null,
                    publicProfileErrorMessage = null,
                    connectionsModalKind = null,
                    connectionsUsers = emptyList(),
                    blockedUsers = emptyList(),
                    supportTickets = emptyList(),
                    isNetworkUnreachable = false
                )
            }
            syncSessionWithServer()
            if (pending > 0) {
                ProfileSyncWorker.schedule(getApplication())
            }
        }
    }

    fun removeSavedAccount(targetUserId: String) {
        viewModelScope.launch {
            val (activeSession, savedList) = repository.removeSavedAccount(targetUserId)
            if (activeSession == null) {
                GoogleSignInHelper.clearSession(getApplication())
                _uiState.update {
                    it.copy(
                        session = null,
                        savedAccounts = savedList,
                        step = AuthStep.PHONE_ENTRY,
                        settingsRoute = null,
                        showSettingsModal = false,
                        communityMembers = emptyList(),
                        publicProfileStack = emptyList(),
                        activePublicProfile = null,
                        blockedUsers = emptyList(),
                        supportTickets = emptyList()
                    )
                }
            } else {
                _uiState.update {
                    it.copy(
                        session = activeSession,
                        savedAccounts = savedList
                    )
                }
            }
        }
    }

    fun startAddAccountFlow() {
        viewModelScope.launch {
            val prevId = repository.prepareAddAccount()
            GoogleSignInHelper.clearSession(getApplication())
            _uiState.update {
                it.copy(
                    step = AuthStep.PHONE_ENTRY,
                    isAddingAccountFlow = true,
                    previousAccountUserIdBeforeAdd = prevId,
                    session = null,
                    otpCode = "",
                    phoneInput = "",
                    errorMessage = null,
                    showSettingsModal = false,
                    settingsRoute = null,
                    settingsOpenedDirectly = false,
                    showEditProfile = false,
                    showCoverManager = false,
                    pendingCrop = null,
                    communityMembers = emptyList(),
                    publicProfileStack = emptyList(),
                    activePublicProfile = null,
                    connectionsModalKind = null,
                    blockedUsers = emptyList(),
                    supportTickets = emptyList(),
                    isNetworkUnreachable = false
                )
            }
        }
    }

    fun cancelAddAccountFlow() {
        val prevId = _uiState.value.previousAccountUserIdBeforeAdd
        if (prevId.isNullOrBlank()) {
            _uiState.update { it.copy(isAddingAccountFlow = false, previousAccountUserIdBeforeAdd = null) }
            return
        }
        viewModelScope.launch {
            val restored = repository.cancelAddAccount(prevId)
            val saved = repository.listSavedAccounts()
            if (restored != null) {
                _uiState.update {
                    it.copy(
                        session = restored,
                        savedAccounts = saved,
                        step = AuthStep.AUTHENTICATED,
                        isAddingAccountFlow = false,
                        previousAccountUserIdBeforeAdd = null,
                        showSettingsModal = true,
                        settingsRoute = SettingsRoute.ADD_ACCOUNT,
                        errorMessage = null
                    )
                }
            } else {
                _uiState.update { it.copy(isAddingAccountFlow = false, previousAccountUserIdBeforeAdd = null) }
            }
        }
    }

    fun dismissAccountRecoveredBanner() {
        _uiState.update { it.copy(accountRecoveredBanner = false) }
    }

    fun openCoverManager(open: Boolean) {
        _uiState.update { it.copy(showCoverManager = open, profileErrorMessage = null) }
    }

    fun handleIncomingDeepLink(rawUri: String?) {
        if (rawUri.isNullOrBlank()) return
        val handle = NativeAuthEngine.parseProfileDeepLink(rawUri)
        if (handle.isBlank()) return
        if (_uiState.value.step == AuthStep.AUTHENTICATED && _uiState.value.session != null) {
            openPublicProfile(handle)
        } else {
            _uiState.update { it.copy(pendingDeepLinkHandle = handle) }
        }
    }

    fun openPublicProfile(targetLookup: String) {
        val clean = targetLookup.trim().removePrefix("@")
        if (clean.isBlank()) return
        _uiState.update { state ->
            val nextStack = if (state.publicProfileStack.lastOrNull().equals(clean, ignoreCase = true)) {
                state.publicProfileStack
            } else {
                state.publicProfileStack + clean
            }
            state.copy(
                publicProfileStack = nextStack,
                connectionsModalKind = null,
                connectionsUsers = emptyList(),
                connectionsPrivacyRestricted = false,
                publicProfileErrorMessage = null,
                reportSubmitted = false
            )
        }
        loadPublicProfileInternal(clean)
    }

    fun refreshActivePublicProfile() {
        val activeTarget = _uiState.value.publicProfileStack.lastOrNull() ?: return
        loadPublicProfileInternal(activeTarget)
    }

    fun popPublicProfile() {
        publicProfileLoadJob?.cancel()
        val stack = _uiState.value.publicProfileStack
        if (stack.size <= 1) {
            _uiState.update {
                it.copy(
                    publicProfileStack = emptyList(),
                    activePublicProfile = null,
                    isPublicProfileLoading = false,
                    publicProfileErrorMessage = null,
                    connectionsModalKind = null,
                    reportSubmitted = false
                )
            }
        } else {
            val popped = stack.dropLast(1)
            val prevTarget = popped.last()
            _uiState.update {
                it.copy(
                    publicProfileStack = popped,
                    connectionsModalKind = null,
                    publicProfileErrorMessage = null,
                    reportSubmitted = false
                )
            }
            loadPublicProfileInternal(prevTarget)
        }
    }

    private fun loadPublicProfileInternal(targetLookup: String) {
        publicProfileLoadJob?.cancel()
        publicProfileLoadJob = viewModelScope.launch {
            val cached = repository.loadCachedPublicProfile(targetLookup)
            _uiState.update {
                it.copy(
                    activePublicProfile = cached,
                    isPublicProfileLoading = cached == null,
                    publicProfileErrorMessage = null
                )
            }
            when (val res = repository.fetchPublicProfile(targetLookup)) {
                is RepoResult.Success -> {
                    _uiState.update {
                        it.copy(
                            activePublicProfile = res.data,
                            isPublicProfileLoading = false,
                            isNetworkUnreachable = false,
                            publicProfileErrorMessage = null
                        )
                    }
                }
                is RepoResult.Error -> {
                    if (res.sessionRevoked) {
                        _uiState.update {
                            it.copy(
                                isPublicProfileLoading = false,
                                session = null,
                                step = AuthStep.PHONE_ENTRY,
                                publicProfileStack = emptyList(),
                                activePublicProfile = null
                            )
                        }
                    } else {
                        _uiState.update {
                            it.copy(
                                isPublicProfileLoading = false,
                                isNetworkUnreachable = res.isNetworkUnreachable,
                                publicProfileErrorMessage = if (res.isNetworkUnreachable) null else res.message
                            )
                        }
                    }
                }
                is RepoResult.RateLimited -> {
                    _uiState.update { it.copy(isPublicProfileLoading = false) }
                }
            }
        }
    }

    fun toggleFollowOnActivePublicProfile() {
        val current = _uiState.value
        val profile = current.activePublicProfile ?: return
        if (profile.isSelf || current.isTogglingPublicFollow) return

        viewModelScope.launch {
            _uiState.update { it.copy(isTogglingPublicFollow = true, publicProfileErrorMessage = null) }
            when (val res = repository.toggleCommunityFollow(profile.userId, profile.iFollow)) {
                is RepoResult.Success -> {
                    val result = res.data
                    val delta = if (result.iFollow && !profile.iFollow) 1 else if (!result.iFollow && profile.iFollow) -1 else 0
                    val updatedProfile = profile.copy(
                        iFollow = result.iFollow,
                        followsMe = result.followsMe,
                        followersCount = (profile.followersCount + delta).coerceAtLeast(0),
                        cachedAtEpoch = System.currentTimeMillis() / 1000L
                    )
                    _uiState.update { state ->
                        val updatedMembers = state.communityMembers.map { item ->
                            if (item.userId == result.targetUserId) {
                                item.copy(iFollow = result.iFollow, followsMe = result.followsMe)
                            } else {
                                item
                            }
                        }
                        state.copy(
                            activePublicProfile = updatedProfile,
                            communityMembers = updatedMembers,
                            isTogglingPublicFollow = false,
                            isNetworkUnreachable = false
                        )
                    }
                }
                is RepoResult.Error -> {
                    if (res.sessionRevoked) {
                        _uiState.update {
                            it.copy(
                                isTogglingPublicFollow = false,
                                session = null,
                                step = AuthStep.PHONE_ENTRY,
                                publicProfileStack = emptyList(),
                                activePublicProfile = null
                            )
                        }
                    } else {
                        _uiState.update {
                            it.copy(
                                isTogglingPublicFollow = false,
                                isNetworkUnreachable = res.isNetworkUnreachable,
                                publicProfileErrorMessage = if (res.isNetworkUnreachable) null else res.message
                            )
                        }
                    }
                }
                is RepoResult.RateLimited -> {
                    _uiState.update {
                        it.copy(
                            isTogglingPublicFollow = false,
                            publicProfileErrorMessage = NativeAuthEngine.sanitizeError(
                                isReleaseBuild = !BuildConfig.DEBUG,
                                isUnreachable = false,
                                httpStatus = 429,
                                rawMessage = "rate_limit_or_risk_blocked"
                            )
                        )
                    }
                }
            }
        }
    }

    fun openConnectionsList(targetUserId: String, kind: String, allowedByPrivacy: Boolean) {
        if (!allowedByPrivacy) {
            _uiState.update {
                it.copy(
                    connectionsModalKind = kind,
                    connectionsUsers = emptyList(),
                    connectionsPrivacyRestricted = true,
                    isConnectionsLoading = false
                )
            }
            return
        }
        _uiState.update {
            it.copy(
                connectionsModalKind = kind,
                connectionsUsers = emptyList(),
                connectionsPrivacyRestricted = false,
                isConnectionsLoading = true
            )
        }
        viewModelScope.launch {
            when (val res = repository.fetchProfileConnections(targetUserId, kind)) {
                is RepoResult.Success -> {
                    _uiState.update {
                        it.copy(
                            connectionsUsers = res.data.users,
                            connectionsPrivacyRestricted = res.data.privacyRestricted,
                            isConnectionsLoading = false,
                            isNetworkUnreachable = false
                        )
                    }
                }
                is RepoResult.Error -> {
                    if (res.sessionRevoked) {
                        _uiState.update {
                            it.copy(
                                isConnectionsLoading = false,
                                connectionsModalKind = null,
                                session = null,
                                step = AuthStep.PHONE_ENTRY
                            )
                        }
                    } else {
                        _uiState.update {
                            it.copy(
                                isConnectionsLoading = false,
                                isNetworkUnreachable = res.isNetworkUnreachable
                            )
                        }
                    }
                }
                is RepoResult.RateLimited -> {
                    _uiState.update { it.copy(isConnectionsLoading = false) }
                }
            }
        }
    }

    fun closeConnectionsList() {
        _uiState.update {
            it.copy(
                connectionsModalKind = null,
                connectionsUsers = emptyList(),
                connectionsPrivacyRestricted = false,
                isConnectionsLoading = false
            )
        }
    }

    fun toggleFollowConnectionMember(member: CachedCommunityMember) {
        val current = _uiState.value
        if (current.togglingFollowUserIds.contains(member.userId)) return
        viewModelScope.launch {
            _uiState.update { it.copy(togglingFollowUserIds = it.togglingFollowUserIds + member.userId) }
            when (val res = repository.toggleCommunityFollow(member.userId, member.iFollow)) {
                is RepoResult.Success -> {
                    val result = res.data
                    _uiState.update { state ->
                        state.copy(
                            togglingFollowUserIds = state.togglingFollowUserIds - member.userId,
                            connectionsUsers = state.connectionsUsers.map {
                                if (it.userId == result.targetUserId) it.copy(iFollow = result.iFollow, followsMe = result.followsMe) else it
                            },
                            communityMembers = state.communityMembers.map {
                                if (it.userId == result.targetUserId) it.copy(iFollow = result.iFollow, followsMe = result.followsMe) else it
                            }
                        )
                    }
                }
                is RepoResult.Error -> {
                    _uiState.update {
                        it.copy(
                            togglingFollowUserIds = it.togglingFollowUserIds - member.userId,
                            isNetworkUnreachable = res.isNetworkUnreachable
                        )
                    }
                }
                is RepoResult.RateLimited -> {
                    _uiState.update { it.copy(togglingFollowUserIds = it.togglingFollowUserIds - member.userId) }
                }
            }
        }
    }

    fun saveNicknameForActiveProfile(rawNickname: String) {
        val profile = _uiState.value.activePublicProfile ?: return
        if (profile.isSelf || _uiState.value.isUpdatingNickname) return
        val clean = NativeAuthEngine.sanitizeNickname(rawNickname)
        viewModelScope.launch {
            _uiState.update { it.copy(isUpdatingNickname = true, publicProfileErrorMessage = null) }
            when (val res = repository.setUserNickname(profile.userId, clean)) {
                is RepoResult.Success -> {
                    _uiState.update { state ->
                        val updated = state.activePublicProfile?.copy(customNickname = res.data)
                        state.copy(
                            activePublicProfile = updated,
                            isUpdatingNickname = false,
                            isNetworkUnreachable = false
                        )
                    }
                }
                is RepoResult.Error -> {
                    _uiState.update {
                        it.copy(
                            isUpdatingNickname = false,
                            isNetworkUnreachable = res.isNetworkUnreachable,
                            publicProfileErrorMessage = if (res.isNetworkUnreachable) null else res.message
                        )
                    }
                }
                is RepoResult.RateLimited -> {
                    _uiState.update { it.copy(isUpdatingNickname = false) }
                }
            }
        }
    }

    fun blockActivePublicProfile() {
        val profile = _uiState.value.activePublicProfile ?: return
        if (profile.isSelf || _uiState.value.isBlockingUser) return
        viewModelScope.launch {
            _uiState.update { it.copy(isBlockingUser = true, publicProfileErrorMessage = null) }
            when (
                val res = repository.blockUser(
                    targetUserId = profile.userId,
                    displayName = profile.displayName,
                    username = profile.username,
                    avatarUrl = profile.avatarUrl
                )
            ) {
                is RepoResult.Success -> {
                    val cachedBlocked = repository.loadCachedBlockedUsers()
                    _uiState.update { state ->
                        state.copy(
                            isBlockingUser = false,
                            blockedUsers = cachedBlocked,
                            communityMembers = state.communityMembers.filterNot { it.userId == profile.userId },
                            connectionsUsers = state.connectionsUsers.filterNot { it.userId == profile.userId }
                        )
                    }
                    popPublicProfile()
                    syncSessionWithServer()
                }
                is RepoResult.Error -> {
                    _uiState.update {
                        it.copy(
                            isBlockingUser = false,
                            isNetworkUnreachable = res.isNetworkUnreachable,
                            publicProfileErrorMessage = if (res.isNetworkUnreachable) null else res.message
                        )
                    }
                }
                is RepoResult.RateLimited -> {
                    _uiState.update { it.copy(isBlockingUser = false) }
                }
            }
        }
    }

    fun loadBlockedUsersInSettings() {
        viewModelScope.launch {
            val cached = repository.loadCachedBlockedUsers()
            _uiState.update { it.copy(blockedUsers = cached, isBlockedUsersLoading = cached.isEmpty()) }
            when (val res = repository.fetchBlockedUsers()) {
                is RepoResult.Success -> {
                    _uiState.update {
                        it.copy(
                            blockedUsers = res.data,
                            isBlockedUsersLoading = false,
                            isNetworkUnreachable = false
                        )
                    }
                }
                is RepoResult.Error -> {
                    _uiState.update {
                        it.copy(
                            isBlockedUsersLoading = false,
                            isNetworkUnreachable = res.isNetworkUnreachable
                        )
                    }
                }
                is RepoResult.RateLimited -> {
                    _uiState.update { it.copy(isBlockedUsersLoading = false) }
                }
            }
        }
    }

    fun unblockUserFromSettings(targetUserId: String) {
        viewModelScope.launch {
            when (val res = repository.unblockUser(targetUserId)) {
                is RepoResult.Success -> {
                    _uiState.update { it.copy(blockedUsers = res.data, isNetworkUnreachable = false) }
                    if (_uiState.value.selectedTab == HomeTab.COMMUNITIES) {
                        loadCommunityMembers(isPullRefresh = false)
                    }
                }
                is RepoResult.Error -> {
                    _uiState.update { it.copy(isNetworkUnreachable = res.isNetworkUnreachable) }
                }
                is RepoResult.RateLimited -> Unit
            }
        }
    }

    fun submitReportForActiveProfile(category: String, details: String) {
        val profile = _uiState.value.activePublicProfile ?: return
        if (profile.isSelf || _uiState.value.isSubmittingReport) return
        viewModelScope.launch {
            _uiState.update { it.copy(isSubmittingReport = true, publicProfileErrorMessage = null) }
            when (val res = repository.submitUserReport(profile.userId, category, details)) {
                is RepoResult.Success -> {
                    _uiState.update {
                        it.copy(
                            isSubmittingReport = false,
                            reportSubmitted = true,
                            isNetworkUnreachable = false
                        )
                    }
                }
                is RepoResult.Error -> {
                    _uiState.update {
                        it.copy(
                            isSubmittingReport = false,
                            isNetworkUnreachable = res.isNetworkUnreachable,
                            publicProfileErrorMessage = if (res.isNetworkUnreachable) null else res.message
                        )
                    }
                }
                is RepoResult.RateLimited -> {
                    _uiState.update { it.copy(isSubmittingReport = false) }
                }
            }
        }
    }

    fun resetReportState() {
        _uiState.update { it.copy(reportSubmitted = false, isSubmittingReport = false) }
    }

    fun updatePrivacySettings(
        showFollowers: Boolean,
        showFollowing: Boolean,
        showSubscribers: Boolean
    ) {
        val current = _uiState.value.session ?: return
        val payload = current.toSettingsPayload().copy(
            privacyFollowersScope = if (showFollowers) "anyone" else "nobody",
            privacyFollowingScope = if (showFollowing) "anyone" else "nobody",
            privacySubscribersScope = if (showSubscribers) "anyone" else "nobody"
        )
        updateAllSettings(payload)
    }

    fun updateAllSettings(payload: AccountSettingsPayload) {
        viewModelScope.launch {
            _uiState.update { it.copy(isSavingPrivacy = true) }
            when (val res = repository.updateAllSettingsOfflineFirst(payload)) {
                is RepoResult.Success -> {
                    val pending = repository.loadPendingSyncCount()
                    _uiState.update {
                        it.copy(
                            session = res.data,
                            pendingSyncCount = pending,
                            isSavingPrivacy = false,
                            isNetworkUnreachable = false
                        )
                    }
                }
                is RepoResult.Error -> {
                    if (res.sessionRevoked) {
                        _uiState.update {
                            it.copy(
                                isSavingPrivacy = false,
                                session = null,
                                step = AuthStep.PHONE_ENTRY,
                                settingsRoute = null,
                                showSettingsModal = false
                            )
                        }
                    } else {
                        _uiState.update {
                            it.copy(
                                isSavingPrivacy = false,
                                isNetworkUnreachable = res.isNetworkUnreachable
                            )
                        }
                    }
                }
                is RepoResult.RateLimited -> {
                    _uiState.update { it.copy(isSavingPrivacy = false) }
                }
            }
        }
    }

    fun loadSupportTickets() {
        viewModelScope.launch {
            val cached = repository.loadCachedSupportTickets()
            _uiState.update {
                it.copy(supportTickets = cached, isTicketsLoading = cached.isEmpty(), ticketErrorMessage = null)
            }
            when (val res = repository.fetchSupportTickets()) {
                is RepoResult.Success -> {
                    _uiState.update {
                        it.copy(supportTickets = res.data, isTicketsLoading = false, isNetworkUnreachable = false)
                    }
                }
                is RepoResult.Error -> {
                    _uiState.update {
                        it.copy(
                            isTicketsLoading = false,
                            isNetworkUnreachable = res.isNetworkUnreachable,
                            ticketErrorMessage = if (res.isNetworkUnreachable) null else res.message
                        )
                    }
                }
                is RepoResult.RateLimited -> {
                    _uiState.update { it.copy(isTicketsLoading = false) }
                }
            }
        }
    }

    fun submitSupportTicket(kind: String, category: String, subject: String, details: String) {
        if (_uiState.value.isSubmittingTicket) return
        viewModelScope.launch {
            _uiState.update { it.copy(isSubmittingTicket = true, ticketErrorMessage = null, ticketSubmitted = false) }
            when (val res = repository.submitSupportTicketOfflineFirst(kind, category, subject, details)) {
                is RepoResult.Success -> {
                    val pending = repository.loadPendingSyncCount()
                    _uiState.update {
                        it.copy(
                            supportTickets = res.data,
                            pendingSyncCount = pending,
                            isSubmittingTicket = false,
                            ticketSubmitted = true
                        )
                    }
                }
                is RepoResult.Error -> {
                    _uiState.update {
                        it.copy(
                            isSubmittingTicket = false,
                            isNetworkUnreachable = res.isNetworkUnreachable,
                            ticketErrorMessage = if (res.isNetworkUnreachable) null else res.message
                        )
                    }
                }
                is RepoResult.RateLimited -> {
                    _uiState.update { it.copy(isSubmittingTicket = false) }
                }
            }
        }
    }

    fun resetTicketSubmitted() {
        _uiState.update { it.copy(ticketSubmitted = false, ticketErrorMessage = null) }
    }

    fun selectDeleteReason(reasonCode: String) {
        _uiState.update { it.copy(deleteReasonCode = reasonCode, deleteErrorMessage = null) }
    }

    fun updateDeleteCustomNote(note: String) {
        _uiState.update { it.copy(deleteCustomNote = note.take(240), deleteErrorMessage = null) }
    }

    fun proceedToDeleteDataExport() {
        _uiState.update { it.copy(deleteStep = DeleteAccountStep.DATA_EXPORT, deleteErrorMessage = null) }
    }

    fun proceedToDeleteVerification() {
        _uiState.update {
            it.copy(
                deleteStep = DeleteAccountStep.VERIFY_OWNERSHIP,
                deleteOtpSent = false,
                deleteErrorMessage = null
            )
        }
    }

    fun setDeleteStep(step: DeleteAccountStep) {
        _uiState.update { it.copy(deleteStep = step, deleteErrorMessage = null) }
    }

    fun generateDataExport(onReady: (String) -> Unit) {
        if (_uiState.value.isExportingData) return
        viewModelScope.launch {
            _uiState.update { it.copy(isExportingData = true, deleteErrorMessage = null) }
            when (val res = repository.exportUserDataJson()) {
                is RepoResult.Success -> {
                    _uiState.update {
                        it.copy(isExportingData = false, exportedDataJson = res.data)
                    }
                    onReady(res.data)
                }
                is RepoResult.Error -> {
                    _uiState.update {
                        it.copy(
                            isExportingData = false,
                            isNetworkUnreachable = res.isNetworkUnreachable,
                            deleteErrorMessage = if (res.isNetworkUnreachable) null else res.message
                        )
                    }
                }
                is RepoResult.RateLimited -> {
                    _uiState.update { it.copy(isExportingData = false) }
                }
            }
        }
    }

    fun sendDeleteVerificationOtp() {
        val state = _uiState.value
        if (state.isSendingDeleteOtp || state.remainingCooldownSeconds > 0L) return
        viewModelScope.launch {
            _uiState.update { it.copy(isSendingDeleteOtp = true, deleteErrorMessage = null) }
            when (val res = repository.sendDeleteAccountOtp()) {
                is RepoResult.Success -> {
                    rateLimitState = res.data
                    _uiState.update {
                        it.copy(isSendingDeleteOtp = false, deleteOtpSent = true, isNetworkUnreachable = false)
                    }
                    syncCountdownLoop()
                }
                is RepoResult.RateLimited -> {
                    val now = System.currentTimeMillis() / 1000L
                    rateLimitState = PersistedRateLimit(
                        resendAvailableAtEpoch = now + res.retryAfterSeconds,
                        hourlyLockUntilEpoch = if (res.inHourlyCooldown) now + res.retryAfterSeconds else 0L,
                        attemptsInWindow = rateLimitState.attemptsInWindow
                    )
                    _uiState.update { it.copy(isSendingDeleteOtp = false, deleteOtpSent = true) }
                    syncCountdownLoop()
                }
                is RepoResult.Error -> {
                    _uiState.update {
                        it.copy(
                            isSendingDeleteOtp = false,
                            isNetworkUnreachable = res.isNetworkUnreachable,
                            deleteErrorMessage = if (res.isNetworkUnreachable) null else res.message
                        )
                    }
                }
            }
        }
    }

    fun confirmDeleteWithPhoneOtp(otp: String) {
        val state = _uiState.value
        if (state.isDeletingAccount) return
        if (!NativeAuthEngine.isOtpValid(otp)) {
            _uiState.update {
                it.copy(
                    deleteErrorMessage = NativeAuthEngine.sanitizeError(!BuildConfig.DEBUG, false, 400, "Enter 6-digit code")
                )
            }
            return
        }
        val cleanReason = NativeAuthEngine.sanitizeDeletionReason(state.deleteReasonCode, state.deleteCustomNote)
        viewModelScope.launch {
            _uiState.update { it.copy(isDeletingAccount = true, deleteErrorMessage = null) }
            when (val res = repository.verifyAndScheduleDeleteAccount(cleanReason, otp = otp, idToken = null, nonce = null)) {
                is RepoResult.Success -> {
                    _uiState.update {
                        it.copy(
                            isDeletingAccount = false,
                            deleteStep = DeleteAccountStep.SCHEDULED_DONE,
                            deleteScheduledPurgeAt = res.data.scheduledPurgeAt,
                            isNetworkUnreachable = false
                        )
                    }
                }
                is RepoResult.Error -> {
                    _uiState.update {
                        it.copy(
                            isDeletingAccount = false,
                            isNetworkUnreachable = res.isNetworkUnreachable,
                            deleteErrorMessage = if (res.isNetworkUnreachable) null else res.message
                        )
                    }
                }
                is RepoResult.RateLimited -> {
                    _uiState.update { it.copy(isDeletingAccount = false) }
                }
            }
        }
    }

    fun confirmDeleteWithGoogle(activityContext: Context) {
        val state = _uiState.value
        if (state.isDeletingAccount) return
        val cleanReason = NativeAuthEngine.sanitizeDeletionReason(state.deleteReasonCode, state.deleteCustomNote)
        viewModelScope.launch {
            _uiState.update { it.copy(isDeletingAccount = true, deleteErrorMessage = null) }
            if (!repository.checkServerReachability()) {
                _uiState.update { it.copy(isDeletingAccount = false, isNetworkUnreachable = true) }
                return@launch
            }
            when (val outcome = GoogleSignInHelper.requestGoogleSignIn(activityContext)) {
                is GoogleAuthOutcome.Success -> {
                    when (val res = repository.verifyAndScheduleDeleteAccount(cleanReason, otp = null, idToken = outcome.idToken, nonce = outcome.nonce)) {
                        is RepoResult.Success -> {
                            GoogleSignInHelper.clearSession(getApplication())
                            _uiState.update {
                                it.copy(
                                    isDeletingAccount = false,
                                    deleteStep = DeleteAccountStep.SCHEDULED_DONE,
                                    deleteScheduledPurgeAt = res.data.scheduledPurgeAt,
                                    isNetworkUnreachable = false
                                )
                            }
                        }
                        is RepoResult.Error -> {
                            _uiState.update {
                                it.copy(
                                    isDeletingAccount = false,
                                    isNetworkUnreachable = res.isNetworkUnreachable,
                                    deleteErrorMessage = if (res.isNetworkUnreachable) null else res.message
                                )
                            }
                        }
                        is RepoResult.RateLimited -> {
                            _uiState.update { it.copy(isDeletingAccount = false) }
                        }
                    }
                }
                GoogleAuthOutcome.Cancelled -> {
                    _uiState.update { it.copy(isDeletingAccount = false) }
                }
                is GoogleAuthOutcome.Failure -> {
                    _uiState.update {
                        it.copy(
                            isDeletingAccount = false,
                            deleteErrorMessage = NativeAuthEngine.sanitizeError(!BuildConfig.DEBUG, false, 400, outcome.reason)
                        )
                    }
                }
            }
        }
    }

    fun completeAccountDeletionSignOut() {
        viewModelScope.launch {
            val saved = repository.listSavedAccounts()
            GoogleSignInHelper.clearSession(getApplication())
            _uiState.update {
                it.copy(
                    step = AuthStep.PHONE_ENTRY,
                    selectedTab = HomeTab.HOME,
                    topOverlay = TopOverlayAction.NONE,
                    session = null,
                    savedAccounts = saved,
                    otpCode = "",
                    errorMessage = null,
                    showSettingsModal = false,
                    settingsRoute = null,
                    settingsOpenedDirectly = false,
                    showEditProfile = false,
                    showCoverManager = false,
                    pendingCrop = null,
                    deleteStep = DeleteAccountStep.REASON,
                    deleteScheduledPurgeAt = "",
                    deleteOtpSent = false,
                    deleteErrorMessage = null,
                    exportedDataJson = null,
                    communityMembers = emptyList(),
                    communityQuery = "",
                    publicProfileStack = emptyList(),
                    activePublicProfile = null,
                    connectionsModalKind = null,
                    connectionsUsers = emptyList(),
                    blockedUsers = emptyList(),
                    supportTickets = emptyList(),
                    isNetworkUnreachable = false
                )
            }
        }
    }

    fun onMediaPickedForCrop(uri: Uri, isAvatar: Boolean) {
        val context = getApplication<Application>().applicationContext
        viewModelScope.launch {
            _uiState.update { it.copy(isProcessingMedia = true, profileErrorMessage = null) }
            when (val res = MediaProcessor.decodeAndValidatePick(context, uri)) {
                is DecodedPickResult.Ready -> {
                    _uiState.update {
                        it.copy(
                            isProcessingMedia = false,
                            pendingCrop = PendingCropRequest(res.bitmap, isAvatar)
                        )
                    }
                }
                is DecodedPickResult.Rejected -> {
                    val msg = NativeAuthEngine.sanitizeError(
                        isReleaseBuild = !BuildConfig.DEBUG,
                        isUnreachable = false,
                        httpStatus = 422,
                        rawMessage = if (res.reasonCode == "FILE_TOO_LARGE") "Max 10 MB per photo" else "Unsupported media"
                    )
                    _uiState.update {
                        it.copy(isProcessingMedia = false, profileErrorMessage = msg)
                    }
                }
            }
        }
    }

    fun cancelCrop() {
        _uiState.value.pendingCrop?.bitmap?.let { runCatching { if (!it.isRecycled) it.recycle() } }
        _uiState.update { it.copy(pendingCrop = null) }
    }

    fun confirmCrop(normalizedRect: RectF) {
        val req = _uiState.value.pendingCrop ?: return
        _uiState.update { it.copy(pendingCrop = null, isProcessingMedia = true, profileErrorMessage = null) }
        viewModelScope.launch {
            val prepared = MediaProcessor.cropCompressAndFingerprint(
                source = req.bitmap,
                cropRectNormalized = normalizedRect,
                isAvatar = req.isAvatar,
                outputDir = repository.privateMediaDir()
            )
            runCatching { if (!req.bitmap.isRecycled) req.bitmap.recycle() }

            val res = if (req.isAvatar) {
                repository.uploadAvatarOfflineFirst(prepared.file, prepared.fingerprintSha256)
            } else {
                repository.addCoverOfflineFirst(prepared.file, prepared.fingerprintSha256)
            }
            val pending = repository.loadPendingSyncCount()
            when (res) {
                is RepoResult.Success -> {
                    _uiState.update {
                        it.copy(
                            isProcessingMedia = false,
                            session = res.data,
                            pendingSyncCount = pending
                        )
                    }
                }
                is RepoResult.Error -> {
                    _uiState.update {
                        it.copy(
                            isProcessingMedia = false,
                            pendingSyncCount = pending,
                            isNetworkUnreachable = res.isNetworkUnreachable,
                            profileErrorMessage = if (res.isNetworkUnreachable) null else res.message
                        )
                    }
                }
                is RepoResult.RateLimited -> {
                    _uiState.update { it.copy(isProcessingMedia = false) }
                }
            }
        }
    }

    fun deleteCoverImage(coverId: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isProcessingMedia = true, profileErrorMessage = null) }
            when (val res = repository.removeCoverOfflineFirst(coverId)) {
                is RepoResult.Success -> {
                    val pending = repository.loadPendingSyncCount()
                    _uiState.update {
                        it.copy(isProcessingMedia = false, session = res.data, pendingSyncCount = pending)
                    }
                }
                is RepoResult.Error -> {
                    _uiState.update {
                        it.copy(isProcessingMedia = false, profileErrorMessage = res.message)
                    }
                }
                is RepoResult.RateLimited -> {
                    _uiState.update { it.copy(isProcessingMedia = false) }
                }
            }
        }
    }

    fun saveEditedProfile(
        displayName: String,
        username: String,
        countryIso: String,
        gender: String,
        dateOfBirth: String,
        bio: String
    ) {
        val currentYear = Calendar.getInstance().get(Calendar.YEAR)
        val validation = NativeAuthEngine.validateProfile(
            displayName = displayName,
            username = username,
            countryIso = countryIso,
            gender = gender,
            dob = dateOfBirth,
            bio = bio,
            currentYear = currentYear
        )
        if (!validation.valid) {
            _uiState.update {
                it.copy(
                    profileErrorMessage = NativeAuthEngine.sanitizeError(
                        isReleaseBuild = !BuildConfig.DEBUG,
                        isUnreachable = false,
                        httpStatus = 400,
                        rawMessage = validation.errorCode
                    )
                )
            }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isSavingProfile = true, profileErrorMessage = null) }
            val res = repository.updateProfileOfflineFirst(
                displayName = validation.displayName,
                username = validation.username,
                countryIso = validation.countryIso,
                gender = validation.gender,
                dateOfBirth = validation.dateOfBirth,
                bio = validation.bio
            )
            val pending = repository.loadPendingSyncCount()
            when (res) {
                is RepoResult.Success -> {
                    _uiState.update {
                        it.copy(
                            isSavingProfile = false,
                            session = res.data,
                            pendingSyncCount = pending,
                            showEditProfile = false
                        )
                    }
                }
                is RepoResult.Error -> {
                    if (res.sessionRevoked) {
                        _uiState.update {
                            it.copy(isSavingProfile = false, showEditProfile = false, session = null, step = AuthStep.PHONE_ENTRY)
                        }
                    } else {
                        _uiState.update {
                            it.copy(isSavingProfile = false, pendingSyncCount = pending, profileErrorMessage = res.message)
                        }
                    }
                }
                is RepoResult.RateLimited -> {
                    _uiState.update { it.copy(isSavingProfile = false) }
                }
            }
        }
    }

    fun sendProfilePhoneOtp(countryIso: String, rawPhoneInput: String) {
        val validation = NativeAuthEngine.validatePhone(countryIso, rawPhoneInput)
        if (!validation.valid) {
            _uiState.update {
                it.copy(
                    profileErrorMessage = NativeAuthEngine.sanitizeError(!BuildConfig.DEBUG, false, 400, "Enter a valid phone number")
                )
            }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isProfileOtpSending = true, profileErrorMessage = null) }
            when (val res = repository.sendOtp(validation.e164)) {
                is RepoResult.Success -> {
                    rateLimitState = res.data
                    _uiState.update {
                        it.copy(
                            isProfileOtpSending = false,
                            profileOtpSentPhone = validation.formatted,
                            profileOtpSentE164 = validation.e164,
                            isNetworkUnreachable = false
                        )
                    }
                    syncCountdownLoop()
                }
                is RepoResult.RateLimited -> {
                    val now = System.currentTimeMillis() / 1000L
                    rateLimitState = PersistedRateLimit(
                        resendAvailableAtEpoch = now + res.retryAfterSeconds,
                        hourlyLockUntilEpoch = if (res.inHourlyCooldown) now + res.retryAfterSeconds else 0L,
                        attemptsInWindow = rateLimitState.attemptsInWindow
                    )
                    _uiState.update {
                        it.copy(
                            isProfileOtpSending = false,
                            profileOtpSentPhone = validation.formatted,
                            profileOtpSentE164 = validation.e164
                        )
                    }
                    syncCountdownLoop()
                }
                is RepoResult.Error -> {
                    _uiState.update {
                        it.copy(
                            isProfileOtpSending = false,
                            isNetworkUnreachable = res.isNetworkUnreachable,
                            profileErrorMessage = if (res.isNetworkUnreachable) null else res.message
                        )
                    }
                }
            }
        }
    }

    fun verifyProfilePhoneOtp(otp: String) {
        val state = _uiState.value
        if (!NativeAuthEngine.isOtpValid(otp) || state.profileOtpSentE164.isBlank()) {
            _uiState.update {
                it.copy(
                    profileErrorMessage = NativeAuthEngine.sanitizeError(!BuildConfig.DEBUG, false, 400, "Enter 6-digit code")
                )
            }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isProfileOtpVerifying = true, profileErrorMessage = null) }
            when (val res = repository.verifyAndLinkPhone(state.profileOtpSentE164, state.profileOtpSentPhone, otp)) {
                is RepoResult.Success -> {
                    _uiState.update {
                        it.copy(
                            isProfileOtpVerifying = false,
                            session = res.data,
                            profileOtpSentPhone = "",
                            profileOtpSentE164 = "",
                            isNetworkUnreachable = false
                        )
                    }
                }
                is RepoResult.Error -> {
                    _uiState.update {
                        it.copy(
                            isProfileOtpVerifying = false,
                            isNetworkUnreachable = res.isNetworkUnreachable,
                            profileErrorMessage = if (res.isNetworkUnreachable) null else res.message
                        )
                    }
                }
                is RepoResult.RateLimited -> {
                    _uiState.update { it.copy(isProfileOtpVerifying = false) }
                }
            }
        }
    }

    fun selectCountry(country: CountryItem) {
        _uiState.update { it.copy(selectedCountry = country, errorMessage = null) }
    }

    fun updatePhoneInput(input: String) {
        val filtered = input.filter { it.isDigit() || it == ' ' || it == '-' }.take(16)
        _uiState.update {
            it.copy(phoneInput = filtered, errorMessage = null, isNetworkUnreachable = false)
        }
    }

    fun updateOtpCode(input: String) {
        val digits = input.filter { it.isDigit() }.take(6)
        _uiState.update {
            it.copy(otpCode = digits, errorMessage = null, isNetworkUnreachable = false)
        }
    }

    fun submitPhoneForOtp() {
        val current = _uiState.value
        if (current.isLoading || current.isGoogleLoading) return

        val validation = NativeAuthEngine.validatePhone(
            iso2 = current.selectedCountry.iso2,
            rawInput = current.phoneInput
        )
        if (!validation.valid) {
            _uiState.update {
                it.copy(
                    errorMessage = NativeAuthEngine.sanitizeError(
                        isReleaseBuild = !BuildConfig.DEBUG,
                        isUnreachable = false,
                        httpStatus = 400,
                        rawMessage = "Enter a valid phone number"
                    )
                )
            }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null, isNetworkUnreachable = false) }
            when (val res = repository.sendOtp(validation.e164)) {
                is RepoResult.Success -> {
                    rateLimitState = res.data
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            step = AuthStep.OTP_VERIFICATION,
                            e164Phone = validation.e164,
                            formattedPhone = validation.formatted,
                            otpCode = "",
                            isNetworkUnreachable = false
                        )
                    }
                    syncCountdownLoop()
                }
                is RepoResult.RateLimited -> {
                    val now = System.currentTimeMillis() / 1000L
                    rateLimitState = PersistedRateLimit(
                        resendAvailableAtEpoch = now + res.retryAfterSeconds,
                        hourlyLockUntilEpoch = if (res.inHourlyCooldown) now + res.retryAfterSeconds else 0L,
                        attemptsInWindow = rateLimitState.attemptsInWindow
                    )
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            e164Phone = validation.e164,
                            formattedPhone = validation.formatted,
                            step = AuthStep.OTP_VERIFICATION,
                            errorMessage = null
                        )
                    }
                    syncCountdownLoop()
                }
                is RepoResult.Error -> {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            isNetworkUnreachable = res.isNetworkUnreachable,
                            errorMessage = if (res.isNetworkUnreachable) null else res.message
                        )
                    }
                }
            }
        }
    }

    fun resendOtp() {
        val current = _uiState.value
        if (current.isLoading || current.remainingCooldownSeconds > 0L || current.e164Phone.isBlank()) return

        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null, isNetworkUnreachable = false) }
            when (val res = repository.sendOtp(current.e164Phone)) {
                is RepoResult.Success -> {
                    rateLimitState = res.data
                    _uiState.update { it.copy(isLoading = false, isNetworkUnreachable = false) }
                    syncCountdownLoop()
                }
                is RepoResult.RateLimited -> {
                    val now = System.currentTimeMillis() / 1000L
                    rateLimitState = PersistedRateLimit(
                        resendAvailableAtEpoch = now + res.retryAfterSeconds,
                        hourlyLockUntilEpoch = if (res.inHourlyCooldown) now + res.retryAfterSeconds else 0L,
                        attemptsInWindow = rateLimitState.attemptsInWindow
                    )
                    _uiState.update { it.copy(isLoading = false) }
                    syncCountdownLoop()
                }
                is RepoResult.Error -> {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            isNetworkUnreachable = res.isNetworkUnreachable,
                            errorMessage = if (res.isNetworkUnreachable) null else res.message
                        )
                    }
                }
            }
        }
    }

    fun verifyOtp() {
        val current = _uiState.value
        if (current.isLoading) return
        if (!NativeAuthEngine.isOtpValid(current.otpCode)) {
            _uiState.update {
                it.copy(
                    errorMessage = NativeAuthEngine.sanitizeError(
                        isReleaseBuild = !BuildConfig.DEBUG,
                        isUnreachable = false,
                        httpStatus = 400,
                        rawMessage = "Enter 6-digit code"
                    )
                )
            }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null, isNetworkUnreachable = false) }
            when (val res = repository.verifyOtp(current.e164Phone, current.formattedPhone, current.otpCode)) {
                is RepoResult.Success -> {
                    countdownJob?.cancel()
                    val queuedHandle = _uiState.value.pendingDeepLinkHandle
                    val saved = repository.listSavedAccounts()
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            session = res.data.session,
                            savedAccounts = saved,
                            accountRecoveredBanner = res.data.accountRecovered,
                            isAddingAccountFlow = false,
                            previousAccountUserIdBeforeAdd = null,
                            step = AuthStep.AUTHENTICATED,
                            selectedTab = HomeTab.HOME,
                            topOverlay = TopOverlayAction.NONE,
                            otpCode = "",
                            pendingDeepLinkHandle = null,
                            isNetworkUnreachable = false
                        )
                    }
                    if (!queuedHandle.isNullOrBlank()) {
                        openPublicProfile(queuedHandle)
                    }
                }
                is RepoResult.Error -> {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            isNetworkUnreachable = res.isNetworkUnreachable,
                            errorMessage = if (res.isNetworkUnreachable) null else res.message
                        )
                    }
                }
                is RepoResult.RateLimited -> {
                    _uiState.update { it.copy(isLoading = false) }
                }
            }
        }
    }

    fun continueWithGoogle(activityContext: Context) {
        val current = _uiState.value
        if (current.isLoading || current.isGoogleLoading) return

        viewModelScope.launch {
            _uiState.update { it.copy(isGoogleLoading = true, errorMessage = null, isNetworkUnreachable = false) }

            val reachable = repository.checkServerReachability()
            if (!reachable) {
                _uiState.update {
                    it.copy(isGoogleLoading = false, isNetworkUnreachable = true)
                }
                return@launch
            }

            when (val outcome = GoogleSignInHelper.requestGoogleSignIn(activityContext)) {
                is GoogleAuthOutcome.Success -> {
                    when (val res = repository.verifyGoogleToken(outcome.idToken, outcome.nonce)) {
                        is RepoResult.Success -> {
                            val queuedHandle = _uiState.value.pendingDeepLinkHandle
                            val saved = repository.listSavedAccounts()
                            _uiState.update {
                                it.copy(
                                    isGoogleLoading = false,
                                    session = res.data.session,
                                    savedAccounts = saved,
                                    accountRecoveredBanner = res.data.accountRecovered,
                                    isAddingAccountFlow = false,
                                    previousAccountUserIdBeforeAdd = null,
                                    step = AuthStep.AUTHENTICATED,
                                    selectedTab = HomeTab.HOME,
                                    topOverlay = TopOverlayAction.NONE,
                                    pendingDeepLinkHandle = null,
                                    isNetworkUnreachable = false
                                )
                            }
                            if (!queuedHandle.isNullOrBlank()) {
                                openPublicProfile(queuedHandle)
                            }
                        }
                        is RepoResult.Error -> {
                            _uiState.update {
                                it.copy(
                                    isGoogleLoading = false,
                                    isNetworkUnreachable = res.isNetworkUnreachable,
                                    errorMessage = if (res.isNetworkUnreachable) null else res.message
                                )
                            }
                        }
                        is RepoResult.RateLimited -> {
                            _uiState.update { it.copy(isGoogleLoading = false) }
                        }
                    }
                }
                GoogleAuthOutcome.Cancelled -> {
                    _uiState.update { it.copy(isGoogleLoading = false) }
                }
                is GoogleAuthOutcome.Failure -> {
                    _uiState.update {
                        it.copy(
                            isGoogleLoading = false,
                            errorMessage = NativeAuthEngine.sanitizeError(
                                isReleaseBuild = !BuildConfig.DEBUG,
                                isUnreachable = false,
                                httpStatus = 400,
                                rawMessage = outcome.reason
                            )
                        )
                    }
                }
            }
        }
    }

    fun changePhoneNumber() {
        _uiState.update {
            it.copy(
                step = AuthStep.PHONE_ENTRY,
                otpCode = "",
                errorMessage = null,
                isNetworkUnreachable = false
            )
        }
    }

    fun signOut() {
        viewModelScope.launch {
            postPublishJob?.cancel()
            videoThumbJob?.cancel()
            val context = getApplication<Application>().applicationContext
            repository.logout()
            val saved = repository.listSavedAccounts()
            GoogleSignInHelper.clearSession(context)
            _uiState.update {
                it.copy(
                    step = AuthStep.PHONE_ENTRY,
                    selectedTab = HomeTab.HOME,
                    topOverlay = TopOverlayAction.NONE,
                    session = null,
                    savedAccounts = saved,
                    isAddingAccountFlow = false,
                    previousAccountUserIdBeforeAdd = null,
                    otpCode = "",
                    errorMessage = null,
                    showSettingsModal = false,
                    settingsRoute = null,
                    settingsOpenedDirectly = false,
                    showEditProfile = false,
                    showCoverManager = false,
                    pendingCrop = null,
                    communityMembers = emptyList(),
                    communityQuery = "",
                    communityErrorMessage = null,
                    publicProfileStack = emptyList(),
                    activePublicProfile = null,
                    publicProfileErrorMessage = null,
                    connectionsModalKind = null,
                    connectionsUsers = emptyList(),
                    blockedUsers = emptyList(),
                    supportTickets = emptyList(),
                    isNetworkUnreachable = false,
                    postComposer = PostComposerState()
                )
            }
        }
    }

    // ─────────────────────────────────────────────────────────────────────────────
    // Create Post, Photo (<= 20), Video (<= 200 MB), Trim, Thumbnail, Publish Flow
    // ─────────────────────────────────────────────────────────────────────────────

    fun updatePostText(rawText: String) {
        _uiState.update { state ->
            val current = state.postComposer
            val removeBg = NativeAuthEngine.shouldAutoRemoveBackground(current.backgroundId, rawText)
            state.copy(
                postComposer = current.copy(
                    text = rawText,
                    backgroundId = if (removeBg) "none" else current.backgroundId,
                    mediaErrorMessage = null
                )
            )
        }
    }

    fun updatePostDescription(desc: String) {
        val clipped = desc.take(2200)
        _uiState.update { it.copy(postComposer = it.postComposer.copy(description = clipped)) }
    }

    fun updateHashtagInput(raw: String) {
        if (raw.contains(' ') || raw.contains(',') || raw.contains('\n')) {
            val parts = raw.split(' ', ',', '\n')
            val currentTags = _uiState.value.postComposer.hashtags.toMutableList()
            for (part in parts) {
                val cleaned = part.trim().trimStart('#').lowercase().replace(Regex("[^a-z0-9_]"), "")
                if (cleaned.length >= 2 && !currentTags.contains(cleaned) && currentTags.size < 15) {
                    currentTags.add(cleaned)
                }
            }
            _uiState.update {
                it.copy(
                    postComposer = it.postComposer.copy(
                        hashtagInput = "",
                        hashtags = currentTags
                    )
                )
            }
        } else {
            _uiState.update {
                it.copy(postComposer = it.postComposer.copy(hashtagInput = raw.take(36)))
            }
        }
    }

    fun commitPendingHashtag() {
        val input = _uiState.value.postComposer.hashtagInput
        if (input.isNotBlank()) {
            updateHashtagInput("$input ")
        }
    }

    fun removePostHashtag(tag: String) {
        _uiState.update { state ->
            state.copy(
                postComposer = state.postComposer.copy(
                    hashtags = state.postComposer.hashtags.filterNot { it == tag }
                )
            )
        }
    }

    fun selectPostAudience(audience: PostAudience) {
        _uiState.update { it.copy(postComposer = it.postComposer.copy(audience = audience)) }
    }

    fun togglePostBold() {
        _uiState.update {
            it.copy(postComposer = it.postComposer.copy(isBold = !it.postComposer.isBold))
        }
    }

    fun togglePostItalic() {
        _uiState.update {
            it.copy(postComposer = it.postComposer.copy(isItalic = !it.postComposer.isItalic))
        }
    }

    fun togglePostUnderline() {
        _uiState.update {
            it.copy(postComposer = it.postComposer.copy(isUnderline = !it.postComposer.isUnderline))
        }
    }

    fun cyclePostFontSize() {
        val steps = listOf(16, 20, 24, 28, 14)
        _uiState.update { state ->
            val curr = state.postComposer.fontSizeSp
            val idx = steps.indexOf(curr)
            val next = if (idx >= 0) steps[(idx + 1) % steps.size] else 20
            state.copy(postComposer = state.postComposer.copy(fontSizeSp = next))
        }
    }

    fun selectPostFont(fontId: String) {
        _uiState.update { it.copy(postComposer = it.postComposer.copy(fontId = fontId)) }
    }

    fun setPostFontSize(sizeSp: Int) {
        _uiState.update {
            it.copy(postComposer = it.postComposer.copy(fontSizeSp = sizeSp.coerceIn(13, 32)))
        }
    }

    fun selectPostTextColor(color: Color) {
        _uiState.update {
            it.copy(postComposer = it.postComposer.copy(textColorHex = color.toHexRgb()))
        }
    }

    fun selectPostBackground(bgId: String) {
        _uiState.update { state ->
            val current = state.postComposer
            val hasMedia = current.photos.isNotEmpty() || current.video != null
            if (hasMedia) return@update state
            if (bgId == "none" || current.text.length <= PostComposerCatalog.BACKGROUND_CHAR_LIMIT) {
                val targetBg = if (current.backgroundId == bgId) "none" else bgId
                val preset = PostComposerCatalog.findBackground(targetBg)
                val updatedTextColor = if (targetBg != "none" && preset != null) {
                    preset.defaultTextColorHex
                } else {
                    current.textColorHex
                }
                state.copy(
                    postComposer = current.copy(
                        backgroundId = targetBg,
                        textColorHex = updatedTextColor
                    )
                )
            } else {
                // Silent auto-clear if text exceeds background character allowance
                state.copy(postComposer = current.copy(backgroundId = "none"))
            }
        }
    }

    fun openPostScreenMode(mode: PostScreenMode) {
        _uiState.update {
            it.copy(postComposer = it.postComposer.copy(screenMode = mode, mediaErrorMessage = null))
        }
    }

    fun addPostPhotos(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val context = getApplication<Application>().applicationContext
            val outDir = repository.privateMediaDir()
            val existing = _uiState.value.postComposer.photos
            val remainingSlots = (PostComposerCatalog.MAX_POST_PHOTOS - existing.size).coerceAtLeast(0)
            if (remainingSlots == 0) return@launch

            _uiState.update {
                it.copy(
                    postComposer = it.postComposer.copy(
                        isPreparingMedia = true,
                        mediaErrorMessage = null
                    )
                )
            }

            val added = mutableListOf<SelectedPostPhoto>()
            for (uri in uris.take(remainingSlots)) {
                val prepared = MediaProcessor.preparePostPhoto(context, uri, outDir)
                if (prepared != null) {
                    added.add(SelectedPostPhoto(uri = uri, prepared = prepared))
                }
            }

            _uiState.update { state ->
                val merged = (state.postComposer.photos + added).take(PostComposerCatalog.MAX_POST_PHOTOS)
                val anyAdded = merged.isNotEmpty()
                state.copy(
                    postComposer = state.postComposer.copy(
                        isPreparingMedia = false,
                        photos = merged,
                        activePhotoIndex = if (added.isNotEmpty()) existing.size.coerceAtMost(merged.lastIndex) else state.postComposer.activePhotoIndex,
                        video = if (anyAdded) null else state.postComposer.video,
                        backgroundId = if (anyAdded) "none" else state.postComposer.backgroundId,
                        screenMode = if (anyAdded) PostScreenMode.MEDIA_REVIEW else state.postComposer.screenMode,
                        mediaErrorMessage = if (added.isEmpty()) {
                            NativeAuthEngine.sanitizeError(!BuildConfig.DEBUG, false, 422, "Invalid image or exceeds 10 MB")
                        } else null
                    )
                )
            }
        }
    }

    fun selectActivePhotoIndex(index: Int) {
        _uiState.update { state ->
            val maxIdx = (state.postComposer.photos.size - 1).coerceAtLeast(0)
            state.copy(
                postComposer = state.postComposer.copy(
                    activePhotoIndex = index.coerceIn(0, maxIdx)
                )
            )
        }
    }

    fun updatePhotoCaption(index: Int, caption: String) {
        _uiState.update { state ->
            val photos = state.postComposer.photos.toMutableList()
            if (index in photos.indices) {
                photos[index] = photos[index].copy(caption = caption.take(300))
            }
            state.copy(postComposer = state.postComposer.copy(photos = photos))
        }
    }

    fun removePostPhoto(index: Int) {
        _uiState.update { state ->
            val photos = state.postComposer.photos.toMutableList()
            if (index in photos.indices) {
                photos.removeAt(index)
            }
            val nextIdx = state.postComposer.activePhotoIndex.coerceAtMost((photos.size - 1).coerceAtLeast(0))
            state.copy(
                postComposer = state.postComposer.copy(
                    photos = photos,
                    activePhotoIndex = nextIdx,
                    screenMode = if (photos.isEmpty() && state.postComposer.video == null) {
                        PostScreenMode.COMPOSER
                    } else {
                        state.postComposer.screenMode
                    }
                )
            )
        }
    }

    fun selectPostVideo(uri: Uri) {
        viewModelScope.launch {
            val context = getApplication<Application>().applicationContext
            _uiState.update {
                it.copy(
                    postComposer = it.postComposer.copy(
                        isPreparingMedia = true,
                        mediaErrorMessage = null
                    )
                )
            }

            when (val res = MediaProcessor.inspectPostVideo(context, uri)) {
                is VideoPickResult.Ready -> {
                    val v = res.video
                    val selected = SelectedPostVideo(
                        uri = v.uri,
                        canonicalExt = v.canonicalExt,
                        mimeType = v.mimeType,
                        byteSize = v.byteSize,
                        durationMs = v.durationMs,
                        width = v.width,
                        height = v.height,
                        trimStartMs = 0L,
                        trimEndMs = v.durationMs,
                        suggestedThumbnails = v.suggestedThumbnails,
                        selectedThumbIndex = 0
                    )
                    _uiState.update { state ->
                        state.copy(
                            postComposer = state.postComposer.copy(
                                isPreparingMedia = false,
                                video = selected,
                                photos = emptyList(),
                                backgroundId = "none",
                                screenMode = PostScreenMode.MEDIA_REVIEW,
                                mediaErrorMessage = null
                            )
                        )
                    }
                }
                is VideoPickResult.Rejected -> {
                    val msg = if (res.reasonCode == "FILE_TOO_LARGE") {
                        context.getString(com.developersforrum.company.app.R.string.post_video_limit_200mb)
                    } else {
                        NativeAuthEngine.sanitizeError(!BuildConfig.DEBUG, false, 422, res.reasonCode)
                    }
                    _uiState.update {
                        it.copy(
                            postComposer = it.postComposer.copy(
                                isPreparingMedia = false,
                                mediaErrorMessage = msg
                            )
                        )
                    }
                }
            }
        }
    }

    fun updateVideoTrimRange(startMs: Long, endMs: Long) {
        val currentVideo = _uiState.value.postComposer.video ?: return
        val clampedStart = startMs.coerceIn(0L, (currentVideo.durationMs - 500L).coerceAtLeast(0L))
        val clampedEnd = endMs.coerceIn((clampedStart + 500L).coerceAtMost(currentVideo.durationMs), currentVideo.durationMs)
        _uiState.update { state ->
            val v = state.postComposer.video ?: return@update state
            state.copy(
                postComposer = state.postComposer.copy(
                    video = v.copy(trimStartMs = clampedStart, trimEndMs = clampedEnd)
                )
            )
        }
    }

    fun refreshTrimmedVideoThumbnails() {
        val currentVideo = _uiState.value.postComposer.video ?: return
        videoThumbJob?.cancel()
        videoThumbJob = viewModelScope.launch {
            delay(250L)
            val context = getApplication<Application>().applicationContext
            val thumbs = MediaProcessor.extractVideoThumbnails(
                context = context,
                uri = currentVideo.uri,
                startMs = currentVideo.trimStartMs,
                endMs = currentVideo.trimEndMs,
                count = 5
            )
            if (thumbs.isNotEmpty()) {
                _uiState.update { state ->
                    val v = state.postComposer.video ?: return@update state
                    state.copy(
                        postComposer = state.postComposer.copy(
                            video = v.copy(
                                suggestedThumbnails = thumbs,
                                selectedThumbIndex = v.selectedThumbIndex.coerceAtMost(thumbs.lastIndex)
                            )
                        )
                    )
                }
            }
        }
    }

    fun selectVideoSuggestedThumbnail(index: Int) {
        _uiState.update { state ->
            val v = state.postComposer.video ?: return@update state
            state.copy(
                postComposer = state.postComposer.copy(
                    video = v.copy(
                        selectedThumbIndex = index.coerceIn(0, (v.suggestedThumbnails.size - 1).coerceAtLeast(0)),
                        customThumbBitmap = null,
                        customThumbPrepared = null
                    )
                )
            )
        }
    }

    fun selectCustomVideoThumbnail(uri: Uri) {
        viewModelScope.launch {
            val context = getApplication<Application>().applicationContext
            val pair = MediaProcessor.prepareCustomThumbnail(context, uri, repository.privateMediaDir())
            if (pair != null) {
                _uiState.update { state ->
                    val v = state.postComposer.video ?: return@update state
                    state.copy(
                        postComposer = state.postComposer.copy(
                            video = v.copy(
                                customThumbBitmap = pair.first,
                                customThumbPrepared = pair.second
                            )
                        )
                    )
                }
            } else {
                _uiState.update {
                    it.copy(
                        postComposer = it.postComposer.copy(
                            mediaErrorMessage = NativeAuthEngine.sanitizeError(!BuildConfig.DEBUG, false, 422, "Invalid thumbnail")
                        )
                    )
                }
            }
        }
    }

    fun attachVideoSubtitle(uri: Uri) {
        viewModelScope.launch {
            val context = getApplication<Application>().applicationContext
            val pair = MediaProcessor.prepareSubtitleFile(context, uri, repository.privateMediaDir())
            if (pair != null) {
                _uiState.update { state ->
                    val v = state.postComposer.video ?: return@update state
                    state.copy(
                        postComposer = state.postComposer.copy(
                            video = v.copy(subtitleFile = pair.first, subtitleExt = pair.second)
                        )
                    )
                }
            }
        }
    }

    fun removePostVideo() {
        _uiState.update { state ->
            state.copy(
                postComposer = state.postComposer.copy(
                    video = null,
                    screenMode = if (state.postComposer.photos.isEmpty()) PostScreenMode.COMPOSER else state.postComposer.screenMode
                )
            )
        }
    }

    fun cancelPostComposerAndReturnHome() {
        postPublishJob?.cancel()
        _uiState.update {
            it.copy(
                selectedTab = HomeTab.HOME,
                postComposer = PostComposerState()
            )
        }
    }

    fun publishPost() {
        commitPendingHashtag()
        val snapshot = _uiState.value.postComposer
        val hashtagCsv = snapshot.hashtags.joinToString(",")
        val validation = NativeAuthEngine.validatePost(
            rawText = snapshot.text,
            rawDescription = snapshot.description,
            rawHashtags = hashtagCsv,
            rawAudience = snapshot.audience.apiKey,
            rawFontId = snapshot.fontId,
            fontSizeSp = snapshot.fontSizeSp,
            rawBackgroundId = snapshot.backgroundId,
            photoCount = snapshot.photos.size,
            hasVideo = snapshot.video != null,
            trimStartMs = snapshot.video?.trimStartMs ?: 0L,
            trimEndMs = snapshot.video?.trimEndMs ?: 0L
        )

        if (!validation.valid) {
            _uiState.update {
                it.copy(
                    postComposer = it.postComposer.copy(
                        mediaErrorMessage = NativeAuthEngine.sanitizeError(!BuildConfig.DEBUG, false, 400, validation.errorCode)
                    )
                )
            }
            return
        }

        postPublishJob?.cancel()
        postPublishJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    postComposer = it.postComposer.copy(
                        screenMode = PostScreenMode.PROGRESS,
                        publishStep = PostPublishStep.UPLOADING,
                        uploadProgressPct = 0,
                        serverProgressPct = 0,
                        publishErrorMessage = null,
                        isNetworkUnreachable = false
                    )
                )
            }

            val attachments = mutableListOf<PostAttachmentDto>()
            val currentPhotos = _uiState.value.postComposer.photos.toMutableList()
            val currentVideo = _uiState.value.postComposer.video

            // Compute cumulative upload byte weight across all assets
            var totalBytes = currentPhotos.sumOf { it.prepared.byteSize.toLong() }
            if (currentVideo != null) {
                totalBytes += currentVideo.byteSize
                totalBytes += currentVideo.customThumbPrepared?.byteSize?.toLong() ?: 0L
                totalBytes += currentVideo.subtitleFile?.length() ?: 0L
            }
            val safeTotalBytes = totalBytes.coerceAtLeast(1L)
            var completedBytes = 0L

            // 1. Upload photos (reuses asset_id if retried)
            for (idx in currentPhotos.indices) {
                val photo = currentPhotos[idx]
                val fileLen = photo.prepared.byteSize.toLong()
                var assetId = photo.uploadedAssetId
                if (assetId.isNullOrBlank()) {
                    when (val upRes = repository.uploadPostMediaFromFile(
                        file = photo.prepared.file,
                        mediaKind = "image",
                        declaredExt = "jpg",
                        mimeType = "image/jpeg",
                        idempotencyKey = photo.idempotencyKey,
                        onProgress = { itemPct ->
                            val overall = (((completedBytes + (fileLen * itemPct).toLong()) * 100L) / safeTotalBytes).toInt().coerceIn(0, 99)
                            _uiState.update { s ->
                                s.copy(postComposer = s.postComposer.copy(uploadProgressPct = overall))
                            }
                        }
                    )) {
                        is RepoResult.Success -> {
                            assetId = upRes.data.assetId
                            currentPhotos[idx] = photo.copy(uploadedAssetId = assetId)
                            _uiState.update { s ->
                                s.copy(postComposer = s.postComposer.copy(photos = currentPhotos.toList()))
                            }
                        }
                        is RepoResult.Error -> {
                            _uiState.update { s ->
                                s.copy(
                                    postComposer = s.postComposer.copy(
                                        publishStep = PostPublishStep.FAILED,
                                        isNetworkUnreachable = upRes.isNetworkUnreachable,
                                        publishErrorMessage = if (upRes.isNetworkUnreachable) null else upRes.message
                                    )
                                )
                            }
                            return@launch
                        }
                        is RepoResult.RateLimited -> Unit
                    }
                }
                completedBytes += fileLen
                if (!assetId.isNullOrBlank()) {
                    attachments.add(
                        PostAttachmentDto(
                            assetId = assetId,
                            caption = photo.caption
                        )
                    )
                }
            }

            // 2. Upload video + optional custom thumbnail + optional subtitles
            if (currentVideo != null) {
                var customThumbAssetId = ""
                val customThumb = currentVideo.customThumbPrepared
                if (customThumb != null) {
                    val thumbLen = customThumb.byteSize.toLong()
                    when (val tRes = repository.uploadPostMediaFromFile(
                        file = customThumb.file,
                        mediaKind = "image",
                        declaredExt = "jpg",
                        mimeType = "image/jpeg",
                        idempotencyKey = "${currentVideo.idempotencyKey}_thumb",
                        onProgress = { itemPct ->
                            val overall = (((completedBytes + (thumbLen * itemPct).toLong()) * 100L) / safeTotalBytes).toInt().coerceIn(0, 99)
                            _uiState.update { s ->
                                s.copy(postComposer = s.postComposer.copy(uploadProgressPct = overall))
                            }
                        }
                    )) {
                        is RepoResult.Success -> customThumbAssetId = tRes.data.assetId
                        is RepoResult.Error -> {
                            _uiState.update { s ->
                                s.copy(
                                    postComposer = s.postComposer.copy(
                                        publishStep = PostPublishStep.FAILED,
                                        isNetworkUnreachable = tRes.isNetworkUnreachable,
                                        publishErrorMessage = if (tRes.isNetworkUnreachable) null else tRes.message
                                    )
                                )
                            }
                            return@launch
                        }
                        is RepoResult.RateLimited -> Unit
                    }
                    completedBytes += thumbLen
                }

                var videoAssetId = currentVideo.uploadedAssetId
                if (videoAssetId.isNullOrBlank()) {
                    when (val vRes = repository.uploadPostMediaFromUri(
                        uri = currentVideo.uri,
                        mediaKind = "video",
                        declaredExt = currentVideo.canonicalExt,
                        mimeType = currentVideo.mimeType,
                        idempotencyKey = currentVideo.idempotencyKey,
                        trimStartMs = currentVideo.trimStartMs,
                        trimEndMs = currentVideo.trimEndMs,
                        onProgress = { itemPct ->
                            val overall = (((completedBytes + (currentVideo.byteSize * itemPct).toLong()) * 100L) / safeTotalBytes).toInt().coerceIn(0, 99)
                            _uiState.update { s ->
                                s.copy(postComposer = s.postComposer.copy(uploadProgressPct = overall))
                            }
                        }
                    )) {
                        is RepoResult.Success -> {
                            videoAssetId = vRes.data.assetId
                            _uiState.update { s ->
                                s.copy(
                                    postComposer = s.postComposer.copy(
                                        video = s.postComposer.video?.copy(uploadedAssetId = videoAssetId)
                                    )
                                )
                            }
                        }
                        is RepoResult.Error -> {
                            _uiState.update { s ->
                                s.copy(
                                    postComposer = s.postComposer.copy(
                                        publishStep = PostPublishStep.FAILED,
                                        isNetworkUnreachable = vRes.isNetworkUnreachable,
                                        publishErrorMessage = if (vRes.isNetworkUnreachable) null else vRes.message
                                    )
                                )
                            }
                            return@launch
                        }
                        is RepoResult.RateLimited -> Unit
                    }
                }
                completedBytes += currentVideo.byteSize

                val subFile = currentVideo.subtitleFile
                if (subFile != null && !currentVideo.subtitleExt.isNullOrBlank()) {
                    val subExt = currentVideo.subtitleExt
                    val subMime = if (subExt == "vtt") "text/vtt" else "application/x-subrip"
                    repository.uploadPostMediaFromFile(
                        file = subFile,
                        mediaKind = "subtitle",
                        declaredExt = subExt,
                        mimeType = subMime,
                        idempotencyKey = "${currentVideo.idempotencyKey}_sub",
                        onProgress = {}
                    )
                }

                if (!videoAssetId.isNullOrBlank()) {
                    attachments.add(
                        PostAttachmentDto(
                            assetId = videoAssetId,
                            thumbnailAssetId = customThumbAssetId,
                            selectedThumbIndex = currentVideo.selectedThumbIndex
                        )
                    )
                }
            }

            _uiState.update {
                it.copy(
                    postComposer = it.postComposer.copy(
                        uploadProgressPct = 100,
                        publishStep = PostPublishStep.PROCESSING
                    )
                )
            }

            // 3. Create post record & wait for isolated backend processing
            val createReq = CreatePostRequest(
                text = validation.sanitizedText,
                description = validation.sanitizedDescription,
                hashtags = validation.hashtags,
                audience = validation.audience,
                fontId = validation.fontId,
                fontSizeSp = validation.fontSizeSp,
                textColorHex = _uiState.value.postComposer.textColorHex,
                isBold = _uiState.value.postComposer.isBold,
                isItalic = _uiState.value.postComposer.isItalic,
                isUnderline = _uiState.value.postComposer.isUnderline,
                backgroundId = validation.backgroundId,
                trimStartMs = currentVideo?.trimStartMs ?: 0L,
                trimEndMs = currentVideo?.trimEndMs ?: 0L,
                attachments = attachments
            )

            when (val postRes = repository.createPost(createReq)) {
                is RepoResult.Success -> {
                    val created = postRes.data
                    if (created.stage == "posted") {
                        _uiState.update {
                            it.copy(
                                postComposer = it.postComposer.copy(
                                    activePostId = created.postId,
                                    serverProgressPct = 100,
                                    publishStep = PostPublishStep.POSTED
                                )
                            )
                        }
                        return@launch
                    }

                    _uiState.update {
                        it.copy(
                            postComposer = it.postComposer.copy(
                                activePostId = created.postId,
                                serverProgressPct = created.progressPct.coerceIn(10, 95),
                                publishStep = PostPublishStep.PROCESSING
                            )
                        )
                    }

                    // Poll isolated C++ FFmpeg worker completion
                    for (attempt in 0 until 90) {
                        delay(1000L)
                        when (val st = repository.getPostStatus(created.postId)) {
                            is RepoResult.Success -> {
                                val s = st.data
                                when (s.stage) {
                                    "posted" -> {
                                        _uiState.update { cur ->
                                            cur.copy(
                                                postComposer = cur.postComposer.copy(
                                                    serverProgressPct = 100,
                                                    publishStep = PostPublishStep.POSTED
                                                )
                                            )
                                        }
                                        return@launch
                                    }
                                    "failed" -> {
                                        _uiState.update { cur ->
                                            cur.copy(
                                                postComposer = cur.postComposer.copy(
                                                    publishStep = PostPublishStep.FAILED,
                                                    publishErrorMessage = NativeAuthEngine.sanitizeError(
                                                        !BuildConfig.DEBUG, false, 500, s.failureCode
                                                    )
                                                )
                                            )
                                        }
                                        return@launch
                                    }
                                    else -> {
                                        _uiState.update { cur ->
                                            cur.copy(
                                                postComposer = cur.postComposer.copy(
                                                    serverProgressPct = s.progressPct.coerceIn(15, 95)
                                                )
                                            )
                                        }
                                    }
                                }
                            }
                            is RepoResult.Error -> {
                                if (st.isNetworkUnreachable) {
                                    _uiState.update { cur ->
                                        cur.copy(
                                            postComposer = cur.postComposer.copy(
                                                publishStep = PostPublishStep.FAILED,
                                                isNetworkUnreachable = true,
                                                publishErrorMessage = null
                                            )
                                        )
                                    }
                                    return@launch
                                }
                            }
                            is RepoResult.RateLimited -> Unit
                        }
                    }

                    _uiState.update { cur ->
                        cur.copy(
                            postComposer = cur.postComposer.copy(
                                publishStep = PostPublishStep.FAILED,
                                publishErrorMessage = NativeAuthEngine.sanitizeError(!BuildConfig.DEBUG, false, 504, "Processing timeout")
                            )
                        )
                    }
                }
                is RepoResult.Error -> {
                    _uiState.update {
                        it.copy(
                            postComposer = it.postComposer.copy(
                                publishStep = PostPublishStep.FAILED,
                                isNetworkUnreachable = postRes.isNetworkUnreachable,
                                publishErrorMessage = if (postRes.isNetworkUnreachable) null else postRes.message
                            )
                        )
                    }
                }
                is RepoResult.RateLimited -> Unit
            }
        }
    }

    private fun syncCountdownLoop() {
        countdownJob?.cancel()
        countdownJob = viewModelScope.launch {
            while (true) {
                val now = System.currentTimeMillis() / 1000L
                val snapshot = NativeAuthEngine.evaluateCooldown(
                    nowEpochSeconds = now,
                    resendAvailableAtEpoch = rateLimitState.resendAvailableAtEpoch,
                    hourlyLockUntilEpoch = rateLimitState.hourlyLockUntilEpoch,
                    attemptsInWindow = rateLimitState.attemptsInWindow
                )
                _uiState.update {
                    it.copy(
                        inHourlyCooldown = snapshot.inHourlyCooldown,
                        remainingCooldownSeconds = snapshot.remainingSeconds,
                        cooldownFormatted = snapshot.formatted
                    )
                }
                if (snapshot.remainingSeconds <= 0L) break
                delay(1000L)
            }
        }
    }
}

