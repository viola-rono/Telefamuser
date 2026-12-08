package com.developersforrum.company.app.ui.auth

import android.graphics.RectF
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.developersforrum.company.app.R
import com.developersforrum.company.app.nativecore.CountryItem
import com.developersforrum.company.app.security.AccountSettingsPayload
import com.developersforrum.company.app.security.CachedCommunityMember
import com.developersforrum.company.app.ui.components.GlossyRedButton
import com.developersforrum.company.app.ui.components.GoogleGLogo
import com.developersforrum.company.app.ui.components.PaperPlaneIcon
import com.developersforrum.company.app.ui.components.Phone3DBadge
import com.developersforrum.company.app.ui.components.Shield3DBadge
import com.developersforrum.company.app.ui.components.TelefamBackdrop
import com.developersforrum.company.app.ui.components.TelefamBrandHeader
import com.developersforrum.company.app.ui.home.MainHomeScreen
import com.developersforrum.company.app.ui.icons.LucideIcons
import com.developersforrum.company.app.ui.post.PostComposerActions
import com.developersforrum.company.app.ui.theme.JetBrainsMonoFamily
import com.developersforrum.company.app.ui.theme.LocalTelefamPalette
import com.developersforrum.company.app.ui.theme.TelefamCrimson
import com.developersforrum.company.app.ui.theme.TelefamCrimsonBright
import com.developersforrum.company.app.ui.theme.TelefamWhite
import okhttp3.OkHttpClient

@Composable
fun TelefamAuthRoot(
    uiState: AuthUiState,
    authenticatedClient: OkHttpClient,
    onSelectCountry: (CountryItem) -> Unit,
    onPhoneChange: (String) -> Unit,
    onSendOtp: () -> Unit,
    onContinueWithGoogle: () -> Unit,
    onOtpChange: (String) -> Unit,
    onVerifyOtp: () -> Unit,
    onResendOtp: () -> Unit,
    onChangePhone: () -> Unit,
    onSelectHomeTab: (HomeTab) -> Unit,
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
    onCancelAddAccount: () -> Unit,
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
    var showCountryPicker by remember { mutableStateOf(false) }

    if (uiState.step == AuthStep.AUTHENTICATED) {
        MainHomeScreen(
            uiState = uiState,
            authenticatedClient = authenticatedClient,
            onSelectTab = onSelectHomeTab,
            onSelectTopAction = onSelectTopAction,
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
            onDismissAccountRecoveredBanner = onDismissAccountRecoveredBanner,
            onOpenCoverManager = onOpenCoverManager,
            onPickMediaForCrop = onPickMediaForCrop,
            onCancelCrop = onCancelCrop,
            onConfirmCrop = onConfirmCrop,
            onDeleteCover = onDeleteCover,
            onSaveProfile = onSaveProfile,
            onSendProfilePhoneOtp = onSendProfilePhoneOtp,
            onVerifyProfilePhoneOtp = onVerifyProfilePhoneOtp,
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
            postActions = postActions
        )
        return
    }

    TelefamBackdrop {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
        ) {
            val isWideTablet = maxWidth >= 720.dp

            when (uiState.step) {
                AuthStep.PHONE_ENTRY -> {
                    if (uiState.isAddingAccountFlow) {
                        BackHandler(onBack = onCancelAddAccount)
                    }
                    PhoneEntryContent(
                        uiState = uiState,
                        isWideTablet = isWideTablet,
                        onOpenCountryPicker = { showCountryPicker = true },
                        onPhoneChange = onPhoneChange,
                        onSendOtp = onSendOtp,
                        onContinueWithGoogle = onContinueWithGoogle
                    )
                    if (uiState.isAddingAccountFlow) {
                        Box(
                            modifier = Modifier
                                .padding(12.dp)
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(LocalTelefamPalette.current.cardBackground.copy(alpha = 0.85f))
                                .border(1.dp, LocalTelefamPalette.current.cardBorder, CircleShape)
                                .clickable(role = Role.Button, onClick = onCancelAddAccount)
                                .testTag("add_account_cancel_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = LucideIcons.ChevronLeft,
                                contentDescription = stringResource(R.string.cd_back),
                                tint = LocalTelefamPalette.current.textPrimary,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }
                AuthStep.OTP_VERIFICATION -> {
                    BackHandler(onBack = onChangePhone)
                    OtpVerificationContent(
                        uiState = uiState,
                        isWideTablet = isWideTablet,
                        onOtpChange = onOtpChange,
                        onVerifyOtp = onVerifyOtp,
                        onResendOtp = onResendOtp,
                        onChangePhone = onChangePhone
                    )
                }
                AuthStep.AUTHENTICATED -> Unit
            }
        }

        if (showCountryPicker) {
            CountryPickerSheet(
                countries = uiState.countries,
                selectedCountry = uiState.selectedCountry,
                onSelect = onSelectCountry,
                onDismiss = { showCountryPicker = false }
            )
        }
    }
}

@Composable
private fun PhoneEntryContent(
    uiState: AuthUiState,
    isWideTablet: Boolean,
    onOpenCountryPicker: () -> Unit,
    onPhoneChange: (String) -> Unit,
    onSendOtp: () -> Unit,
    onContinueWithGoogle: () -> Unit
) {
    val scrollState = rememberScrollState()
    val palette = LocalTelefamPalette.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(horizontal = 20.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(modifier = Modifier.height(6.dp))

        if (isWideTablet) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 980.dp)
                    .padding(top = 24.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(40.dp)
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    TelefamBrandHeader(logoSize = 84.dp)
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = stringResource(R.string.hero_headline),
                        style = MaterialTheme.typography.headlineSmall,
                        color = palette.textPrimary,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Box(
                        modifier = Modifier
                            .width(52.dp)
                            .height(3.5.dp)
                            .clip(CircleShape)
                            .background(TelefamCrimsonBright)
                    )
                    Spacer(modifier = Modifier.height(20.dp))
                    LaptopIllustration(modifier = Modifier.height(170.dp))
                }

                Box(modifier = Modifier.weight(1f)) {
                    PhoneEntryCard(
                        uiState = uiState,
                        onOpenCountryPicker = onOpenCountryPicker,
                        onPhoneChange = onPhoneChange,
                        onSendOtp = onSendOtp,
                        onContinueWithGoogle = onContinueWithGoogle
                    )
                }
            }
        } else {
            TelefamBrandHeader(logoSize = 72.dp)

            Spacer(modifier = Modifier.height(14.dp))

            Text(
                text = stringResource(R.string.hero_headline),
                style = MaterialTheme.typography.headlineSmall.copy(fontSize = 18.sp, lineHeight = 24.sp),
                color = palette.textPrimary,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(10.dp))

            Box(
                modifier = Modifier
                    .width(48.dp)
                    .height(3.dp)
                    .clip(CircleShape)
                    .background(TelefamCrimsonBright)
            )

            Spacer(modifier = Modifier.height(16.dp))

            PhoneEntryCard(
                uiState = uiState,
                onOpenCountryPicker = onOpenCountryPicker,
                onPhoneChange = onPhoneChange,
                onSendOtp = onSendOtp,
                onContinueWithGoogle = onContinueWithGoogle,
                modifier = Modifier.widthIn(max = 460.dp)
            )

            Spacer(modifier = Modifier.height(12.dp))

            LaptopIllustration(
                modifier = Modifier
                    .widthIn(max = 260.dp)
                    .height(128.dp)
            )
        }
    }
}

