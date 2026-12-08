package com.developersforrum.company.app.ui.post

import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.text.font.FontFamily
import com.developersforrum.company.app.R
import com.developersforrum.company.app.security.PreparedPostPhotoResult
import com.developersforrum.company.app.ui.theme.InterFamily
import com.developersforrum.company.app.ui.theme.JetBrainsMonoFamily
import com.developersforrum.company.app.ui.theme.LoraFamily
import com.developersforrum.company.app.ui.theme.MontserratFamily
import com.developersforrum.company.app.ui.theme.OswaldFamily
import com.developersforrum.company.app.ui.theme.PacificoFamily
import com.developersforrum.company.app.ui.theme.PlayfairDisplayFamily
import com.developersforrum.company.app.ui.theme.PlusJakartaFamily
import com.developersforrum.company.app.ui.theme.PoppinsFamily
import com.developersforrum.company.app.ui.theme.SpaceGroteskFamily
import java.io.File
import java.util.UUID

enum class PostAudience(val apiKey: String, val labelResId: Int) {
    PUBLIC("public", R.string.post_audience_public),
    FRIENDS("friends", R.string.post_audience_friends),
    SUBSCRIBERS("subscribers", R.string.post_audience_subscribers),
    NOBODY("nobody", R.string.post_audience_nobody)
}

enum class PostBackgroundKind {
    IMAGE_ART,
    GRADIENT,
    SOLID
}

data class PostBackgroundPreset(
    val id: String,
    val kind: PostBackgroundKind,
    val gradientColors: List<Color>,
    val defaultTextColorHex: String = "#FFFFFF",
    val maxChars: Int = 160
)

data class PostFontOption(
    val id: String,
    val label: String,
    val family: FontFamily
)

data class SelectedPostPhoto(
    val localId: String = UUID.randomUUID().toString(),
    val uri: Uri,
    val prepared: PreparedPostPhotoResult,
    val caption: String = "",
    val idempotencyKey: String = UUID.randomUUID().toString(),
    val uploadedAssetId: String? = null
)

data class SelectedPostVideo(
    val localId: String = UUID.randomUUID().toString(),
    val uri: Uri,
    val canonicalExt: String,
    val mimeType: String,
    val byteSize: Long,
    val durationMs: Long,
    val width: Int,
    val height: Int,
    val trimStartMs: Long = 0L,
    val trimEndMs: Long = durationMs,
    val suggestedThumbnails: List<Bitmap> = emptyList(),
    val selectedThumbIndex: Int = 0,
    val customThumbBitmap: Bitmap? = null,
    val customThumbPrepared: PreparedPostPhotoResult? = null,
    val subtitleFile: File? = null,
    val subtitleExt: String? = null,
    val idempotencyKey: String = UUID.randomUUID().toString(),
    val uploadedAssetId: String? = null
)

enum class PostScreenMode {
    COMPOSER,
    MEDIA_REVIEW,
    PROGRESS
}

enum class PostPublishStep {
    IDLE,
    UPLOADING,
    PROCESSING,
    POSTED,
    FAILED
}

data class PostComposerState(
    val screenMode: PostScreenMode = PostScreenMode.COMPOSER,
    val text: String = "",
    val description: String = "",
    val hashtagInput: String = "",
    val hashtags: List<String> = emptyList(),
    val audience: PostAudience = PostAudience.PUBLIC,
    val fontId: String = "plus_jakarta",
    val fontSizeSp: Int = 20,
    val textColorHex: String = "#FFFFFF",
    val isBold: Boolean = false,
    val isItalic: Boolean = false,
    val isUnderline: Boolean = false,
    val backgroundId: String = "none",
    val photos: List<SelectedPostPhoto> = emptyList(),
    val activePhotoIndex: Int = 0,
    val video: SelectedPostVideo? = null,
    val isPreparingMedia: Boolean = false,
    val mediaErrorMessage: String? = null,
    val publishStep: PostPublishStep = PostPublishStep.IDLE,
    val uploadProgressPct: Int = 0,
    val serverProgressPct: Int = 0,
    val activePostId: String? = null,
    val publishErrorMessage: String? = null,
    val isNetworkUnreachable: Boolean = false
)

