package com.developersforrum.company.app.data.remote

import com.developersforrum.company.app.security.AccountSettingsPayload
import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import okhttp3.RequestBody
import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query

@JsonClass(generateAdapter = true)
data class OtpSendRequest(
    @Json(name = "phone_e164") val phoneE164: String
)

@JsonClass(generateAdapter = true)
data class OtpSendResponse(
    @Json(name = "status") val status: String? = null,
    @Json(name = "resend_after_seconds") val resendAfterSeconds: Int = 60,
    @Json(name = "in_hourly_cooldown") val inHourlyCooldown: Boolean = false,
    @Json(name = "retry_after_seconds") val retryAfterSeconds: Int? = null,
    @Json(name = "error") val error: String? = null
)

@JsonClass(generateAdapter = true)
data class OtpVerifyRequest(
    @Json(name = "phone_e164") val phoneE164: String,
    @Json(name = "otp") val otp: String
)

@JsonClass(generateAdapter = true)
data class GoogleVerifyRequest(
    @Json(name = "id_token") val idToken: String,
    @Json(name = "nonce") val nonce: String
)

@JsonClass(generateAdapter = true)
data class RefreshRequest(
    @Json(name = "refresh_token") val refreshToken: String
)

@JsonClass(generateAdapter = true)
data class CoverImageDto(
    @Json(name = "id") val id: String,
    @Json(name = "url") val url: String,
    @Json(name = "fingerprint_sha256") val fingerprintSha256: String = ""
)

@JsonClass(generateAdapter = true)
data class AuthSessionResponse(
    @Json(name = "access_token") val accessToken: String,
    @Json(name = "refresh_token") val refreshToken: String,
    @Json(name = "expires_in") val expiresIn: Int,
    @Json(name = "role") val role: String,
    @Json(name = "user_id") val userId: String,
    @Json(name = "auth_method") val authMethod: String? = null,
    @Json(name = "account_recovered") val accountRecovered: Boolean? = null,
    @Json(name = "phone") val phone: String? = null,
    @Json(name = "phone_verified") val phoneVerified: Boolean? = null,
    @Json(name = "email") val email: String? = null,
    @Json(name = "display_name") val displayName: String? = null,
    @Json(name = "username") val username: String? = null,
    @Json(name = "bio") val bio: String? = null,
    @Json(name = "country_iso") val countryIso: String? = null,
    @Json(name = "gender") val gender: String? = null,
    @Json(name = "date_of_birth") val dateOfBirth: String? = null,
    @Json(name = "avatar_url") val avatarUrl: String? = null,
    @Json(name = "cover_images") val coverImages: List<CoverImageDto>? = null,
    @Json(name = "followers_count") val followersCount: Int? = null,
    @Json(name = "following_count") val followingCount: Int? = null,
    @Json(name = "subscribers_count") val subscribersCount: Int? = null,
    @Json(name = "privacy_show_followers") val privacyShowFollowers: Boolean? = null,
    @Json(name = "privacy_show_following") val privacyShowFollowing: Boolean? = null,
    @Json(name = "privacy_show_subscribers") val privacyShowSubscribers: Boolean? = null,
    @Json(name = "private_account") val privateAccount: Boolean? = null,
    @Json(name = "privacy_view_profile") val privacyViewProfile: String? = null,
    @Json(name = "privacy_message_request") val privacyMessageRequest: String? = null,
    @Json(name = "privacy_copy_messages") val privacyCopyMessages: String? = null,
    @Json(name = "privacy_download_media") val privacyDownloadMedia: String? = null,
    @Json(name = "privacy_forward_messages") val privacyForwardMessages: String? = null,
    @Json(name = "privacy_screenshot_chats") val privacyScreenshotChats: String? = null,
    @Json(name = "privacy_followers_scope") val privacyFollowersScope: String? = null,
    @Json(name = "privacy_following_scope") val privacyFollowingScope: String? = null,
    @Json(name = "privacy_subscribers_scope") val privacySubscribersScope: String? = null,
    @Json(name = "privacy_online_indicator") val privacyOnlineIndicator: Boolean? = null,
    @Json(name = "privacy_typing_indicator") val privacyTypingIndicator: Boolean? = null,
    @Json(name = "privacy_last_seen") val privacyLastSeen: String? = null,
    @Json(name = "privacy_read_receipts") val privacyReadReceipts: Boolean? = null,
    @Json(name = "privacy_delivery_status") val privacyDeliveryStatus: Boolean? = null,
    @Json(name = "notif_push") val notifPush: Boolean? = null,
    @Json(name = "notif_email") val notifEmail: Boolean? = null,
    @Json(name = "notif_sms") val notifSms: Boolean? = null,
    @Json(name = "pref_suggested_content") val prefSuggestedContent: Boolean? = null,
    @Json(name = "pref_language") val prefLanguage: String? = null,
    @Json(name = "pref_video_quality") val prefVideoQuality: String? = null
)

