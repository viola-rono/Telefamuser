package com.developersforrum.company.app.ui.profile

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.ImageLoader
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.developersforrum.company.app.R
import com.developersforrum.company.app.security.CachedCommunityMember
import com.developersforrum.company.app.security.CachedCoverImage
import com.developersforrum.company.app.ui.auth.AuthUiState
import com.developersforrum.company.app.ui.auth.ProfileContentTab
import com.developersforrum.company.app.ui.icons.LucideIcons
import com.developersforrum.company.app.ui.theme.JetBrainsMonoFamily
import com.developersforrum.company.app.ui.theme.LocalTelefamPalette
import com.developersforrum.company.app.ui.theme.PlusJakartaFamily
import com.developersforrum.company.app.ui.theme.TelefamCrimson
import com.developersforrum.company.app.ui.theme.TelefamCrimsonBright
import com.developersforrum.company.app.ui.theme.TelefamCrimsonDeep
import com.developersforrum.company.app.ui.theme.TelefamWhite
import kotlinx.coroutines.delay
import okhttp3.OkHttpClient
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OwnerProfileScreen(
    uiState: AuthUiState,
    authenticatedClient: OkHttpClient,
    onRefreshProfile: () -> Unit,
    onSelectProfileTab: (ProfileContentTab) -> Unit,
    onOpenEditProfile: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenShareProfile: () -> Unit,
    onOpenCoverManager: () -> Unit,
    onPickAvatarUri: (android.net.Uri) -> Unit,
    onPickCoverUri: (android.net.Uri) -> Unit,
    onDeleteCover: (String) -> Unit,
    onDismissCoverManager: () -> Unit,
    onOpenConnections: (targetUserId: String, kind: String, allowedByPrivacy: Boolean) -> Unit,
    onCloseConnections: () -> Unit,
    onToggleFollowConnection: (CachedCommunityMember) -> Unit,
    onOpenMemberProfile: (CachedCommunityMember) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalTelefamPalette.current
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val session = uiState.session ?: return

    val coilLoader = remember(authenticatedClient) {
        ImageLoader.Builder(context)
            .okHttpClient(authenticatedClient)
            .crossfade(true)
            .build()
    }

    val avatarPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        uri?.let(onPickAvatarUri)
    }

    val coverPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        uri?.let(onPickCoverUri)
    }

    var copiedHandle by remember { mutableStateOf(false) }
    var showFullAvatar by remember { mutableStateOf(false) }
    var bioExpanded by remember { mutableStateOf(false) }
    LaunchedEffect(copiedHandle) {
        if (copiedHandle) {
            delay(1800L)
            copiedHandle = false
        }
    }

    // 5-second fading rotation across up to 5 background images
    val covers = session.coverImages
    var activeCoverIndex by remember { mutableIntStateOf(0) }
    LaunchedEffect(covers.size) {
        activeCoverIndex = 0
        while (covers.size > 1) {
            delay(5000L)
            activeCoverIndex = (activeCoverIndex + 1) % covers.size
        }
    }
    if (activeCoverIndex >= covers.size && covers.isNotEmpty()) {
        activeCoverIndex = 0
    }

    val displayName = session.displayName.ifBlank { "telefamuser" }
    val handle = session.username.ifBlank { "telefamuser" }
    val avatarInitial = displayName.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "T"
    val countryItem = remember(uiState.countries, session.countryIso) {
        uiState.countries.firstOrNull { it.iso2.equals(session.countryIso, ignoreCase = true) }
    }

    PullToRefreshBox(
        isRefreshing = uiState.isProfileRefreshing,
        onRefresh = onRefreshProfile,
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

            Column(
                modifier = Modifier
                    .widthIn(max = contentMaxWidth)
                    .fillMaxWidth()
                    .padding(bottom = 28.dp)
            ) {
                // Header: Animated Cover Banner + Overlapping Avatar + Edit Profile & Settings Row
                Box(modifier = Modifier.fillMaxWidth()) {
                    // Cover Banner
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(230.dp)
                            .background(Color(0xFF151722))
                    ) {
                        if (covers.isEmpty()) {
                            DefaultProfileCoverArtwork(modifier = Modifier.fillMaxSize())
                        } else {
                            Crossfade(
                                targetState = covers[activeCoverIndex.coerceIn(0, covers.lastIndex)],
                                animationSpec = tween(durationMillis = 700),
                                label = "cover_fade"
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
                                    contentDescription = stringResource(R.string.profile_change_background),
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }

                        // Subtle dark gradient scrim at bottom so Change Background pill always stays crisp
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(80.dp)
                                .align(Alignment.BottomCenter)
                                .background(
                                    Brush.verticalGradient(
                                        colors = listOf(Color.Transparent, Color(0x88000000))
                                    )
                                )
                        )

                        // Slide indicator dots when multiple background images exist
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

                        // "Change Background" translucent dark pill
                        Row(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .statusBarsPadding()
                                .padding(end = 14.dp, bottom = 14.dp)
                                .height(42.dp)
                                .clip(RoundedCornerShape(50))
                                .background(Color(0xCC16161C))
                                .border(1.dp, Color(0x33FFFFFF), RoundedCornerShape(50))
                                .clickable(role = Role.Button, onClick = onOpenCoverManager)
                                .padding(horizontal = 14.dp)
                                .testTag("change_background_button"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = LucideIcons.Camera,
                                contentDescription = stringResource(R.string.profile_change_background),
                                tint = TelefamWhite,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = stringResource(R.string.profile_change_background),
                                color = TelefamWhite,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1
                            )
                        }
                    }

                    // Lower overlapping row: Avatar on left + Edit Profile / Settings pills on right
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 178.dp, start = 16.dp, end = 16.dp),
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        // Circular Avatar (tapping opens full screen) + Camera Badge (tapping picks new avatar)
                        Box(
                            modifier = Modifier.size(106.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(102.dp)
                                    .clip(CircleShape)
                                    .background(palette.background)
                                    .padding(3.5.dp)
                                    .clip(CircleShape)
                                    .background(
                                        Brush.linearGradient(
                                            colors = listOf(TelefamCrimsonBright, TelefamCrimson, TelefamCrimsonDeep)
                                        )
                                    )
                                    .clickable(role = Role.Image) { showFullAvatar = true }
                                    .testTag("owner_avatar_preview"),
                                contentAlignment = Alignment.Center
                            ) {
                                val avatarSource: Any? = when {
                                    session.localAvatarPath.isNotBlank() && File(session.localAvatarPath).exists() ->
                                        File(session.localAvatarPath)
                                    session.avatarUrl.isNotBlank() -> session.avatarUrl
                                    else -> null
                                }
                                if (avatarSource != null) {
                                    AsyncImage(
                                        model = ImageRequest.Builder(context)
                                            .data(avatarSource)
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
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 40.sp,
                                        color = TelefamWhite
                                    )
                                }
                            }

                            // Camera badge overlapping bottom-right of avatar
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .clickable(role = Role.Button) {
                                        avatarPicker.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    }
                                    .testTag("avatar_button"),
                                contentAlignment = Alignment.Center
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .shadow(4.dp, CircleShape)
                                        .clip(CircleShape)
                                        .background(TelefamWhite)
                                        .border(1.dp, Color(0xFFE0E0E8), CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = LucideIcons.Camera,
                                        contentDescription = stringResource(R.string.cd_edit_avatar),
                                        tint = Color(0xFF14141A),
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.width(10.dp))

                        // Right action pills: Edit Profile + Settings
                        Row(
                            modifier = Modifier
                                .padding(bottom = 8.dp)
                                .weight(1f),
                            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = onOpenEditProfile,
                                shape = RoundedCornerShape(50),
                                border = BorderStroke(1.dp, palette.inputBorder),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = palette.cardBackground,
                                    contentColor = palette.textPrimary
                                ),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                                modifier = Modifier
                                    .height(44.dp)
                                    .testTag("edit_profile_button")
                            ) {
                                Icon(
                                    imageVector = LucideIcons.Pencil,
                                    contentDescription = null,
                                    tint = palette.textPrimary,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = stringResource(R.string.profile_edit),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            OutlinedButton(
                                onClick = onOpenSettings,
                                shape = RoundedCornerShape(50),
                                border = BorderStroke(1.dp, palette.inputBorder),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = palette.cardBackground,
                                    contentColor = palette.textPrimary
                                ),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                                modifier = Modifier
                                    .height(44.dp)
                                    .testTag("profile_settings_button")
                            ) {
                                Icon(
                                    imageVector = LucideIcons.Settings,
                                    contentDescription = null,
                                    tint = palette.textPrimary,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = stringResource(R.string.profile_settings),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Name + Clickable @username + Bio Quote + Flag
                Column(modifier = Modifier.padding(horizontal = 18.dp)) {
                    Text(
                        text = displayName,
                        fontFamily = PlusJakartaFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 24.sp,
                        color = palette.textPrimary
                    )

                    Spacer(modifier = Modifier.height(4.dp))

                    // Clickable to copy @username
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(role = Role.Button) {
                                clipboard.setText(AnnotatedString("@$handle"))
                                copiedHandle = true
                            }
                            .padding(vertical = 4.dp, horizontal = 2.dp)
                            .testTag("username_copy_button"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "@$handle",
                            fontSize = 15.sp,
                            color = palette.textSecondary,
                            fontWeight = FontWeight.Medium
                        )
                        Icon(
                            imageVector = if (copiedHandle) LucideIcons.Check else LucideIcons.Copy,
                            contentDescription = if (copiedHandle) stringResource(R.string.profile_copied) else "@$handle",
                            tint = if (copiedHandle) TelefamCrimsonBright else palette.textSecondary.copy(alpha = 0.7f),
                            modifier = Modifier.size(14.dp)
                        )
                        if (copiedHandle) {
                            Text(
                                text = stringResource(R.string.profile_copied),
                                fontSize = 12.sp,
                                color = TelefamCrimsonBright,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    if (session.bio.isNotBlank() || countryItem != null) {
                        Spacer(modifier = Modifier.height(10.dp))
                        val isLongBio = session.bio.length > 105 || session.bio.count { it == '\n' } >= 3
                        Row(
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "\u275D",
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Black,
                                color = palette.textPrimary
                            )
                            if (countryItem != null) {
                                Text(
                                    text = countryItem.flag,
                                    fontSize = 18.sp
                                )
                            }
                            if (session.bio.isNotBlank()) {
                                Column {
                                    Text(
                                        text = session.bio,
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
                                                .clip(RoundedCornerShape(6.dp))
                                                .clickable(role = Role.Button) { bioExpanded = !bioExpanded }
                                                .padding(vertical = 2.dp)
                                                .testTag("owner_bio_read_more")
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))

                // Stats (Followers / Following / Subscribers) + Crimson Share Profile button
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable(role = Role.Button) {
                                    onOpenConnections(session.userId, "followers", true)
                                }
                                .padding(horizontal = 4.dp, vertical = 4.dp)
                                .testTag("owner_followers_stat")
                        ) {
                            Text(
                                text = session.followersCount.toString(),
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Bold,
                                color = palette.textPrimary
                            )
                            Text(
                                text = stringResource(R.string.profile_followers),
                                fontSize = 11.sp,
                                color = palette.textSecondary,
                                maxLines = 1
                            )
                        }

                        VerticalDivider(
                            modifier = Modifier.height(26.dp),
                            thickness = 1.dp,
                            color = palette.divider
                        )

                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable(role = Role.Button) {
                                    onOpenConnections(session.userId, "following", true)
                                }
                                .padding(horizontal = 4.dp, vertical = 4.dp)
                                .testTag("owner_following_stat")
                        ) {
                            Text(
                                text = session.followingCount.toString(),
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Bold,
                                color = palette.textPrimary
                            )
                            Text(
                                text = stringResource(R.string.profile_following),
                                fontSize = 11.sp,
                                color = palette.textSecondary,
                                maxLines = 1
                            )
                        }

                        VerticalDivider(
                            modifier = Modifier.height(26.dp),
                            thickness = 1.dp,
                            color = palette.divider
                        )

                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable(role = Role.Button) {
                                    onOpenConnections(session.userId, "subscribers", true)
                                }
                                .padding(horizontal = 4.dp, vertical = 4.dp)
                                .testTag("owner_subscribers_stat")
                        ) {
                            Text(
                                text = session.subscribersCount.toString(),
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Bold,
                                color = palette.textPrimary
                            )
                            Text(
                                text = stringResource(R.string.profile_subscribers),
                                fontSize = 11.sp,
                                color = palette.textSecondary,
                                maxLines = 1
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    Button(
                        onClick = onOpenShareProfile,
                        shape = RoundedCornerShape(50),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = TelefamCrimson,
                            contentColor = TelefamWhite
                        ),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                        modifier = Modifier
                            .height(42.dp)
                            .testTag("share_profile_button")
                    ) {
                        Icon(
                            imageVector = LucideIcons.Share2,
                            contentDescription = null,
                            tint = TelefamWhite,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.profile_share),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }
                }

                Spacer(modifier = Modifier.height(22.dp))

                // Profile Content Tabs Row: Posts | Reposts | Locked | Saved
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ProfileTabPill(
                        label = stringResource(R.string.profile_tab_posts),
                        icon = LucideIcons.LayoutGrid,
                        selected = uiState.profileTab == ProfileContentTab.POSTS,
                        onClick = { onSelectProfileTab(ProfileContentTab.POSTS) },
                        testTag = "profile_tab_posts"
                    )
                    ProfileTabPill(
                        label = stringResource(R.string.profile_tab_reposts),
                        icon = LucideIcons.Repeat2,
                        selected = uiState.profileTab == ProfileContentTab.REPOSTS,
                        onClick = { onSelectProfileTab(ProfileContentTab.REPOSTS) },
                        testTag = "profile_tab_reposts"
                    )
                    ProfileTabPill(
                        label = stringResource(R.string.profile_tab_locked),
                        icon = LucideIcons.Lock,
                        selected = uiState.profileTab == ProfileContentTab.LOCKED,
                        onClick = { onSelectProfileTab(ProfileContentTab.LOCKED) },
                        testTag = "profile_tab_locked"
                    )
                    ProfileTabPill(
                        label = stringResource(R.string.profile_tab_saved),
                        icon = LucideIcons.Bookmark,
                        selected = uiState.profileTab == ProfileContentTab.SAVED,
                        onClick = { onSelectProfileTab(ProfileContentTab.SAVED) },
                        testTag = "profile_tab_saved"
                    )
                }

                Spacer(modifier = Modifier.height(18.dp))

                // Coming soon content card matching screenshot
                val (tabTitle, tabIcon) = when (uiState.profileTab) {
                    ProfileContentTab.POSTS -> stringResource(R.string.profile_tab_posts) to LucideIcons.LayoutGrid
                    ProfileContentTab.REPOSTS -> stringResource(R.string.profile_tab_reposts) to LucideIcons.Repeat2
                    ProfileContentTab.LOCKED -> stringResource(R.string.profile_tab_locked) to LucideIcons.Lock
                    ProfileContentTab.SAVED -> stringResource(R.string.profile_tab_saved) to LucideIcons.Bookmark
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp)
                        .clip(RoundedCornerShape(22.dp))
                        .background(palette.cardBackground)
                        .border(1.dp, palette.cardBorder, RoundedCornerShape(22.dp))
                        .padding(vertical = 34.dp, horizontal = 24.dp)
                        .testTag("profile_tab_coming_soon"),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .size(58.dp)
                            .clip(CircleShape)
                            .background(TelefamCrimsonBright.copy(alpha = 0.12f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = tabIcon,
                            contentDescription = tabTitle,
                            tint = TelefamCrimsonBright,
                            modifier = Modifier.size(26.dp)
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Text(
                        text = tabTitle,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.textPrimary
                    )

                    Spacer(modifier = Modifier.height(4.dp))

                    Text(
                        text = stringResource(R.string.coming_soon),
                        fontSize = 14.sp,
                        color = palette.textSecondary
                    )

                    if (uiState.isNetworkUnreachable) {
                        Spacer(modifier = Modifier.height(14.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = LucideIcons.WifiOff,
                                contentDescription = stringResource(R.string.no_internet_banner),
                                tint = palette.textSecondary,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = stringResource(R.string.no_internet_banner),
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.textSecondary
                            )
                        }
                    }

                    if (!uiState.profileErrorMessage.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = uiState.profileErrorMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = TelefamCrimsonBright
                        )
                    }
                }
            }
        }

        if (uiState.isProcessingMedia) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0x66000000)),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = TelefamCrimsonBright)
            }
        }
    }

    // Cover Manager Bottom Sheet (up to 5 cropped images)
    if (uiState.showCoverManager) {
        CoverManagerSheet(
            covers = covers,
            coilLoader = coilLoader,
            onAddCover = {
                coverPicker.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
            },
            onDeleteCover = onDeleteCover,
            onDismiss = onDismissCoverManager
        )
    }

    if (showFullAvatar) {
        FullScreenAvatarViewerDialog(
            displayName = displayName,
            avatarUrl = session.avatarUrl,
            localAvatarPath = session.localAvatarPath,
            imageLoader = coilLoader,
            onDismiss = { showFullAvatar = false }
        )
    }

    if (uiState.connectionsModalKind != null && uiState.publicProfileStack.isEmpty()) {
        ConnectionsListSheet(
            kind = uiState.connectionsModalKind,
            users = uiState.connectionsUsers,
            privacyRestricted = uiState.connectionsPrivacyRestricted,
            isLoading = uiState.isConnectionsLoading,
            togglingUserIds = uiState.togglingFollowUserIds,
            imageLoader = coilLoader,
            onToggleFollow = onToggleFollowConnection,
            onSelectUser = onOpenMemberProfile,
            onDismiss = onCloseConnections
        )
    }
}

