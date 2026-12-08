package com.developersforrum.company.app.ui.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.ImageLoader
import com.developersforrum.company.app.R
import com.developersforrum.company.app.security.AccountSettingsPayload
import com.developersforrum.company.app.ui.auth.AuthUiState
import com.developersforrum.company.app.ui.auth.SettingsRoute
import com.developersforrum.company.app.ui.icons.LucideIcons
import com.developersforrum.company.app.ui.theme.LocalTelefamPalette
import com.developersforrum.company.app.ui.theme.TelefamCrimson
import com.developersforrum.company.app.ui.theme.TelefamWhite
import okhttp3.OkHttpClient

private data class SettingsMenuEntry(
    val route: SettingsRoute,
    val sectionKey: String,
    val icon: ImageVector,
    val title: String,
    val subtitle: String,
    val keywords: String,
    val testTag: String
)

@Composable
fun SettingsScreen(
    uiState: AuthUiState,
    authenticatedClient: OkHttpClient,
    onBack: () -> Unit,
    onNavigateRoute: (SettingsRoute) -> Unit,
    onSearchQueryChange: (String) -> Unit,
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
    onUnblockUser: (String) -> Unit,
    onSubmitTicket: (kind: String, category: String, subject: String, details: String) -> Unit,
    onResetTicketSubmitted: () -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalTelefamPalette.current
    val context = LocalContext.current
    val activeRoute = uiState.settingsRoute ?: SettingsRoute.MAIN

    BackHandler(onBack = onBack)

    val coilLoader = remember(authenticatedClient) {
        ImageLoader.Builder(context)
            .okHttpClient(authenticatedClient)
            .crossfade(true)
            .build()
    }

    val topBarTitle = when (activeRoute) {
        SettingsRoute.MAIN -> stringResource(R.string.settings_title)
        SettingsRoute.ADD_ACCOUNT -> stringResource(R.string.settings_add_account)
        SettingsRoute.DELETE_ACCOUNT -> stringResource(R.string.settings_delete_account)
        SettingsRoute.ACCOUNT_PRIVACY -> stringResource(R.string.settings_account_privacy)
        SettingsRoute.SHARE_PROFILE -> stringResource(R.string.settings_share_profile)
        SettingsRoute.NOTIFICATIONS -> stringResource(R.string.settings_notifications)
        SettingsRoute.CONTENT_PREFERENCES -> stringResource(R.string.settings_content_prefs)
        SettingsRoute.PRIVACY_SECURITY -> stringResource(R.string.settings_privacy_safety)
        SettingsRoute.BLOCKED_ACCOUNTS -> stringResource(R.string.settings_blocked_accounts)
        SettingsRoute.REPORT_PROBLEM -> stringResource(R.string.settings_report_problem)
        SettingsRoute.SAFETY_CENTER -> stringResource(R.string.settings_safety_center)
        SettingsRoute.HELP_SUPPORT -> stringResource(R.string.settings_help_support)
        SettingsRoute.TERMS_POLICIES -> stringResource(R.string.settings_terms_policies)
        SettingsRoute.ABOUT -> stringResource(R.string.settings_about)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(palette.background)
            .navigationBarsPadding()
    ) {
        SettingsTopBar(
            title = topBarTitle,
            onBack = onBack
        )

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .weight(1f),
            contentAlignment = Alignment.TopCenter
        ) {
            val contentWidthModifier = Modifier.widthIn(max = 600.dp)

            when (activeRoute) {
                SettingsRoute.MAIN -> SettingsMainContent(
                    uiState = uiState,
                    onSearchQueryChange = onSearchQueryChange,
                    onNavigateRoute = onNavigateRoute,
                    onSignOut = onSignOut,
                    modifier = contentWidthModifier
                )
                SettingsRoute.ADD_ACCOUNT -> AddAccountSubscreen(
                    uiState = uiState,
                    coilLoader = coilLoader,
                    onSwitchAccount = onSwitchAccount,
                    onRemoveAccount = onRemoveAccount,
                    onStartAddAccount = onStartAddAccount,
                    modifier = contentWidthModifier
                )
                SettingsRoute.DELETE_ACCOUNT -> DeleteAccountSubscreen(
                    uiState = uiState,
                    onSelectReason = onSelectDeleteReason,
                    onUpdateCustomNote = onUpdateDeleteCustomNote,
                    onProceedExport = onProceedDeleteExport,
                    onExportData = onExportUserData,
                    onProceedVerify = onProceedDeleteVerify,
                    onSendDeleteOtp = onSendDeleteOtp,
                    onConfirmDeletePhone = onConfirmDeletePhone,
                    onConfirmDeleteGoogle = onConfirmDeleteGoogle,
                    onCompleteDeletion = onCompleteAccountDeletion,
                    modifier = contentWidthModifier
                )
                SettingsRoute.ACCOUNT_PRIVACY -> AccountPrivacySubscreen(
                    uiState = uiState,
                    onUpdateSettings = onUpdateAllSettings,
                    onNavigateRoute = onNavigateRoute,
                    modifier = contentWidthModifier
                )
                SettingsRoute.SHARE_PROFILE -> ShareProfileSubscreen(
                    uiState = uiState,
                    coilLoader = coilLoader,
                    onSelectQrColor = onSelectQrColor,
                    onResetQrColor = onResetQrColor,
                    modifier = contentWidthModifier
                )
                SettingsRoute.NOTIFICATIONS -> NotificationsSubscreen(
                    uiState = uiState,
                    onUpdateSettings = onUpdateAllSettings,
                    modifier = contentWidthModifier
                )
                SettingsRoute.CONTENT_PREFERENCES -> ContentPreferencesSubscreen(
                    uiState = uiState,
                    onUpdateSettings = onUpdateAllSettings,
                    modifier = contentWidthModifier
                )
                SettingsRoute.PRIVACY_SECURITY -> PrivacySecuritySubscreen(
                    uiState = uiState,
                    onUpdateSettings = onUpdateAllSettings,
                    modifier = contentWidthModifier
                )
                SettingsRoute.BLOCKED_ACCOUNTS -> BlockedAccountsSubscreen(
                    uiState = uiState,
                    coilLoader = coilLoader,
                    onUnblockUser = onUnblockUser,
                    modifier = contentWidthModifier
                )
                SettingsRoute.REPORT_PROBLEM -> ReportProblemSubscreen(
                    uiState = uiState,
                    onSubmitTicket = onSubmitTicket,
                    onResetSubmitted = onResetTicketSubmitted,
                    modifier = contentWidthModifier
                )
                SettingsRoute.SAFETY_CENTER -> SafetyCenterSubscreen(
                    uiState = uiState,
                    onNavigateRoute = onNavigateRoute,
                    modifier = contentWidthModifier
                )
                SettingsRoute.HELP_SUPPORT -> HelpSupportSubscreen(
                    uiState = uiState,
                    onSubmitTicket = onSubmitTicket,
                    onResetSubmitted = onResetTicketSubmitted,
                    modifier = contentWidthModifier
                )
                SettingsRoute.TERMS_POLICIES -> TermsPoliciesSubscreen(
                    modifier = contentWidthModifier
                )
                SettingsRoute.ABOUT -> AboutSubscreen(
                    modifier = contentWidthModifier
                )
            }
        }
    }
}

