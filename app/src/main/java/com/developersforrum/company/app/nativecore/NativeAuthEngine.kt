package com.developersforrum.company.app.nativecore

import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory

@JsonClass(generateAdapter = true)
data class CountryItem(
    val iso2: String,
    val dialCode: String,
    val name: String,
    val flag: String,
    val minDigits: Int,
    val maxDigits: Int
)

@JsonClass(generateAdapter = true)
data class PhoneValidation(
    val valid: Boolean,
    val e164: String,
    val formatted: String,
    val errorCode: String
)

@JsonClass(generateAdapter = true)
data class CooldownSnapshot(
    val inHourlyCooldown: Boolean,
    val remainingSeconds: Long,
    val attempts: Int,
    val formatted: String
)

@JsonClass(generateAdapter = true)
data class ProfileValidation(
    val valid: Boolean,
    val displayName: String,
    val username: String,
    val countryIso: String,
    val gender: String,
    val dateOfBirth: String,
    val bio: String,
    val errorCode: String
)

@JsonClass(generateAdapter = true)
data class MediaInspection(
    val valid: Boolean,
    val detectedMime: String,
    val canonicalExt: String,
    val sha256Fingerprint: String,
    val errorCode: String
)

@JsonClass(generateAdapter = true)
data class FollowRiskSnapshot(
    val allowed: Boolean,
    val riskScore: Int,
    val errorCode: String
)

@JsonClass(generateAdapter = true)
data class ReportValidation(
    val valid: Boolean,
    val category: String,
    val details: String,
    val errorCode: String
)

@JsonClass(generateAdapter = true)
data class QrMatrix(
    val valid: Boolean,
    val size: Int,
    val modules: String,
    val errorCode: String
)

@JsonClass(generateAdapter = true)
data class TicketValidation(
    val valid: Boolean,
    val kind: String,
    val category: String,
    val subject: String,
    val details: String,
    val errorCode: String
)

@JsonClass(generateAdapter = true)
data class ExtendedMediaInspection(
    val valid: Boolean,
    val category: String,
    val detectedMime: String,
    val canonicalExt: String,
    val sha256Fingerprint: String,
    val errorCode: String
)

@JsonClass(generateAdapter = true)
data class PostValidation(
    val valid: Boolean,
    val sanitizedText: String,
    val sanitizedDescription: String,
    val hashtags: List<String>,
    val audience: String,
    val fontId: String,
    val fontSizeSp: Int,
    val backgroundId: String,
    val backgroundAutoRemoved: Boolean,
    val errorCode: String
)

enum class FollowRelationshipState {
    NONE,
    FOLLOW_BACK,
    FOLLOWING,
    FRIENDS
}

object NativeAuthEngine {
    const val MAX_MEDIA_BYTES: Long = 10L * 1024L * 1024L

    init {
        System.loadLibrary("telefam_core")
    }

    private val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val countryListType = Types.newParameterizedType(List::class.java, CountryItem::class.java)
    private val countryListAdapter = moshi.adapter<List<CountryItem>>(countryListType)
    private val phoneAdapter = moshi.adapter(PhoneValidation::class.java)
    private val cooldownAdapter = moshi.adapter(CooldownSnapshot::class.java)
    private val profileValidationAdapter = moshi.adapter(ProfileValidation::class.java)
    private val mediaInspectionAdapter = moshi.adapter(MediaInspection::class.java)
    private val followRiskAdapter = moshi.adapter(FollowRiskSnapshot::class.java)
    private val reportValidationAdapter = moshi.adapter(ReportValidation::class.java)
    private val qrMatrixAdapter = moshi.adapter(QrMatrix::class.java)
    private val ticketValidationAdapter = moshi.adapter(TicketValidation::class.java)
    private val extendedMediaAdapter = moshi.adapter(ExtendedMediaInspection::class.java)
    private val postValidationAdapter = moshi.adapter(PostValidation::class.java)

    private external fun nativeGetAllCountriesJson(): String
    private external fun nativeInferCountryIso(
        networkIso: String,
        simIso: String,
        localeIso: String,
        timezoneId: String
    ): String

