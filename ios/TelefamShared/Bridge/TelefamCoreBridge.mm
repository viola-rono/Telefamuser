#import "TelefamCoreBridge.h"
#include "../../../shared/cpp/telefam_core.hpp"

@implementation TelefamCountryObj
- (instancetype)initWithIso:(NSString *)iso dial:(NSString *)dial name:(NSString *)name flag:(NSString *)flag min:(NSInteger)minD max:(NSInteger)maxD {
    if ((self = [super init])) {
        _iso2 = [iso copy];
        _dialCode = [dial copy];
        _name = [name copy];
        _flag = [flag copy];
        _minDigits = minD;
        _maxDigits = maxD;
    }
    return self;
}
@end

@implementation TelefamPhoneValidationObj
- (instancetype)initWithValid:(BOOL)valid e164:(NSString *)e164 formatted:(NSString *)formatted errorCode:(NSString *)errorCode {
    if ((self = [super init])) {
        _valid = valid;
        _e164 = [e164 copy];
        _formatted = [formatted copy];
        _errorCode = [errorCode copy];
    }
    return self;
}
@end

@implementation TelefamCooldownObj
- (instancetype)initWithHourly:(BOOL)hourly rem:(int64_t)rem attempts:(NSInteger)attempts formatted:(NSString *)formatted {
    if ((self = [super init])) {
        _inHourlyCooldown = hourly;
        _remainingSeconds = rem;
        _attempts = attempts;
        _formatted = [formatted copy];
    }
    return self;
}
@end

@implementation TelefamProfileValidationObj
- (instancetype)initWithValid:(BOOL)valid
                  displayName:(NSString *)displayName
                     username:(NSString *)username
                   countryIso:(NSString *)countryIso
                       gender:(NSString *)gender
                  dateOfBirth:(NSString *)dateOfBirth
                          bio:(NSString *)bio
                    errorCode:(NSString *)errorCode {
    if ((self = [super init])) {
        _valid = valid;
        _displayName = [displayName copy];
        _username = [username copy];
        _countryIso = [countryIso copy];
        _gender = [gender copy];
        _dateOfBirth = [dateOfBirth copy];
        _bio = [bio copy];
        _errorCode = [errorCode copy];
    }
    return self;
}
@end

@implementation TelefamMediaInspectionObj
- (instancetype)initWithValid:(BOOL)valid
                 detectedMime:(NSString *)detectedMime
                 canonicalExt:(NSString *)canonicalExt
            sha256Fingerprint:(NSString *)sha256Fingerprint
                    errorCode:(NSString *)errorCode {
    if ((self = [super init])) {
        _valid = valid;
        _detectedMime = [detectedMime copy];
        _canonicalExt = [canonicalExt copy];
        _sha256Fingerprint = [sha256Fingerprint copy];
        _errorCode = [errorCode copy];
    }
    return self;
}
@end

@implementation TelefamFollowRiskObj
- (instancetype)initWithAllowed:(BOOL)allowed riskScore:(NSInteger)riskScore errorCode:(NSString *)errorCode {
    if ((self = [super init])) {
        _allowed = allowed;
        _riskScore = riskScore;
        _errorCode = [errorCode copy];
    }
    return self;
}
@end

@implementation TelefamReportValidationObj
- (instancetype)initWithValid:(BOOL)valid category:(NSString *)category details:(NSString *)details errorCode:(NSString *)errorCode {
    if ((self = [super init])) {
        _valid = valid;
        _category = [category copy];
        _details = [details copy];
        _errorCode = [errorCode copy];
    }
    return self;
}
@end

@implementation TelefamQrMatrixObj
- (instancetype)initWithValid:(BOOL)valid size:(NSInteger)size modules:(NSString *)modules errorCode:(NSString *)errorCode {
    if ((self = [super init])) {
        _valid = valid;
        _size = size;
        _modules = [modules copy];
        _errorCode = [errorCode copy];
    }
    return self;
}
@end

