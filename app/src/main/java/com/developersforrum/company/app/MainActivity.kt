package com.developersforrum.company.app

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.developersforrum.company.app.ui.auth.AuthViewModel
import com.developersforrum.company.app.ui.auth.TelefamAuthRoot
import com.developersforrum.company.app.ui.post.PostComposerActions
import com.developersforrum.company.app.ui.theme.TelefamTheme

class MainActivity : ComponentActivity() {

    private val authViewModel: AuthViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        authViewModel.handleIncomingDeepLink(intent?.dataString)
        setContent {
            val isDark = isSystemInDarkTheme()
            DisposableEffect(isDark) {
                enableEdgeToEdge(
                    statusBarStyle = if (isDark) {
                        SystemBarStyle.dark(Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                    },
                    navigationBarStyle = if (isDark) {
                        SystemBarStyle.dark(Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                    }
                )
                onDispose {}
            }

            TelefamTheme(darkTheme = isDark) {
                val uiState by authViewModel.uiState.collectAsStateWithLifecycle()
                TelefamAuthRoot(
                    uiState = uiState,
                    authenticatedClient = authViewModel.authenticatedOkHttpClient,
                    onSelectCountry = authViewModel::selectCountry,
                    onPhoneChange = authViewModel::updatePhoneInput,
                    onSendOtp = authViewModel::submitPhoneForOtp,
                    onContinueWithGoogle = { authViewModel.continueWithGoogle(this) },
                    onOtpChange = authViewModel::updateOtpCode,
                    onVerifyOtp = authViewModel::verifyOtp,
                    onResendOtp = authViewModel::resendOtp,
                    onChangePhone = authViewModel::changePhoneNumber,
                    onSelectHomeTab = authViewModel::selectHomeTab,
                    onSelectTopAction = authViewModel::selectTopAction,
                    onSelectProfileTab = authViewModel::selectProfileContentTab,
                    onRefreshProfile = authViewModel::refreshProfilePullDown,
                    onOpenEditProfile = authViewModel::openEditProfile,
                    onOpenSettings = authViewModel::openSettingsModal,
                    onOpenShareProfileDirect = authViewModel::openShareProfileDirect,
                    onNavigateSettingsRoute = authViewModel::navigateSettingsRoute,
                    onNavigateSettingsBack = authViewModel::navigateSettingsBack,
                    onSettingsSearchQueryChange = authViewModel::updateSettingsSearchQuery,
                    onSwitchAccount = authViewModel::switchAccount,
                    onRemoveAccount = authViewModel::removeSavedAccount,
                    onStartAddAccount = authViewModel::startAddAccountFlow,
                    onCancelAddAccount = authViewModel::cancelAddAccountFlow,
                    onSelectDeleteReason = authViewModel::selectDeleteReason,
                    onUpdateDeleteCustomNote = authViewModel::updateDeleteCustomNote,
                    onProceedDeleteExport = authViewModel::proceedToDeleteDataExport,
                    onExportUserData = authViewModel::generateDataExport,
                    onProceedDeleteVerify = authViewModel::proceedToDeleteVerification,
                    onSendDeleteOtp = authViewModel::sendDeleteVerificationOtp,
                    onConfirmDeletePhone = authViewModel::confirmDeleteWithPhoneOtp,
                    onConfirmDeleteGoogle = { authViewModel.confirmDeleteWithGoogle(this) },
                    onCompleteAccountDeletion = authViewModel::completeAccountDeletionSignOut,
                    onSelectQrColor = authViewModel::selectQrColor,
                    onResetQrColor = authViewModel::resetQrColor,
                    onUpdateAllSettings = authViewModel::updateAllSettings,
                    onSubmitSupportTicket = authViewModel::submitSupportTicket,
                    onResetTicketSubmitted = authViewModel::resetTicketSubmitted,
                    onDismissAccountRecoveredBanner = authViewModel::dismissAccountRecoveredBanner,
                    onOpenCoverManager = authViewModel::openCoverManager,
                    onPickMediaForCrop = authViewModel::onMediaPickedForCrop,
                    onCancelCrop = authViewModel::cancelCrop,
                    onConfirmCrop = authViewModel::confirmCrop,
                    onDeleteCover = authViewModel::deleteCoverImage,
                    onSaveProfile = authViewModel::saveEditedProfile,
                    onSendProfilePhoneOtp = authViewModel::sendProfilePhoneOtp,
                    onVerifyProfilePhoneOtp = authViewModel::verifyProfilePhoneOtp,
                    onSelectCommunityTab = authViewModel::selectCommunityTab,
                    onSelectCommunitySort = authViewModel::selectCommunitySort,
                    onUpdateCommunityQuery = authViewModel::updateCommunityQuery,
                    onRefreshCommunity = authViewModel::refreshCommunityPullDown,
                    onToggleFollowMember = authViewModel::toggleFollowMember,
                    onDismissCommunityError = authViewModel::dismissCommunityError,
                    onOpenPublicProfile = authViewModel::openPublicProfile,
                    onPopPublicProfile = authViewModel::popPublicProfile,
                    onRefreshPublicProfile = authViewModel::refreshActivePublicProfile,
                    onToggleFollowPublicProfile = authViewModel::toggleFollowOnActivePublicProfile,
                    onOpenConnections = authViewModel::openConnectionsList,
                    onCloseConnections = authViewModel::closeConnectionsList,
                    onToggleFollowConnection = authViewModel::toggleFollowConnectionMember,
                    onSaveNickname = authViewModel::saveNicknameForActiveProfile,
                    onBlockActiveProfile = authViewModel::blockActivePublicProfile,
                    onSubmitReport = authViewModel::submitReportForActiveProfile,
                    onResetReport = authViewModel::resetReportState,
                    onUnblockUser = authViewModel::unblockUserFromSettings,
                    onSignOut = authViewModel::signOut,
                    postActions = androidx.compose.runtime.remember {
                        PostComposerActions(
                            onBackHome = authViewModel::cancelPostComposerAndReturnHome,
                            onOpenScreenMode = authViewModel::openPostScreenMode,
                            onPublishClick = authViewModel::publishPost,
                            onSelectAudience = authViewModel::selectPostAudience,
                            onTextChange = authViewModel::updatePostText,
                            onDescriptionChange = authViewModel::updatePostDescription,
                            onHashtagInputChange = authViewModel::updateHashtagInput,
                            onCommitHashtag = authViewModel::commitPendingHashtag,
                            onRemoveHashtag = authViewModel::removePostHashtag,
                            onToggleBold = authViewModel::togglePostBold,
                            onToggleItalic = authViewModel::togglePostItalic,
                            onToggleUnderline = authViewModel::togglePostUnderline,
                            onCycleFontSize = authViewModel::cyclePostFontSize,
                            onSetFontSize = authViewModel::setPostFontSize,
                            onSelectFont = authViewModel::selectPostFont,
                            onSelectTextColor = authViewModel::selectPostTextColor,
                            onSelectBackground = authViewModel::selectPostBackground,
                            onPhotosPicked = authViewModel::addPostPhotos,
                            onSelectPhotoIndex = authViewModel::selectActivePhotoIndex,
                            onPhotoCaptionChange = authViewModel::updatePhotoCaption,
                            onRemovePhoto = authViewModel::removePostPhoto,
                            onVideoPicked = authViewModel::selectPostVideo,
                            onTrimRangeChange = authViewModel::updateVideoTrimRange,
                            onTrimFinished = authViewModel::refreshTrimmedVideoThumbnails,
                            onSelectSuggestedThumb = authViewModel::selectVideoSuggestedThumbnail,
                            onCustomThumbPicked = authViewModel::selectCustomVideoThumbnail,
                            onSubtitlePicked = authViewModel::attachVideoSubtitle,
                            onRemoveVideo = authViewModel::removePostVideo
                        )
                    }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        authViewModel.handleIncomingDeepLink(intent.dataString)
    }
}