@JsonClass(generateAdapter = true)
data class UserProfileResponse(
    @Json(name = "user_id") val userId: String,
    @Json(name = "role") val role: String,
    @Json(name = "auth_method") val authMethod: String? = null,
    @Json(name = "phone") val phone: String? = null,
    @Json(name = "phone_verified") val phoneVerified: Boolean? = null,
    @Json(name = "email") val email: String? = null,
    @Json(name = "display_name") val displayName: String? = null,
    @Json(name = "username") val username: String? = null,
    @Json(name = "bio") val bio: String? = null,
    @Json(name = "country_iso") val countryIso: String? = null,
    @Json(name = "gender") val gender: String? = null,
    @Json(name = "date_of_birth") val dateOfBirth: String? = null,
    @Json(name = "avatar_url") val avatarUrl: String? = null,
    @Json(name = "cover_images") val coverImages: List<CoverImageDto>? = null,
    @Json(name = "followers_count") val followersCount: Int? = null,
    @Json(name = "following_count") val followingCount: Int? = null,
    @Json(name = "subscribers_count") val subscribersCount: Int? = null,
    @Json(name = "privacy_show_followers") val privacyShowFollowers: Boolean? = null,
    @Json(name = "privacy_show_following") val privacyShowFollowing: Boolean? = null,
    @Json(name = "privacy_show_subscribers") val privacyShowSubscribers: Boolean? = null,
    @Json(name = "private_account") val privateAccount: Boolean? = null,
    @Json(name = "privacy_view_profile") val privacyViewProfile: String? = null,
    @Json(name = "privacy_message_request") val privacyMessageRequest: String? = null,
    @Json(name = "privacy_copy_messages") val privacyCopyMessages: String? = null,
    @Json(name = "privacy_download_media") val privacyDownloadMedia: String? = null,
    @Json(name = "privacy_forward_messages") val privacyForwardMessages: String? = null,
    @Json(name = "privacy_screenshot_chats") val privacyScreenshotChats: String? = null,
    @Json(name = "privacy_followers_scope") val privacyFollowersScope: String? = null,
    @Json(name = "privacy_following_scope") val privacyFollowingScope: String? = null,
    @Json(name = "privacy_subscribers_scope") val privacySubscribersScope: String? = null,
    @Json(name = "privacy_online_indicator") val privacyOnlineIndicator: Boolean? = null,
    @Json(name = "privacy_typing_indicator") val privacyTypingIndicator: Boolean? = null,
    @Json(name = "privacy_last_seen") val privacyLastSeen: String? = null,
    @Json(name = "privacy_read_receipts") val privacyReadReceipts: Boolean? = null,
    @Json(name = "privacy_delivery_status") val privacyDeliveryStatus: Boolean? = null,
    @Json(name = "notif_push") val notifPush: Boolean? = null,
    @Json(name = "notif_email") val notifEmail: Boolean? = null,
    @Json(name = "notif_sms") val notifSms: Boolean? = null,
    @Json(name = "pref_suggested_content") val prefSuggestedContent: Boolean? = null,
    @Json(name = "pref_language") val prefLanguage: String? = null,
    @Json(name = "pref_video_quality") val prefVideoQuality: String? = null,
    @Json(name = "uploaded_media_id") val uploadedMediaId: String? = null,
    @Json(name = "fingerprint_sha256") val fingerprintSha256: String? = null
)

@JsonClass(generateAdapter = true)
data class ProfileUpdateRequest(
    @Json(name = "display_name") val displayName: String,
    @Json(name = "username") val username: String,
    @Json(name = "country_iso") val countryIso: String,
    @Json(name = "gender") val gender: String,
    @Json(name = "date_of_birth") val dateOfBirth: String,
    @Json(name = "bio") val bio: String
)