@implementation TelefamTicketValidationObj
- (instancetype)initWithValid:(BOOL)valid kind:(NSString *)kind category:(NSString *)category subject:(NSString *)subject details:(NSString *)details errorCode:(NSString *)errorCode {
    if ((self = [super init])) {
        _valid = valid;
        _kind = [kind copy];
        _category = [category copy];
        _subject = [subject copy];
        _details = [details copy];
        _errorCode = [errorCode copy];
    }
    return self;
}
@end

static NSString *toNSString(const std::string& s) {
    return [NSString stringWithUTF8String:s.c_str()] ?: @"";
}

static std::string toCppString(NSString *s) {
    return s ? std::string([s UTF8String]) : std::string();
}

@implementation TelefamCoreBridge

+ (NSArray<TelefamCountryObj *> *)allCountries {
    const auto& list = telefam::getAllCountries();
    NSMutableArray<TelefamCountryObj *> *out = [NSMutableArray arrayWithCapacity:list.size()];
    for (const auto& c : list) {
        [out addObject:[[TelefamCountryObj alloc] initWithIso:toNSString(c.iso2)
                                                         dial:toNSString(c.dialCode)
                                                         name:toNSString(c.name)
                                                         flag:toNSString(c.flagEmoji)
                                                          min:c.minDigits
                                                          max:c.maxDigits]];
    }
    return out;
}

+ (NSString *)inferCountryIsoWithNetwork:(NSString *)networkIso sim:(NSString *)simIso locale:(NSString *)localeIso timezone:(NSString *)timezoneId {
    return toNSString(telefam::inferCountryIsoFromSignals(
        toCppString(networkIso), toCppString(simIso), toCppString(localeIso), toCppString(timezoneId)
    ));
}

+ (TelefamPhoneValidationObj *)validatePhoneWithIso:(NSString *)iso2 rawInput:(NSString *)rawInput {
    auto res = telefam::validateAndNormalizePhone(toCppString(iso2), toCppString(rawInput));
    return [[TelefamPhoneValidationObj alloc] initWithValid:res.valid
                                                       e164:toNSString(res.e164)
                                                  formatted:toNSString(res.formattedDisplay)
                                                  errorCode:toNSString(res.errorCode)];
}

+ (BOOL)validateOtp:(NSString *)otp {
    return telefam::validateOtpFormat(toCppString(otp));
}

+ (TelefamCooldownObj *)evaluateCooldownAtEpoch:(int64_t)nowEpoch resendAvailableAt:(int64_t)resendAt hourlyLockUntil:(int64_t)hourlyUntil attempts:(NSInteger)attempts {
    auto st = telefam::evaluateCooldown(nowEpoch, resendAt, hourlyUntil, (int)attempts);
    return [[TelefamCooldownObj alloc] initWithHourly:st.inHourlyCooldown
                                                  rem:st.remainingSeconds
                                             attempts:st.attemptsInWindow
                                            formatted:toNSString(st.formattedCountdown)];
}

+ (NSString *)deriveStableDeviceIdWithVendorId:(NSString *)vendorId keychainSecret:(NSString *)secret bundleId:(NSString *)bundleId {
    return toNSString(telefam::deriveStableDeviceId(toCppString(vendorId), toCppString(secret), toCppString(bundleId)));
}

+ (NSString *)signEnvelopeWithMethod:(NSString *)method path:(NSString *)path timestampSec:(NSString *)timestampSec nonce:(NSString *)nonce deviceId:(NSString *)deviceId bodyJson:(NSString *)bodyJson secret:(NSString *)secret {
    auto payload = telefam::buildSignedEnvelopePayload(
        toCppString(method), toCppString(path), toCppString(timestampSec),
        toCppString(nonce), toCppString(deviceId), toCppString(bodyJson)
    );
    return toNSString(telefam::hmacSha256Hex(toCppString(secret), payload));
}

