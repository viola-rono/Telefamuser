package com.developersforrum.company.app.ui.profile

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.ImageLoader
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.developersforrum.company.app.R
import com.developersforrum.company.app.nativecore.FollowRelationshipState
import com.developersforrum.company.app.nativecore.NativeAuthEngine
import com.developersforrum.company.app.security.CachedCommunityMember
import com.developersforrum.company.app.ui.auth.AuthUiState
import com.developersforrum.company.app.ui.icons.LucideIcons
import com.developersforrum.company.app.ui.theme.JetBrainsMonoFamily
import com.developersforrum.company.app.ui.theme.LocalTelefamPalette
import com.developersforrum.company.app.ui.theme.PlusJakartaFamily
import com.developersforrum.company.app.ui.theme.TelefamCrimson
import com.developersforrum.company.app.ui.theme.TelefamCrimsonBright
import com.developersforrum.company.app.ui.theme.TelefamCrimsonDeep
import com.developersforrum.company.app.ui.theme.TelefamFriendsGreen
import com.developersforrum.company.app.ui.theme.TelefamFriendsGreenDeep
import com.developersforrum.company.app.ui.theme.TelefamWhite
import kotlinx.coroutines.delay
import okhttp3.OkHttpClient
import java.io.File

private enum class PublicContentTab {
    POSTS,
    REELS,
    REPOST
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PublicProfileScreen(
    uiState: AuthUiState,
    authenticatedClient: OkHttpClient,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onToggleFollow: () -> Unit,
    onOpenConnections: (targetUserId: String, kind: String, allowedByPrivacy: Boolean) -> Unit,
    onCloseConnections: () -> Unit,
    onToggleFollowConnection: (CachedCommunityMember) -> Unit,
    onOpenMemberProfile: (CachedCommunityMember) -> Unit,
    onSaveNickname: (String) -> Unit,
    onBlockUser: () -> Unit,
    onSubmitReport: (category: String, details: String) -> Unit,
    onResetReport: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalTelefamPalette.current
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val coilLoader = remember(authenticatedClient) {
        ImageLoader.Builder(context)
            .okHttpClient(authenticatedClient)
            .crossfade(true)
            .build()
    }

    var activeTab by remember { mutableStateOf(PublicContentTab.POSTS) }
    var bioExpanded by remember { mutableStateOf(false) }
    var showFullAvatar by remember { mutableStateOf(false) }
    var showMoreSheet by remember { mutableStateOf(false) }
    var showNicknameSheet by remember { mutableStateOf(false) }
    var showBlockConfirm by remember { mutableStateOf(false) }
    var showReportSheet by remember { mutableStateOf(false) }
    var comingSoonTitle by remember { mutableStateOf<String?>(null) }
    var copiedLinkBanner by remember { mutableStateOf(false) }

    LaunchedEffect(copiedLinkBanner) {
        if (copiedLinkBanner) {
            delay(2000L)
            copiedLinkBanner = false
        }
    }

    val profile = uiState.activePublicProfile
    val covers = profile?.coverImages.orEmpty()
    var activeCoverIndex by remember(profile?.userId) { mutableIntStateOf(0) }
    LaunchedEffect(profile?.userId, covers.size) {
        activeCoverIndex = 0
        while (covers.size > 1) {
            delay(5000L)
            activeCoverIndex = (activeCoverIndex + 1) % covers.size
        }
    }
    if (activeCoverIndex >= covers.size && covers.isNotEmpty()) {
        activeCoverIndex = 0
    }

    PullToRefreshBox(
        isRefreshing = uiState.isPublicProfileLoading && profile != null,
        onRefresh = onRefresh,
        modifier = modifier
            .fillMaxSize()
            .background(palette.background)
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
            contentAlignment = Alignment.TopCenter
        ) {
            val contentMaxWidth = if (maxWidth >= 720.dp) 680.dp else maxWidth

            if (profile == null && uiState.isPublicProfileLoading) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(360.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = TelefamCrimsonBright)
                }
            } else if (profile == null) {
                Column(
                    modifier = Modifier
                        .widthIn(max = contentMaxWidth)
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Row(modifier = Modifier.fillMaxWidth()) {
                        CircularBannerButton(
                            icon = LucideIcons.ChevronLeft,
                            contentDescription = stringResource(R.string.cd_back),
                            onClick = onBack,
                            testTag = "public_profile_back_btn"
                        )
                    }
                    Spacer(modifier = Modifier.height(64.dp))
                    Icon(
                        imageVector = if (uiState.isNetworkUnreachable) LucideIcons.WifiOff else LucideIcons.User,
                        contentDescription = null,
                        tint = palette.textSecondary,
                        modifier = Modifier.size(36.dp)
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = if (uiState.isNetworkUnreachable) {
                            stringResource(R.string.no_internet_banner)
                        } else {
                            uiState.publicProfileErrorMessage ?: stringResource(R.string.generic_error_release)
                        },
                        color = palette.textSecondary,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    OutlinedButton(
                        onClick = onRefresh,
                        shape = RoundedCornerShape(50),
                        border = BorderStroke(1.dp, TelefamCrimsonBright)
                    ) {
                        Text(
                            text = stringResource(R.string.community_retry),
                            color = TelefamCrimsonBright
                        )
                    }
                }
            } else {
                val displayName = profile.displayName.ifBlank { "telefamuser" }
                val username = profile.username.ifBlank { "telefamuser" }
                val avatarInitial = displayName.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "T"
                val countryItem = remember(uiState.countries, profile.countryIso) {
                    uiState.countries.firstOrNull { it.iso2.equals(profile.countryIso, ignoreCase = true) }
                }
                val relState = remember(profile.iFollow, profile.followsMe) {
                    NativeAuthEngine.resolveFollowState(profile.iFollow, profile.followsMe)
                }

                Column(
                    modifier = Modifier
                        .widthIn(max = contentMaxWidth)
                        .fillMaxWidth()
                        .padding(bottom = 32.dp)
                ) {
                    // Header Banner + Top Circular Buttons + Overlapping Avatar + Identity block
                    Box(modifier = Modifier.fillMaxWidth()) {
                        // 5-second rotating Cover Banner
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(225.dp)
                                .background(Color(0xFF151722))
                        ) {
                            if (covers.isEmpty()) {
                                SunsetMountainCoverArtwork(modifier = Modifier.fillMaxSize())
                            } else {
                                Crossfade(
                                    targetState = covers[activeCoverIndex.coerceIn(0, covers.lastIndex)],
                                    animationSpec = tween(durationMillis = 700),
                                    label = "public_cover_fade"
                                ) { cover ->
                                    val modelData: Any = when {
                                        cover.localPath.isNotBlank() && File(cover.localPath).exists() -> File(cover.localPath)
                                        else -> cover.remoteUrl
                                    }
                                    AsyncImage(
                                        model = ImageRequest.Builder(context)
                                            .data(modelData)
                                            .crossfade(true)
                                            .build(),
                                        imageLoader = coilLoader,
                                        contentDescription = displayName,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                            }

                            // Bottom dark fade scrim matching screenshot
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(72.dp)
                                    .align(Alignment.BottomCenter)
                                    .background(
                                        Brush.verticalGradient(
                                            listOf(Color.Transparent, palette.background.copy(alpha = 0.72f))
                                        )
                                    )
                            )

                            // Slide dots
                            if (covers.size > 1) {
                                Row(
                                    modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        .padding(bottom = 14.dp),
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    covers.forEachIndexed { idx, _ ->
                                        Box(
                                            modifier = Modifier
                                                .size(if (idx == activeCoverIndex) 16.dp else 6.dp, 6.dp)
                                                .clip(CircleShape)
                                                .background(
                                                    if (idx == activeCoverIndex) TelefamWhite
                                                    else TelefamWhite.copy(alpha = 0.45f)
                                                )
                                        )
                                    }
                                }
                            }

                            // Top bar: Back (<) and 3-dots (⋮)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .statusBarsPadding()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                CircularBannerButton(
                                    icon = LucideIcons.ChevronLeft,
                                    contentDescription = stringResource(R.string.cd_back),
                                    onClick = onBack,
                                    testTag = "public_profile_back_btn"
                                )
                                CircularBannerButton(
                                    icon = LucideIcons.MoreVertical,
                                    contentDescription = stringResource(R.string.cd_more_options),
                                    onClick = { showMoreSheet = true },
                                    testTag = "public_profile_more_btn"
                                )
                            }
                        }

                        // Overlapping Avatar + Name / @username / Custom Nickname beside avatar
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 176.dp, start = 16.dp, end = 16.dp),
                            verticalAlignment = Alignment.Bottom
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(98.dp)
                                    .clip(CircleShape)
                                    .background(palette.background)
                                    .padding(4.dp)
                                    .clip(CircleShape)
                                    .background(
                                        Brush.linearGradient(
                                            listOf(TelefamCrimsonBright, TelefamCrimson, TelefamCrimsonDeep)
                                        )
                                    )
                                    .clickable(role = Role.Image) { showFullAvatar = true }
                                    .testTag("public_profile_avatar_btn"),
                                contentAlignment = Alignment.Center
                            ) {
                                if (profile.avatarUrl.isNotBlank()) {
                                    AsyncImage(
                                        model = ImageRequest.Builder(context)
                                            .data(profile.avatarUrl)
                                            .crossfade(true)
                                            .build(),
                                        imageLoader = coilLoader,
                                        contentDescription = displayName,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                } else {
                                    Text(
                                        text = avatarInitial,
                                        fontFamily = PlusJakartaFamily,
                                        fontWeight = FontWeight.Medium,
                                        fontSize = 36.sp,
                                        color = TelefamWhite
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.width(14.dp))

                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(bottom = 4.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = displayName,
                                        fontFamily = PlusJakartaFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 23.sp,
                                        color = palette.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (countryItem != null) {
                                        Text(text = countryItem.flag, fontSize = 17.sp)
                                    }
                                }

                                Text(
                                    text = "@$username",
                                    fontFamily = PlusJakartaFamily,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = palette.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )

                                if (profile.customNickname.isNotBlank()) {
                                    Text(
                                        text = profile.customNickname,
                                        fontFamily = PlusJakartaFamily,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = palette.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.testTag("public_profile_nickname_label")
                                    )
                                }
                            }
                        }
                    }