@JsonClass(generateAdapter = true)
data class HealthResponse(
    @Json(name = "status") val status: String
)

@JsonClass(generateAdapter = true)
data class CommunityMemberDto(
    @Json(name = "user_id") val userId: String,
    @Json(name = "display_name") val displayName: String,
    @Json(name = "username") val username: String,
    @Json(name = "avatar_url") val avatarUrl: String = "",
    @Json(name = "i_follow") val iFollow: Boolean = false,
    @Json(name = "follows_me") val followsMe: Boolean = false,
    @Json(name = "relationship_state") val relationshipState: String = "none",
    @Json(name = "suggested") val suggested: Boolean = false
)

@JsonClass(generateAdapter = true)
data class CommunityUsersResponse(
    @Json(name = "users") val users: List<CommunityMemberDto> = emptyList(),
    @Json(name = "tab") val tab: String = "all",
    @Json(name = "sort") val sort: String = "default",
    @Json(name = "coming_soon") val comingSoon: Boolean = false
)

@JsonClass(generateAdapter = true)
data class FollowToggleRequest(
    @Json(name = "target_user_id") val targetUserId: String,
    @Json(name = "action") val action: String
)

@JsonClass(generateAdapter = true)
data class FollowToggleResponse(
    @Json(name = "target_user_id") val targetUserId: String,
    @Json(name = "i_follow") val iFollow: Boolean,
    @Json(name = "follows_me") val followsMe: Boolean,
    @Json(name = "relationship_state") val relationshipState: String,
    @Json(name = "owner_following_count") val ownerFollowingCount: Int = 0,
    @Json(name = "risk_score") val riskScore: Int = 0
)

@JsonClass(generateAdapter = true)
data class PublicProfileDto(
    @Json(name = "user_id") val userId: String,
    @Json(name = "display_name") val displayName: String,
    @Json(name = "username") val username: String,
    @Json(name = "custom_nickname") val customNickname: String = "",
    @Json(name = "bio") val bio: String = "",
    @Json(name = "country_iso") val countryIso: String = "",
    @Json(name = "avatar_url") val avatarUrl: String = "",
    @Json(name = "cover_images") val coverImages: List<CoverImageDto> = emptyList(),
    @Json(name = "followers_count") val followersCount: Int = 0,
    @Json(name = "following_count") val followingCount: Int = 0,
    @Json(name = "subscribers_count") val subscribersCount: Int = 0,
    @Json(name = "privacy_show_followers") val privacyShowFollowers: Boolean = true,
    @Json(name = "privacy_show_following") val privacyShowFollowing: Boolean = true,
    @Json(name = "privacy_show_subscribers") val privacyShowSubscribers: Boolean = true,
    @Json(name = "i_follow") val iFollow: Boolean = false,
    @Json(name = "follows_me") val followsMe: Boolean = false,
    @Json(name = "relationship_state") val relationshipState: String = "none",
    @Json(name = "is_self") val isSelf: Boolean = false
)

@JsonClass(generateAdapter = true)
data class PublicProfileResponse(
    @Json(name = "profile") val profile: PublicProfileDto
)

@JsonClass(generateAdapter = true)
data class ConnectionsListResponse(
    @Json(name = "users") val users: List<CommunityMemberDto> = emptyList(),
    @Json(name = "kind") val kind: String = "followers"
)

@JsonClass(generateAdapter = true)
data class NicknameUpdateRequest(
    @Json(name = "target_user_id") val targetUserId: String,
    @Json(name = "nickname") val nickname: String
)

@JsonClass(generateAdapter = true)
data class NicknameUpdateResponse(
    @Json(name = "target_user_id") val targetUserId: String,
    @Json(name = "custom_nickname") val customNickname: String = ""
)

@JsonClass(generateAdapter = true)
data class BlockUserRequest(
    @Json(name = "target_user_id") val targetUserId: String
)

@JsonClass(generateAdapter = true)
data class BlockUserResponse(
    @Json(name = "blocked") val blocked: Boolean,
    @Json(name = "target_user_id") val targetUserId: String
)

@JsonClass(generateAdapter = true)
data class BlockedUserDto(
    @Json(name = "user_id") val userId: String,
    @Json(name = "display_name") val displayName: String,
    @Json(name = "username") val username: String,
    @Json(name = "avatar_url") val avatarUrl: String = "",
    @Json(name = "blocked_at_epoch") val blockedAtEpoch: Long = 0L
)