+ (NSString *)signEnvelopeWithMethod:(NSString *)method path:(NSString *)path timestampSec:(NSString *)timestampSec nonce:(NSString *)nonce deviceId:(NSString *)deviceId bodyData:(NSData *)bodyData secret:(NSString *)secret {
    const uint8_t *bytes = bodyData.length > 0 ? static_cast<const uint8_t *>(bodyData.bytes) : nullptr;
    auto payload = telefam::buildSignedEnvelopePayloadBytes(
        toCppString(method), toCppString(path), toCppString(timestampSec),
        toCppString(nonce), toCppString(deviceId), bytes, static_cast<size_t>(bodyData.length)
    );
    return toNSString(telefam::hmacSha256Hex(toCppString(secret), payload));
}

+ (NSString *)sha256Hex:(NSString *)input {
    return toNSString(telefam::sha256Hex(toCppString(input)));
}

+ (NSString *)sha256HexData:(NSData *)data {
    const uint8_t *bytes = data.length > 0 ? static_cast<const uint8_t *>(data.bytes) : nullptr;
    return toNSString(telefam::sha256HexBytes(bytes, static_cast<size_t>(data.length)));
}

+ (NSString *)sanitizeErrorWithIsRelease:(BOOL)isRelease isUnreachable:(BOOL)isUnreachable httpStatus:(NSInteger)httpStatus rawMessage:(NSString *)rawMessage {
    return toNSString(telefam::sanitizeClientError(isRelease, isUnreachable, (int)httpStatus, toCppString(rawMessage)));
}

+ (NSString *)deriveDefaultDisplayNameWithEmail:(NSString *)email rawName:(NSString *)rawName {
    return toNSString(telefam::deriveDefaultDisplayName(toCppString(email), toCppString(rawName)));
}

+ (NSString *)formatRandomTeleUsernameWithRandomBits:(uint64_t)randomBits {
    return toNSString(telefam::formatRandomTeleUsername(randomBits));
}

+ (TelefamProfileValidationObj *)validateProfileWithDisplayName:(NSString *)displayName
                                                       username:(NSString *)username
                                                     countryIso:(NSString *)countryIso
                                                         gender:(NSString *)gender
                                                    dateOfBirth:(NSString *)dateOfBirth
                                                            bio:(NSString *)bio
                                                    currentYear:(NSInteger)currentYear {
    auto res = telefam::validateAndSanitizeProfile(
        toCppString(displayName),
        toCppString(username),
        toCppString(countryIso),
        toCppString(gender),
        toCppString(dateOfBirth),
        toCppString(bio),
        static_cast<int>(currentYear)
    );
    return [[TelefamProfileValidationObj alloc] initWithValid:res.valid
                                                  displayName:toNSString(res.displayName)
                                                     username:toNSString(res.username)
                                                   countryIso:toNSString(res.countryIso)
                                                       gender:toNSString(res.gender)
                                                  dateOfBirth:toNSString(res.dateOfBirth)
                                                          bio:toNSString(res.bio)
                                                    errorCode:toNSString(res.errorCode)];
}

+ (TelefamMediaInspectionObj *)inspectMediaData:(NSData *)data
                                      declaredExt:(NSString *)declaredExt
                                         maxBytes:(int64_t)maxBytes {
    const uint8_t *bytes = data.length > 0 ? static_cast<const uint8_t *>(data.bytes) : nullptr;
    auto res = telefam::inspectMediaPayload(bytes, static_cast<size_t>(data.length), toCppString(declaredExt), maxBytes);
    return [[TelefamMediaInspectionObj alloc] initWithValid:res.valid
                                               detectedMime:toNSString(res.detectedMime)
                                               canonicalExt:toNSString(res.canonicalExt)
                                          sha256Fingerprint:toNSString(res.sha256Fingerprint)
                                                  errorCode:toNSString(res.errorCode)];
}

+ (NSString *)sanitizeCommunityQuery:(NSString *)rawQuery {
    return toNSString(telefam::sanitizeCommunitySearchQuery(toCppString(rawQuery)));
}

