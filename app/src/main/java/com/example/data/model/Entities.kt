package com.example.data.model

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "users",
    indices = [Index(value = ["email"], unique = true), Index(value = ["role"])]
)
data class UserEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "full_name") val fullName: String,
    val email: String,
    val phone: String,
    @ColumnInfo(name = "password_hash") val passwordHash: String = "",
    val role: String, // UserRole.name
    val status: String = UserStatus.ACTIVE.name,
    @ColumnInfo(name = "otp_verified") val otpVerified: Boolean = false,
    @ColumnInfo(name = "email_verified") val emailVerified: Boolean = false,
    @ColumnInfo(name = "phone_verified") val phoneVerified: Boolean = false,
    val city: String = "Bengaluru",
    @ColumnInfo(name = "created_at") val createdAt: Long = System.currentTimeMillis()
) {
    val roleEnum: UserRole get() = runCatching { UserRole.valueOf(role) }.getOrDefault(UserRole.TENANT)
    val statusEnum: UserStatus get() = runCatching { UserStatus.valueOf(status) }.getOrDefault(UserStatus.ACTIVE)
}

@Entity(
    tableName = "properties",
    foreignKeys = [
        ForeignKey(
            entity = UserEntity::class,
            parentColumns = ["id"],
            childColumns = ["owner_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["owner_id"]),
        Index(value = ["status"]),
        Index(value = ["purpose", "status"]),
        Index(value = ["city", "locality"]),
        Index(value = ["client_submission_id"]),
        Index(value = ["remote_property_id"])
    ]
)
data class PropertyEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "owner_id") val ownerId: Long,
    val title: String,
    val description: String,
    val purpose: String, // RENT or SALE
    @ColumnInfo(name = "property_type") val propertyType: String,
    @ColumnInfo(name = "price_amount") val priceAmount: Long,
    @ColumnInfo(name = "deposit_amount") val depositAmount: Long = 0,
    @ColumnInfo(name = "maintenance_amount") val maintenanceAmount: Long = 0,
    val bhk: Int,
    val bathrooms: Int,
    @ColumnInfo(name = "area_sqft") val areaSqft: Int,
    val furnishing: String,
    @ColumnInfo(name = "tenant_preference") val tenantPreference: String = TenantPreference.ANY.name,
    @ColumnInfo(name = "availability_date") val availabilityDate: String,
    val city: String,
    val locality: String,
    val address: String,
    val latitude: Double,
    val longitude: Double,
    @ColumnInfo(name = "geofence_radius_meters") val geofenceRadiusMeters: Double = 50.0,
    @ColumnInfo(name = "location_verified") val locationVerified: Boolean = false,
    @ColumnInfo(name = "ownership_info") val ownershipInfo: String = "Direct Freehold Owner",
    val status: String = PropertyStatus.PENDING_APPROVAL.name,
    @ColumnInfo(name = "verified_badge") val verifiedBadge: Boolean = false,
    @ColumnInfo(name = "rejection_reason") val rejectionReason: String? = null,
    @ColumnInfo(name = "reviewed_by_admin_id") val reviewedByAdminId: Long? = null,
    @ColumnInfo(name = "reviewed_by_admin_name") val reviewedByAdminName: String? = null,
    @ColumnInfo(name = "reviewed_at") val reviewedAt: Long? = null,
    @ColumnInfo(name = "client_submission_id") val clientSubmissionId: String? = null,
    @ColumnInfo(name = "remote_property_id") val remotePropertyId: Long? = null,
    @ColumnInfo(name = "created_at") val createdAt: Long = System.currentTimeMillis(),
    @ColumnInfo(name = "updated_at") val updatedAt: Long = System.currentTimeMillis()
) {
    val purposeEnum: ListingPurpose get() = runCatching { ListingPurpose.valueOf(purpose) }.getOrDefault(ListingPurpose.RENT)
    val typeEnum: PropertyType get() = runCatching { PropertyType.valueOf(propertyType) }.getOrDefault(PropertyType.APARTMENT)
    val furnishingEnum: FurnishingType get() = runCatching { FurnishingType.valueOf(furnishing) }.getOrDefault(FurnishingType.SEMI_FURNISHED)
    val tenantPrefEnum: TenantPreference get() = runCatching { TenantPreference.valueOf(tenantPreference) }.getOrDefault(TenantPreference.ANY)
    val statusEnum: PropertyStatus get() = runCatching { PropertyStatus.valueOf(status) }.getOrDefault(PropertyStatus.PENDING_APPROVAL)
    val pricePerSqft: Long get() = if (areaSqft > 0) priceAmount / areaSqft else 0
}