object PostComposerCatalog {
    const val BACKGROUND_CHAR_LIMIT = 160
    const val MAX_POST_PHOTOS = 20

    val worriedAutotypePrompts: List<String> = listOf(
        "Share your ideas,\ncode, or inspiration...",
        "Wait... what should I post today?",
        "Maybe a quick tip for the community...",
        "Draft your thoughts, trim a clip, or drop photos..."
    )

    // 15 curated backgrounds (image-art, gradients, solids) matching C++/Erlang allowlist
    val backgrounds: List<PostBackgroundPreset> = listOf(
        PostBackgroundPreset(
            id = "bg_sunset_peaks",
            kind = PostBackgroundKind.IMAGE_ART,
            gradientColors = listOf(Color(0xFFE31B23), Color(0xFFFF6B4A), Color(0xFF1F1426))
        ),
        PostBackgroundPreset(
            id = "bg_violet_pulse",
            kind = PostBackgroundKind.GRADIENT,
            gradientColors = listOf(Color(0xFF4A00E0), Color(0xFF8E2DE2), Color(0xFF1E0B38))
        ),
        PostBackgroundPreset(
            id = "bg_ocean_surge",
            kind = PostBackgroundKind.GRADIENT,
            gradientColors = listOf(Color(0xFF0052D4), Color(0xFF4364F7), Color(0xFF0B1F44))
        ),
        PostBackgroundPreset(
            id = "bg_obsidian_mesh",
            kind = PostBackgroundKind.IMAGE_ART,
            gradientColors = listOf(Color(0xFF141820), Color(0xFF202A36), Color(0xFF080A0E))
        ),
        PostBackgroundPreset(
            id = "bg_crimson_flare",
            kind = PostBackgroundKind.GRADIENT,
            gradientColors = listOf(Color(0xFFB3001B), Color(0xFFFF2428), Color(0xFF330008))
        ),
        PostBackgroundPreset(
            id = "bg_emerald_mist",
            kind = PostBackgroundKind.GRADIENT,
            gradientColors = listOf(Color(0xFF0B4F3A), Color(0xFF10B981), Color(0xFF05291E))
        ),
        PostBackgroundPreset(
            id = "bg_golden_hour",
            kind = PostBackgroundKind.GRADIENT,
            gradientColors = listOf(Color(0xFFD97706), Color(0xFFF59E0B), Color(0xFF451A03))
        ),
        PostBackgroundPreset(
            id = "bg_midnight_indigo",
            kind = PostBackgroundKind.IMAGE_ART,
            gradientColors = listOf(Color(0xFF0F172A), Color(0xFF1E1B4B), Color(0xFF312E81))
        ),
        PostBackgroundPreset(
            id = "bg_aurora_wave",
            kind = PostBackgroundKind.IMAGE_ART,
            gradientColors = listOf(Color(0xFF083344), Color(0xFF0D9488), Color(0xFF020617))
        ),
        PostBackgroundPreset(
            id = "bg_solid_charcoal",
            kind = PostBackgroundKind.SOLID,
            gradientColors = listOf(Color(0xFF1E1E26), Color(0xFF14141A))
        ),
        PostBackgroundPreset(
            id = "bg_solid_crimson",
            kind = PostBackgroundKind.SOLID,
            gradientColors = listOf(Color(0xFFD3121A), Color(0xFFB10C12))
        ),
        PostBackgroundPreset(
            id = "bg_solid_cobalt",
            kind = PostBackgroundKind.SOLID,
            gradientColors = listOf(Color(0xFF0F2942), Color(0xFF091B2E))
        ),
        PostBackgroundPreset(
            id = "bg_solid_forest",
            kind = PostBackgroundKind.SOLID,
            gradientColors = listOf(Color(0xFF14532D), Color(0xFF0D3B1F))
        ),
        PostBackgroundPreset(
            id = "bg_solid_amber",
            kind = PostBackgroundKind.SOLID,
            gradientColors = listOf(Color(0xFF92400E), Color(0xFF6B2D08))
        ),
        PostBackgroundPreset(
            id = "bg_solid_plum",
            kind = PostBackgroundKind.SOLID,
            gradientColors = listOf(Color(0xFF4A1D54), Color(0xFF32113B))
        )
    )

