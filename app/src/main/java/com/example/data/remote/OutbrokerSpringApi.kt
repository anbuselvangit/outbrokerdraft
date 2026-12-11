package com.example.data.remote

import okhttp3.MultipartBody
import okhttp3.RequestBody
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.Multipart
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Part
import retrofit2.http.Path
import retrofit2.http.Query

/**
 * Production Retrofit REST Contract for the OUTBROKER Customer Android App
 * targeting the Java Spring Boot + PostgreSQL backend (/api/v1/).
 *
 * Security isolation: Zero Admin approval or moderation endpoints exist in the
 * customer mobile client. User identity is always extracted from the Bearer JWT on the backend.
 */
interface OutbrokerSpringApi {
    @GET("health")
    suspend fun checkHealth(): Response<ApiEnvelopeDto<HealthPayloadDto>>

    @POST("auth/register")
    suspend fun register(
        @Body request: RegisterRequestDto
    ): Response<ApiEnvelopeDto<AuthResponseDto>>

    @POST("auth/login")
    suspend fun login(
        @Body request: LoginRequestDto
    ): Response<ApiEnvelopeDto<AuthResponseDto>>

    @POST("auth/dev-login")
    suspend fun devLogin(
        @Body request: DevLoginRequestDto
    ): Response<ApiEnvelopeDto<AuthResponseDto>>

    @POST("auth/refresh")
    suspend fun refreshSession(
        @Body request: RefreshTokenRequestDto
    ): Response<ApiEnvelopeDto<AuthResponseDto>>

    @POST("auth/logout")
    suspend fun logout(
        @Body request: RefreshTokenRequestDto
    ): Response<ApiEnvelopeDto<Unit>>

    @POST("auth/forgot-password")
    suspend fun forgotPassword(
        @Body request: ForgotPasswordRequestDto
    ): Response<ApiEnvelopeDto<PasswordResetInitDto>>

    @POST("auth/reset-password")
    suspend fun resetPassword(
        @Body request: ResetPasswordRequestDto
    ): Response<ApiEnvelopeDto<Unit>>

    @POST("auth/email-otp/send")
    suspend fun sendEmailOtp(
        @Header("Authorization") bearerToken: String
    ): Response<ApiEnvelopeDto<OtpDispatchDto>>

    @POST("auth/email-otp/verify")
    suspend fun verifyEmailOtp(
        @Header("Authorization") bearerToken: String,
        @Body request: VerifyEmailOtpRequestDto
    ): Response<ApiEnvelopeDto<AuthUserDto>>

    @POST("auth/phone-otp/send")
    suspend fun sendPhoneOtp(
        @Header("Authorization") bearerToken: String
    ): Response<ApiEnvelopeDto<PhoneVerificationStatusDto>>

    @GET("search/properties")
    suspend fun searchApprovedProperties(
        @Query("purpose") purpose: String? = null,
        @Query("city") city: String? = null,
        @Query("locality") locality: String? = null,
        @Query("propertyType") propertyType: String? = null,
        @Query("bhk") bhk: Int? = null,
        @Query("minPrice") minPrice: Long? = null,
        @Query("maxPrice") maxPrice: Long? = null,
        @Query("page") page: Int = 0,
        @Query("size") size: Int = 20
    ): Response<ApiEnvelopeDto<PagedPropertiesDto>>

    @POST("properties")
    suspend fun submitProperty(
        @Header("Authorization") bearerToken: String,
        @Body request: PropertySubmitDto
    ): Response<ApiEnvelopeDto<PropertySummaryDto>>

    @Multipart
    @POST("properties/{id}/images")
    suspend fun uploadPropertyImage(
        @Header("Authorization") bearerToken: String,
        @Path("id") propertyId: Long,
        @Part file: MultipartBody.Part,
        @Part("cover") cover: RequestBody? = null
    ): Response<ApiEnvelopeDto<PropertyImageUploadDto>>

