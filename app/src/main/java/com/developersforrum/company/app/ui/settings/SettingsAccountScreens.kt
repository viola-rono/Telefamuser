package com.developersforrum.company.app.ui.settings

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Paint
import android.graphics.Path as AndroidPath
import android.graphics.Rect
import android.graphics.RectF as AndroidRectF
import android.graphics.Typeface
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.toColorInt
import coil.ImageLoader
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.developersforrum.company.app.R
import com.developersforrum.company.app.nativecore.NativeAuthEngine
import com.developersforrum.company.app.ui.auth.AuthUiState
import com.developersforrum.company.app.ui.auth.DeleteAccountStep
import com.developersforrum.company.app.ui.icons.LucideIcons
import com.developersforrum.company.app.ui.theme.JetBrainsMonoFamily
import com.developersforrum.company.app.ui.theme.LocalTelefamPalette
import com.developersforrum.company.app.ui.theme.PlusJakartaFamily
import com.developersforrum.company.app.ui.theme.TelefamCrimson
import com.developersforrum.company.app.ui.theme.TelefamCrimsonBright
import com.developersforrum.company.app.ui.theme.TelefamCrimsonDeep
import com.developersforrum.company.app.ui.theme.TelefamFriendsGreen
import com.developersforrum.company.app.ui.theme.TelefamWhite
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File