@JsonClass(generateAdapter = true)
data class BlockedUsersResponse(
    @Json(name = "blocked_users") val blockedUsers: List<BlockedUserDto> = emptyList()
)

@JsonClass(generateAdapter = true)
data class ReportUserRequest(
    @Json(name = "target_user_id") val targetUserId: String,
    @Json(name = "category") val category: String,
    @Json(name = "details") val details: String
)

@JsonClass(generateAdapter = true)
data class ReportUserResponse(
    @Json(name = "report_id") val reportId: String,
    @Json(name = "status") val status: String
)

@JsonClass(generateAdapter = true)
data class PrivacySettingsRequest(
    @Json(name = "privacy_show_followers") val privacyShowFollowers: Boolean,
    @Json(name = "privacy_show_following") val privacyShowFollowing: Boolean,
    @Json(name = "privacy_show_subscribers") val privacyShowSubscribers: Boolean
)

@JsonClass(generateAdapter = true)
data class PrivacyProfileWrapper(
    @Json(name = "profile") val profile: UserProfileResponse
)

@JsonClass(generateAdapter = true)
data class DeleteAccountRequest(
    @Json(name = "reason") val reason: String,
    @Json(name = "otp") val otp: String? = null,
    @Json(name = "id_token") val idToken: String? = null,
    @Json(name = "nonce") val nonce: String? = null
)

@JsonClass(generateAdapter = true)
data class DeleteAccountResponse(
    @Json(name = "status") val status: String,
    @Json(name = "purge_after_days") val purgeAfterDays: Int = 30,
    @Json(name = "scheduled_purge_at") val scheduledPurgeAt: String = "",
    @Json(name = "scheduled_purge_epoch") val scheduledPurgeEpoch: Long = 0L
)

@JsonClass(generateAdapter = true)
data class CreateTicketRequest(
    @Json(name = "kind") val kind: String,
    @Json(name = "category") val category: String,
    @Json(name = "subject") val subject: String,
    @Json(name = "details") val details: String
)

@JsonClass(generateAdapter = true)
data class SupportTicketDto(
    @Json(name = "ticket_id") val ticketId: String,
    @Json(name = "kind") val kind: String,
    @Json(name = "category") val category: String,
    @Json(name = "subject") val subject: String,
    @Json(name = "details") val details: String,
    @Json(name = "status") val status: String = "open",
    @Json(name = "created_at_epoch") val createdAtEpoch: Long = 0L
)

@JsonClass(generateAdapter = true)
data class TicketResponse(
    @Json(name = "ticket") val ticket: SupportTicketDto
)

@JsonClass(generateAdapter = true)
data class TicketsListResponse(
    @Json(name = "tickets") val tickets: List<SupportTicketDto> = emptyList()
)

@JsonClass(generateAdapter = true)
data class MediaUploadResponse(
    @Json(name = "asset_id") val assetId: String,
    @Json(name = "media_kind") val mediaKind: String,
    @Json(name = "mime_type") val mimeType: String,
    @Json(name = "byte_size") val byteSize: Long,
    @Json(name = "original_sha256") val originalSha256: String,
    @Json(name = "matched_existing_asset_id") val matchedExistingAssetId: String = ""
)

@JsonClass(generateAdapter = true)
data class PostAttachmentDto(
    @Json(name = "asset_id") val assetId: String,
    @Json(name = "thumbnail_asset_id") val thumbnailAssetId: String = "",
    @Json(name = "selected_thumb_index") val selectedThumbIndex: Int = 0,
    @Json(name = "caption") val caption: String = ""
)

@JsonClass(generateAdapter = true)
data class CreatePostRequest(
    @Json(name = "text") val text: String,
    @Json(name = "description") val description: String,
    @Json(name = "hashtags") val hashtags: List<String>,
    @Json(name = "audience") val audience: String,
    @Json(name = "font_id") val fontId: String,
    @Json(name = "font_size_sp") val fontSizeSp: Int,
    @Json(name = "text_color_hex") val textColorHex: String,
    @Json(name = "is_bold") val isBold: Boolean,
    @Json(name = "is_italic") val isItalic: Boolean,
    @Json(name = "is_underline") val isUnderline: Boolean,
    @Json(name = "background_id") val backgroundId: String,
    @Json(name = "trim_start_ms") val trimStartMs: Long = 0L,
    @Json(name = "trim_end_ms") val trimEndMs: Long = 0L,
    @Json(name = "attachments") val attachments: List<PostAttachmentDto> = emptyList()
)

