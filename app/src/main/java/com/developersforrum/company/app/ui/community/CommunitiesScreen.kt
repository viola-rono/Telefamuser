package com.developersforrum.company.app.ui.community

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.ImageLoader
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.developersforrum.company.app.R
import com.developersforrum.company.app.nativecore.FollowRelationshipState
import com.developersforrum.company.app.nativecore.NativeAuthEngine
import com.developersforrum.company.app.security.CachedCommunityMember
import com.developersforrum.company.app.ui.auth.AuthUiState
import com.developersforrum.company.app.ui.auth.CommunitySort
import com.developersforrum.company.app.ui.auth.CommunityTab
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
import okhttp3.OkHttpClient

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CommunitiesScreen(
    uiState: AuthUiState,
    authenticatedClient: OkHttpClient,
    onSelectCommunityTab: (CommunityTab) -> Unit,
    onSelectCommunitySort: (CommunitySort) -> Unit,
    onUpdateQuery: (String) -> Unit,
    onRefresh: () -> Unit,
    onToggleFollow: (CachedCommunityMember) -> Unit,
    onOpenProfile: (CachedCommunityMember) -> Unit,
    onDismissError: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalTelefamPalette.current
    val context = LocalContext.current
    val authedImageLoader = remember(authenticatedClient) {
        ImageLoader.Builder(context)
            .okHttpClient(authenticatedClient)
            .build()
    }
    var filterMenuExpanded by remember { mutableStateOf(false) }
    var sortHeaderExpanded by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(palette.background),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxSize()
        ) {
            // Top horizontal subtitle pills: All, Followers, Following, Groups, Channels
            CommunitySubtitleTabsRow(
                selectedTab = uiState.communityTab,
                onSelectTab = onSelectCommunityTab
            )

            Spacer(modifier = Modifier.height(10.dp))

            // Search bar + filter/sort icon button
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .clip(RoundedCornerShape(24.dp))
                        .background(palette.inputBackground)
                        .border(1.dp, palette.inputBorder, RoundedCornerShape(24.dp))
                        .padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = LucideIcons.Search,
                        contentDescription = stringResource(R.string.cd_search),
                        tint = palette.textSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Box(
                        modifier = Modifier.weight(1f),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        if (uiState.communityQuery.isEmpty()) {
                            Text(
                                text = stringResource(R.string.community_search_hint),
                                color = palette.textSecondary,
                                fontSize = 14.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        BasicTextField(
                            value = uiState.communityQuery,
                            onValueChange = onUpdateQuery,
                            singleLine = true,
                            textStyle = TextStyle(
                                fontFamily = PlusJakartaFamily,
                                fontSize = 14.sp,
                                color = palette.textPrimary
                            ),
                            cursorBrush = SolidColor(TelefamCrimsonBright),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("community_search_input")
                        )
                    }
                    if (uiState.communityQuery.isNotEmpty()) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .clickable(role = Role.Button, onClick = { onUpdateQuery("") })
                                .testTag("community_search_clear"),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = LucideIcons.X,
                                contentDescription = stringResource(R.string.cd_clear_search),
                                tint = palette.textSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }

                Box {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(palette.inputBackground)
                            .border(1.dp, palette.inputBorder, CircleShape)
                            .clickable(role = Role.Button, onClick = { filterMenuExpanded = true })
                            .testTag("community_filter_sort_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = LucideIcons.SlidersHorizontal,
                            contentDescription = stringResource(R.string.cd_filter_sort),
                            tint = palette.textPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    SortDropdownMenu(
                        expanded = filterMenuExpanded,
                        currentSort = uiState.communitySort,
                        onDismiss = { filterMenuExpanded = false },
                        onSelectSort = {
                            filterMenuExpanded = false
                            onSelectCommunitySort(it)
                        }
                    )
                }
            }

            if (uiState.communityTab == CommunityTab.GROUPS || uiState.communityTab == CommunityTab.CHANNELS) {
                CommunityComingSoonStage(
                    tab = uiState.communityTab,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                )
            } else {
                Spacer(modifier = Modifier.height(14.dp))

                // Section Header + Sort by dropdown
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stringResource(R.string.community_discover_people),
                        fontFamily = PlusJakartaFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp,
                        color = palette.textPrimary
                    )

                    Box {
                        val sortLabel = when (uiState.communitySort) {
                            CommunitySort.DEFAULT -> stringResource(R.string.community_sort_default)
                            CommunitySort.SUGGESTED -> stringResource(R.string.community_sort_suggested)
                            CommunitySort.FOLLOWERS -> stringResource(R.string.community_sort_followers)
                            CommunitySort.NEWEST -> stringResource(R.string.community_sort_newest)
                        }
                        Row(
                            modifier = Modifier
                                .height(48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable(role = Role.DropdownList, onClick = { sortHeaderExpanded = true })
                                .padding(horizontal = 8.dp)
                                .testTag("community_sort_trigger"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${stringResource(R.string.community_sort_by)} $sortLabel",
                                fontFamily = PlusJakartaFamily,
                                fontWeight = FontWeight.Medium,
                                fontSize = 13.sp,
                                color = palette.textSecondary
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Icon(
                                imageVector = LucideIcons.ChevronDown,
                                contentDescription = stringResource(R.string.cd_filter_sort),
                                tint = palette.textSecondary,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                        SortDropdownMenu(
                            expanded = sortHeaderExpanded,
                            currentSort = uiState.communitySort,
                            onDismiss = { sortHeaderExpanded = false },
                            onSelectSort = {
                                sortHeaderExpanded = false
                                onSelectCommunitySort(it)
                            }
                        )
                    }
                }

                // Inline banners for rate-limit/bot-risk or offline-with-cache state
                if (!uiState.communityErrorMessage.isNullOrBlank()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(TelefamCrimson.copy(alpha = 0.14f))
                            .border(1.dp, TelefamCrimson.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                            .clickable(role = Role.Button, onClick = onDismissError)
                            .padding(horizontal = 14.dp, vertical = 10.dp)
                            .testTag("community_error_banner"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = LucideIcons.ShieldCheck,
                                contentDescription = null,
                                tint = TelefamCrimsonBright,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = uiState.communityErrorMessage,
                                color = palette.textPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                        Icon(
                            imageVector = LucideIcons.X,
                            contentDescription = stringResource(R.string.cd_close),
                            tint = palette.textSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                } else if (uiState.isNetworkUnreachable && uiState.communityMembers.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp)
                            .testTag("community_offline_cached_banner"),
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
                            fontSize = 12.sp,
                            color = palette.textSecondary
                        )
                    }
                }

                PullToRefreshBox(
                    isRefreshing = uiState.isCommunityRefreshing,
                    onRefresh = onRefresh,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    when {
                        uiState.isCommunityLoading && uiState.communityMembers.isEmpty() -> {
                            CommunitySkeletonList(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .testTag("community_skeleton_list")
                            )
                        }
                        uiState.isNetworkUnreachable && uiState.communityMembers.isEmpty() -> {
                            CommunityNetworkErrorEmptyState(
                                onRetry = onRefresh,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .testTag("community_network_error_state")
                            )
                        }
                        uiState.communityMembers.isEmpty() -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(24.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = stringResource(R.string.community_empty),
                                    color = palette.textSecondary,
                                    fontSize = 15.sp
                                )
                            }
                        }
                        else -> {
                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .testTag("community_users_list"),
                                contentPadding = PaddingValues(top = 4.dp, bottom = 18.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                items(
                                    items = uiState.communityMembers,
                                    key = { it.userId }
                                ) { member ->
                                    CommunityUserRow(
                                        member = member,
                                        imageLoader = authedImageLoader,
                                        isToggling = uiState.togglingFollowUserIds.contains(member.userId),
                                        onOpenProfile = { onOpenProfile(member) },
                                        onToggleFollow = { onToggleFollow(member) }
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

@Composable
private fun CommunitySubtitleTabsRow(
    selectedTab: CommunityTab,
    onSelectTab: (CommunityTab) -> Unit
) {
    val scrollState = rememberScrollState()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(scrollState)
            .padding(horizontal = 16.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        SubtitleTabPill(
            label = stringResource(R.string.community_tab_all),
            icon = LucideIcons.Users,
            selected = selectedTab == CommunityTab.ALL,
            onClick = { onSelectTab(CommunityTab.ALL) },
            modifier = Modifier.testTag("community_tab_all")
        )
        SubtitleTabPill(
            label = stringResource(R.string.community_tab_followers),
            icon = LucideIcons.Star,
            selected = selectedTab == CommunityTab.FOLLOWERS,
            onClick = { onSelectTab(CommunityTab.FOLLOWERS) },
            modifier = Modifier.testTag("community_tab_followers")
        )
        SubtitleTabPill(
            label = stringResource(R.string.community_tab_following),
            icon = LucideIcons.UserPlus,
            selected = selectedTab == CommunityTab.FOLLOWING,
            onClick = { onSelectTab(CommunityTab.FOLLOWING) },
            modifier = Modifier.testTag("community_tab_following")
        )
        SubtitleTabPill(
            label = stringResource(R.string.community_tab_groups),
            icon = LucideIcons.Users,
            selected = selectedTab == CommunityTab.GROUPS,
            onClick = { onSelectTab(CommunityTab.GROUPS) },
            modifier = Modifier.testTag("community_tab_groups")
        )
        SubtitleTabPill(
            label = stringResource(R.string.community_tab_channels),
            icon = LucideIcons.Send,
            selected = selectedTab == CommunityTab.CHANNELS,
            onClick = { onSelectTab(CommunityTab.CHANNELS) },
            modifier = Modifier.testTag("community_tab_channels")
        )
    }
}

@Composable
private fun SubtitleTabPill(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalTelefamPalette.current
    val shape = RoundedCornerShape(14.dp)
    val bgBrush = if (selected) {
        Brush.verticalGradient(listOf(TelefamCrimsonBright, TelefamCrimson))
    } else {
        SolidColor(palette.inputBackground)
    }
    val borderColor = if (selected) TelefamCrimsonBright else palette.inputBorder
    val contentColor = if (selected) TelefamWhite else palette.textPrimary

    Column(
        modifier = modifier
            .height(60.dp)
            .clip(shape)
            .background(bgBrush, shape)
            .border(1.dp, borderColor, shape)
            .clickable(role = Role.Tab, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = contentColor,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = label,
            fontFamily = PlusJakartaFamily,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            fontSize = 12.sp,
            color = contentColor,
            maxLines = 1
        )
    }
}

@Composable
private fun SortDropdownMenu(
    expanded: Boolean,
    currentSort: CommunitySort,
    onDismiss: () -> Unit,
    onSelectSort: (CommunitySort) -> Unit
) {
    val palette = LocalTelefamPalette.current
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        modifier = Modifier.background(palette.surface)
    ) {
        SortMenuItem(
            label = stringResource(R.string.community_sort_default),
            selected = currentSort == CommunitySort.DEFAULT,
            onClick = { onSelectSort(CommunitySort.DEFAULT) }
        )
        SortMenuItem(
            label = stringResource(R.string.community_sort_suggested),
            selected = currentSort == CommunitySort.SUGGESTED,
            onClick = { onSelectSort(CommunitySort.SUGGESTED) }
        )
        SortMenuItem(
            label = stringResource(R.string.community_sort_followers),
            selected = currentSort == CommunitySort.FOLLOWERS,
            onClick = { onSelectSort(CommunitySort.FOLLOWERS) }
        )
        SortMenuItem(
            label = stringResource(R.string.community_sort_newest),
            selected = currentSort == CommunitySort.NEWEST,
            onClick = { onSelectSort(CommunitySort.NEWEST) }
        )
    }
}

@Composable
private fun SortMenuItem(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val palette = LocalTelefamPalette.current
    DropdownMenuItem(
        text = {
            Text(
                text = label,
                fontFamily = PlusJakartaFamily,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                color = if (selected) TelefamCrimsonBright else palette.textPrimary
            )
        },
        onClick = onClick
    )
}

/**
 * Clean backgroundless user row:
 * - No card background, no border
 * - Shows ONLY avatar, display name, and @username (no bio, no verification badge)
 * - Tapping avatar/name/handle opens the user's public profile
 */
@Composable
private fun CommunityUserRow(
    member: CachedCommunityMember,
    imageLoader: ImageLoader,
    isToggling: Boolean,
    onOpenProfile: () -> Unit,
    onToggleFollow: () -> Unit
) {
    val palette = LocalTelefamPalette.current
    val context = LocalContext.current
    val relState = remember(member.iFollow, member.followsMe) {
        NativeAuthEngine.resolveFollowState(member.iFollow, member.followsMe)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onOpenProfile)
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .testTag("community_user_row_${member.userId}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(
                    Brush.verticalGradient(
                        listOf(TelefamCrimsonBright, TelefamCrimsonDeep)
                    )
                ),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = member.displayName.firstOrNull()?.uppercase() ?: "T",
                color = TelefamWhite,
                fontFamily = PlusJakartaFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp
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
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(CircleShape)
                )
            }
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = member.displayName,
                fontFamily = PlusJakartaFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
                color = palette.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "@${member.username}",
                fontFamily = PlusJakartaFamily,
                fontWeight = FontWeight.Normal,
                fontSize = 13.sp,
                color = palette.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Spacer(modifier = Modifier.width(10.dp))

        FollowRelationshipButton(
            state = relState,
            isLoading = isToggling,
            onClick = onToggleFollow,
            modifier = Modifier.testTag("community_follow_btn_${member.userId}")
        )
    }
}

@Composable
private fun FollowRelationshipButton(
    state: FollowRelationshipState,
    isLoading: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalTelefamPalette.current
    val shape = RoundedCornerShape(12.dp)

    val (label, icon, brush, borderColor, textColor) = when (state) {
        FollowRelationshipState.NONE -> FollowButtonSpec(
            label = stringResource(R.string.community_follow),
            icon = LucideIcons.UserPlus,
            brush = Brush.verticalGradient(listOf(TelefamCrimsonBright, TelefamCrimson)),
            borderColor = TelefamCrimsonBright,
            textColor = TelefamWhite
        )
        FollowRelationshipState.FOLLOW_BACK -> FollowButtonSpec(
            label = stringResource(R.string.community_follow_back),
            icon = LucideIcons.UserPlus,
            brush = Brush.verticalGradient(listOf(TelefamCrimsonBright, TelefamCrimson)),
            borderColor = TelefamCrimsonBright,
            textColor = TelefamWhite
        )
        FollowRelationshipState.FOLLOWING -> FollowButtonSpec(
            label = stringResource(R.string.community_following),
            icon = LucideIcons.UserCheck,
            brush = SolidColor(palette.inputBackground),
            borderColor = palette.inputBorder,
            textColor = palette.textPrimary
        )
        FollowRelationshipState.FRIENDS -> FollowButtonSpec(
            label = stringResource(R.string.community_friends),
            icon = LucideIcons.UserCheck,
            brush = Brush.verticalGradient(listOf(TelefamFriendsGreen, TelefamFriendsGreenDeep)),
            borderColor = TelefamFriendsGreen,
            textColor = TelefamWhite
        )
    }

    Box(
        modifier = modifier
            .height(48.dp)
            .clickable(enabled = !isLoading, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier
                .height(38.dp)
                .clip(shape)
                .background(brush, shape)
                .border(1.dp, borderColor, shape)
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (isLoading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    color = textColor,
                    strokeWidth = 2.dp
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
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp,
                    color = textColor,
                    maxLines = 1
                )
            }
        }
    }
}

private data class FollowButtonSpec(
    val label: String,
    val icon: ImageVector,
    val brush: Brush,
    val borderColor: androidx.compose.ui.graphics.Color,
    val textColor: androidx.compose.ui.graphics.Color
)

@Composable
private fun CommunitySkeletonList(modifier: Modifier = Modifier) {
    val palette = LocalTelefamPalette.current
    val transition = rememberInfiniteTransition(label = "community_skeleton")
    val shimmerAlpha by transition.animateFloat(
        initialValue = 0.14f,
        targetValue = 0.34f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 850, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "skeleton_alpha"
    )
    val shimmerColor = palette.textSecondary.copy(alpha = shimmerAlpha)

    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(top = 4.dp, bottom = 16.dp)
    ) {
        items(7) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(shimmerColor)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.52f)
                            .height(15.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(shimmerColor)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.34f)
                            .height(12.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(shimmerColor)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Box(
                    modifier = Modifier
                        .width(96.dp)
                        .height(38.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(shimmerColor)
                )
            }
        }
    }
}

@Composable
private fun CommunityNetworkErrorEmptyState(
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalTelefamPalette.current
    Column(
        modifier = modifier.padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = LucideIcons.WifiOff,
            contentDescription = stringResource(R.string.no_internet_banner),
            tint = palette.textSecondary,
            modifier = Modifier.size(34.dp)
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = stringResource(R.string.no_internet_banner),
            fontFamily = PlusJakartaFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 15.sp,
            color = palette.textPrimary
        )
        Spacer(modifier = Modifier.height(14.dp))
        Row(
            modifier = Modifier
                .height(48.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(Brush.verticalGradient(listOf(TelefamCrimsonBright, TelefamCrimson)))
                .clickable(role = Role.Button, onClick = onRetry)
                .padding(horizontal = 20.dp)
                .testTag("community_retry_button"),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = LucideIcons.RefreshCw,
                contentDescription = stringResource(R.string.community_retry),
                tint = TelefamWhite,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = stringResource(R.string.community_retry),
                color = TelefamWhite,
                fontFamily = PlusJakartaFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 14.sp
            )
        }
    }
}

@Composable
private fun CommunityComingSoonStage(
    tab: CommunityTab,
    modifier: Modifier = Modifier
) {
    val palette = LocalTelefamPalette.current
    val (title, icon) = when (tab) {
        CommunityTab.GROUPS -> stringResource(R.string.community_tab_groups) to LucideIcons.Users
        CommunityTab.CHANNELS -> stringResource(R.string.community_tab_channels) to LucideIcons.Send
        else -> stringResource(R.string.nav_communities) to LucideIcons.Users
    }

    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 380.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(palette.cardBackground)
                .border(1.dp, palette.cardBorder, RoundedCornerShape(24.dp))
                .padding(horizontal = 24.dp, vertical = 30.dp)
                .testTag("community_coming_soon_card"),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(58.dp)
                    .clip(CircleShape)
                    .background(TelefamCrimsonBright.copy(alpha = 0.14f))
                    .border(1.dp, TelefamCrimsonBright.copy(alpha = 0.35f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = TelefamCrimsonBright,
                    modifier = Modifier.size(26.dp)
                )
            }
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = title,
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
        }
    }
}