@Composable
private fun PhoneEntryCard(
    uiState: AuthUiState,
    onOpenCountryPicker: () -> Unit,
    onPhoneChange: (String) -> Unit,
    onSendOtp: () -> Unit,
    onContinueWithGoogle: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalTelefamPalette.current
    val cardColors = if (palette.isDark) {
        listOf(Color(0xEB18181F), Color(0xEB111116))
    } else {
        listOf(Color(0xF5FFFFFF), Color(0xF5F8F8FC))
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(26.dp))
            .background(brush = Brush.verticalGradient(colors = cardColors))
            .border(1.dp, palette.cardBorder, RoundedCornerShape(26.dp))
            .padding(horizontal = 18.dp, vertical = 20.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            Phone3DBadge()
            Spacer(modifier = Modifier.width(12.dp))
            Column {
                Text(
                    text = stringResource(R.string.enter_phone_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = palette.textPrimary
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = stringResource(R.string.enter_phone_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary
                )
            }
        }

        Spacer(modifier = Modifier.height(18.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier
                    .height(52.dp)
                    .clip(CircleShape)
                    .background(palette.inputBackground)
                    .border(1.dp, palette.inputBorder, CircleShape)
                    .clickable(role = Role.Button, onClick = onOpenCountryPicker)
                    .padding(horizontal = 14.dp)
                    .testTag("country_selector_button"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(text = uiState.selectedCountry.flag, fontSize = 20.sp)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = uiState.selectedCountry.dialCode,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 15.sp
                    ),
                    color = palette.textPrimary
                )
                Spacer(modifier = Modifier.width(4.dp))
                Icon(
                    imageVector = LucideIcons.ChevronDown,
                    contentDescription = stringResource(R.string.cd_country_selector),
                    tint = palette.textSecondary,
                    modifier = Modifier.size(16.dp)
                )
            }

            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(52.dp)
                    .clip(CircleShape)
                    .background(palette.inputBackground)
                    .border(1.dp, palette.inputBorder, CircleShape)
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = LucideIcons.User,
                    contentDescription = null,
                    tint = palette.textSecondary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Box(modifier = Modifier.weight(1f)) {
                    if (uiState.phoneInput.isEmpty()) {
                        Text(
                            text = stringResource(R.string.phone_number_hint),
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.textSecondary
                        )
                    }
                    BasicTextField(
                        value = uiState.phoneInput,
                        onValueChange = onPhoneChange,
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(
                            color = palette.textPrimary,
                            fontSize = 15.sp
                        ),
                        cursorBrush = SolidColor(TelefamCrimsonBright),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Phone,
                            imeAction = ImeAction.Done
                        ),
                        keyboardActions = KeyboardActions(onDone = { onSendOtp() }),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("phone_number_input")
                    )
                }
            }
        }

        StatusAlerts(
            isNetworkUnreachable = uiState.isNetworkUnreachable,
            errorMessage = uiState.errorMessage
        )

        Spacer(modifier = Modifier.height(18.dp))

        GlossyRedButton(
            text = stringResource(R.string.send_otp),
            isLoading = uiState.isLoading,
            enabled = uiState.phoneInput.isNotBlank() && !uiState.isGoogleLoading,
            onClick = onSendOtp,
            modifier = Modifier.testTag("send_otp_button")
        ) {
            PaperPlaneIcon(
                color = TelefamWhite,
                shadowColor = Color(0xFFE0E0E8),
                modifier = Modifier.size(20.dp)
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        OrDivider()

        Spacer(modifier = Modifier.height(14.dp))

        val googleInteraction = remember { MutableInteractionSource() }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .clip(CircleShape)
                .background(palette.inputBackground)
                .border(1.4.dp, TelefamCrimson, CircleShape)
                .clickable(
                    enabled = !uiState.isLoading && !uiState.isGoogleLoading,
                    interactionSource = googleInteraction,
                    indication = ripple(color = TelefamCrimsonBright.copy(alpha = 0.25f)),
                    role = Role.Button,
                    onClick = onContinueWithGoogle
                )
                .testTag("google_sign_in_button"),
            contentAlignment = Alignment.Center
        ) {
            if (uiState.isGoogleLoading) {
                CircularProgressIndicator(
                    color = TelefamCrimsonBright,
                    strokeWidth = 2.5.dp,
                    modifier = Modifier.size(22.dp)
                )
            } else {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    GoogleGLogo()
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = stringResource(R.string.continue_with_google),
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = palette.textPrimary
                    )
                }
            }
        }
    }
}