    private external fun nativeValidatePhoneJson(iso2: String, rawInput: String): String
    private external fun nativeValidateOtp(otp: String): Boolean
    private external fun nativeEvaluateCooldownJson(
        nowEpoch: Long,
        resendAvailableAt: Long,
        hourlyLockUntil: Long,
        attempts: Int
    ): String

    private external fun nativeDeriveStableDeviceId(
        vendorId: String,
        keystoreSecret: String,
        packageName: String
    ): String

    private external fun nativeSignRequestEnvelope(
        method: String,
        path: String,
        timestampSec: String,
        nonce: String,
        deviceId: String,
        bodyJson: String,
        hmacSecret: String
    ): String

    private external fun nativeSignRequestEnvelopeBytes(
        method: String,
        path: String,
        timestampSec: String,
        nonce: String,
        deviceId: String,
        bodyBytes: ByteArray,
        hmacSecret: String
    ): String

    private external fun nativeSanitizeError(
        isRelease: Boolean,
        isUnreachable: Boolean,
        httpStatus: Int,
        rawMessage: String
    ): String

    private external fun nativeDeriveDefaultDisplayName(
        email: String,
        rawName: String
    ): String

    private external fun nativeFormatRandomUsername(randomBits: Long): String

    private external fun nativeValidateProfileJson(
        displayName: String,
        username: String,
        countryIso: String,
        gender: String,
        dob: String,
        bio: String,
        currentYear: Int
    ): String

    private external fun nativeInspectMediaJson(
        payloadBytes: ByteArray,
        declaredExt: String,
        maxBytes: Long
    ): String

    private external fun nativeSha256Bytes(payloadBytes: ByteArray): String
    private external fun nativeSanitizeCommunityQuery(rawQuery: String): String
    private external fun nativeResolveFollowState(iFollowThem: Boolean, theyFollowMe: Boolean): String
    private external fun nativeEvaluateFollowBurstJson(tapsInLastMinute: Int, msSinceLastTap: Long): String
    private external fun nativeSanitizeNickname(rawNickname: String): String
    private external fun nativeBuildPublicProfileLink(username: String): String
    private external fun nativeParseProfileDeepLink(rawUri: String): String
    private external fun nativeValidateReportJson(category: String, details: String): String
    private external fun nativeGenerateQrMatrixJson(content: String): String
    private external fun nativeValidateQrColor(rawHex: String): String
    private external fun nativeSanitizeDeletionReason(reasonCode: String, customNote: String): String
    private external fun nativeValidateTicketJson(kind: String, category: String, subject: String, details: String): String
    private external fun nativeNormalizePrivacyScope(rawScope: String): String
    private external fun nativeNormalizeScreenshotScope(rawScope: String): String
    private external fun nativeNormalizeVideoQuality(rawQuality: String): String
    private external fun nativeNormalizeLanguageCode(rawLang: String): String
    private external fun nativeInspectAnyMediaJson(
        payloadBytes: ByteArray,
        declaredExt: String,
        maxBytes: Long
    ): String
    private external fun nativeComputeDHash64(gray9x8: ByteArray): String
    private external fun nativeComputePHash64(gray32x32: ByteArray): String
    private external fun nativeBackgroundMaxChars(backgroundId: String): Int
    private external fun nativeShouldAutoRemoveBackground(backgroundId: String, text: String): Boolean
    private external fun nativeValidatePostJson(
        rawText: String,
        rawDescription: String,
        rawHashtags: String,
        rawAudience: String,
        rawFontId: String,
        fontSizeSp: Int,
        rawBackgroundId: String,
        photoCount: Int,
        hasVideo: Boolean,
        trimStartMs: Long,
        trimEndMs: Long
    ): String

    val allCountries: List<CountryItem> by lazy {
        countryListAdapter.fromJson(nativeGetAllCountriesJson()).orEmpty()
    }

    fun inferCountryIso(
        networkIso: String,
        simIso: String,
        localeIso: String,
        timezoneId: String
    ): String = nativeInferCountryIso(networkIso, simIso, localeIso, timezoneId)

