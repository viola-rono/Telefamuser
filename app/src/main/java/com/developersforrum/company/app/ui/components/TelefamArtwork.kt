package com.developersforrum.company.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.developersforrum.company.app.R
import com.developersforrum.company.app.ui.theme.LocalTelefamPalette
import com.developersforrum.company.app.ui.theme.PlusJakartaFamily
import com.developersforrum.company.app.ui.theme.TelefamCrimson
import com.developersforrum.company.app.ui.theme.TelefamCrimsonBright
import com.developersforrum.company.app.ui.theme.TelefamWhite

@Composable
fun TelefamBackdrop(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val palette = LocalTelefamPalette.current
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(palette.background)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height

            // Subtle side crimson ambient glows
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0x4D9E0005), Color.Transparent),
                    center = Offset(-w * 0.05f, h * 0.36f),
                    radius = w * 0.45f
                ),
                radius = w * 0.45f,
                center = Offset(-w * 0.05f, h * 0.36f)
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0x408F0005), Color.Transparent),
                    center = Offset(w * 1.05f, h * 0.28f),
                    radius = w * 0.42f
                ),
                radius = w * 0.42f,
                center = Offset(w * 1.05f, h * 0.28f)
            )

            // Top glossy crimson ribbons
            val topRibbonBack = Path().apply {
                moveTo(0f, 0f)
                lineTo(w * 0.72f, 0f)
                cubicTo(w * 0.42f, h * 0.07f, w * 0.20f, h * 0.09f, 0f, h * 0.14f)
                close()
            }
            drawPath(
                path = topRibbonBack,
                brush = Brush.linearGradient(
                    colors = listOf(Color(0xFF470003), Color(0xFFB80006), Color(0xFFFF2428)),
                    start = Offset(0f, 0f),
                    end = Offset(w * 0.7f, h * 0.06f)
                )
            )

            val topRibbonFront = Path().apply {
                moveTo(w * 0.26f, 0f)
                lineTo(w, 0f)
                lineTo(w, h * 0.07f)
                cubicTo(w * 0.65f, h * 0.05f, w * 0.42f, h * 0.11f, 0f, h * 0.09f)
                lineTo(0f, h * 0.04f)
                cubicTo(w * 0.10f, h * 0.04f, w * 0.20f, h * 0.02f, w * 0.26f, 0f)
                close()
            }
            drawPath(
                path = topRibbonFront,
                brush = Brush.linearGradient(
                    colors = listOf(Color(0xFF8C0004), Color(0xFFE31217), Color(0xFF540002)),
                    start = Offset(0f, h * 0.03f),
                    end = Offset(w, h * 0.05f)
                )
            )

            // Decorative dark-red floating paperplanes (top-left & top-right)
            drawFloatingPaperPlane(
                center = Offset(w * 0.14f, h * 0.16f),
                scale = w * 0.06f,
                tiltDeg = -18f,
                alpha = 0.65f
            )
            drawFloatingPaperPlane(
                center = Offset(w * 0.87f, h * 0.13f),
                scale = w * 0.085f,
                tiltDeg = -10f,
                alpha = 0.45f
            )

            // Bottom glossy overlapping crimson waves
            val bottomWaveBack = Path().apply {
                moveTo(0f, h * 0.85f)
                cubicTo(w * 0.28f, h * 0.78f, w * 0.62f, h * 0.93f, w, h * 0.82f)
                lineTo(w, h)
                lineTo(0f, h)
                close()
            }
            drawPath(
                path = bottomWaveBack,
                brush = Brush.verticalGradient(
                    colors = listOf(Color(0xFF7D0004), Color(0xFF280002)),
                    startY = h * 0.80f,
                    endY = h
                )
            )

            val bottomWaveMid = Path().apply {
                moveTo(0f, h * 0.89f)
                cubicTo(w * 0.34f, h * 0.84f, w * 0.68f, h * 0.97f, w, h * 0.88f)
                lineTo(w, h)
                lineTo(0f, h)
                close()
            }
            drawPath(
                path = bottomWaveMid,
                brush = Brush.linearGradient(
                    colors = listOf(Color(0xFFFF2428), Color(0xFFB00005), Color(0xFF520002)),
                    start = Offset(0f, h * 0.87f),
                    end = Offset(w, h * 0.96f)
                )
            )

            val bottomWaveFront = Path().apply {
                moveTo(0f, h * 0.95f)
                cubicTo(w * 0.35f, h * 0.99f, w * 0.70f, h * 0.89f, w, h * 0.94f)
                lineTo(w, h)
                lineTo(0f, h)
                close()
            }
            drawPath(
                path = bottomWaveFront,
                brush = Brush.linearGradient(
                    colors = listOf(Color(0xFF420003), Color(0xFFD60C11), Color(0xFF690003)),
                    start = Offset(0f, h * 0.93f),
                    end = Offset(w, h)
                )
            )
        }
        content()
    }
}