    @PUT("properties/{id}")
    suspend fun editProperty(
        @Header("Authorization") bearerToken: String,
        @Path("id") propertyId: Long,
        @Body request: PropertySubmitDto
    ): Response<ApiEnvelopeDto<PropertySummaryDto>>

    @GET("properties/mine")
    suspend fun getMyProperties(
        @Header("Authorization") bearerToken: String
    ): Response<ApiEnvelopeDto<List<PropertySummaryDto>>>

    @GET("properties/{id}")
    suspend fun getProperty(
        @Header("Authorization") bearerToken: String?,
        @Path("id") propertyId: Long
    ): Response<ApiEnvelopeDto<PropertySummaryDto>>

    @DELETE("properties/{id}")
    suspend fun deleteProperty(
        @Header("Authorization") bearerToken: String,
        @Path("id") propertyId: Long
    ): Response<ApiEnvelopeDto<Unit>>

    @POST("properties/{id}/verification/challenge")
    suspend fun requestVerificationChallenge(
        @Header("Authorization") bearerToken: String,
        @Path("id") propertyId: Long
    ): Response<ApiEnvelopeDto<VerificationChallengeDto>>

    @Multipart
    @POST("properties/{id}/verify-photo-gps")
    suspend fun verifyPhotoGpsMultipart(
        @Header("Authorization") bearerToken: String,
        @Path("id") propertyId: Long,
        @Part photo: MultipartBody.Part,
        @Part("latitude") latitude: RequestBody,
        @Part("longitude") longitude: RequestBody,
        @Part("accuracy") accuracy: RequestBody,
        @Part("capturedAt") capturedAt: RequestBody,
        @Part("isMock") isMock: RequestBody,
        @Part("nonce") nonce: RequestBody
    ): Response<ApiEnvelopeDto<VerificationUploadResponseDto>>

    @GET("properties/{id}/verification/status")
    suspend fun getVerificationStatus(
        @Header("Authorization") bearerToken: String,
        @Path("id") propertyId: Long
    ): Response<ApiEnvelopeDto<OwnerVerificationStatusDto>>

    @GET("notifications")
    suspend fun getNotifications(
        @Header("Authorization") bearerToken: String
    ): Response<ApiEnvelopeDto<List<CustomerNotificationDto>>>

    @PATCH("notifications/{id}/read")
    suspend fun markNotificationRead(
        @Header("Authorization") bearerToken: String,
        @Path("id") notificationId: Long
    ): Response<ApiEnvelopeDto<CustomerNotificationDto>>

    @POST("properties/{id}/report")
    suspend fun reportProperty(
        @Header("Authorization") bearerToken: String,
        @Path("id") propertyId: Long,
        @Body body: PropertyReportRequestDto
    ): Response<ApiEnvelopeDto<Unit>>
}

data class RegisterRequestDto(
    val fullName: String,
    val email: String,
    val phone: String,
    val password: String,
    val role: String,
    val city: String = "Bengaluru"
)

data class LoginRequestDto(val email: String, val password: String)
data class DevLoginRequestDto(
    val email: String,
    val password: String,
    val role: String,
    val fullName: String? = null
)
data class PropertyImageUploadDto(
    val id: Long,
    val imageUrl: String,
    val cover: Boolean = false,
    val sortOrder: Int = 0,
    val verificationStatus: String = "UNVERIFIED",
    val createdAt: String? = null
)
data class RefreshTokenRequestDto(val refreshToken: String)
data class ForgotPasswordRequestDto(val email: String)
data class ResetPasswordRequestDto(val email: String, val resetCode: String, val newPassword: String)
data class VerifyEmailOtpRequestDto(val otpCode: String)

data class PasswordResetInitDto(
    val message: String? = null,
    val expiresInSeconds: Long = 600
)

data class OtpDispatchDto(
    val channel: String = "EMAIL",
    val destinationMasked: String = "",
    val expiresInSeconds: Long = 600,
    val delivered: Boolean = false
)

data class PhoneVerificationStatusDto(
    val phoneVerified: Boolean = false,
    val smsProviderConfigured: Boolean = false,
    val message: String = ""
)