@Composable
private fun OtpVerificationContent(
    uiState: AuthUiState,
    isWideTablet: Boolean,
    onOtpChange: (String) -> Unit,
    onVerifyOtp: () -> Unit,
    onResendOtp: () -> Unit,
    onChangePhone: () -> Unit
) {
    val scrollState = rememberScrollState()
    val focusRequester = remember { FocusRequester() }
    val palette = LocalTelefamPalette.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(horizontal = 24.dp, vertical = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(modifier = Modifier.height(if (isWideTablet) 28.dp else 10.dp))

        TelefamBrandHeader(logoSize = 74.dp)

        Spacer(modifier = Modifier.height(26.dp))

        Column(
            modifier = Modifier.widthIn(max = 460.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = stringResource(R.string.otp_sent_prefix),
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 15.sp),
                color = palette.textPrimary,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = uiState.formattedPhone,
                style = MaterialTheme.typography.headlineSmall.copy(
                    fontSize = 21.sp,
                    fontWeight = FontWeight.Bold
                ),
                color = TelefamCrimsonBright,
                textAlign = TextAlign.Center,
                modifier = Modifier.testTag("otp_target_phone_text")
            )

            Spacer(modifier = Modifier.height(26.dp))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { focusRequester.requestFocus() },
                contentAlignment = Alignment.Center
            ) {
                BasicTextField(
                    value = uiState.otpCode,
                    onValueChange = onOtpChange,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.NumberPassword,
                        imeAction = ImeAction.Done
                    ),
                    keyboardActions = KeyboardActions(onDone = { onVerifyOtp() }),
                    cursorBrush = SolidColor(Color.Transparent),
                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = Color.Transparent),
                    modifier = Modifier
                        .size(1.dp)
                        .alpha(0f)
                        .focusRequester(focusRequester)
                        .testTag("otp_hidden_input")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
                ) {
                    repeat(6) { index ->
                        val hasChar = index < uiState.otpCode.length
                        val isFocused = index == uiState.otpCode.length
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(58.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(palette.inputBackground)
                                .border(
                                    width = if (isFocused) 1.5.dp else 1.dp,
                                    color = if (isFocused) TelefamCrimsonBright else palette.inputBorder,
                                    shape = RoundedCornerShape(14.dp)
                                )
                                .clickable { focusRequester.requestFocus() }
                                .testTag("otp_box_$index"),
                            contentAlignment = Alignment.Center
                        ) {
                            if (hasChar) {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(palette.textPrimary)
                                )
                            } else if (isFocused) {
                                Box(
                                    modifier = Modifier
                                        .width(2.dp)
                                        .height(22.dp)
                                        .background(TelefamCrimsonBright)
                                )
                            }
                        }
                    }
                }
            }

            StatusAlerts(
                isNetworkUnreachable = uiState.isNetworkUnreachable,
                errorMessage = uiState.errorMessage
            )

            Spacer(modifier = Modifier.height(24.dp))

            GlossyRedButton(
                text = stringResource(R.string.verify_otp),
                isLoading = uiState.isLoading,
                enabled = uiState.otpCode.length == 6,
                onClick = onVerifyOtp,
                modifier = Modifier.testTag("verify_otp_button")
            ) {
                Icon(
                    imageVector = LucideIcons.Check,
                    contentDescription = stringResource(R.string.cd_verify_otp),
                    tint = TelefamWhite,
                    modifier = Modifier.size(20.dp)
                )
            }

            Spacer(modifier = Modifier.height(18.dp))

            if (uiState.remainingCooldownSeconds > 0L) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                    modifier = Modifier.testTag("otp_cooldown_timer")
                ) {
                    Text(
                        text = if (uiState.inHourlyCooldown) {
                            stringResource(R.string.cooldown_active)
                        } else {
                            stringResource(R.string.resend_code_in)
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.textPrimary
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = uiState.cooldownFormatted,
                        fontFamily = JetBrainsMonoFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = TelefamCrimsonBright
                    )
                }
            } else {
                Text(
                    text = stringResource(R.string.resend_code_action),
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = TelefamCrimsonBright,
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(role = Role.Button, onClick = onResendOtp)
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                        .testTag("resend_otp_button")
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            OrDivider()

            Spacer(modifier = Modifier.height(16.dp))

            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(role = Role.Button, onClick = onChangePhone)
                    .padding(horizontal = 14.dp, vertical = 10.dp)
                    .testTag("change_phone_button"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = LucideIcons.RefreshCw,
                    contentDescription = stringResource(R.string.cd_change_phone),
                    tint = TelefamCrimsonBright,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = stringResource(R.string.change_phone_number),
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = TelefamCrimsonBright
                )
            }

            Spacer(modifier = Modifier.height(34.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Shield3DBadge()
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = stringResource(R.string.security_footer),
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp, lineHeight = 18.sp),
                    color = palette.textPrimary
                )
            }
        }
    }
}

