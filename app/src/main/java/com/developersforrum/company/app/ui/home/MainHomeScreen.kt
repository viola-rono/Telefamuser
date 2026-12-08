package com.developersforrum.company.app.ui.home

import android.graphics.RectF
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.developersforrum.company.app.R
import com.developersforrum.company.app.security.AccountSettingsPayload
import com.developersforrum.company.app.security.CachedCommunityMember
import com.developersforrum.company.app.ui.auth.AuthUiState
import com.developersforrum.company.app.ui.auth.CommunitySort
import com.developersforrum.company.app.ui.auth.CommunityTab
import com.developersforrum.company.app.ui.auth.HomeTab
import com.developersforrum.company.app.ui.auth.ProfileContentTab
import com.developersforrum.company.app.ui.auth.SettingsRoute
import com.developersforrum.company.app.ui.auth.TopOverlayAction
import com.developersforrum.company.app.ui.community.CommunitiesScreen
import com.developersforrum.company.app.ui.components.PaperPlaneIcon
import com.developersforrum.company.app.ui.icons.LucideIcons
import com.developersforrum.company.app.ui.post.CreatePostScreen
import com.developersforrum.company.app.ui.post.PostComposerActions
import com.developersforrum.company.app.ui.post.PostMediaReviewScreen
import com.developersforrum.company.app.ui.post.PostPublishProgressScreen
import com.developersforrum.company.app.ui.post.PostScreenMode
import com.developersforrum.company.app.ui.profile.EditProfileModal
import com.developersforrum.company.app.ui.profile.ImageCropperModal
import com.developersforrum.company.app.ui.profile.OwnerProfileScreen
import com.developersforrum.company.app.ui.profile.PublicProfileScreen
import com.developersforrum.company.app.ui.settings.SettingsScreen
import com.developersforrum.company.app.ui.theme.JetBrainsMonoFamily
import com.developersforrum.company.app.ui.theme.LocalTelefamPalette
import com.developersforrum.company.app.ui.theme.PlusJakartaFamily
import com.developersforrum.company.app.ui.theme.TelefamCrimson
import com.developersforrum.company.app.ui.theme.TelefamCrimsonBright
import com.developersforrum.company.app.ui.theme.TelefamCrimsonDeep
import com.developersforrum.company.app.ui.theme.TelefamWhite
import okhttp3.OkHttpClient