+ (NSString *)resolveFollowStateWithIFollow:(BOOL)iFollow theyFollowMe:(BOOL)theyFollowMe {
    return toNSString(telefam::resolveFollowRelationshipState(iFollow, theyFollowMe));
}

+ (TelefamFollowRiskObj *)evaluateFollowBurstWithTapsInMinute:(NSInteger)taps msSinceLastTap:(int64_t)msSince {
    auto res = telefam::evaluateClientFollowBurst((int)taps, msSince);
    return [[TelefamFollowRiskObj alloc] initWithAllowed:res.allowed
                                               riskScore:res.riskScore
                                               errorCode:toNSString(res.errorCode)];
}

+ (NSString *)sanitizeNickname:(NSString *)rawNickname {
    return toNSString(telefam::sanitizeNickname(toCppString(rawNickname)));
}

+ (NSString *)buildPublicProfileLink:(NSString *)username {
    return toNSString(telefam::buildPublicProfileLink(toCppString(username)));
}

+ (NSString *)parseProfileDeepLink:(NSString *)rawUri {
    return toNSString(telefam::parseProfileDeepLinkHandle(toCppString(rawUri)));
}

+ (TelefamReportValidationObj *)validateReportWithCategory:(NSString *)category details:(NSString *)details {
    auto res = telefam::validateAndSanitizeReport(toCppString(category), toCppString(details));
    return [[TelefamReportValidationObj alloc] initWithValid:res.valid
                                                    category:toNSString(res.category)
                                                     details:toNSString(res.details)
                                                   errorCode:toNSString(res.errorCode)];
}

+ (TelefamQrMatrixObj *)generateQrMatrix:(NSString *)content {
    auto res = telefam::generateQrCodeMatrix(toCppString(content));
    return [[TelefamQrMatrixObj alloc] initWithValid:res.valid
                                                size:(NSInteger)res.size
                                             modules:toNSString(res.modulesBitString)
                                           errorCode:toNSString(res.errorCode)];
}

+ (NSString *)validateQrHexColor:(NSString *)rawHex {
    return toNSString(telefam::validateQrHexColor(toCppString(rawHex)));
}

+ (NSString *)sanitizeDeletionReason:(NSString *)reasonCode customNote:(NSString *)customNote {
    return toNSString(telefam::sanitizeDeletionReason(toCppString(reasonCode), toCppString(customNote)));
}

+ (TelefamTicketValidationObj *)validateTicketWithKind:(NSString *)kind
                                              category:(NSString *)category
                                               subject:(NSString *)subject
                                               details:(NSString *)details {
    auto res = telefam::validateAndSanitizeTicket(toCppString(kind), toCppString(category), toCppString(subject), toCppString(details));
    return [[TelefamTicketValidationObj alloc] initWithValid:res.valid
                                                        kind:toNSString(res.kind)
                                                    category:toNSString(res.category)
                                                     subject:toNSString(res.subject)
                                                     details:toNSString(res.details)
                                                   errorCode:toNSString(res.errorCode)];
}

+ (NSString *)normalizePrivacyScope:(NSString *)rawScope {
    return toNSString(telefam::normalizePrivacyScope3(toCppString(rawScope)));
}

+ (NSString *)normalizeScreenshotScope:(NSString *)rawScope {
    return toNSString(telefam::normalizeScreenshotScope(toCppString(rawScope)));
}

+ (NSString *)normalizeVideoQuality:(NSString *)rawQuality {
    return toNSString(telefam::normalizeVideoQuality(toCppString(rawQuality)));
}

+ (NSString *)normalizeLanguageCode:(NSString *)rawLang {
    return toNSString(telefam::normalizeLanguageCode(toCppString(rawLang)));
}

+ (NSInteger)backgroundMaxChars:(NSString *)backgroundId {
    return static_cast<NSInteger>(telefam::backgroundMaxChars(toCppString(backgroundId)));
}

