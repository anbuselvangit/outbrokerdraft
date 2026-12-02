package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.example.data.model.AdminActivityLogEntity
import com.example.data.model.ApprovalHistoryEntity
import com.example.data.model.BlueprintProgressEntity
import com.example.data.model.EnquiryEntity
import com.example.data.model.EnquiryStatus
import com.example.data.model.FavouriteEntity
import com.example.data.model.FurnishingType
import com.example.data.model.ListingPurpose
import com.example.data.model.NotificationEntity
import com.example.data.model.NotificationType
import com.example.data.model.PropertyAmenityEntity
import com.example.data.model.PropertyEntity
import com.example.data.model.PropertyImageEntity
import com.example.data.model.PropertyReportEntity
import com.example.data.model.PropertyStatus
import com.example.data.model.PropertyType
import com.example.data.model.ReportStatus
import com.example.data.model.SystemSettingEntity
import com.example.data.model.TenantPreference
import com.example.data.model.UserEntity
import com.example.data.model.UserRole
import com.example.data.model.VisitScheduleEntity
import com.example.data.model.VisitStatus
import com.example.data.repository.SecurityUtils

@Database(
    entities = [
        UserEntity::class,
        PropertyEntity::class,
        PropertyImageEntity::class,
        PropertyAmenityEntity::class,
        FavouriteEntity::class,
        EnquiryEntity::class,
        VisitScheduleEntity::class,
        ApprovalHistoryEntity::class,
        NotificationEntity::class,
        PropertyReportEntity::class,
        AdminActivityLogEntity::class,
        SystemSettingEntity::class,
        BlueprintProgressEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class OutbrokerDatabase : RoomDatabase() {
    abstract fun userDao(): UserDao
    abstract fun propertyDao(): PropertyDao
    abstract fun interactionDao(): InteractionDao
    abstract fun adminDao(): AdminDao
    abstract fun blueprintDao(): BlueprintDao

    companion object {
        @Volatile
        private var INSTANCE: OutbrokerDatabase? = null

        fun getInstance(context: Context): OutbrokerDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    OutbrokerDatabase::class.java,
                    "outbroker_relational.db"
                ).fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}

object DatabaseSeeder {
    const val KEY_EXPIRY_DAYS = "listing_expiry_days"
    const val KEY_DUPLICATE_RADIUS_M = "duplicate_detection_radius_meters"
    const val KEY_REAPPROVAL_ON_EDIT = "require_reapproval_on_critical_edit"
    const val KEY_BACKEND_URL = "spring_boot_backend_base_url"

    suspend fun seedIfEmpty(db: OutbrokerDatabase) {
        if (db.userDao().getUserCount() > 0) return

        val now = System.currentTimeMillis()
        val day = 86_400_000L

        val demoHash = SecurityUtils.hashPassword("Outbroker@123")

        val tenantId = db.userDao().insertUser(
            UserEntity(
                fullName = "Aarav Mehta",
                email = "tenant@outbroker.in",
                phone = "+91 98450 11223",
                passwordHash = demoHash,
                role = UserRole.TENANT.name,
                city = "Bengaluru",
                createdAt = now - 14 * day
            )
        )
        val buyerId = db.userDao().insertUser(
            UserEntity(
                fullName = "Priya Nair",
                email = "buyer@outbroker.in",
                phone = "+91 98201 44556",
                passwordHash = demoHash,
                role = UserRole.BUYER.name,
                city = "Bengaluru",
                createdAt = now - 12 * day
            )
        )
        val ownerId = db.userDao().insertUser(
            UserEntity(
                fullName = "Rajesh Kulkarni",
                email = "owner@outbroker.in",
                phone = "+91 99001 77889",
                passwordHash = demoHash,
                role = UserRole.OWNER.name,
                city = "Bengaluru",
                createdAt = now - 20 * day
            )
        )
        val owner2Id = db.userDao().insertUser(
            UserEntity(
                fullName = "Meera Deshmukh",
                email = "meera.owner@outbroker.in",
                phone = "+91 98190 66234",
                passwordHash = demoHash,
                role = UserRole.OWNER.name,
                city = "Mumbai",
                createdAt = now - 18 * day
            )
        )
        val adminId = db.userDao().insertUser(
            UserEntity(
                fullName = "Vikram Rao (Admin)",
                email = "admin@outbroker.in",
                phone = "+91 90000 10001",
                passwordHash = demoHash,
                role = UserRole.ADMIN.name,
                city = "Bengaluru",
                createdAt = now - 30 * day
            )
        )

        // 1. APPROVED Rent Apartment
        val p1 = db.propertyDao().insertProperty(
            PropertyEntity(
                ownerId = ownerId,
                title = "Sunlit 3BHK Corner Residence in Indiranagar",
                description = "Direct-owner corner apartment featuring floor-to-ceiling windows, modular oak kitchen, dedicated EV car parking, and 24/7 power backup. 600m from Indiranagar Metro.",
                purpose = ListingPurpose.RENT.name,
                propertyType = PropertyType.APARTMENT.name,
                priceAmount = 54000,
                depositAmount = 200000,
                maintenanceAmount = 4500,
                bhk = 3,
                bathrooms = 3,
                areaSqft = 1680,
                furnishing = FurnishingType.SEMI_FURNISHED.name,
                tenantPreference = TenantPreference.FAMILY.name,
                availabilityDate = "Immediate",
                city = "Bengaluru",
                locality = "Indiranagar",
                address = "100 Feet Road, HAL 2nd Stage, Indiranagar, Bengaluru",
                latitude = 12.9784,
                longitude = 77.6408,
                status = PropertyStatus.APPROVED.name,
                verifiedBadge = true,
                reviewedByAdminId = adminId,
                reviewedByAdminName = "Vikram Rao (Admin)",
                reviewedAt = now - 5 * day,
                createdAt = now - 6 * day,
                updatedAt = now - 5 * day
            )
        )
        db.propertyDao().insertImages(
            listOf(
                PropertyImageEntity(propertyId = p1, imageRef = "drawable:apartment", isCover = true, sortOrder = 0),
                PropertyImageEntity(propertyId = p1, imageRef = "drawable:penthouse", isCover = false, sortOrder = 1)
            )
        )
        db.propertyDao().insertAmenities(
            listOf("Covered Parking", "Lift", "Power Backup", "24/7 Security", "Gym", "Gated Society")
                .map { PropertyAmenityEntity(propertyId = p1, amenityName = it) }
        )

        // 2. APPROVED Rent Studio
        val p2 = db.propertyDao().insertProperty(
            PropertyEntity(
                ownerId = ownerId,
                title = "Bright Furnished 1BHK Studio near Koramangala 4th Block",
                description = "Move-in ready sunlit 1BHK with work-from-home desk, private garden balcony, high-speed fiber line, and zero brokerage directly from owner.",
                purpose = ListingPurpose.RENT.name,
                propertyType = PropertyType.APARTMENT.name,
                priceAmount = 26500,
                depositAmount = 80000,
                maintenanceAmount = 1800,
                bhk = 1,
                bathrooms = 1,
                areaSqft = 640,
                furnishing = FurnishingType.FULLY_FURNISHED.name,
                tenantPreference = TenantPreference.ANY.name,
                availabilityDate = "Immediate",
                city = "Bengaluru",
                locality = "Koramangala",
                address = "80 Feet Road, 4th Block, Koramangala, Bengaluru",
                latitude = 12.9352,
                longitude = 77.6245,
                status = PropertyStatus.APPROVED.name,
                verifiedBadge = true,
                reviewedByAdminId = adminId,
                reviewedByAdminName = "Vikram Rao (Admin)",
                reviewedAt = now - 4 * day,
                createdAt = now - 5 * day,
                updatedAt = now - 4 * day
            )
        )
        db.propertyDao().insertImages(
            listOf(
                PropertyImageEntity(propertyId = p2, imageRef = "drawable:studio", isCover = true, sortOrder = 0),
                PropertyImageEntity(propertyId = p2, imageRef = "drawable:apartment", isCover = false, sortOrder = 1)
            )
        )
        db.propertyDao().insertAmenities(
            listOf("Wi-Fi Ready", "Lift", "Power Backup", "24/7 Security", "Balcony")
                .map { PropertyAmenityEntity(propertyId = p2, amenityName = it) }
        )

        // 3. APPROVED Sale Villa
        val p3 = db.propertyDao().insertProperty(
            PropertyEntity(
                ownerId = ownerId,
                title = "Architectural 4BHK Courtyard Villa in Whitefield",
                description = "Clear-title RERA-registered independent villa with landscaped private lawn, pergola deck, rainwater harvesting, and solar water heater. Zero broker commission.",
                purpose = ListingPurpose.SALE.name,
                propertyType = PropertyType.VILLA.name,
                priceAmount = 28500000,
                depositAmount = 0,
                maintenanceAmount = 6500,
                bhk = 4,
                bathrooms = 4,
                areaSqft = 3250,
                furnishing = FurnishingType.SEMI_FURNISHED.name,
                tenantPreference = TenantPreference.ANY.name,
                availabilityDate = "Ready to Move",
                city = "Bengaluru",
                locality = "Whitefield",
                address = "Palm Meadows Cross, Varthur Main Rd, Whitefield, Bengaluru",
                latitude = 12.9698,
                longitude = 77.7499,
                status = PropertyStatus.APPROVED.name,
                verifiedBadge = true,
                reviewedByAdminId = adminId,
                reviewedByAdminName = "Vikram Rao (Admin)",
                reviewedAt = now - 3 * day,
                createdAt = now - 4 * day,
                updatedAt = now - 3 * day
            )
        )
        db.propertyDao().insertImages(
            listOf(
                PropertyImageEntity(propertyId = p3, imageRef = "drawable:villa", isCover = true, sortOrder = 0),
                PropertyImageEntity(propertyId = p3, imageRef = "drawable:penthouse", isCover = false, sortOrder = 1)
            )
        )
        db.propertyDao().insertAmenities(
            listOf("Swimming Pool", "Covered Parking", "Clubhouse", "24/7 Security", "Gated Society", "Solar Power")
                .map { PropertyAmenityEntity(propertyId = p3, amenityName = it) }
        )

        // 4. APPROVED Sale Penthouse
        val p4 = db.propertyDao().insertProperty(
            PropertyEntity(
                ownerId = owner2Id,
                title = "Skyline 3BHK Duplex Penthouse in Bandra West",
                description = "Panoramic sea and skyline views from the 18th floor with Italian marble island kitchen, two covered bays, and verified direct seller documentation.",
                purpose = ListingPurpose.SALE.name,
                propertyType = PropertyType.APARTMENT.name,
                priceAmount = 42000000,
                depositAmount = 0,
                maintenanceAmount = 12000,
                bhk = 3,
                bathrooms = 3,
                areaSqft = 2150,
                furnishing = FurnishingType.FULLY_FURNISHED.name,
                tenantPreference = TenantPreference.ANY.name,
                availabilityDate = "Ready to Move",
                city = "Mumbai",
                locality = "Bandra West",
                address = "Pali Hill Avenue, Bandra West, Mumbai",
                latitude = 19.0607,
                longitude = 72.8362,
                status = PropertyStatus.APPROVED.name,
                verifiedBadge = true,
                reviewedByAdminId = adminId,
                reviewedByAdminName = "Vikram Rao (Admin)",
                reviewedAt = now - 2 * day,
                createdAt = now - 3 * day,
                updatedAt = now - 2 * day
            )
        )
        db.propertyDao().insertImages(
            listOf(
                PropertyImageEntity(propertyId = p4, imageRef = "drawable:penthouse", isCover = true, sortOrder = 0),
                PropertyImageEntity(propertyId = p4, imageRef = "drawable:apartment", isCover = false, sortOrder = 1)
            )
        )
        db.propertyDao().insertAmenities(
            listOf("Covered Parking", "Lift", "Gym", "24/7 Security", "Clubhouse", "Power Backup")
                .map { PropertyAmenityEntity(propertyId = p4, amenityName = it) }
        )

        // 5. APPROVED Sale Apartment in Bengaluru (great for side-by-side buyer comparison!)
        val p5 = db.propertyDao().insertProperty(
            PropertyEntity(
                ownerId = owner2Id,
                title = "Modern 3BHK Park-Facing Flat in HSR Layout",
                description = "East-facing Vastu compliant 3BHK with utility balcony, Cauvery water connection, and covered stilt parking. Direct owner sale with clean Khata.",
                purpose = ListingPurpose.SALE.name,
                propertyType = PropertyType.APARTMENT.name,
                priceAmount = 16500000,
                depositAmount = 0,
                maintenanceAmount = 4200,
                bhk = 3,
                bathrooms = 3,
                areaSqft = 1720,
                furnishing = FurnishingType.SEMI_FURNISHED.name,
                tenantPreference = TenantPreference.ANY.name,
                availabilityDate = "Ready to Move",
                city = "Bengaluru",
                locality = "HSR Layout",
                address = "27th Main Road, Sector 1, HSR Layout, Bengaluru",
                latitude = 12.9121,
                longitude = 77.6446,
                status = PropertyStatus.APPROVED.name,
                verifiedBadge = true,
                reviewedByAdminId = adminId,
                reviewedByAdminName = "Vikram Rao (Admin)",
                reviewedAt = now - 2 * day,
                createdAt = now - 3 * day,
                updatedAt = now - 2 * day
            )
        )
        db.propertyDao().insertImages(
            listOf(PropertyImageEntity(propertyId = p5, imageRef = "drawable:apartment", isCover = true, sortOrder = 0))
        )
        db.propertyDao().insertAmenities(
            listOf("Covered Parking", "Lift", "Power Backup", "24/7 Security", "Gated Society")
                .map { PropertyAmenityEntity(propertyId = p5, amenityName = it) }
        )

        // 6. PENDING_APPROVAL (waiting in Admin Queue — hidden from Tenant/Buyer!)
        val p6 = db.propertyDao().insertProperty(
            PropertyEntity(
                ownerId = ownerId,
                title = "2BHK Garden View Flat in Jayanagar 4th Block",
                description = "Newly painted 2BHK with teakwood wardrobes, 2 balconies, and walking distance to Jayanagar Metro station. Submitted for verification.",
                purpose = ListingPurpose.RENT.name,
                propertyType = PropertyType.APARTMENT.name,
                priceAmount = 34000,
                depositAmount = 120000,
                maintenanceAmount = 2500,
                bhk = 2,
                bathrooms = 2,
                areaSqft = 1180,
                furnishing = FurnishingType.SEMI_FURNISHED.name,
                tenantPreference = TenantPreference.FAMILY.name,
                availabilityDate = "15th Next Month",
                city = "Bengaluru",
                locality = "Jayanagar",
                address = "11th Main, 4th Block, Jayanagar, Bengaluru",
                latitude = 12.9279,
                longitude = 77.5838,
                status = PropertyStatus.PENDING_APPROVAL.name,
                verifiedBadge = false,
                createdAt = now - 8 * 3600_000L,
                updatedAt = now - 8 * 3600_000L
            )
        )
        db.propertyDao().insertImages(
            listOf(
                PropertyImageEntity(propertyId = p6, imageRef = "drawable:studio", isCover = true, sortOrder = 0),
                PropertyImageEntity(propertyId = p6, imageRef = "drawable:apartment", isCover = false, sortOrder = 1)
            )
        )
        db.propertyDao().insertAmenities(
            listOf("Covered Parking", "Lift", "24/7 Security", "Balcony")
                .map { PropertyAmenityEntity(propertyId = p6, amenityName = it) }
        )

        // 7. PENDING_APPROVAL Near-Duplicate Candidate (demonstrates Admin Duplicate Detection!)
        val p7 = db.propertyDao().insertProperty(
            PropertyEntity(
                ownerId = owner2Id,
                title = "3BHK Corner Flat near 100 Feet Road Indiranagar",
                description = "Spacious 3BHK rental in HAL 2nd Stage Indiranagar with modular kitchen and covered parking.",
                purpose = ListingPurpose.RENT.name,
                propertyType = PropertyType.APARTMENT.name,
                priceAmount = 55000,
                depositAmount = 200000,
                maintenanceAmount = 4500,
                bhk = 3,
                bathrooms = 3,
                areaSqft = 1660,
                furnishing = FurnishingType.SEMI_FURNISHED.name,
                tenantPreference = TenantPreference.FAMILY.name,
                availabilityDate = "Immediate",
                city = "Bengaluru",
                locality = "Indiranagar",
                address = "100 Feet Road, HAL 2nd Stage, Indiranagar, Bengaluru",
                latitude = 12.9789,
                longitude = 77.6412,
                status = PropertyStatus.PENDING_APPROVAL.name,
                verifiedBadge = false,
                createdAt = now - 3 * 3600_000L,
                updatedAt = now - 3 * 3600_000L
            )
        )
        db.propertyDao().insertImages(
            listOf(PropertyImageEntity(propertyId = p7, imageRef = "drawable:apartment", isCover = true, sortOrder = 0))
        )
        db.propertyDao().insertAmenities(
            listOf("Covered Parking", "Lift", "Power Backup")
                .map { PropertyAmenityEntity(propertyId = p7, amenityName = it) }
        )

        // 8. REJECTED Listing (with audit reason)
        val p8 = db.propertyDao().insertProperty(
            PropertyEntity(
                ownerId = ownerId,
                title = "Commercial Office Floor on MG Road",
                description = "Furnished office suite with reception and conference room.",
                purpose = ListingPurpose.RENT.name,
                propertyType = PropertyType.COMMERCIAL.name,
                priceAmount = 140000,
                depositAmount = 800000,
                maintenanceAmount = 15000,
                bhk = 1,
                bathrooms = 2,
                areaSqft = 2400,
                furnishing = FurnishingType.FULLY_FURNISHED.name,
                tenantPreference = TenantPreference.ANY.name,
                availabilityDate = "Immediate",
                city = "Bengaluru",
                locality = "MG Road",
                address = "Church Street Cross, MG Road, Bengaluru",
                latitude = 12.9756,
                longitude = 77.6066,
                status = PropertyStatus.REJECTED.name,
                verifiedBadge = false,
                rejectionReason = "Uploaded photos do not match commercial floor plan and ownership proof is incomplete. Please update photos and resubmit.",
                reviewedByAdminId = adminId,
                reviewedByAdminName = "Vikram Rao (Admin)",
                reviewedAt = now - 2 * day,
                createdAt = now - 3 * day,
                updatedAt = now - 2 * day
            )
        )
        db.propertyDao().insertImages(
            listOf(PropertyImageEntity(propertyId = p8, imageRef = "drawable:penthouse", isCover = true, sortOrder = 0))
        )

        // Seed Favourites, Enquiries, Visits, Approval History, Notifications, Reports, Logs, Settings
        db.interactionDao().insertFavourite(FavouriteEntity(userId = tenantId, propertyId = p1))
        db.interactionDao().insertFavourite(FavouriteEntity(userId = buyerId, propertyId = p3))

        db.interactionDao().insertEnquiry(
            EnquiryEntity(
                propertyId = p1,
                senderId = tenantId,
                ownerId = ownerId,
                message = "Hi Rajesh, is the 3BHK available for a family of 3 starting next month? Is covered EV charging installed?",
                ownerReply = "Yes Aarav! EV 15A point is installed in slot B-14. Feel free to schedule a visit this weekend.",
                status = EnquiryStatus.REPLIED.name,
                createdAt = now - 2 * day
            )
        )
        db.interactionDao().insertEnquiry(
            EnquiryEntity(
                propertyId = p3,
                senderId = buyerId,
                ownerId = ownerId,
                message = "Hello, I am interested in the Whitefield Courtyard Villa. Are original RERA and Khata papers ready for bank loan processing?",
                status = EnquiryStatus.OPEN.name,
                createdAt = now - 6 * 3600_000L
            )
        )

        db.interactionDao().insertVisit(
            VisitScheduleEntity(
                propertyId = p1,
                visitorId = tenantId,
                ownerId = ownerId,
                visitDate = "Sat, 14 Dec",
                timeSlot = "11:00 AM - 12:00 PM",
                notes = "Bringing spouse to inspect kitchen and parking slot.",
                status = VisitStatus.CONFIRMED.name,
                createdAt = now - day
            )
        )

        // Approval History records
        db.adminDao().insertApprovalHistory(
            ApprovalHistoryEntity(
                propertyId = p1,
                adminId = adminId,
                adminName = "Vikram Rao (Admin)",
                previousStatus = PropertyStatus.PENDING_APPROVAL.name,
                newStatus = PropertyStatus.APPROVED.name,
                decisionNote = "Photos, locality coordinates, and owner phone verified. Cleared for public release.",
                createdAt = now - 5 * day
            )
        )
        db.adminDao().insertApprovalHistory(
            ApprovalHistoryEntity(
                propertyId = p6,
                adminId = null,
                adminName = "System Workflow",
                previousStatus = "DRAFT",
                newStatus = PropertyStatus.PENDING_APPROVAL.name,
                decisionNote = "Owner submitted property listing. Automatically queued for mandatory admin approval.",
                createdAt = now - 8 * 3600_000L
            )
        )
        db.adminDao().insertApprovalHistory(
            ApprovalHistoryEntity(
                propertyId = p8,
                adminId = adminId,
                adminName = "Vikram Rao (Admin)",
                previousStatus = PropertyStatus.PENDING_APPROVAL.name,
                newStatus = PropertyStatus.REJECTED.name,
                decisionNote = "Uploaded photos do not match commercial floor plan and ownership proof is incomplete.",
                createdAt = now - 2 * day
            )
        )

        // Notifications
        db.interactionDao().insertNotification(
            NotificationEntity(
                userId = ownerId,
                title = "Property Approved & Live",
                body = "Your listing 'Sunlit 3BHK Corner Residence in Indiranagar' passed verification and is now visible to Tenants.",
                type = NotificationType.APPROVAL.name,
                relatedPropertyId = p1,
                isRead = true,
                createdAt = now - 5 * day
            )
        )
        db.interactionDao().insertNotification(
            NotificationEntity(
                userId = ownerId,
                title = "Listing Rejected — Action Required",
                body = "'Commercial Office Floor on MG Road' was rejected: Uploaded photos do not match commercial floor plan.",
                type = NotificationType.REJECTION.name,
                relatedPropertyId = p8,
                isRead = false,
                createdAt = now - 2 * day
            )
        )
        db.interactionDao().insertNotification(
            NotificationEntity(
                userId = ownerId,
                title = "New Buyer Enquiry",
                body = "Priya Nair sent an enquiry regarding Architectural 4BHK Courtyard Villa in Whitefield.",
                type = NotificationType.ENQUIRY.name,
                relatedPropertyId = p3,
                isRead = false,
                createdAt = now - 6 * 3600_000L
            )
        )
        db.interactionDao().insertNotification(
            NotificationEntity(
                userId = tenantId,
                title = "Visit Confirmed",
                body = "Rajesh Kulkarni confirmed your visit for Sunlit 3BHK Corner Residence on Sat, 14 Dec (11:00 AM).",
                type = NotificationType.VISIT.name,
                relatedPropertyId = p1,
                isRead = false,
                createdAt = now - day
            )
        )
        db.interactionDao().insertNotification(
            NotificationEntity(
                userId = adminId,
                title = "2 Properties Awaiting Approval",
                body = "New owner submissions in Jayanagar and Indiranagar (potential duplicate flagged) require review.",
                type = NotificationType.SYSTEM.name,
                relatedPropertyId = p7,
                isRead = false,
                createdAt = now - 3 * 3600_000L
            )
        )

        // Open Reported Property for Admin Moderation
        db.adminDao().insertReport(
            PropertyReportEntity(
                propertyId = p2,
                reporterId = tenantId,
                reasonCategory = "Deposit Discrepancy",
                details = "Listing states Rs. 80,000 deposit, wanted admin to double-check maintenance inclusions.",
                status = ReportStatus.OPEN.name,
                createdAt = now - 12 * 3600_000L
            )
        )

        // Admin Activity Logs
        db.adminDao().insertActivityLog(
            AdminActivityLogEntity(
                adminId = adminId,
                adminName = "Vikram Rao (Admin)",
                actionType = "APPROVE_PROPERTY",
                targetType = "PROPERTY",
                targetId = p1,
                summary = "Approved 'Sunlit 3BHK Corner Residence in Indiranagar' for public Rent catalog.",
                createdAt = now - 5 * day
            )
        )
        db.adminDao().insertActivityLog(
            AdminActivityLogEntity(
                adminId = adminId,
                adminName = "Vikram Rao (Admin)",
                actionType = "REJECT_PROPERTY",
                targetType = "PROPERTY",
                targetId = p8,
                summary = "Rejected 'Commercial Office Floor on MG Road' — mismatched photos and incomplete verification.",
                createdAt = now - 2 * day
            )
        )

        // System Settings
        db.adminDao().upsertSetting(SystemSettingEntity(KEY_EXPIRY_DAYS, "90"))
        db.adminDao().upsertSetting(SystemSettingEntity(KEY_DUPLICATE_RADIUS_M, "250"))
        db.adminDao().upsertSetting(SystemSettingEntity(KEY_REAPPROVAL_ON_EDIT, "true"))
        db.adminDao().upsertSetting(SystemSettingEntity(KEY_BACKEND_URL, "https://api.outbroker.up.railway.app/api/v1"))
    }
}
