package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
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
import kotlinx.coroutines.flow.Flow

@Dao
interface UserDao {
    @Query("SELECT * FROM users ORDER BY created_at DESC")
    fun observeAllUsers(): Flow<List<UserEntity>>

    @Query("SELECT * FROM users WHERE id = :id LIMIT 1")
    fun observeUserById(id: Long): Flow<UserEntity?>

    @Query("SELECT * FROM users WHERE id = :id LIMIT 1")
    suspend fun getUserById(id: Long): UserEntity?

    @Query("SELECT * FROM users WHERE LOWER(email) = LOWER(:email) LIMIT 1")
    suspend fun getUserByEmail(email: String): UserEntity?

    @Query("SELECT * FROM users WHERE role = 'ADMIN' AND status = 'ACTIVE'")
    suspend fun getActiveAdmins(): List<UserEntity>

    @Query("SELECT COUNT(*) FROM users")
    suspend fun getUserCount(): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertUser(user: UserEntity): Long

    @Update
    suspend fun updateUser(user: UserEntity)

    @Query("UPDATE users SET status = :status WHERE id = :userId")
    suspend fun updateUserStatus(userId: Long, status: String)

    @Query("UPDATE users SET password_hash = :passwordHash WHERE id = :userId")
    suspend fun updateUserPasswordHash(userId: Long, passwordHash: String)
}

@Dao
interface PropertyDao {
    // Public search strictly enforces status = 'APPROVED' at the SQL layer
    @Query("SELECT * FROM properties WHERE status = 'APPROVED' AND purpose = :purpose ORDER BY updated_at DESC")
    fun observeApprovedPropertiesByPurpose(purpose: String): Flow<List<PropertyEntity>>

    @Query("SELECT * FROM properties WHERE status = 'APPROVED' ORDER BY updated_at DESC")
    fun observeAllApprovedProperties(): Flow<List<PropertyEntity>>

    @Query("SELECT * FROM properties WHERE owner_id = :ownerId ORDER BY updated_at DESC")
    fun observeOwnerProperties(ownerId: Long): Flow<List<PropertyEntity>>

    @Query("SELECT * FROM properties ORDER BY updated_at DESC")
    fun observeAllPropertiesForAdmin(): Flow<List<PropertyEntity>>

    @Query("SELECT * FROM properties WHERE id = :id LIMIT 1")
    suspend fun getPropertyById(id: Long): PropertyEntity?

    @Query("SELECT * FROM properties WHERE remote_property_id = :remoteId LIMIT 1")
    suspend fun getPropertyByRemoteId(remoteId: Long): PropertyEntity?

    @Query("SELECT * FROM properties WHERE client_submission_id = :submissionId LIMIT 1")
    suspend fun getPropertyByClientSubmissionId(submissionId: String): PropertyEntity?

    @Query("SELECT * FROM properties WHERE owner_id = :ownerId AND remote_property_id IS NULL AND status != 'DRAFT' AND status != 'DELETED'")
    suspend fun getUnsyncedSubmissionsForOwner(ownerId: Long): List<PropertyEntity>

    @Query("SELECT * FROM properties")
    suspend fun getAllPropertiesSnapshot(): List<PropertyEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertProperty(property: PropertyEntity): Long

    @Update
    suspend fun updateProperty(property: PropertyEntity)

    @Query("DELETE FROM properties WHERE id = :propertyId")
    suspend fun deletePropertyById(propertyId: Long)

    // Images
    @Query("SELECT * FROM property_images ORDER BY sort_order ASC")
    fun observeAllImages(): Flow<List<PropertyImageEntity>>

    @Query("SELECT * FROM property_images WHERE property_id = :propertyId ORDER BY sort_order ASC")
    suspend fun getImagesForProperty(propertyId: Long): List<PropertyImageEntity>

    @Query("SELECT EXISTS(SELECT 1 FROM property_images WHERE capture_nonce = :nonce)")
    suspend fun isCaptureNonceUsed(nonce: String): Boolean

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertImage(image: PropertyImageEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertImages(images: List<PropertyImageEntity>)

    @Query("DELETE FROM property_images WHERE property_id = :propertyId")
    suspend fun deleteImagesForProperty(propertyId: Long)

    // Amenities
    @Query("SELECT * FROM property_amenities")
    fun observeAllAmenities(): Flow<List<PropertyAmenityEntity>>

    @Query("SELECT * FROM property_amenities WHERE property_id = :propertyId")
    suspend fun getAmenitiesForProperty(propertyId: Long): List<PropertyAmenityEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAmenities(amenities: List<PropertyAmenityEntity>)

    @Query("DELETE FROM property_amenities WHERE property_id = :propertyId")
    suspend fun deleteAmenitiesForProperty(propertyId: Long)
}

@Dao
interface VerificationDao {
    // Immutable GPS Verification Logs (insert & read only — no update/delete exposed)
    @Query("SELECT * FROM gps_verification_logs ORDER BY created_at DESC")
    fun observeAllGpsLogs(): Flow<List<GpsVerificationLogEntity>>

    @Query("SELECT * FROM gps_verification_logs WHERE property_id = :propertyId ORDER BY created_at DESC")
    fun observeGpsLogsForProperty(propertyId: Long): Flow<List<GpsVerificationLogEntity>>

