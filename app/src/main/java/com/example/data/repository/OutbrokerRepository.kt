package com.example.data.repository

import androidx.room.withTransaction
import com.example.data.local.DatabaseSeeder
import com.example.data.local.OutbrokerDatabase
import com.example.data.local.SessionManager
import com.example.data.model.AdminActivityLogEntity
import com.example.data.model.ApprovalHistoryEntity
import com.example.data.model.BlueprintProgressEntity
import com.example.data.model.DocumentType
import com.example.data.model.DocumentVerificationStatus
import com.example.data.model.EnquiryEntity
import com.example.data.model.EnquiryStatus
import com.example.data.model.FavouriteEntity
import com.example.data.model.GpsVerificationLogEntity
import com.example.data.model.GpsVerificationResult
import com.example.data.model.ListingPurpose
import com.example.data.model.NotificationEntity
import com.example.data.model.NotificationType
import com.example.data.model.PhotoVerificationStatus
import com.example.data.model.PropertyAmenityEntity
import com.example.data.model.PropertyDocumentEntity
import com.example.data.model.PropertyEntity
import com.example.data.model.PropertyImageEntity
import com.example.data.model.PropertyLocationHistoryEntity
import com.example.data.model.PropertyReportEntity
import com.example.data.model.PropertyStatus
import com.example.data.model.ReportStatus
import com.example.data.model.SystemSettingEntity
import com.example.data.model.UserEntity
import com.example.data.model.UserRole
import com.example.data.model.UserStatus
import com.example.data.model.VisitScheduleEntity
import com.example.data.model.VisitStatus
import com.example.data.remote.CustomerNotificationDto
import com.example.data.remote.NetworkModule
import com.example.data.remote.OwnerVerificationStatusDto
import com.example.data.remote.VerificationChallengeDto
import com.example.data.remote.VerificationUploadResponseDto
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.io.IOException
import java.util.UUID
import kotlin.math.abs

