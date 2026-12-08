#ifndef TELEFAM_CORE_HPP
#define TELEFAM_CORE_HPP

#include <cstdint>
#include <string>
#include <vector>

namespace telefam {

struct CountryEntry {
    std::string iso2;
    std::string dialCode;
    std::string name;
    std::string flagEmoji;
    int minDigits;
    int maxDigits;
};

struct PhoneValidationResult {
    bool valid;
    std::string e164;
    std::string formattedDisplay;
    std::string errorCode;
};

struct CooldownState {
    bool inHourlyCooldown;
    int64_t remainingSeconds;
    int attemptsInWindow;
    std::string formattedCountdown;
};

// Country directory & silent device-signal inference
const std::vector<CountryEntry>& getAllCountries();
std::vector<CountryEntry> searchCountries(const std::string& query);
CountryEntry findCountryByIso(const std::string& iso2);
std::string inferCountryIsoFromSignals(
    const std::string& networkCountryIso,
    const std::string& simCountryIso,
    const std::string& localeCountryIso,
    const std::string& timezoneId
);

// Phone validation & formatting
PhoneValidationResult validateAndNormalizePhone(
    const std::string& iso2,
    const std::string& rawInput
);
bool validateOtpFormat(const std::string& otp);

// Rate-limit state calculation (60s resend -> 1 hour cooldown)
CooldownState evaluateCooldown(
    int64_t nowEpochSeconds,
    int64_t resendAvailableAtEpoch,
    int64_t hourlyLockUntilEpoch,
    int attemptsInWindow
);

// Cryptographic primitives (SHA-256, HMAC-SHA256, constant-time compare)
std::string sha256Hex(const std::string& input);
std::string hmacSha256Hex(const std::string& key, const std::string& message);
bool constantTimeEquals(const std::string& a, const std::string& b);

// Stable device ID & request envelope signature
std::string deriveStableDeviceId(
    const std::string& androidOrVendorId,
    const std::string& keystoreInstallationSecret,
    const std::string& appPackageOrBundle
);

std::string buildSignedEnvelopePayload(
    const std::string& method,
    const std::string& path,
    const std::string& timestampSec,
    const std::string& nonce,
    const std::string& deviceId,
    const std::string& bodyJson
);

std::string buildSignedEnvelopePayloadBytes(
    const std::string& method,
    const std::string& path,
    const std::string& timestampSec,
    const std::string& nonce,
    const std::string& deviceId,
    const uint8_t* bodyData,
    size_t bodyLen
);

// Release error sanitization & server reachability classification
std::string sanitizeClientError(
    bool isReleaseBuild,
    bool isNetworkUnreachable,
    int httpStatus,
    const std::string& rawMessage
);

// Profile defaults, sanitization & validation
struct ProfileValidationResult {
    bool valid;
    std::string displayName;
    std::string username;
    std::string countryIso;
    std::string gender;
    std::string dateOfBirth;
    std::string bio;
    std::string errorCode;
};

std::string deriveDefaultDisplayName(
    const std::string& email,
    const std::string& rawName
);

std::string formatRandomTeleUsername(uint64_t randomBits);

std::string sanitizeBioText(const std::string& rawBio);

ProfileValidationResult validateAndSanitizeProfile(
    const std::string& displayName,
    const std::string& username,
    const std::string& countryIso,
    const std::string& gender,
    const std::string& dateOfBirth,
    const std::string& bio,
    int currentYear
);

// Media inspection & SHA-256 byte fingerprinting (10 MB cap)
struct MediaInspectionResult {
    bool valid;
    std::string detectedMime;
    std::string canonicalExt;
    std::string sha256Fingerprint;
    std::string errorCode;
};

std::string sha256HexBytes(const uint8_t* data, size_t len);

MediaInspectionResult inspectMediaPayload(
    const uint8_t* data,
    size_t len,
    const std::string& declaredExtension,
    int64_t maxBytes
);

// Community search & follow state / bot-burst C++ logic
struct FollowRiskEvaluation {
    bool allowed;
    int riskScore;
    std::string errorCode;
};

std::string sanitizeCommunitySearchQuery(const std::string& rawQuery);
std::string resolveFollowRelationshipState(bool iFollowThem, bool theyFollowMe);
FollowRiskEvaluation evaluateClientFollowBurst(int tapsInLastMinute, int64_t msSinceLastTap);

// Public profile deep links, nicknames & multi-step report sanitization
struct ReportValidationResult {
    bool valid;
    std::string category;
    std::string details;
    std::string errorCode;
};

std::string sanitizeNickname(const std::string& rawNickname);
std::string buildPublicProfileLink(const std::string& username);
std::string parseProfileDeepLinkHandle(const std::string& rawUri);
ReportValidationResult validateAndSanitizeReport(
    const std::string& category,
    const std::string& details
);

// QR Code generator (ISO/IEC 18004 Byte mode, ECC Level H for center avatar safety)
struct QrMatrixResult {
    bool valid;
    int size;
    std::string modulesBitString; // size * size chars of '0'/'1'
    std::string errorCode;
};

QrMatrixResult generateQrCodeMatrix(const std::string& content);

// Settings, Privacy, Support Ticket, Deletion Reason & QR Color validation
struct TicketValidationResult {
    bool valid;
    std::string kind;
    std::string category;
    std::string subject;
    std::string details;
    std::string errorCode;
};

std::string normalizePrivacyScope3(const std::string& raw, const std::string& fallback = "anyone");
std::string normalizeScreenshotScope(const std::string& raw);
std::string normalizeVideoQuality(const std::string& raw);
std::string normalizeLanguageCode(const std::string& raw);
std::string validateQrHexColor(const std::string& rawHex, const std::string& fallbackHex = "#D30712");
std::string sanitizeDeletionReason(const std::string& reasonCode, const std::string& customNote);
TicketValidationResult validateAndSanitizeTicket(
    const std::string& kind,
    const std::string& category,
    const std::string& subject,
    const std::string& details
);

// Extended Media Inspection (Images, Video <=200MB, Audio, Subtitles) & Fingerprinting
struct ExtendedMediaInspectionResult {
    bool valid;
    std::string category;      // "image", "video", "audio", "subtitle", ""
    std::string detectedMime;
    std::string canonicalExt;
    std::string sha256Fingerprint;
    std::string errorCode;
};

ExtendedMediaInspectionResult inspectAnyMediaPayload(
    const uint8_t* data,
    size_t len,
    const std::string& declaredExtension,
    int64_t maxBytes
);

std::string computeDHash64Hex(const uint8_t* gray9x8);
std::string computePHash64Hex(const uint8_t* gray32x32);
std::string computeAudioFingerprint64Hex(const int16_t* pcmSamples, size_t sampleCount, int sampleRate);
int hammingDistance64Hex(const std::string& hexA, const std::string& hexB);

// Post Composer Validation, Hashtag Parsing & Silent Background Threshold
struct PostValidationResult {
    bool valid;
    std::string sanitizedText;
    std::string sanitizedDescription;
    std::vector<std::string> hashtags;
    std::string audience;
    std::string fontId;
    int fontSizeSp;
    std::string backgroundId;
    bool backgroundAutoRemoved;
    std::string errorCode;
};

int backgroundMaxChars(const std::string& backgroundId);
bool shouldAutoRemoveBackground(const std::string& backgroundId, const std::string& text);
std::string normalizePostAudience(const std::string& raw);
std::string normalizePostFontId(const std::string& raw);
std::string normalizePostBackgroundId(const std::string& raw);
std::vector<std::string> extractSanitizedHashtags(const std::string& input);

PostValidationResult validateAndSanitizePost(
    const std::string& rawText,
    const std::string& rawDescription,
    const std::string& rawHashtags,
    const std::string& rawAudience,
    const std::string& rawFontId,
    int fontSizeSp,
    const std::string& rawBackgroundId,
    int photoCount,
    bool hasVideo,
    int64_t trimStartMs,
    int64_t trimEndMs
);

} // namespace telefam

#endif // TELEFAM_CORE_HPP
