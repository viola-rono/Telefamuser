package com.developersforrum.company.app.ui.post

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.ImageLoader
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.developersforrum.company.app.R
import com.developersforrum.company.app.ui.auth.AuthUiState
import com.developersforrum.company.app.ui.icons.LucideIcons
import com.developersforrum.company.app.ui.theme.JetBrainsMonoFamily
import com.developersforrum.company.app.ui.theme.LocalTelefamPalette
import com.developersforrum.company.app.ui.theme.PlusJakartaFamily
import com.developersforrum.company.app.ui.theme.TelefamCrimsonBright
import com.developersforrum.company.app.ui.theme.TelefamFriendsGreen
import com.developersforrum.company.app.ui.theme.TelefamWhite
import com.developersforrum.company.app.ui.theme.resolvePostFontFamily
import kotlinx.coroutines.delay
import okhttp3.OkHttpClient
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreatePostScreen(
    uiState: AuthUiState,
    authenticatedClient: OkHttpClient,
    onBack: () -> Unit,
    onPublishClick: () -> Unit,
    onOpenMediaReview: () -> Unit,
    onSelectAudience: (PostAudience) -> Unit,
    onTextChange: (String) -> Unit,
    onToggleBold: () -> Unit,
    onToggleItalic: () -> Unit,
    onToggleUnderline: () -> Unit,
    onCycleFontSize: () -> Unit,
    onSetFontSize: (Int) -> Unit,
    onSelectFont: (String) -> Unit,
    onSelectTextColor: (Color) -> Unit,
    onSelectBackground: (String) -> Unit,
    onPhotosPicked: (List<Uri>) -> Unit,
    onVideoPicked: (Uri) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalTelefamPalette.current
    val composer = uiState.postComposer
    val session = uiState.session
    val context = LocalContext.current
    val imageLoader = remember(authenticatedClient) {
        ImageLoader.Builder(context).okHttpClient(authenticatedClient).build()
    }

    var showAudienceMenu by remember { mutableStateOf(false) }
    var showColorStrip by remember { mutableStateOf(false) }
    var showAllBackgroundsSheet by remember { mutableStateOf(false) }
    var showFontsSheet by remember { mutableStateOf(false) }
    var isEditorFocused by remember { mutableStateOf(false) }

    val multiPhotoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(PostComposerCatalog.MAX_POST_PHOTOS)
    ) { uris ->
        if (uris.isNotEmpty()) onPhotosPicked(uris)
    }

    val videoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) onVideoPicked(uri)
    }

    // Worried autotype & backspace placeholder animation (pauses immediately when user starts typing)
    var typedPlaceholder by remember { mutableStateOf("") }
    var showBlinkingCursor by remember { mutableStateOf(true) }
    var promptIndex by remember { mutableIntStateOf(0) }

    LaunchedEffect(composer.text.isEmpty(), isEditorFocused) {
        if (composer.text.isNotEmpty()) {
            typedPlaceholder = ""
            return@LaunchedEffect
        }
        while (composer.text.isEmpty()) {
            val target = PostComposerCatalog.worriedAutotypePrompts[promptIndex % PostComposerCatalog.worriedAutotypePrompts.size]
            // Type forward with slight nervous rhythm
            for (i in 1..target.length) {
                if (composer.text.isNotEmpty()) break
                typedPlaceholder = target.substring(0, i)
                val ch = target[i - 1]
                delay(if (ch == '.' || ch == ',') 130L else 42L)
            }
            if (composer.text.isNotEmpty()) break
            delay(1300L)
            // Hesitate and backspace worriedly
            val partialStop = (target.length * 0.35f).toInt()
            for (i in target.length - 1 downTo 0) {
                if (composer.text.isNotEmpty()) break
                typedPlaceholder = target.substring(0, i)
                if (i == partialStop) delay(360L) else delay(22L)
            }
            delay(280L)
            promptIndex = (promptIndex + 1) % PostComposerCatalog.worriedAutotypePrompts.size
        }
    }

    LaunchedEffect(composer.text.isEmpty()) {
        if (composer.text.isNotEmpty()) return@LaunchedEffect
        while (composer.text.isEmpty()) {
            showBlinkingCursor = !showBlinkingCursor
            delay(480L)
        }
    }

    val hasMedia = composer.photos.isNotEmpty() || composer.video != null
    val activeBgPreset = if (!hasMedia) PostComposerCatalog.findBackground(composer.backgroundId) else null
    val canPost = (composer.text.isNotBlank() || hasMedia) && !composer.isPreparingMedia

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(palette.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .padding(horizontal = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Top Bar matching reference: Crimson < | Telefam | Crimson Post pill
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 600.dp)
                .padding(top = 8.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .clickable(role = Role.Button, onClick = onBack)
                        .testTag("create_post_back_button"),
                    contentAlignment = Alignment.CenterStart
                ) {
                    Icon(
                        imageVector = LucideIcons.ChevronLeft,
                        contentDescription = stringResource(R.string.cd_back),
                        tint = TelefamCrimsonBright,
                        modifier = Modifier.size(28.dp)
                    )
                }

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
                    fontSize = 26.sp,
                    letterSpacing = (-0.6).sp
                )
            }

            Box(
                modifier = Modifier
                    .height(42.dp)
                    .clip(CircleShape)
                    .background(
                        if (canPost) TelefamCrimsonBright else TelefamCrimsonBright.copy(alpha = 0.42f)
                    )
                    .clickable(
                        enabled = canPost,
                        role = Role.Button,
                        onClick = {
                            if (hasMedia) onOpenMediaReview() else onPublishClick()
                        }
                    )
                    .padding(horizontal = 24.dp)
                    .testTag("create_post_submit_button"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stringResource(if (hasMedia) R.string.post_next_cta else R.string.post_publish_cta),
                    color = TelefamWhite,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp
                )
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .widthIn(max = 600.dp)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Screen Title ("Create Post")
            Text(
                text = stringResource(R.string.post_create_title),
                fontFamily = PlusJakartaFamily,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 27.sp,
                color = palette.textPrimary,
                modifier = Modifier.padding(top = 2.dp)
            )

            // Author + Online Dot + Display Name (NO verification badge) + Privacy Selector
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(modifier = Modifier.size(48.dp)) {
                    val avatarFile = session?.localAvatarPath?.takeIf { it.isNotBlank() }?.let(::File)?.takeIf { it.exists() }
                    val avatarModel: Any? = avatarFile ?: session?.avatarUrl?.takeIf { it.isNotBlank() }
                    if (avatarModel != null) {
                        AsyncImage(
                            model = ImageRequest.Builder(context).data(avatarModel).crossfade(true).build(),
                            imageLoader = imageLoader,
                            contentDescription = session?.displayName ?: stringResource(R.string.nav_profile),
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(CircleShape)
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(CircleShape)
                                .background(TelefamCrimsonBright),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = (session?.displayName?.firstOrNull() ?: 'T').uppercaseChar().toString(),
                                color = TelefamWhite,
                                fontWeight = FontWeight.Bold,
                                fontSize = 18.sp
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .size(13.dp)
                            .clip(CircleShape)
                            .background(TelefamFriendsGreen)
                            .border(2.dp, palette.background, CircleShape)
                    )
                }

                Text(
                    text = session?.displayName?.ifBlank { "telefamuser" } ?: "telefamuser",
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 16.sp,
                    color = palette.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )

                // Audience / Privacy Pill
                Box {
                    Row(
                        modifier = Modifier
                            .height(38.dp)
                            .clip(CircleShape)
                            .background(palette.inputBackground)
                            .border(1.dp, palette.inputBorder, CircleShape)
                            .clickable(role = Role.Button) { showAudienceMenu = true }
                            .padding(horizontal = 12.dp)
                            .testTag("post_audience_selector"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = LucideIcons.Globe,
                            contentDescription = null,
                            tint = palette.textPrimary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = stringResource(composer.audience.labelResId),
                            color = palette.textPrimary,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Icon(
                            imageVector = LucideIcons.ChevronDown,
                            contentDescription = null,
                            tint = palette.textSecondary,
                            modifier = Modifier.size(15.dp)
                        )
                    }

                    DropdownMenu(
                        expanded = showAudienceMenu,
                        onDismissRequest = { showAudienceMenu = false },
                        modifier = Modifier.background(palette.cardBackground)
                    ) {
                        PostAudience.entries.forEach { aud ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = stringResource(aud.labelResId),
                                        color = if (composer.audience == aud) TelefamCrimsonBright else palette.textPrimary,
                                        fontWeight = if (composer.audience == aud) FontWeight.Bold else FontWeight.Medium
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = LucideIcons.Globe,
                                        contentDescription = null,
                                        tint = if (composer.audience == aud) TelefamCrimsonBright else palette.textSecondary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                },
                                trailingIcon = {
                                    if (composer.audience == aud) {
                                        Icon(
                                            imageVector = LucideIcons.Check,
                                            contentDescription = null,
                                            tint = TelefamCrimsonBright,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                },
                                onClick = {
                                    onSelectAudience(aud)
                                    showAudienceMenu = false
                                }
                            )
                        }
                    }
                }
            }

            // Rounded Post Editor Card with Background Artwork, Worried Autotype & Formatting Bar
            val activeFontFamily = remember(composer.fontId) { resolvePostFontFamily(composer.fontId) }
            val resolvedTextColor = remember(composer.textColorHex, activeBgPreset, palette.textPrimary) {
                if (activeBgPreset != null) {
                    parseHexColor(composer.textColorHex, Color.White)
                } else {
                    if (composer.textColorHex.equals("#FFFFFF", true) && !palette.isDark) {
                        palette.textPrimary
                    } else {
                        parseHexColor(composer.textColorHex, palette.textPrimary)
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 248.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(palette.cardBackground)
                    .border(1.dp, palette.cardBorder, RoundedCornerShape(18.dp))
            ) {
                if (activeBgPreset != null) {
                    PostBackgroundArtwork(
                        preset = activeBgPreset,
                        modifier = Modifier.matchParentSize()
                    )
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 248.dp)
                        .padding(14.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    // Editor Surface
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 165.dp)
                            .padding(horizontal = 4.dp, vertical = 6.dp),
                        contentAlignment = if (activeBgPreset != null) Alignment.Center else Alignment.TopStart
                    ) {
                        if (composer.text.isEmpty()) {
                            val hintTextColor = if (activeBgPreset != null) {
                                Color.White.copy(alpha = 0.78f)
                            } else {
                                palette.textSecondary
                            }
                            Text(
                                text = buildAnnotatedString {
                                    withStyle(SpanStyle(color = hintTextColor)) {
                                        append(typedPlaceholder)
                                    }
                                    if (showBlinkingCursor) {
                                        withStyle(SpanStyle(color = TelefamCrimsonBright, fontWeight = FontWeight.Light)) {
                                            append("|")
                                        }
                                    }
                                },
                                fontFamily = activeFontFamily,
                                fontSize = composer.fontSizeSp.sp,
                                lineHeight = (composer.fontSizeSp + 7).sp,
                                textAlign = if (activeBgPreset != null) TextAlign.Center else TextAlign.Start,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("post_worried_placeholder")
                            )
                        }

                        BasicTextField(
                            value = composer.text,
                            onValueChange = onTextChange,
                            textStyle = TextStyle(
                                color = resolvedTextColor,
                                fontFamily = activeFontFamily,
                                fontSize = composer.fontSizeSp.sp,
                                lineHeight = (composer.fontSizeSp + 7).sp,
                                fontWeight = if (composer.isBold || activeBgPreset != null) FontWeight.Bold else FontWeight.Normal,
                                fontStyle = if (composer.isItalic) FontStyle.Italic else FontStyle.Normal,
                                textDecoration = if (composer.isUnderline) TextDecoration.Underline else TextDecoration.None,
                                textAlign = if (activeBgPreset != null) TextAlign.Center else TextAlign.Start
                            ),
                            cursorBrush = SolidColor(TelefamCrimsonBright),
                            modifier = Modifier
                                .fillMaxWidth()
                                .onFocusChanged { isEditorFocused = it.isFocused }
                                .testTag("post_text_editor")
                        )
                    }

                    // Inline Text Color Picker Row (toggled by palette icon)
                    AnimatedVisibility(visible = showColorStrip) {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            contentPadding = PaddingValues(vertical = 8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            items(PostComposerCatalog.textColors) { c ->
                                val isSelected = composer.textColorHex.equals(c.toHexRgb(), ignoreCase = true)
                                Box(
                                    modifier = Modifier
                                        .size(30.dp)
                                        .clip(CircleShape)
                                        .background(c)
                                        .border(
                                            width = if (isSelected) 2.5.dp else 1.dp,
                                            color = if (isSelected) TelefamCrimsonBright else Color.White.copy(alpha = 0.55f),
                                            shape = CircleShape
                                        )
                                        .clickable { onSelectTextColor(c) }
                                )
                            }
                        }
                    }

                    // Editor Bottom Formatting + 15 Background Thumbnails Bar
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(
                                if (activeBgPreset != null) Color.Black.copy(alpha = 0.45f)
                                else Color.Transparent
                            )
                            .padding(horizontal = 4.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FormatToggleChip(
                            label = "B",
                            isBold = true,
                            isActive = composer.isBold,
                            onClick = onToggleBold,
                            modifier = Modifier.testTag("format_bold_btn")
                        )
                        FormatToggleChip(
                            label = "I",
                            isItalic = true,
                            isActive = composer.isItalic,
                            onClick = onToggleItalic,
                            modifier = Modifier.testTag("format_italic_btn")
                        )
                        FormatToggleChip(
                            label = "U",
                            isUnderline = true,
                            isActive = composer.isUnderline,
                            onClick = onToggleUnderline,
                            modifier = Modifier.testTag("format_underline_btn")
                        )
                        FormatToggleChip(
                            label = "Aa",
                            isActive = composer.fontSizeSp != 20,
                            onClick = onCycleFontSize,
                            modifier = Modifier.testTag("format_size_btn")
                        )

                        // Palette Color Picker Trigger
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(palette.inputBackground.copy(alpha = 0.85f))
                                .border(
                                    1.dp,
                                    if (showColorStrip) TelefamCrimsonBright else palette.inputBorder,
                                    RoundedCornerShape(10.dp)
                                )
                                .clickable(role = Role.Button) { showColorStrip = !showColorStrip }
                                .testTag("format_color_btn"),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = LucideIcons.Palette,
                                contentDescription = stringResource(R.string.cd_text_color),
                                tint = palette.textPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                        }

                        // Scrollable 15 Background Thumbnails
                        val bgLockedByChars = composer.text.length > PostComposerCatalog.BACKGROUND_CHAR_LIMIT || hasMedia
                        LazyRow(
                            modifier = Modifier
                                .weight(1f)
                                .alpha(if (bgLockedByChars) 0.42f else 1f),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            items(PostComposerCatalog.backgrounds, key = { it.id }) { preset ->
                                val selected = composer.backgroundId == preset.id && !hasMedia
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .border(
                                            width = if (selected) 2.dp else 1.dp,
                                            color = if (selected) TelefamCrimsonBright else palette.inputBorder,
                                            shape = RoundedCornerShape(10.dp)
                                        )
                                        .clickable(enabled = !bgLockedByChars) {
                                            onSelectBackground(preset.id)
                                        }
                                        .testTag("bg_swatch_${preset.id}")
                                ) {
                                    PostBackgroundArtwork(
                                        preset = preset,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                            }
                        }

                        // "..." All 15 Backgrounds Modal Sheet Trigger
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(palette.inputBackground.copy(alpha = 0.85f))
                                .border(1.dp, palette.inputBorder, RoundedCornerShape(10.dp))
                                .clickable(role = Role.Button) { showAllBackgroundsSheet = true }
                                .testTag("format_more_bg_btn"),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = LucideIcons.MoreHorizontal,
                                contentDescription = stringResource(R.string.cd_more_backgrounds),
                                tint = palette.textPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            // Loading / Media Error Banner
            if (composer.isPreparingMedia) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(palette.cardBackground)
                        .border(1.dp, palette.cardBorder, RoundedCornerShape(12.dp))
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    CircularProgressIndicator(
                        color = TelefamCrimsonBright,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            if (!composer.mediaErrorMessage.isNullOrBlank()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(TelefamCrimsonBright.copy(alpha = 0.14f))
                        .border(1.dp, TelefamCrimsonBright.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = composer.mediaErrorMessage,
                        color = palette.textPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            // Quick Media Attachment Pill (shown if user returned to composer after attaching photos/video)
            if (hasMedia) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(palette.cardBackground)
                        .border(1.dp, TelefamCrimsonBright.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                        .clickable(role = Role.Button, onClick = onOpenMediaReview)
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = if (composer.video != null) LucideIcons.PlayCircle else LucideIcons.Image,
                            contentDescription = null,
                            tint = TelefamCrimsonBright,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = if (composer.video != null) {
                                stringResource(R.string.post_add_video)
                            } else {
                                "${composer.photos.size} / ${PostComposerCatalog.MAX_POST_PHOTOS}"
                            },
                            color = palette.textPrimary,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 14.sp
                        )
                    }
                    Icon(
                        imageVector = LucideIcons.ChevronRight,
                        contentDescription = stringResource(R.string.post_media_preview_title),
                        tint = TelefamCrimsonBright,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            // Bottom 3 Action Cards matching reference screenshot: Add Photo | Add Video | Fonts
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ComposerActionCard(
                    label = stringResource(R.string.post_add_photo),
                    onClick = {
                        multiPhotoPicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("action_add_photo_btn")
                ) {
                    Icon(
                        imageVector = LucideIcons.Image,
                        contentDescription = stringResource(R.string.post_add_photo),
                        tint = palette.textPrimary,
                        modifier = Modifier.size(24.dp)
                    )
                }

                ComposerActionCard(
                    label = stringResource(R.string.post_add_video),
                    onClick = {
                        videoPicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                        )
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("action_add_video_btn")
                ) {
                    Icon(
                        imageVector = LucideIcons.PlayCircle,
                        contentDescription = stringResource(R.string.post_add_video),
                        tint = palette.textPrimary,
                        modifier = Modifier.size(24.dp)
                    )
                }

                ComposerActionCard(
                    label = stringResource(R.string.post_fonts),
                    onClick = { showFontsSheet = true },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("action_fonts_btn")
                ) {
                    Text(
                        text = "Aa",
                        color = TelefamCrimsonBright,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 22.sp,
                        lineHeight = 24.sp
                    )
                }
            }
        }
    }

    // 15 Backgrounds Modal Sheet
    if (showAllBackgroundsSheet) {
        ModalBottomSheet(
            onDismissRequest = { showAllBackgroundsSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = palette.cardBackground
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp)
                    .padding(bottom = 26.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.post_backgrounds_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = palette.textPrimary
                    )
                    Text(
                        text = "✕",
                        color = palette.textSecondary,
                        fontSize = 18.sp,
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable {
                                onSelectBackground("none")
                                showAllBackgroundsSheet = false
                            }
                            .padding(8.dp)
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                LazyVerticalGrid(
                    columns = GridCells.Fixed(5),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.heightIn(max = 320.dp)
                ) {
                    items(PostComposerCatalog.backgrounds, key = { it.id }) { preset ->
                        val selected = composer.backgroundId == preset.id
                        Box(
                            modifier = Modifier
                                .aspectRatio(1f)
                                .clip(RoundedCornerShape(14.dp))
                                .border(
                                    width = if (selected) 2.5.dp else 1.dp,
                                    color = if (selected) TelefamCrimsonBright else palette.inputBorder,
                                    shape = RoundedCornerShape(14.dp)
                                )
                                .clickable {
                                    onSelectBackground(preset.id)
                                    showAllBackgroundsSheet = false
                                }
                        ) {
                            PostBackgroundArtwork(preset = preset, modifier = Modifier.fillMaxSize())
                        }
                    }
                }
            }
        }
    }

    // 10 Fonts & Font Size Modal Sheet
    if (showFontsSheet) {
        ModalBottomSheet(
            onDismissRequest = { showFontsSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = palette.cardBackground
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.post_fonts_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = palette.textPrimary
                    )
                    Text(
                        text = "${composer.fontSizeSp} sp",
                        fontFamily = JetBrainsMonoFamily,
                        fontWeight = FontWeight.Bold,
                        color = TelefamCrimsonBright,
                        fontSize = 14.sp
                    )
                }

                Slider(
                    value = composer.fontSizeSp.toFloat(),
                    onValueChange = { onSetFontSize(it.toInt()) },
                    valueRange = 14f..32f,
                    colors = SliderDefaults.colors(
                        thumbColor = TelefamCrimsonBright,
                        activeTrackColor = TelefamCrimsonBright,
                        inactiveTrackColor = palette.inputBorder
                    )
                )

                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.heightIn(max = 340.dp)
                ) {
                    items(PostComposerCatalog.fonts, key = { it.id }) { fontOpt ->
                        val isSelected = composer.fontId == fontOpt.id
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(54.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(
                                    if (isSelected) TelefamCrimsonBright.copy(alpha = 0.14f)
                                    else palette.inputBackground
                                )
                                .border(
                                    width = if (isSelected) 1.5.dp else 1.dp,
                                    color = if (isSelected) TelefamCrimsonBright else palette.inputBorder,
                                    shape = RoundedCornerShape(14.dp)
                                )
                                .clickable {
                                    onSelectFont(fontOpt.id)
                                    showFontsSheet = false
                                }
                                .padding(horizontal = 14.dp),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            Text(
                                text = fontOpt.label,
                                fontFamily = fontOpt.family,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (isSelected) TelefamCrimsonBright else palette.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FormatToggleChip(
    label: String,
    isBold: Boolean = false,
    isItalic: Boolean = false,
    isUnderline: Boolean = false,
    isActive: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalTelefamPalette.current
    Box(
        modifier = modifier
            .height(38.dp)
            .widthIn(min = 36.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(
                if (isActive) TelefamCrimsonBright.copy(alpha = 0.18f)
                else palette.inputBackground.copy(alpha = 0.65f)
            )
            .border(
                width = 1.dp,
                color = if (isActive) TelefamCrimsonBright else palette.inputBorder,
                shape = RoundedCornerShape(10.dp)
            )
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 9.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (isActive) TelefamCrimsonBright else palette.textPrimary,
            fontFamily = if (isItalic) FontFamily.Serif else PlusJakartaFamily,
            fontWeight = if (isBold) FontWeight.ExtraBold else FontWeight.SemiBold,
            fontStyle = if (isItalic) FontStyle.Italic else FontStyle.Normal,
            textDecoration = if (isUnderline) TextDecoration.Underline else TextDecoration.None,
            fontSize = 15.sp
        )
    }
}

@Composable
private fun ComposerActionCard(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    iconContent: @Composable () -> Unit
) {
    val palette = LocalTelefamPalette.current
    Column(
        modifier = modifier
            .height(82.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(palette.cardBackground)
            .border(1.dp, palette.cardBorder, RoundedCornerShape(16.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        iconContent()
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = label,
            color = palette.textPrimary,
            fontWeight = FontWeight.Medium,
            fontSize = 13.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