    // 10 installed font styles backed by /res/font/*.ttf
    val fonts: List<PostFontOption> = listOf(
        PostFontOption("plus_jakarta", "Jakarta", PlusJakartaFamily),
        PostFontOption("poppins", "Poppins", PoppinsFamily),
        PostFontOption("inter", "Inter", InterFamily),
        PostFontOption("jetbrains_mono", "Mono", JetBrainsMonoFamily),
        PostFontOption("playfair", "Playfair", PlayfairDisplayFamily),
        PostFontOption("montserrat", "Montserrat", MontserratFamily),
        PostFontOption("space_grotesk", "Grotesk", SpaceGroteskFamily),
        PostFontOption("pacifico", "Pacifico", PacificoFamily),
        PostFontOption("lora", "Lora", LoraFamily),
        PostFontOption("oswald", "Oswald", OswaldFamily)
    )

    val textColors: List<Color> = listOf(
        Color(0xFFFFFFFF),
        Color(0xFFFF2428),
        Color(0xFFFACC15),
        Color(0xFF22C55E),
        Color(0xFF38BDF8),
        Color(0xFFA855F7),
        Color(0xFFFB7185),
        Color(0xFF111116)
    )

    fun findBackground(id: String): PostBackgroundPreset? =
        backgrounds.firstOrNull { it.id == id }
}

fun Color.toHexRgb(): String {
    val r = (red * 255).toInt().coerceIn(0, 255)
    val g = (green * 255).toInt().coerceIn(0, 255)
    val b = (blue * 255).toInt().coerceIn(0, 255)
    return "#%02X%02X%02X".format(r, g, b)
}

fun parseHexColor(hex: String, fallback: Color): Color {
    return runCatching {
        Color(android.graphics.Color.parseColor(hex))
    }.getOrDefault(fallback)
}

@Composable
fun PostBackgroundArtwork(
    preset: PostBackgroundPreset,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier.background(
            brush = Brush.linearGradient(colors = preset.gradientColors)
        )
    ) {
        if (preset.kind == PostBackgroundKind.IMAGE_ART || preset.kind == PostBackgroundKind.GRADIENT) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                when (preset.id) {
                    "bg_sunset_peaks" -> drawSunsetPeaks(this)
                    "bg_obsidian_mesh" -> drawObsidianDiamond(this)
                    "bg_midnight_indigo" -> drawAuroraWaves(this)
                    "bg_aurora_wave" -> drawCyberGrid(this)
                    "bg_violet_pulse", "bg_ocean_surge", "bg_crimson_flare", "bg_emerald_mist", "bg_golden_hour" -> drawSilkSweep(this)
                    else -> Unit
                }
            }
        }
    }
}

private fun drawSunsetPeaks(scope: DrawScope) = with(scope) {
    val w = size.width
    val h = size.height
    drawCircle(
        color = Color(0x99FFE082),
        radius = minOf(w, h) * 0.24f,
        center = Offset(w * 0.56f, h * 0.34f)
    )
    val backPeak = Path().apply {
        moveTo(0f, h)
        lineTo(0f, h * 0.68f)
        lineTo(w * 0.32f, h * 0.44f)
        lineTo(w * 0.65f, h * 0.7f)
        lineTo(w, h * 0.48f)
        lineTo(w, h)
        close()
    }
    drawPath(backPeak, color = Color(0xBB3B1D2A))

    val frontPeak = Path().apply {
        moveTo(0f, h)
        lineTo(0f, h * 0.8f)
        lineTo(w * 0.45f, h * 0.58f)
        lineTo(w * 0.78f, h * 0.78f)
        lineTo(w, h * 0.64f)
        lineTo(w, h)
        close()
    }
    drawPath(frontPeak, color = Color(0xE6180F18))
}