                    // Bio with "Read more" / "Read less" toggle for long bios
                    if (profile.bio.isNotBlank()) {
                        Spacer(modifier = Modifier.height(12.dp))
                        val isLongBio = profile.bio.length > 105 || profile.bio.count { it == '\n' } >= 3
                        Column(modifier = Modifier.padding(horizontal = 18.dp)) {
                            Text(
                                text = profile.bio,
                                style = MaterialTheme.typography.bodyMedium,
                                color = palette.textSecondary,
                                maxLines = if (bioExpanded) Int.MAX_VALUE else 3,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (isLongBio) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = if (bioExpanded) stringResource(R.string.read_less) else stringResource(R.string.read_more),
                                    color = TelefamCrimsonBright,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier
                                        .clickable(role = Role.Button) { bioExpanded = !bioExpanded }
                                        .padding(vertical = 4.dp)
                                        .testTag("public_profile_read_more_btn")
                                )
                            }
                        }
                    }

                    if (copiedLinkBanner) {
                        Row(
                            modifier = Modifier
                                .padding(horizontal = 18.dp, vertical = 6.dp)
                                .clip(CircleShape)
                                .background(TelefamCrimsonBright.copy(alpha = 0.14f))
                                .padding(horizontal = 12.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = LucideIcons.Check,
                                contentDescription = null,
                                tint = TelefamCrimsonBright,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = stringResource(R.string.link_copied),
                                color = TelefamCrimsonBright,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    if (!uiState.publicProfileErrorMessage.isNullOrBlank()) {
                        Text(
                            text = uiState.publicProfileErrorMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = TelefamCrimsonBright,
                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 6.dp)
                        )
                    }

                    Spacer(modifier = Modifier.height(18.dp))

                    // Stats row: Followers | Following | Subscribers (all clickable if allowed)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ProfileStatCell(
                            count = profile.followersCount,
                            label = stringResource(R.string.profile_followers),
                            onClick = {
                                onOpenConnections(
                                    profile.userId,
                                    "followers",
                                    profile.isSelf || profile.privacyShowFollowers
                                )
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("public_stat_followers")
                        )
                        VerticalDivider(
                            modifier = Modifier.height(30.dp),
                            thickness = 1.dp,
                            color = palette.divider
                        )
                        ProfileStatCell(
                            count = profile.followingCount,
                            label = stringResource(R.string.profile_following),
                            onClick = {
                                onOpenConnections(
                                    profile.userId,
                                    "following",
                                    profile.isSelf || profile.privacyShowFollowing
                                )
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("public_stat_following")
                        )
                        VerticalDivider(
                            modifier = Modifier.height(30.dp),
                            thickness = 1.dp,
                            color = palette.divider
                        )
                        ProfileStatCell(
                            count = profile.subscribersCount,
                            label = stringResource(R.string.profile_subscribers),
                            onClick = {
                                onOpenConnections(
                                    profile.userId,
                                    "subscribers",
                                    profile.isSelf || profile.privacyShowSubscribers
                                )
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("public_stat_subscribers")
                        )
                    }

                    Spacer(modifier = Modifier.height(18.dp))

                    // Action Pills: Follow | Message | Subscribe
                    val msgTitle = stringResource(R.string.profile_message)
                    val subTitle = stringResource(R.string.profile_subscribe)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (!profile.isSelf) {
                            PublicFollowActionPill(
                                state = relState,
                                isLoading = uiState.isTogglingPublicFollow,
                                onClick = onToggleFollow,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("public_follow_action_btn")
                            )
                        }

                        // Message button (Coming Soon)
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp)
                                .clip(RoundedCornerShape(50))
                                .background(palette.cardBackground)
                                .border(1.dp, palette.inputBorder, RoundedCornerShape(50))
                                .clickable(role = Role.Button) { comingSoonTitle = msgTitle }
                                .padding(horizontal = 10.dp)
                                .testTag("public_message_btn"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = LucideIcons.MessageCircle,
                                contentDescription = msgTitle,
                                tint = palette.textPrimary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = msgTitle,
                                fontFamily = PlusJakartaFamily,
                                fontWeight = FontWeight.Medium,
                                fontSize = 13.sp,
                                color = palette.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        // Subscribe button (Crown + crimson, Coming Soon)
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp)
                                .clip(RoundedCornerShape(50))
                                .background(
                                    Brush.horizontalGradient(
                                        listOf(TelefamCrimsonBright, TelefamCrimson)
                                    )
                                )
                                .clickable(role = Role.Button) { comingSoonTitle = subTitle }
                                .padding(horizontal = 10.dp)
                                .testTag("public_subscribe_btn"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = LucideIcons.Crown,
                                contentDescription = subTitle,
                                tint = TelefamWhite,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = subTitle,
                                fontFamily = PlusJakartaFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.sp,
                                color = TelefamWhite,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(18.dp))

                    // Content Tabs Row: Posts | Reels | Repost
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 14.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        PublicTabPill(
                            label = stringResource(R.string.profile_tab_posts),
                            icon = LucideIcons.LayoutGrid,
                            selected = activeTab == PublicContentTab.POSTS,
                            onClick = { activeTab = PublicContentTab.POSTS },
                            testTag = "public_tab_posts"
                        )
                        PublicTabPill(
                            label = stringResource(R.string.profile_tab_reels),
                            icon = LucideIcons.Clapperboard,
                            selected = activeTab == PublicContentTab.REELS,
                            onClick = { activeTab = PublicContentTab.REELS },
                            testTag = "public_tab_reels"
                        )
                        PublicTabPill(
                            label = stringResource(R.string.profile_tab_repost),
                            icon = LucideIcons.Repeat2,
                            selected = activeTab == PublicContentTab.REPOST,
                            onClick = { activeTab = PublicContentTab.REPOST },
                            testTag = "public_tab_repost"
                        )
                    }

                    Spacer(modifier = Modifier.height(34.dp))

                    // Clapperboard Play Graphic + Posts, Reels & Repost + Coming Soon + Heart Divider
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp)
                            .testTag("public_coming_soon_section"),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        ClapperboardPlayIllustration()

                        Spacer(modifier = Modifier.height(16.dp))

                        Text(
                            text = stringResource(R.string.profile_coming_soon_trio),
                            fontFamily = PlusJakartaFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 21.sp,
                            color = palette.textPrimary,
                            textAlign = TextAlign.Center
                        )

                        Spacer(modifier = Modifier.height(14.dp))

                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(
                                    Brush.horizontalGradient(
                                        listOf(TelefamCrimsonBright, TelefamCrimson)
                                    )
                                )
                                .padding(horizontal = 28.dp, vertical = 10.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.profile_coming_soon_badge),
                                fontFamily = PlusJakartaFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 18.sp,
                                color = TelefamWhite
                            )
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        Text(
                            text = stringResource(R.string.profile_coming_soon_subtitle),
                            fontFamily = PlusJakartaFamily,
                            fontSize = 14.sp,
                            color = palette.textSecondary,
                            textAlign = TextAlign.Center
                        )

                        Spacer(modifier = Modifier.height(16.dp))

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            HorizontalDivider(
                                modifier = Modifier.weight(1f),
                                color = palette.divider,
                                thickness = 1.dp
                            )
                            Icon(
                                imageVector = LucideIcons.HeartFilled,
                                contentDescription = null,
                                tint = TelefamCrimsonBright,
                                modifier = Modifier
                                    .padding(horizontal = 10.dp)
                                    .size(14.dp)
                            )
                            HorizontalDivider(
                                modifier = Modifier.weight(1f),
                                color = palette.divider,
                                thickness = 1.dp
                            )
                        }
                    }

                    if (uiState.isNetworkUnreachable) {
                        Spacer(modifier = Modifier.height(14.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = LucideIcons.WifiOff,
                                contentDescription = stringResource(R.string.no_internet_banner),
                                tint = palette.textSecondary,
                                modifier = Modifier.size(15.dp)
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
    }

    // Full-screen avatar lightbox
    if (showFullAvatar && profile != null) {
        FullScreenAvatarViewerDialog(
            displayName = profile.displayName.ifBlank { "telefamuser" },
            avatarUrl = profile.avatarUrl,
            localAvatarPath = "",
            imageLoader = coilLoader,
            onDismiss = { showFullAvatar = false }
        )
    }

    // 3-Dots Bottom Menu
    if (showMoreSheet && profile != null) {
        ModalBottomSheet(
            onDismissRequest = { showMoreSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = palette.cardBackground,
            contentColor = palette.textPrimary
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (!profile.isSelf) {
                    ProfileMenuActionRow(
                        icon = LucideIcons.Tag,
                        label = stringResource(R.string.menu_give_nickname),
                        tint = palette.textPrimary,
                        onClick = {
                            showMoreSheet = false
                            showNicknameSheet = true
                        },
                        testTag = "menu_give_nickname_btn"
                    )
                }

                ProfileMenuActionRow(
                    icon = LucideIcons.Link2,
                    label = stringResource(R.string.menu_copy_link),
                    tint = palette.textPrimary,
                    onClick = {
                        val link = NativeAuthEngine.buildPublicProfileLink(profile.username)
                        clipboard.setText(AnnotatedString(link))
                        copiedLinkBanner = true
                        showMoreSheet = false
                    },
                    testTag = "menu_copy_link_btn"
                )

                if (!profile.isSelf) {
                    ProfileMenuActionRow(
                        icon = LucideIcons.Ban,
                        label = stringResource(R.string.menu_block_user),
                        tint = TelefamCrimsonBright,
                        onClick = {
                            showMoreSheet = false
                            showBlockConfirm = true
                        },
                        testTag = "menu_block_user_btn"
                    )
                    ProfileMenuActionRow(
                        icon = LucideIcons.Flag,
                        label = stringResource(R.string.menu_report_user),
                        tint = TelefamCrimsonBright,
                        onClick = {
                            showMoreSheet = false
                            onResetReport()
                            showReportSheet = true
                        },
                        testTag = "menu_report_user_btn"
                    )
                }
            }
        }
    }

    // Give Nickname Sheet
    if (showNicknameSheet && profile != null) {
        GiveNicknameSheet(
            initialNickname = profile.customNickname,
            isUpdating = uiState.isUpdatingNickname,
            onDismiss = { showNicknameSheet = false },
            onSave = { nick ->
                onSaveNickname(nick)
                showNicknameSheet = false
            }
        )
    }

    // Block Confirmation Sheet
    if (showBlockConfirm && profile != null) {
        ModalBottomSheet(
            onDismissRequest = { showBlockConfirm = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = palette.cardBackground,
            contentColor = palette.textPrimary
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 24.dp, vertical = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(TelefamCrimsonBright.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = LucideIcons.Ban,
                        contentDescription = stringResource(R.string.block_confirm_title),
                        tint = TelefamCrimsonBright,
                        modifier = Modifier.size(26.dp)
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = stringResource(R.string.block_confirm_title),
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold,
                    color = palette.textPrimary
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.block_confirm_desc),
                    fontSize = 13.sp,
                    color = palette.textSecondary,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(20.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = { showBlockConfirm = false },
                        shape = RoundedCornerShape(50),
                        border = BorderStroke(1.dp, palette.inputBorder),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                    ) {
                        Text(text = stringResource(R.string.action_cancel), color = palette.textPrimary)
                    }
                    Button(
                        onClick = {
                            showBlockConfirm = false
                            onBlockUser()
                        },
                        enabled = !uiState.isBlockingUser,
                        shape = RoundedCornerShape(50),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = TelefamCrimson,
                            contentColor = TelefamWhite
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("confirm_block_btn")
                    ) {
                        Text(text = stringResource(R.string.block_action), fontWeight = FontWeight.SemiBold)
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }

    // Multi-step Report Sheet
    if (showReportSheet && profile != null) {
        ReportUserMultiStepSheet(
            isSubmitting = uiState.isSubmittingReport,
            submitted = uiState.reportSubmitted,
            onDismiss = {
                showReportSheet = false
                onResetReport()
            },
            onSubmit = onSubmitReport
        )
    }

    // Coming Soon Modal for Message / Subscribe
    comingSoonTitle?.let { label ->
        ModalBottomSheet(
            onDismissRequest = { comingSoonTitle = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = palette.cardBackground,
            contentColor = palette.textPrimary
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 24.dp, vertical = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = label,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = palette.textPrimary
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.coming_soon),
                    fontFamily = JetBrainsMonoFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    color = TelefamCrimsonBright
                )
                Spacer(modifier = Modifier.height(14.dp))
            }
        }
    }

    // Followers / Following / Subscribers Sheet
    uiState.connectionsModalKind?.let { kind ->
        ConnectionsListSheet(
            kind = kind,
            users = uiState.connectionsUsers,
            privacyRestricted = uiState.connectionsPrivacyRestricted,
            isLoading = uiState.isConnectionsLoading,
            togglingUserIds = uiState.togglingFollowUserIds,
            imageLoader = coilLoader,
            onToggleFollow = onToggleFollowConnection,
            onSelectUser = { member ->
                onCloseConnections()
                onOpenMemberProfile(member)
            },
            onDismiss = onCloseConnections
        )
    }
}

@Composable
fun FullScreenAvatarViewerDialog(
    displayName: String,
    avatarUrl: String,
    localAvatarPath: String,
    imageLoader: ImageLoader,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val initial = displayName.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "T"
    val src: Any? = when {
        localAvatarPath.isNotBlank() && File(localAvatarPath).exists() -> File(localAvatarPath)
        avatarUrl.isNotBlank() -> avatarUrl
        else -> null
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xF0000000))
                .clickable(onClick = onDismiss),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(18.dp)
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(Color(0x88202028))
                    .clickable(role = Role.Button, onClick = onDismiss)
                    .testTag("full_avatar_close_btn"),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = LucideIcons.X,
                    contentDescription = stringResource(R.string.cd_close),
                    tint = TelefamWhite,
                    modifier = Modifier.size(22.dp)
                )
            }

            Box(
                modifier = Modifier
                    .size(280.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.linearGradient(
                            listOf(TelefamCrimsonBright, TelefamCrimson, TelefamCrimsonDeep)
                        )
                    )
                    .border(2.dp, Color(0x44FFFFFF), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                if (src != null) {
                    AsyncImage(
                        model = ImageRequest.Builder(context)
                            .data(src)
                            .crossfade(true)
                            .build(),
                        imageLoader = imageLoader,
                        contentDescription = displayName,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Text(
                        text = initial,
                        fontFamily = PlusJakartaFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 104.sp,
                        color = TelefamWhite
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConnectionsListSheet(
    kind: String,
    users: List<CachedCommunityMember>,
    privacyRestricted: Boolean,
    isLoading: Boolean,
    togglingUserIds: Set<String>,
    imageLoader: ImageLoader,
    onToggleFollow: (CachedCommunityMember) -> Unit,
    onSelectUser: (CachedCommunityMember) -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalTelefamPalette.current
    val context = LocalContext.current
    val title = when (kind) {
        "following" -> stringResource(R.string.profile_following)
        "subscribers" -> stringResource(R.string.profile_subscribers)
        else -> stringResource(R.string.profile_followers)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = palette.cardBackground,
        contentColor = palette.textPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 240.dp, max = 520.dp)
                .navigationBarsPadding()
                .padding(horizontal = 18.dp)
                .padding(bottom = 18.dp)
        ) {
            Text(
                text = title,
                fontFamily = PlusJakartaFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 19.sp,
                color = palette.textPrimary
            )
            Spacer(modifier = Modifier.height(12.dp))

            when {
                privacyRestricted -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 36.dp)
                            .testTag("connections_privacy_restricted"),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = LucideIcons.Lock,
                            contentDescription = stringResource(R.string.privacy_restricted_msg),
                            tint = palette.textSecondary,
                            modifier = Modifier.size(30.dp)
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = stringResource(R.string.privacy_restricted_msg),
                            color = palette.textSecondary,
                            fontSize = 14.sp
                        )
                    }
                }
                isLoading -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(160.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = TelefamCrimsonBright)
                    }
                }
                users.isEmpty() -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(140.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = stringResource(R.string.community_empty),
                            color = palette.textSecondary,
                            fontSize = 14.sp
                        )
                    }
                }
                else -> {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        contentPadding = PaddingValues(bottom = 12.dp)
                    ) {
                        items(users, key = { it.userId }) { member ->
                            val rel = NativeAuthEngine.resolveFollowState(member.iFollow, member.followsMe)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable(role = Role.Button) { onSelectUser(member) }
                                    .padding(vertical = 8.dp, horizontal = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(CircleShape)
                                        .background(
                                            Brush.verticalGradient(listOf(TelefamCrimsonBright, TelefamCrimsonDeep))
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = member.displayName.firstOrNull()?.uppercase() ?: "T",
                                        color = TelefamWhite,
                                        fontWeight = FontWeight.Bold
                                    )
                                    if (member.avatarUrl.isNotBlank()) {
                                        AsyncImage(
                                            model = ImageRequest.Builder(context)
                                                .data(member.avatarUrl)
                                                .crossfade(true)
                                                .build(),
                                            imageLoader = imageLoader,
                                            contentDescription = member.displayName,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = member.displayName,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 15.sp,
                                        color = palette.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "@${member.username}",
                                        fontSize = 13.sp,
                                        color = palette.textSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                val isLoadingBtn = togglingUserIds.contains(member.userId)
                                val btnBg = when (rel) {
                                    FollowRelationshipState.FRIENDS -> TelefamFriendsGreen
                                    FollowRelationshipState.FOLLOWING -> palette.inputBackground
                                    else -> TelefamCrimson
                                }
                                val btnBorder = when (rel) {
                                    FollowRelationshipState.FRIENDS -> TelefamFriendsGreen
                                    FollowRelationshipState.FOLLOWING -> palette.inputBorder
                                    else -> TelefamCrimsonBright
                                }
                                val btnText = when (rel) {
                                    FollowRelationshipState.FRIENDS -> stringResource(R.string.community_friends)
                                    FollowRelationshipState.FOLLOWING -> stringResource(R.string.community_following)
                                    FollowRelationshipState.FOLLOW_BACK -> stringResource(R.string.community_follow_back)
                                    FollowRelationshipState.NONE -> stringResource(R.string.community_follow)
                                }
                                Box(
                                    modifier = Modifier
                                        .height(36.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(btnBg)
                                        .border(1.dp, btnBorder, RoundedCornerShape(10.dp))
                                        .clickable(enabled = !isLoadingBtn, role = Role.Button) {
                                            onToggleFollow(member)
                                        }
                                        .padding(horizontal = 12.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (isLoadingBtn) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(14.dp),
                                            strokeWidth = 2.dp,
                                            color = if (rel == FollowRelationshipState.FOLLOWING) palette.textPrimary else TelefamWhite
                                        )
                                    } else {
                                        Text(
                                            text = btnText,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (rel == FollowRelationshipState.FOLLOWING) palette.textPrimary else TelefamWhite
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CircularBannerButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    testTag: String
) {
    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(Color(0x9935141A))
                .border(1.dp, Color(0x33FFFFFF), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = TelefamWhite,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun ProfileStatCell(
    count: Int,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalTelefamPalette.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = count.toString(),
            fontFamily = PlusJakartaFamily,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            color = palette.textPrimary
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = label,
            fontFamily = PlusJakartaFamily,
            fontSize = 13.sp,
            color = palette.textSecondary,
            maxLines = 1
        )
    }
}

@Composable
private fun PublicFollowActionPill(
    state: FollowRelationshipState,
    isLoading: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalTelefamPalette.current
    val (label, icon, brush, borderColor, textColor) = when (state) {
        FollowRelationshipState.FRIENDS -> TripleIconFollowSpec(
            label = stringResource(R.string.community_friends),
            icon = LucideIcons.UserCheck,
            brush = Brush.horizontalGradient(listOf(TelefamFriendsGreen, TelefamFriendsGreenDeep)),
            borderColor = TelefamFriendsGreen,
            textColor = TelefamWhite
        )
        FollowRelationshipState.FOLLOWING -> TripleIconFollowSpec(
            label = stringResource(R.string.community_following),
            icon = LucideIcons.UserCheck,
            brush = SolidColor(palette.cardBackground),
            borderColor = palette.inputBorder,
            textColor = palette.textPrimary
        )
        FollowRelationshipState.FOLLOW_BACK -> TripleIconFollowSpec(
            label = stringResource(R.string.community_follow_back),
            icon = LucideIcons.UserPlus,
            brush = Brush.horizontalGradient(listOf(TelefamCrimsonBright, TelefamCrimson)),
            borderColor = TelefamCrimsonBright,
            textColor = TelefamWhite
        )
        FollowRelationshipState.NONE -> TripleIconFollowSpec(
            label = stringResource(R.string.community_follow),
            icon = LucideIcons.UserPlus,
            brush = Brush.horizontalGradient(listOf(TelefamCrimsonBright, TelefamCrimson)),
            borderColor = TelefamCrimsonBright,
            textColor = TelefamWhite
        )
    }

    Row(
        modifier = modifier
            .height(46.dp)
            .clip(RoundedCornerShape(50))
            .background(brush)
            .border(1.dp, borderColor, RoundedCornerShape(50))
            .clickable(enabled = !isLoading, role = Role.Button, onClick = onClick)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        if (isLoading) {
            CircularProgressIndicator(
                modifier = Modifier.size(16.dp),
                strokeWidth = 2.dp,
                color = textColor
            )
        } else {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = textColor,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                fontFamily = PlusJakartaFamily,
                fontWeight = FontWeight.Medium,
                fontSize = 13.sp,
                color = textColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

private data class TripleIconFollowSpec(
    val label: String,
    val icon: ImageVector,
    val brush: Brush,
    val borderColor: Color,
    val textColor: Color
)

@Composable
private fun PublicTabPill(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    val palette = LocalTelefamPalette.current
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Row(
            modifier = Modifier
                .height(42.dp)
                .clip(RoundedCornerShape(50))
                .background(if (selected) TelefamCrimson else palette.cardBackground)
                .border(
                    width = 1.dp,
                    color = if (selected) TelefamCrimson else palette.inputBorder,
                    shape = RoundedCornerShape(50)
                )
                .clickable(role = Role.Tab, onClick = onClick)
                .padding(horizontal = 16.dp)
                .testTag(testTag),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (selected) TelefamWhite else palette.textPrimary,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = label,
                fontFamily = PlusJakartaFamily,
                fontSize = 13.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = if (selected) TelefamWhite else palette.textPrimary,
                maxLines = 1
            )
        }
        if (selected) {
            Spacer(modifier = Modifier.height(6.dp))
            Box(
                modifier = Modifier
                    .width(74.dp)
                    .height(2.dp)
                    .clip(CircleShape)
                    .background(TelefamCrimson)
            )
        }
    }
}

@Composable
private fun ProfileMenuActionRow(
    icon: ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = tint,
            modifier = Modifier.size(20.dp)
        )
        Text(
            text = label,
            fontFamily = PlusJakartaFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 15.sp,
            color = tint
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun GiveNicknameSheet(
    initialNickname: String,
    isUpdating: Boolean,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit
) {
    val palette = LocalTelefamPalette.current
    var text by remember(initialNickname) { mutableStateOf(initialNickname) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = palette.cardBackground,
        contentColor = palette.textPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
        ) {
            Text(
                text = stringResource(R.string.menu_give_nickname),
                fontFamily = PlusJakartaFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 19.sp,
                color = palette.textPrimary
            )
            Spacer(modifier = Modifier.height(14.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(palette.inputBackground)
                    .border(1.dp, palette.inputBorder, RoundedCornerShape(14.dp))
                    .padding(horizontal = 14.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                if (text.isEmpty()) {
                    Text(
                        text = stringResource(R.string.nickname_hint),
                        color = palette.textSecondary,
                        fontSize = 15.sp
                    )
                }
                BasicTextField(
                    value = text,
                    onValueChange = { raw ->
                        text = raw.filterNot { it == '\n' || it == '\r' || it == '<' || it == '>' }.take(32)
                    },
                    singleLine = true,
                    textStyle = TextStyle(
                        fontFamily = PlusJakartaFamily,
                        fontSize = 15.sp,
                        color = palette.textPrimary
                    ),
                    cursorBrush = SolidColor(TelefamCrimsonBright),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("nickname_input")
                )
            }
            Spacer(modifier = Modifier.height(18.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (initialNickname.isNotBlank()) {
                    OutlinedButton(
                        onClick = { onSave("") },
                        enabled = !isUpdating,
                        shape = RoundedCornerShape(50),
                        border = BorderStroke(1.dp, palette.inputBorder),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                    ) {
                        Text(text = stringResource(R.string.nickname_clear), color = palette.textPrimary)
                    }
                }
                Button(
                    onClick = { onSave(text) },
                    enabled = !isUpdating,
                    shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = TelefamCrimsonBright,
                        contentColor = TelefamWhite
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("save_nickname_btn")
                ) {
                    Text(text = stringResource(R.string.action_save), fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReportUserMultiStepSheet(
    isSubmitting: Boolean,
    submitted: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (category: String, details: String) -> Unit
) {
    val palette = LocalTelefamPalette.current
    var step by remember { mutableIntStateOf(1) }
    var selectedCategory by remember { mutableStateOf("spam") }
    var details by remember { mutableStateOf("") }

    val reasons = listOf(
        "spam" to stringResource(R.string.report_reason_spam),
        "harassment" to stringResource(R.string.report_reason_harassment),
        "impersonation" to stringResource(R.string.report_reason_impersonation),
        "inappropriate" to stringResource(R.string.report_reason_inappropriate),
        "scam" to stringResource(R.string.report_reason_scam),
        "other" to stringResource(R.string.report_reason_other)
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = palette.cardBackground,
        contentColor = palette.textPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
        ) {
            if (submitted) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 18.dp)
                        .testTag("report_submitted_state"),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .size(60.dp)
                            .clip(CircleShape)
                            .background(TelefamFriendsGreen.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = LucideIcons.ShieldCheck,
                            contentDescription = stringResource(R.string.report_submitted_title),
                            tint = TelefamFriendsGreen,
                            modifier = Modifier.size(30.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = stringResource(R.string.report_submitted_title),
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        color = palette.textPrimary
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = stringResource(R.string.report_submitted_subtitle),
                        fontSize = 13.sp,
                        color = palette.textSecondary,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(20.dp))
                    Button(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(50),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = TelefamCrimsonBright,
                            contentColor = TelefamWhite
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("report_done_btn")
                    ) {
                        Text(text = stringResource(R.string.action_done), fontWeight = FontWeight.SemiBold)
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.report_title),
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Bold,
                        color = palette.textPrimary
                    )
                    Text(
                        text = "$step/2",
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = TelefamCrimsonBright
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(4.dp)
                            .clip(CircleShape)
                            .background(TelefamCrimsonBright)
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(4.dp)
                            .clip(CircleShape)
                            .background(if (step >= 2) TelefamCrimsonBright else palette.inputBorder)
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                if (step == 1) {
                    Text(
                        text = stringResource(R.string.report_step_reason),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.textSecondary
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    reasons.forEach { (code, label) ->
                        val active = selectedCategory == code
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp)
                                .height(48.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(if (active) TelefamCrimsonBright.copy(alpha = 0.14f) else palette.inputBackground)
                                .border(
                                    width = 1.dp,
                                    color = if (active) TelefamCrimsonBright else palette.inputBorder,
                                    shape = RoundedCornerShape(14.dp)
                                )
                                .clickable(role = Role.RadioButton) { selectedCategory = code }
                                .padding(horizontal = 14.dp)
                                .testTag("report_reason_$code"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = label,
                                fontSize = 14.sp,
                                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                color = palette.textPrimary
                            )
                            if (active) {
                                Icon(
                                    imageVector = LucideIcons.Check,
                                    contentDescription = label,
                                    tint = TelefamCrimsonBright,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                    Button(
                        onClick = { step = 2 },
                        shape = RoundedCornerShape(50),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = TelefamCrimsonBright,
                            contentColor = TelefamWhite
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("report_next_btn")
                    ) {
                        Text(text = stringResource(R.string.report_next), fontWeight = FontWeight.SemiBold)
                    }
                } else {
                    Text(
                        text = stringResource(R.string.report_step_details),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.textSecondary
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 100.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(palette.inputBackground)
                            .border(1.dp, palette.inputBorder, RoundedCornerShape(14.dp))
                            .padding(14.dp)
                    ) {
                        if (details.isEmpty()) {
                            Text(
                                text = stringResource(R.string.report_details_hint),
                                color = palette.textSecondary,
                                fontSize = 14.sp
                            )
                        }
                        BasicTextField(
                            value = details,
                            onValueChange = { raw ->
                                details = raw.filterNot { it == '<' || it == '>' }.take(400)
                            },
                            textStyle = TextStyle(
                                fontFamily = PlusJakartaFamily,
                                fontSize = 14.sp,
                                color = palette.textPrimary
                            ),
                            cursorBrush = SolidColor(TelefamCrimsonBright),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("report_details_input")
                        )
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = { step = 1 },
                            enabled = !isSubmitting,
                            shape = RoundedCornerShape(50),
                            border = BorderStroke(1.dp, palette.inputBorder),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                        ) {
                            Text(text = stringResource(R.string.cd_back), color = palette.textPrimary)
                        }
                        Button(
                            onClick = { onSubmit(selectedCategory, details) },
                            enabled = !isSubmitting,
                            shape = RoundedCornerShape(50),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = TelefamCrimsonBright,
                                contentColor = TelefamWhite
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("report_submit_btn")
                        ) {
                            if (isSubmitting) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    color = TelefamWhite,
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Text(text = stringResource(R.string.report_submit), fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SunsetMountainCoverArtwork(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height

        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(
                    Color(0xFFB30B38),
                    Color(0xFFE34346),
                    Color(0xFFFA8E2D)
                )
            )
        )

        val sunCenter = Offset(w * 0.50f, h * 0.52f)
        drawCircle(
            color = Color(0xFFFFEA59),
            radius = minOf(w, h) * 0.30f,
            center = sunCenter
        )

        val peakLeft = Path().apply {
            moveTo(0f, h * 0.62f)
            lineTo(w * 0.28f, h * 0.44f)
            lineTo(w * 0.58f, h * 0.78f)
            lineTo(w * 0.85f, h * 0.42f)
            lineTo(w, h * 0.58f)
            lineTo(w, h)
            lineTo(0f, h)
            close()
        }
        drawPath(peakLeft, color = Color(0xFF1A2238))
    }
}

@Composable
private fun ClapperboardPlayIllustration() {
    Box(
        modifier = Modifier.size(144.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cx = size.width / 2f
            val cy = size.height / 2f

            // Subtle dark oval shadow underneath
            drawOval(
                color = Color(0x337A0810),
                topLeft = Offset(cx - 46.dp.toPx(), cy + 38.dp.toPx()),
                size = Size(92.dp.toPx(), 14.dp.toPx())
            )

            // Red accent lines left & right matching uploaded photo
            val rayColor = Color(0xFFE31217)
            val strokeW = 3.2.dp.toPx()
            drawLine(
                color = rayColor,
                start = Offset(cx - 56.dp.toPx(), cy - 6.dp.toPx()),
                end = Offset(cx - 42.dp.toPx(), cy - 1.dp.toPx()),
                strokeWidth = strokeW,
                cap = StrokeCap.Round
            )
            drawLine(
                color = rayColor,
                start = Offset(cx - 54.dp.toPx(), cy + 16.dp.toPx()),
                end = Offset(cx - 41.dp.toPx(), cy + 12.dp.toPx()),
                strokeWidth = strokeW,
                cap = StrokeCap.Round
            )
            drawLine(
                color = rayColor,
                start = Offset(cx + 42.dp.toPx(), cy - 1.dp.toPx()),
                end = Offset(cx + 56.dp.toPx(), cy - 6.dp.toPx()),
                strokeWidth = strokeW,
                cap = StrokeCap.Round
            )
            drawLine(
                color = rayColor,
                start = Offset(cx + 41.dp.toPx(), cy + 12.dp.toPx()),
                end = Offset(cx + 54.dp.toPx(), cy + 16.dp.toPx()),
                strokeWidth = strokeW,
                cap = StrokeCap.Round
            )

            // Clapperboard top angled slate bar
            val topBar = Path().apply {
                moveTo(cx - 32.dp.toPx(), cy - 30.dp.toPx())
                lineTo(cx + 28.dp.toPx(), cy - 42.dp.toPx())
                lineTo(cx + 31.dp.toPx(), cy - 29.dp.toPx())
                lineTo(cx - 29.dp.toPx(), cy - 17.dp.toPx())
                close()
            }
            drawPath(topBar, color = Color(0xFF212636))

            // Light gray slanted stripes on top slate
            val stripeOffsets = listOf(-18f, -4f, 10f)
            stripeOffsets.forEach { dx ->
                val sx = cx + dx.dp.toPx()
                val sy = cy - 26.dp.toPx() - (dx * 0.2f).dp.toPx()
                drawLine(
                    color = Color(0xFFDCE1EA),
                    start = Offset(sx - 3.dp.toPx(), sy + 5.dp.toPx()),
                    end = Offset(sx + 2.dp.toPx(), sy - 7.dp.toPx()),
                    strokeWidth = 4.dp.toPx()
                )
            }

            // Rounded rectangle clapper body
            drawRoundRect(
                color = Color(0xFF1A1F2D),
                topLeft = Offset(cx - 34.dp.toPx(), cy - 16.dp.toPx()),
                size = Size(68.dp.toPx(), 50.dp.toPx()),
                cornerRadius = CornerRadius(12.dp.toPx(), 12.dp.toPx())
            )
        }

        Icon(
            imageVector = LucideIcons.Play,
            contentDescription = null,
            tint = TelefamCrimsonBright,
            modifier = Modifier
                .padding(top = 14.dp)
                .size(26.dp)
        )
    }
}
