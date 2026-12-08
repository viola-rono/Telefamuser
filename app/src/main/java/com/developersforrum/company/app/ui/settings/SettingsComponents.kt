package com.developersforrum.company.app.ui.settings

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.developersforrum.company.app.R
import com.developersforrum.company.app.ui.icons.LucideIcons
import com.developersforrum.company.app.ui.theme.LocalTelefamPalette
import com.developersforrum.company.app.ui.theme.PlusJakartaFamily
import com.developersforrum.company.app.ui.theme.TelefamCrimson
import com.developersforrum.company.app.ui.theme.TelefamCrimsonBright
import com.developersforrum.company.app.ui.theme.TelefamWhite

@Composable
fun SettingsTopBar(
    title: String,
    onBack: () -> Unit,
    rightAction: (@Composable () -> Unit)? = null
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(TelefamCrimson)
            .statusBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
                .padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("settings_back_button")
            ) {
                Icon(
                    imageVector = LucideIcons.ChevronLeft,
                    contentDescription = stringResource(R.string.cd_back),
                    tint = TelefamWhite,
                    modifier = Modifier.size(24.dp)
                )
            }

            Text(
                text = title,
                fontFamily = PlusJakartaFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp,
                color = TelefamWhite,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )

            Box(
                modifier = Modifier.size(48.dp),
                contentAlignment = Alignment.Center
            ) {
                if (rightAction != null) {
                    rightAction()
                }
            }
        }
    }
}

@Composable
fun SettingsNetworkStatusBanner(
    isOffline: Boolean,
    pendingSyncCount: Int
) {
    val palette = LocalTelefamPalette.current
    if (!isOffline && pendingSyncCount <= 0) return

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 12.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(TelefamCrimsonBright.copy(alpha = 0.12f))
            .border(1.dp, TelefamCrimsonBright.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .testTag("settings_network_banner"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = if (isOffline) LucideIcons.WifiOff else LucideIcons.RefreshCw,
            contentDescription = null,
            tint = TelefamCrimsonBright,
            modifier = Modifier.size(16.dp)
        )
        Text(
            text = if (isOffline) {
                stringResource(R.string.no_internet_banner)
            } else {
                stringResource(R.string.settings_pending_sync)
            },
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            color = palette.textPrimary
        )
    }
}

@Composable
fun SettingsSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalTelefamPalette.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(46.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(palette.inputBackground)
            .border(1.dp, palette.inputBorder, RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = LucideIcons.Search,
            contentDescription = stringResource(R.string.cd_search),
            tint = palette.textSecondary,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(10.dp))
        Box(modifier = Modifier.weight(1f)) {
            if (query.isEmpty()) {
                Text(
                    text = stringResource(R.string.settings_search_hint),
                    fontSize = 14.sp,
                    color = palette.textSecondary
                )
            }
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium.copy(
                    color = palette.textPrimary,
                    fontSize = 14.sp
                ),
                cursorBrush = SolidColor(TelefamCrimsonBright),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_search_input")
            )
        }
        if (query.isNotEmpty()) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .clickable(role = Role.Button, onClick = onClear)
                    .testTag("settings_search_clear"),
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
}

@Composable
fun SettingsSectionTitle(
    title: String,
    modifier: Modifier = Modifier
) {
    val palette = LocalTelefamPalette.current
    Text(
        text = title,
        fontFamily = PlusJakartaFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        color = palette.textSecondary,
        modifier = modifier.padding(start = 4.dp, bottom = 8.dp)
    )
}

@Composable
fun SettingsCardGroup(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val palette = LocalTelefamPalette.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(palette.cardBackground)
            .border(1.dp, palette.cardBorder, RoundedCornerShape(16.dp)),
        content = content
    )
}