@Composable
private fun SettingsMainContent(
    uiState: AuthUiState,
    onSearchQueryChange: (String) -> Unit,
    onNavigateRoute: (SettingsRoute) -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalTelefamPalette.current

    val secAccount = stringResource(R.string.settings_section_account)
    val secContent = stringResource(R.string.settings_section_content)
    val secPrivacySafety = stringResource(R.string.settings_section_privacy_safety)
    val secSupportAbout = stringResource(R.string.settings_section_support_about)

    val entries = listOf(
        SettingsMenuEntry(
            route = SettingsRoute.ADD_ACCOUNT,
            sectionKey = secAccount,
            icon = LucideIcons.Plus,
            title = stringResource(R.string.settings_add_account),
            subtitle = stringResource(R.string.settings_add_account_sub),
            keywords = "switch multiple accounts add remove saved",
            testTag = "settings_row_add_account"
        ),
        SettingsMenuEntry(
            route = SettingsRoute.DELETE_ACCOUNT,
            sectionKey = secAccount,
            icon = LucideIcons.Trash2,
            title = stringResource(R.string.settings_delete_account),
            subtitle = stringResource(R.string.settings_delete_account_sub),
            keywords = "delete remove download data export 30 days",
            testTag = "settings_row_delete_account"
        ),
        SettingsMenuEntry(
            route = SettingsRoute.ACCOUNT_PRIVACY,
            sectionKey = secAccount,
            icon = LucideIcons.ShieldCheck,
            title = stringResource(R.string.settings_account_privacy),
            subtitle = stringResource(R.string.settings_account_privacy_sub),
            keywords = "private account blocked activity",
            testTag = "settings_row_account_privacy"
        ),
        SettingsMenuEntry(
            route = SettingsRoute.SHARE_PROFILE,
            sectionKey = secAccount,
            icon = LucideIcons.Share2,
            title = stringResource(R.string.settings_share_profile),
            subtitle = stringResource(R.string.settings_share_profile_sub),
            keywords = "qr code color link copy download",
            testTag = "settings_row_share_profile"
        ),
        SettingsMenuEntry(
            route = SettingsRoute.NOTIFICATIONS,
            sectionKey = secContent,
            icon = LucideIcons.Bell,
            title = stringResource(R.string.settings_notifications),
            subtitle = stringResource(R.string.settings_notifications_sub),
            keywords = "push email sms alerts",
            testTag = "settings_row_notifications"
        ),
        SettingsMenuEntry(
            route = SettingsRoute.CONTENT_PREFERENCES,
            sectionKey = secContent,
            icon = LucideIcons.Heart,
            title = stringResource(R.string.settings_content_prefs),
            subtitle = stringResource(R.string.settings_content_prefs_sub),
            keywords = "suggested language video quality data saver",
            testTag = "settings_row_content_prefs"
        ),
        SettingsMenuEntry(
            route = SettingsRoute.PRIVACY_SECURITY,
            sectionKey = secPrivacySafety,
            icon = LucideIcons.Lock,
            title = stringResource(R.string.settings_privacy_safety),
            subtitle = stringResource(R.string.settings_privacy_safety_sub),
            keywords = "view profile message request copy download forward screenshot followers subscribers online typing last seen read receipt delivery",
            testTag = "settings_row_privacy_security"
        ),
        SettingsMenuEntry(
            route = SettingsRoute.BLOCKED_ACCOUNTS,
            sectionKey = secPrivacySafety,
            icon = LucideIcons.Ban,
            title = stringResource(R.string.settings_blocked_accounts),
            subtitle = stringResource(R.string.settings_blocked_accounts_sub),
            keywords = "block unblock users",
            testTag = "settings_row_blocked_accounts"
        ),
        SettingsMenuEntry(
            route = SettingsRoute.REPORT_PROBLEM,
            sectionKey = secPrivacySafety,
            icon = LucideIcons.Flag,
            title = stringResource(R.string.settings_report_problem),
            subtitle = stringResource(R.string.settings_report_problem_sub),
            keywords = "bug feedback abuse issue",
            testTag = "settings_row_report_problem"
        ),
        SettingsMenuEntry(
            route = SettingsRoute.SAFETY_CENTER,
            sectionKey = secPrivacySafety,
            icon = LucideIcons.Shield,
            title = stringResource(R.string.settings_safety_center),
            subtitle = stringResource(R.string.settings_safety_center_sub),
            keywords = "safety checkup security tools",
            testTag = "settings_row_safety_center"
        ),
        SettingsMenuEntry(
            route = SettingsRoute.HELP_SUPPORT,
            sectionKey = secSupportAbout,
            icon = LucideIcons.CircleHelp,
            title = stringResource(R.string.settings_help_support),
            subtitle = stringResource(R.string.settings_help_support_sub),
            keywords = "faq support ticket contact help",
            testTag = "settings_row_help_support"
        ),
        SettingsMenuEntry(
            route = SettingsRoute.TERMS_POLICIES,
            sectionKey = secSupportAbout,
            icon = LucideIcons.FileText,
            title = stringResource(R.string.settings_terms_policies),
            subtitle = stringResource(R.string.settings_terms_policies_sub),
            keywords = "terms service privacy policy community guidelines",
            testTag = "settings_row_terms_policies"
        ),
        SettingsMenuEntry(
            route = SettingsRoute.ABOUT,
            sectionKey = secSupportAbout,
            icon = LucideIcons.Info,
            title = stringResource(R.string.settings_about),
            subtitle = stringResource(R.string.settings_about_sub),
            keywords = "version copyright open source licenses",
            testTag = "settings_row_about"
        )
    )

    val q = uiState.settingsSearchQuery.trim().lowercase()
    val filteredEntries = remember(entries, q) {
        if (q.isBlank()) entries
        else entries.filter {
            it.title.lowercase().contains(q) ||
                it.subtitle.lowercase().contains(q) ||
                it.keywords.contains(q)
        }
    }
    val sectionsOrder = listOf(secAccount, secContent, secPrivacySafety, secSupportAbout)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        SettingsSearchBar(
            query = uiState.settingsSearchQuery,
            onQueryChange = onSearchQueryChange,
            onClear = { onSearchQueryChange("") }
        )

        Spacer(modifier = Modifier.height(14.dp))

        SettingsNetworkStatusBanner(
            isOffline = uiState.isNetworkUnreachable,
            pendingSyncCount = uiState.pendingSyncCount
        )

        if (filteredEntries.isEmpty()) {
            SettingsCardGroup {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 36.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = LucideIcons.Search,
                        contentDescription = null,
                        tint = palette.textSecondary,
                        modifier = Modifier.size(28.dp)
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = stringResource(R.string.settings_no_matches),
                        fontSize = 14.sp,
                        color = palette.textSecondary
                    )
                }
            }
        } else {
            sectionsOrder.forEach { section ->
                val sectionItems = filteredEntries.filter { it.sectionKey == section }
                if (sectionItems.isNotEmpty()) {
                    SettingsSectionTitle(title = section)
                    SettingsCardGroup {
                        sectionItems.forEachIndexed { idx, entry ->
                            SettingsMenuRow(
                                icon = entry.icon,
                                title = entry.title,
                                subtitle = entry.subtitle,
                                onClick = { onNavigateRoute(entry.route) },
                                testTag = entry.testTag
                            )
                            if (idx < sectionItems.lastIndex) {
                                HorizontalDivider(color = palette.divider)
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(18.dp))
                }
            }
        }

        Button(
            onClick = onSignOut,
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = TelefamCrimson,
                contentColor = TelefamWhite
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .testTag("settings_logout_button")
        ) {
            Icon(
                imageVector = LucideIcons.LogOut,
                contentDescription = stringResource(R.string.settings_log_out),
                modifier = Modifier.size(19.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = stringResource(R.string.settings_log_out),
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold
            )
        }

        Spacer(modifier = Modifier.height(16.dp))
    }
}
