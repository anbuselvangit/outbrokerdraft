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
import kotlinx.coroutines.flow.Flow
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

    // --- Authentication, Registration & Forgot/Reset Password (Customer App: Tenant, Buyer, Owner Only) ---
    suspend fun login(email: String, password: String): Result<UserEntity> {
        val user = userDao.getUserByEmail(email.trim())
            ?: return Result.failure(IllegalArgumentException("No account found for this email."))
        if (user.roleEnum == UserRole.ADMIN) {
            return Result.failure(
                SecurityException("Administrator accounts must sign in through the OUTBROKER Admin Web Dashboard.")
            )
        }
        if (!SecurityUtils.verifyPassword(password, user.passwordHash)) {
            return Result.failure(IllegalArgumentException("Invalid email or password."))
        }
        if (user.statusEnum == UserStatus.SUSPENDED) {
            return Result.failure(IllegalStateException("Your account has been suspended by an administrator."))
        }
        sessionManager.saveSession(user.id)
        return Result.success(user)
    }

    suspend fun quickDemoLogin(email: String): Result<UserEntity> {
        val user = userDao.getUserByEmail(email)
            ?: return Result.failure(IllegalArgumentException("Demo account not found."))
        if (user.roleEnum == UserRole.ADMIN) {
            return Result.failure(
                SecurityException("Administrator access is only available on the OUTBROKER Admin Web Dashboard.")
            )
        }
        if (user.statusEnum == UserStatus.SUSPENDED) {
            return Result.failure(IllegalStateException("This account is currently suspended."))
        }
        sessionManager.saveSession(user.id)
        return Result.success(user)
    }

    suspend fun registerUser(
        fullName: String,
        email: String,
        phone: String,
        password: String,
        role: UserRole,
        city: String
    ): Result<UserEntity> {
        if (fullName.isBlank()) return Result.failure(IllegalArgumentException("Full name is required."))
        if (!SecurityUtils.isValidEmail(email)) return Result.failure(IllegalArgumentException("Enter a valid email address."))
        if (!SecurityUtils.isValidPhone(phone)) return Result.failure(IllegalArgumentException("Enter a valid 10-digit phone number."))
        if (password.length < 6) return Result.failure(IllegalArgumentException("Password must be at least 6 characters."))
        if (role == UserRole.ADMIN) return Result.failure(SecurityException("Public registration cannot assign Admin role."))
        if (userDao.getUserByEmail(email.trim()) != null) {
            return Result.failure(IllegalArgumentException("An account with this email already exists."))
        }

        val entity = UserEntity(
            fullName = fullName.trim(),
            email = email.trim().lowercase(),
            phone = phone.trim(),
            passwordHash = SecurityUtils.hashPassword(password),
            role = role.name,
            city = city.ifBlank { "Bengaluru" },
            otpVerified = true
        )
        val id = userDao.insertUser(entity)
        interactionDao.insertNotification(
            NotificationEntity(
                userId = id,
                title = "Welcome to OUTBROKER",
                body = "Your ${role.label} account and phone OTP verification are complete.",
                type = NotificationType.SYSTEM.name
            )
        )
        sessionManager.saveSession(id)
        return Result.success(entity.copy(id = id))
    }

    suspend fun resetPassword(email: String, newPassword: String): Result<Unit> {
        if (!SecurityUtils.isValidEmail(email)) return Result.failure(IllegalArgumentException("Enter a valid email address."))
        if (newPassword.length < 6) return Result.failure(IllegalArgumentException("New password must be at least 6 characters."))
        val user = userDao.getUserByEmail(email.trim())
            ?: return Result.failure(IllegalArgumentException("No account found with this email."))
        userDao.updateUserPasswordHash(user.id, SecurityUtils.hashPassword(newPassword))
        return Result.success(Unit)
    }

    suspend fun logout() {
        sessionManager.clearSession()
    }

    // --- Owner Listing Management (Draft + Mandatory PENDING_APPROVAL + Location History) ---
    suspend fun submitNewProperty(
        actor: UserEntity,
        draft: PropertyEntity,
        imageRefs: List<String>,
        amenities: List<String>,
        saveAsDraft: Boolean = false
    ): Result<Long> {
        if (actor.roleEnum != UserRole.OWNER) {
            return Result.failure(SecurityException("Access Denied: Only Owners can submit properties."))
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
        return Result.success(propertyId)
    }

    suspend fun editProperty(
        actor: UserEntity,
        updated: PropertyEntity,
        imageRefs: List<String>,
        amenities: List<String>,
        submitFromDraft: Boolean = false
    ): Result<Boolean> {
        if (actor.roleEnum != UserRole.OWNER && actor.roleEnum != UserRole.ADMIN) {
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

    // --- CRITICAL MODULE 4: GPS Geofencing & Live Photo Verification ---
    suspend fun verifyAndSaveLivePropertyPhoto(
        actor: UserEntity,
        propertyId: Long,
        imageRef: String?,
        captureNonce: String?,
        permissionGranted: Boolean,
        gpsReading: DeviceGpsReading?
    ): GeofenceEvaluation {
        val property = propertyDao.getPropertyById(propertyId)
            ?: return GeofenceEvaluation(false, GpsVerificationResult.REJECTED_OUTSIDE_GEOFENCE, null, "Property not found.")

        if (actor.roleEnum != UserRole.ADMIN && property.ownerId != actor.id) {
            return GeofenceEvaluation(false, GpsVerificationResult.REJECTED_PERMISSION_DENIED, null, "Access Denied: Only the authorized Owner can upload verification photos.")
        }

        val maxAccuracy = adminDao.getSetting(DatabaseSeeder.KEY_GPS_ACCURACY_THRESHOLD_M)?.value?.toFloatOrNull()
            ?: GeofenceEngine.DEFAULT_MAX_ACCURACY_METERS
        val recentLogs = verificationDao.getRecentGpsLogsForUser(actor.id)
        val nonceUsed = !captureNonce.isNullOrBlank() && propertyDao.isCaptureNonceUsed(captureNonce)

        val evaluation = GeofenceEngine.evaluateLocation(
            registeredLat = property.latitude,
            registeredLng = property.longitude,
            geofenceRadiusMeters = property.geofenceRadiusMeters,
            maxAccuracyMeters = maxAccuracy,
            permissionGranted = permissionGranted,
            reading = gpsReading,
            previousLogs = recentLogs,
            captureNonceAlreadyUsed = nonceUsed
        )

        val now = System.currentTimeMillis()
        db.withTransaction {
            // ALWAYS record immutable GPS verification audit log (pass OR fail)
            verificationDao.insertGpsLog(
                GpsVerificationLogEntity(
                    propertyId = property.id,
                    userId = actor.id,
                    userName = actor.fullName,
                    registeredLat = property.latitude,
                    registeredLng = property.longitude,
                    capturedLat = gpsReading?.latitude,
                    capturedLng = gpsReading?.longitude,
                    distanceMeters = evaluation.distanceMeters,
                    geofenceRadiusMeters = property.geofenceRadiusMeters,
                    accuracyMeters = gpsReading?.accuracyMeters,
                    accuracyThresholdMeters = maxAccuracy,
                    isMockDetected = gpsReading?.isMock == true,
                    result = evaluation.result.name,
                    reason = evaluation.message,
                    createdAt = now
                )
            )

            // Only persist verified photo & set locationVerified=true if geofence + accuracy + anti-spoofing ALL pass
            if (evaluation.passed && !imageRef.isNullOrBlank() && gpsReading != null) {
                val existingCount = propertyDao.getImagesForProperty(property.id).size
                propertyDao.insertImage(
                    PropertyImageEntity(
                        propertyId = property.id,
                        uploaderId = actor.id,
                        imageRef = imageRef,
                        isCover = existingCount == 0,
                        sortOrder = existingCount,
                        capturedLat = gpsReading.latitude,
                        capturedLng = gpsReading.longitude,
                        gpsAccuracyMeters = gpsReading.accuracyMeters,
                        distanceMeters = evaluation.distanceMeters,
                        isMockLocation = false,
                        captureNonce = captureNonce,
                        verificationStatus = PhotoVerificationStatus.VERIFIED.name,
                        capturedAt = gpsReading.capturedAtMillis
                    )
                )
                val nextStatus = if (property.statusEnum == PropertyStatus.PENDING_LOCATION_VERIFICATION) {
                    PropertyStatus.PENDING_APPROVAL.name
                } else property.status
                propertyDao.updateProperty(
                    property.copy(
                        locationVerified = true,
                        status = nextStatus,
                        updatedAt = now
                    )
                )
                interactionDao.insertNotification(
                    NotificationEntity(
                        userId = actor.id,
                        title = "GPS Property Photo Verified",
                        body = "'${property.title}': ${evaluation.message}",
                        type = NotificationType.GPS_VERIFICATION.name,
                        relatedPropertyId = property.id,
                        createdAt = now
                    )
                )
            }
        }
        return evaluation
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
        if (admin.roleEnum != UserRole.ADMIN) {
            return Result.failure(SecurityException("403 Forbidden: Only Administrators can verify property documents."))
        }
        if (decision == DocumentVerificationStatus.REJECTED && note.isBlank()) {
            return Result.failure(IllegalArgumentException("A rejection reason is required when rejecting a document."))
        }
        val doc = verificationDao.getDocumentById(documentId)
            ?: return Result.failure(IllegalArgumentException("Document not found."))
        val finalNote = note.trim().ifBlank { "Document format, ownership name, and registry details verified." }

        db.withTransaction {
            verificationDao.updateDocumentVerification(documentId, decision.name, admin.fullName, finalNote)
            adminDao.insertActivityLog(
                AdminActivityLogEntity(
                    adminId = admin.id,
                    adminName = admin.fullName,
                    actionType = "VERIFY_DOCUMENT_${decision.name}",
                    targetType = "DOCUMENT",
                    targetId = documentId,
                    summary = "${decision.label} document '${doc.fileName}' for property #${doc.propertyId}: $finalNote"
                )
            )
            interactionDao.insertNotification(
                NotificationEntity(
                    userId = doc.uploaderId,
                    title = "Document ${decision.label}",
                    body = "'${doc.fileName}' (${doc.typeEnum.label}): $finalNote",
                    type = NotificationType.DOCUMENT_VERIFICATION.name,
                    relatedPropertyId = doc.propertyId
                )
            )
        }
        return Result.success(Unit)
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
        if (actor.roleEnum != UserRole.OWNER) {
            return Result.failure(SecurityException("Only Owners can reply to enquiries."))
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
        if (actor.roleEnum != UserRole.OWNER && actor.id != visitorId) {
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

    // --- ADMIN PANEL: Mandatory Property Approval, Verification, Moderation & Audit ---
    suspend fun adminDecideProperty(
        admin: UserEntity,
        propertyId: Long,
        decision: PropertyStatus,
        reasonOrNote: String
    ): Result<Unit> {
        if (admin.roleEnum != UserRole.ADMIN) {
            return Result.failure(SecurityException("403 Forbidden: Administrator privileges required."))
        }
        if ((decision == PropertyStatus.REJECTED || decision == PropertyStatus.CHANGES_REQUESTED || decision == PropertyStatus.SUSPENDED) && reasonOrNote.isBlank()) {
            return Result.failure(IllegalArgumentException("A clear reason is mandatory for Reject, Request Changes, or Suspend."))
        }
        val property = propertyDao.getPropertyById(propertyId)
            ?: return Result.failure(IllegalArgumentException("Property not found."))

        val now = System.currentTimeMillis()
        val effectiveNote = reasonOrNote.trim().ifBlank { "Verified GPS photos, coordinates, documents, and owner identity. Approved for publication." }

        val updatedProperty = property.copy(
            status = decision.name,
            verifiedBadge = decision == PropertyStatus.APPROVED,
            rejectionReason = if (decision == PropertyStatus.REJECTED || decision == PropertyStatus.CHANGES_REQUESTED || decision == PropertyStatus.SUSPENDED) effectiveNote else null,
            reviewedByAdminId = admin.id,
            reviewedByAdminName = admin.fullName,
            reviewedAt = now,
            updatedAt = now
        )

        val (notifTitle, notifType, actionType) = when (decision) {
            PropertyStatus.APPROVED -> Triple("Property Approved & Published", NotificationType.APPROVAL.name, "APPROVE_PROPERTY")
            PropertyStatus.REJECTED -> Triple("Property Listing Rejected", NotificationType.REJECTION.name, "REJECT_PROPERTY")
            PropertyStatus.CHANGES_REQUESTED -> Triple("Admin Requested Listing Changes", NotificationType.CHANGES_REQUESTED.name, "REQUEST_CHANGES")
            PropertyStatus.SUSPENDED -> Triple("Property Listing Suspended", NotificationType.REJECTION.name, "SUSPEND_PROPERTY")
            else -> Triple("Property Status Updated", NotificationType.SYSTEM.name, "UPDATE_PROPERTY_STATUS")
        }

        db.withTransaction {
            propertyDao.updateProperty(updatedProperty)
            adminDao.insertApprovalHistory(
                ApprovalHistoryEntity(
                    propertyId = property.id,
                    adminId = admin.id,
                    adminName = admin.fullName,
                    previousStatus = property.status,
                    newStatus = decision.name,
                    decisionNote = effectiveNote,
                    createdAt = now
                )
            )
            adminDao.insertActivityLog(
                AdminActivityLogEntity(
                    adminId = admin.id,
                    adminName = admin.fullName,
                    actionType = actionType,
                    targetType = "PROPERTY",
                    targetId = property.id,
                    summary = "${decision.label}: '${property.title}' — $effectiveNote",
                    createdAt = now
                )
            )
            interactionDao.insertNotification(
                NotificationEntity(
                    userId = property.ownerId,
                    title = notifTitle,
                    body = "'${property.title}': $effectiveNote",
                    type = notifType,
                    relatedPropertyId = property.id,
                    createdAt = now
                )
            )
        }
        return Result.success(Unit)
    }

    suspend fun adminToggleUserStatus(admin: UserEntity, targetUserId: Long, reason: String): Result<Unit> {
        if (admin.roleEnum != UserRole.ADMIN) {
            return Result.failure(SecurityException("403 Forbidden: Administrator privileges required."))
        }
        if (admin.id == targetUserId) {
            return Result.failure(IllegalArgumentException("Administrators cannot suspend their own account."))
        }
        val target = userDao.getUserById(targetUserId)
            ?: return Result.failure(IllegalArgumentException("User not found."))
        val nextStatus = if (target.statusEnum == UserStatus.ACTIVE) UserStatus.SUSPENDED else UserStatus.ACTIVE
        val summaryReason = reason.trim().ifBlank { "Account ${nextStatus.label.lowercase()} by administrator." }

        db.withTransaction {
            userDao.updateUserStatus(targetUserId, nextStatus.name)
            adminDao.insertActivityLog(
                AdminActivityLogEntity(
                    adminId = admin.id,
                    adminName = admin.fullName,
                    actionType = if (nextStatus == UserStatus.SUSPENDED) "SUSPEND_USER" else "ACTIVATE_USER",
                    targetType = "USER",
                    targetId = targetUserId,
                    summary = "${nextStatus.label} user ${target.fullName} (${target.role}) — $summaryReason"
                )
            )
        }
        return Result.success(Unit)
    }

    suspend fun adminResolveReport(
        admin: UserEntity,
        reportId: Long,
        propertyId: Long,
        resolutionStatus: ReportStatus,
        suspendListing: Boolean,
        note: String
    ): Result<Unit> {
        if (admin.roleEnum != UserRole.ADMIN) {
            return Result.failure(SecurityException("403 Forbidden: Administrator privileges required."))
        }
        val cleanNote = note.trim().ifBlank { "Reviewed by administrator." }
        db.withTransaction {
            adminDao.resolveReport(reportId, resolutionStatus.name, admin.id, cleanNote)
            if (suspendListing) {
                val prop = propertyDao.getPropertyById(propertyId)
                if (prop != null) {
                    propertyDao.updateProperty(
                        prop.copy(
                            status = PropertyStatus.SUSPENDED.name,
                            verifiedBadge = false,
                            rejectionReason = "Suspended due to report: $cleanNote",
                            updatedAt = System.currentTimeMillis()
                        )
                    )
                    interactionDao.insertNotification(
                        NotificationEntity(
                            userId = prop.ownerId,
                            title = "Listing Suspended Pending Review",
                            body = "'${prop.title}' was suspended following a user report: $cleanNote",
                            type = NotificationType.REPORT.name,
                            relatedPropertyId = prop.id
                        )
                    )
                }
            }
            adminDao.insertActivityLog(
                AdminActivityLogEntity(
                    adminId = admin.id,
                    adminName = admin.fullName,
                    actionType = "RESOLVE_REPORT",
                    targetType = "REPORT",
                    targetId = reportId,
                    summary = "Marked report #$reportId as ${resolutionStatus.label}" +
                        if (suspendListing) " and suspended listing #$propertyId." else "."
                )
            )
        }
        return Result.success(Unit)
    }

    suspend fun adminUpdateSetting(admin: UserEntity, key: String, value: String): Result<Unit> {
        if (admin.roleEnum != UserRole.ADMIN) {
            return Result.failure(SecurityException("403 Forbidden: Administrator privileges required."))
        }
        db.withTransaction {
            adminDao.upsertSetting(SystemSettingEntity(key, value))
            adminDao.insertActivityLog(
                AdminActivityLogEntity(
                    adminId = admin.id,
                    adminName = admin.fullName,
                    actionType = "UPDATE_SETTING",
                    targetType = "SETTING",
                    targetId = 0,
                    summary = "Updated system setting '$key' = '$value'"
                )
            )
        }
        return Result.success(Unit)
    }

    suspend fun markNotificationRead(id: Long) = interactionDao.markNotificationRead(id)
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