@Composable
private fun OrDivider() {
    val palette = LocalTelefamPalette.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        HorizontalDivider(
            modifier = Modifier.weight(1f),
            color = palette.divider,
            thickness = 1.dp
        )
        Text(
            text = stringResource(R.string.or_divider),
            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
            color = palette.textPrimary,
            modifier = Modifier.padding(horizontal = 14.dp)
        )
        HorizontalDivider(
            modifier = Modifier.weight(1f),
            color = palette.divider,
            thickness = 1.dp
        )
    }
}

@Composable
private fun LaptopIllustration(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier.clip(RoundedCornerShape(18.dp)),
        contentAlignment = Alignment.Center
    ) {
        Image(
            painter = painterResource(id = R.drawable.img_laptop_paperplane),
            contentDescription = stringResource(R.string.cd_laptop_illustration),
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize()
        )
    }
}

@Composable
private fun StatusAlerts(
    isNetworkUnreachable: Boolean,
    errorMessage: String?
) {
    val palette = LocalTelefamPalette.current
    AnimatedVisibility(
        visible = isNetworkUnreachable || !errorMessage.isNullOrBlank(),
        enter = fadeIn(),
        exit = fadeOut()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 12.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(TelefamCrimsonBright.copy(alpha = 0.14f))
                .border(1.dp, TelefamCrimsonBright.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                .padding(horizontal = 12.dp, vertical = 10.dp)
                .testTag(if (isNetworkUnreachable) "no_internet_banner" else "auth_error_banner"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (isNetworkUnreachable) {
                Icon(
                    imageVector = LucideIcons.WifiOff,
                    contentDescription = stringResource(R.string.no_internet_banner),
                    tint = TelefamCrimsonBright,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.no_internet_banner),
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                    color = palette.textPrimary
                )
            } else if (!errorMessage.isNullOrBlank()) {
                Text(
                    text = errorMessage,
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                    color = palette.textPrimary,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}
