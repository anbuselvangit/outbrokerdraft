package com.example.data.remote

import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query

/**
 * Production Retrofit REST Contract mirroring the OUTBROKER Java Spring Boot + PostgreSQL/PostGIS backend.
 * Designed so the Android client can switch seamlessly from local Room persistence to a Railway-deployed Spring Boot API.
 */
interface OutbrokerSpringApi {
    @GET("health")
    suspend fun checkHealth(): Response<ApiEnvelopeDto<HealthPayloadDto>>

    @POST("auth/register")
    suspend fun register(@Body request: RegisterRequestDto): Response<AuthResponseDto>

    @POST("auth/login")
    suspend fun login(@Body request: LoginRequestDto): Response<AuthResponseDto>

    @POST("auth/verify-otp")
    suspend fun verifyOtp(@Body request: OtpVerifyRequestDto): Response<AuthResponseDto>

    @POST("auth/reset-password")
    suspend fun resetPassword(@Body request: ResetPasswordDto): Response<ApiEnvelopeDto<Unit>>

    @GET("search/properties")
    suspend fun searchApprovedProperties(
        @Query("purpose") purpose: String,
        @Query("city") city: String? = null,
        @Query("locality") locality: String? = null,
        @Query("bhk") bhk: Int? = null,
        @Query("minPrice") minPrice: Long? = null,
        @Query("maxPrice") maxPrice: Long? = null,
        @Query("lat") latitude: Double? = null,
        @Query("lng") longitude: Double? = null,
        @Query("radiusKm") radiusKm: Double? = null,
        @Query("page") page: Int = 0,
        @Query("size") size: Int = 20
    ): Response<PagedPropertiesDto>

    @POST("properties")
    suspend fun submitProperty(
        @Header("Authorization") bearerToken: String,
        @Body request: PropertySubmitDto
    ): Response<PropertySummaryDto>

    @PUT("properties/{id}")
    suspend fun editProperty(
        @Header("Authorization") bearerToken: String,
        @Path("id") propertyId: Long,
        @Body request: PropertySubmitDto
    ): Response<PropertySummaryDto>

    @DELETE("properties/{id}")
    suspend fun deleteProperty(
        @Header("Authorization") bearerToken: String,
        @Path("id") propertyId: Long
    ): Response<Unit>

    @GET("admin/properties/pending")
    suspend fun getPendingApprovalQueue(
        @Header("Authorization") bearerToken: String
    ): Response<List<PropertySummaryDto>>

    @PATCH("admin/properties/{id}/approve")
    suspend fun approveProperty(
        @Header("Authorization") bearerToken: String,
        @Path("id") propertyId: Long,
        @Body body: AdminDecisionDto
    ): Response<PropertySummaryDto>

    @PATCH("admin/properties/{id}/reject")
    suspend fun rejectProperty(
        @Header("Authorization") bearerToken: String,
        @Path("id") propertyId: Long,
        @Body body: AdminDecisionDto
    ): Response<PropertySummaryDto>

    @PATCH("admin/properties/{id}/request-changes")
    suspend fun requestPropertyChanges(
        @Header("Authorization") bearerToken: String,
        @Path("id") propertyId: Long,
        @Body body: AdminDecisionDto
    ): Response<PropertySummaryDto>

    @POST("properties/{id}/verify-photo-gps")
    suspend fun verifyPhotoGps(
        @Header("Authorization") bearerToken: String,
        @Path("id") propertyId: Long,
        @Body body: VerifyPhotoGpsDto
    ): Response<ApiEnvelopeDto<GpsValidationResponseDto>>

    @PATCH("admin/documents/{documentId}/verify")
    suspend fun adminVerifyDocument(
        @Header("Authorization") bearerToken: String,
        @Path("documentId") documentId: Long,
        @Body body: AdminDecisionDto
    ): Response<ApiEnvelopeDto<Unit>>
}

data class RegisterRequestDto(
    val fullName: String,
    val email: String,
    val phone: String,
    val password: String,
    val role: String
)

data class LoginRequestDto(val email: String, val password: String)
data class OtpVerifyRequestDto(val email: String, val otpCode: String)
data class AuthResponseDto(val accessToken: String, val refreshToken: String, val userId: Long, val role: String)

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
    val locality: String,
    val address: String,
    val latitude: Double,
    val longitude: Double,
    val amenities: List<String>
)

data class PropertySummaryDto(
    val id: Long,
    val title: String,
    val status: String,
    val rejectionReason: String?
)

data class PagedPropertiesDto(
    val content: List<PropertySummaryDto>,
    val totalElements: Long,
    val page: Int,
    val size: Int
)

data class AdminDecisionDto(val note: String)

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

data class ResetPasswordDto(val email: String, val newPassword: String)

data class VerifyPhotoGpsDto(
    val registeredLat: Double,
    val registeredLng: Double,
    val geofenceRadiusMeters: Double,
    val maxAccuracyMeters: Double,
    val capturedLat: Double?,
    val capturedLng: Double?,
    val accuracyMeters: Double?,
    val isMockLocation: Boolean,
    val captureNonce: String
)

data class GpsValidationResponseDto(
    val passed: Boolean,
    val resultCode: String,
    val distanceMeters: Double?,
    val message: String
)
