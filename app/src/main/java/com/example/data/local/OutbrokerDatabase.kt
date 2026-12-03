package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.example.data.model.AdminActivityLogEntity
import com.example.data.model.ApprovalHistoryEntity
import com.example.data.model.BlueprintProgressEntity
import com.example.data.model.DocumentType
import com.example.data.model.DocumentVerificationStatus
import com.example.data.model.EnquiryEntity
import com.example.data.model.EnquiryStatus
import com.example.data.model.FavouriteEntity
import com.example.data.model.FurnishingType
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
        GpsVerificationLogEntity::class,
        PropertyLocationHistoryEntity::class,
        PropertyDocumentEntity::class,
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
    version = 2,
    exportSchema = false
)
abstract class OutbrokerDatabase : RoomDatabase() {
    abstract fun userDao(): UserDao
    abstract fun propertyDao(): PropertyDao
    abstract fun verificationDao(): VerificationDao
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
    const val KEY_GEOFENCE_RADIUS_M = "default_geofence_radius_meters"
    const val KEY_GPS_ACCURACY_THRESHOLD_M = "max_gps_accuracy_threshold_meters"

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
                geofenceRadiusMeters = 50.0,
                locationVerified = true,
                ownershipInfo = "Freehold Title Deed #BLR-8821",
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
                PropertyImageEntity(
                    propertyId = p1,
                    uploaderId = ownerId,
                    imageRef = "drawable:apartment",
                    isCover = true,
                    sortOrder = 0,
                    capturedLat = 12.97845,
                    capturedLng = 77.64084,
                    gpsAccuracyMeters = 8.4f,
                    distanceMeters = 7.1,
                    verificationStatus = PhotoVerificationStatus.VERIFIED.name,
                    capturedAt = now - 6 * day
                ),
                PropertyImageEntity(
                    propertyId = p1,
                    uploaderId = ownerId,
                    imageRef = "drawable:penthouse",
                    isCover = false,
                    sortOrder = 1,
                    capturedLat = 12.97842,
                    capturedLng = 77.64081,
                    gpsAccuracyMeters = 9.2f,
                    distanceMeters = 3.6,
                    verificationStatus = PhotoVerificationStatus.VERIFIED.name,
                    capturedAt = now - 6 * day
                )
            )
        )
        db.propertyDao().insertAmenities(
            listOf("Covered Parking", "Lift", "Power Backup", "24/7 Security", "Gym", "Gated Society")
                .map { PropertyAmenityEntity(propertyId = p1, amenityName = it) }
        )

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
                geofenceRadiusMeters = 50.0,
                locationVerified = true,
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
                PropertyImageEntity(
                    propertyId = p2,
                    uploaderId = ownerId,
                    imageRef = "drawable:studio",
                    isCover = true,
                    sortOrder = 0,
                    capturedLat = 12.93523,
                    capturedLng = 77.62455,
                    gpsAccuracyMeters = 10.5f,
                    distanceMeters = 6.4,
                    verificationStatus = PhotoVerificationStatus.VERIFIED.name,
                    capturedAt = now - 5 * day
                )
            )
        )
        db.propertyDao().insertAmenities(
            listOf("Wi-Fi Ready", "Lift", "Power Backup", "24/7 Security", "Balcony")
                .map { PropertyAmenityEntity(propertyId = p2, amenityName = it) }
        )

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
                geofenceRadiusMeters = 50.0,
                locationVerified = true,
                ownershipInfo = "RERA & A-Khata Registered",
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
                PropertyImageEntity(
                    propertyId = p3,
                    uploaderId = ownerId,
                    imageRef = "drawable:villa",
                    isCover = true,
                    sortOrder = 0,
                    capturedLat = 12.96982,
                    capturedLng = 77.74991,
                    gpsAccuracyMeters = 7.8f,
                    distanceMeters = 2.5,
                    verificationStatus = PhotoVerificationStatus.VERIFIED.name,
                    capturedAt = now - 4 * day
                )
            )
        )
        db.propertyDao().insertAmenities(
            listOf("Swimming Pool", "Covered Parking", "Clubhouse", "24/7 Security", "Gated Society")
                .map { PropertyAmenityEntity(propertyId = p3, amenityName = it) }
        )

        val p4 = db.propertyDao().insertProperty(
            PropertyEntity(
                ownerId = owner2Id,
                title = "Skyline 3BHK Duplex Penthouse in Bandra West",
                description = "Panoramic sea and skyline views from the 18th floor with Italian marble island kitchen, two covered bays, and verified direct seller documentation.",
                purpose = ListingPurpose.SALE.name,
                propertyType = PropertyType.APARTMENT.name,
                priceAmount = 42000000,
                bhk = 3,
                bathrooms = 3,
                areaSqft = 2150,
                furnishing = FurnishingType.FULLY_FURNISHED.name,
                availabilityDate = "Ready to Move",
                city = "Mumbai",
                locality = "Bandra West",
                address = "Pali Hill Avenue, Bandra West, Mumbai",
                latitude = 19.0607,
                longitude = 72.8362,
                geofenceRadiusMeters = 50.0,
                locationVerified = true,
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
                PropertyImageEntity(
                    propertyId = p4,
                    uploaderId = owner2Id,
                    imageRef = "drawable:penthouse",
                    isCover = true,
                    sortOrder = 0,
                    capturedLat = 19.06071,
                    capturedLng = 72.83622,
                    gpsAccuracyMeters = 11.0f,
                    distanceMeters = 2.4,
                    verificationStatus = PhotoVerificationStatus.VERIFIED.name,
                    capturedAt = now - 3 * day
                )
            )
        )
        db.propertyDao().insertAmenities(
            listOf("Covered Parking", "Lift", "Gym", "24/7 Security", "Clubhouse")
                .map { PropertyAmenityEntity(propertyId = p4, amenityName = it) }
        )

        val p6 = db.propertyDao().insertProperty(
            PropertyEntity(
                ownerId = ownerId,
                title = "2BHK Garden View Flat in Jayanagar 4th Block",
                description = "Newly painted 2BHK with teakwood wardrobes, 2 balconies, and walking distance to Jayanagar Metro station. Submitted for verification.",
                purpose = ListingPurpose.RENT.name,
                propertyType = PropertyType.APARTMENT.name,
                priceAmount = 34000,
                depositAmount = 120000,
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
                geofenceRadiusMeters = 50.0,
                locationVerified = false,
                status = PropertyStatus.PENDING_APPROVAL.name,
                verifiedBadge = false,
                createdAt = now - 8 * 3600_000L,
                updatedAt = now - 8 * 3600_000L
            )
        )
        db.propertyDao().insertImages(
            listOf(
                PropertyImageEntity(
                    propertyId = p6,
                    uploaderId = ownerId,
                    imageRef = "drawable:studio",
                    isCover = true,
                    sortOrder = 0,
                    verificationStatus = PhotoVerificationStatus.UNVERIFIED.name
                )
            )
        )

        val p7 = db.propertyDao().insertProperty(
            PropertyEntity(
                ownerId = owner2Id,
                title = "3BHK Corner Flat near 100 Feet Road Indiranagar",
                description = "Spacious 3BHK rental in HAL 2nd Stage Indiranagar with modular kitchen and covered parking.",
                purpose = ListingPurpose.RENT.name,
                propertyType = PropertyType.APARTMENT.name,
                priceAmount = 55000,
                depositAmount = 200000,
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
                geofenceRadiusMeters = 50.0,
                locationVerified = false,
                status = PropertyStatus.PENDING_APPROVAL.name,
                verifiedBadge = false,
                createdAt = now - 3 * 3600_000L,
                updatedAt = now - 3 * 3600_000L
            )
        )
        db.propertyDao().insertImages(
            listOf(PropertyImageEntity(propertyId = p7, uploaderId = owner2Id, imageRef = "drawable:apartment", isCover = true, sortOrder = 0))
        )

        // Seed GPS Verification Logs, Location History, and Legal Documents
        db.verificationDao().insertLocationHistory(
            PropertyLocationHistoryEntity(
                propertyId = p1,
                changedByUserId = ownerId,
                changedByName = "Rajesh Kulkarni",
                previousLat = null,
                previousLng = null,
                newLat = 12.9784,
                newLng = 77.6408,
                geofenceRadiusMeters = 50.0,
                note = "Initial registered property coordinates (50m geofence).",
                createdAt = now - 6 * day
            )
        )
        db.verificationDao().insertGpsLog(
            GpsVerificationLogEntity(
                propertyId = p1,
                userId = ownerId,
                userName = "Rajesh Kulkarni",
                registeredLat = 12.9784,
                registeredLng = 77.6408,
                capturedLat = 12.97845,
                capturedLng = 77.64084,
                distanceMeters = 7.1,
                geofenceRadiusMeters = 50.0,
                accuracyMeters = 8.4f,
                accuracyThresholdMeters = 20.0f,
                isMockDetected = false,
                result = GpsVerificationResult.VERIFIED.name,
                reason = "Live camera capture verified 7.1m from registered coordinates (accuracy ±8.4m).",
                createdAt = now - 6 * day
            )
        )
        db.verificationDao().insertGpsLog(
            GpsVerificationLogEntity(
                propertyId = p6,
                userId = ownerId,
                userName = "Rajesh Kulkarni",
                registeredLat = 12.9279,
                registeredLng = 77.5838,
                capturedLat = 12.9301,
                capturedLng = 77.5852,
                distanceMeters = 287.4,
                geofenceRadiusMeters = 50.0,
                accuracyMeters = 12.0f,
                accuracyThresholdMeters = 20.0f,
                isMockDetected = false,
                result = GpsVerificationResult.REJECTED_OUTSIDE_GEOFENCE.name,
                reason = "Outside property geofence: 287.4m away (permitted radius: 50m). Upload blocked.",
                createdAt = now - 7 * 3600_000L
            )
        )
        db.verificationDao().insertDocument(
            PropertyDocumentEntity(
                propertyId = p1,
                uploaderId = ownerId,
                documentType = DocumentType.OWNERSHIP_DEED.name,
                fileName = "indiranagar_sale_deed_2022.pdf",
                mimeType = "application/pdf",
                fileSizeBytes = 1_420_000L,
                documentUri = "secure://docs/p1_sale_deed.pdf",
                verificationStatus = DocumentVerificationStatus.APPROVED.name,
                reviewedByAdminName = "Vikram Rao (Admin)",
                reviewNote = "Owner name matches Khata extract.",
                createdAt = now - 6 * day
            )
        )
        db.verificationDao().insertDocument(
            PropertyDocumentEntity(
                propertyId = p6,
                uploaderId = ownerId,
                documentType = DocumentType.PROPERTY_REGISTRATION.name,
                fileName = "jayanagar_khata_certificate.pdf",
                mimeType = "application/pdf",
                fileSizeBytes = 980_000L,
                documentUri = "secure://docs/p6_khata.pdf",
                verificationStatus = DocumentVerificationStatus.PENDING.name,
                createdAt = now - 8 * 3600_000L
            )
        )

        // Seed Favourites, Enquiries, Visits, Approval History, Notifications, Reports, Logs, Settings
        db.interactionDao().insertFavourite(FavouriteEntity(userId = tenantId, propertyId = p1))
        db.interactionDao().insertFavourite(FavouriteEntity(userId = buyerId, propertyId = p3))
        db.interactionDao().insertEnquiry(
            EnquiryEntity(
                propertyId = p1,
                senderId = tenantId,
                ownerId = ownerId,
                message = "Hi Rajesh, is the 3BHK available for a family of 3 starting next month?",
                ownerReply = "Yes Aarav! EV 15A point is installed in slot B-14. Feel free to schedule a visit.",
                status = EnquiryStatus.REPLIED.name,
                createdAt = now - 2 * day
            )
        )
        db.interactionDao().insertVisit(
            VisitScheduleEntity(
                propertyId = p1,
                visitorId = tenantId,
                ownerId = ownerId,
                visitDate = "Sat, 14 Dec",
                timeSlot = "11:00 AM - 12:00 PM",
                notes = "Inspecting kitchen and EV parking.",
                status = VisitStatus.CONFIRMED.name,
                createdAt = now - day
            )
        )
        db.adminDao().insertApprovalHistory(
            ApprovalHistoryEntity(
                propertyId = p1,
                adminId = adminId,
                adminName = "Vikram Rao (Admin)",
                previousStatus = PropertyStatus.PENDING_APPROVAL.name,
                newStatus = PropertyStatus.APPROVED.name,
                decisionNote = "GPS photos verified within 7.1m, ownership deed approved.",
                createdAt = now - 5 * day
            )
        )
        db.interactionDao().insertNotification(
            NotificationEntity(
                userId = adminId,
                title = "2 Properties Pending Verification",
                body = "Review Jayanagar (GPS retry needed) and Indiranagar (possible duplicate).",
                type = NotificationType.SYSTEM.name,
                relatedPropertyId = p6,
                createdAt = now - 3 * 3600_000L
            )
        )
        db.adminDao().insertReport(
            PropertyReportEntity(
                propertyId = p2,
                reporterId = tenantId,
                reasonCategory = "Deposit Discrepancy",
                details = "Requested admin review of maintenance fee disclosure.",
                status = ReportStatus.OPEN.name,
                createdAt = now - 12 * 3600_000L
            )
        )
        db.adminDao().insertActivityLog(
            AdminActivityLogEntity(
                adminId = adminId,
                adminName = "Vikram Rao (Admin)",
                actionType = "APPROVE_PROPERTY",
                targetType = "PROPERTY",
                targetId = p1,
                summary = "Approved 'Sunlit 3BHK Corner Residence in Indiranagar' after GPS & document verification.",
                createdAt = now - 5 * day
            )
        )

        db.adminDao().upsertSetting(SystemSettingEntity(KEY_EXPIRY_DAYS, "90"))
        db.adminDao().upsertSetting(SystemSettingEntity(KEY_DUPLICATE_RADIUS_M, "250"))
        db.adminDao().upsertSetting(SystemSettingEntity(KEY_REAPPROVAL_ON_EDIT, "true"))
        db.adminDao().upsertSetting(SystemSettingEntity(KEY_GEOFENCE_RADIUS_M, "50"))
        db.adminDao().upsertSetting(SystemSettingEntity(KEY_GPS_ACCURACY_THRESHOLD_M, "20"))
        db.adminDao().upsertSetting(SystemSettingEntity(KEY_BACKEND_URL, "http://10.0.2.2:8080/api/v1/"))
    }
}
