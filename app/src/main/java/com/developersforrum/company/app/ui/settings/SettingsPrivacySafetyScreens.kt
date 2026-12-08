package com.developersforrum.company.app.ui.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.ImageLoader
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.developersforrum.company.app.R
import com.developersforrum.company.app.security.AccountSettingsPayload
import com.developersforrum.company.app.security.CachedSupportTicket
import com.developersforrum.company.app.ui.auth.AuthUiState
import com.developersforrum.company.app.ui.auth.SettingsRoute
import com.developersforrum.company.app.ui.icons.LucideIcons
import com.developersforrum.company.app.ui.theme.JetBrainsMonoFamily
import com.developersforrum.company.app.ui.theme.LocalTelefamPalette
import com.developersforrum.company.app.ui.theme.PlusJakartaFamily
import com.developersforrum.company.app.ui.theme.TelefamCrimson
import com.developersforrum.company.app.ui.theme.TelefamCrimsonBright
import com.developersforrum.company.app.ui.theme.TelefamCrimsonDeep
import com.developersforrum.company.app.ui.theme.TelefamFriendsGreen
import com.developersforrum.company.app.ui.theme.TelefamWhite

private data class ScopePickerTarget(
    val title: String,
    val currentValue: String,
    val includeFriends: Boolean,
    val applyValue: (AccountSettingsPayload, String) -> AccountSettingsPayload
)

@Composable
fun AccountPrivacySubscreen(
    uiState: AuthUiState,
    onUpdateSettings: (AccountSettingsPayload) -> Unit,
    onNavigateRoute: (SettingsRoute) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalTelefamPalette.current
    val session = uiState.session ?: return
    val settings = session.toSettingsPayload()

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        SettingsNetworkStatusBanner(
            isOffline = uiState.isNetworkUnreachable,
            pendingSyncCount = uiState.pendingSyncCount
        )

        SettingsCardGroup {
            SettingsSwitchRow(
                icon = LucideIcons.Lock,
                title = stringResource(R.string.privacy_private_account),
                subtitle = stringResource(R.string.privacy_private_account_sub),
                checked = settings.privateAccount,
                onCheckedChange = { checked ->
                    onUpdateSettings(settings.copy(privateAccount = checked))
                },
                testTag = "switch_private_account"
            )
            HorizontalDivider(color = palette.divider)
            SettingsMenuRow(
                icon = LucideIcons.Ban,
                title = stringResource(R.string.settings_blocked_accounts),
                subtitle = stringResource(R.string.settings_blocked_accounts_sub),
                trailingText = if (uiState.blockedUsers.isNotEmpty()) uiState.blockedUsers.size.toString() else null,
                onClick = { onNavigateRoute(SettingsRoute.BLOCKED_ACCOUNTS) },
                testTag = "account_privacy_blocked_row"
            )
            HorizontalDivider(color = palette.divider)
            SettingsMenuRow(
                icon = LucideIcons.ShieldCheck,
                title = stringResource(R.string.settings_privacy_safety),
                subtitle = stringResource(R.string.settings_privacy_safety_sub),
                onClick = { onNavigateRoute(SettingsRoute.PRIVACY_SECURITY) },
                testTag = "account_privacy_security_row"
            )
        }
    }
}

