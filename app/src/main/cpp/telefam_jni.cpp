#include <jni.h>
#include <string>
#include <vector>
#include "telefam_core.hpp"

namespace {

std::string fromJString(JNIEnv* env, jstring jstr) {
    if (!jstr) return "";
    const char* chars = env->GetStringUTFChars(jstr, nullptr);
    if (!chars) return "";
    std::string result(chars);
    env->ReleaseStringUTFChars(jstr, chars);
    return result;
}

jstring toJString(JNIEnv* env, const std::string& str) {
    return env->NewStringUTF(str.c_str());
}

std::string escapeJson(const std::string& s) {
    std::string out;
    out.reserve(s.size() + 8);
    for (unsigned char c : s) {
        switch (c) {
            case '\"': out += "\\\""; break;
            case '\\': out += "\\\\"; break;
            case '\n': out += "\\n"; break;
            case '\r': out += "\\r"; break;
            case '\t': out += "\\t"; break;
            default:
                if (c < 0x20) {
                    char buf[8];
                    std::snprintf(buf, sizeof(buf), "\\u%04x", static_cast<unsigned>(c));
                    out += buf;
                } else {
                    out.push_back(static_cast<char>(c));
                }
                break;
        }
    }
    return out;
}

} // namespace

extern "C" {

JNIEXPORT jstring JNICALL
Java_com_developersforrum_company_app_nativecore_NativeAuthEngine_nativeGetAllCountriesJson(
    JNIEnv* env, jobject /* thiz */
) {
    const auto& countries = telefam::getAllCountries();
    std::string json = "[";
    for (size_t i = 0; i < countries.size(); ++i) {
        const auto& c = countries[i];
        if (i > 0) json += ",";
        json += "{\"iso2\":\"" + c.iso2 + "\","
                "\"dialCode\":\"" + c.dialCode + "\","
                "\"name\":\"" + escapeJson(c.name) + "\","
                "\"flag\":\"" + c.flagEmoji + "\","
                "\"minDigits\":" + std::to_string(c.minDigits) + ","
                "\"maxDigits\":" + std::to_string(c.maxDigits) + "}";
    }
    json += "]";
    return toJString(env, json);
}

JNIEXPORT jstring JNICALL
Java_com_developersforrum_company_app_nativecore_NativeAuthEngine_nativeInferCountryIso(
    JNIEnv* env, jobject /* thiz */,
    jstring networkIso, jstring simIso, jstring localeIso, jstring timezoneId
) {
    std::string iso = telefam::inferCountryIsoFromSignals(
        fromJString(env, networkIso),
        fromJString(env, simIso),
        fromJString(env, localeIso),
        fromJString(env, timezoneId)
    );
    return toJString(env, iso);
}

JNIEXPORT jstring JNICALL
Java_com_developersforrum_company_app_nativecore_NativeAuthEngine_nativeValidatePhoneJson(
    JNIEnv* env, jobject /* thiz */,
    jstring iso2, jstring rawInput
) {
    auto res = telefam::validateAndNormalizePhone(
        fromJString(env, iso2),
        fromJString(env, rawInput)
    );
    std::string json = std::string("{\"valid\":") + (res.valid ? "true" : "false") +
                       ",\"e164\":\"" + escapeJson(res.e164) + "\"" +
                       ",\"formatted\":\"" + escapeJson(res.formattedDisplay) + "\"" +
                       ",\"errorCode\":\"" + escapeJson(res.errorCode) + "\"}";
    return toJString(env, json);
}

JNIEXPORT jboolean JNICALL
Java_com_developersforrum_company_app_nativecore_NativeAuthEngine_nativeValidateOtp(
    JNIEnv* env, jobject /* thiz */, jstring otp
) {
    return telefam::validateOtpFormat(fromJString(env, otp)) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jstring JNICALL
Java_com_developersforrum_company_app_nativecore_NativeAuthEngine_nativeEvaluateCooldownJson(
    JNIEnv* env, jobject /* thiz */,
    jlong nowEpoch, jlong resendAvailableAt, jlong hourlyLockUntil, jint attempts
) {
    auto st = telefam::evaluateCooldown(
        static_cast<int64_t>(nowEpoch),
        static_cast<int64_t>(resendAvailableAt),
        static_cast<int64_t>(hourlyLockUntil),
        static_cast<int>(attempts)
    );
    std::string json = std::string("{\"inHourlyCooldown\":") + (st.inHourlyCooldown ? "true" : "false") +
                       ",\"remainingSeconds\":" + std::to_string(st.remainingSeconds) +
                       ",\"attempts\":" + std::to_string(st.attemptsInWindow) +
                       ",\"formatted\":\"" + st.formattedCountdown + "\"}";
    return toJString(env, json);
}

JNIEXPORT jstring JNICALL
Java_com_developersforrum_company_app_nativecore_NativeAuthEngine_nativeDeriveStableDeviceId(
    JNIEnv* env, jobject /* thiz */,
    jstring vendorId, jstring keystoreSecret, jstring packageName
) {
    return toJString(env, telefam::deriveStableDeviceId(
        fromJString(env, vendorId),
        fromJString(env, keystoreSecret),
        fromJString(env, packageName)
    ));
}

JNIEXPORT jstring JNICALL
Java_com_developersforrum_company_app_nativecore_NativeAuthEngine_nativeSignRequestEnvelope(
    JNIEnv* env, jobject /* thiz */,
    jstring method, jstring path, jstring timestampSec,
    jstring nonce, jstring deviceId, jstring bodyJson, jstring hmacSecret
) {
    std::string payload = telefam::buildSignedEnvelopePayload(
        fromJString(env, method),
        fromJString(env, path),
        fromJString(env, timestampSec),
        fromJString(env, nonce),
        fromJString(env, deviceId),
        fromJString(env, bodyJson)
    );
    return toJString(env, telefam::hmacSha256Hex(fromJString(env, hmacSecret), payload));
}

JNIEXPORT jstring JNICALL
Java_com_developersforrum_company_app_nativecore_NativeAuthEngine_nativeSignRequestEnvelopeBytes(
    JNIEnv* env, jobject /* thiz */,
    jstring method, jstring path, jstring timestampSec,
    jstring nonce, jstring deviceId, jbyteArray bodyBytes, jstring hmacSecret
) {
    std::vector<uint8_t> buf;
    if (bodyBytes) {
        jsize len = env->GetArrayLength(bodyBytes);
        if (len > 0) {
            buf.resize(static_cast<size_t>(len));
            env->GetByteArrayRegion(bodyBytes, 0, len, reinterpret_cast<jbyte*>(buf.data()));
        }
    }
    std::string payload = telefam::buildSignedEnvelopePayloadBytes(
        fromJString(env, method),
        fromJString(env, path),
        fromJString(env, timestampSec),
        fromJString(env, nonce),
        fromJString(env, deviceId),
        buf.empty() ? nullptr : buf.data(),
        buf.size()
    );
    return toJString(env, telefam::hmacSha256Hex(fromJString(env, hmacSecret), payload));
}

JNIEXPORT jstring JNICALL
Java_com_developersforrum_company_app_nativecore_NativeAuthEngine_nativeSanitizeError(
    JNIEnv* env, jobject /* thiz */,
    jboolean isRelease, jboolean isUnreachable, jint httpStatus, jstring rawMessage
) {
    return toJString(env, telefam::sanitizeClientError(
        isRelease == JNI_TRUE,
        isUnreachable == JNI_TRUE,
        static_cast<int>(httpStatus),
        fromJString(env, rawMessage)
    ));
}

JNIEXPORT jstring JNICALL
Java_com_developersforrum_company_app_nativecore_NativeAuthEngine_nativeDeriveDefaultDisplayName(
    JNIEnv* env, jobject /* thiz */,
    jstring email, jstring rawName
) {
    return toJString(env, telefam::deriveDefaultDisplayName(
        fromJString(env, email),
        fromJString(env, rawName)
    ));
}

JNIEXPORT jstring JNICALL
Java_com_developersforrum_company_app_nativecore_NativeAuthEngine_nativeFormatRandomUsername(
    JNIEnv* env, jobject /* thiz */,
    jlong randomBits
) {
    return toJString(env, telefam::formatRandomTeleUsername(static_cast<uint64_t>(randomBits)));
}

JNIEXPORT jstring JNICALL
Java_com_developersforrum_company_app_nativecore_NativeAuthEngine_nativeValidateProfileJson(
    JNIEnv* env, jobject /* thiz */,
    jstring displayName, jstring username, jstring countryIso,
    jstring gender, jstring dob, jstring bio, jint currentYear
) {
    auto res = telefam::validateAndSanitizeProfile(
        fromJString(env, displayName),
        fromJString(env, username),
        fromJString(env, countryIso),
        fromJString(env, gender),
        fromJString(env, dob),
        fromJString(env, bio),
        static_cast<int>(currentYear)
    );
    std::string json = std::string("{\"valid\":") + (res.valid ? "true" : "false") +
                       ",\"displayName\":\"" + escapeJson(res.displayName) + "\"" +
                       ",\"username\":\"" + escapeJson(res.username) + "\"" +
                       ",\"countryIso\":\"" + escapeJson(res.countryIso) + "\"" +
                       ",\"gender\":\"" + escapeJson(res.gender) + "\"" +
                       ",\"dateOfBirth\":\"" + escapeJson(res.dateOfBirth) + "\"" +
                       ",\"bio\":\"" + escapeJson(res.bio) + "\"" +
                       ",\"errorCode\":\"" + escapeJson(res.errorCode) + "\"}";
    return toJString(env, json);
}

JNIEXPORT jstring JNICALL
Java_com_developersforrum_company_app_nativecore_NativeAuthEngine_nativeInspectMediaJson(
    JNIEnv* env, jobject /* thiz */,
    jbyteArray payloadBytes, jstring declaredExt, jlong maxBytes
) {
    if (!payloadBytes) {
        return toJString(env, "{\"valid\":false,\"detectedMime\":\"\",\"canonicalExt\":\"\",\"sha256Fingerprint\":\"\",\"errorCode\":\"EMPTY_OR_CORRUPT_MEDIA\"}");
    }
    jsize len = env->GetArrayLength(payloadBytes);
    std::vector<uint8_t> buf(static_cast<size_t>(len));
    if (len > 0) {
        env->GetByteArrayRegion(payloadBytes, 0, len, reinterpret_cast<jbyte*>(buf.data()));
    }
    auto res = telefam::inspectMediaPayload(
        buf.data(),
        buf.size(),
        fromJString(env, declaredExt),
        static_cast<int64_t>(maxBytes)
    );
    std::string json = std::string("{\"valid\":") + (res.valid ? "true" : "false") +
                       ",\"detectedMime\":\"" + escapeJson(res.detectedMime) + "\"" +
                       ",\"canonicalExt\":\"" + escapeJson(res.canonicalExt) + "\"" +
                       ",\"sha256Fingerprint\":\"" + escapeJson(res.sha256Fingerprint) + "\"" +
                       ",\"errorCode\":\"" + escapeJson(res.errorCode) + "\"}";
    return toJString(env, json);
}

JNIEXPORT jstring JNICALL
Java_com_developersforrum_company_app_nativecore_NativeAuthEngine_nativeSha256Bytes(
    JNIEnv* env, jobject /* thiz */,
    jbyteArray payloadBytes
) {
    if (!payloadBytes) return toJString(env, "");
    jsize len = env->GetArrayLength(payloadBytes);
    std::vector<uint8_t> buf(static_cast<size_t>(len));
    if (len > 0) {
        env->GetByteArrayRegion(payloadBytes, 0, len, reinterpret_cast<jbyte*>(buf.data()));
    }
    return toJString(env, telefam::sha256HexBytes(buf.data(), buf.size()));
}

JNIEXPORT jstring JNICALL
Java_com_developersforrum_company_app_nativecore_NativeAuthEngine_nativeSanitizeCommunityQuery(
    JNIEnv* env, jobject /* thiz */,
    jstring rawQuery
) {
    return toJString(env, telefam::sanitizeCommunitySearchQuery(fromJString(env, rawQuery)));
}

JNIEXPORT jstring JNICALL
Java_com_developersforrum_company_app_nativecore_NativeAuthEngine_nativeResolveFollowState(
    JNIEnv* env, jobject /* thiz */,
    jboolean iFollowThem, jboolean theyFollowMe
) {
    return toJString(env, telefam::resolveFollowRelationshipState(
        iFollowThem == JNI_TRUE,
        theyFollowMe == JNI_TRUE
    ));
}

JNIEXPORT jstring JNICALL
Java_com_developersforrum_company_app_nativecore_NativeAuthEngine_nativeEvaluateFollowBurstJson(
    JNIEnv* env, jobject /* thiz */,
    jint tapsInLastMinute, jlong msSinceLastTap
) {
    auto res = telefam::evaluateClientFollowBurst(
        static_cast<int>(tapsInLastMinute),
        static_cast<int64_t>(msSinceLastTap)
    );
    std::string json = std::string("{\"allowed\":") + (res.allowed ? "true" : "false") +
                       ",\"riskScore\":" + std::to_string(res.riskScore) +
                       ",\"errorCode\":\"" + escapeJson(res.errorCode) + "\"}";
    return toJString(env, json);
}

JNIEXPORT jstring JNICALL
Java_com_developersforrum_company_app_nativecore_NativeAuthEngine_nativeSanitizeNickname(
    JNIEnv* env, jobject /* thiz */,
    jstring rawNickname
) {
    return toJString(env, telefam::sanitizeNickname(fromJString(env, rawNickname)));
}

JNIEXPORT jstring JNICALL
Java_com_developersforrum_company_app_nativecore_NativeAuthEngine_nativeBuildPublicProfileLink(
    JNIEnv* env, jobject /* thiz */,
    jstring username
) {
    return toJString(env, telefam::buildPublicProfileLink(fromJString(env, username)));
}

JNIEXPORT jstring JNICALL
Java_com_developersforrum_company_app_nativecore_NativeAuthEngine_nativeParseProfileDeepLink(
    JNIEnv* env, jobject /* thiz */,
    jstring rawUri
) {
    return toJString(env, telefam::parseProfileDeepLinkHandle(fromJString(env, rawUri)));
}

JNIEXPORT jstring JNICALL
Java_com_developersforrum_company_app_nativecore_NativeAuthEngine_nativeValidateReportJson(
    JNIEnv* env, jobject /* thiz */,
    jstring category, jstring details
) {
    auto res = telefam::validateAndSanitizeReport(
        fromJString(env, category),
        fromJString(env, details)
    );
    std::string json = std::string("{\"valid\":") + (res.valid ? "true" : "false") +
                       ",\"category\":\"" + escapeJson(res.category) + "\"" +
                       ",\"details\":\"" + escapeJson(res.details) + "\"" +
                       ",\"errorCode\":\"" + escapeJson(res.errorCode) + "\"}";
    return toJString(env, json);
}

JNIEXPORT jstring JNICALL
Java_com_developersforrum_company_app_nativecore_NativeAuthEngine_nativeGenerateQrMatrixJson(
    JNIEnv* env, jobject /* thiz */,
    jstring content
) {
    auto res = telefam::generateQrCodeMatrix(fromJString(env, content));
    std::string json = std::string("{\"valid\":") + (res.valid ? "true" : "false") +
                       ",\"size\":" + std::to_string(res.size) +
                       ",\"modules\":\"" + escapeJson(res.modulesBitString) + "\"" +
                       ",\"errorCode\":\"" + escapeJson(res.errorCode) + "\"}";
    return toJString(env, json);
}

JNIEXPORT jstring JNICALL
Java_com_developersforrum_company_app_nativecore_NativeAuthEngine_nativeValidateQrColor(
    JNIEnv* env, jobject /* thiz */,
    jstring rawHex
) {
    return toJString(env, telefam::validateQrHexColor(fromJString(env, rawHex)));
}

JNIEXPORT jstring JNICALL
Java_com_developersforrum_company_app_nativecore_NativeAuthEngine_nativeSanitizeDeletionReason(
    JNIEnv* env, jobject /* thiz */,
    jstring reasonCode, jstring customNote
) {
    return toJString(env, telefam::sanitizeDeletionReason(
        fromJString(env, reasonCode),
        fromJString(env, customNote)
    ));
}

JNIEXPORT jstring JNICALL
Java_com_developersforrum_company_app_nativecore_NativeAuthEngine_nativeValidateTicketJson(
    JNIEnv* env, jobject /* thiz */,
    jstring kind, jstring category, jstring subject, jstring details
) {
    auto res = telefam::validateAndSanitizeTicket(
        fromJString(env, kind),
        fromJString(env, category),
        fromJString(env, subject),
        fromJString(env, details)
    );
    std::string json = std::string("{\"valid\":") + (res.valid ? "true" : "false") +
                       ",\"kind\":\"" + escapeJson(res.kind) + "\"" +
                       ",\"category\":\"" + escapeJson(res.category) + "\"" +
                       ",\"subject\":\"" + escapeJson(res.subject) + "\"" +
                       ",\"details\":\"" + escapeJson(res.details) + "\"" +
                       ",\"errorCode\":\"" + escapeJson(res.errorCode) + "\"}";
    return toJString(env, json);
}

JNIEXPORT jstring JNICALL
Java_com_developersforrum_company_app_nativecore_NativeAuthEngine_nativeNormalizePrivacyScope(
    JNIEnv* env, jobject /* thiz */,
    jstring rawScope
) {
    return toJString(env, telefam::normalizePrivacyScope3(fromJString(env, rawScope)));
}

JNIEXPORT jstring JNICALL
Java_com_developersforrum_company_app_nativecore_NativeAuthEngine_nativeNormalizeScreenshotScope(
    JNIEnv* env, jobject /* thiz */,
    jstring rawScope
) {
    return toJString(env, telefam::normalizeScreenshotScope(fromJString(env, rawScope)));
}

JNIEXPORT jstring JNICALL
Java_com_developersforrum_company_app_nativecore_NativeAuthEngine_nativeNormalizeVideoQuality(
    JNIEnv* env, jobject /* thiz */,
    jstring rawQuality
) {
    return toJString(env, telefam::normalizeVideoQuality(fromJString(env, rawQuality)));
}

JNIEXPORT jstring JNICALL
Java_com_developersforrum_company_app_nativecore_NativeAuthEngine_nativeNormalizeLanguageCode(
    JNIEnv* env, jobject /* thiz */,
    jstring rawLang
) {
    return toJString(env, telefam::normalizeLanguageCode(fromJString(env, rawLang)));
}

JNIEXPORT jstring JNICALL
Java_com_developersforrum_company_app_nativecore_NativeAuthEngine_nativeInspectAnyMediaJson(
    JNIEnv* env, jobject /* thiz */,
    jbyteArray payloadBytes,
    jstring declaredExt,
    jlong maxBytes
) {
    if (!payloadBytes) {
        return toJString(env, "{\"valid\":false,\"category\":\"\",\"detectedMime\":\"\",\"canonicalExt\":\"\",\"sha256Fingerprint\":\"\",\"errorCode\":\"EMPTY_OR_CORRUPT_MEDIA\"}");
    }
    jsize len = env->GetArrayLength(payloadBytes);
    std::vector<uint8_t> buf(static_cast<size_t>(len));
    if (len > 0) {
        env->GetByteArrayRegion(payloadBytes, 0, len, reinterpret_cast<jbyte*>(buf.data()));
    }
    auto res = telefam::inspectAnyMediaPayload(
        buf.data(),
        buf.size(),
        fromJString(env, declaredExt),
        static_cast<int64_t>(maxBytes)
    );
    std::string json = std::string("{\"valid\":") + (res.valid ? "true" : "false") +
                       ",\"category\":\"" + escapeJson(res.category) + "\"" +
                       ",\"detectedMime\":\"" + escapeJson(res.detectedMime) + "\"" +
                       ",\"canonicalExt\":\"" + escapeJson(res.canonicalExt) + "\"" +
                       ",\"sha256Fingerprint\":\"" + escapeJson(res.sha256Fingerprint) + "\"" +
                       ",\"errorCode\":\"" + escapeJson(res.errorCode) + "\"}";
    return toJString(env, json);
}

JNIEXPORT jstring JNICALL
Java_com_developersforrum_company_app_nativecore_NativeAuthEngine_nativeComputeDHash64(
    JNIEnv* env, jobject /* thiz */,
    jbyteArray gray9x8
) {
    if (!gray9x8 || env->GetArrayLength(gray9x8) < 72) {
        return toJString(env, "0000000000000000");
    }
    std::vector<uint8_t> buf(72);
    env->GetByteArrayRegion(gray9x8, 0, 72, reinterpret_cast<jbyte*>(buf.data()));
    return toJString(env, telefam::computeDHash64Hex(buf.data()));
}

JNIEXPORT jstring JNICALL
Java_com_developersforrum_company_app_nativecore_NativeAuthEngine_nativeComputePHash64(
    JNIEnv* env, jobject /* thiz */,
    jbyteArray gray32x32
) {
    if (!gray32x32 || env->GetArrayLength(gray32x32) < 1024) {
        return toJString(env, "0000000000000000");
    }
    std::vector<uint8_t> buf(1024);
    env->GetByteArrayRegion(gray32x32, 0, 1024, reinterpret_cast<jbyte*>(buf.data()));
    return toJString(env, telefam::computePHash64Hex(buf.data()));
}

JNIEXPORT jint JNICALL
Java_com_developersforrum_company_app_nativecore_NativeAuthEngine_nativeBackgroundMaxChars(
    JNIEnv* env, jobject /* thiz */,
    jstring backgroundId
) {
    return static_cast<jint>(telefam::backgroundMaxChars(fromJString(env, backgroundId)));
}

JNIEXPORT jboolean JNICALL
Java_com_developersforrum_company_app_nativecore_NativeAuthEngine_nativeShouldAutoRemoveBackground(
    JNIEnv* env, jobject /* thiz */,
    jstring backgroundId, jstring text
) {
    return telefam::shouldAutoRemoveBackground(
        fromJString(env, backgroundId),
        fromJString(env, text)
    ) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jstring JNICALL
Java_com_developersforrum_company_app_nativecore_NativeAuthEngine_nativeValidatePostJson(
    JNIEnv* env, jobject /* thiz */,
    jstring rawText,
    jstring rawDescription,
    jstring rawHashtags,
    jstring rawAudience,
    jstring rawFontId,
    jint fontSizeSp,
    jstring rawBackgroundId,
    jint photoCount,
    jboolean hasVideo,
    jlong trimStartMs,
    jlong trimEndMs
) {
    auto res = telefam::validateAndSanitizePost(
        fromJString(env, rawText),
        fromJString(env, rawDescription),
        fromJString(env, rawHashtags),
        fromJString(env, rawAudience),
        fromJString(env, rawFontId),
        static_cast<int>(fontSizeSp),
        fromJString(env, rawBackgroundId),
        static_cast<int>(photoCount),
        hasVideo == JNI_TRUE,
        static_cast<int64_t>(trimStartMs),
        static_cast<int64_t>(trimEndMs)
    );
    std::string tagsJson = "[";
    for (size_t i = 0; i < res.hashtags.size(); ++i) {
        if (i > 0) tagsJson += ",";
        tagsJson += "\"" + escapeJson(res.hashtags[i]) + "\"";
    }
    tagsJson += "]";

    std::string json = std::string("{\"valid\":") + (res.valid ? "true" : "false") +
                       ",\"sanitizedText\":\"" + escapeJson(res.sanitizedText) + "\"" +
                       ",\"sanitizedDescription\":\"" + escapeJson(res.sanitizedDescription) + "\"" +
                       ",\"hashtags\":" + tagsJson +
                       ",\"audience\":\"" + escapeJson(res.audience) + "\"" +
                       ",\"fontId\":\"" + escapeJson(res.fontId) + "\"" +
                       ",\"fontSizeSp\":" + std::to_string(res.fontSizeSp) +
                       ",\"backgroundId\":\"" + escapeJson(res.backgroundId) + "\"" +
                       ",\"backgroundAutoRemoved\":" + (res.backgroundAutoRemoved ? "true" : "false") +
                       ",\"errorCode\":\"" + escapeJson(res.errorCode) + "\"}";
    return toJString(env, json);
}

} // extern "C"
