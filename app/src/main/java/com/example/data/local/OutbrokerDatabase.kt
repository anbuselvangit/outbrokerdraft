package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.example.data.model.AdminActivityLogEntity
import com.example.data.model.ApprovalHistoryEntity
import com.example.data.model.BlueprintProgressEntity
import com.example.data.model.EnquiryEntity
import com.example.data.model.FavouriteEntity
import com.example.data.model.GpsVerificationLogEntity
import com.example.data.model.NotificationEntity
import com.example.data.model.PropertyAmenityEntity
import com.example.data.model.PropertyDocumentEntity
import com.example.data.model.PropertyEntity
import com.example.data.model.PropertyImageEntity
import com.example.data.model.PropertyLocationHistoryEntity
import com.example.data.model.PropertyReportEntity
import com.example.data.model.SystemSettingEntity
import com.example.data.model.UserEntity
import com.example.data.model.VisitScheduleEntity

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
    version = 4,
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

/**
 * Initializes non-credential default platform settings only.
 * Demo user accounts, shared passwords, and pre-seeded listings have been removed completely;
 * customer authentication and listings come exclusively from the Spring Boot backend.
 */
object DatabaseSeeder {
    const val KEY_EXPIRY_DAYS = "listing_expiry_days"
    const val KEY_DUPLICATE_RADIUS_M = "duplicate_detection_radius_meters"
    const val KEY_REAPPROVAL_ON_EDIT = "require_reapproval_on_critical_edit"
    const val KEY_BACKEND_URL = "spring_boot_backend_base_url"
    const val KEY_GEOFENCE_RADIUS_M = "default_geofence_radius_meters"
    const val KEY_GPS_ACCURACY_THRESHOLD_M = "max_gps_accuracy_threshold_meters"

    suspend fun seedIfEmpty(db: OutbrokerDatabase) {
        if (db.adminDao().getSetting(KEY_BACKEND_URL) != null) return

        db.adminDao().upsertSetting(SystemSettingEntity(KEY_EXPIRY_DAYS, "90"))
        db.adminDao().upsertSetting(SystemSettingEntity(KEY_DUPLICATE_RADIUS_M, "250"))
        db.adminDao().upsertSetting(SystemSettingEntity(KEY_REAPPROVAL_ON_EDIT, "true"))
        db.adminDao().upsertSetting(SystemSettingEntity(KEY_GEOFENCE_RADIUS_M, "50"))
        db.adminDao().upsertSetting(SystemSettingEntity(KEY_GPS_ACCURACY_THRESHOLD_M, "20"))
        db.adminDao().upsertSetting(SystemSettingEntity(KEY_BACKEND_URL, "http://10.0.2.2:8080/api/v1/"))
    }
}
