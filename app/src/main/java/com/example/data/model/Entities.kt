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
    @ColumnInfo(name = "password_hash") val passwordHash: String,
    val role: String, // UserRole.name
    val status: String = UserStatus.ACTIVE.name,
    @ColumnInfo(name = "otp_verified") val otpVerified: Boolean = true,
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
        Index(value = ["city", "locality"])
    ]
)
data class PropertyEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "owner_id") val ownerId: Long,
    val title: String,
    val description: String,
    val purpose: String, // RENT or SALE
    @ColumnInfo(name = "property_type") val propertyType: String,
    @ColumnInfo(name = "price_amount") val priceAmount: Long, // Monthly rent or Sale price in INR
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
    val status: String = PropertyStatus.PENDING_APPROVAL.name,
    @ColumnInfo(name = "verified_badge") val verifiedBadge: Boolean = false,
    @ColumnInfo(name = "rejection_reason") val rejectionReason: String? = null,
    @ColumnInfo(name = "reviewed_by_admin_id") val reviewedByAdminId: Long? = null,
    @ColumnInfo(name = "reviewed_by_admin_name") val reviewedByAdminName: String? = null,
    @ColumnInfo(name = "reviewed_at") val reviewedAt: Long? = null,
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
    indices = [Index(value = ["property_id"])]
)
data class PropertyImageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "property_id") val propertyId: Long,
    @ColumnInfo(name = "image_ref") val imageRef: String, // "drawable:apartment" or "content://..."
    @ColumnInfo(name = "is_cover") val isCover: Boolean = false,
    @ColumnInfo(name = "sort_order") val sortOrder: Int = 0
)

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
    val distanceKm: Double? = null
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
    val cityCounts: Map<String, Int> = emptyMap()
)