private fun DrawScope.drawFloatingPaperPlane(
    center: Offset,
    scale: Float,
    tiltDeg: Float,
    alpha: Float
) {
    val rad = Math.toRadians(tiltDeg.toDouble())
    val cos = kotlin.math.cos(rad).toFloat()
    val sin = kotlin.math.sin(rad).toFloat()

    fun rot(x: Float, y: Float): Offset {
        val rx = x * cos - y * sin
        val ry = x * sin + y * cos
        return Offset(center.x + rx * scale, center.y + ry * scale)
    }

    val nose = rot(1.1f, -0.45f)
    val leftWing = rot(-1.0f, -0.1f)
    val rightWing = rot(0.3f, 0.95f)
    val belly = rot(-0.25f, 0.28f)
    val foldBottom = rot(-0.32f, 0.72f)

    val outer = Path().apply {
        moveTo(nose.x, nose.y)
        lineTo(leftWing.x, leftWing.y)
        lineTo(belly.x, belly.y)
        close()
    }
    drawPath(outer, color = Color(0xFFB80A0F).copy(alpha = alpha))

    val innerWing = Path().apply {
        moveTo(nose.x, nose.y)
        lineTo(belly.x, belly.y)
        lineTo(rightWing.x, rightWing.y)
        close()
    }
    drawPath(innerWing, color = Color(0xFFE5181C).copy(alpha = alpha * 0.9f))

    val fold = Path().apply {
        moveTo(belly.x, belly.y)
        lineTo(foldBottom.x, foldBottom.y)
        lineTo(rightWing.x, rightWing.y)
        close()
    }
    drawPath(fold, color = Color(0xFF590003).copy(alpha = alpha))
}

@Composable
fun TelefamBrandHeader(
    logoSize: Dp = 74.dp,
    modifier: Modifier = Modifier
) {
    val palette = LocalTelefamPalette.current
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // 3D Glossy Rounded-Square Red Logo with Crisp White Paperplane
        Box(
            modifier = Modifier
                .size(logoSize)
                .shadow(
                    elevation = 18.dp,
                    shape = RoundedCornerShape(20.dp),
                    ambientColor = TelefamCrimsonBright,
                    spotColor = TelefamCrimsonBright
                )
                .clip(RoundedCornerShape(20.dp))
                .background(
                    brush = Brush.linearGradient(
                        colors = listOf(Color(0xFFFF2B2F), Color(0xFFD6080D), Color(0xFF8C0004)),
                        start = Offset(0f, 0f),
                        end = Offset(180f, 180f)
                    )
                )
                .border(
                    width = 1.dp,
                    brush = Brush.verticalGradient(
                        colors = listOf(Color(0x88FF9E9E), Color(0x22000000))
                    ),
                    shape = RoundedCornerShape(20.dp)
                ),
            contentAlignment = Alignment.Center
        ) {
            PaperPlaneIcon(
                color = TelefamWhite,
                shadowColor = Color(0xFFD9D9E0),
                modifier = Modifier.size(logoSize * 0.62f)
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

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
            fontSize = 38.sp,
            letterSpacing = (-1.0).sp
        )

        Spacer(modifier = Modifier.height(4.dp))

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier
                    .width(34.dp)
                    .height(1.5.dp)
                    .background(TelefamCrimson)
            )
            Text(
                text = stringResource(R.string.tagline),
                style = MaterialTheme.typography.titleSmall,
                color = palette.textPrimary,
                modifier = Modifier.padding(horizontal = 10.dp)
            )
            Box(
                modifier = Modifier
                    .width(34.dp)
                    .height(1.5.dp)
                    .background(TelefamCrimson)
            )
        }
    }
}