@Entity(
    tableName = "property_images",
    foreignKeys = [
        ForeignKey(
            entity = PropertyEntity::class,
            parentColumns = ["id"],
            childColumns = ["property_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["property_id"]), Index(value = ["capture_nonce"])]
)
data class PropertyImageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "property_id") val propertyId: Long,
    @ColumnInfo(name = "uploader_id") val uploaderId: Long = 0,
    @ColumnInfo(name = "image_ref") val imageRef: String,
    @ColumnInfo(name = "is_cover") val isCover: Boolean = false,
    @ColumnInfo(name = "sort_order") val sortOrder: Int = 0,
    @ColumnInfo(name = "captured_lat") val capturedLat: Double? = null,
    @ColumnInfo(name = "captured_lng") val capturedLng: Double? = null,
    @ColumnInfo(name = "gps_accuracy_meters") val gpsAccuracyMeters: Float? = null,
    @ColumnInfo(name = "distance_meters") val distanceMeters: Double? = null,
    @ColumnInfo(name = "is_mock_location") val isMockLocation: Boolean = false,
    @ColumnInfo(name = "capture_nonce") val captureNonce: String? = null,
    @ColumnInfo(name = "verification_status") val verificationStatus: String = PhotoVerificationStatus.UNVERIFIED.name,
    @ColumnInfo(name = "captured_at") val capturedAt: Long = System.currentTimeMillis()
) {
    val verificationEnum: PhotoVerificationStatus
        get() = runCatching { PhotoVerificationStatus.valueOf(verificationStatus) }
            .getOrDefault(PhotoVerificationStatus.UNVERIFIED)
}

@Entity(
    tableName = "gps_verification_logs",
    foreignKeys = [
        ForeignKey(
            entity = PropertyEntity::class,
            parentColumns = ["id"],
            childColumns = ["property_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["property_id"]), Index(value = ["user_id"]), Index(value = ["created_at"])]
)
data class GpsVerificationLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "property_id") val propertyId: Long,
    @ColumnInfo(name = "user_id") val userId: Long,
    @ColumnInfo(name = "user_name") val userName: String,
    @ColumnInfo(name = "registered_lat") val registeredLat: Double,
    @ColumnInfo(name = "registered_lng") val registeredLng: Double,
    @ColumnInfo(name = "captured_lat") val capturedLat: Double?,
    @ColumnInfo(name = "captured_lng") val capturedLng: Double?,
    @ColumnInfo(name = "distance_meters") val distanceMeters: Double?,
    @ColumnInfo(name = "geofence_radius_meters") val geofenceRadiusMeters: Double,
    @ColumnInfo(name = "accuracy_meters") val accuracyMeters: Float?,
    @ColumnInfo(name = "accuracy_threshold_meters") val accuracyThresholdMeters: Float,
    @ColumnInfo(name = "is_mock_detected") val isMockDetected: Boolean = false,
    val result: String, // GpsVerificationResult.name
    val reason: String,
    @ColumnInfo(name = "created_at") val createdAt: Long = System.currentTimeMillis()
) {
    val resultEnum: GpsVerificationResult
        get() = runCatching { GpsVerificationResult.valueOf(result) }
            .getOrDefault(GpsVerificationResult.REJECTED_OUTSIDE_GEOFENCE)
}

@Entity(
    tableName = "property_location_history",
    foreignKeys = [
        ForeignKey(
            entity = PropertyEntity::class,
            parentColumns = ["id"],
            childColumns = ["property_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["property_id"])]
)
data class PropertyLocationHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "property_id") val propertyId: Long,
    @ColumnInfo(name = "changed_by_user_id") val changedByUserId: Long,
    @ColumnInfo(name = "changed_by_name") val changedByName: String,
    @ColumnInfo(name = "previous_lat") val previousLat: Double?,
    @ColumnInfo(name = "previous_lng") val previousLng: Double?,
    @ColumnInfo(name = "new_lat") val newLat: Double,
    @ColumnInfo(name = "new_lng") val newLng: Double,
    @ColumnInfo(name = "geofence_radius_meters") val geofenceRadiusMeters: Double,
    val note: String,
    @ColumnInfo(name = "created_at") val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "property_documents",
    foreignKeys = [
        ForeignKey(
            entity = PropertyEntity::class,
            parentColumns = ["id"],
            childColumns = ["property_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["property_id"]), Index(value = ["verification_status"])]
)
data class PropertyDocumentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "property_id") val propertyId: Long,
    @ColumnInfo(name = "uploader_id") val uploaderId: Long,
    @ColumnInfo(name = "document_type") val documentType: String, // DocumentType.name
    @ColumnInfo(name = "file_name") val fileName: String,
    @ColumnInfo(name = "mime_type") val mimeType: String,
    @ColumnInfo(name = "file_size_bytes") val fileSizeBytes: Long,
    @ColumnInfo(name = "document_uri") val documentUri: String,
    @ColumnInfo(name = "verification_status") val verificationStatus: String = DocumentVerificationStatus.PENDING.name,
    @ColumnInfo(name = "reviewed_by_admin_name") val reviewedByAdminName: String? = null,
    @ColumnInfo(name = "review_note") val reviewNote: String? = null,
    @ColumnInfo(name = "created_at") val createdAt: Long = System.currentTimeMillis()
) {
    val typeEnum: DocumentType
        get() = runCatching { DocumentType.valueOf(documentType) }.getOrDefault(DocumentType.OWNERSHIP_DEED)
    val statusEnum: DocumentVerificationStatus
        get() = runCatching { DocumentVerificationStatus.valueOf(verificationStatus) }
            .getOrDefault(DocumentVerificationStatus.PENDING)
}

@Entity(
    tableName = "property_amenities",
    foreignKeys = [
        ForeignKey(
            entity = PropertyEntity::class,
            parentColumns = ["id"],
            childColumns = ["property_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["property_id"]), Index(value = ["amenity_name"])]
)
data class PropertyAmenityEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "property_id") val propertyId: Long,
    @ColumnInfo(name = "amenity_name") val amenityName: String
)

@Entity(
    tableName = "favourites",
    primaryKeys = ["user_id", "property_id"],
    foreignKeys = [
        ForeignKey(entity = UserEntity::class, parentColumns = ["id"], childColumns = ["user_id"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = PropertyEntity::class, parentColumns = ["id"], childColumns = ["property_id"], onDelete = ForeignKey.CASCADE)
    ],
    indices = [Index(value = ["property_id"])]
)
data class FavouriteEntity(
    @ColumnInfo(name = "user_id") val userId: Long,
    @ColumnInfo(name = "property_id") val propertyId: Long,
    @ColumnInfo(name = "created_at") val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "enquiries",
    foreignKeys = [
        ForeignKey(entity = PropertyEntity::class, parentColumns = ["id"], childColumns = ["property_id"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = UserEntity::class, parentColumns = ["id"], childColumns = ["sender_id"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = UserEntity::class, parentColumns = ["id"], childColumns = ["owner_id"], onDelete = ForeignKey.CASCADE)
    ],
    indices = [Index(value = ["property_id"]), Index(value = ["sender_id"]), Index(value = ["owner_id"])]
)
data class EnquiryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "property_id") val propertyId: Long,
    @ColumnInfo(name = "sender_id") val senderId: Long,
    @ColumnInfo(name = "owner_id") val ownerId: Long,
    val message: String,
    @ColumnInfo(name = "owner_reply") val ownerReply: String? = null,
    val status: String = EnquiryStatus.OPEN.name,
    @ColumnInfo(name = "created_at") val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "visit_schedules",
    foreignKeys = [
        ForeignKey(entity = PropertyEntity::class, parentColumns = ["id"], childColumns = ["property_id"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = UserEntity::class, parentColumns = ["id"], childColumns = ["visitor_id"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = UserEntity::class, parentColumns = ["id"], childColumns = ["owner_id"], onDelete = ForeignKey.CASCADE)
    ],
    indices = [Index(value = ["property_id"]), Index(value = ["visitor_id"]), Index(value = ["owner_id"])]
)
data class VisitScheduleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "property_id") val propertyId: Long,
    @ColumnInfo(name = "visitor_id") val visitorId: Long,
    @ColumnInfo(name = "owner_id") val ownerId: Long,
    @ColumnInfo(name = "visit_date") val visitDate: String,
    @ColumnInfo(name = "time_slot") val timeSlot: String,
    val notes: String = "",
    val status: String = VisitStatus.REQUESTED.name,
    @ColumnInfo(name = "created_at") val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "property_approval_history",
    foreignKeys = [
        ForeignKey(entity = PropertyEntity::class, parentColumns = ["id"], childColumns = ["property_id"], onDelete = ForeignKey.CASCADE)
    ],
    indices = [Index(value = ["property_id"]), Index(value = ["created_at"])]
)
data class ApprovalHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "property_id") val propertyId: Long,
    @ColumnInfo(name = "admin_id") val adminId: Long?,
    @ColumnInfo(name = "admin_name") val adminName: String,
    @ColumnInfo(name = "previous_status") val previousStatus: String,
    @ColumnInfo(name = "new_status") val newStatus: String,
    @ColumnInfo(name = "decision_note") val decisionNote: String,
    @ColumnInfo(name = "created_at") val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "notifications",
    foreignKeys = [
        ForeignKey(entity = UserEntity::class, parentColumns = ["id"], childColumns = ["user_id"], onDelete = ForeignKey.CASCADE)
    ],
    indices = [Index(value = ["user_id"]), Index(value = ["is_read"])]
)
data class NotificationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "user_id") val userId: Long,
    val title: String,
    val body: String,
    val type: String,
    @ColumnInfo(name = "related_property_id") val relatedPropertyId: Long? = null,
    @ColumnInfo(name = "is_read") val isRead: Boolean = false,
    @ColumnInfo(name = "created_at") val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "property_reports",
    foreignKeys = [
        ForeignKey(entity = PropertyEntity::class, parentColumns = ["id"], childColumns = ["property_id"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = UserEntity::class, parentColumns = ["id"], childColumns = ["reporter_id"], onDelete = ForeignKey.CASCADE)
    ],
    indices = [Index(value = ["property_id"]), Index(value = ["status"])]
)
data class PropertyReportEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "property_id") val propertyId: Long,
    @ColumnInfo(name = "reporter_id") val reporterId: Long,
    @ColumnInfo(name = "reason_category") val reasonCategory: String,
    val details: String,
    val status: String = ReportStatus.OPEN.name,
    @ColumnInfo(name = "handled_by_admin_id") val handledByAdminId: Long? = null,
    @ColumnInfo(name = "resolution_note") val resolutionNote: String? = null,
    @ColumnInfo(name = "created_at") val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "admin_activity_logs",
    indices = [Index(value = ["admin_id"]), Index(value = ["created_at"])]
)
data class AdminActivityLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "admin_id") val adminId: Long,
    @ColumnInfo(name = "admin_name") val adminName: String,
    @ColumnInfo(name = "action_type") val actionType: String,
    @ColumnInfo(name = "target_type") val targetType: String,
    @ColumnInfo(name = "target_id") val targetId: Long,
    val summary: String,
    @ColumnInfo(name = "created_at") val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "system_settings")