+ (BOOL)shouldAutoRemoveBackground:(NSString *)backgroundId text:(NSString *)text {
    return telefam::shouldAutoRemoveBackground(toCppString(backgroundId), toCppString(text)) ? YES : NO;
}

+ (NSString *)normalizePostAudience:(NSString *)rawAudience {
    return toNSString(telefam::normalizePostAudience(toCppString(rawAudience)));
}

+ (NSString *)normalizePostFontId:(NSString *)rawFontId {
    return toNSString(telefam::normalizePostFontId(toCppString(rawFontId)));
}

+ (NSString *)normalizePostBackgroundId:(NSString *)rawBackgroundId {
    return toNSString(telefam::normalizePostBackgroundId(toCppString(rawBackgroundId)));
}

+ (NSDictionary *)inspectAnyMediaData:(NSData *)data
                          declaredExt:(NSString *)declaredExt
                             maxBytes:(int64_t)maxBytes {
    const uint8_t *bytes = data.length > 0 ? static_cast<const uint8_t *>(data.bytes) : nullptr;
    auto res = telefam::inspectAnyMediaPayload(bytes, static_cast<size_t>(data.length), toCppString(declaredExt), maxBytes);
    return @{
        @"valid": @(res.valid),
        @"category": toNSString(res.category),
        @"detectedMime": toNSString(res.detectedMime),
        @"canonicalExt": toNSString(res.canonicalExt),
        @"sha256Fingerprint": toNSString(res.sha256Fingerprint),
        @"errorCode": toNSString(res.errorCode)
    };
}

+ (NSString *)computeDHash64:(NSData *)gray9x8 {
    if (gray9x8.length < 72) return @"0000000000000000";
    return toNSString(telefam::computeDHash64Hex(static_cast<const uint8_t *>(gray9x8.bytes)));
}

+ (NSString *)computePHash64:(NSData *)gray32x32 {
    if (gray32x32.length < 1024) return @"0000000000000000";
    return toNSString(telefam::computePHash64Hex(static_cast<const uint8_t *>(gray32x32.bytes)));
}

+ (NSDictionary *)validatePostWithText:(NSString *)rawText
                           description:(NSString *)rawDescription
                              hashtags:(NSString *)rawHashtags
                              audience:(NSString *)rawAudience
                                fontId:(NSString *)rawFontId
                            fontSizeSp:(NSInteger)fontSizeSp
                          backgroundId:(NSString *)rawBackgroundId
                            photoCount:(NSInteger)photoCount
                              hasVideo:(BOOL)hasVideo
                           trimStartMs:(int64_t)trimStartMs
                             trimEndMs:(int64_t)trimEndMs {
    auto res = telefam::validateAndSanitizePost(
        toCppString(rawText),
        toCppString(rawDescription),
        toCppString(rawHashtags),
        toCppString(rawAudience),
        toCppString(rawFontId),
        static_cast<int>(fontSizeSp),
        toCppString(rawBackgroundId),
        static_cast<int>(photoCount),
        hasVideo == YES,
        trimStartMs,
        trimEndMs
    );
    NSMutableArray<NSString *> *tags = [NSMutableArray arrayWithCapacity:res.hashtags.size()];
    for (const auto &tag : res.hashtags) {
        [tags addObject:toNSString(tag)];
    }
    return @{
        @"valid": @(res.valid),
        @"sanitizedText": toNSString(res.sanitizedText),
        @"sanitizedDescription": toNSString(res.sanitizedDescription),
        @"hashtags": tags,
        @"audience": toNSString(res.audience),
        @"fontId": toNSString(res.fontId),
        @"fontSizeSp": @(res.fontSizeSp),
        @"backgroundId": toNSString(res.backgroundId),
        @"backgroundAutoRemoved": @(res.backgroundAutoRemoved),
        @"errorCode": toNSString(res.errorCode)
    };
}

@end
