package com.developersforrum.company.app.ui.profile

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.developersforrum.company.app.R
import com.developersforrum.company.app.nativecore.CountryItem
import com.developersforrum.company.app.ui.auth.AuthUiState
import com.developersforrum.company.app.ui.auth.CountryPickerSheet
import com.developersforrum.company.app.ui.icons.LucideIcons
import com.developersforrum.company.app.ui.theme.JetBrainsMonoFamily
import com.developersforrum.company.app.ui.theme.LocalTelefamPalette
import com.developersforrum.company.app.ui.theme.TelefamCrimson
import com.developersforrum.company.app.ui.theme.TelefamCrimsonBright
import com.developersforrum.company.app.ui.theme.TelefamWhite
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditProfileModal(
    uiState: AuthUiState,
    onDismiss: () -> Unit,
    onSaveProfile: (
        displayName: String,
        username: String,
        countryIso: String,
        gender: String,
        dateOfBirth: String,
        bio: String
    ) -> Unit,
    onSendProfilePhoneOtp: (countryIso: String, rawPhone: String) -> Unit,
    onVerifyProfilePhoneOtp: (otp: String) -> Unit
) {
    val palette = LocalTelefamPalette.current
    val session = uiState.session ?: return

    var displayName by remember(session.userId) { mutableStateOf(session.displayName.ifBlank { "telefamuser" }) }
    var username by remember(session.userId) { mutableStateOf(session.username.ifBlank { "telefamuser" }) }
    var selectedCountry by remember(session.userId, uiState.countries) {
        mutableStateOf(
            uiState.countries.firstOrNull { it.iso2.equals(session.countryIso, ignoreCase = true) }
                ?: uiState.selectedCountry
        )
    }
    var gender by remember(session.userId) { mutableStateOf(session.gender.ifBlank { "prefer_not_to_say" }) }
    var dob by remember(session.userId) { mutableStateOf(session.dateOfBirth) }
    var bio by remember(session.userId) { mutableStateOf(session.bio) }

    var showCountrySheet by remember { mutableStateOf(false) }
    var showPhoneCountrySheet by remember { mutableStateOf(false) }
    var showDobPicker by remember { mutableStateOf(false) }

    var showPhoneVerifyBox by remember { mutableStateOf(false) }
    var phoneCountry by remember { mutableStateOf(selectedCountry) }
    var phoneRaw by remember { mutableStateOf("") }
    var otpInput by remember { mutableStateOf("") }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Scaffold(
            containerColor = palette.background,
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding(),
            topBar = {
                Column(modifier = Modifier.fillMaxWidth()) {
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
                                .background(palette.iconButtonBg)
                                .border(1.dp, palette.iconButtonBorder, CircleShape)
                                .clickable(role = Role.Button, onClick = onDismiss)
                                .testTag("edit_profile_close"),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = LucideIcons.X,
                                contentDescription = stringResource(R.string.cd_close),
                                tint = palette.textPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        Text(
                            text = stringResource(R.string.profile_edit),
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = palette.textPrimary
                        )

                        Spacer(modifier = Modifier.size(48.dp))
                    }
                    HorizontalDivider(color = palette.navBorder, thickness = 1.dp)
                }
            },
            bottomBar = {
                // Pinned bottom bar so Save never overlaps inputs or system navigation bar
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(palette.background)
                ) {
                    HorizontalDivider(color = palette.navBorder, thickness = 1.dp)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 14.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Button(
                            onClick = {
                                onSaveProfile(
                                    displayName,
                                    username,
                                    selectedCountry.iso2,
                                    gender,
                                    dob,
                                    bio
                                )
                            },
                            enabled = !uiState.isSavingProfile,
                            shape = RoundedCornerShape(50),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = TelefamCrimsonBright,
                                contentColor = TelefamWhite
                            ),
                            modifier = Modifier
                                .widthIn(max = 520.dp)
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("edit_profile_save_button")
                        ) {
                            if (uiState.isSavingProfile) {
                                CircularProgressIndicator(
                                    color = TelefamWhite,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(20.dp)
                                )
                            } else {
                                Icon(
                                    imageVector = LucideIcons.Check,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = stringResource(R.string.action_save),
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            }
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Column(
                    modifier = Modifier
                        .widthIn(max = 520.dp)
                        .fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    if (!uiState.profileErrorMessage.isNullOrBlank()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(TelefamCrimsonBright.copy(alpha = 0.14f))
                                .border(1.dp, TelefamCrimsonBright.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                                .padding(12.dp)
                        ) {
                            Text(
                                text = uiState.profileErrorMessage,
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.textPrimary
                            )
                        }
                    }

                    val fieldColors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = TelefamCrimsonBright,
                        unfocusedBorderColor = palette.inputBorder,
                        focusedContainerColor = palette.inputBackground,
                        unfocusedContainerColor = palette.inputBackground,
                        focusedTextColor = palette.textPrimary,
                        unfocusedTextColor = palette.textPrimary,
                        focusedLabelColor = TelefamCrimsonBright,
                        unfocusedLabelColor = palette.textSecondary
                    )

                    OutlinedTextField(
                        value = displayName,
                        onValueChange = { displayName = it.take(40) },
                        label = { Text(stringResource(R.string.edit_display_name)) },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        colors = fieldColors,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("edit_display_name_input")
                    )

                    OutlinedTextField(
                        value = username,
                        onValueChange = { next ->
                            username = next.lowercase().filter { it.isLetterOrDigit() || it == '_' }.take(30)
                        },
                        label = { Text(stringResource(R.string.edit_username)) },
                        prefix = { Text("@", color = palette.textSecondary) },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        colors = fieldColors,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("edit_username_input")
                    )

                    // Country selector field
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(palette.inputBackground)
                            .border(1.dp, palette.inputBorder, RoundedCornerShape(16.dp))
                            .clickable(role = Role.Button) { showCountrySheet = true }
                            .padding(horizontal = 16.dp)
                            .testTag("edit_country_selector"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(text = selectedCountry.flag, fontSize = 20.sp)
                            Column {
                                Text(
                                    text = stringResource(R.string.edit_country),
                                    fontSize = 11.sp,
                                    color = palette.textSecondary
                                )
                                Text(
                                    text = selectedCountry.name,
                                    fontSize = 15.sp,
                                    color = palette.textPrimary
                                )
                            }
                        }
                        Icon(
                            imageVector = LucideIcons.ChevronDown,
                            contentDescription = null,
                            tint = palette.textSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    // Gender selector pills
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = stringResource(R.string.edit_gender),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = palette.textSecondary
                        )
                        val options = listOf(
                            "prefer_not_to_say" to stringResource(R.string.gender_prefer_not),
                            "male" to stringResource(R.string.gender_male),
                            "female" to stringResource(R.string.gender_female),
                            "non_binary" to stringResource(R.string.gender_non_binary),
                            "other" to stringResource(R.string.gender_other)
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            options.forEach { (key, label) ->
                                val active = gender == key
                                Box(
                                    modifier = Modifier
                                        .height(40.dp)
                                        .clip(RoundedCornerShape(50))
                                        .background(if (active) TelefamCrimsonBright else palette.inputBackground)
                                        .border(
                                            1.dp,
                                            if (active) TelefamCrimsonBright else palette.inputBorder,
                                            RoundedCornerShape(50)
                                        )
                                        .clickable(role = Role.RadioButton) { gender = key }
                                        .padding(horizontal = 14.dp)
                                        .testTag("gender_option_$key"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = label,
                                        fontSize = 13.sp,
                                        color = if (active) TelefamWhite else palette.textPrimary,
                                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal
                                    )
                                }
                            }
                        }
                    }

                    // Date of Birth selector
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(palette.inputBackground)
                            .border(1.dp, palette.inputBorder, RoundedCornerShape(16.dp))
                            .clickable(role = Role.Button) { showDobPicker = true }
                            .padding(horizontal = 16.dp)
                            .testTag("edit_dob_selector"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text(
                                text = stringResource(R.string.edit_dob),
                                fontSize = 11.sp,
                                color = palette.textSecondary
                            )
                            Text(
                                text = dob.ifBlank { "YYYY-MM-DD" },
                                fontFamily = JetBrainsMonoFamily,
                                fontSize = 15.sp,
                                color = if (dob.isBlank()) palette.textSecondary else palette.textPrimary
                            )
                        }
                        Icon(
                            imageVector = LucideIcons.Calendar,
                            contentDescription = stringResource(R.string.edit_dob),
                            tint = palette.textSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    // Bio field
                    OutlinedTextField(
                        value = bio,
                        onValueChange = { bio = it.take(160) },
                        label = { Text(stringResource(R.string.edit_bio)) },
                        supportingText = {
                            Text(
                                text = "${bio.length}/160",
                                fontFamily = JetBrainsMonoFamily,
                                fontSize = 11.sp
                            )
                        },
                        minLines = 3,
                        maxLines = 4,
                        shape = RoundedCornerShape(16.dp),
                        colors = fieldColors,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("edit_bio_input")
                    )

                    // Phone Number + Verify if not verified
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .background(palette.cardBackground)
                            .border(1.dp, palette.cardBorder, RoundedCornerShape(18.dp))
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = LucideIcons.Phone,
                                    contentDescription = null,
                                    tint = palette.textPrimary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Column {
                                    Text(
                                        text = stringResource(R.string.edit_phone),
                                        fontSize = 11.sp,
                                        color = palette.textSecondary
                                    )
                                    Text(
                                        text = session.phoneDisplay.ifBlank { "—" },
                                        fontFamily = JetBrainsMonoFamily,
                                        fontSize = 14.sp,
                                        color = palette.textPrimary
                                    )
                                }
                            }

                            if (session.phoneVerified && !showPhoneVerifyBox) {
                                Row(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(TelefamCrimsonBright.copy(alpha = 0.14f))
                                        .padding(horizontal = 10.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = LucideIcons.Check,
                                        contentDescription = null,
                                        tint = TelefamCrimsonBright,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Text(
                                        text = stringResource(R.string.phone_verified_badge),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = TelefamCrimsonBright
                                    )
                                }
                            } else {
                                OutlinedButton(
                                    onClick = { showPhoneVerifyBox = !showPhoneVerifyBox },
                                    shape = RoundedCornerShape(50),
                                    border = BorderStroke(1.dp, TelefamCrimson),
                                    modifier = Modifier
                                        .height(36.dp)
                                        .testTag("toggle_phone_verify_button")
                                ) {
                                    Text(
                                        text = stringResource(R.string.phone_verify_action),
                                        fontSize = 12.sp,
                                        color = TelefamCrimsonBright
                                    )
                                }
                            }
                        }

                        if (!session.phoneVerified || showPhoneVerifyBox) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    modifier = Modifier
                                        .height(48.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(palette.inputBackground)
                                        .border(1.dp, palette.inputBorder, RoundedCornerShape(14.dp))
                                        .clickable { showPhoneCountrySheet = true }
                                        .padding(horizontal = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(text = phoneCountry.flag, fontSize = 18.sp)
                                    Text(
                                        text = phoneCountry.dialCode,
                                        fontFamily = JetBrainsMonoFamily,
                                        fontSize = 13.sp,
                                        color = palette.textPrimary
                                    )
                                }

                                OutlinedTextField(
                                    value = phoneRaw,
                                    onValueChange = { next ->
                                        phoneRaw = next.filter { it.isDigit() || it == ' ' }.take(15)
                                    },
                                    placeholder = { Text(stringResource(R.string.phone_number_hint)) },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                    shape = RoundedCornerShape(14.dp),
                                    colors = fieldColors,
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            Button(
                                onClick = { onSendProfilePhoneOtp(phoneCountry.iso2, phoneRaw) },
                                enabled = !uiState.isProfileOtpSending && uiState.remainingCooldownSeconds == 0L,
                                shape = RoundedCornerShape(50),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = TelefamCrimson,
                                    contentColor = TelefamWhite
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(44.dp)
                            ) {
                                if (uiState.isProfileOtpSending) {
                                    CircularProgressIndicator(color = TelefamWhite, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                                } else if (uiState.remainingCooldownSeconds > 0L) {
                                    Text(
                                        text = uiState.cooldownFormatted,
                                        fontFamily = JetBrainsMonoFamily
                                    )
                                } else {
                                    Text(stringResource(R.string.send_otp))
                                }
                            }

                            if (uiState.profileOtpSentE164.isNotBlank()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    OutlinedTextField(
                                        value = otpInput,
                                        onValueChange = { next -> otpInput = next.filter { it.isDigit() }.take(6) },
                                        placeholder = { Text("000000") },
                                        singleLine = true,
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                                        shape = RoundedCornerShape(14.dp),
                                        colors = fieldColors,
                                        modifier = Modifier.weight(1f)
                                    )

                                    Button(
                                        onClick = { onVerifyProfilePhoneOtp(otpInput) },
                                        enabled = otpInput.length == 6 && !uiState.isProfileOtpVerifying,
                                        shape = RoundedCornerShape(50),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = TelefamCrimsonBright,
                                            contentColor = TelefamWhite
                                        ),
                                        modifier = Modifier.height(48.dp)
                                    ) {
                                        Text(stringResource(R.string.phone_verify_action))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCountrySheet) {
        CountryPickerSheet(
            countries = uiState.countries,
            selectedCountry = selectedCountry,
            onSelect = { selectedCountry = it },
            onDismiss = { showCountrySheet = false }
        )
    }

    if (showPhoneCountrySheet) {
        CountryPickerSheet(
            countries = uiState.countries,
            selectedCountry = phoneCountry,
            onSelect = { phoneCountry = it },
            onDismiss = { showPhoneCountrySheet = false }
        )
    }

    if (showDobPicker) {
        val datePickerState = rememberDatePickerState()
        DatePickerDialog(
            onDismissRequest = { showDobPicker = false },
            confirmButton = {
                TextButton(onClick = {
                    datePickerState.selectedDateMillis?.let { millis ->
                        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
                            timeZone = TimeZone.getTimeZone("UTC")
                        }
                        dob = fmt.format(Date(millis))
                    }
                    showDobPicker = false
                }) {
                    Text(stringResource(R.string.action_save), color = TelefamCrimsonBright)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDobPicker = false }) {
                    Text(stringResource(R.string.action_cancel), color = palette.textSecondary)
                }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }
}