data class SystemSettingEntity(
    @PrimaryKey val key: String,
    val value: String,
    @ColumnInfo(name = "updated_at") val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "blueprint_progress")
data class BlueprintProgressEntity(
    @PrimaryKey val phaseId: Int,
    @ColumnInfo(name = "completed_tasks_csv") val completedTasksCsv: String = "",
    @ColumnInfo(name = "updated_at") val updatedAt: Long = System.currentTimeMillis()
)

// Rich UI Aggregate Models
data class PropertyFull(
    val property: PropertyEntity,
    val images: List<PropertyImageEntity>,
    val amenities: List<String>,
    val ownerName: String,
    val ownerPhone: String,
    val ownerEmail: String,
    val isFavourited: Boolean = false,
    val distanceKm: Double? = null,
    val verifiedPhotoCount: Int = images.count { it.verificationEnum == PhotoVerificationStatus.VERIFIED }
)

data class SearchFilter(
    val query: String = "",
    val city: String = "All Cities",
    val propertyType: PropertyType? = null,
    val bhk: Int? = null,
    val furnishing: FurnishingType? = null,
    val tenantPreference: TenantPreference? = null,
    val minPrice: Long? = null,
    val maxPrice: Long? = null,
    val selectedAmenities: Set<String> = emptySet(),
    val maxRadiusKm: Double? = null,
    val sortOption: SortOption = SortOption.NEWEST
)