@Composable
fun PaperPlaneIcon(
    color: Color = TelefamWhite,
    shadowColor: Color = Color(0xFFD8D8E0),
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height

        val nose = Offset(w * 0.90f, h * 0.14f)
        val leftTail = Offset(w * 0.10f, h * 0.48f)
        val innerTop = Offset(w * 0.34f, h * 0.60f)
        val bottomFold = Offset(w * 0.36f, h * 0.85f)
        val innerCrease = Offset(w * 0.45f, h * 0.66f)
        val rightTail = Offset(w * 0.70f, h * 0.86f)

        // Left upper wing
        val upperWing = Path().apply {
            moveTo(nose.x, nose.y)
            lineTo(leftTail.x, leftTail.y)
            lineTo(innerTop.x, innerTop.y)
            close()
        }
        drawPath(upperWing, color = color)

        // Center crease fold shadow
        val crease = Path().apply {
            moveTo(nose.x, nose.y)
            lineTo(innerTop.x, innerTop.y)
            lineTo(bottomFold.x, bottomFold.y)
            lineTo(innerCrease.x, innerCrease.y)
            close()
        }
        drawPath(crease, color = shadowColor)

        // Right lower wing
        val lowerWing = Path().apply {
            moveTo(nose.x, nose.y)
            lineTo(innerCrease.x, innerCrease.y)
            lineTo(rightTail.x, rightTail.y)
            close()
        }
        drawPath(lowerWing, color = color)
    }
}

@Composable
fun Phone3DBadge(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(46.dp)
            .shadow(10.dp, CircleShape, ambientColor = TelefamCrimsonBright, spotColor = TelefamCrimsonBright)
            .clip(CircleShape)
            .background(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0xFFFF3A3E), Color(0xFFD60A0F), Color(0xFF7D0004)),
                    center = Offset(28f, 22f),
                    radius = 90f
                )
            )
            .border(1.dp, Color(0x66FF9B9B), CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(24.dp)) {
            val w = size.width
            val h = size.height
            // Tilted handset
            val handset = Path().apply {
                moveTo(w * 0.24f, h * 0.22f)
                cubicTo(w * 0.16f, h * 0.32f, w * 0.22f, h * 0.56f, w * 0.44f, h * 0.74f)
                cubicTo(w * 0.60f, h * 0.86f, h * 0.74f, h * 0.88f, h * 0.82f, h * 0.78f)
                lineTo(w * 0.72f, h * 0.62f)
                lineTo(w * 0.60f, h * 0.66f)
                cubicTo(w * 0.50f, h * 0.60f, w * 0.40f, h * 0.50f, w * 0.36f, h * 0.40f)
                lineTo(w * 0.40f, h * 0.28f)
                close()
            }
            drawPath(handset, color = TelefamWhite)
            // Radiating arcs
            drawArc(
                color = TelefamWhite,
                startAngle = -75f,
                sweepAngle = 60f,
                useCenter = false,
                topLeft = Offset(w * 0.36f, h * 0.08f),
                size = androidx.compose.ui.geometry.Size(w * 0.52f, h * 0.52f),
                style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round)
            )
            drawArc(
                color = TelefamWhite,
                startAngle = -75f,
                sweepAngle = 55f,
                useCenter = false,
                topLeft = Offset(w * 0.48f, h * 0.20f),
                size = androidx.compose.ui.geometry.Size(w * 0.30f, h * 0.30f),
                style = Stroke(width = 2.0.dp.toPx(), cap = StrokeCap.Round)
            )
        }
    }
}

