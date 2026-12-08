package com.developersforrum.company.app.ui.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.developersforrum.company.app.BuildConfig
import com.developersforrum.company.app.R
import com.developersforrum.company.app.ui.auth.AuthUiState
import com.developersforrum.company.app.ui.components.PaperPlaneIcon
import com.developersforrum.company.app.ui.icons.LucideIcons
import com.developersforrum.company.app.ui.theme.JetBrainsMonoFamily
import com.developersforrum.company.app.ui.theme.LocalTelefamPalette
import com.developersforrum.company.app.ui.theme.PlusJakartaFamily
import com.developersforrum.company.app.ui.theme.TelefamCrimson
import com.developersforrum.company.app.ui.theme.TelefamCrimsonBright
import com.developersforrum.company.app.ui.theme.TelefamWhite

private data class FaqEntry(val question: String, val answer: String)

@Composable
fun HelpSupportSubscreen(
    uiState: AuthUiState,
    onSubmitTicket: (kind: String, category: String, subject: String, details: String) -> Unit,
    onResetSubmitted: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalTelefamPalette.current
    val faqs = remember {
        listOf(
            FaqEntry(
                "How does 30-day account recovery work?",
                "When you confirm deletion, your profile is hidden immediately and retained for 30 days. Signing back in with the same phone number or Google account within 30 days cancels deletion and restores your account."
            ),
            FaqEntry(
                "Why did an edit stay queued offline?",
                "Changes made while offline are encrypted locally in your device vault and automatically synchronized with the server as soon as connectivity returns."
            ),
            FaqEntry(
                "How do I manage who sees my lists or presence?",
                "Open Privacy in Settings to configure per-feature visibility across Anyone, Friends, or Nobody, and toggle online, typing, read receipt, and delivery indicators."
            )
        )
    }
    var expandedIdx by remember { mutableIntStateOf(-1) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 16.dp)) {
            SettingsSectionTitle(title = stringResource(R.string.help_faq_title))
            SettingsCardGroup {
                faqs.forEachIndexed { idx, item ->
                    val expanded = expandedIdx == idx
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(role = Role.Button) {
                                expandedIdx = if (expanded) -1 else idx
                            }
                            .padding(horizontal = 16.dp, vertical = 14.dp)
                            .testTag("faq_item_$idx")
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = item.question,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = palette.textPrimary,
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 8.dp)
                            )
                            Icon(
                                imageVector = LucideIcons.ChevronDown,
                                contentDescription = null,
                                tint = TelefamCrimson,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        AnimatedVisibility(visible = expanded) {
                            Text(
                                text = item.answer,
                                fontSize = 13.sp,
                                lineHeight = 19.sp,
                                color = palette.textSecondary,
                                modifier = Modifier.padding(top = 8.dp)
                            )
                        }
                    }
                    if (idx < faqs.lastIndex) {
                        HorizontalDivider(color = palette.divider)
                    }
                }
            }
        }

        TicketComposerView(
            kind = "help",
            uiState = uiState,
            onSubmitTicket = onSubmitTicket,
            onResetSubmitted = onResetSubmitted
        )
    }
}