@Composable
fun NotificationsSubscreen(
    uiState: AuthUiState,
    onUpdateSettings: (AccountSettingsPayload) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalTelefamPalette.current
    val session = uiState.session ?: return
    val settings = session.toSettingsPayload()

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        SettingsNetworkStatusBanner(
            isOffline = uiState.isNetworkUnreachable,
            pendingSyncCount = uiState.pendingSyncCount
        )

        SettingsCardGroup {
            SettingsSwitchRow(
                icon = LucideIcons.Bell,
                title = stringResource(R.string.notif_push),
                checked = settings.notifPush,
                onCheckedChange = { onUpdateSettings(settings.copy(notifPush = it)) },
                testTag = "switch_notif_push"
            )
            HorizontalDivider(color = palette.divider)
            SettingsSwitchRow(
                icon = LucideIcons.Send,
                title = stringResource(R.string.notif_email),
                checked = settings.notifEmail,
                onCheckedChange = { onUpdateSettings(settings.copy(notifEmail = it)) },
                testTag = "switch_notif_email"
            )
            HorizontalDivider(color = palette.divider)
            SettingsSwitchRow(
                icon = LucideIcons.Phone,
                title = stringResource(R.string.notif_sms),
                checked = settings.notifSms,
                onCheckedChange = { onUpdateSettings(settings.copy(notifSms = it)) },
                testTag = "switch_notif_sms"
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ContentPreferencesSubscreen(
    uiState: AuthUiState,
    onUpdateSettings: (AccountSettingsPayload) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalTelefamPalette.current
    val session = uiState.session ?: return
    val settings = session.toSettingsPayload()

    var showLangSheet by remember { mutableStateOf(false) }
    var showQualitySheet by remember { mutableStateOf(false) }

    val languages = remember {
        listOf(
            "en" to "English",
            "sw" to "Kiswahili",
            "fr" to "Français",
            "es" to "Español",
            "ar" to "العربية",
            "de" to "Deutsch",
            "pt" to "Português",
            "hi" to "हिन्दी"
        )
    }
    val qualities = listOf(
        "auto" to stringResource(R.string.video_auto),
        "high" to stringResource(R.string.video_high),
        "data_saver" to stringResource(R.string.video_data_saver)
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        SettingsNetworkStatusBanner(
            isOffline = uiState.isNetworkUnreachable,
            pendingSyncCount = uiState.pendingSyncCount
        )

        SettingsCardGroup {
            SettingsSwitchRow(
                icon = LucideIcons.Heart,
                title = stringResource(R.string.pref_suggested),
                checked = settings.prefSuggestedContent,
                onCheckedChange = { onUpdateSettings(settings.copy(prefSuggestedContent = it)) },
                testTag = "switch_pref_suggested"
            )
            HorizontalDivider(color = palette.divider)
            SettingsMenuRow(
                icon = LucideIcons.Globe,
                title = stringResource(R.string.pref_language),
                trailingText = languages.firstOrNull { it.first == settings.prefLanguage }?.second ?: "English",
                onClick = { showLangSheet = true },
                testTag = "pref_language_row"
            )
            HorizontalDivider(color = palette.divider)
            SettingsMenuRow(
                icon = LucideIcons.Clapperboard,
                title = stringResource(R.string.pref_video_quality),
                trailingText = qualities.firstOrNull { it.first == settings.prefVideoQuality }?.second
                    ?: stringResource(R.string.video_auto),
                onClick = { showQualitySheet = true },
                testTag = "pref_video_quality_row"
            )
        }
    }

    if (showLangSheet) {
        ModalBottomSheet(
            onDismissRequest = { showLangSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = palette.cardBackground,
            contentColor = palette.textPrimary
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 10.dp)
                    .padding(bottom = 24.dp)
            ) {
                Text(
                    text = stringResource(R.string.pref_language),
                    fontFamily = PlusJakartaFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                    color = palette.textPrimary
                )
                Spacer(modifier = Modifier.height(12.dp))
                SettingsCardGroup {
                    languages.forEachIndexed { idx, (code, label) ->
                        val selected = settings.prefLanguage == code
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(role = Role.RadioButton) {
                                    onUpdateSettings(settings.copy(prefLanguage = code))
                                    showLangSheet = false
                                }
                                .padding(horizontal = 16.dp, vertical = 13.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = label,
                                fontSize = 15.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) TelefamCrimsonBright else palette.textPrimary
                            )
                            if (selected) {
                                Icon(
                                    imageVector = LucideIcons.Check,
                                    contentDescription = label,
                                    tint = TelefamCrimsonBright,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        if (idx < languages.lastIndex) HorizontalDivider(color = palette.divider)
                    }
                }
            }
        }
    }

    if (showQualitySheet) {
        ModalBottomSheet(
            onDismissRequest = { showQualitySheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = palette.cardBackground,
            contentColor = palette.textPrimary
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 10.dp)
                    .padding(bottom = 24.dp)
            ) {
                Text(
                    text = stringResource(R.string.pref_video_quality),
                    fontFamily = PlusJakartaFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                    color = palette.textPrimary
                )
                Spacer(modifier = Modifier.height(12.dp))
                SettingsCardGroup {
                    qualities.forEachIndexed { idx, (code, label) ->
                        val selected = settings.prefVideoQuality == code
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(role = Role.RadioButton) {
                                    onUpdateSettings(settings.copy(prefVideoQuality = code))
                                    showQualitySheet = false
                                }
                                .padding(horizontal = 16.dp, vertical = 13.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = label,
                                fontSize = 15.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) TelefamCrimsonBright else palette.textPrimary
                            )
                            if (selected) {
                                Icon(
                                    imageVector = LucideIcons.Check,
                                    contentDescription = label,
                                    tint = TelefamCrimsonBright,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        if (idx < qualities.lastIndex) HorizontalDivider(color = palette.divider)
                    }
                }
            }
        }
    }
}

@Composable
fun PrivacySecuritySubscreen(
    uiState: AuthUiState,
    onUpdateSettings: (AccountSettingsPayload) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalTelefamPalette.current
    val session = uiState.session ?: return
    val settings = session.toSettingsPayload()

    var pickerTarget by remember { mutableStateOf<ScopePickerTarget?>(null) }

    val titleViewProfile = stringResource(R.string.privacy_view_profile)
    val titleMsgReq = stringResource(R.string.privacy_message_request)
    val titleCopyMsg = stringResource(R.string.privacy_copy_messages)
    val titleDownloadMedia = stringResource(R.string.privacy_download_media)
    val titleForwardMsg = stringResource(R.string.privacy_forward_messages)
    val titleScreenshot = stringResource(R.string.privacy_screenshot_chats)
    val titleFollowers = stringResource(R.string.privacy_follower_list)
    val titleFollowing = stringResource(R.string.privacy_following_list)
    val titleSubscribers = stringResource(R.string.privacy_subscribers_list)
    val titleLastSeen = stringResource(R.string.privacy_last_seen)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        SettingsNetworkStatusBanner(
            isOffline = uiState.isNetworkUnreachable,
            pendingSyncCount = uiState.pendingSyncCount
        )

        SettingsSectionTitle(title = stringResource(R.string.privacy_section_interactions))
        SettingsCardGroup {
            SettingsScopeRow(
                icon = LucideIcons.User,
                title = titleViewProfile,
                scopeValue = settings.privacyViewProfile,
                onClick = {
                    pickerTarget = ScopePickerTarget(titleViewProfile, settings.privacyViewProfile, true) { s, v ->
                        s.copy(privacyViewProfile = v)
                    }
                },
                testTag = "scope_view_profile"
            )
            HorizontalDivider(color = palette.divider)
            SettingsScopeRow(
                icon = LucideIcons.MessageCircle,
                title = titleMsgReq,
                scopeValue = settings.privacyMessageRequest,
                onClick = {
                    pickerTarget = ScopePickerTarget(titleMsgReq, settings.privacyMessageRequest, true) { s, v ->
                        s.copy(privacyMessageRequest = v)
                    }
                },
                testTag = "scope_message_request"
            )
            HorizontalDivider(color = palette.divider)
            SettingsScopeRow(
                icon = LucideIcons.Copy,
                title = titleCopyMsg,
                scopeValue = settings.privacyCopyMessages,
                onClick = {
                    pickerTarget = ScopePickerTarget(titleCopyMsg, settings.privacyCopyMessages, true) { s, v ->
                        s.copy(privacyCopyMessages = v)
                    }
                },
                testTag = "scope_copy_messages"
            )
            HorizontalDivider(color = palette.divider)
            SettingsScopeRow(
                icon = LucideIcons.Download,
                title = titleDownloadMedia,
                scopeValue = settings.privacyDownloadMedia,
                onClick = {
                    pickerTarget = ScopePickerTarget(titleDownloadMedia, settings.privacyDownloadMedia, true) { s, v ->
                        s.copy(privacyDownloadMedia = v)
                    }
                },
                testTag = "scope_download_media"
            )
            HorizontalDivider(color = palette.divider)
            SettingsScopeRow(
                icon = LucideIcons.Repeat2,
                title = titleForwardMsg,
                scopeValue = settings.privacyForwardMessages,
                onClick = {
                    pickerTarget = ScopePickerTarget(titleForwardMsg, settings.privacyForwardMessages, true) { s, v ->
                        s.copy(privacyForwardMessages = v)
                    }
                },
                testTag = "scope_forward_messages"
            )
            HorizontalDivider(color = palette.divider)
            SettingsScopeRow(
                icon = LucideIcons.Camera,
                title = titleScreenshot,
                scopeValue = settings.privacyScreenshotChats,
                onClick = {
                    pickerTarget = ScopePickerTarget(titleScreenshot, settings.privacyScreenshotChats, false) { s, v ->
                        s.copy(privacyScreenshotChats = v)
                    }
                },
                testTag = "scope_screenshot_chats"
            )
        }

        Spacer(modifier = Modifier.height(18.dp))

        SettingsSectionTitle(title = stringResource(R.string.privacy_section_lists))
        SettingsCardGroup {
            SettingsScopeRow(
                icon = LucideIcons.Users,
                title = titleFollowers,
                scopeValue = settings.privacyFollowersScope,
                onClick = {
                    pickerTarget = ScopePickerTarget(titleFollowers, settings.privacyFollowersScope, true) { s, v ->
                        s.copy(privacyFollowersScope = v)
                    }
                },
                testTag = "scope_followers_list"
            )
            HorizontalDivider(color = palette.divider)
            SettingsScopeRow(
                icon = LucideIcons.UserCheck,
                title = titleFollowing,
                scopeValue = settings.privacyFollowingScope,
                onClick = {
                    pickerTarget = ScopePickerTarget(titleFollowing, settings.privacyFollowingScope, true) { s, v ->
                        s.copy(privacyFollowingScope = v)
                    }
                },
                testTag = "scope_following_list"
            )
            HorizontalDivider(color = palette.divider)
            SettingsScopeRow(
                icon = LucideIcons.Crown,
                title = titleSubscribers,
                scopeValue = settings.privacySubscribersScope,
                onClick = {
                    pickerTarget = ScopePickerTarget(titleSubscribers, settings.privacySubscribersScope, true) { s, v ->
                        s.copy(privacySubscribersScope = v)
                    }
                },
                testTag = "scope_subscribers_list"
            )
            HorizontalDivider(color = palette.divider)
            SettingsScopeRow(
                icon = LucideIcons.Info,
                title = titleLastSeen,
                scopeValue = settings.privacyLastSeen,
                onClick = {
                    pickerTarget = ScopePickerTarget(titleLastSeen, settings.privacyLastSeen, true) { s, v ->
                        s.copy(privacyLastSeen = v)
                    }
                },
                testTag = "scope_last_seen"
            )
        }

        Spacer(modifier = Modifier.height(18.dp))

        SettingsSectionTitle(title = stringResource(R.string.privacy_section_presence))
        SettingsCardGroup {
            SettingsSwitchRow(
                icon = LucideIcons.ShieldCheck,
                title = stringResource(R.string.privacy_online_indicators),
                checked = settings.privacyOnlineIndicator,
                onCheckedChange = { onUpdateSettings(settings.copy(privacyOnlineIndicator = it)) },
                testTag = "switch_online_indicator"
            )
            HorizontalDivider(color = palette.divider)
            SettingsSwitchRow(
                icon = LucideIcons.Pencil,
                title = stringResource(R.string.privacy_typing_indicators),
                checked = settings.privacyTypingIndicator,
                onCheckedChange = { onUpdateSettings(settings.copy(privacyTypingIndicator = it)) },
                testTag = "switch_typing_indicator"
            )
            HorizontalDivider(color = palette.divider)
            SettingsSwitchRow(
                icon = LucideIcons.CheckCircle2,
                title = stringResource(R.string.privacy_read_receipts),
                checked = settings.privacyReadReceipts,
                onCheckedChange = { onUpdateSettings(settings.copy(privacyReadReceipts = it)) },
                testTag = "switch_read_receipts"
            )
            HorizontalDivider(color = palette.divider)
            SettingsSwitchRow(
                icon = LucideIcons.Check,
                title = stringResource(R.string.privacy_delivery_status),
                checked = settings.privacyDeliveryStatus,
                onCheckedChange = { onUpdateSettings(settings.copy(privacyDeliveryStatus = it)) },
                testTag = "switch_delivery_status"
            )
        }
    }

    pickerTarget?.let { target ->
        SettingsScopePickerSheet(
            title = target.title,
            selectedScope = target.currentValue,
            includeFriends = target.includeFriends,
            onSelect = { chosen ->
                onUpdateSettings(target.applyValue(settings, chosen))
            },
            onDismiss = { pickerTarget = null }
        )
    }
}

@Composable
fun BlockedAccountsSubscreen(
    uiState: AuthUiState,
    coilLoader: ImageLoader,
    onUnblockUser: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalTelefamPalette.current
    val context = LocalContext.current

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        SettingsNetworkStatusBanner(
            isOffline = uiState.isNetworkUnreachable,
            pendingSyncCount = uiState.pendingSyncCount
        )

        if (uiState.isBlockedUsersLoading && uiState.blockedUsers.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 40.dp),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = TelefamCrimson)
            }
        } else if (uiState.blockedUsers.isEmpty()) {
            SettingsCardGroup {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 36.dp, horizontal = 16.dp)
                        .testTag("settings_blocked_empty"),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = LucideIcons.Ban,
                        contentDescription = null,
                        tint = palette.textSecondary,
                        modifier = Modifier.size(30.dp)
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = stringResource(R.string.blocked_users_empty),
                        fontSize = 14.sp,
                        color = palette.textSecondary
                    )
                }
            }
        } else {
            SettingsCardGroup {
                uiState.blockedUsers.forEachIndexed { idx, blocked ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp)
                            .testTag("blocked_row_${blocked.userId}"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(CircleShape)
                                .background(
                                    Brush.linearGradient(listOf(TelefamCrimsonBright, TelefamCrimsonDeep))
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = blocked.displayName.firstOrNull()?.uppercase() ?: "T",
                                color = TelefamWhite,
                                fontWeight = FontWeight.Bold
                            )
                            if (blocked.avatarUrl.isNotBlank()) {
                                AsyncImage(
                                    model = ImageRequest.Builder(context)
                                        .data(blocked.avatarUrl)
                                        .crossfade(true)
                                        .build(),
                                    imageLoader = coilLoader,
                                    contentDescription = blocked.displayName,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = blocked.displayName,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 14.5.sp,
                                color = palette.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "@${blocked.username}",
                                fontSize = 12.5.sp,
                                color = palette.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        OutlinedButton(
                            onClick = { onUnblockUser(blocked.userId) },
                            shape = RoundedCornerShape(50),
                            border = BorderStroke(1.dp, palette.inputBorder),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                            modifier = Modifier
                                .height(36.dp)
                                .testTag("settings_unblock_${blocked.userId}")
                        ) {
                            Text(
                                text = stringResource(R.string.unblock_action),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = TelefamCrimson
                            )
                        }
                    }
                    if (idx < uiState.blockedUsers.lastIndex) {
                        HorizontalDivider(color = palette.divider)
                    }
                }
            }
        }
    }
}