@Composable
fun MainHomeScreen(
    uiState: AuthUiState,
    authenticatedClient: OkHttpClient,
    onSelectTab: (HomeTab) -> Unit,
    onSelectTopAction: (TopOverlayAction) -> Unit,
    onSelectProfileTab: (ProfileContentTab) -> Unit,
    onRefreshProfile: () -> Unit,
    onOpenEditProfile: (Boolean) -> Unit,
    onOpenSettings: (Boolean) -> Unit,
    onOpenShareProfileDirect: () -> Unit,
    onNavigateSettingsRoute: (SettingsRoute) -> Unit,
    onNavigateSettingsBack: () -> Unit,
    onSettingsSearchQueryChange: (String) -> Unit,
    onSwitchAccount: (String) -> Unit,
    onRemoveAccount: (String) -> Unit,
    onStartAddAccount: () -> Unit,
    onSelectDeleteReason: (String) -> Unit,
    onUpdateDeleteCustomNote: (String) -> Unit,
    onProceedDeleteExport: () -> Unit,
    onExportUserData: ((String) -> Unit) -> Unit,
    onProceedDeleteVerify: () -> Unit,
    onSendDeleteOtp: () -> Unit,
    onConfirmDeletePhone: (String) -> Unit,
    onConfirmDeleteGoogle: () -> Unit,
    onCompleteAccountDeletion: () -> Unit,
    onSelectQrColor: (String) -> Unit,
    onResetQrColor: () -> Unit,
    onUpdateAllSettings: (AccountSettingsPayload) -> Unit,
    onSubmitSupportTicket: (kind: String, category: String, subject: String, details: String) -> Unit,
    onResetTicketSubmitted: () -> Unit,
    onDismissAccountRecoveredBanner: () -> Unit,
    onOpenCoverManager: (Boolean) -> Unit,
    onPickMediaForCrop: (Uri, Boolean) -> Unit,
    onCancelCrop: () -> Unit,
    onConfirmCrop: (RectF) -> Unit,
    onDeleteCover: (String) -> Unit,
    onSaveProfile: (String, String, String, String, String, String) -> Unit,
    onSendProfilePhoneOtp: (String, String) -> Unit,
    onVerifyProfilePhoneOtp: (String) -> Unit,
    onSelectCommunityTab: (CommunityTab) -> Unit,
    onSelectCommunitySort: (CommunitySort) -> Unit,
    onUpdateCommunityQuery: (String) -> Unit,
    onRefreshCommunity: () -> Unit,
    onToggleFollowMember: (CachedCommunityMember) -> Unit,
    onDismissCommunityError: () -> Unit,
    onOpenPublicProfile: (String) -> Unit,
    onPopPublicProfile: () -> Unit,
    onRefreshPublicProfile: () -> Unit,
    onToggleFollowPublicProfile: () -> Unit,
    onOpenConnections: (targetUserId: String, kind: String, allowedByPrivacy: Boolean) -> Unit,
    onCloseConnections: () -> Unit,
    onToggleFollowConnection: (CachedCommunityMember) -> Unit,
    onSaveNickname: (String) -> Unit,
    onBlockActiveProfile: () -> Unit,
    onSubmitReport: (category: String, details: String) -> Unit,
    onResetReport: () -> Unit,
    onUnblockUser: (String) -> Unit,
    onSignOut: () -> Unit,
    postActions: PostComposerActions
) {
    val palette = LocalTelefamPalette.current
    val showingSettings = uiState.settingsRoute != null
    val showingPublicProfile = uiState.publicProfileStack.isNotEmpty()
    val showingFullBleedProfile = uiState.selectedTab == HomeTab.PROFILE && uiState.topOverlay == TopOverlayAction.NONE
    val showingCommunities = uiState.selectedTab == HomeTab.COMMUNITIES && uiState.topOverlay == TopOverlayAction.NONE
    val showingPostFlow = uiState.selectedTab == HomeTab.POST && uiState.topOverlay == TopOverlayAction.NONE

    when {
        uiState.pendingCrop != null -> BackHandler(onBack = onCancelCrop)
        uiState.connectionsModalKind != null -> BackHandler(onBack = onCloseConnections)
        uiState.showEditProfile -> BackHandler { onOpenEditProfile(false) }
        showingSettings -> BackHandler(onBack = onNavigateSettingsBack)
        uiState.showCoverManager -> BackHandler { onOpenCoverManager(false) }
        showingPublicProfile -> BackHandler(onBack = onPopPublicProfile)
        showingPostFlow && uiState.postComposer.screenMode == PostScreenMode.MEDIA_REVIEW ->
            BackHandler { postActions.onOpenScreenMode(PostScreenMode.COMPOSER) }
        showingPostFlow && uiState.postComposer.screenMode == PostScreenMode.COMPOSER ->
            BackHandler(onBack = postActions.onBackHome)
        uiState.topOverlay != TopOverlayAction.NONE -> BackHandler { onSelectTopAction(TopOverlayAction.NONE) }
        uiState.selectedTab != HomeTab.HOME -> BackHandler { onSelectTab(HomeTab.HOME) }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background)
    ) {
        val isWide = maxWidth >= 720.dp

        if (isWide && !showingSettings && !showingPostFlow) {
            Row(modifier = Modifier.fillMaxSize()) {
                HomeNavigationRail(
                    selectedTab = uiState.selectedTab,
                    onSelectTab = onSelectTab
                )
                VerticalDivider(color = palette.navBorder, thickness = 1.dp)
                Scaffold(
                    containerColor = palette.background,
                    contentWindowInsets = WindowInsets(0, 0, 0, 0),
                    topBar = {
                        if (!showingFullBleedProfile && !showingPublicProfile) {
                            HomeTopBar(
                                topOverlay = uiState.topOverlay,
                                onSelectTopAction = onSelectTopAction
                            )
                        }
                    }
                ) { innerPadding ->
                    StageRouter(
                        uiState = uiState,
                        authenticatedClient = authenticatedClient,
                        showingSettings = showingSettings,
                        showingPublicProfile = showingPublicProfile,
                        showingFullBleedProfile = showingFullBleedProfile,
                        showingCommunities = showingCommunities,
                        showingPostFlow = false,
                        postActions = postActions,
                        onSelectProfileTab = onSelectProfileTab,
                        onRefreshProfile = onRefreshProfile,
                        onOpenEditProfile = onOpenEditProfile,
                        onOpenSettings = onOpenSettings,
                        onOpenShareProfileDirect = onOpenShareProfileDirect,
                        onNavigateSettingsRoute = onNavigateSettingsRoute,
                        onNavigateSettingsBack = onNavigateSettingsBack,
                        onSettingsSearchQueryChange = onSettingsSearchQueryChange,
                        onSwitchAccount = onSwitchAccount,
                        onRemoveAccount = onRemoveAccount,
                        onStartAddAccount = onStartAddAccount,
                        onSelectDeleteReason = onSelectDeleteReason,
                        onUpdateDeleteCustomNote = onUpdateDeleteCustomNote,
                        onProceedDeleteExport = onProceedDeleteExport,
                        onExportUserData = onExportUserData,
                        onProceedDeleteVerify = onProceedDeleteVerify,
                        onSendDeleteOtp = onSendDeleteOtp,
                        onConfirmDeletePhone = onConfirmDeletePhone,
                        onConfirmDeleteGoogle = onConfirmDeleteGoogle,
                        onCompleteAccountDeletion = onCompleteAccountDeletion,
                        onSelectQrColor = onSelectQrColor,
                        onResetQrColor = onResetQrColor,
                        onUpdateAllSettings = onUpdateAllSettings,
                        onSubmitSupportTicket = onSubmitSupportTicket,
                        onResetTicketSubmitted = onResetTicketSubmitted,
                        onOpenCoverManager = onOpenCoverManager,
                        onPickMediaForCrop = onPickMediaForCrop,
                        onDeleteCover = onDeleteCover,
                        onSelectCommunityTab = onSelectCommunityTab,
                        onSelectCommunitySort = onSelectCommunitySort,
                        onUpdateCommunityQuery = onUpdateCommunityQuery,
                        onRefreshCommunity = onRefreshCommunity,
                        onToggleFollowMember = onToggleFollowMember,
                        onDismissCommunityError = onDismissCommunityError,
                        onOpenPublicProfile = onOpenPublicProfile,
                        onPopPublicProfile = onPopPublicProfile,
                        onRefreshPublicProfile = onRefreshPublicProfile,
                        onToggleFollowPublicProfile = onToggleFollowPublicProfile,
                        onOpenConnections = onOpenConnections,
                        onCloseConnections = onCloseConnections,
                        onToggleFollowConnection = onToggleFollowConnection,
                        onSaveNickname = onSaveNickname,
                        onBlockActiveProfile = onBlockActiveProfile,
                        onSubmitReport = onSubmitReport,
                        onResetReport = onResetReport,
                        onUnblockUser = onUnblockUser,
                        onSignOut = onSignOut,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    )
                }
            }
        } else {
            Scaffold(
                containerColor = palette.background,
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                topBar = {
                    if (!showingSettings && !showingFullBleedProfile && !showingPublicProfile && !showingPostFlow) {
                        HomeTopBar(
                            topOverlay = uiState.topOverlay,
                            onSelectTopAction = onSelectTopAction
                        )
                    }
                },
                bottomBar = {
                    if (!showingSettings && !showingPostFlow) {
                        HomeBottomNavigationBar(
                            selectedTab = uiState.selectedTab,
                            onSelectTab = onSelectTab
                        )
                    }
                }
            ) { innerPadding ->
                StageRouter(
                    uiState = uiState,
                    authenticatedClient = authenticatedClient,
                    showingSettings = showingSettings,
                    showingPublicProfile = showingPublicProfile,
                    showingFullBleedProfile = showingFullBleedProfile,
                    showingCommunities = showingCommunities,
                    showingPostFlow = showingPostFlow,
                    postActions = postActions,
                    onSelectProfileTab = onSelectProfileTab,
                    onRefreshProfile = onRefreshProfile,
                    onOpenEditProfile = onOpenEditProfile,
                    onOpenSettings = onOpenSettings,
                    onOpenShareProfileDirect = onOpenShareProfileDirect,
                    onNavigateSettingsRoute = onNavigateSettingsRoute,
                    onNavigateSettingsBack = onNavigateSettingsBack,
                    onSettingsSearchQueryChange = onSettingsSearchQueryChange,
                    onSwitchAccount = onSwitchAccount,
                    onRemoveAccount = onRemoveAccount,
                    onStartAddAccount = onStartAddAccount,
                    onSelectDeleteReason = onSelectDeleteReason,
                    onUpdateDeleteCustomNote = onUpdateDeleteCustomNote,
                    onProceedDeleteExport = onProceedDeleteExport,
                    onExportUserData = onExportUserData,
                    onProceedDeleteVerify = onProceedDeleteVerify,
                    onSendDeleteOtp = onSendDeleteOtp,
                    onConfirmDeletePhone = onConfirmDeletePhone,
                    onConfirmDeleteGoogle = onConfirmDeleteGoogle,
                    onCompleteAccountDeletion = onCompleteAccountDeletion,
                    onSelectQrColor = onSelectQrColor,
                    onResetQrColor = onResetQrColor,
                    onUpdateAllSettings = onUpdateAllSettings,
                    onSubmitSupportTicket = onSubmitSupportTicket,
                    onResetTicketSubmitted = onResetTicketSubmitted,
                    onOpenCoverManager = onOpenCoverManager,
                    onPickMediaForCrop = onPickMediaForCrop,
                    onDeleteCover = onDeleteCover,
                    onSelectCommunityTab = onSelectCommunityTab,
                    onSelectCommunitySort = onSelectCommunitySort,
                    onUpdateCommunityQuery = onUpdateCommunityQuery,
                    onRefreshCommunity = onRefreshCommunity,
                    onToggleFollowMember = onToggleFollowMember,
                    onDismissCommunityError = onDismissCommunityError,
                    onOpenPublicProfile = onOpenPublicProfile,
                    onPopPublicProfile = onPopPublicProfile,
                    onRefreshPublicProfile = onRefreshPublicProfile,
                    onToggleFollowPublicProfile = onToggleFollowPublicProfile,
                    onOpenConnections = onOpenConnections,
                    onCloseConnections = onCloseConnections,
                    onToggleFollowConnection = onToggleFollowConnection,
                    onSaveNickname = onSaveNickname,
                    onBlockActiveProfile = onBlockActiveProfile,
                    onSubmitReport = onSubmitReport,
                    onResetReport = onResetReport,
                    onUnblockUser = onUnblockUser,
                    onSignOut = onSignOut,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                )
            }
        }

        if (uiState.showEditProfile) {
            EditProfileModal(
                uiState = uiState,
                onDismiss = { onOpenEditProfile(false) },
                onSaveProfile = onSaveProfile,
                onSendProfilePhoneOtp = onSendProfilePhoneOtp,
                onVerifyProfilePhoneOtp = onVerifyProfilePhoneOtp
            )
        }

        uiState.pendingCrop?.let { cropReq ->
            ImageCropperModal(
                bitmap = cropReq.bitmap,
                isAvatar = cropReq.isAvatar,
                onCancel = onCancelCrop,
                onConfirmCrop = onConfirmCrop
            )
        }
        if (uiState.accountRecoveredBanner) {
            Row(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 10.dp)
                    .clip(RoundedCornerShape(50))
                    .background(TelefamCrimson)
                    .clickable { onDismissAccountRecoveredBanner() }
                    .padding(horizontal = 16.dp, vertical = 10.dp)
                    .testTag("account_recovered_banner"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = LucideIcons.CheckCircle2,
                    contentDescription = null,
                    tint = TelefamWhite,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = stringResource(R.string.settings_account_recovered),
                    color = TelefamWhite,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
private fun StageRouter(
    uiState: AuthUiState,
    authenticatedClient: OkHttpClient,
    showingSettings: Boolean,
    showingPublicProfile: Boolean,
    showingFullBleedProfile: Boolean,
    showingCommunities: Boolean,
    showingPostFlow: Boolean,
    postActions: PostComposerActions,
    onSelectProfileTab: (ProfileContentTab) -> Unit,
    onRefreshProfile: () -> Unit,
    onOpenEditProfile: (Boolean) -> Unit,
    onOpenSettings: (Boolean) -> Unit,
    onOpenShareProfileDirect: () -> Unit,
    onNavigateSettingsRoute: (SettingsRoute) -> Unit,
    onNavigateSettingsBack: () -> Unit,
    onSettingsSearchQueryChange: (String) -> Unit,
    onSwitchAccount: (String) -> Unit,
    onRemoveAccount: (String) -> Unit,
    onStartAddAccount: () -> Unit,
    onSelectDeleteReason: (String) -> Unit,
    onUpdateDeleteCustomNote: (String) -> Unit,
    onProceedDeleteExport: () -> Unit,
    onExportUserData: ((String) -> Unit) -> Unit,
    onProceedDeleteVerify: () -> Unit,
    onSendDeleteOtp: () -> Unit,
    onConfirmDeletePhone: (String) -> Unit,
    onConfirmDeleteGoogle: () -> Unit,
    onCompleteAccountDeletion: () -> Unit,
    onSelectQrColor: (String) -> Unit,
    onResetQrColor: () -> Unit,
    onUpdateAllSettings: (AccountSettingsPayload) -> Unit,
    onSubmitSupportTicket: (kind: String, category: String, subject: String, details: String) -> Unit,
    onResetTicketSubmitted: () -> Unit,
    onOpenCoverManager: (Boolean) -> Unit,
    onPickMediaForCrop: (Uri, Boolean) -> Unit,
    onDeleteCover: (String) -> Unit,
    onSelectCommunityTab: (CommunityTab) -> Unit,
    onSelectCommunitySort: (CommunitySort) -> Unit,
    onUpdateCommunityQuery: (String) -> Unit,
    onRefreshCommunity: () -> Unit,
    onToggleFollowMember: (CachedCommunityMember) -> Unit,
    onDismissCommunityError: () -> Unit,
    onOpenPublicProfile: (String) -> Unit,
    onPopPublicProfile: () -> Unit,
    onRefreshPublicProfile: () -> Unit,
    onToggleFollowPublicProfile: () -> Unit,
    onOpenConnections: (targetUserId: String, kind: String, allowedByPrivacy: Boolean) -> Unit,
    onCloseConnections: () -> Unit,
    onToggleFollowConnection: (CachedCommunityMember) -> Unit,
    onSaveNickname: (String) -> Unit,
    onBlockActiveProfile: () -> Unit,
    onSubmitReport: (category: String, details: String) -> Unit,
    onResetReport: () -> Unit,
    onUnblockUser: (String) -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier
) {
    when {
        showingSettings -> {
            SettingsScreen(
                uiState = uiState,
                authenticatedClient = authenticatedClient,
                onBack = onNavigateSettingsBack,
                onNavigateRoute = onNavigateSettingsRoute,
                onSearchQueryChange = onSettingsSearchQueryChange,
                onSwitchAccount = onSwitchAccount,
                onRemoveAccount = onRemoveAccount,
                onStartAddAccount = onStartAddAccount,
                onSelectDeleteReason = onSelectDeleteReason,
                onUpdateDeleteCustomNote = onUpdateDeleteCustomNote,
                onProceedDeleteExport = onProceedDeleteExport,
                onExportUserData = onExportUserData,
                onProceedDeleteVerify = onProceedDeleteVerify,
                onSendDeleteOtp = onSendDeleteOtp,
                onConfirmDeletePhone = onConfirmDeletePhone,
                onConfirmDeleteGoogle = onConfirmDeleteGoogle,
                onCompleteAccountDeletion = onCompleteAccountDeletion,
                onSelectQrColor = onSelectQrColor,
                onResetQrColor = onResetQrColor,
                onUpdateAllSettings = onUpdateAllSettings,
                onUnblockUser = onUnblockUser,
                onSubmitTicket = onSubmitSupportTicket,
                onResetTicketSubmitted = onResetTicketSubmitted,
                onSignOut = onSignOut,
                modifier = modifier
            )
        }
        showingPublicProfile -> {
            PublicProfileScreen(
                uiState = uiState,
                authenticatedClient = authenticatedClient,
                onBack = onPopPublicProfile,
                onRefresh = onRefreshPublicProfile,
                onToggleFollow = onToggleFollowPublicProfile,
                onOpenConnections = onOpenConnections,
                onCloseConnections = onCloseConnections,
                onToggleFollowConnection = onToggleFollowConnection,
                onOpenMemberProfile = { member ->
                    onOpenPublicProfile(member.username.ifBlank { member.userId })
                },
                onSaveNickname = onSaveNickname,
                onBlockUser = onBlockActiveProfile,
                onSubmitReport = onSubmitReport,
                onResetReport = onResetReport,
                modifier = modifier
            )
        }
        showingFullBleedProfile -> {
            OwnerProfileScreen(
                uiState = uiState,
                authenticatedClient = authenticatedClient,
                onRefreshProfile = onRefreshProfile,
                onSelectProfileTab = onSelectProfileTab,
                onOpenEditProfile = { onOpenEditProfile(true) },
                onOpenSettings = { onOpenSettings(true) },
                onOpenShareProfile = onOpenShareProfileDirect,
                onOpenCoverManager = { onOpenCoverManager(true) },
                onPickAvatarUri = { uri -> onPickMediaForCrop(uri, true) },
                onPickCoverUri = { uri -> onPickMediaForCrop(uri, false) },
                onDeleteCover = onDeleteCover,
                onDismissCoverManager = { onOpenCoverManager(false) },
                onOpenConnections = onOpenConnections,
                onCloseConnections = onCloseConnections,
                onToggleFollowConnection = onToggleFollowConnection,
                onOpenMemberProfile = { member ->
                    onOpenPublicProfile(member.username.ifBlank { member.userId })
                },
                modifier = modifier
            )
        }
        showingCommunities -> {
            CommunitiesScreen(
                uiState = uiState,
                authenticatedClient = authenticatedClient,
                onSelectCommunityTab = onSelectCommunityTab,
                onSelectCommunitySort = onSelectCommunitySort,
                onUpdateQuery = onUpdateCommunityQuery,
                onRefresh = onRefreshCommunity,
                onToggleFollow = onToggleFollowMember,
                onOpenProfile = { member ->
                    onOpenPublicProfile(member.username.ifBlank { member.userId })
                },
                onDismissError = onDismissCommunityError,
                modifier = modifier
            )
        }
        showingPostFlow -> {
            when (uiState.postComposer.screenMode) {
                PostScreenMode.COMPOSER -> {
                    CreatePostScreen(
                        uiState = uiState,
                        authenticatedClient = authenticatedClient,
                        onBack = postActions.onBackHome,
                        onPublishClick = postActions.onPublishClick,
                        onOpenMediaReview = { postActions.onOpenScreenMode(PostScreenMode.MEDIA_REVIEW) },
                        onSelectAudience = postActions.onSelectAudience,
                        onTextChange = postActions.onTextChange,
                        onToggleBold = postActions.onToggleBold,
                        onToggleItalic = postActions.onToggleItalic,
                        onToggleUnderline = postActions.onToggleUnderline,
                        onCycleFontSize = postActions.onCycleFontSize,
                        onSetFontSize = postActions.onSetFontSize,
                        onSelectFont = postActions.onSelectFont,
                        onSelectTextColor = postActions.onSelectTextColor,
                        onSelectBackground = postActions.onSelectBackground,
                        onPhotosPicked = postActions.onPhotosPicked,
                        onVideoPicked = postActions.onVideoPicked,
                        modifier = modifier
                    )
                }
                PostScreenMode.MEDIA_REVIEW -> {
                    PostMediaReviewScreen(
                        uiState = uiState,
                        onBackToComposer = { postActions.onOpenScreenMode(PostScreenMode.COMPOSER) },
                        onPublishClick = postActions.onPublishClick,
                        onSelectPhotoIndex = postActions.onSelectPhotoIndex,
                        onPhotoCaptionChange = postActions.onPhotoCaptionChange,
                        onRemovePhoto = postActions.onRemovePhoto,
                        onAddMorePhotos = postActions.onPhotosPicked,
                        onTrimRangeChange = postActions.onTrimRangeChange,
                        onTrimFinished = postActions.onTrimFinished,
                        onSelectSuggestedThumb = postActions.onSelectSuggestedThumb,
                        onCustomThumbPicked = postActions.onCustomThumbPicked,
                        onSubtitlePicked = postActions.onSubtitlePicked,
                        onRemoveVideo = postActions.onRemoveVideo,
                        onDescriptionChange = postActions.onDescriptionChange,
                        onHashtagInputChange = postActions.onHashtagInputChange,
                        onCommitHashtag = postActions.onCommitHashtag,
                        onRemoveHashtag = postActions.onRemoveHashtag,
                        modifier = modifier
                    )
                }
                PostScreenMode.PROGRESS -> {
                    PostPublishProgressScreen(
                        composer = uiState.postComposer,
                        onRetry = postActions.onPublishClick,
                        onDone = postActions.onBackHome,
                        modifier = modifier
                    )
                }
            }
        }
        else -> {
            HomeStageContent(
                uiState = uiState,
                onSignOut = onSignOut,
                modifier = modifier
            )
        }
    }
}

@Composable
private fun HomeTopBar(
    topOverlay: TopOverlayAction,
    onSelectTopAction: (TopOverlayAction) -> Unit
) {
    val palette = LocalTelefamPalette.current

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(palette.background)
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        // Left: Red Rounded-Square Logo + Telefam Wordmark
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .shadow(
                        elevation = 10.dp,
                        shape = RoundedCornerShape(11.dp),
                        ambientColor = TelefamCrimsonBright,
                        spotColor = TelefamCrimsonBright
                    )
                    .clip(RoundedCornerShape(11.dp))
                    .background(
                        brush = Brush.linearGradient(
                            colors = listOf(Color(0xFFFF2B2F), Color(0xFFD6080D), Color(0xFF8C0004)),
                            start = Offset(0f, 0f),
                            end = Offset(100f, 100f)
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                PaperPlaneIcon(
                    color = TelefamWhite,
                    shadowColor = Color(0xFFD9D9E0),
                    modifier = Modifier.size(24.dp)
                )
            }

            Spacer(modifier = Modifier.width(10.dp))

            Text(
                text = buildAnnotatedString {
                    withStyle(SpanStyle(color = palette.textPrimary)) {
                        append(stringResource(R.string.brand_tele))
                    }
                    withStyle(SpanStyle(color = TelefamCrimsonBright)) {
                        append(stringResource(R.string.brand_fam))
                    }
                },
                fontFamily = PlusJakartaFamily,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 27.sp,
                letterSpacing = (-0.7).sp
            )
        }

        // Right: Search, Notifications, Reels
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            TopCircleActionButton(
                icon = LucideIcons.Search,
                contentDescription = stringResource(R.string.cd_search),
                isSelected = topOverlay == TopOverlayAction.SEARCH,
                isReelsAccent = false,
                onClick = { onSelectTopAction(TopOverlayAction.SEARCH) },
                modifier = Modifier.testTag("top_search_button")
            )

            TopCircleActionButton(
                icon = LucideIcons.Bell,
                contentDescription = stringResource(R.string.cd_notifications),
                isSelected = topOverlay == TopOverlayAction.NOTIFICATIONS,
                isReelsAccent = false,
                onClick = { onSelectTopAction(TopOverlayAction.NOTIFICATIONS) },
                modifier = Modifier.testTag("top_notifications_button")
            )

            TopCircleActionButton(
                icon = LucideIcons.Clapperboard,
                contentDescription = stringResource(R.string.cd_reels),
                isSelected = topOverlay == TopOverlayAction.REELS,
                isReelsAccent = true,
                onClick = { onSelectTopAction(TopOverlayAction.REELS) },
                modifier = Modifier.testTag("top_reels_button")
            )
        }
    }
}

@Composable
private fun TopCircleActionButton(
    icon: ImageVector,
    contentDescription: String,
    isSelected: Boolean,
    isReelsAccent: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalTelefamPalette.current
    val interactionSource = remember { MutableInteractionSource() }

    val bgColor = when {
        isSelected -> TelefamCrimsonBright
        isReelsAccent -> palette.iconButtonBg
        else -> palette.iconButtonBg
    }
    val borderColor = when {
        isSelected -> TelefamCrimsonBright
        isReelsAccent -> TelefamCrimson.copy(alpha = 0.65f)
        else -> palette.iconButtonBorder
    }
    val iconTint = when {
        isSelected -> TelefamWhite
        isReelsAccent -> TelefamCrimsonBright
        else -> palette.textPrimary
    }

    Box(
        modifier = modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(bounded = false, radius = 24.dp),
                role = Role.Button,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(42.dp)
                .clip(CircleShape)
                .background(bgColor)
                .border(1.dp, borderColor, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = iconTint,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun HomeBottomNavigationBar(
    selectedTab: HomeTab,
    onSelectTab: (HomeTab) -> Unit
) {
    val palette = LocalTelefamPalette.current

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(palette.navBackground)
            .navigationBarsPadding()
    ) {
        HorizontalDivider(color = palette.navBorder, thickness = 1.dp)

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(72.dp)
                .padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceAround
        ) {
            BottomNavItem(
                label = stringResource(R.string.nav_home),
                icon = if (selectedTab == HomeTab.HOME) LucideIcons.HomeFilled else LucideIcons.Home,
                selected = selectedTab == HomeTab.HOME,
                onClick = { onSelectTab(HomeTab.HOME) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("nav_home_button")
            )

            BottomNavItem(
                label = stringResource(R.string.nav_communities),
                icon = LucideIcons.Users,
                selected = selectedTab == HomeTab.COMMUNITIES,
                onClick = { onSelectTab(HomeTab.COMMUNITIES) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("nav_communities_button")
            )

            // Center Raised Crimson Post Button
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(role = Role.Tab, onClick = { onSelectTab(HomeTab.POST) })
                    .padding(vertical = 4.dp)
                    .testTag("nav_post_button"),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Box(
                    modifier = Modifier
                        .offset(y = (-4).dp)
                        .size(44.dp)
                        .shadow(
                            elevation = 12.dp,
                            shape = CircleShape,
                            ambientColor = TelefamCrimsonBright,
                            spotColor = TelefamCrimsonBright
                        )
                        .clip(CircleShape)
                        .background(
                            brush = Brush.verticalGradient(
                                colors = listOf(TelefamCrimsonBright, TelefamCrimson, TelefamCrimsonDeep)
                            )
                        )
                        .border(1.dp, Color(0x55FFA6A8), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = LucideIcons.Plus,
                        contentDescription = stringResource(R.string.nav_post),
                        tint = TelefamWhite,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Text(
                    text = stringResource(R.string.nav_post),
                    fontSize = 11.sp,
                    fontWeight = if (selectedTab == HomeTab.POST) FontWeight.SemiBold else FontWeight.Medium,
                    color = if (selectedTab == HomeTab.POST) TelefamCrimsonBright else palette.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            BottomNavItem(
                label = stringResource(R.string.nav_chats),
                icon = LucideIcons.MessageCircle,
                selected = selectedTab == HomeTab.CHATS,
                onClick = { onSelectTab(HomeTab.CHATS) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("nav_chats_button")
            )

            BottomNavItem(
                label = stringResource(R.string.nav_profile),
                icon = LucideIcons.User,
                selected = selectedTab == HomeTab.PROFILE,
                onClick = { onSelectTab(HomeTab.PROFILE) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("nav_profile_button")
            )
        }
    }
}

@Composable
private fun BottomNavItem(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalTelefamPalette.current
    val tint = if (selected) TelefamCrimsonBright else palette.textPrimary

    Column(
        modifier = modifier
            .height(60.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(role = Role.Tab, onClick = onClick)
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = tint,
            modifier = Modifier.size(23.dp)
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = tint,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun HomeNavigationRail(
    selectedTab: HomeTab,
    onSelectTab: (HomeTab) -> Unit
) {
    val palette = LocalTelefamPalette.current

    Column(
        modifier = Modifier
            .fillMaxHeight()
            .width(88.dp)
            .background(palette.navBackground)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        BottomNavItem(
            label = stringResource(R.string.nav_home),
            icon = if (selectedTab == HomeTab.HOME) LucideIcons.HomeFilled else LucideIcons.Home,
            selected = selectedTab == HomeTab.HOME,
            onClick = { onSelectTab(HomeTab.HOME) },
            modifier = Modifier.fillMaxWidth()
        )
        BottomNavItem(
            label = stringResource(R.string.nav_communities),
            icon = LucideIcons.Users,
            selected = selectedTab == HomeTab.COMMUNITIES,
            onClick = { onSelectTab(HomeTab.COMMUNITIES) },
            modifier = Modifier.fillMaxWidth()
        )
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(
                    brush = Brush.verticalGradient(
                        colors = listOf(TelefamCrimsonBright, TelefamCrimson, TelefamCrimsonDeep)
                    )
                )
                .clickable(role = Role.Tab, onClick = { onSelectTab(HomeTab.POST) }),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = LucideIcons.Plus,
                contentDescription = stringResource(R.string.nav_post),
                tint = TelefamWhite,
                modifier = Modifier.size(22.dp)
            )
        }
        BottomNavItem(
            label = stringResource(R.string.nav_chats),
            icon = LucideIcons.MessageCircle,
            selected = selectedTab == HomeTab.CHATS,
            onClick = { onSelectTab(HomeTab.CHATS) },
            modifier = Modifier.fillMaxWidth()
        )
        BottomNavItem(
            label = stringResource(R.string.nav_profile),
            icon = LucideIcons.User,
            selected = selectedTab == HomeTab.PROFILE,
            onClick = { onSelectTab(HomeTab.PROFILE) },
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun HomeStageContent(
    uiState: AuthUiState,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalTelefamPalette.current

    val (activeTitle, activeIcon) = when (uiState.topOverlay) {
        TopOverlayAction.SEARCH -> stringResource(R.string.cd_search) to LucideIcons.Search
        TopOverlayAction.NOTIFICATIONS -> stringResource(R.string.cd_notifications) to LucideIcons.Bell
        TopOverlayAction.REELS -> stringResource(R.string.cd_reels) to LucideIcons.Clapperboard
        TopOverlayAction.NONE -> when (uiState.selectedTab) {
            HomeTab.HOME -> stringResource(R.string.nav_home) to LucideIcons.HomeFilled
            HomeTab.COMMUNITIES -> stringResource(R.string.nav_communities) to LucideIcons.Users
            HomeTab.POST -> stringResource(R.string.nav_post) to LucideIcons.Plus
            HomeTab.CHATS -> stringResource(R.string.nav_chats) to LucideIcons.MessageCircle
            HomeTab.PROFILE -> stringResource(R.string.nav_profile) to LucideIcons.User
        }
    }

    Box(
        modifier = modifier.padding(horizontal = 20.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 420.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(palette.cardBackground)
                .border(1.dp, palette.cardBorder, RoundedCornerShape(24.dp))
                .padding(horizontal = 24.dp, vertical = 32.dp)
                .testTag("coming_soon_card"),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(TelefamCrimsonBright.copy(alpha = 0.14f))
                    .border(1.dp, TelefamCrimsonBright.copy(alpha = 0.35f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = activeIcon,
                    contentDescription = activeTitle,
                    tint = TelefamCrimsonBright,
                    modifier = Modifier.size(28.dp)
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = activeTitle,
                style = MaterialTheme.typography.headlineSmall,
                color = palette.textPrimary
            )

            Spacer(modifier = Modifier.height(10.dp))

            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(TelefamCrimsonBright.copy(alpha = 0.14f))
                    .border(1.dp, TelefamCrimsonBright.copy(alpha = 0.4f), CircleShape)
                    .padding(horizontal = 16.dp, vertical = 6.dp)
            ) {
                Text(
                    text = stringResource(R.string.coming_soon),
                    fontFamily = JetBrainsMonoFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    color = TelefamCrimsonBright
                )
            }

            if (uiState.topOverlay == TopOverlayAction.NONE && uiState.selectedTab == HomeTab.PROFILE) {
                val cachedIdentity = uiState.session?.phoneDisplay?.takeIf { it.isNotBlank() }
                    ?: uiState.session?.email?.takeIf { it.isNotBlank() }
                    ?: uiState.session?.displayName?.takeIf { it.isNotBlank() }

                if (!cachedIdentity.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = cachedIdentity,
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.textSecondary
                    )
                }

                Spacer(modifier = Modifier.height(20.dp))

                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(palette.inputBackground)
                        .border(1.2.dp, TelefamCrimson, CircleShape)
                        .clickable(role = Role.Button, onClick = onSignOut)
                        .testTag("sign_out_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = LucideIcons.LogOut,
                        contentDescription = stringResource(R.string.cd_sign_out),
                        tint = palette.textPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            if (uiState.isNetworkUnreachable) {
                Spacer(modifier = Modifier.height(16.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                    modifier = Modifier.testTag("offline_cached_badge")
                ) {
                    Icon(
                        imageVector = LucideIcons.WifiOff,
                        contentDescription = stringResource(R.string.no_internet_banner),
                        tint = palette.textSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.no_internet_banner),
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary
                    )
                }
            }
        }
    }
}
