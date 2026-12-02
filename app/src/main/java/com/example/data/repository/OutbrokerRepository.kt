package com.example.data.repository

import androidx.room.withTransaction
import com.example.data.local.DatabaseSeeder
import com.example.data.local.OutbrokerDatabase
import com.example.data.local.SessionManager
import com.example.data.model.AdminActivityLogEntity
import com.example.data.model.ApprovalHistoryEntity
import com.example.data.model.BlueprintProgressEntity
import com.example.data.model.EnquiryEntity
import com.example.data.model.EnquiryStatus
import com.example.data.model.FavouriteEntity
import com.example.data.model.ListingPurpose
import com.example.data.model.NotificationEntity
import com.example.data.model.NotificationType
import com.example.data.model.PropertyAmenityEntity
import com.example.data.model.PropertyEntity
import com.example.data.model.PropertyImageEntity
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

class OutbrokerRepository(
    private val db: OutbrokerDatabase,
    private val sessionManager: SessionManager
) {
    private val userDao = db.userDao()
    private val propertyDao = db.propertyDao()
    private val interactionDao = db.interactionDao()
    private val adminDao = db.adminDao()
    private val blueprintDao = db.blueprintDao()

    val activeUserIdFlow: Flow<Long?> = sessionManager.activeUserIdFlow
    val allUsersFlow: Flow<List<UserEntity>> = userDao.observeAllUsers()
    val allApprovedPropertiesFlow: Flow<List<PropertyEntity>> = propertyDao.observeAllApprovedProperties()
    val allPropertiesAdminFlow: Flow<List<PropertyEntity>> = propertyDao.observeAllPropertiesForAdmin()
    val allImagesFlow: Flow<List<PropertyImageEntity>> = propertyDao.observeAllImages()
    val allAmenitiesFlow: Flow<List<PropertyAmenityEntity>> = propertyDao.observeAllAmenities()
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

    // --- Authentication & Registration ---
    suspend fun login(email: String, password: String): Result<UserEntity> {
        val user = userDao.getUserByEmail(email.trim())
            ?: return Result.failure(IllegalArgumentException("No account found for this email."))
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
        val saved = entity.copy(id = id)
        sessionManager.saveSession(id)
        return Result.success(saved)
    }

    suspend fun logout() {
        sessionManager.clearSession()
    }

    // --- Owner Listing Management (Mandatory PENDING_APPROVAL Enforcement) ---
    suspend fun submitNewProperty(
        actor: UserEntity,
        draft: PropertyEntity,
        imageRefs: List<String>,
        amenities: List<String>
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
        // HARD RULE: Every new submission unconditionally receives PENDING_APPROVAL and verifiedBadge = false
        val enforcedProperty = draft.copy(
            id = 0,
            ownerId = actor.id,
            status = PropertyStatus.PENDING_APPROVAL.name,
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
                    PropertyImageEntity(propertyId = newId, imageRef = ref, isCover = index == 0, sortOrder = index)
                }
            )
            propertyDao.insertAmenities(
                amenities.distinct().map { PropertyAmenityEntity(propertyId = newId, amenityName = it) }
            )
            adminDao.insertApprovalHistory(
                ApprovalHistoryEntity(
                    propertyId = newId,
                    adminId = null,
                    adminName = "System Workflow",
                    previousStatus = "DRAFT",
                    newStatus = PropertyStatus.PENDING_APPROVAL.name,
                    decisionNote = "Listing submitted by ${actor.fullName}. Pending mandatory Admin verification.",
                    createdAt = now
                )
            )
            interactionDao.insertNotification(
                NotificationEntity(
                    userId = actor.id,
                    title = "Property Submitted for Approval",
                    body = "'${enforcedProperty.title}' is now PENDING_APPROVAL. It will go live once an administrator verifies it.",
                    type = NotificationType.SYSTEM.name,
                    relatedPropertyId = newId,
                    createdAt = now
                )
            )
            newId
        }
        return Result.success(propertyId)
    }

    suspend fun editProperty(
        actor: UserEntity,
        updated: PropertyEntity,
        imageRefs: List<String>,
        amenities: List<String>
    ): Result<Boolean> {
        if (actor.roleEnum != UserRole.OWNER) {
            return Result.failure(SecurityException("Access Denied: Only Owners can edit listings."))
        }
        val existing = propertyDao.getPropertyById(updated.id)
            ?: return Result.failure(IllegalArgumentException("Property not found."))
        if (existing.ownerId != actor.id) {
            return Result.failure(SecurityException("Access Denied: You do not own this property."))
        }

        val now = System.currentTimeMillis()
        val reapprovalSetting = adminDao.getSetting(DatabaseSeeder.KEY_REAPPROVAL_ON_EDIT)?.value != "false"
        val criticalChanged = SecurityUtils.requiresReapprovalOnEdit(existing, updated)
        val wasRejectedOrChanges = existing.statusEnum == PropertyStatus.REJECTED ||
            existing.statusEnum == PropertyStatus.CHANGES_REQUESTED
        val mustReapprove = wasRejectedOrChanges || (existing.statusEnum == PropertyStatus.APPROVED && reapprovalSetting && criticalChanged)

        val nextStatus = if (mustReapprove) PropertyStatus.PENDING_APPROVAL else existing.statusEnum
        val savedEntity = updated.copy(
            ownerId = existing.ownerId,
            status = nextStatus.name,
            verifiedBadge = if (nextStatus == PropertyStatus.APPROVED) existing.verifiedBadge else false,
            rejectionReason = if (mustReapprove) null else existing.rejectionReason,
            createdAt = existing.createdAt,
            updatedAt = now
        )

        db.withTransaction {
            propertyDao.updateProperty(savedEntity)
            propertyDao.deleteImagesForProperty(existing.id)
            val resolvedImages = imageRefs.ifEmpty { listOf("drawable:apartment") }
            propertyDao.insertImages(
                resolvedImages.mapIndexed { idx, ref ->
                    PropertyImageEntity(propertyId = existing.id, imageRef = ref, isCover = idx == 0, sortOrder = idx)
                }
            )
            propertyDao.deleteAmenitiesForProperty(existing.id)
            propertyDao.insertAmenities(
                amenities.distinct().map { PropertyAmenityEntity(propertyId = existing.id, amenityName = it) }
            )
            if (mustReapprove) {
                adminDao.insertApprovalHistory(
                    ApprovalHistoryEntity(
                        propertyId = existing.id,
                        adminId = null,
                        adminName = "System Re-Approval Trigger",
                        previousStatus = existing.status,
                        newStatus = PropertyStatus.PENDING_APPROVAL.name,
                        decisionNote = if (wasRejectedOrChanges) {
                            "Owner updated and resubmitted listing for Admin review."
                        } else {
                            "Critical property details modified (price, location, type, or specs). Automatically moved to PENDING_APPROVAL."
                        },
                        createdAt = now
                    )
                )
            }
        }
        return Result.success(mustReapprove)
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

    suspend fun reportProperty(
        actor: UserEntity,
        propertyId: Long,
        category: String,
        details: String
    ): Result<Unit> {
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
        if ((decision == PropertyStatus.REJECTED || decision == PropertyStatus.CHANGES_REQUESTED) && reasonOrNote.isBlank()) {
            return Result.failure(IllegalArgumentException("A clear reason is mandatory for Reject or Request Changes."))
        }
        val property = propertyDao.getPropertyById(propertyId)
            ?: return Result.failure(IllegalArgumentException("Property not found."))

        val now = System.currentTimeMillis()
        val effectiveNote = reasonOrNote.trim().ifBlank { "Verified images, pricing, location, and owner identity. Approved for publication." }

        val updatedProperty = property.copy(
            status = decision.name,
            verifiedBadge = decision == PropertyStatus.APPROVED,
            rejectionReason = if (decision == PropertyStatus.REJECTED || decision == PropertyStatus.CHANGES_REQUESTED) effectiveNote else null,
            reviewedByAdminId = admin.id,
            reviewedByAdminName = admin.fullName,
            reviewedAt = now,
            updatedAt = now
        )

        val (notifTitle, notifType, actionType) = when (decision) {
            PropertyStatus.APPROVED -> Triple(
                "Property Approved & Published",
                NotificationType.APPROVAL.name,
                "APPROVE_PROPERTY"
            )
            PropertyStatus.REJECTED -> Triple(
                "Property Listing Rejected",
                NotificationType.REJECTION.name,
                "REJECT_PROPERTY"
            )
            PropertyStatus.CHANGES_REQUESTED -> Triple(
                "Admin Requested Listing Changes",
                NotificationType.CHANGES_REQUESTED.name,
                "REQUEST_CHANGES"
            )
            else -> Triple(
                "Property Status Updated",
                NotificationType.SYSTEM.name,
                "UPDATE_PROPERTY_STATUS"
            )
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
                            status = PropertyStatus.PENDING_APPROVAL.name,
                            verifiedBadge = false,
                            rejectionReason = "Unpublished due to report: $cleanNote",
                            updatedAt = System.currentTimeMillis()
                        )
                    )
                    interactionDao.insertNotification(
                        NotificationEntity(
                            userId = prop.ownerId,
                            title = "Listing Held for Re-verification",
                            body = "'${prop.title}' was moved back to Pending Approval following a user report: $cleanNote",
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
                        if (suspendListing) " and unpublished listing #$propertyId." else "."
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