@Composable
fun ReportProblemSubscreen(
    uiState: AuthUiState,
    onSubmitTicket: (kind: String, category: String, subject: String, details: String) -> Unit,
    onResetSubmitted: () -> Unit,
    modifier: Modifier = Modifier
) {
    TicketComposerView(
        kind = "problem",
        uiState = uiState,
        onSubmitTicket = onSubmitTicket,
        onResetSubmitted = onResetSubmitted,
        modifier = modifier
    )
}

@Composable
fun TicketComposerView(
    kind: String,
    uiState: AuthUiState,
    onSubmitTicket: (kind: String, category: String, subject: String, details: String) -> Unit,
    onResetSubmitted: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalTelefamPalette.current
    val categories = listOf(
        "bug" to stringResource(R.string.ticket_category_bug),
        "account" to stringResource(R.string.ticket_category_account),
        "privacy" to stringResource(R.string.ticket_category_privacy),
        "safety" to stringResource(R.string.ticket_category_safety),
        "performance" to stringResource(R.string.ticket_category_performance),
        "feedback" to stringResource(R.string.ticket_category_feedback),
        "other" to stringResource(R.string.ticket_category_other)
    )
    var selectedCategory by remember(kind) { mutableStateOf(if (kind == "problem") "bug" else "account") }
    var subject by remember(kind) { mutableStateOf("") }
    var details by remember(kind) { mutableStateOf("") }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        SettingsNetworkStatusBanner(
            isOffline = uiState.isNetworkUnreachable,
            pendingSyncCount = uiState.pendingSyncCount
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            categories.forEach { (code, label) ->
                val selected = selectedCategory == code
                Box(
                    modifier = Modifier
                        .height(36.dp)
                        .clip(RoundedCornerShape(50))
                        .background(if (selected) TelefamCrimson else palette.cardBackground)
                        .border(
                            1.dp,
                            if (selected) TelefamCrimson else palette.inputBorder,
                            RoundedCornerShape(50)
                        )
                        .clickable(role = Role.RadioButton) {
                            selectedCategory = code
                            onResetSubmitted()
                        }
                        .padding(horizontal = 14.dp)
                        .testTag("ticket_cat_$code"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        fontSize = 13.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        color = if (selected) TelefamWhite else palette.textPrimary
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(palette.inputBackground)
                .border(1.dp, palette.inputBorder, RoundedCornerShape(12.dp))
                .padding(horizontal = 14.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            if (subject.isEmpty()) {
                Text(
                    text = stringResource(R.string.ticket_subject_hint),
                    fontSize = 14.sp,
                    color = palette.textSecondary
                )
            }
            BasicTextField(
                value = subject,
                onValueChange = {
                    subject = it.take(100)
                    onResetSubmitted()
                },
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium.copy(color = palette.textPrimary),
                cursorBrush = SolidColor(TelefamCrimsonBright),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("ticket_subject_input")
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(120.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(palette.inputBackground)
                .border(1.dp, palette.inputBorder, RoundedCornerShape(12.dp))
                .padding(14.dp)
        ) {
            if (details.isEmpty()) {
                Text(
                    text = stringResource(R.string.ticket_details_hint),
                    fontSize = 14.sp,
                    color = palette.textSecondary
                )
            }
            BasicTextField(
                value = details,
                onValueChange = {
                    details = it.take(1000)
                    onResetSubmitted()
                },
                textStyle = MaterialTheme.typography.bodyMedium.copy(color = palette.textPrimary),
                cursorBrush = SolidColor(TelefamCrimsonBright),
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("ticket_details_input")
            )
        }

        if (!uiState.ticketErrorMessage.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = uiState.ticketErrorMessage,
                color = TelefamCrimsonBright,
                fontSize = 13.sp
            )
        }

        if (uiState.ticketSubmitted) {
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = LucideIcons.CheckCircle2,
                    contentDescription = null,
                    tint = TelefamFriendsGreen,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = stringResource(R.string.report_submitted_title),
                    color = TelefamFriendsGreen,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        Button(
            onClick = {
                onSubmitTicket(kind, selectedCategory, subject, details)
                if (subject.trim().length >= 3 && details.trim().length >= 10) {
                    subject = ""
                    details = ""
                }
            },
            enabled = subject.trim().length >= 3 && details.trim().length >= 10 && !uiState.isSubmittingTicket,
            shape = RoundedCornerShape(50),
            colors = ButtonDefaults.buttonColors(
                containerColor = TelefamCrimson,
                contentColor = TelefamWhite
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("ticket_submit_button")
        ) {
            if (uiState.isSubmittingTicket) {
                CircularProgressIndicator(
                    color = TelefamWhite,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(18.dp)
                )
            } else {
                Text(
                    text = stringResource(R.string.ticket_submit),
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        val matchingTickets = uiState.supportTickets.filter { it.kind == kind || uiState.supportTickets.size <= 5 }
        if (matchingTickets.isNotEmpty()) {
            Spacer(modifier = Modifier.height(22.dp))
            SettingsSectionTitle(title = stringResource(R.string.ticket_history_title))
            SettingsCardGroup {
                matchingTickets.forEachIndexed { idx, ticket ->
                    TicketHistoryRow(ticket = ticket)
                    if (idx < matchingTickets.lastIndex) {
                        HorizontalDivider(color = palette.divider)
                    }
                }
            }
        }
    }
}

@Composable
private fun TicketHistoryRow(ticket: CachedSupportTicket) {
    val palette = LocalTelefamPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = ticket.subject,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = palette.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = ticket.category.replaceFirstChar { it.uppercase() },
                fontSize = 12.sp,
                color = palette.textSecondary
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(
                    if (ticket.pendingUpload) TelefamCrimsonBright.copy(alpha = 0.14f)
                    else TelefamFriendsGreen.copy(alpha = 0.14f)
                )
                .padding(horizontal = 10.dp, vertical = 4.dp)
        ) {
            Text(
                text = if (ticket.pendingUpload) {
                    stringResource(R.string.ticket_status_queued)
                } else {
                    stringResource(R.string.ticket_status_open)
                },
                fontFamily = JetBrainsMonoFamily,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (ticket.pendingUpload) TelefamCrimsonBright else TelefamFriendsGreen
            )
        }
    }
}

@Composable
fun SafetyCenterSubscreen(
    uiState: AuthUiState,
    onNavigateRoute: (SettingsRoute) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalTelefamPalette.current

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        SettingsNetworkStatusBanner(
            isOffline = uiState.isNetworkUnreachable,
            pendingSyncCount = uiState.pendingSyncCount
        )

        SettingsSectionTitle(title = stringResource(R.string.safety_checkup_title))
        SettingsCardGroup {
            SettingsMenuRow(
                icon = LucideIcons.Lock,
                title = stringResource(R.string.settings_account_privacy),
                subtitle = stringResource(R.string.privacy_private_account_sub),
                onClick = { onNavigateRoute(SettingsRoute.ACCOUNT_PRIVACY) },
                testTag = "safety_account_privacy"
            )
            HorizontalDivider(color = palette.divider)
            SettingsMenuRow(
                icon = LucideIcons.ShieldCheck,
                title = stringResource(R.string.settings_privacy_safety),
                subtitle = stringResource(R.string.settings_privacy_safety_sub),
                onClick = { onNavigateRoute(SettingsRoute.PRIVACY_SECURITY) },
                testTag = "safety_privacy_security"
            )
            HorizontalDivider(color = palette.divider)
            SettingsMenuRow(
                icon = LucideIcons.Ban,
                title = stringResource(R.string.settings_blocked_accounts),
                subtitle = stringResource(R.string.settings_blocked_accounts_sub),
                onClick = { onNavigateRoute(SettingsRoute.BLOCKED_ACCOUNTS) },
                testTag = "safety_blocked_accounts"
            )
            HorizontalDivider(color = palette.divider)
            SettingsMenuRow(
                icon = LucideIcons.Flag,
                title = stringResource(R.string.settings_report_problem),
                subtitle = stringResource(R.string.settings_report_problem_sub),
                onClick = { onNavigateRoute(SettingsRoute.REPORT_PROBLEM) },
                testTag = "safety_report_problem"
            )
        }
    }
}