    fun validatePhone(iso2: String, rawInput: String): PhoneValidation {
        return phoneAdapter.fromJson(nativeValidatePhoneJson(iso2, rawInput))
            ?: PhoneValidation(false, "", "", "INVALID")
    }

    fun isOtpValid(otp: String): Boolean = nativeValidateOtp(otp)

    fun evaluateCooldown(
        nowEpochSeconds: Long,
        resendAvailableAtEpoch: Long,
        hourlyLockUntilEpoch: Long,
        attemptsInWindow: Int
    ): CooldownSnapshot {
        return cooldownAdapter.fromJson(
            nativeEvaluateCooldownJson(
                nowEpochSeconds,
                resendAvailableAtEpoch,
                hourlyLockUntilEpoch,
                attemptsInWindow
            )
        ) ?: CooldownSnapshot(false, 0L, attemptsInWindow, "00:00")
    }

    fun deriveStableDeviceId(
        androidId: String,
        keystoreSecret: String,
        packageName: String
    ): String = nativeDeriveStableDeviceId(androidId, keystoreSecret, packageName)

    fun signRequestEnvelope(
        method: String,
        path: String,
        timestampSec: String,
        nonce: String,
        deviceId: String,
        bodyJson: String,
        hmacSecret: String
    ): String = nativeSignRequestEnvelope(method, path, timestampSec, nonce, deviceId, bodyJson, hmacSecret)

    fun signRequestEnvelopeBytes(
        method: String,
        path: String,
        timestampSec: String,
        nonce: String,
        deviceId: String,
        bodyBytes: ByteArray,
        hmacSecret: String
    ): String = nativeSignRequestEnvelopeBytes(method, path, timestampSec, nonce, deviceId, bodyBytes, hmacSecret)

    fun sanitizeError(
        isReleaseBuild: Boolean,
        isUnreachable: Boolean,
        httpStatus: Int,
        rawMessage: String
    ): String = nativeSanitizeError(isReleaseBuild, isUnreachable, httpStatus, rawMessage)

    fun deriveDefaultDisplayName(email: String, rawName: String): String =
        nativeDeriveDefaultDisplayName(email, rawName)

    fun formatRandomUsername(randomBits: Long): String =
        nativeFormatRandomUsername(randomBits)

    fun validateProfile(
        displayName: String,
        username: String,
        countryIso: String,
        gender: String,
        dob: String,
        bio: String,
        currentYear: Int
    ): ProfileValidation {
        return profileValidationAdapter.fromJson(
            nativeValidateProfileJson(displayName, username, countryIso, gender, dob, bio, currentYear)
        ) ?: ProfileValidation(
            valid = false,
            displayName = displayName,
            username = username,
            countryIso = countryIso,
            gender = gender,
            dateOfBirth = dob,
            bio = bio,
            errorCode = "INVALID_PROFILE"
        )
    }

    fun inspectMediaPayload(
        payloadBytes: ByteArray,
        declaredExt: String,
        maxBytes: Long = MAX_MEDIA_BYTES
    ): MediaInspection {
        return mediaInspectionAdapter.fromJson(
            nativeInspectMediaJson(payloadBytes, declaredExt, maxBytes)
        ) ?: MediaInspection(
            valid = false,
            detectedMime = "",
            canonicalExt = "",
            sha256Fingerprint = "",
            errorCode = "INVALID_MEDIA"
        )
    }

    fun sha256Bytes(payloadBytes: ByteArray): String = nativeSha256Bytes(payloadBytes)

    fun sanitizeCommunityQuery(rawQuery: String): String = nativeSanitizeCommunityQuery(rawQuery)

    fun resolveFollowState(iFollowThem: Boolean, theyFollowMe: Boolean): FollowRelationshipState {
        return when (nativeResolveFollowState(iFollowThem, theyFollowMe)) {
            "FRIENDS" -> FollowRelationshipState.FRIENDS
            "FOLLOWING" -> FollowRelationshipState.FOLLOWING
            "FOLLOW_BACK" -> FollowRelationshipState.FOLLOW_BACK
            else -> FollowRelationshipState.NONE
        }
    }