@Composable
fun TermsPoliciesSubscreen(modifier: Modifier = Modifier) {
    val palette = LocalTelefamPalette.current
    var selectedTab by remember { mutableIntStateOf(0) }
    val tabs = listOf(
        stringResource(R.string.terms_tab_tos),
        stringResource(R.string.terms_tab_privacy),
        stringResource(R.string.terms_tab_guidelines)
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            tabs.forEachIndexed { idx, label ->
                val selected = selectedTab == idx
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(40.dp)
                        .clip(RoundedCornerShape(50))
                        .background(if (selected) TelefamCrimson else palette.cardBackground)
                        .border(
                            1.dp,
                            if (selected) TelefamCrimson else palette.inputBorder,
                            RoundedCornerShape(50)
                        )
                        .clickable(role = Role.Tab) { selectedTab = idx }
                        .testTag("terms_tab_$idx"),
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

        Spacer(modifier = Modifier.height(16.dp))

        val sections = when (selectedTab) {
            0 -> listOf(
                "1. Account Eligibility & Security" to
                    "You are responsible for safeguarding access to the devices authenticated with your Telefam account. Each active session is cryptographically bound to a specific device installation and can be revoked individually at any time.",
                "2. Acceptable Use & Automation" to
                    "Automated scraping, credential stuffing, abusive follow bursts, and bypassing rate limits are prohibited. Automated protective throttling enforces cooldowns to keep community interactions reliable.",
                "3. Account Deletion & 30-Day Grace Window" to
                    "Scheduling deletion immediately deactivates public visibility and revokes active tokens. Permanent erasure occurs automatically 30 days after confirmation unless recovered by re-authenticating prior to expiration."
            )
            1 -> listOf(
                "1. Encryption & Data Minimization" to
                    "Sessions, keys, and offline action queues are encrypted at rest inside hardware-backed device storage and transmitted over TLS with HMAC-SHA256 request signatures.",
                "2. Media Sanitization" to
                    "Uploaded avatars and cover images are decoded, stripped of EXIF and embedded metadata, re-encoded, resized, and fingerprinted before storage.",
                "3. User-Controlled Visibility" to
                    "Granular privacy controls let you restrict profile visibility, followers/following/subscribers lists, last seen, online status, typing indicators, read receipts, and delivery status."
            )
            else -> listOf(
                "1. Respectful Community Conduct" to
                    "Harassment, impersonation, doxxing, and non-consensual content are strictly prohibited. Users can block accounts to remove all interactions and search visibility.",
                "2. Authentic Identity" to
                    "Private nicknames only customize how another member appears to you locally; never attempt to mislead others about official identity or verification status.",
                "3. Reporting Abuse" to
                    "Use the in-profile report workflow or Report a problem in Settings to submit structured moderation tickets."
            )
        }

        SettingsCardGroup {
            sections.forEachIndexed { idx, (heading, body) ->
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = heading,
                        fontFamily = PlusJakartaFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = palette.textPrimary
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = body,
                        fontSize = 13.5.sp,
                        lineHeight = 20.sp,
                        color = palette.textSecondary
                    )
                }
                if (idx < sections.lastIndex) {
                    HorizontalDivider(color = palette.divider)
                }
            }
        }
    }
}

@Composable
fun AboutSubscreen(modifier: Modifier = Modifier) {
    val palette = LocalTelefamPalette.current

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        SettingsCardGroup {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(TelefamCrimson),
                    contentAlignment = Alignment.Center
                ) {
                    PaperPlaneIcon(
                        color = TelefamWhite,
                        shadowColor = TelefamCrimsonBright,
                        modifier = Modifier.size(34.dp)
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = stringResource(R.string.app_name),
                    fontFamily = PlusJakartaFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 20.sp,
                    color = palette.textPrimary
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "${stringResource(R.string.about_version)} ${BuildConfig.VERSION_NAME}",
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 13.sp,
                    color = palette.textSecondary
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.about_copyright),
                    fontSize = 12.5.sp,
                    color = palette.textSecondary
                )
            }
        }

        Spacer(modifier = Modifier.height(18.dp))

        SettingsSectionTitle(
            title = stringResource(R.string.about_open_source),
            modifier = Modifier.align(Alignment.Start)
        )
        SettingsCardGroup {
            val notices = listOf(
                "Jetpack Compose & Material 3" to "Apache License 2.0",
                "OkHttp & Retrofit" to "Apache License 2.0",
                "Coil Image Loading" to "Apache License 2.0",
                "Lucide Icons" to "ISC License",
                "ISO/IEC 18004 Core" to "Telefam Native C++ Engine"
            )
            notices.forEachIndexed { idx, (lib, lic) ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = lib,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        color = palette.textPrimary
                    )
                    Text(
                        text = lic,
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 11.5.sp,
                        color = palette.textSecondary
                    )
                }
                if (idx < notices.lastIndex) {
                    HorizontalDivider(color = palette.divider)
                }
            }
        }
    }
}
