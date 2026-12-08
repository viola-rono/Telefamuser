#import <Foundation/Foundation.h>

NS_ASSUME_NONNULL_BEGIN

@interface TelefamCountryObj : NSObject
@property (nonatomic, copy, readonly) NSString *iso2;
@property (nonatomic, copy, readonly) NSString *dialCode;
@property (nonatomic, copy, readonly) NSString *name;
@property (nonatomic, copy, readonly) NSString *flag;
@property (nonatomic, assign, readonly) NSInteger minDigits;
@property (nonatomic, assign, readonly) NSInteger maxDigits;
@end

@interface TelefamPhoneValidationObj : NSObject
@property (nonatomic, assign, readonly) BOOL valid;
@property (nonatomic, copy, readonly) NSString *e164;
@property (nonatomic, copy, readonly) NSString *formatted;
@property (nonatomic, copy, readonly) NSString *errorCode;
@end

@interface TelefamCooldownObj : NSObject
@property (nonatomic, assign, readonly) BOOL inHourlyCooldown;
@property (nonatomic, assign, readonly) int64_t remainingSeconds;
@property (nonatomic, assign, readonly) NSInteger attempts;
@property (nonatomic, copy, readonly) NSString *formatted;
@end

@interface TelefamProfileValidationObj : NSObject
@property (nonatomic, assign, readonly) BOOL valid;
@property (nonatomic, copy, readonly) NSString *displayName;
@property (nonatomic, copy, readonly) NSString *username;
@property (nonatomic, copy, readonly) NSString *countryIso;
@property (nonatomic, copy, readonly) NSString *gender;
@property (nonatomic, copy, readonly) NSString *dateOfBirth;
@property (nonatomic, copy, readonly) NSString *bio;
@property (nonatomic, copy, readonly) NSString *errorCode;
@end

@interface TelefamMediaInspectionObj : NSObject
@property (nonatomic, assign, readonly) BOOL valid;
@property (nonatomic, copy, readonly) NSString *detectedMime;
@property (nonatomic, copy, readonly) NSString *canonicalExt;
@property (nonatomic, copy, readonly) NSString *sha256Fingerprint;
@property (nonatomic, copy, readonly) NSString *errorCode;
@end

@interface TelefamFollowRiskObj : NSObject
@property (nonatomic, assign, readonly) BOOL allowed;
@property (nonatomic, assign, readonly) NSInteger riskScore;
@property (nonatomic, copy, readonly) NSString *errorCode;
@end

@interface TelefamReportValidationObj : NSObject
@property (nonatomic, assign, readonly) BOOL valid;
@property (nonatomic, copy, readonly) NSString *category;
@property (nonatomic, copy, readonly) NSString *details;
@property (nonatomic, copy, readonly) NSString *errorCode;
@end

@interface TelefamQrMatrixObj : NSObject
@property (nonatomic, assign, readonly) BOOL valid;
@property (nonatomic, assign, readonly) NSInteger size;
@property (nonatomic, copy, readonly) NSString *modules;
@property (nonatomic, copy, readonly) NSString *errorCode;
@end

@interface TelefamTicketValidationObj : NSObject
@property (nonatomic, assign, readonly) BOOL valid;
@property (nonatomic, copy, readonly) NSString *kind;
@property (nonatomic, copy, readonly) NSString *category;
@property (nonatomic, copy, readonly) NSString *subject;
@property (nonatomic, copy, readonly) NSString *details;
@property (nonatomic, copy, readonly) NSString *errorCode;
@end

@interface TelefamCoreBridge : NSObject
+ (NSArray<TelefamCountryObj *> *)allCountries;
+ (NSString *)inferCountryIsoWithNetwork:(NSString *)networkIso
                                     sim:(NSString *)simIso
                                  locale:(NSString *)localeIso
                                timezone:(NSString *)timezoneId;
+ (TelefamPhoneValidationObj *)validatePhoneWithIso:(NSString *)iso2 rawInput:(NSString *)rawInput;
+ (BOOL)validateOtp:(NSString *)otp;
+ (TelefamCooldownObj *)evaluateCooldownAtEpoch:(int64_t)nowEpoch
                              resendAvailableAt:(int64_t)resendAt
                                hourlyLockUntil:(int64_t)hourlyUntil
                                       attempts:(NSInteger)attempts;