class OutbrokerRepository(
    private val db: OutbrokerDatabase,
    private val sessionManager: SessionManager
) {
    private val userDao = db.userDao()
    private val propertyDao = db.propertyDao()
    private val verificationDao = db.verificationDao()
    private val interactionDao = db.interactionDao()
    private val adminDao = db.adminDao()
    private val blueprintDao = db.blueprintDao()

    val activeUserIdFlow: Flow<Long?> = sessionManager.activeUserIdFlow
    val backendBaseUrlFlow: Flow<String> = sessionManager.backendBaseUrlFlow
    val hasBackendTokenFlow: Flow<Boolean> = sessionManager.accessTokenFlow.map { !it.isNullOrBlank() }
    val allUsersFlow: Flow<List<UserEntity>> = userDao.observeAllUsers()
    val allApprovedPropertiesFlow: Flow<List<PropertyEntity>> = propertyDao.observeAllApprovedProperties()
    val allPropertiesAdminFlow: Flow<List<PropertyEntity>> = propertyDao.observeAllPropertiesForAdmin()
    val allImagesFlow: Flow<List<PropertyImageEntity>> = propertyDao.observeAllImages()
    val allAmenitiesFlow: Flow<List<PropertyAmenityEntity>> = propertyDao.observeAllAmenities()
    val allGpsLogsFlow: Flow<List<GpsVerificationLogEntity>> = verificationDao.observeAllGpsLogs()
    val allLocationHistoryFlow: Flow<List<PropertyLocationHistoryEntity>> = verificationDao.observeAllLocationHistory()
    val allDocumentsFlow: Flow<List<PropertyDocumentEntity>> = verificationDao.observeAllDocuments()
    val allEnquiriesFlow: Flow<List<EnquiryEntity>> = interactionDao.observeAllEnquiries()
    val allVisitsFlow: Flow<List<VisitScheduleEntity>> = interactionDao.observeAllVisits()
    val allApprovalHistoryFlow: Flow<List<ApprovalHistoryEntity>> = adminDao.observeAllApprovalHistory()
    val allReportsFlow: Flow<List<PropertyReportEntity>> = adminDao.observeAllReports()
    val activityLogsFlow: Flow<List<AdminActivityLogEntity>> = adminDao.observeActivityLogs()
    val settingsFlow: Flow<List<SystemSettingEntity>> = adminDao.observeSettings()
    val blueprintProgressFlow: Flow<List<BlueprintProgressEntity>> = blueprintDao.observeProgress()

    suspend fun initializeDatabase() {
        DatabaseSeeder.seedIfEmpty(db)
    }

    fun observeUser(userId: Long): Flow<UserEntity?> = userDao.observeUserById(userId)
    fun observeApprovedByPurpose(purpose: ListingPurpose): Flow<List<PropertyEntity>> =
        propertyDao.observeApprovedPropertiesByPurpose(purpose.name)

    fun observeOwnerProperties(ownerId: Long): Flow<List<PropertyEntity>> =
        propertyDao.observeOwnerProperties(ownerId)

    fun observeFavouriteIds(userId: Long): Flow<List<Long>> =
        interactionDao.observeFavouritePropertyIds(userId)

    fun observeNotifications(userId: Long): Flow<List<NotificationEntity>> =
        interactionDao.observeUserNotifications(userId)

    // --- Authentication, Password Reset & Email/Phone OTP (Strictly Backend-Authoritative) ---
    data class AuthSessionResult(
        val user: UserEntity,
        val smsProviderConfigured: Boolean,
        val phoneVerificationNote: String?
    )

    suspend fun logout() {
        val refreshToken = sessionManager.getRefreshToken()
        if (!refreshToken.isNullOrBlank()) {
            runCatching {
                val api = NetworkModule.createApi(sessionManager.getBackendBaseUrl())
                api.logout(com.example.data.remote.RefreshTokenRequestDto(refreshToken))
            }
        }
        sessionManager.clearSession()
    }

    suspend fun saveBackendBaseUrl(baseUrl: String) {
        sessionManager.saveBackendBaseUrl(baseUrl)
    }

    suspend fun getBackendBaseUrl(): String = sessionManager.getBackendBaseUrl()

    /**
     * Authenticates strictly against the Spring Boot backend (/api/v1/auth/login), stores encrypted
     * CUSTOMER_APP JWT tokens in DataStore via Google Tink AEAD, and caches the profile in Room.
     * Local/offline password login and demo quick-login have been removed.
     */
    suspend fun loginWithBackend(email: String, password: String): Result<AuthSessionResult> {
        val cleanEmail = email.trim()
        if (!SecurityUtils.isValidEmail(cleanEmail)) {
            return Result.failure(IllegalArgumentException("Enter a valid email address."))
        }
        if (password.isBlank()) {
            return Result.failure(IllegalArgumentException("Password is required."))
        }

        val baseUrl = sessionManager.getBackendBaseUrl()
        return try {
            val api = NetworkModule.createApi(baseUrl)
            val response = api.login(com.example.data.remote.LoginRequestDto(cleanEmail, password))
            val envelope = response.body()
            if (response.isSuccessful && envelope != null && envelope.success && envelope.data?.user != null) {
                val auth = envelope.data
                val remoteUser = auth.user
                val parsedRole = runCatching { UserRole.valueOf(remoteUser.role.uppercase()) }.getOrNull()
                if (parsedRole == null || parsedRole == UserRole.ADMIN) {
                    sessionManager.clearBackendTokens()
                    return Result.failure(
                        SecurityException("Administrator accounts must sign in through the OUTBROKER Admin Web Dashboard.")
                    )
                }
                sessionManager.saveBackendTokens(auth.accessToken, auth.refreshToken)
                val localUser = upsertLocalUserFromRemote(remoteUser)
                sessionManager.saveSession(localUser.id)
                Result.success(
                    AuthSessionResult(
                        user = localUser,
                        smsProviderConfigured = auth.smsProviderConfigured,
                        phoneVerificationNote = auth.phoneVerificationNote
                    )
                )
            } else {
                Result.failure(buildBackendAuthError(response, "Invalid email or password."))
            }
        } catch (_: IOException) {
            Result.failure(
                IOException("Cannot reach the OUTBROKER server at $baseUrl. Check your connection and backend URL.")
            )
        }
    }

    /**
     * Registers a customer account strictly through the Spring Boot backend (/api/v1/auth/register).
     * Enforces >=8 characters with at least one letter and one digit. Never fakes phone or email verification.
     */
    suspend fun registerUserWithBackend(
        fullName: String,
        email: String,
        phone: String,
        password: String,
        role: UserRole,
        city: String
    ): Result<AuthSessionResult> {
        if (fullName.trim().length < 2) {
            return Result.failure(IllegalArgumentException("Full name must be at least 2 characters."))
        }
        if (!SecurityUtils.isValidEmail(email)) {
            return Result.failure(IllegalArgumentException("Enter a valid email address."))
        }
        if (!SecurityUtils.isValidPhone(phone)) {
            return Result.failure(IllegalArgumentException("Enter a valid 10-digit mobile number."))
        }
        if (!SecurityUtils.isValidCustomerPassword(password)) {
            return Result.failure(
                IllegalArgumentException("Password must be at least 8 characters and include at least one letter and one digit.")
            )
        }
        if (role == UserRole.ADMIN) {
            return Result.failure(SecurityException("Public registration cannot assign Admin role."))
        }

        val baseUrl = sessionManager.getBackendBaseUrl()
        return try {
            val api = NetworkModule.createApi(baseUrl)
            val response = api.register(
                com.example.data.remote.RegisterRequestDto(
                    fullName = fullName.trim(),
                    email = email.trim().lowercase(),
                    phone = phone.trim(),
                    password = password,
                    role = role.name,
                    city = city.ifBlank { "Bengaluru" }
                )
            )
            val envelope = response.body()
            if (response.isSuccessful && envelope != null && envelope.success && envelope.data?.user != null) {
                val auth = envelope.data
                sessionManager.saveBackendTokens(auth.accessToken, auth.refreshToken)
                val localUser = upsertLocalUserFromRemote(auth.user)
                sessionManager.saveSession(localUser.id)
                Result.success(
                    AuthSessionResult(
                        user = localUser,
                        smsProviderConfigured = auth.smsProviderConfigured,
                        phoneVerificationNote = auth.phoneVerificationNote
                    )
                )
            } else {
                Result.failure(buildBackendAuthError(response, "Registration rejected (HTTP ${response.code()})."))
            }
        } catch (_: IOException) {
            Result.failure(
                IOException("Cannot reach the OUTBROKER server at $baseUrl. Registration requires a live backend connection.")
            )
        }
    }

    suspend fun requestPasswordReset(email: String): Result<String> {
        val cleanEmail = email.trim().lowercase()
        if (!SecurityUtils.isValidEmail(cleanEmail)) {
            return Result.failure(IllegalArgumentException("Enter a valid email address."))
        }
        val baseUrl = sessionManager.getBackendBaseUrl()
        return try {
            val api = NetworkModule.createApi(baseUrl)
            val response = api.forgotPassword(com.example.data.remote.ForgotPasswordRequestDto(cleanEmail))
            val envelope = response.body()
            if (response.isSuccessful && envelope != null && envelope.success) {
                val msg = envelope.data?.message?.takeIf { it.isNotBlank() } ?: envelope.message
                Result.success(msg)
            } else {
                Result.failure(buildBackendAuthError(response, "Unable to request password reset code."))
            }
        } catch (_: IOException) {
            Result.failure(IOException("Cannot reach the OUTBROKER server at $baseUrl."))
        }
    }

    suspend fun confirmPasswordReset(email: String, code: String, newPassword: String): Result<String> {
        val cleanEmail = email.trim().lowercase()
        val cleanCode = code.trim()
        if (!SecurityUtils.isValidEmail(cleanEmail)) {
            return Result.failure(IllegalArgumentException("Enter a valid email address."))
        }
        if (cleanCode.length != 6 || !cleanCode.all { it.isDigit() }) {
            return Result.failure(IllegalArgumentException("Enter the 6-digit numeric reset code."))
        }
        if (!SecurityUtils.isValidCustomerPassword(newPassword)) {
            return Result.failure(
                IllegalArgumentException("New password must be at least 8 characters and include at least one letter and one digit.")
            )
        }

        val baseUrl = sessionManager.getBackendBaseUrl()
        return try {
            val api = NetworkModule.createApi(baseUrl)
            val response = api.resetPassword(
                com.example.data.remote.ResetPasswordRequestDto(
                    email = cleanEmail,
                    resetCode = cleanCode,
                    newPassword = newPassword
                )
            )
            val envelope = response.body()
            if (response.isSuccessful && envelope != null && envelope.success) {
                Result.success(envelope.message.ifBlank { "Password reset successful. Please sign in." })
            } else {
                Result.failure(buildBackendAuthError(response, "Invalid or expired reset code."))
            }
        } catch (_: IOException) {
            Result.failure(IOException("Cannot reach the OUTBROKER server at $baseUrl."))
        }
    }

    suspend fun sendEmailOtp(): Result<com.example.data.remote.OtpDispatchDto> {
        val token = sessionManager.getAccessToken()
            ?: return Result.failure(IllegalStateException("Please sign in to request an email verification OTP."))
        val baseUrl = sessionManager.getBackendBaseUrl()
        return try {
            val api = NetworkModule.createApi(baseUrl)
            val response = api.sendEmailOtp("Bearer $token")
            val envelope = response.body()
            if (response.isSuccessful && envelope != null && envelope.success && envelope.data != null) {
                Result.success(envelope.data)
            } else {
                Result.failure(buildBackendAuthError(response, "Could not send email verification code."))
            }
        } catch (_: IOException) {
            Result.failure(IOException("Cannot reach the OUTBROKER server at $baseUrl."))
        }
    }

    suspend fun verifyEmailOtp(code: String): Result<UserEntity> {
        val cleanCode = code.trim()
        if (cleanCode.length != 6 || !cleanCode.all { it.isDigit() }) {
            return Result.failure(IllegalArgumentException("Enter the 6-digit numeric OTP sent to your email."))
        }
        val token = sessionManager.getAccessToken()
            ?: return Result.failure(IllegalStateException("Please sign in to verify your email address."))
        val baseUrl = sessionManager.getBackendBaseUrl()
        return try {
            val api = NetworkModule.createApi(baseUrl)
            val response = api.verifyEmailOtp(
                "Bearer $token",
                com.example.data.remote.VerifyEmailOtpRequestDto(otpCode = cleanCode)
            )
            val envelope = response.body()
            if (response.isSuccessful && envelope != null && envelope.success && envelope.data != null) {
                val updatedUser = upsertLocalUserFromRemote(envelope.data)
                sessionManager.saveSession(updatedUser.id)
                Result.success(updatedUser)
            } else {
                Result.failure(buildBackendAuthError(response, "Invalid or expired email OTP code."))
            }
        } catch (_: IOException) {
            Result.failure(IOException("Cannot reach the OUTBROKER server at $baseUrl."))
        }
    }

    suspend fun requestPhoneOtpStatus(): Result<com.example.data.remote.PhoneVerificationStatusDto> {
        val token = sessionManager.getAccessToken()
            ?: return Result.failure(IllegalStateException("Please sign in to check phone verification status."))
        val baseUrl = sessionManager.getBackendBaseUrl()
        return try {
            val api = NetworkModule.createApi(baseUrl)
            val response = api.sendPhoneOtp("Bearer $token")
            val envelope = response.body()
            if (response.isSuccessful && envelope != null && envelope.success && envelope.data != null) {
                Result.success(envelope.data)
            } else {
                Result.failure(buildBackendAuthError(response, "Phone OTP status check failed."))
            }
        } catch (_: IOException) {
            Result.failure(IOException("Cannot reach the OUTBROKER server at $baseUrl."))
        }
    }

    private fun <T> buildBackendAuthError(
        response: retrofit2.Response<com.example.data.remote.ApiEnvelopeDto<T>>,
        fallbackMessage: String
    ): Exception {
        val code = response.code()
        val parsed = response.body()?.message?.takeIf { it.isNotBlank() }
            ?: NetworkModule.parseErrorMessage(runCatching { response.errorBody()?.string() }.getOrNull())
        if (code == 429) {
            val retryAfter = response.headers()["Retry-After"]
            val suffix = if (!retryAfter.isNullOrBlank()) " Retry after ${retryAfter}s." else ""
            return IllegalStateException((parsed ?: "Too many authentication attempts.") + suffix)
        }
        val msg = parsed ?: fallbackMessage
        return when (code) {
            401, 403 -> SecurityException(msg)
            else -> IllegalArgumentException(msg)
        }
    }

    private suspend fun upsertLocalUserFromRemote(
        remote: com.example.data.remote.AuthUserDto
    ): UserEntity {
        val existing = userDao.getUserByEmail(remote.email.trim())
        val roleName = runCatching { UserRole.valueOf(remote.role.uppercase()).name }.getOrDefault(UserRole.TENANT.name)
        val statusName = runCatching { UserStatus.valueOf(remote.status.uppercase()).name }.getOrDefault(UserStatus.ACTIVE.name)
        return if (existing != null) {
            val updated = existing.copy(
                fullName = remote.fullName,
                phone = remote.phone,
                passwordHash = "",
                role = roleName,
                status = statusName,
                city = remote.city.ifBlank { existing.city },
                emailVerified = remote.emailVerified,
                phoneVerified = remote.phoneVerified,
                otpVerified = remote.emailVerified
            )
            userDao.updateUser(updated)
            updated
        } else {
            val created = UserEntity(
                fullName = remote.fullName,
                email = remote.email.trim().lowercase(),
                phone = remote.phone,
                passwordHash = "",
                role = roleName,
                status = statusName,
                city = remote.city.ifBlank { "Bengaluru" },
                emailVerified = remote.emailVerified,
                phoneVerified = remote.phoneVerified,
                otpVerified = remote.emailVerified
            )
            val id = userDao.insertUser(created)
            created.copy(id = id)
        }
    }

    // --- Owner / Seller / Broker Listing Management (Draft + Mandatory PENDING_APPROVAL + Idempotent Sync) ---
    suspend fun submitNewProperty(
        actor: UserEntity,
        draft: PropertyEntity,
        imageRefs: List<String>,
        amenities: List<String>,
        saveAsDraft: Boolean = false
    ): Result<Long> {
        if (!actor.roleEnum.canSubmitListings) {
            return Result.failure(SecurityException("Access Denied: Only Owners, Sellers, or Brokers can submit properties."))
        }
        if (actor.statusEnum == UserStatus.SUSPENDED) {
            return Result.failure(SecurityException("Suspended accounts cannot submit listings."))
        }
        if (draft.title.isBlank() || draft.locality.isBlank() || draft.priceAmount <= 0 || draft.areaSqft <= 0) {
            return Result.failure(IllegalArgumentException("Please complete title, locality, price, and area."))
        }

        val now = System.currentTimeMillis()
        val defaultRadius = adminDao.getSetting(DatabaseSeeder.KEY_GEOFENCE_RADIUS_M)?.value?.toDoubleOrNull()
            ?: GeofenceEngine.DEFAULT_GEOFENCE_RADIUS_METERS
        val resolvedRadius = if (draft.geofenceRadiusMeters in 15.0..500.0) draft.geofenceRadiusMeters else defaultRadius

        // HARD RULE: Never immediately APPROVED — either DRAFT or PENDING_APPROVAL
        val targetStatus = if (saveAsDraft) PropertyStatus.DRAFT else PropertyStatus.PENDING_APPROVAL
        val submissionKey = draft.clientSubmissionId?.takeIf { it.isNotBlank() } ?: UUID.randomUUID().toString()
        val enforcedProperty = draft.copy(
            id = 0,
            ownerId = actor.id,
            geofenceRadiusMeters = resolvedRadius,
            locationVerified = false,
            status = targetStatus.name,
            verifiedBadge = false,
            rejectionReason = null,
            reviewedByAdminId = null,
            reviewedByAdminName = null,
            reviewedAt = null,
            clientSubmissionId = submissionKey,
            remotePropertyId = null,
            createdAt = now,
            updatedAt = now
        )

        val propertyId = db.withTransaction {
            val newId = propertyDao.insertProperty(enforcedProperty)
            val resolvedImages = imageRefs.ifEmpty { listOf("drawable:apartment") }
            propertyDao.insertImages(
                resolvedImages.mapIndexed { index, ref ->
                    PropertyImageEntity(
                        propertyId = newId,
                        uploaderId = actor.id,
                        imageRef = ref,
                        isCover = index == 0,
                        sortOrder = index,
                        verificationStatus = PhotoVerificationStatus.UNVERIFIED.name
                    )
                }
            )
            propertyDao.insertAmenities(
                amenities.distinct().map { PropertyAmenityEntity(propertyId = newId, amenityName = it) }
            )
            verificationDao.insertLocationHistory(
                PropertyLocationHistoryEntity(
                    propertyId = newId,
                    changedByUserId = actor.id,
                    changedByName = actor.fullName,
                    previousLat = null,
                    previousLng = null,
                    newLat = enforcedProperty.latitude,
                    newLng = enforcedProperty.longitude,
                    geofenceRadiusMeters = resolvedRadius,
                    note = "Original registered property coordinates & ${resolvedRadius.toInt()}m geofence.",
                    createdAt = now
                )
            )
            adminDao.insertApprovalHistory(
                ApprovalHistoryEntity(
                    propertyId = newId,
                    adminId = null,
                    adminName = "System Workflow",
                    previousStatus = "NEW",
                    newStatus = targetStatus.name,
                    decisionNote = if (saveAsDraft) {
                        "Saved as Draft by ${actor.fullName}."
                    } else {
                        "Submitted by ${actor.fullName}. Queued for mandatory GPS & Admin approval."
                    },
                    createdAt = now
                )
            )
            if (!saveAsDraft) {
                interactionDao.insertNotification(
                    NotificationEntity(
                        userId = actor.id,
                        title = "Property Submitted for Approval",
                        body = "'${enforcedProperty.title}' is PENDING_APPROVAL. Complete GPS live photo verification to speed up Admin review.",
                        type = NotificationType.SYSTEM.name,
                        relatedPropertyId = newId,
                        createdAt = now
                    )
                )
                userDao.getActiveAdmins().forEach { admin ->
                    interactionDao.insertNotification(
                        NotificationEntity(
                            userId = admin.id,
                            title = "New Property Awaiting Review",
                            body = "${actor.fullName} submitted '${enforcedProperty.title}' (${enforcedProperty.locality}).",
                            type = NotificationType.SYSTEM.name,
                            relatedPropertyId = newId,
                            createdAt = now
                        )
                    )
                }
            }
            newId
        }
        if (!saveAsDraft) {
            val accessToken = sessionManager.getAccessToken()
            if (!accessToken.isNullOrBlank()) {
                trySyncSingleSubmission(propertyId, amenities, accessToken)
            }
        }
        return Result.success(propertyId)
    }

    suspend fun editProperty(
        actor: UserEntity,
        updated: PropertyEntity,
        imageRefs: List<String>,
        amenities: List<String>,
        submitFromDraft: Boolean = false
    ): Result<Boolean> {
        if (!actor.roleEnum.canSubmitListings && actor.roleEnum != UserRole.ADMIN) {
            return Result.failure(SecurityException("Access Denied: Unauthorized property modification."))
        }
        val existing = propertyDao.getPropertyById(updated.id)
            ?: return Result.failure(IllegalArgumentException("Property not found."))
        if (actor.roleEnum != UserRole.ADMIN && existing.ownerId != actor.id) {
            return Result.failure(SecurityException("Access Denied: You do not own this property."))
        }

        val now = System.currentTimeMillis()
        val reapprovalSetting = adminDao.getSetting(DatabaseSeeder.KEY_REAPPROVAL_ON_EDIT)?.value != "false"
        val locationChanged = abs(existing.latitude - updated.latitude) > 0.0001 ||
            abs(existing.longitude - updated.longitude) > 0.0001 ||
            abs(existing.geofenceRadiusMeters - updated.geofenceRadiusMeters) > 0.5
        val criticalChanged = SecurityUtils.requiresReapprovalOnEdit(existing, updated) || locationChanged
        val wasRejectedOrChanges = existing.statusEnum == PropertyStatus.REJECTED ||
            existing.statusEnum == PropertyStatus.CHANGES_REQUESTED
        val mustReapprove = submitFromDraft || wasRejectedOrChanges ||
            (existing.statusEnum == PropertyStatus.APPROVED && reapprovalSetting && criticalChanged)

        val nextStatus = when {
            wasRejectedOrChanges -> PropertyStatus.RESUBMITTED
            mustReapprove -> PropertyStatus.PENDING_APPROVAL
            else -> existing.statusEnum
        }

        val savedEntity = updated.copy(
            ownerId = existing.ownerId,
            status = nextStatus.name,
            verifiedBadge = if (nextStatus == PropertyStatus.APPROVED) existing.verifiedBadge else false,
            locationVerified = if (locationChanged) false else existing.locationVerified,
            rejectionReason = if (mustReapprove) null else existing.rejectionReason,
            createdAt = existing.createdAt,
            updatedAt = now
        )

        db.withTransaction {
            propertyDao.updateProperty(savedEntity)
            val existingImages = propertyDao.getImagesForProperty(existing.id).associateBy { it.imageRef }
            propertyDao.deleteImagesForProperty(existing.id)
            val resolvedImages = imageRefs.ifEmpty { listOf("drawable:apartment") }
            propertyDao.insertImages(
                resolvedImages.mapIndexed { idx, ref ->
                    existingImages[ref]?.copy(id = 0, isCover = idx == 0, sortOrder = idx)
                        ?: PropertyImageEntity(
                            propertyId = existing.id,
                            uploaderId = actor.id,
                            imageRef = ref,
                            isCover = idx == 0,
                            sortOrder = idx,
                            verificationStatus = PhotoVerificationStatus.UNVERIFIED.name
                        )
                }
            )
            propertyDao.deleteAmenitiesForProperty(existing.id)
            propertyDao.insertAmenities(
                amenities.distinct().map { PropertyAmenityEntity(propertyId = existing.id, amenityName = it) }
            )
            if (locationChanged) {
                verificationDao.insertLocationHistory(
                    PropertyLocationHistoryEntity(
                        propertyId = existing.id,
                        changedByUserId = actor.id,
                        changedByName = actor.fullName,
                        previousLat = existing.latitude,
                        previousLng = existing.longitude,
                        newLat = savedEntity.latitude,
                        newLng = savedEntity.longitude,
                        geofenceRadiusMeters = savedEntity.geofenceRadiusMeters,
                        note = "Authorized location/geofence update — GPS re-verification required.",
                        createdAt = now
                    )
                )
            }
            if (mustReapprove) {
                adminDao.insertApprovalHistory(
                    ApprovalHistoryEntity(
                        propertyId = existing.id,
                        adminId = null,
                        adminName = "System Re-Approval Trigger",
                        previousStatus = existing.status,
                        newStatus = nextStatus.name,
                        decisionNote = if (wasRejectedOrChanges) {
                            "Owner corrected and resubmitted property for Admin verification."
                        } else {
                            "Critical property details or coordinates modified. Automatically queued for Admin re-approval."
                        },
                        createdAt = now
                    )
                )
            }
        }
        return Result.success(mustReapprove)
    }

    // --- CRITICAL MODULE 4: Server-Authoritative Live Photo & GPS Verification ---
    // Local-only Room verification has been removed. Room acts strictly as a cache of server-returned state.

    suspend fun requestVerificationChallenge(
        actor: UserEntity,
        localPropertyId: Long
    ): Result<VerificationChallengeDto> {
        val property = propertyDao.getPropertyById(localPropertyId)
            ?: return Result.failure(IllegalArgumentException("Property not found."))
        if (property.ownerId != actor.id) {
            return Result.failure(SecurityException("Only the property owner can request a verification challenge."))
        }
        val accessToken = sessionManager.getAccessToken()
            ?: return Result.failure(IllegalStateException("Sign in to the OUTBROKER backend before capturing a verification photo."))

        val remoteId = resolveOrSyncRemotePropertyId(property, accessToken)
            ?: return Result.failure(IllegalStateException("Unable to sync property to the OUTBROKER backend. Check your connection and retry."))

        return runCatching {
            val api = NetworkModule.createApi(sessionManager.getBackendBaseUrl())
            val resp = api.requestVerificationChallenge("Bearer $accessToken", remoteId)
            val body = resp.body()
            if (resp.code() == 429) {
                val retryAfter = resp.headers()["Retry-After"]
                throw IllegalStateException(
                    "Too many verification challenge requests. Please wait ${retryAfter ?: "a few"} seconds before trying again."
                )
            }
            if (!resp.isSuccessful || body == null || !body.success || body.data == null) {
                throw IllegalStateException(body?.message ?: "Failed to obtain verification challenge (HTTP ${resp.code()}).")
            }
            body.data
        }
    }

    suspend fun submitLivePhotoVerificationToServer(
        actor: UserEntity,
        localPropertyId: Long,
        photoFile: File,
        gpsReading: DeviceGpsReading,
        nonce: String
    ): Result<VerificationUploadResponseDto> {
        val property = propertyDao.getPropertyById(localPropertyId)
            ?: return Result.failure(IllegalArgumentException("Property not found."))
        if (property.ownerId != actor.id) {
            return Result.failure(SecurityException("Only the property owner can submit live photo verification."))
        }
        if (!photoFile.exists() || photoFile.length() <= 0L) {
            return Result.failure(IllegalArgumentException("Captured photo file is missing or empty."))
        }
        val accessToken = sessionManager.getAccessToken()
            ?: return Result.failure(IllegalStateException("Sign in to the OUTBROKER backend to upload verification photos."))
        val remoteId = resolveOrSyncRemotePropertyId(property, accessToken)
            ?: return Result.failure(IllegalStateException("Property must be synced to the server before verification."))

        return runCatching {
            val api = NetworkModule.createApi(sessionManager.getBackendBaseUrl())
            val textPlain = "text/plain".toMediaType()
            val jpegMediaType = "image/jpeg".toMediaType()

            val photoPart = MultipartBody.Part.createFormData(
                "photo",
                photoFile.name,
                photoFile.asRequestBody(jpegMediaType)
            )

            val resp = api.verifyPhotoGpsMultipart(
                bearerToken = "Bearer $accessToken",
                propertyId = remoteId,
                photo = photoPart,
                latitude = gpsReading.latitude.toString().toRequestBody(textPlain),
                longitude = gpsReading.longitude.toString().toRequestBody(textPlain),
                accuracy = gpsReading.accuracyMeters.toString().toRequestBody(textPlain),
                capturedAt = gpsReading.capturedAtMillis.toString().toRequestBody(textPlain),
                isMock = gpsReading.isMock.toString().toRequestBody(textPlain),
                nonce = nonce.toRequestBody(textPlain)
            )

            if (resp.isSuccessful) {
                val envelope = resp.body()
                val data = envelope?.data
                    ?: throw IllegalStateException(
                        envelope?.message ?: "Server returned empty verification response (HTTP ${resp.code()})."
                    )
                // Cache server-returned verification attempt in Room (NEVER sets locationVerified=true client-side!)
                cacheServerVerificationAttempt(property, actor, gpsReading, data)
                return@runCatching data
            }

            val rawErrorBody = runCatching { resp.errorBody()?.string() }.getOrNull()
            val errorEnvelope = NetworkModule.parseVerificationUploadErrorEnvelope(rawErrorBody)
            val httpCode = resp.code()

            if (httpCode == 400 || httpCode == 413 || httpCode == 415) {
                val parsedData = errorEnvelope?.data ?: VerificationUploadResponseDto(
                    passed = false,
                    submissionId = null,
                    status = "AUTO_REJECTED",
                    resultCode = when (httpCode) {
                        413 -> "REJECTED_PHOTO_TOO_LARGE"
                        415 -> "REJECTED_INVALID_IMAGE"
                        else -> "REJECTED_BAD_REQUEST"
                    },
                    distanceMeters = null,
                    accuracyMeters = gpsReading.accuracyMeters,
                    message = errorEnvelope?.message ?: when (httpCode) {
                        413 -> "Verification photo exceeds the maximum allowed upload size."
                        415 -> "Unsupported image format. Only live JPEG camera captures are accepted."
                        else -> "Server rejected live photo verification (HTTP 400)."
                    }
                )
                val safeFailureData = parsedData.copy(passed = false)
                cacheServerVerificationAttempt(property, actor, gpsReading, safeFailureData)
                return@runCatching safeFailureData
            }

            throw IllegalStateException(
                errorEnvelope?.message ?: when (httpCode) {
                    401 -> "Session expired or invalid. Please sign in again."
                    403 -> "Only the property owner is authorized to submit verification for this listing."
                    429 -> "Too many verification attempts. Please wait before trying again."
                    else -> "Server rejected live photo verification (HTTP $httpCode)."
                }
            )
        }
    }

    suspend fun fetchServerVerificationStatus(
        actor: UserEntity,
        localPropertyId: Long
    ): Result<OwnerVerificationStatusDto> {
        val property = propertyDao.getPropertyById(localPropertyId)
            ?: return Result.failure(IllegalArgumentException("Property not found."))
        if (property.ownerId != actor.id) {
            return Result.failure(SecurityException("Only the property owner can inspect verification status."))
        }
        val accessToken = sessionManager.getAccessToken()
            ?: return Result.failure(IllegalStateException("Not signed in to backend."))
        val remoteId = property.remotePropertyId
            ?: return Result.failure(IllegalStateException("Property not yet synced to backend."))

        return runCatching {
            val api = NetworkModule.createApi(sessionManager.getBackendBaseUrl())
            val resp = api.getVerificationStatus("Bearer $accessToken", remoteId)
            val body = resp.body()
            if (!resp.isSuccessful || body == null || !body.success || body.data == null) {
                throw IllegalStateException(body?.message ?: "Unable to fetch verification status (HTTP ${resp.code()}).")
            }
            val serverStatus = body.data
            // Room caches ONLY the authoritative server state
            propertyDao.updateProperty(
                property.copy(
                    locationVerified = serverStatus.locationVerified,
                    updatedAt = System.currentTimeMillis()
                )
            )
            serverStatus
        }
    }

    suspend fun syncCustomerNotificationsFromServer(userId: Long): Result<List<CustomerNotificationDto>> {
        val accessToken = sessionManager.getAccessToken()
            ?: return Result.failure(IllegalStateException("Not signed in to backend."))
        return runCatching {
            val api = NetworkModule.createApi(sessionManager.getBackendBaseUrl())
            val resp = api.getNotifications("Bearer $accessToken")
            val body = resp.body()
            if (!resp.isSuccessful || body == null || !body.success || body.data == null) {
                throw IllegalStateException(body?.message ?: "Failed to load notifications (HTTP ${resp.code()}).")
            }
            val remoteItems = body.data
            for (item in remoteItems) {
                interactionDao.insertNotification(
                    NotificationEntity(
                        id = item.id,
                        userId = userId,
                        title = item.title,
                        body = item.body,
                        type = item.type,
                        relatedPropertyId = item.relatedPropertyId,
                        isRead = item.read,
                        createdAt = System.currentTimeMillis()
                    )
                )
            }
            remoteItems
        }
    }

    private suspend fun resolveOrSyncRemotePropertyId(property: PropertyEntity, accessToken: String): Long? {
        property.remotePropertyId?.let { return it }
        val amenities = propertyDao.getAmenitiesForProperty(property.id).map { it.amenityName }
        trySyncSingleSubmission(property.id, amenities, accessToken)
        return propertyDao.getPropertyById(property.id)?.remotePropertyId
    }

    private suspend fun cacheServerVerificationAttempt(
        property: PropertyEntity,
        actor: UserEntity,
        gpsReading: DeviceGpsReading,
        serverResult: VerificationUploadResponseDto
    ) {
        val now = System.currentTimeMillis()
        db.withTransaction {
            verificationDao.insertGpsLog(
                GpsVerificationLogEntity(
                    propertyId = property.id,
                    userId = actor.id,
                    userName = actor.fullName,
                    registeredLat = property.latitude,
                    registeredLng = property.longitude,
                    capturedLat = gpsReading.latitude,
                    capturedLng = gpsReading.longitude,
                    distanceMeters = serverResult.distanceMeters,
                    geofenceRadiusMeters = serverResult.geofenceRadiusMeters,
                    accuracyMeters = serverResult.accuracyMeters ?: gpsReading.accuracyMeters,
                    accuracyThresholdMeters = serverResult.maxAccuracyMeters.toFloat(),
                    isMockDetected = gpsReading.isMock,
                    result = serverResult.resultCode,
                    reason = serverResult.message,
                    createdAt = now
                )
            )
            // Keep locationVerified strictly false until server confirms Admin APPROVED status
            if (!serverResult.status.equals("APPROVED", ignoreCase = true)) {
                propertyDao.updateProperty(
                    property.copy(
                        locationVerified = false,
                        updatedAt = now
                    )
                )
            }
        }
    }

    // --- MODULE 6: Private Property Document Verification ---
    suspend fun uploadPropertyDocument(
        actor: UserEntity,
        propertyId: Long,
        docType: DocumentType,
        fileName: String,
        mimeType: String,
        fileSizeBytes: Long,
        documentUri: String
    ): Result<Long> {
        val property = propertyDao.getPropertyById(propertyId)
            ?: return Result.failure(IllegalArgumentException("Property not found."))
        if (actor.roleEnum != UserRole.ADMIN && property.ownerId != actor.id) {
            return Result.failure(SecurityException("Access Denied: Only the Owner can upload verification documents."))
        }
        val allowedMimes = setOf("application/pdf", "image/jpeg", "image/png", "image/webp")
        if (!allowedMimes.contains(mimeType.lowercase())) {
            return Result.failure(IllegalArgumentException("Invalid format ($mimeType). Only PDF, JPG, PNG, or WebP allowed."))
        }
        val maxBytes = 5L * 1024L * 1024L
        if (fileSizeBytes <= 0L || fileSizeBytes > maxBytes) {
            return Result.failure(IllegalArgumentException("Document size must be between 1 byte and 5 MB."))
        }
        val id = verificationDao.insertDocument(
            PropertyDocumentEntity(
                propertyId = propertyId,
                uploaderId = actor.id,
                documentType = docType.name,
                fileName = fileName.trim().ifBlank { "property_document.pdf" },
                mimeType = mimeType,
                fileSizeBytes = fileSizeBytes,
                documentUri = documentUri,
                verificationStatus = DocumentVerificationStatus.PENDING.name
            )
        )
        return Result.success(id)
    }

    suspend fun getPrivateDocumentsAuthorized(actor: UserEntity, propertyId: Long): Result<List<PropertyDocumentEntity>> {
        val property = propertyDao.getPropertyById(propertyId)
            ?: return Result.failure(IllegalArgumentException("Property not found."))
        if (actor.roleEnum != UserRole.ADMIN && property.ownerId != actor.id) {
            return Result.failure(SecurityException("403 Forbidden: Private legal documents are restricted to the Owner and Admin."))
        }
        return Result.success(verificationDao.getDocumentsForProperty(propertyId))
    }

    suspend fun adminVerifyDocument(
        admin: UserEntity,
        documentId: Long,
        decision: DocumentVerificationStatus,
        note: String
    ): Result<Unit> {
        return Result.failure(
            SecurityException(
                "403 Forbidden: Document verification is strictly enforced on the Spring Boot backend via the OUTBROKER Admin Web Dashboard."
            )
        )
    }

    suspend fun ownerDeactivateOrDeleteProperty(actor: UserEntity, propertyId: Long, deletePermanently: Boolean): Result<Unit> {
        val existing = propertyDao.getPropertyById(propertyId)
            ?: return Result.failure(IllegalArgumentException("Property not found."))
        if (actor.roleEnum != UserRole.ADMIN && existing.ownerId != actor.id) {
            return Result.failure(SecurityException("Access Denied: Unauthorized property action."))
        }
        if (deletePermanently) {
            propertyDao.deletePropertyById(propertyId)
        } else {
            propertyDao.updateProperty(
                existing.copy(
                    status = PropertyStatus.DEACTIVATED.name,
                    verifiedBadge = false,
                    updatedAt = System.currentTimeMillis()
                )
            )
        }
        return Result.success(Unit)
    }

    // --- Tenant & Buyer Interactions ---
    suspend fun toggleFavourite(actor: UserEntity, propertyId: Long): Result<Boolean> {
        if (actor.roleEnum != UserRole.TENANT && actor.roleEnum != UserRole.BUYER) {
            return Result.failure(SecurityException("Only Tenants and Buyers can save favourites."))
        }
        val exists = interactionDao.isFavourited(actor.id, propertyId)
        if (exists) {
            interactionDao.deleteFavourite(actor.id, propertyId)
            return Result.success(false)
        } else {
            interactionDao.insertFavourite(FavouriteEntity(actor.id, propertyId))
            return Result.success(true)
        }
    }

    suspend fun sendEnquiry(actor: UserEntity, propertyId: Long, message: String): Result<Unit> {
        if (actor.roleEnum != UserRole.TENANT && actor.roleEnum != UserRole.BUYER) {
            return Result.failure(SecurityException("Only Tenants and Buyers can send property enquiries."))
        }
        if (message.isBlank()) return Result.failure(IllegalArgumentException("Please enter an enquiry message."))
        val prop = propertyDao.getPropertyById(propertyId)
            ?: return Result.failure(IllegalArgumentException("Property not found."))
        if (prop.statusEnum != PropertyStatus.APPROVED) {
            return Result.failure(IllegalStateException("Cannot enquire on an unapproved listing."))
        }

        val now = System.currentTimeMillis()
        db.withTransaction {
            interactionDao.insertEnquiry(
                EnquiryEntity(
                    propertyId = prop.id,
                    senderId = actor.id,
                    ownerId = prop.ownerId,
                    message = message.trim(),
                    createdAt = now
                )
            )
            interactionDao.insertNotification(
                NotificationEntity(
                    userId = prop.ownerId,
                    title = "New ${actor.roleEnum.label} Enquiry",
                    body = "${actor.fullName} enquired about '${prop.title}': ${message.trim().take(80)}",
                    type = NotificationType.ENQUIRY.name,
                    relatedPropertyId = prop.id,
                    createdAt = now
                )
            )
        }
        return Result.success(Unit)
    }

    suspend fun replyToEnquiry(actor: UserEntity, enquiryId: Long, senderId: Long, propertyId: Long, reply: String): Result<Unit> {
        if (!actor.roleEnum.canSubmitListings) {
            return Result.failure(SecurityException("Only Owners, Sellers, or Brokers can reply to enquiries."))
        }
        if (reply.isBlank()) return Result.failure(IllegalArgumentException("Reply cannot be empty."))
        db.withTransaction {
            interactionDao.replyToEnquiry(enquiryId, reply.trim(), EnquiryStatus.REPLIED.name)
            interactionDao.insertNotification(
                NotificationEntity(
                    userId = senderId,
                    title = "Owner Replied to Your Enquiry",
                    body = "${actor.fullName}: ${reply.trim().take(90)}",
                    type = NotificationType.ENQUIRY.name,
                    relatedPropertyId = propertyId
                )
            )
        }
        return Result.success(Unit)
    }

    suspend fun scheduleVisit(
        actor: UserEntity,
        propertyId: Long,
        visitDate: String,
        timeSlot: String,
        notes: String
    ): Result<Unit> {
        if (actor.roleEnum != UserRole.TENANT && actor.roleEnum != UserRole.BUYER) {
            return Result.failure(SecurityException("Only Tenants and Buyers can schedule visits."))
        }
        val prop = propertyDao.getPropertyById(propertyId)
            ?: return Result.failure(IllegalArgumentException("Property not found."))
        if (prop.statusEnum != PropertyStatus.APPROVED) {
            return Result.failure(IllegalStateException("Visits can only be booked on approved properties."))
        }
        db.withTransaction {
            interactionDao.insertVisit(
                VisitScheduleEntity(
                    propertyId = prop.id,
                    visitorId = actor.id,
                    ownerId = prop.ownerId,
                    visitDate = visitDate,
                    timeSlot = timeSlot,
                    notes = notes.trim()
                )
            )
            interactionDao.insertNotification(
                NotificationEntity(
                    userId = prop.ownerId,
                    title = "New Visit Request",
                    body = "${actor.fullName} requested a visit for '${prop.title}' on $visitDate ($timeSlot).",
                    type = NotificationType.VISIT.name,
                    relatedPropertyId = prop.id
                )
            )
        }
        return Result.success(Unit)
    }

    suspend fun updateVisitStatus(
        actor: UserEntity,
        visitId: Long,
        visitorId: Long,
        propertyId: Long,
        newStatus: VisitStatus
    ): Result<Unit> {
        if (!actor.roleEnum.canSubmitListings && actor.id != visitorId) {
            return Result.failure(SecurityException("Unauthorized visit status update."))
        }
        db.withTransaction {
            interactionDao.updateVisitStatus(visitId, newStatus.name)
            interactionDao.insertNotification(
                NotificationEntity(
                    userId = visitorId,
                    title = "Property Visit ${newStatus.label}",
                    body = "Your scheduled property visit status is now ${newStatus.label}.",
                    type = NotificationType.VISIT.name,
                    relatedPropertyId = propertyId
                )
            )
        }
        return Result.success(Unit)
    }

    suspend fun reportProperty(actor: UserEntity, propertyId: Long, category: String, details: String): Result<Unit> {
        if (details.isBlank()) return Result.failure(IllegalArgumentException("Please describe the issue."))
        interactionDao.insertNotification(
            NotificationEntity(
                userId = actor.id,
                title = "Report Received",
                body = "Thank you for flagging this listing ($category). Our Admin team will review it shortly.",
                type = NotificationType.REPORT.name,
                relatedPropertyId = propertyId
            )
        )
        adminDao.insertReport(
            PropertyReportEntity(
                propertyId = propertyId,
                reporterId = actor.id,
                reasonCategory = category,
                details = details.trim()
            )
        )
        return Result.success(Unit)
    }

    // --- C2 SERVER-AUTHORITY GUARD: Admin approval & moderation are disabled in the customer Android app ---
    private fun adminClientBlocked(): Result<Unit> = Result.failure(
        SecurityException(
            "403 Forbidden: Property approval and moderation are strictly enforced on the Spring Boot backend via the OUTBROKER Admin Web Dashboard."
        )
    )

    suspend fun adminDecideProperty(
        admin: UserEntity,
        propertyId: Long,
        decision: PropertyStatus,
        reasonOrNote: String
    ): Result<Unit> = adminClientBlocked()

    suspend fun adminToggleUserStatus(
        admin: UserEntity,
        targetUserId: Long,
        reason: String
    ): Result<Unit> = adminClientBlocked()

    suspend fun adminResolveReport(
        admin: UserEntity,
        reportId: Long,
        propertyId: Long,
        resolutionStatus: ReportStatus,
        suspendListing: Boolean,
        note: String
    ): Result<Unit> = adminClientBlocked()

    suspend fun adminUpdateSetting(
        admin: UserEntity,
        key: String,
        value: String
    ): Result<Unit> = adminClientBlocked()

    /**
     * Submits a property to the Spring Boot backend where PostgreSQL atomically assigns
     * status = PENDING_APPROVAL and a server-side UTC submitted_at timestamp.
     */
    suspend fun syncSubmitPropertyToBackend(
        bearerToken: String,
        request: com.example.data.remote.PropertySubmitDto,
        baseUrl: String = com.example.BuildConfig.OUTBROKER_API_BASE_URL
    ): Result<com.example.data.remote.PropertySummaryDto> {
        return runCatching {
            val api = com.example.data.remote.NetworkModule.createApi(baseUrl)
            val response = api.submitProperty("Bearer $bearerToken", request)
            val body = response.body()
            if (!response.isSuccessful || body == null || !body.success || body.data == null) {
                throw IllegalStateException(body?.message ?: "Backend property submission failed (HTTP ${response.code()}).")
            }
            body.data
        }
    }

    /**
     * Fetches strictly server-approved listings from PostgreSQL via GET /api/v1/search/properties.
     */
    suspend fun fetchApprovedPropertiesFromBackend(
        purpose: String? = null,
        city: String? = null,
        baseUrl: String? = null
    ): Result<List<com.example.data.remote.PropertySummaryDto>> {
        val resolvedUrl = baseUrl ?: sessionManager.getBackendBaseUrl()
        return runCatching {
            val api = com.example.data.remote.NetworkModule.createApi(resolvedUrl)
            val response = api.searchApprovedProperties(purpose = purpose, city = city)
            val body = response.body()
            if (!response.isSuccessful || body == null || !body.success || body.data == null) {
                throw IllegalStateException(body?.message ?: "Unable to fetch approved listings (HTTP ${response.code()}).")
            }
            body.data.content.filter { it.status.equals("APPROVED", ignoreCase = true) }
        }
    }

    /**
     * End-to-end live sync between Android Room cache and the Spring Boot backend:
     * 1. Retries unsynced owner submissions using their persistent UUID clientSubmissionId (zero duplicates).
     * 2. Reconciles owner's authoritative server statuses (GET /api/v1/properties/mine).
     * 3. Pulls strictly server-APPROVED public listings (GET /api/v1/search/properties) into Room cache.
     */
    suspend fun syncWithBackend(actor: UserEntity?): Result<String> {
        val baseUrl = sessionManager.getBackendBaseUrl()
        val accessToken = sessionManager.getAccessToken()
        var pushedCount = 0
        var syncedOwnerCount = 0
        var syncedMarketplaceCount = 0

        return runCatching {
            val api = com.example.data.remote.NetworkModule.createApi(baseUrl)

            if (actor != null && actor.roleEnum.canSubmitListings && !accessToken.isNullOrBlank()) {
                val unsynced = propertyDao.getUnsyncedSubmissionsForOwner(actor.id)
                for (prop in unsynced) {
                    if (trySyncSingleSubmission(prop.id, emptyList(), accessToken)) {
                        pushedCount++
                    }
                }
                val mineResp = api.getMyProperties("Bearer $accessToken")
                val mineBody = mineResp.body()
                if (mineResp.isSuccessful && mineBody != null && mineBody.success && mineBody.data != null) {
                    for (remote in mineBody.data) {
                        upsertCachedPropertyFromRemote(remote, fallbackOwnerId = actor.id)
                        syncedOwnerCount++
                    }
                }
            }

            val approvedResp = api.searchApprovedProperties(size = 50)
            val approvedBody = approvedResp.body()
            if (!approvedResp.isSuccessful || approvedBody == null || !approvedBody.success || approvedBody.data == null) {
                throw IllegalStateException(
                    approvedBody?.message ?: "Backend sync failed (HTTP ${approvedResp.code()})."
                )
            }
            val fallbackOwnerId = actor?.id ?: userDao.getUserByEmail("owner@outbroker.in")?.id ?: 1L
            approvedBody.data.content
                .filter { it.status.equals("APPROVED", ignoreCase = true) }
                .forEach { remote ->
                    upsertCachedPropertyFromRemote(remote, fallbackOwnerId = fallbackOwnerId)
                    syncedMarketplaceCount++
                }

            buildString {
                append("Synced with backend: ")
                append("$syncedMarketplaceCount approved marketplace listings")
                if (pushedCount > 0) append(", $pushedCount offline submissions uploaded")
                if (syncedOwnerCount > 0) append(", $syncedOwnerCount owner listings refreshed")
            }
        }
    }

    private suspend fun trySyncSingleSubmission(
        localPropertyId: Long,
        amenities: List<String>,
        accessToken: String
    ): Boolean {
        val local = propertyDao.getPropertyById(localPropertyId) ?: return false
        if (local.remotePropertyId != null || local.statusEnum == PropertyStatus.DRAFT) return false
        val submissionKey = local.clientSubmissionId?.takeIf { it.isNotBlank() } ?: UUID.randomUUID().toString()
        val req = com.example.data.remote.PropertySubmitDto(
            title = local.title,
            description = local.description,
            purpose = local.purpose,
            propertyType = local.propertyType,
            priceAmount = local.priceAmount,
            depositAmount = local.depositAmount,
            bhk = local.bhk,
            bathrooms = local.bathrooms,
            areaSqft = local.areaSqft,
            furnishing = local.furnishing,
            city = local.city,
            locality = local.locality,
            address = local.address,
            latitude = local.latitude,
            longitude = local.longitude,
            amenities = amenities,
            clientSubmissionId = submissionKey
        )
        val result = syncSubmitPropertyToBackend(accessToken, req, sessionManager.getBackendBaseUrl())
        val remote = result.getOrNull() ?: return false
        val serverStatus = runCatching { PropertyStatus.valueOf(remote.status.uppercase()).name }
            .getOrDefault(PropertyStatus.PENDING_APPROVAL.name)
        propertyDao.updateProperty(
            local.copy(
                clientSubmissionId = submissionKey,
                remotePropertyId = remote.id,
                status = serverStatus,
                verifiedBadge = remote.verifiedBadge,
                rejectionReason = remote.rejectionReason,
                updatedAt = System.currentTimeMillis()
            )
        )
        return true
    }

    private suspend fun upsertCachedPropertyFromRemote(
        remote: com.example.data.remote.PropertySummaryDto,
        fallbackOwnerId: Long
    ) {
        val existingByRemote = propertyDao.getPropertyByRemoteId(remote.id)
        val existingBySubmission = remote.clientSubmissionId?.let { propertyDao.getPropertyByClientSubmissionId(it) }
        val existing = existingByRemote ?: existingBySubmission

        val normalizedStatus = runCatching { PropertyStatus.valueOf(remote.status.uppercase()).name }
            .getOrDefault(PropertyStatus.PENDING_APPROVAL.name)
        val now = System.currentTimeMillis()

        if (existing != null) {
            propertyDao.updateProperty(
                existing.copy(
                    title = remote.title,
                    description = remote.description.ifBlank { existing.description },
                    purpose = remote.purpose.uppercase(),
                    propertyType = remote.propertyType.uppercase(),
                    priceAmount = remote.priceAmount,
                    depositAmount = remote.depositAmount,
                    bhk = remote.bhk,
                    bathrooms = remote.bathrooms,
                    areaSqft = remote.areaSqft,
                    furnishing = remote.furnishing.uppercase(),
                    city = remote.city,
                    locality = remote.locality,
                    address = remote.address,
                    latitude = remote.latitude,
                    longitude = remote.longitude,
                    status = normalizedStatus,
                    verifiedBadge = remote.verifiedBadge,
                    locationVerified = remote.locationVerified,
                    rejectionReason = remote.rejectionReason,
                    remotePropertyId = remote.id,
                    clientSubmissionId = remote.clientSubmissionId ?: existing.clientSubmissionId,
                    updatedAt = now
                )
            )
        } else {
            val insertedId = propertyDao.insertProperty(
                PropertyEntity(
                    ownerId = fallbackOwnerId,
                    title = remote.title,
                    description = remote.description.ifBlank { "Admin-verified OUTBROKER property listing." },
                    purpose = remote.purpose.uppercase(),
                    propertyType = remote.propertyType.uppercase(),
                    priceAmount = remote.priceAmount,
                    depositAmount = remote.depositAmount,
                    bhk = remote.bhk,
                    bathrooms = remote.bathrooms,
                    areaSqft = remote.areaSqft,
                    furnishing = remote.furnishing.uppercase(),
                    availabilityDate = "Immediate",
                    city = remote.city,
                    locality = remote.locality,
                    address = remote.address,
                    latitude = remote.latitude,
                    longitude = remote.longitude,
                    locationVerified = remote.locationVerified,
                    status = normalizedStatus,
                    verifiedBadge = remote.verifiedBadge,
                    rejectionReason = remote.rejectionReason,
                    clientSubmissionId = remote.clientSubmissionId,
                    remotePropertyId = remote.id,
                    createdAt = now,
                    updatedAt = now
                )
            )
            propertyDao.insertImages(
                listOf(
                    PropertyImageEntity(
                        propertyId = insertedId,
                        uploaderId = fallbackOwnerId,
                        imageRef = if (remote.propertyType.equals("VILLA", true)) "drawable:villa" else "drawable:apartment",
                        isCover = true,
                        sortOrder = 0,
                        verificationStatus = if (remote.locationVerified) {
                            PhotoVerificationStatus.VERIFIED.name
                        } else {
                            PhotoVerificationStatus.UNVERIFIED.name
                        }
                    )
                )
            )
        }
    }

    suspend fun markNotificationRead(id: Long) {
        interactionDao.markNotificationRead(id)
        val accessToken = sessionManager.getAccessToken() ?: return
        runCatching {
            NetworkModule.createApi(sessionManager.getBackendBaseUrl())
                .markNotificationRead("Bearer $accessToken", id)
        }
    }
    suspend fun markAllNotificationsRead(userId: Long) = interactionDao.markAllNotificationsRead(userId)

    suspend fun saveBlueprintProgress(phaseId: Int, completedIndices: Set<Int>) {
        blueprintDao.upsertProgress(
            BlueprintProgressEntity(
                phaseId = phaseId,
                completedTasksCsv = completedIndices.sorted().joinToString(",")
            )
        )
    }
}