data class DuplicateMatch(
    val matchingPropertyId: Long,
    val matchingTitle: String,
    val distanceMeters: Double,
    val reason: String
)

data class EnquiryWithDetails(
    val enquiry: EnquiryEntity,
    val propertyTitle: String,
    val propertyLocality: String,
    val senderName: String,
    val senderPhone: String,
    val ownerName: String
)

data class VisitWithDetails(
    val visit: VisitScheduleEntity,
    val propertyTitle: String,
    val propertyLocality: String,
    val visitorName: String,
    val visitorPhone: String,
    val ownerName: String
)

data class ReportWithDetails(
    val report: PropertyReportEntity,
    val propertyTitle: String,
    val propertyStatus: PropertyStatus,
    val reporterName: String
)

data class AdminAnalytics(
    val totalUsers: Int = 0,
    val activeUsers: Int = 0,
    val suspendedUsers: Int = 0,
    val totalProperties: Int = 0,
    val pendingProperties: Int = 0,
    val changesRequestedProperties: Int = 0,
    val approvedProperties: Int = 0,
    val rejectedProperties: Int = 0,
    val rentCount: Int = 0,
    val saleCount: Int = 0,
    val openReports: Int = 0,
    val totalEnquiries: Int = 0,
    val totalVisits: Int = 0,
    val verifiedGpsLogs: Int = 0,
    val rejectedGpsLogs: Int = 0,
    val pendingDocuments: Int = 0,
    val cityCounts: Map<String, Int> = emptyMap()
)
