package com.developersforrum.company.app.ui.profile

import android.graphics.Bitmap
import android.graphics.RectF
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.developersforrum.company.app.R
import com.developersforrum.company.app.ui.icons.LucideIcons
import com.developersforrum.company.app.ui.theme.TelefamCrimsonBright
import com.developersforrum.company.app.ui.theme.TelefamWhite
import kotlin.math.max
import kotlin.math.min

@Composable
fun ImageCropperModal(
    bitmap: Bitmap,
    isAvatar: Boolean,
    onCancel: () -> Unit,
    onConfirmCrop: (RectF) -> Unit
) {
    val imageBitmap = remember(bitmap) { bitmap.asImageBitmap() }
    var userScale by remember { mutableFloatStateOf(1f) }
    var offsetX by remember { mutableFloatStateOf(0f) }
    var offsetY by remember { mutableFloatStateOf(0f) }

    Dialog(
        onDismissRequest = onCancel,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF070709))
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            // Non-overlapping top toolbar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF17171D))
                        .clickable(role = Role.Button, onClick = onCancel)
                        .testTag("cropper_close_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = LucideIcons.X,
                        contentDescription = stringResource(R.string.cd_close),
                        tint = TelefamWhite,
                        modifier = Modifier.size(20.dp)
                    )
                }

                Text(
                    text = if (isAvatar) stringResource(R.string.crop_avatar_title) else stringResource(R.string.crop_cover_title),
                    color = TelefamWhite,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold
                )

                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF17171D))
                        .clickable(role = Role.Button) {
                            userScale = 1f
                            offsetX = 0f
                            offsetY = 0f
                        }
                        .testTag("cropper_reset_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = LucideIcons.RotateCcw,
                        contentDescription = stringResource(R.string.crop_reset),
                        tint = TelefamWhite,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            // Middle viewport (strictly constrained between top and bottom toolbars so nothing overlaps)
            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clipToBounds()
                    .padding(16.dp),
                contentAlignment = Alignment.Center
            ) {
                val density = LocalDensity.current
                val vpWidthPx = with(density) { maxWidth.toPx() }
                val vpHeightPx = with(density) { maxHeight.toPx() }

                val guideW: Float
                val guideH: Float
                if (isAvatar) {
                    val side = min(vpWidthPx, vpHeightPx) * 0.84f
                    guideW = side
                    guideH = side
                } else {
                    val targetRatio = 16f / 9f
                    if (vpWidthPx / vpHeightPx < targetRatio) {
                        guideW = vpWidthPx * 0.94f
                        guideH = guideW / targetRatio
                    } else {
                        guideH = vpHeightPx * 0.80f
                        guideW = guideH * targetRatio
                    }
                }

                // Base fit scale so image always covers the crop guide frame cleanly
                val imgW = bitmap.width.toFloat().coerceAtLeast(1f)
                val imgH = bitmap.height.toFloat().coerceAtLeast(1f)
                val baseScale = max(guideW / imgW, guideH / imgH)
                val effectiveScale = baseScale * userScale
                val scaledW = imgW * effectiveScale
                val scaledH = imgH * effectiveScale
                val maxPanX = max(0f, (scaledW - guideW) / 2f)
                val maxPanY = max(0f, (scaledH - guideH) / 2f)

                val clampedX = offsetX.coerceIn(-maxPanX, maxPanX)
                val clampedY = offsetY.coerceIn(-maxPanY, maxPanY)

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(guideW, guideH, imgW, imgH) {
                            detectTransformGestures { _, pan, zoom, _ ->
                                val nextScale = (userScale * zoom).coerceIn(1f, 4f)
                                val nextEff = baseScale * nextScale
                                val nextMaxX = max(0f, (imgW * nextEff - guideW) / 2f)
                                val nextMaxY = max(0f, (imgH * nextEff - guideH) / 2f)
                                userScale = nextScale
                                offsetX = (offsetX + pan.x).coerceIn(-nextMaxX, nextMaxX)
                                offsetY = (offsetY + pan.y).coerceIn(-nextMaxY, nextMaxY)
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        bitmap = imageBitmap,
                        contentDescription = stringResource(R.string.cd_crop_preview),
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .size(
                                width = with(density) { (imgW * baseScale).toDp() },
                                height = with(density) { (imgH * baseScale).toDp() }
                            )
                            .graphicsLayer(
                                scaleX = userScale,
                                scaleY = userScale,
                                translationX = clampedX,
                                translationY = clampedY
                            )
                    )

                    // Scrim & sharp guide frame
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val cx = size.width / 2f
                        val cy = size.height / 2f
                        val guideRect = Rect(
                            left = cx - guideW / 2f,
                            top = cy - guideH / 2f,
                            right = cx + guideW / 2f,
                            bottom = cy + guideH / 2f
                        )
                        val overlayPath = Path().apply {
                            fillType = PathFillType.EvenOdd
                            addRect(Rect(Offset.Zero, Size(size.width, size.height)))
                            if (isAvatar) {
                                addOval(guideRect)
                            } else {
                                addRoundRect(RoundRect(guideRect, CornerRadius(32f, 32f)))
                            }
                        }
                        drawPath(overlayPath, color = Color(0xB3000000))
                        if (isAvatar) {
                            drawOval(
                                color = TelefamWhite,
                                topLeft = guideRect.topLeft,
                                size = guideRect.size,
                                style = Stroke(width = 3f)
                            )
                        } else {
                            drawRoundRect(
                                color = TelefamWhite,
                                topLeft = guideRect.topLeft,
                                size = guideRect.size,
                                cornerRadius = CornerRadius(32f, 32f),
                                style = Stroke(width = 3f)
                            )
                        }
                    }
                }

                // Store exact normalized rect calculation via lambda capture on confirm
                Box(modifier = Modifier.align(Alignment.BottomCenter)) {
                    // Nothing rendered here; calculation runs in bottom bar with same math
                }
            }

            // Bottom zoom slider & non-overlapping Cancel / Save bar
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF101015))
                    .padding(horizontal = 20.dp, vertical = 14.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        imageVector = LucideIcons.ZoomIn,
                        contentDescription = stringResource(R.string.cd_zoom),
                        tint = Color(0xFFA7A7B3),
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Slider(
                        value = userScale,
                        onValueChange = { next ->
                            userScale = next.coerceIn(1f, 4f)
                        },
                        valueRange = 1f..4f,
                        colors = SliderDefaults.colors(
                            thumbColor = TelefamCrimsonBright,
                            activeTrackColor = TelefamCrimsonBright,
                            inactiveTrackColor = Color(0xFF2D2D37)
                        ),
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedButton(
                        onClick = onCancel,
                        shape = RoundedCornerShape(50),
                        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF3A3A46)),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("cropper_cancel_button")
                    ) {
                        Text(
                            text = stringResource(R.string.action_cancel),
                            color = TelefamWhite,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    Button(
                        onClick = {
                            val normRect = computeNormalizedCropRect(
                                imgW = bitmap.width.toFloat(),
                                imgH = bitmap.height.toFloat(),
                                isAvatar = isAvatar,
                                userScale = userScale,
                                offsetX = offsetX,
                                offsetY = offsetY
                            )
                            onConfirmCrop(normRect)
                        },
                        shape = RoundedCornerShape(50),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = TelefamCrimsonBright,
                            contentColor = TelefamWhite
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("cropper_apply_button")
                    ) {
                        Icon(
                            imageVector = LucideIcons.Check,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.action_save),
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}

private fun computeNormalizedCropRect(
    imgW: Float,
    imgH: Float,
    isAvatar: Boolean,
    userScale: Float,
    offsetX: Float,
    offsetY: Float
): RectF {
    val safeW = imgW.coerceAtLeast(1f)
    val safeH = imgH.coerceAtLeast(1f)
    val targetRatio = if (isAvatar) 1f else (16f / 9f)

    // Reference guide box matching BoxWithConstraints math in normalized image space
    val refW = 1000f
    val refH = refW / targetRatio
    val baseScale = max(refW / safeW, refH / safeH)
    val effScale = baseScale * userScale
    val scaledW = safeW * effScale
    val scaledH = safeH * effScale

    val maxPanX = max(0f, (scaledW - refW) / 2f)
    val maxPanY = max(0f, (scaledH - refH) / 2f)
    val clampedX = offsetX.coerceIn(-maxPanX, maxPanX)
    val clampedY = offsetY.coerceIn(-maxPanY, maxPanY)

    val viewWFrac = (refW / scaledW).coerceIn(0.05f, 1f)
    val viewHFrac = (refH / scaledH).coerceIn(0.05f, 1f)

    val centerFracX = (0.5f - (clampedX / scaledW)).coerceIn(viewWFrac / 2f, 1f - viewWFrac / 2f)
    val centerFracY = (0.5f - (clampedY / scaledH)).coerceIn(viewHFrac / 2f, 1f - viewHFrac / 2f)

    val left = (centerFracX - viewWFrac / 2f).coerceIn(0f, 1f - viewWFrac)
    val top = (centerFracY - viewHFrac / 2f).coerceIn(0f, 1f - viewHFrac)
    return RectF(left, top, left + viewWFrac, top + viewHFrac)
}