@JsonClass(generateAdapter = true)
data class CreatePostResponse(
    @Json(name = "post_id") val postId: String,
    @Json(name = "stage") val stage: String,
    @Json(name = "progress_pct") val progressPct: Int = 0,
    @Json(name = "hashtags") val hashtags: List<String> = emptyList(),
    @Json(name = "audience") val audience: String = "public",
    @Json(name = "background_id") val backgroundId: String = "none"
)

@JsonClass(generateAdapter = true)
data class PostStatusResponse(
    @Json(name = "post_id") val postId: String,
    @Json(name = "stage") val stage: String,
    @Json(name = "progress_pct") val progressPct: Int = 0,
    @Json(name = "failure_code") val failureCode: String = "",
    @Json(name = "media_count") val mediaCount: Int = 0,
    @Json(name = "image_fingerprints_stored") val imageFingerprintsStored: Int = 0,
    @Json(name = "video_frame_fingerprints_stored") val videoFrameFingerprintsStored: Int = 0,
    @Json(name = "variants_ready") val variantsReady: Int = 0
)

@JsonClass(generateAdapter = true)
data class MediaRecombineRequest(
    @Json(name = "asset_id") val assetId: String
)

@JsonClass(generateAdapter = true)
data class MediaRecombineResponse(
    @Json(name = "ok") val ok: Boolean = false,
    @Json(name = "recombined_filename") val recombinedFilename: String = ""
)

interface TelefamAuthApi {
    @GET("/health")
    suspend fun health(): Response<HealthResponse>

    @POST("/api/v1/auth/otp/send")
    suspend fun sendOtp(@Body body: OtpSendRequest): Response<OtpSendResponse>

    @POST("/api/v1/auth/otp/verify")
    suspend fun verifyOtp(@Body body: OtpVerifyRequest): Response<AuthSessionResponse>

    @POST("/api/v1/auth/google/verify")
    suspend fun verifyGoogle(@Body body: GoogleVerifyRequest): Response<AuthSessionResponse>

    @POST("/api/v1/auth/session/refresh")
    suspend fun refreshSession(@Body body: RefreshRequest): Response<AuthSessionResponse>

    @POST("/api/v1/auth/logout")
    suspend fun logout(@Header("Authorization") bearer: String): Response<Unit>

    @GET("/api/v1/auth/me")
    suspend fun me(@Header("Authorization") bearer: String): Response<UserProfileResponse>

    @GET("/api/v1/profile/me")
    suspend fun getProfileMe(@Header("Authorization") bearer: String): Response<UserProfileResponse>

    @PUT("/api/v1/profile/me")
    suspend fun updateProfileMe(
        @Header("Authorization") bearer: String,
        @Body body: ProfileUpdateRequest
    ): Response<UserProfileResponse>

    @POST("/api/v1/profile/phone/verify-link")
    suspend fun verifyPhoneLink(
        @Header("Authorization") bearer: String,
        @Body body: OtpVerifyRequest
    ): Response<UserProfileResponse>

    @POST("/api/v1/profile/media/avatar")
    suspend fun uploadAvatar(
        @Header("Authorization") bearer: String,
        @Header("X-Media-Ext") declaredExt: String,
        @Body payload: RequestBody
    ): Response<UserProfileResponse>

    @POST("/api/v1/profile/media/cover")
    suspend fun uploadCover(
        @Header("Authorization") bearer: String,
        @Header("X-Media-Ext") declaredExt: String,
        @Body payload: RequestBody
    ): Response<UserProfileResponse>

    @DELETE("/api/v1/profile/media/cover/{mediaId}")
    suspend fun deleteCover(
        @Header("Authorization") bearer: String,
        @Path("mediaId") mediaId: String
    ): Response<UserProfileResponse>

    @GET("/api/v1/community/users")
    suspend fun getCommunityUsers(
        @Header("Authorization") bearer: String,
        @Query("tab") tab: String,
        @Query("q") query: String,
        @Query("sort") sort: String,
        @Query("limit") limit: Int = 60,
        @Query("offset") offset: Int = 0
    ): Response<CommunityUsersResponse>

