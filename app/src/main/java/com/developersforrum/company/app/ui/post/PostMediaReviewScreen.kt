package com.developersforrum.company.app.ui.post

import android.net.Uri
import android.widget.VideoView
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.developersforrum.company.app.R
import com.developersforrum.company.app.ui.auth.AuthUiState
import com.developersforrum.company.app.ui.icons.LucideIcons
import com.developersforrum.company.app.ui.theme.JetBrainsMonoFamily
import com.developersforrum.company.app.ui.theme.LocalTelefamPalette
import com.developersforrum.company.app.ui.theme.PlusJakartaFamily
import com.developersforrum.company.app.ui.theme.TelefamCrimsonBright
import com.developersforrum.company.app.ui.theme.TelefamWhite
import kotlinx.coroutines.delay
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PostMediaReviewScreen(
    uiState: AuthUiState,
    onBackToComposer: () -> Unit,
    onPublishClick: () -> Unit,
    onSelectPhotoIndex: (Int) -> Unit,
    onPhotoCaptionChange: (Int, String) -> Unit,
    onRemovePhoto: (Int) -> Unit,
    onAddMorePhotos: (List<Uri>) -> Unit,
    onTrimRangeChange: (Long, Long) -> Unit,
    onTrimFinished: () -> Unit,
    onSelectSuggestedThumb: (Int) -> Unit,
    onCustomThumbPicked: (Uri) -> Unit,
    onSubtitlePicked: (Uri) -> Unit,
    onRemoveVideo: () -> Unit,
    onDescriptionChange: (String) -> Unit,
    onHashtagInputChange: (String) -> Unit,
    onCommitHashtag: () -> Unit,
    onRemoveHashtag: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalTelefamPalette.current
    val composer = uiState.postComposer
    val context = LocalContext.current

    BackHandler(onBack = onBackToComposer)

    val remainingPhotoSlots = (PostComposerCatalog.MAX_POST_PHOTOS - composer.photos.size).coerceAtLeast(1)
    val morePhotosPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(remainingPhotoSlots)
    ) { uris ->
        if (uris.isNotEmpty()) onAddMorePhotos(uris)
    }

    val customThumbPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) onCustomThumbPicked(uri)
    }

    val subtitlePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) onSubtitlePicked(uri)
    }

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
        // Header: < Back | Preview | Crimson Post Pill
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
                        .clickable(role = Role.Button, onClick = onBackToComposer)
                        .testTag("media_review_back_btn"),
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
                    text = stringResource(R.string.post_media_preview_title),
                    fontFamily = PlusJakartaFamily,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 22.sp,
                    color = palette.textPrimary
                )
            }

            Box(
                modifier = Modifier
                    .height(42.dp)
                    .clip(CircleShape)
                    .background(TelefamCrimsonBright)
                    .clickable(role = Role.Button, onClick = onPublishClick)
                    .padding(horizontal = 24.dp)
                    .testTag("media_review_post_btn"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stringResource(R.string.post_publish_cta),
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
            // 1. Photos Review Section (up to 20 photos + per-photo captions)
            if (composer.photos.isNotEmpty()) {
                val activeIndex = composer.activePhotoIndex.coerceIn(0, composer.photos.lastIndex)
                val activePhoto = composer.photos[activeIndex]

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1.15f)
                        .clip(RoundedCornerShape(18.dp))
                        .background(palette.cardBackground)
                        .border(1.dp, palette.cardBorder, RoundedCornerShape(18.dp))
                ) {
                    AsyncImage(
                        model = ImageRequest.Builder(context)
                            .data(activePhoto.prepared.file)
                            .crossfade(true)
                            .build(),
                        contentDescription = activePhoto.caption.ifBlank { stringResource(R.string.post_add_photo) },
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )

                    // Top-left counter pill
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(12.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.68f))
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = "${activeIndex + 1} / ${composer.photos.size}",
                            fontFamily = JetBrainsMonoFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            color = TelefamWhite
                        )
                    }

                    // Top-right remove button
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(12.dp)
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.68f))
                            .clickable(role = Role.Button) { onRemovePhoto(activeIndex) }
                            .testTag("remove_photo_btn"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = LucideIcons.X,
                            contentDescription = stringResource(R.string.cd_delete),
                            tint = TelefamWhite,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                // Multi-photo Thumbnail Strip (up to 20 + Add More button)
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    itemsIndexed(composer.photos, key = { _, item -> item.localId }) { idx, item ->
                        val isSelected = idx == activeIndex
                        Box(
                            modifier = Modifier
                                .size(64.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .border(
                                    width = if (isSelected) 2.dp else 1.dp,
                                    color = if (isSelected) TelefamCrimsonBright else palette.inputBorder,
                                    shape = RoundedCornerShape(12.dp)
                                )
                                .clickable { onSelectPhotoIndex(idx) }
                        ) {
                            AsyncImage(
                                model = ImageRequest.Builder(context).data(item.prepared.file).build(),
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }

                    if (composer.photos.size < PostComposerCatalog.MAX_POST_PHOTOS) {
                        item(key = "add_more_photos") {
                            Box(
                                modifier = Modifier
                                    .size(64.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(palette.inputBackground)
                                    .border(1.dp, palette.inputBorder, RoundedCornerShape(12.dp))
                                    .clickable(role = Role.Button) {
                                        morePhotosPicker.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    }
                                    .testTag("add_more_photos_btn"),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = LucideIcons.Plus,
                                    contentDescription = stringResource(R.string.post_add_photo),
                                    tint = TelefamCrimsonBright,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }
                }

                // Per-photo caption input
                ReviewInputFieldCard(
                    value = activePhoto.caption,
                    onValueChange = { onPhotoCaptionChange(activeIndex, it) },
                    placeholder = stringResource(R.string.post_photo_caption_hint),
                    singleLine = true,
                    modifier = Modifier.testTag("photo_caption_input")
                )
            }

            // 2. Video Preview, Trimmer & Thumbnail Selector (<= 200 MB)
            val video = composer.video
            if (video != null) {
                var isPlaying by remember(video.localId) { mutableStateOf(false) }
                var videoViewRef by remember(video.localId) { mutableStateOf<VideoView?>(null) }
                var currentPositionMs by remember(video.localId) { mutableLongStateOf(video.trimStartMs) }

                DisposableEffect(video.localId) {
                    onDispose {
                        runCatching { videoViewRef?.stopPlayback() }
                    }
                }

                LaunchedEffect(isPlaying, video.trimStartMs, video.trimEndMs) {
                    while (isPlaying) {
                        val vv = videoViewRef
                        if (vv != null && vv.isPlaying) {
                            val pos = vv.currentPosition.toLong()
                            currentPositionMs = pos
                            if (pos >= video.trimEndMs) {
                                vv.seekTo(video.trimStartMs.toInt())
                            }
                        }
                        delay(150L)
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 10f)
                        .clip(RoundedCornerShape(18.dp))
                        .background(Color.Black)
                        .border(1.dp, palette.cardBorder, RoundedCornerShape(18.dp))
                ) {
                    AndroidView(
                        factory = { ctx ->
                            VideoView(ctx).apply {
                                setVideoURI(video.uri)
                                setOnPreparedListener { mp ->
                                    mp.isLooping = false
                                    seekTo(video.trimStartMs.toInt())
                                }
                                setOnCompletionListener {
                                    isPlaying = false
                                    seekTo(video.trimStartMs.toInt())
                                }
                                videoViewRef = this
                            }
                        },
                        modifier = Modifier.fillMaxSize()
                    )

                    // Play / Pause center button
                    Box(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .size(56.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.62f))
                            .border(1.5.dp, TelefamWhite.copy(alpha = 0.7f), CircleShape)
                            .clickable(role = Role.Button) {
                                val vv = videoViewRef ?: return@clickable
                                if (vv.isPlaying) {
                                    vv.pause()
                                    isPlaying = false
                                } else {
                                    if (vv.currentPosition < video.trimStartMs || vv.currentPosition >= video.trimEndMs) {
                                        vv.seekTo(video.trimStartMs.toInt())
                                    }
                                    vv.start()
                                    isPlaying = true
                                }
                            }
                            .testTag("video_play_pause_btn"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isPlaying) LucideIcons.Pause else LucideIcons.Play,
                            contentDescription = stringResource(R.string.cd_play_pause),
                            tint = TelefamWhite,
                            modifier = Modifier.size(26.dp)
                        )
                    }

                    // Bottom duration & size pill
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(12.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.68f))
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    ) {
                        val sizeMb = video.byteSize.toDouble() / (1024.0 * 1024.0)
                        Text(
                            text = "${formatDurationMs(currentPositionMs)} / ${formatDurationMs(video.durationMs)} • ${String.format(Locale.US, "%.1f", sizeMb)} MB",
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = TelefamWhite
                        )
                    }

                    // Remove video button
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(12.dp)
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.68f))
                            .clickable(role = Role.Button, onClick = onRemoveVideo)
                            .testTag("remove_video_btn"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = LucideIcons.X,
                            contentDescription = stringResource(R.string.cd_delete),
                            tint = TelefamWhite,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                // Video Trimmer Card
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(palette.cardBackground)
                        .border(1.dp, palette.cardBorder, RoundedCornerShape(16.dp))
                        .padding(horizontal = 14.dp, vertical = 12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = LucideIcons.Scissors,
                                contentDescription = stringResource(R.string.post_trim_title),
                                tint = TelefamCrimsonBright,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = stringResource(R.string.post_trim_title),
                                color = palette.textPrimary,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 14.sp
                            )
                        }
                        Text(
                            text = "${formatDurationMs(video.trimStartMs)} – ${formatDurationMs(video.trimEndMs)}",
                            fontFamily = JetBrainsMonoFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.5.sp,
                            color = TelefamCrimsonBright
                        )
                    }

                    RangeSlider(
                        value = video.trimStartMs.toFloat()..video.trimEndMs.toFloat(),
                        onValueChange = { range ->
                            onTrimRangeChange(range.start.toLong(), range.endInclusive.toLong())
                            videoViewRef?.seekTo(range.start.toInt())
                        },
                        onValueChangeFinished = onTrimFinished,
                        valueRange = 0f..video.durationMs.toFloat().coerceAtLeast(1000f),
                        colors = SliderDefaults.colors(
                            thumbColor = TelefamCrimsonBright,
                            activeTrackColor = TelefamCrimsonBright,
                            inactiveTrackColor = palette.inputBorder
                        ),
                        modifier = Modifier.testTag("video_trim_slider")
                    )
                }

                // Suggested Video Thumbnails + Custom Upload
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(palette.cardBackground)
                        .border(1.dp, palette.cardBorder, RoundedCornerShape(16.dp))
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.post_thumbnails_title),
                            color = palette.textPrimary,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 14.sp
                        )
                        // Optional Subtitles (.vtt / .srt) chip
                        Row(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(
                                    if (video.subtitleFile != null) TelefamCrimsonBright.copy(alpha = 0.16f)
                                    else palette.inputBackground
                                )
                                .border(
                                    1.dp,
                                    if (video.subtitleFile != null) TelefamCrimsonBright else palette.inputBorder,
                                    CircleShape
                                )
                                .clickable(role = Role.Button) { subtitlePicker.launch("*/*") }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                                .testTag("attach_subtitle_btn"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = LucideIcons.Subtitles,
                                contentDescription = stringResource(R.string.post_subtitles_attach),
                                tint = if (video.subtitleFile != null) TelefamCrimsonBright else palette.textSecondary,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = video.subtitleExt?.uppercase() ?: stringResource(R.string.post_subtitles_attach),
                                color = if (video.subtitleFile != null) TelefamCrimsonBright else palette.textSecondary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }

                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Custom upload tile first
                        item(key = "custom_thumb_upload") {
                            val hasCustom = video.customThumbBitmap != null
                            Box(
                                modifier = Modifier
                                    .width(84.dp)
                                    .height(54.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(palette.inputBackground)
                                    .border(
                                        width = if (hasCustom) 2.dp else 1.dp,
                                        color = if (hasCustom) TelefamCrimsonBright else palette.inputBorder,
                                        shape = RoundedCornerShape(10.dp)
                                    )
                                    .clickable(role = Role.Button) {
                                        customThumbPicker.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    }
                                    .testTag("custom_thumb_upload_btn"),
                                contentAlignment = Alignment.Center
                            ) {
                                if (video.customThumbBitmap != null) {
                                    Image(
                                        bitmap = video.customThumbBitmap.asImageBitmap(),
                                        contentDescription = stringResource(R.string.post_custom_thumbnail),
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                } else {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Icon(
                                            imageVector = LucideIcons.ImagePlus,
                                            contentDescription = stringResource(R.string.post_custom_thumbnail),
                                            tint = TelefamCrimsonBright,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text(
                                            text = stringResource(R.string.post_custom_thumbnail),
                                            fontSize = 10.sp,
                                            color = palette.textSecondary,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }

                        // Auto-suggested video frames
                        itemsIndexed(video.suggestedThumbnails) { idx, bmp ->
                            val selected = video.customThumbBitmap == null && video.selectedThumbIndex == idx
                            Box(
                                modifier = Modifier
                                    .width(84.dp)
                                    .height(54.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .border(
                                        width = if (selected) 2.dp else 1.dp,
                                        color = if (selected) TelefamCrimsonBright else palette.inputBorder,
                                        shape = RoundedCornerShape(10.dp)
                                    )
                                    .clickable { onSelectSuggestedThumb(idx) }
                                    .testTag("suggested_thumb_$idx")
                            ) {
                                Image(
                                    bitmap = bmp.asImageBitmap(),
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }
                    }
                }
            }

            // Shared Post Description Input
            ReviewInputFieldCard(
                value = composer.description,
                onValueChange = onDescriptionChange,
                placeholder = stringResource(R.string.post_description_hint),
                singleLine = false,
                minHeightDp = 88,
                modifier = Modifier.testTag("post_description_input")
            )

            // Hashtags Input & Live Chips
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(palette.cardBackground)
                    .border(1.dp, palette.cardBorder, RoundedCornerShape(16.dp))
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        imageVector = LucideIcons.Hash,
                        contentDescription = null,
                        tint = TelefamCrimsonBright,
                        modifier = Modifier.size(18.dp)
                    )
                    Box(modifier = Modifier.weight(1f)) {
                        if (composer.hashtagInput.isEmpty()) {
                            Text(
                                text = stringResource(R.string.post_hashtags_hint),
                                color = palette.textSecondary,
                                fontSize = 14.5.sp
                            )
                        }
                        BasicTextField(
                            value = composer.hashtagInput,
                            onValueChange = onHashtagInputChange,
                            singleLine = true,
                            textStyle = TextStyle(
                                color = palette.textPrimary,
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.Medium
                            ),
                            cursorBrush = SolidColor(TelefamCrimsonBright),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(onDone = { onCommitHashtag() }),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("post_hashtag_input")
                        )
                    }
                    if (composer.hashtagInput.isNotBlank()) {
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(TelefamCrimsonBright)
                                .clickable(role = Role.Button, onClick = onCommitHashtag)
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Icon(
                                imageVector = LucideIcons.Plus,
                                contentDescription = null,
                                tint = TelefamWhite,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }

                if (composer.hashtags.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        composer.hashtags.forEach { tag ->
                            Row(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(TelefamCrimsonBright.copy(alpha = 0.14f))
                                    .border(1.dp, TelefamCrimsonBright.copy(alpha = 0.45f), CircleShape)
                                    .clickable { onRemoveHashtag(tag) }
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "#$tag",
                                    color = TelefamCrimsonBright,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Icon(
                                    imageVector = LucideIcons.X,
                                    contentDescription = stringResource(R.string.cd_delete),
                                    tint = TelefamCrimsonBright,
                                    modifier = Modifier.size(13.dp)
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
        }
    }
}

@Composable
private fun ReviewInputFieldCard(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    singleLine: Boolean,
    minHeightDp: Int = 52,
    modifier: Modifier = Modifier
) {
    val palette = LocalTelefamPalette.current
    Box(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = minHeightDp.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(palette.cardBackground)
            .border(1.dp, palette.cardBorder, RoundedCornerShape(16.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        if (value.isEmpty()) {
            Text(
                text = placeholder,
                color = palette.textSecondary,
                fontSize = 14.5.sp
            )
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = singleLine,
            textStyle = TextStyle(
                color = palette.textPrimary,
                fontSize = 14.5.sp,
                lineHeight = 20.sp
            ),
            cursorBrush = SolidColor(TelefamCrimsonBright),
            modifier = Modifier.fillMaxWidth()
        )
    }
}

private fun formatDurationMs(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val mins = totalSec / 60L
    val secs = totalSec % 60L
    return String.format(Locale.US, "%02d:%02d", mins, secs)
}