@Composable
fun SettingsMenuRow(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    trailingText: String? = null,
    onClick: () -> Unit,
    testTag: String
) {
    val palette = LocalTelefamPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(TelefamCrimson),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = TelefamWhite,
                modifier = Modifier.size(18.dp)
            )
        }

        Spacer(modifier = Modifier.width(14.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = palette.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    fontSize = 12.5.sp,
                    color = palette.textSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        if (!trailingText.isNullOrBlank()) {
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = trailingText,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Medium,
                color = palette.textSecondary
            )
        }

        Spacer(modifier = Modifier.width(8.dp))

        Icon(
            imageVector = LucideIcons.ChevronRight,
            contentDescription = null,
            tint = TelefamCrimson,
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
fun SettingsSwitchRow(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    val palette = LocalTelefamPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 58.dp)
            .clickable(enabled = enabled, role = Role.Switch) { onCheckedChange(!checked) }
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(TelefamCrimson),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = TelefamWhite,
                modifier = Modifier.size(17.dp)
            )
        }

        Spacer(modifier = Modifier.width(14.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontSize = 14.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = palette.textPrimary
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    fontSize = 12.sp,
                    color = palette.textSecondary
                )
            }
        }

        Spacer(modifier = Modifier.width(10.dp))

        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled,
            colors = SwitchDefaults.colors(
                checkedThumbColor = TelefamWhite,
                checkedTrackColor = TelefamCrimson,
                uncheckedThumbColor = palette.textSecondary,
                uncheckedTrackColor = palette.inputBackground
            )
        )
    }
}

@Composable
fun SettingsScopeRow(
    icon: ImageVector,
    title: String,
    scopeValue: String,
    onClick: () -> Unit,
    testTag: String
) {
    val label = localizedScopeLabel(scopeValue)
    SettingsMenuRow(
        icon = icon,
        title = title,
        subtitle = null,
        trailingText = label,
        onClick = onClick,
        testTag = testTag
    )
}

@Composable
fun localizedScopeLabel(scopeValue: String): String {
    return when (scopeValue.lowercase()) {
        "friends" -> stringResource(R.string.scope_friends)
        "nobody", "off" -> stringResource(R.string.scope_nobody)
        else -> stringResource(R.string.scope_anyone)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScopePickerSheet(
    title: String,
    selectedScope: String,
    includeFriends: Boolean,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalTelefamPalette.current
    val options = if (includeFriends) {
        listOf(
            "anyone" to stringResource(R.string.scope_anyone),
            "friends" to stringResource(R.string.scope_friends),
            "nobody" to stringResource(R.string.scope_nobody)
        )
    } else {
        listOf(
            "anyone" to stringResource(R.string.scope_anyone),
            "nobody" to stringResource(R.string.scope_nobody)
        )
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
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 10.dp)
                .padding(bottom = 24.dp)
        ) {
            Text(
                text = title,
                fontFamily = PlusJakartaFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp,
                color = palette.textPrimary
            )
            Spacer(modifier = Modifier.height(14.dp))

            SettingsCardGroup {
                options.forEachIndexed { idx, (code, label) ->
                    val isSelected = selectedScope.equals(code, ignoreCase = true)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .clickable(role = Role.RadioButton) {
                                onSelect(code)
                                onDismiss()
                            }
                            .padding(horizontal = 16.dp, vertical = 14.dp)
                            .testTag("scope_option_$code"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = label,
                            fontSize = 15.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            color = if (isSelected) TelefamCrimsonBright else palette.textPrimary
                        )
                        if (isSelected) {
                            Icon(
                                imageVector = LucideIcons.Check,
                                contentDescription = label,
                                tint = TelefamCrimsonBright,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    if (idx < options.lastIndex) {
                        HorizontalDivider(color = palette.divider)
                    }
                }
            }
        }
    }
}

fun saveJsonToDownloadsMediaStore(
    context: Context,
    fileName: String,
    jsonBytes: ByteArray
): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return false
    return runCatching {
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, fileName)
            put(MediaStore.Downloads.MIME_TYPE, "application/json")
            put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/Telefam")
            put(MediaStore.Downloads.IS_PENDING, 1)
        }
        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return false
        resolver.openOutputStream(uri)?.use { it.write(jsonBytes) } ?: return false
        values.clear()
        values.put(MediaStore.Downloads.IS_PENDING, 0)
        resolver.update(uri, values, null, null)
        true
    }.getOrDefault(false)
}

fun saveQrBitmapToPicturesMediaStore(
    context: Context,
    fileName: String,
    bitmap: Bitmap
): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return false
    return runCatching {
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/Telefam")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return false
        resolver.openOutputStream(uri)?.use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        } ?: return false
        values.clear()
        values.put(MediaStore.Images.Media.IS_PENDING, 0)
        resolver.update(uri, values, null, null)
        true
    }.getOrDefault(false)
}