    @Query("SELECT * FROM gps_verification_logs WHERE user_id = :userId ORDER BY created_at DESC LIMIT 5")
    suspend fun getRecentGpsLogsForUser(userId: Long): List<GpsVerificationLogEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertGpsLog(log: GpsVerificationLogEntity): Long

    // Location Modification History
    @Query("SELECT * FROM property_location_history ORDER BY created_at DESC")
    fun observeAllLocationHistory(): Flow<List<PropertyLocationHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertLocationHistory(history: PropertyLocationHistoryEntity): Long

    // Private Property Verification Documents
    @Query("SELECT * FROM property_documents ORDER BY created_at DESC")
    fun observeAllDocuments(): Flow<List<PropertyDocumentEntity>>

    @Query("SELECT * FROM property_documents WHERE property_id = :propertyId ORDER BY created_at DESC")
    suspend fun getDocumentsForProperty(propertyId: Long): List<PropertyDocumentEntity>

    @Query("SELECT * FROM property_documents WHERE id = :docId LIMIT 1")
    suspend fun getDocumentById(docId: Long): PropertyDocumentEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDocument(doc: PropertyDocumentEntity): Long

    @Query("UPDATE property_documents SET verification_status = :status, reviewed_by_admin_name = :adminName, review_note = :note WHERE id = :docId")
    suspend fun updateDocumentVerification(docId: Long, status: String, adminName: String, note: String)
}

@Dao
interface InteractionDao {
    // Favourites
    @Query("SELECT property_id FROM favourites WHERE user_id = :userId")
    fun observeFavouritePropertyIds(userId: Long): Flow<List<Long>>

    @Query("SELECT EXISTS(SELECT 1 FROM favourites WHERE user_id = :userId AND property_id = :propertyId)")
    suspend fun isFavourited(userId: Long, propertyId: Long): Boolean

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertFavourite(fav: FavouriteEntity)

    @Query("DELETE FROM favourites WHERE user_id = :userId AND property_id = :propertyId")
    suspend fun deleteFavourite(userId: Long, propertyId: Long)

    // Enquiries
    @Query("SELECT * FROM enquiries ORDER BY created_at DESC")
    fun observeAllEnquiries(): Flow<List<EnquiryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEnquiry(enquiry: EnquiryEntity): Long

    @Query("UPDATE enquiries SET owner_reply = :reply, status = :status WHERE id = :enquiryId")
    suspend fun replyToEnquiry(enquiryId: Long, reply: String, status: String)

    // Visit Schedules
    @Query("SELECT * FROM visit_schedules ORDER BY created_at DESC")
    fun observeAllVisits(): Flow<List<VisitScheduleEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertVisit(visit: VisitScheduleEntity): Long

    @Query("UPDATE visit_schedules SET status = :status WHERE id = :visitId")
    suspend fun updateVisitStatus(visitId: Long, status: String)

    // Notifications
    @Query("SELECT * FROM notifications WHERE user_id = :userId ORDER BY created_at DESC")
    fun observeUserNotifications(userId: Long): Flow<List<NotificationEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertNotification(notification: NotificationEntity): Long

    @Query("UPDATE notifications SET is_read = 1 WHERE id = :notificationId")
    suspend fun markNotificationRead(notificationId: Long)

    @Query("UPDATE notifications SET is_read = 1 WHERE user_id = :userId")
    suspend fun markAllNotificationsRead(userId: Long)
}

@Dao
interface AdminDao {
    @Query("SELECT * FROM property_approval_history ORDER BY created_at DESC")
    fun observeAllApprovalHistory(): Flow<List<ApprovalHistoryEntity>>

    @Query("SELECT * FROM property_approval_history WHERE property_id = :propertyId ORDER BY created_at DESC")
    fun observeApprovalHistoryForProperty(propertyId: Long): Flow<List<ApprovalHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertApprovalHistory(history: ApprovalHistoryEntity): Long

    @Query("SELECT * FROM property_reports ORDER BY created_at DESC")
    fun observeAllReports(): Flow<List<PropertyReportEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertReport(report: PropertyReportEntity): Long

    @Query("UPDATE property_reports SET status = :status, handled_by_admin_id = :adminId, resolution_note = :note WHERE id = :reportId")
    suspend fun resolveReport(reportId: Long, status: String, adminId: Long, note: String)

    @Query("SELECT * FROM admin_activity_logs ORDER BY created_at DESC")
    fun observeActivityLogs(): Flow<List<AdminActivityLogEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertActivityLog(log: AdminActivityLogEntity): Long

    @Query("SELECT * FROM system_settings")
    fun observeSettings(): Flow<List<SystemSettingEntity>>

    @Query("SELECT * FROM system_settings WHERE `key` = :key LIMIT 1")
    suspend fun getSetting(key: String): SystemSettingEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSetting(setting: SystemSettingEntity)
}

@Dao
interface BlueprintDao {
    @Query("SELECT * FROM blueprint_progress")
    fun observeProgress(): Flow<List<BlueprintProgressEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProgress(entity: BlueprintProgressEntity)
}