data class AuthUserDto(
    val id: Long,
    val fullName: String,
    val email: String,
    val phone: String,
    val role: String,
    val status: String,
    val city: String,
    val emailVerified: Boolean = false,
    val phoneVerified: Boolean = false
)

data class AuthResponseDto(
    val accessToken: String,
    val refreshToken: String,
    val tokenType: String = "Bearer",
    val audience: String = "CUSTOMER_APP",
    val user: AuthUserDto? = null,
    val smsProviderConfigured: Boolean = false,
    val phoneVerificationNote: String? = null
)

data class PropertySubmitDto(
    val title: String,
    val description: String,
    val purpose: String,
    val propertyType: String,
    val priceAmount: Long,
    val depositAmount: Long,
    val bhk: Int,
    val bathrooms: Int,
    val areaSqft: Int,
    val furnishing: String,
    val city: String,
    val state: String = "",
    val locality: String,
    val address: String,
    val latitude: Double,
    val longitude: Double,
    val amenities: List<String> = emptyList(),
    val clientSubmissionId: String? = null
)

data class PropertyReportRequestDto(
    val reasonCategory: String,
    val details: String
)

data class PropertySummaryDto(
    val id: Long,
    val ownerId: Long = 0L,
    val title: String,
    val description: String = "",
    val purpose: String = "RENT",
    val propertyType: String = "APARTMENT",
    val priceAmount: Long = 0L,
    val depositAmount: Long = 0L,
    val bhk: Int = 1,
    val bathrooms: Int = 1,
    val areaSqft: Int = 0,
    val furnishing: String = "UNFURNISHED",
    val city: String = "",
    val state: String = "",
    val locality: String = "",
    val address: String = "",
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val status: String,
    val verifiedBadge: Boolean = false,
    val locationVerified: Boolean = false,
    val rejectionReason: String? = null,
    val submittedAt: String? = null,
    val updatedAt: String? = null,
    val approvedAt: String? = null,
    val submissionCount: Int = 1,
    val version: Long = 0L,
    val clientSubmissionId: String? = null,
    val imageUrls: List<String>? = null
)

data class PagedPropertiesDto(
    val content: List<PropertySummaryDto>,
    val page: Int,
    val size: Int,
    val totalElements: Long,
    val totalPages: Int = 1
)

data class ApiEnvelopeDto<T>(
    val success: Boolean,
    val message: String,
    val data: T? = null,
    val timestamp: String? = null
)

data class HealthPayloadDto(
    val status: String,
    val service: String,
    val version: String? = null,
    val serverTime: String? = null
)

data class VerificationChallengeDto(
    val nonce: String,
    val expiresAt: String,
    val geofenceRadiusMeters: Double,
    val maxAccuracyMeters: Double,
    val maxPhotoBytes: Long,
    val notice: String
)

data class VerificationUploadResponseDto(
    val passed: Boolean,
    val submissionId: Long? = null,
    val status: String,
    val resultCode: String,
    val distanceMeters: Double? = null,
    val accuracyMeters: Float? = null,
    val geofenceRadiusMeters: Double = 50.0,
    val maxAccuracyMeters: Double = 20.0,
    val message: String
)

data class OwnerVerificationStatusDto(
    val propertyId: Long,
    val locationVerified: Boolean,
    val legacyPreV5Verified: Boolean = false,
    val latestSubmissionId: Long? = null,
    val status: String,
    val distanceMeters: Double? = null,
    val accuracyMeters: Float? = null,
    val geofenceRadiusMeters: Double = 50.0,
    val maxAccuracyMeters: Double = 20.0,
    val capturedAt: String? = null,
    val receivedAt: String? = null,
    val reviewedAt: String? = null,
    val rejectionReason: String? = null
)

data class CustomerNotificationDto(
    val id: Long,
    val title: String,
    val body: String,
    val type: String,
    val relatedPropertyId: Long? = null,
    val read: Boolean = false,
    val createdAt: String? = null
)