+ (NSString *)deriveStableDeviceIdWithVendorId:(NSString *)vendorId
                                 keychainSecret:(NSString *)secret
                                       bundleId:(NSString *)bundleId;
+ (NSString *)signEnvelopeWithMethod:(NSString *)method
                                path:(NSString *)path
                        timestampSec:(NSString *)timestampSec
                               nonce:(NSString *)nonce
                            deviceId:(NSString *)deviceId
                            bodyJson:(NSString *)bodyJson
                              secret:(NSString *)secret;
+ (NSString *)signEnvelopeWithMethod:(NSString *)method
                                path:(NSString *)path
                        timestampSec:(NSString *)timestampSec
                               nonce:(NSString *)nonce
                            deviceId:(NSString *)deviceId
                            bodyData:(NSData *)bodyData
                              secret:(NSString *)secret;
+ (NSString *)sha256Hex:(NSString *)input;
+ (NSString *)sha256HexData:(NSData *)data;
+ (NSString *)sanitizeErrorWithIsRelease:(BOOL)isRelease
                           isUnreachable:(BOOL)isUnreachable
                              httpStatus:(NSInteger)httpStatus
                              rawMessage:(NSString *)rawMessage;
+ (NSString *)deriveDefaultDisplayNameWithEmail:(NSString *)email rawName:(NSString *)rawName;
+ (NSString *)formatRandomTeleUsernameWithRandomBits:(uint64_t)randomBits;
+ (TelefamProfileValidationObj *)validateProfileWithDisplayName:(NSString *)displayName
                                                       username:(NSString *)username
                                                     countryIso:(NSString *)countryIso
                                                         gender:(NSString *)gender
                                                    dateOfBirth:(NSString *)dateOfBirth
                                                            bio:(NSString *)bio
                                                    currentYear:(NSInteger)currentYear;
+ (TelefamMediaInspectionObj *)inspectMediaData:(NSData *)data
                                      declaredExt:(NSString *)declaredExt
                                         maxBytes:(int64_t)maxBytes;
+ (NSString *)sanitizeCommunityQuery:(NSString *)rawQuery;
+ (NSString *)resolveFollowStateWithIFollow:(BOOL)iFollow theyFollowMe:(BOOL)theyFollowMe;
+ (TelefamFollowRiskObj *)evaluateFollowBurstWithTapsInMinute:(NSInteger)taps msSinceLastTap:(int64_t)msSince;
+ (NSString *)sanitizeNickname:(NSString *)rawNickname;
+ (NSString *)buildPublicProfileLink:(NSString *)username;
+ (NSString *)parseProfileDeepLink:(NSString *)rawUri;
+ (TelefamReportValidationObj *)validateReportWithCategory:(NSString *)category details:(NSString *)details;
+ (TelefamQrMatrixObj *)generateQrMatrix:(NSString *)content;
+ (NSString *)validateQrHexColor:(NSString *)rawHex;
+ (NSString *)sanitizeDeletionReason:(NSString *)reasonCode customNote:(NSString *)customNote;
+ (TelefamTicketValidationObj *)validateTicketWithKind:(NSString *)kind
                                              category:(NSString *)category
                                               subject:(NSString *)subject
                                               details:(NSString *)details;
+ (NSString *)normalizePrivacyScope:(NSString *)rawScope;
+ (NSString *)normalizeScreenshotScope:(NSString *)rawScope;
+ (NSString *)normalizeVideoQuality:(NSString *)rawQuality;
+ (NSString *)normalizeLanguageCode:(NSString *)rawLang;
+ (NSInteger)backgroundMaxChars:(NSString *)backgroundId;
+ (BOOL)shouldAutoRemoveBackground:(NSString *)backgroundId text:(NSString *)text;
+ (NSString *)normalizePostAudience:(NSString *)rawAudience;
+ (NSString *)normalizePostFontId:(NSString *)rawFontId;
+ (NSString *)normalizePostBackgroundId:(NSString *)rawBackgroundId;
+ (NSDictionary *)inspectAnyMediaData:(NSData *)data
                          declaredExt:(NSString *)declaredExt
                             maxBytes:(int64_t)maxBytes;
+ (NSString *)computeDHash64:(NSData *)gray9x8;
+ (NSString *)computePHash64:(NSData *)gray32x32;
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
                             trimEndMs:(int64_t)trimEndMs;
@end

NS_ASSUME_NONNULL_END