private fun drawObsidianDiamond(scope: DrawScope) = with(scope) {
    val w = size.width
    val h = size.height
    val cx = w * 0.5f
    val cy = h * 0.5f
    val r = minOf(w, h) * 0.26f
    val diamond = Path().apply {
        moveTo(cx, cy - r)
        lineTo(cx + r, cy)
        lineTo(cx, cy + r)
        lineTo(cx - r, cy)
        close()
    }
    drawPath(diamond, color = Color(0x33B0C4DE))
    drawCircle(
        color = Color(0x55E2E8F0),
        radius = r * 0.25f,
        center = Offset(cx, cy)
    )
}

private fun drawAuroraWaves(scope: DrawScope) = with(scope) {
    val w = size.width
    val h = size.height
    val wave = Path().apply {
        moveTo(0f, h * 0.45f)
        cubicTo(w * 0.3f, h * 0.2f, w * 0.65f, h * 0.75f, w, h * 0.35f)
        lineTo(w, h)
        lineTo(0f, h)
        close()
    }
    drawPath(wave, color = Color(0x332DD4BF))
}

private fun drawCyberGrid(scope: DrawScope) = with(scope) {
    val w = size.width
    val h = size.height
    val step = maxOf(w, h) / 6f
    var x = step
    while (x < w) {
        drawLine(Color(0x2267E8F9), Offset(x, 0f), Offset(x, h), strokeWidth = 1.5f)
        x += step
    }
    var y = step
    while (y < h) {
        drawLine(Color(0x2267E8F9), Offset(0f, y), Offset(w, y), strokeWidth = 1.5f)
        y += step
    }
}

private fun drawSilkSweep(scope: DrawScope) = with(scope) {
    val w = size.width
    val h = size.height
    val ribbon = Path().apply {
        moveTo(0f, h * 0.65f)
        quadraticTo(w * 0.48f, h * 0.25f, w, h * 0.55f)
        lineTo(w, h)
        lineTo(0f, h)
        close()
    }
    drawPath(ribbon, color = Color(0x28FFFFFF))
}

data class PostComposerActions(
    val onBackHome: () -> Unit,
    val onOpenScreenMode: (PostScreenMode) -> Unit,
    val onPublishClick: () -> Unit,
    val onSelectAudience: (PostAudience) -> Unit,
    val onTextChange: (String) -> Unit,
    val onDescriptionChange: (String) -> Unit,
    val onHashtagInputChange: (String) -> Unit,
    val onCommitHashtag: () -> Unit,
    val onRemoveHashtag: (String) -> Unit,
    val onToggleBold: () -> Unit,
    val onToggleItalic: () -> Unit,
    val onToggleUnderline: () -> Unit,
    val onCycleFontSize: () -> Unit,
    val onSetFontSize: (Int) -> Unit,
    val onSelectFont: (String) -> Unit,
    val onSelectTextColor: (Color) -> Unit,
    val onSelectBackground: (String) -> Unit,
    val onPhotosPicked: (List<Uri>) -> Unit,
    val onSelectPhotoIndex: (Int) -> Unit,
    val onPhotoCaptionChange: (Int, String) -> Unit,
    val onRemovePhoto: (Int) -> Unit,
    val onVideoPicked: (Uri) -> Unit,
    val onTrimRangeChange: (Long, Long) -> Unit,
    val onTrimFinished: () -> Unit,
    val onSelectSuggestedThumb: (Int) -> Unit,
    val onCustomThumbPicked: (Uri) -> Unit,
    val onSubtitlePicked: (Uri) -> Unit,
    val onRemoveVideo: () -> Unit
)