@Composable
fun Shield3DBadge(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier.size(44.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val shieldPath = Path().apply {
                moveTo(w * 0.50f, h * 0.06f)
                lineTo(w * 0.88f, h * 0.22f)
                cubicTo(w * 0.88f, h * 0.58f, w * 0.70f, h * 0.82f, w * 0.50f, h * 0.94f)
                cubicTo(w * 0.30f, h * 0.82f, w * 0.12f, h * 0.58f, w * 0.12f, h * 0.22f)
                close()
            }
            drawPath(
                path = shieldPath,
                brush = Brush.linearGradient(
                    colors = listOf(Color(0xFFFF383C), Color(0xFFD90B10), Color(0xFF7D0004)),
                    start = Offset(0f, 0f),
                    end = Offset(w, h)
                )
            )
            drawPath(
                path = shieldPath,
                color = Color(0x66FFA6A8),
                style = Stroke(width = 1.2.dp.toPx(), join = StrokeJoin.Round)
            )
            // White checkmark inside shield
            val check = Path().apply {
                moveTo(w * 0.32f, h * 0.50f)
                lineTo(w * 0.45f, h * 0.64f)
                lineTo(w * 0.70f, h * 0.36f)
            }
            drawPath(
                path = check,
                color = TelefamWhite,
                style = Stroke(width = 3.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
        }
    }
}

@Composable
fun GoogleGLogo(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.size(20.dp)) {
        val stroke = size.width * 0.21f
        val inset = stroke / 2f
        val arcSize = androidx.compose.ui.geometry.Size(size.width - stroke, size.height - stroke)
        val topLeft = Offset(inset, inset)

        // Red top-left/top
        drawArc(
            color = Color(0xFFEA4335),
            startAngle = 215f,
            sweepAngle = 105f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = stroke, cap = StrokeCap.Butt)
        )
        // Yellow left
        drawArc(
            color = Color(0xFFFBBC05),
            startAngle = 140f,
            sweepAngle = 80f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = stroke, cap = StrokeCap.Butt)
        )
        // Green bottom
        drawArc(
            color = Color(0xFF34A853),
            startAngle = 40f,
            sweepAngle = 105f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = stroke, cap = StrokeCap.Butt)
        )
        // Blue right + bar
        drawArc(
            color = Color(0xFF4285F4),
            startAngle = -5f,
            sweepAngle = 50f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = stroke, cap = StrokeCap.Butt)
        )
        drawLine(
            color = Color(0xFF4285F4),
            start = Offset(size.width * 0.50f, size.height * 0.50f),
            end = Offset(size.width * 0.94f, size.height * 0.50f),
            strokeWidth = stroke,
            cap = StrokeCap.Butt
        )
    }
}

@Composable
fun GlossyRedButton(
    text: String,
    isLoading: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    trailingIcon: @Composable () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val alpha = if (enabled) 1f else 0.55f

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(54.dp)
            .shadow(
                elevation = if (enabled) 16.dp else 4.dp,
                shape = CircleShape,
                ambientColor = TelefamCrimsonBright.copy(alpha = alpha),
                spotColor = TelefamCrimsonBright.copy(alpha = alpha)
            )
            .clip(CircleShape)
            .background(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFFFF383C).copy(alpha = alpha),
                        Color(0xFFE00E13).copy(alpha = alpha),
                        Color(0xFF9E0005).copy(alpha = alpha)
                    )
                )
            )
            .border(
                width = 1.dp,
                brush = Brush.verticalGradient(
                    colors = listOf(Color(0x70FFA1A3), Color(0x10000000))
                ),
                shape = CircleShape
            )
            .clickable(
                enabled = enabled && !isLoading,
                interactionSource = interactionSource,
                indication = ripple(color = Color.White.copy(alpha = 0.25f)),
                role = Role.Button,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        if (isLoading) {
            CircularProgressIndicator(
                color = TelefamWhite,
                strokeWidth = 2.5.dp,
                modifier = Modifier.size(22.dp)
            )
        } else {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Text(
                    text = text,
                    style = MaterialTheme.typography.labelLarge,
                    color = TelefamWhite
                )
                Spacer(modifier = Modifier.width(10.dp))
                trailingIcon()
            }
        }
    }
}