    fun evaluateFollowBurst(tapsInLastMinute: Int, msSinceLastTap: Long): FollowRiskSnapshot {
        return followRiskAdapter.fromJson(nativeEvaluateFollowBurstJson(tapsInLastMinute, msSinceLastTap))
            ?: FollowRiskSnapshot(false, 100, "rate_limit_or_risk_blocked")
    }

    fun sanitizeNickname(rawNickname: String): String = nativeSanitizeNickname(rawNickname)

    fun buildPublicProfileLink(username: String): String = nativeBuildPublicProfileLink(username)

    fun parseProfileDeepLink(rawUri: String): String = nativeParseProfileDeepLink(rawUri)

    fun validateReport(category: String, details: String): ReportValidation {
        return reportValidationAdapter.fromJson(nativeValidateReportJson(category, details))
            ?: ReportValidation(false, "", "", "INVALID_REPORT_CATEGORY")
    }

    fun generateQrMatrix(content: String): QrMatrix {
        return qrMatrixAdapter.fromJson(nativeGenerateQrMatrixJson(content))
            ?: QrMatrix(false, 0, "", "QR_GENERATION_FAILED")
    }

    fun validateQrColor(rawHex: String): String = nativeValidateQrColor(rawHex)

    fun sanitizeDeletionReason(reasonCode: String, customNote: String): String =
        nativeSanitizeDeletionReason(reasonCode, customNote)

    fun validateTicket(kind: String, category: String, subject: String, details: String): TicketValidation {
        return ticketValidationAdapter.fromJson(nativeValidateTicketJson(kind, category, subject, details))
            ?: TicketValidation(false, kind, category, subject, details, "INVALID_TICKET")
    }

    fun normalizePrivacyScope(raw: String): String = nativeNormalizePrivacyScope(raw)
    fun normalizeScreenshotScope(raw: String): String = nativeNormalizeScreenshotScope(raw)
    fun normalizeVideoQuality(raw: String): String = nativeNormalizeVideoQuality(raw)
    fun normalizeLanguageCode(raw: String): String = nativeNormalizeLanguageCode(raw)

    fun inspectAnyMedia(
        payloadBytes: ByteArray,
        declaredExt: String,
        maxBytes: Long = 200L * 1024L * 1024L
    ): ExtendedMediaInspection {
        return extendedMediaAdapter.fromJson(
            nativeInspectAnyMediaJson(payloadBytes, declaredExt, maxBytes)
        ) ?: ExtendedMediaInspection(false, "", "", "", "", "INVALID_MEDIA")
    }

    fun computeDHash64(gray9x8: ByteArray): String = nativeComputeDHash64(gray9x8)
    fun computePHash64(gray32x32: ByteArray): String = nativeComputePHash64(gray32x32)
    fun backgroundMaxChars(backgroundId: String): Int = nativeBackgroundMaxChars(backgroundId)
    fun shouldAutoRemoveBackground(backgroundId: String, text: String): Boolean =
        nativeShouldAutoRemoveBackground(backgroundId, text)

    fun validatePost(
        rawText: String,
        rawDescription: String,
        rawHashtags: String,
        rawAudience: String,
        rawFontId: String,
        fontSizeSp: Int,
        rawBackgroundId: String,
        photoCount: Int,
        hasVideo: Boolean,
        trimStartMs: Long,
        trimEndMs: Long
    ): PostValidation {
        return postValidationAdapter.fromJson(
            nativeValidatePostJson(
                rawText, rawDescription, rawHashtags, rawAudience,
                rawFontId, fontSizeSp, rawBackgroundId, photoCount,
                hasVideo, trimStartMs, trimEndMs
            )
        ) ?: PostValidation(
            valid = false,
            sanitizedText = "",
            sanitizedDescription = "",
            hashtags = emptyList(),
            audience = "public",
            fontId = "plus_jakarta",
            fontSizeSp = 18,
            backgroundId = "none",
            backgroundAutoRemoved = false,
            errorCode = "INVALID_POST"
        )
    }

    const val MAX_VIDEO_BYTES: Long = 200L * 1024L * 1024L
    const val MAX_POST_PHOTOS: Int = 20
}
