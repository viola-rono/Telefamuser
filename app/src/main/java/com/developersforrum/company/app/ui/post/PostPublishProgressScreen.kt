package com.developersforrum.company.app.ui.post

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.developersforrum.company.app.R
import com.developersforrum.company.app.ui.icons.LucideIcons
import com.developersforrum.company.app.ui.theme.JetBrainsMonoFamily
import com.developersforrum.company.app.ui.theme.LocalTelefamPalette
import com.developersforrum.company.app.ui.theme.PlusJakartaFamily
import com.developersforrum.company.app.ui.theme.TelefamCrimsonBright
import com.developersforrum.company.app.ui.theme.TelefamFriendsGreen
import com.developersforrum.company.app.ui.theme.TelefamWhite

@Composable
fun PostPublishProgressScreen(
    composer: PostComposerState,
    onRetry: () -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalTelefamPalette.current

    BackHandler(enabled = composer.publishStep == PostPublishStep.POSTED || composer.publishStep == PostPublishStep.FAILED) {
        onDone()
    }

    val targetOverallProgress = when (composer.publishStep) {
        PostPublishStep.IDLE -> 0f
        PostPublishStep.UPLOADING -> (composer.uploadProgressPct / 100f) * 0.5f
        PostPublishStep.PROCESSING -> 0.5f + ((composer.serverProgressPct / 100f) * 0.45f)
        PostPublishStep.POSTED -> 1f
        PostPublishStep.FAILED -> (composer.uploadProgressPct / 100f) * 0.5f
    }
    val animatedProgress by animateFloatAsState(
        targetValue = targetOverallProgress.coerceIn(0f, 1f),
        label = "post_progress"
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(palette.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 440.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(palette.cardBackground)
                .border(1.dp, palette.cardBorder, RoundedCornerShape(24.dp))
                .padding(24.dp)
                .testTag("post_publish_progress_card"),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            LinearProgressIndicator(
                progress = { animatedProgress },
                color = if (composer.publishStep == PostPublishStep.POSTED) TelefamFriendsGreen else TelefamCrimsonBright,
                trackColor = palette.inputBorder,
                strokeCap = StrokeCap.Round,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(CircleShape)
            )

            // Strictly 3 steps: Uploading -> Processing -> Posted
            PublishStepRow(
                title = stringResource(R.string.post_step_uploading),
                icon = LucideIcons.UploadCloud,
                isActive = composer.publishStep == PostPublishStep.UPLOADING,
                isCompleted = composer.publishStep == PostPublishStep.PROCESSING || composer.publishStep == PostPublishStep.POSTED,
                trailingText = if (composer.publishStep == PostPublishStep.UPLOADING) "${composer.uploadProgressPct}%" else null
            )

            PublishStepRow(
                title = stringResource(R.string.post_step_processing),
                icon = LucideIcons.Cpu,
                isActive = composer.publishStep == PostPublishStep.PROCESSING,
                isCompleted = composer.publishStep == PostPublishStep.POSTED,
                trailingText = if (composer.publishStep == PostPublishStep.PROCESSING) "${composer.serverProgressPct}%" else null
            )

            PublishStepRow(
                title = stringResource(R.string.post_step_posted),
                icon = LucideIcons.CheckCircle2,
                isActive = false,
                isCompleted = composer.publishStep == PostPublishStep.POSTED,
                trailingText = null
            )

            if (composer.publishStep == PostPublishStep.FAILED) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(TelefamCrimsonBright.copy(alpha = 0.14f))
                        .border(1.dp, TelefamCrimsonBright.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    if (composer.isNetworkUnreachable) {
                        Icon(
                            imageVector = LucideIcons.WifiOff,
                            contentDescription = stringResource(R.string.no_internet_banner),
                            tint = TelefamCrimsonBright,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                    }
                    Text(
                        text = if (composer.isNetworkUnreachable) {
                            stringResource(R.string.no_internet_banner)
                        } else {
                            composer.publishErrorMessage ?: stringResource(R.string.generic_error_release)
                        },
                        color = palette.textPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(46.dp)
                            .clip(CircleShape)
                            .background(palette.inputBackground)
                            .border(1.dp, palette.inputBorder, CircleShape)
                            .clickable(role = Role.Button, onClick = onDone),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = stringResource(R.string.action_cancel),
                            color = palette.textPrimary,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 14.sp
                        )
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(46.dp)
                            .clip(CircleShape)
                            .background(TelefamCrimsonBright)
                            .clickable(role = Role.Button, onClick = onRetry)
                            .testTag("post_retry_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = stringResource(R.string.post_retry_publish),
                            color = TelefamWhite,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp
                        )
                    }
                }
            }

            if (composer.publishStep == PostPublishStep.POSTED) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .clip(CircleShape)
                        .background(TelefamCrimsonBright)
                        .clickable(role = Role.Button, onClick = onDone)
                        .testTag("post_done_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = stringResource(R.string.action_done),
                        color = TelefamWhite,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun PublishStepRow(
    title: String,
    icon: ImageVector,
    isActive: Boolean,
    isCompleted: Boolean,
    trailingText: String?
) {
    val palette = LocalTelefamPalette.current
    val badgeBg = when {
        isCompleted -> TelefamFriendsGreen.copy(alpha = 0.16f)
        isActive -> TelefamCrimsonBright.copy(alpha = 0.18f)
        else -> palette.inputBackground
    }
    val badgeBorder = when {
        isCompleted -> TelefamFriendsGreen
        isActive -> TelefamCrimsonBright
        else -> palette.inputBorder
    }
    val tint = when {
        isCompleted -> TelefamFriendsGreen
        isActive -> TelefamCrimsonBright
        else -> palette.textSecondary
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(badgeBg)
                    .border(1.3.dp, badgeBorder, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                if (isActive) {
                    CircularProgressIndicator(
                        color = TelefamCrimsonBright,
                        strokeWidth = 2.5.dp,
                        modifier = Modifier.size(20.dp)
                    )
                } else {
                    Icon(
                        imageVector = if (isCompleted) LucideIcons.Check else icon,
                        contentDescription = title,
                        tint = tint,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Text(
                text = title,
                fontFamily = PlusJakartaFamily,
                fontWeight = if (isActive || isCompleted) FontWeight.Bold else FontWeight.Medium,
                fontSize = 16.sp,
                color = if (isActive || isCompleted) palette.textPrimary else palette.textSecondary
            )
        }

        if (!trailingText.isNullOrBlank()) {
            Text(
                text = trailingText,
                fontFamily = JetBrainsMonoFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp,
                color = TelefamCrimsonBright
            )
        }
    }
}