@Composable
fun AddAccountSubscreen(
    uiState: AuthUiState,
    coilLoader: ImageLoader,
    onSwitchAccount: (String) -> Unit,
    onRemoveAccount: (String) -> Unit,
    onStartAddAccount: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalTelefamPalette.current
    val context = LocalContext.current

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        SettingsNetworkStatusBanner(
            isOffline = uiState.isNetworkUnreachable,
            pendingSyncCount = uiState.pendingSyncCount
        )

        SettingsSectionTitle(title = stringResource(R.string.accounts_saved_title))

        SettingsCardGroup {
            uiState.savedAccounts.forEachIndexed { idx, acct ->
                val avatarSrc: Any? = when {
                    acct.localAvatarPath.isNotBlank() && File(acct.localAvatarPath).exists() -> File(acct.localAvatarPath)
                    acct.avatarUrl.isNotBlank() -> acct.avatarUrl
                    else -> null
                }
                val initial = acct.displayName.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "T"
                val methodIcon = if (acct.authMethod == "google") LucideIcons.ShieldCheck else LucideIcons.Phone

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp)
                        .testTag("saved_account_${acct.userId}"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(modifier = Modifier.size(46.dp)) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(
                                    Brush.linearGradient(listOf(TelefamCrimsonBright, TelefamCrimsonDeep))
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            if (avatarSrc != null) {
                                AsyncImage(
                                    model = ImageRequest.Builder(context)
                                        .data(avatarSrc)
                                        .crossfade(true)
                                        .build(),
                                    imageLoader = coilLoader,
                                    contentDescription = acct.displayName,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Text(
                                    text = initial,
                                    color = TelefamWhite,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 18.sp
                                )
                            }
                        }

                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .size(18.dp)
                                .clip(CircleShape)
                                .background(palette.cardBackground)
                                .border(1.dp, palette.cardBorder, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = methodIcon,
                                contentDescription = acct.authMethod,
                                tint = TelefamCrimsonBright,
                                modifier = Modifier.size(11.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = acct.displayName.ifBlank { "telefamuser" },
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = palette.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (acct.isActive) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(TelefamFriendsGreen)
                                )
                            }
                        }
                        Text(
                            text = "@${acct.username.ifBlank { "telefamuser" }}",
                            fontSize = 12.5.sp,
                            color = palette.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (!acct.isActive) {
                            OutlinedButton(
                                onClick = { onSwitchAccount(acct.userId) },
                                shape = RoundedCornerShape(50),
                                border = BorderStroke(1.dp, TelefamCrimson),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                modifier = Modifier
                                    .height(36.dp)
                                    .testTag("switch_account_${acct.userId}")
                            ) {
                                Text(
                                    text = stringResource(R.string.accounts_switch),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = TelefamCrimson
                                )
                            }
                        }

                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(palette.inputBackground)
                                .border(1.dp, palette.inputBorder, CircleShape)
                                .clickable(role = Role.Button) { onRemoveAccount(acct.userId) }
                                .testTag("remove_account_${acct.userId}"),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = LucideIcons.Trash2,
                                contentDescription = stringResource(R.string.accounts_remove),
                                tint = palette.textSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }

                if (idx < uiState.savedAccounts.lastIndex) {
                    HorizontalDivider(color = palette.divider)
                }
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        Button(
            onClick = onStartAddAccount,
            shape = RoundedCornerShape(50),
            colors = ButtonDefaults.buttonColors(
                containerColor = TelefamCrimson,
                contentColor = TelefamWhite
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .testTag("add_new_account_button")
        ) {
            Icon(
                imageVector = LucideIcons.UserPlus,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = stringResource(R.string.accounts_add_new),
                fontWeight = FontWeight.SemiBold,
                fontSize = 15.sp
            )
        }
    }
}

@Composable
fun DeleteAccountSubscreen(
    uiState: AuthUiState,
    onSelectReason: (String) -> Unit,
    onUpdateCustomNote: (String) -> Unit,
    onProceedExport: () -> Unit,
    onExportData: ((String) -> Unit) -> Unit,
    onProceedVerify: () -> Unit,
    onSendDeleteOtp: () -> Unit,
    onConfirmDeletePhone: (String) -> Unit,
    onConfirmDeleteGoogle: () -> Unit,
    onCompleteDeletion: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalTelefamPalette.current
    val context = LocalContext.current
    val session = uiState.session
    var pendingExportJson by remember { mutableStateOf<String?>(null) }
    var dataSaved by remember { mutableStateOf(false) }
    var otpInput by remember { mutableStateOf("") }

    val createJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        val json = pendingExportJson ?: return@rememberLauncherForActivityResult
        if (uri != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(json.toByteArray(Charsets.UTF_8))
                }
            }.onSuccess {
                dataSaved = true
            }
        }
    }

    val reasonOptions = listOf(
        "taking_break" to stringResource(R.string.delete_reason_break),
        "privacy" to stringResource(R.string.delete_reason_privacy),
        "notifications" to stringResource(R.string.delete_reason_notifications),
        "second_account" to stringResource(R.string.delete_reason_second_account),
        "other" to stringResource(R.string.delete_reason_other)
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        SettingsNetworkStatusBanner(
            isOffline = uiState.isNetworkUnreachable,
            pendingSyncCount = uiState.pendingSyncCount
        )

        // Step Progress Indicator
        val activeIndex = when (uiState.deleteStep) {
            DeleteAccountStep.REASON -> 0
            DeleteAccountStep.DATA_EXPORT -> 1
            DeleteAccountStep.VERIFY_OWNERSHIP -> 2
            DeleteAccountStep.SCHEDULED_DONE -> 3
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 18.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            repeat(4) { stepIdx ->
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(
                            if (stepIdx <= activeIndex) TelefamCrimson else palette.divider
                        )
                )
            }
        }

        when (uiState.deleteStep) {
            DeleteAccountStep.REASON -> {
                Text(
                    text = stringResource(R.string.delete_step_reason_title),
                    fontFamily = PlusJakartaFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                    color = palette.textPrimary
                )
                Spacer(modifier = Modifier.height(12.dp))

                SettingsCardGroup {
                    reasonOptions.forEachIndexed { idx, (code, label) ->
                        val selected = uiState.deleteReasonCode == code
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(role = Role.RadioButton) { onSelectReason(code) }
                                .padding(horizontal = 16.dp, vertical = 14.dp)
                                .testTag("delete_reason_$code"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = label,
                                fontSize = 14.5.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (selected) TelefamCrimsonBright else palette.textPrimary
                            )
                            Box(
                                modifier = Modifier
                                    .size(20.dp)
                                    .clip(CircleShape)
                                    .border(
                                        width = if (selected) 6.dp else 1.5.dp,
                                        color = if (selected) TelefamCrimson else palette.inputBorder,
                                        shape = CircleShape
                                    )
                            )
                        }
                        if (idx < reasonOptions.lastIndex) {
                            HorizontalDivider(color = palette.divider)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(96.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(palette.inputBackground)
                        .border(1.dp, palette.inputBorder, RoundedCornerShape(14.dp))
                        .padding(14.dp)
                ) {
                    if (uiState.deleteCustomNote.isEmpty()) {
                        Text(
                            text = stringResource(R.string.delete_note_hint),
                            fontSize = 14.sp,
                            color = palette.textSecondary
                        )
                    }
                    BasicTextField(
                        value = uiState.deleteCustomNote,
                        onValueChange = onUpdateCustomNote,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(color = palette.textPrimary),
                        cursorBrush = SolidColor(TelefamCrimsonBright),
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("delete_reason_note_input")
                    )
                }

                Spacer(modifier = Modifier.height(22.dp))

                Button(
                    onClick = onProceedExport,
                    shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = TelefamCrimson,
                        contentColor = TelefamWhite
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("delete_next_to_export")
                ) {
                    Text(
                        text = stringResource(R.string.delete_continue),
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            DeleteAccountStep.DATA_EXPORT -> {
                SettingsCardGroup(modifier = Modifier.padding(bottom = 18.dp)) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            modifier = Modifier
                                .size(54.dp)
                                .clip(CircleShape)
                                .background(TelefamCrimson.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (dataSaved) LucideIcons.CheckCircle2 else LucideIcons.Download,
                                contentDescription = null,
                                tint = TelefamCrimson,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = stringResource(R.string.delete_step_export_title),
                            fontFamily = PlusJakartaFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp,
                            color = palette.textPrimary
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = stringResource(R.string.delete_step_export_desc),
                            fontSize = 13.5.sp,
                            color = palette.textSecondary,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(18.dp))

                        OutlinedButton(
                            onClick = {
                                onExportData { json ->
                                    val fname = "telefam_export_${System.currentTimeMillis()}.json"
                                    val savedDirect = saveJsonToDownloadsMediaStore(
                                        context = context,
                                        fileName = fname,
                                        jsonBytes = json.toByteArray(Charsets.UTF_8)
                                    )
                                    if (savedDirect) {
                                        dataSaved = true
                                    } else {
                                        pendingExportJson = json
                                        createJsonLauncher.launch(fname)
                                    }
                                }
                            },
                            enabled = !uiState.isExportingData && !uiState.isNetworkUnreachable,
                            shape = RoundedCornerShape(50),
                            border = BorderStroke(1.2.dp, TelefamCrimson),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("delete_download_data_button")
                        ) {
                            if (uiState.isExportingData) {
                                CircularProgressIndicator(
                                    color = TelefamCrimson,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(18.dp)
                                )
                            } else {
                                Icon(
                                    imageVector = if (dataSaved) LucideIcons.Check else LucideIcons.Download,
                                    contentDescription = null,
                                    tint = TelefamCrimson,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = if (dataSaved) {
                                        stringResource(R.string.delete_export_saved)
                                    } else {
                                        stringResource(R.string.delete_download_data)
                                    },
                                    color = TelefamCrimson,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }

                if (!uiState.deleteErrorMessage.isNullOrBlank()) {
                    Text(
                        text = uiState.deleteErrorMessage,
                        color = TelefamCrimsonBright,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(bottom = 12.dp)
                    )
                }

                Button(
                    onClick = onProceedVerify,
                    shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = TelefamCrimson,
                        contentColor = TelefamWhite
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("delete_next_to_verify")
                ) {
                    Text(
                        text = stringResource(R.string.delete_continue),
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            DeleteAccountStep.VERIFY_OWNERSHIP -> {
                val isGoogleAuth = session?.authMethod.equals("google", ignoreCase = true)

                SettingsCardGroup(modifier = Modifier.padding(bottom = 18.dp)) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(TelefamCrimson.copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = LucideIcons.KeyRound,
                                    contentDescription = null,
                                    tint = TelefamCrimson,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Text(
                                text = stringResource(R.string.delete_verify_title),
                                fontFamily = PlusJakartaFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 17.sp,
                                color = palette.textPrimary
                            )
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        if (isGoogleAuth) {
                            Text(
                                text = session?.email?.ifBlank { session.displayName }.orEmpty(),
                                fontSize = 14.sp,
                                color = palette.textSecondary
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            Button(
                                onClick = onConfirmDeleteGoogle,
                                enabled = !uiState.isDeletingAccount && !uiState.isNetworkUnreachable,
                                shape = RoundedCornerShape(50),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = TelefamCrimson,
                                    contentColor = TelefamWhite
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(50.dp)
                                    .testTag("delete_verify_google_button")
                            ) {
                                if (uiState.isDeletingAccount) {
                                    CircularProgressIndicator(
                                        color = TelefamWhite,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(18.dp)
                                    )
                                } else {
                                    Text(
                                        text = stringResource(R.string.delete_verify_google_btn),
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        } else {
                            Text(
                                text = session?.phoneDisplay.orEmpty(),
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = palette.textPrimary
                            )
                            Spacer(modifier = Modifier.height(12.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(palette.inputBackground)
                                        .border(1.dp, palette.inputBorder, RoundedCornerShape(12.dp))
                                        .padding(horizontal = 14.dp),
                                    contentAlignment = Alignment.CenterStart
                                ) {
                                    if (otpInput.isEmpty()) {
                                        Text(
                                            text = stringResource(R.string.delete_otp_hint),
                                            fontSize = 14.sp,
                                            color = palette.textSecondary
                                        )
                                    }
                                    BasicTextField(
                                        value = otpInput,
                                        onValueChange = { otpInput = it.filter(Char::isDigit).take(6) },
                                        singleLine = true,
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                                        textStyle = MaterialTheme.typography.bodyMedium.copy(
                                            color = palette.textPrimary,
                                            fontFamily = JetBrainsMonoFamily
                                        ),
                                        cursorBrush = SolidColor(TelefamCrimsonBright),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("delete_otp_input")
                                    )
                                }

                                OutlinedButton(
                                    onClick = onSendDeleteOtp,
                                    enabled = !uiState.isSendingDeleteOtp &&
                                        uiState.remainingCooldownSeconds == 0L &&
                                        !uiState.isNetworkUnreachable,
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, TelefamCrimson),
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("delete_send_otp_button")
                                ) {
                                    if (uiState.isSendingDeleteOtp) {
                                        CircularProgressIndicator(
                                            color = TelefamCrimson,
                                            strokeWidth = 2.dp,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    } else {
                                        Text(
                                            text = if (uiState.remainingCooldownSeconds > 0L) {
                                                uiState.cooldownFormatted
                                            } else {
                                                stringResource(R.string.delete_send_code)
                                            },
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = TelefamCrimson
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(16.dp))

                            Button(
                                onClick = { onConfirmDeletePhone(otpInput) },
                                enabled = otpInput.length == 6 && !uiState.isDeletingAccount && !uiState.isNetworkUnreachable,
                                shape = RoundedCornerShape(50),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = TelefamCrimson,
                                    contentColor = TelefamWhite
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(50.dp)
                                    .testTag("delete_verify_phone_button")
                            ) {
                                if (uiState.isDeletingAccount) {
                                    CircularProgressIndicator(
                                        color = TelefamWhite,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(18.dp)
                                    )
                                } else {
                                    Text(
                                        text = stringResource(R.string.delete_verify_phone_btn),
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }

                        if (!uiState.deleteErrorMessage.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = uiState.deleteErrorMessage,
                                color = TelefamCrimsonBright,
                                fontSize = 13.sp
                            )
                        }
                    }
                }
            }

            DeleteAccountStep.SCHEDULED_DONE -> {
                SettingsCardGroup(modifier = Modifier.padding(bottom = 18.dp)) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            modifier = Modifier
                                .size(58.dp)
                                .clip(CircleShape)
                                .background(TelefamCrimson.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = LucideIcons.AlertTriangle,
                                contentDescription = null,
                                tint = TelefamCrimson,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = stringResource(R.string.delete_scheduled_title),
                            fontFamily = PlusJakartaFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 19.sp,
                            color = palette.textPrimary
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = stringResource(R.string.delete_scheduled_body),
                            fontSize = 13.5.sp,
                            color = palette.textSecondary,
                            textAlign = TextAlign.Center
                        )
                        if (uiState.deleteScheduledPurgeAt.isNotBlank()) {
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = "${stringResource(R.string.delete_purge_date_label)}: ${uiState.deleteScheduledPurgeAt.take(10)}",
                                fontFamily = JetBrainsMonoFamily,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = TelefamCrimsonBright
                            )
                        }
                    }
                }

                Button(
                    onClick = onCompleteDeletion,
                    shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = TelefamCrimson,
                        contentColor = TelefamWhite
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("delete_scheduled_done_button")
                ) {
                    Text(
                        text = stringResource(R.string.action_done),
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

@Composable
fun ShareProfileSubscreen(
    uiState: AuthUiState,
    coilLoader: ImageLoader,
    onSelectQrColor: (String) -> Unit,
    onResetQrColor: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalTelefamPalette.current
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val session = uiState.session ?: return
    val handle = session.username.ifBlank { "telefamuser" }
    val displayName = session.displayName.ifBlank { "telefamuser" }
    val avatarInitial = displayName.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "T"
    val profileUrl = remember(handle) { NativeAuthEngine.buildPublicProfileLink(handle) }
    val qrMatrix = remember(profileUrl) { NativeAuthEngine.generateQrMatrix(profileUrl) }

    val qrColors = listOf(
        "#D30712",
        "#111116",
        "#1D4ED8",
        "#047857",
        "#7C3AED",
        "#D97706",
        "#DB2777"
    )
    val activeQrColor = remember(uiState.qrHexColor) {
        runCatching { Color(uiState.qrHexColor.toColorInt()) }.getOrDefault(TelefamCrimson)
    }

    var copiedLink by remember { mutableStateOf(false) }
    var qrSaved by remember { mutableStateOf(false) }
    var pendingQrBitmap by remember { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(copiedLink) {
        if (copiedLink) {
            delay(1800L)
            copiedLink = false
        }
    }
    LaunchedEffect(qrSaved) {
        if (qrSaved) {
            delay(2200L)
            qrSaved = false
        }
    }

    val createPngLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("image/png")
    ) { uri ->
        val bmp = pendingQrBitmap ?: return@rememberLauncherForActivityResult
        if (uri != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
                }
            }.onSuccess { qrSaved = true }
        }
        pendingQrBitmap = null
    }

    var ownerAvatarBitmap by remember { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(session.localAvatarPath, session.avatarUrl) {
        ownerAvatarBitmap = withContext(Dispatchers.IO) {
            if (session.localAvatarPath.isNotBlank() && File(session.localAvatarPath).exists()) {
                BitmapFactory.decodeFile(session.localAvatarPath)
            } else {
                null
            }
        }
    }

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
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // High-contrast crisp QR container with center owner avatar
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.76f)
                        .aspectRatio(1f)
                        .clip(RoundedCornerShape(20.dp))
                        .background(TelefamWhite)
                        .border(2.dp, activeQrColor.copy(alpha = 0.2f), RoundedCornerShape(20.dp))
                        .padding(14.dp)
                        .testTag("qr_code_preview"),
                    contentAlignment = Alignment.Center
                ) {
                    if (qrMatrix.valid && qrMatrix.size > 0) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val dim = qrMatrix.size
                            val moduleSize = size.width / dim.toFloat()
                            val centerExclusionStart = (dim * 0.36f)
                            val centerExclusionEnd = (dim * 0.64f)

                            for (r in 0 until dim) {
                                for (c in 0 until dim) {
                                    val idx = r * dim + c
                                    if (idx >= qrMatrix.modules.length) continue
                                    if (qrMatrix.modules[idx] != '1') continue

                                    // Leave clean circular/square center bed for owner avatar
                                    if (r >= centerExclusionStart && r <= centerExclusionEnd &&
                                        c >= centerExclusionStart && c <= centerExclusionEnd
                                    ) {
                                        continue
                                    }

                                    drawRoundRect(
                                        color = activeQrColor,
                                        topLeft = Offset(c * moduleSize, r * moduleSize),
                                        size = Size(moduleSize * 0.94f, moduleSize * 0.94f),
                                        cornerRadius = CornerRadius(moduleSize * 0.2f, moduleSize * 0.2f)
                                    )
                                }
                            }
                        }
                    }

                    // Center Owner Avatar Cutout
                    Box(
                        modifier = Modifier
                            .size(62.dp)
                            .clip(CircleShape)
                            .background(TelefamWhite)
                            .padding(4.dp)
                            .clip(CircleShape)
                            .background(activeQrColor),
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
                                fontSize = 24.sp,
                                color = TelefamWhite
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                Text(
                    text = displayName,
                    fontFamily = PlusJakartaFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp,
                    color = palette.textPrimary
                )
                Text(
                    text = profileUrl,
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 12.sp,
                    color = activeQrColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Spacer(modifier = Modifier.height(18.dp))

                // Preset Color Swatch Icons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    qrColors.forEach { hex ->
                        val swatchColor = Color(hex.toColorInt())
                        val selected = uiState.qrHexColor.equals(hex, ignoreCase = true)
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(swatchColor)
                                .border(
                                    width = if (selected) 3.dp else 1.dp,
                                    color = if (selected) palette.textPrimary else Color(0x33000000),
                                    shape = CircleShape
                                )
                                .clickable(role = Role.Button) { onSelectQrColor(hex) }
                                .testTag("qr_color_${hex.removePrefix("#")}"),
                            contentAlignment = Alignment.Center
                        ) {
                            if (selected) {
                                Icon(
                                    imageVector = LucideIcons.Check,
                                    contentDescription = hex,
                                    tint = TelefamWhite,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))

                // Action Row: Download, Reset, Copy, Share (crisp icons + 1-word labels)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    QrActionChip(
                        icon = if (qrSaved) LucideIcons.Check else LucideIcons.Download,
                        label = stringResource(if (qrSaved) R.string.qr_saved else R.string.qr_download),
                        onClick = {
                            if (qrMatrix.valid) {
                                val bmp = renderQrBitmapWithAvatar(
                                    modules = qrMatrix.modules,
                                    matrixSize = qrMatrix.size,
                                    qrColor = activeQrColor.toArgb(),
                                    avatarInitial = avatarInitial,
                                    avatarBitmap = ownerAvatarBitmap
                                )
                                val fname = "telefam_qr_$handle.png"
                                val savedDirect = saveQrBitmapToPicturesMediaStore(context, fname, bmp)
                                if (savedDirect) {
                                    qrSaved = true
                                } else {
                                    pendingQrBitmap = bmp
                                    createPngLauncher.launch(fname)
                                }
                            }
                        },
                        modifier = Modifier.weight(1f),
                        testTag = "qr_download_button"
                    )
                    QrActionChip(
                        icon = LucideIcons.RotateCcw,
                        label = stringResource(R.string.qr_reset),
                        onClick = onResetQrColor,
                        modifier = Modifier.weight(1f),
                        testTag = "qr_reset_button"
                    )
                    QrActionChip(
                        icon = if (copiedLink) LucideIcons.Check else LucideIcons.Copy,
                        label = stringResource(if (copiedLink) R.string.profile_copied else R.string.qr_copy),
                        onClick = {
                            clipboard.setText(AnnotatedString(profileUrl))
                            copiedLink = true
                        },
                        modifier = Modifier.weight(1f),
                        testTag = "qr_copy_button"
                    )
                    QrActionChip(
                        icon = LucideIcons.Share2,
                        label = stringResource(R.string.qr_share),
                        onClick = {
                            val intent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, profileUrl)
                            }
                            context.startActivity(
                                Intent.createChooser(intent, context.getString(R.string.settings_share_profile))
                            )
                        },
                        modifier = Modifier.weight(1f),
                        testTag = "qr_share_button"
                    )
                }
            }
        }
    }
}

@Composable
private fun QrActionChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    testTag: String
) {
    val palette = LocalTelefamPalette.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(palette.inputBackground)
            .border(1.dp, palette.inputBorder, RoundedCornerShape(14.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = 10.dp, horizontal = 4.dp)
            .testTag(testTag),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = TelefamCrimson,
            modifier = Modifier.size(18.dp)
        )
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = palette.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

private fun renderQrBitmapWithAvatar(
    modules: String,
    matrixSize: Int,
    qrColor: Int,
    avatarInitial: String,
    avatarBitmap: Bitmap?
): Bitmap {
    val pxSize = 960
    val padding = 88f
    val bitmap = Bitmap.createBitmap(pxSize, pxSize, Bitmap.Config.ARGB_8888)
    val canvas = AndroidCanvas(bitmap)
    canvas.drawColor(android.graphics.Color.WHITE)

    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = qrColor
        style = Paint.Style.FILL
    }
    val drawSize = pxSize - padding * 2f
    val modulePx = drawSize / matrixSize.toFloat()
    val exStart = matrixSize * 0.36f
    val exEnd = matrixSize * 0.64f

    for (r in 0 until matrixSize) {
        for (c in 0 until matrixSize) {
            val idx = r * matrixSize + c
            if (idx >= modules.length || modules[idx] != '1') continue
            if (r in exStart.toInt()..exEnd.toInt() && c in exStart.toInt()..exEnd.toInt()) continue
            val left = padding + c * modulePx
            val top = padding + r * modulePx
            canvas.drawRoundRect(
                AndroidRectF(left, top, left + modulePx * 0.94f, top + modulePx * 0.94f),
                modulePx * 0.2f,
                modulePx * 0.2f,
                paint
            )
        }
    }

    val centerX = pxSize / 2f
    val centerY = pxSize / 2f
    val outerRadius = drawSize * 0.145f
    val whitePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.WHITE }
    canvas.drawCircle(centerX, centerY, outerRadius, whitePaint)

    val innerRadius = outerRadius - 12f
    if (avatarBitmap != null && !avatarBitmap.isRecycled) {
        val clipPath = AndroidPath().apply {
            addCircle(centerX, centerY, innerRadius, AndroidPath.Direction.CW)
        }
        canvas.save()
        canvas.clipPath(clipPath)
        val destRect = Rect(
            (centerX - innerRadius).toInt(),
            (centerY - innerRadius).toInt(),
            (centerX + innerRadius).toInt(),
            (centerY + innerRadius).toInt()
        )
        canvas.drawBitmap(avatarBitmap, null, destRect, Paint(Paint.FILTER_BITMAP_FLAG))
        canvas.restore()
    } else {
        canvas.drawCircle(centerX, centerY, innerRadius, paint)
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            textSize = innerRadius * 1.05f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val yPos = centerY - (textPaint.descent() + textPaint.ascent()) / 2f
        canvas.drawText(avatarInitial, centerX, yPos, textPaint)
    }
    return bitmap
}