    @POST("/api/v1/community/follow")
    suspend fun toggleCommunityFollow(
        @Header("Authorization") bearer: String,
        @Body body: FollowToggleRequest
    ): Response<FollowToggleResponse>

    @GET("/api/v1/profile/user/{target}")
    suspend fun getPublicProfile(
        @Header("Authorization") bearer: String,
        @Path("target") target: String
    ): Response<PublicProfileResponse>

    @GET("/api/v1/profile/user/{target}/connections")
    suspend fun getProfileConnections(
        @Header("Authorization") bearer: String,
        @Path("target") target: String,
        @Query("kind") kind: String,
        @Query("limit") limit: Int = 60,
        @Query("offset") offset: Int = 0
    ): Response<ConnectionsListResponse>

    @PUT("/api/v1/profile/nickname")
    suspend fun setUserNickname(
        @Header("Authorization") bearer: String,
        @Body body: NicknameUpdateRequest
    ): Response<NicknameUpdateResponse>

    @POST("/api/v1/profile/block")
    suspend fun blockUser(
        @Header("Authorization") bearer: String,
        @Body body: BlockUserRequest
    ): Response<BlockUserResponse>

    @DELETE("/api/v1/profile/block/{targetId}")
    suspend fun unblockUser(
        @Header("Authorization") bearer: String,
        @Path("targetId") targetId: String
    ): Response<BlockUserResponse>

    @GET("/api/v1/profile/blocked")
    suspend fun getBlockedUsers(
        @Header("Authorization") bearer: String
    ): Response<BlockedUsersResponse>

    @POST("/api/v1/profile/report")
    suspend fun submitUserReport(
        @Header("Authorization") bearer: String,
        @Body body: ReportUserRequest
    ): Response<ReportUserResponse>

    @PUT("/api/v1/profile/privacy")
    suspend fun updatePrivacySettings(
        @Header("Authorization") bearer: String,
        @Body body: PrivacySettingsRequest
    ): Response<PrivacyProfileWrapper>

    @GET("/api/v1/settings/all")
    suspend fun getAllSettings(
        @Header("Authorization") bearer: String
    ): Response<PrivacyProfileWrapper>

    @PUT("/api/v1/settings/all")
    suspend fun updateAllSettings(
        @Header("Authorization") bearer: String,
        @Body body: AccountSettingsPayload
    ): Response<PrivacyProfileWrapper>

    @POST("/api/v1/account/data-export")
    suspend fun exportAccountData(
        @Header("Authorization") bearer: String
    ): Response<ResponseBody>

    @POST("/api/v1/account/delete/send-otp")
    suspend fun sendDeleteAccountOtp(
        @Header("Authorization") bearer: String
    ): Response<OtpSendResponse>

    @POST("/api/v1/account/delete/verify-and-schedule")
    suspend fun verifyAndScheduleDelete(
        @Header("Authorization") bearer: String,
        @Body body: DeleteAccountRequest
    ): Response<DeleteAccountResponse>

    @GET("/api/v1/support/tickets")
    suspend fun getSupportTickets(
        @Header("Authorization") bearer: String
    ): Response<TicketsListResponse>

    @POST("/api/v1/support/tickets")
    suspend fun createSupportTicket(
        @Header("Authorization") bearer: String,
        @Body body: CreateTicketRequest
    ): Response<TicketResponse>

    @POST("/api/v1/media/upload")
    suspend fun uploadPostMedia(
        @Header("Authorization") bearer: String,
        @Header("X-Media-Kind") mediaKind: String,
        @Header("X-Media-Ext") declaredExt: String,
        @Header("X-Idempotency-Key") idempotencyKey: String,
        @Header("X-Trim-Start-Ms") trimStartMs: Long,
        @Header("X-Trim-End-Ms") trimEndMs: Long,
        @Body payload: RequestBody
    ): Response<MediaUploadResponse>

    @POST("/api/v1/posts")
    suspend fun createPost(
        @Header("Authorization") bearer: String,
        @Body body: CreatePostRequest
    ): Response<CreatePostResponse>

    @GET("/api/v1/posts/{postId}/status")
    suspend fun getPostStatus(
        @Header("Authorization") bearer: String,
        @Path("postId") postId: String
    ): Response<PostStatusResponse>

    @POST("/api/v1/media/recombine")
    suspend fun recombineMedia(
        @Header("Authorization") bearer: String,
        @Body body: MediaRecombineRequest
    ): Response<MediaRecombineResponse>
}