@Composable
private fun ProfileTabPill(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    val palette = LocalTelefamPalette.current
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
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = if (selected) TelefamWhite else palette.textPrimary,
            maxLines = 1
        )
    }
}

@Composable
private fun DefaultProfileCoverArtwork(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height

        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(
                    Color(0xFFB30812),
                    Color(0xFFE05D1F),
                    Color(0xFFF3B34C)
                )
            )
        )

        val sunCenter = Offset(w * 0.46f, h * 0.56f)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color(0xAAFFE694), Color.Transparent),
                center = sunCenter,
                radius = w * 0.42f
            ),
            radius = w * 0.42f,
            center = sunCenter
        )

        val ridgeBack = Path().apply {
            moveTo(0f, h * 0.72f)
            lineTo(w * 0.28f, h * 0.46f)
            lineTo(w * 0.52f, h * 0.63f)
            lineTo(w * 0.80f, h * 0.36f)
            lineTo(w, h * 0.55f)
            lineTo(w, h)
            lineTo(0f, h)
            close()
        }
        drawPath(ridgeBack, color = Color(0xFF4A3D40))

        val ridgeFront = Path().apply {
            moveTo(0f, h * 0.88f)
            lineTo(w * 0.25f, h * 0.65f)
            lineTo(w * 0.56f, h * 0.78f)
            lineTo(w * 0.88f, h * 0.52f)
            lineTo(w, h * 0.68f)
            lineTo(w, h)
            lineTo(0f, h)
            close()
        }
        drawPath(ridgeFront, color = Color(0xFF1B1C28))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CoverManagerSheet(
    covers: List<CachedCoverImage>,
    coilLoader: ImageLoader,
    onAddCover: () -> Unit,
    onDeleteCover: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalTelefamPalette.current
    val context = LocalContext.current

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = palette.cardBackground,
        contentColor = palette.textPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "${stringResource(R.string.cover_gallery_title)} (${covers.size}/5)",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = palette.textPrimary
                )
                Text(
                    text = stringResource(R.string.media_limit_10mb),
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 11.sp,
                    color = palette.textSecondary
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            if (covers.isNotEmpty()) {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(covers, key = { it.id }) { cover ->
                        val src: Any = when {
                            cover.localPath.isNotBlank() && File(cover.localPath).exists() -> File(cover.localPath)
                            else -> cover.remoteUrl
                        }
                        Box(
                            modifier = Modifier
                                .size(width = 180.dp, height = 104.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .border(1.dp, palette.cardBorder, RoundedCornerShape(16.dp))
                        ) {
                            AsyncImage(
                                model = ImageRequest.Builder(context)
                                    .data(src)
                                    .crossfade(true)
                                    .build(),
                                imageLoader = coilLoader,
                                contentDescription = stringResource(R.string.cover_gallery_title),
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )

                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(6.dp)
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xCC101015))
                                    .clickable(role = Role.Button) { onDeleteCover(cover.id) }
                                    .testTag("delete_cover_${cover.id}"),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = LucideIcons.Trash2,
                                    contentDescription = stringResource(R.string.cd_delete),
                                    tint = TelefamWhite,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
            }

            Button(
                onClick = onAddCover,
                enabled = covers.size < 5,
                shape = RoundedCornerShape(50),
                colors = ButtonDefaults.buttonColors(
                    containerColor = TelefamCrimsonBright,
                    contentColor = TelefamWhite
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("add_cover_photo_button")
            ) {
                Icon(
                    imageVector = LucideIcons.ImagePlus,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.cover_add_photo),
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}
