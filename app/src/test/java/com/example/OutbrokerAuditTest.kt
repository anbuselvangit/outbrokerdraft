package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.OutbrokerDatabase
import com.example.data.local.SessionManager
import com.example.data.model.DocumentType
import com.example.data.model.DocumentVerificationStatus
import com.example.data.model.GpsVerificationResult
import com.example.data.model.ListingPurpose
import com.example.data.model.PhotoVerificationStatus
import com.example.data.model.PropertyEntity
import com.example.data.model.PropertyStatus
import com.example.data.model.UserRole
import com.example.data.repository.DeviceGpsReading
import com.example.data.repository.OutbrokerRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class OutbrokerAuditTest {

    private lateinit var context: Context
    private lateinit var db: OutbrokerDatabase
    private lateinit var repo: OutbrokerRepository

    @Before
    fun setUp() = runBlocking {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, OutbrokerDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repo = OutbrokerRepository(db, SessionManager(context))
        repo.initializeDatabase()
    }

    @After
    fun tearDown() {
        db.close()
    }

    private suspend fun ownerUser() = db.userDao().getUserByEmail("owner@outbroker.in")!!
    private suspend fun adminUser() = db.userDao().getUserByEmail("admin@outbroker.in")!!
    private suspend fun tenantUser() = db.userDao().getUserByEmail("tenant@outbroker.in")!!

    private fun sampleDraft(ownerId: Long): PropertyEntity = PropertyEntity(
        ownerId = ownerId,
        title = "Audit Verified 2BHK Indiranagar",
        description = "Direct owner flat near Indiranagar metro station.",
        purpose = ListingPurpose.RENT.name,
        propertyType = "APARTMENT",
        priceAmount = 42000L,
        depositAmount = 150000L,
        bhk = 2,
        bathrooms = 2,
        areaSqft = 1220,
        furnishing = "SEMI_FURNISHED",
        availabilityDate = "Immediate",
        city = "Bengaluru",
        locality = "Indiranagar",
        address = "100 Feet Road, Indiranagar",
        latitude = 12.971600,
        longitude = 77.594600,
        geofenceRadiusMeters = 50.0
    )

    @Test
    fun test01_gpsPhotoInsideGeofencePassesAndMarksPropertyLocationVerified() = runBlocking {
        val owner = ownerUser()
        val propId = repo.submitNewProperty(owner, sampleDraft(owner.id), listOf("drawable:apartment"), listOf("Lift")).getOrThrow()

        // ~12 meters north of registered coordinate, ±8m accuracy, non-mock
        val reading = DeviceGpsReading(
            latitude = 12.971710,
            longitude = 77.594600,
            accuracyMeters = 8.0f,
            isMock = false
        )
        val eval = repo.verifyAndSaveLivePropertyPhoto(
            actor = owner,
            propertyId = propId,
            imageRef = "content://com.aistudio.outbroker.rqvknm.fileprovider/verified_photos/live_1.jpg",
            captureNonce = "sha256_unique_capture_001",
            permissionGranted = true,
            gpsReading = reading
        )

        assertTrue("Expected GPS inside 50m geofence to pass", eval.passed)
        assertEquals(GpsVerificationResult.VERIFIED, eval.result)
        assertNotNull(eval.distanceMeters)
        assertTrue(eval.distanceMeters!! < 50.0)

        val updatedProp = db.propertyDao().getPropertyById(propId)!!
        assertTrue(updatedProp.locationVerified)

        val images = db.propertyDao().getImagesForProperty(propId)
        assertTrue(images.any { it.captureNonce == "sha256_unique_capture_001" && it.verificationEnum == PhotoVerificationStatus.VERIFIED })

        val logs = db.verificationDao().observeAllGpsLogs().first().filter { it.propertyId == propId }
        assertEquals(1, logs.size)
        assertEquals(GpsVerificationResult.VERIFIED, logs.first().resultEnum)
    }

    @Test
    fun test02_gpsPhotoOutsideGeofenceIsRejectedAndNotSavedAsVerifiedPhoto() = runBlocking {
        val owner = ownerUser()
        val propId = repo.submitNewProperty(owner, sampleDraft(owner.id), listOf("drawable:apartment"), listOf("Lift")).getOrThrow()

        // ~155 meters away from registered coordinate
        val farReading = DeviceGpsReading(
            latitude = 12.973000,
            longitude = 77.594600,
            accuracyMeters = 7.0f,
            isMock = false
        )
        val eval = repo.verifyAndSaveLivePropertyPhoto(
            actor = owner,
            propertyId = propId,
            imageRef = "content://camera/rejected_far.jpg",
            captureNonce = "sha256_far_002",
            permissionGranted = true,
            gpsReading = farReading
        )

        assertFalse(eval.passed)
        assertEquals(GpsVerificationResult.REJECTED_OUTSIDE_GEOFENCE, eval.result)
        assertFalse(db.propertyDao().getPropertyById(propId)!!.locationVerified)
        assertFalse(db.propertyDao().getImagesForProperty(propId).any { it.captureNonce == "sha256_far_002" })

        val logs = db.verificationDao().observeAllGpsLogs().first().filter { it.propertyId == propId }
        assertEquals(1, logs.size)
        assertEquals(GpsVerificationResult.REJECTED_OUTSIDE_GEOFENCE, logs.first().resultEnum)
    }

    @Test
    fun test03_inaccurateGpsSignalIsRejected() = runBlocking {
        val owner = ownerUser()
        val propId = repo.submitNewProperty(owner, sampleDraft(owner.id), emptyList(), emptyList()).getOrThrow()

        val poorAccReading = DeviceGpsReading(
            latitude = 12.971605,
            longitude = 77.594605,
            accuracyMeters = 38.0f, // > 20m configured threshold
            isMock = false
        )
        val eval = repo.verifyAndSaveLivePropertyPhoto(
            actor = owner,
            propertyId = propId,
            imageRef = "content://camera/poor_acc.jpg",
            captureNonce = "sha256_poor_acc_003",
            permissionGranted = true,
            gpsReading = poorAccReading
        )

        assertFalse(eval.passed)
        assertEquals(GpsVerificationResult.REJECTED_POOR_ACCURACY, eval.result)
    }

    @Test
    fun test04_mockGpsLocationIsRejected() = runBlocking {
        val owner = ownerUser()
        val propId = repo.submitNewProperty(owner, sampleDraft(owner.id), emptyList(), emptyList()).getOrThrow()

        val mockReading = DeviceGpsReading(
            latitude = 12.971600,
            longitude = 77.594600,
            accuracyMeters = 5.0f,
            isMock = true
        )
        val eval = repo.verifyAndSaveLivePropertyPhoto(
            actor = owner,
            propertyId = propId,
            imageRef = "content://camera/mock.jpg",
            captureNonce = "sha256_mock_004",
            permissionGranted = true,
            gpsReading = mockReading
        )

        assertFalse(eval.passed)
        assertEquals(GpsVerificationResult.REJECTED_MOCK_GPS, eval.result)
    }

    @Test
    fun test05_deniedLocationPermissionIsRejectedAndLogged() = runBlocking {
        val owner = ownerUser()
        val propId = repo.submitNewProperty(owner, sampleDraft(owner.id), emptyList(), emptyList()).getOrThrow()

        val eval = repo.verifyAndSaveLivePropertyPhoto(
            actor = owner,
            propertyId = propId,
            imageRef = "content://camera/no_perm.jpg",
            captureNonce = "sha256_no_perm_005",
            permissionGranted = false,
            gpsReading = null
        )

        assertFalse(eval.passed)
        assertEquals(GpsVerificationResult.REJECTED_PERMISSION_DENIED, eval.result)
        val logs = db.verificationDao().observeAllGpsLogs().first().filter { it.propertyId == propId }
        assertEquals(GpsVerificationResult.REJECTED_PERMISSION_DENIED, logs.first().resultEnum)
    }

    @Test
    fun test06_suspiciousRapidLocationJumpIsBlocked() = runBlocking {
        val owner = ownerUser()
        val propId = repo.submitNewProperty(owner, sampleDraft(owner.id), emptyList(), emptyList()).getOrThrow()
        val now = System.currentTimeMillis()

        // First attempt 10 km away 10 seconds ago
        repo.verifyAndSaveLivePropertyPhoto(
            actor = owner,
            propertyId = propId,
            imageRef = null,
            captureNonce = null,
            permissionGranted = true,
            gpsReading = DeviceGpsReading(12.880000, 77.594600, 8.0f, false, now - 10_000L)
        )

        // Second attempt immediately at the property (10 km jump in ~10s => ~1000 m/s >> 45 m/s)
        val jumpEval = repo.verifyAndSaveLivePropertyPhoto(
            actor = owner,
            propertyId = propId,
            imageRef = "content://camera/jump.jpg",
            captureNonce = "sha256_jump_006",
            permissionGranted = true,
            gpsReading = DeviceGpsReading(12.971600, 77.594600, 6.0f, false, now)
        )

        assertFalse(jumpEval.passed)
        assertEquals(GpsVerificationResult.REJECTED_SUSPICIOUS_JUMP, jumpEval.result)
    }

    @Test
    fun test07_reusedPhotoHashIsRejected() = runBlocking {
        val owner = ownerUser()
        val propId = repo.submitNewProperty(owner, sampleDraft(owner.id), emptyList(), emptyList()).getOrThrow()
        val reading = DeviceGpsReading(12.971610, 77.594600, 6.0f, false)

        val first = repo.verifyAndSaveLivePropertyPhoto(owner, propId, "content://camera/p1.jpg", "sha256_dup_hash", true, reading)
        assertTrue(first.passed)

        val replay = repo.verifyAndSaveLivePropertyPhoto(owner, propId, "content://camera/p1_copy.jpg", "sha256_dup_hash", true, reading)
        assertFalse(replay.passed)
        assertEquals(GpsVerificationResult.REJECTED_REUSED_PHOTO, replay.result)
    }

    @Test
    fun test08_draftAndPendingPropertiesStayHiddenAndClientCannotSelfApprove() = runBlocking {
        val owner = ownerUser()
        val admin = adminUser()

        val propId = repo.submitNewProperty(owner, sampleDraft(owner.id), emptyList(), emptyList(), saveAsDraft = true).getOrThrow()
        assertEquals(PropertyStatus.DRAFT, db.propertyDao().getPropertyById(propId)!!.statusEnum)
        assertFalse(db.propertyDao().observeAllApprovedProperties().first().any { it.id == propId })

        val draftEntity = db.propertyDao().getPropertyById(propId)!!
        repo.editProperty(owner, draftEntity, listOf("drawable:apartment"), listOf("Lift"), submitFromDraft = true).getOrThrow()
        assertEquals(PropertyStatus.PENDING_APPROVAL, db.propertyDao().getPropertyById(propId)!!.statusEnum)
        assertFalse(db.propertyDao().observeAllApprovedProperties().first().any { it.id == propId })

        // C2: Local Android client must NEVER be able to approve a property (even with a spoofed Admin entity)
        val localApprove = repo.adminDecideProperty(admin, propId, PropertyStatus.APPROVED, "Local bypass attempt")
        assertTrue(localApprove.isFailure)
        assertTrue(localApprove.exceptionOrNull() is SecurityException)
        assertEquals(PropertyStatus.PENDING_APPROVAL, db.propertyDao().getPropertyById(propId)!!.statusEnum)
        assertFalse(db.propertyDao().observeAllApprovedProperties().first().any { it.id == propId })
    }

    @Test
    fun test09_clientSideApprovalRejectionAndChangesAreBlockedByServerAuthority() = runBlocking {
        val owner = ownerUser()
        val tenant = tenantUser()
        val admin = adminUser()
        val propId = repo.submitNewProperty(owner, sampleDraft(owner.id), emptyList(), emptyList()).getOrThrow()

        val nonAdminResult = repo.adminDecideProperty(tenant, propId, PropertyStatus.APPROVED, "Sneaky approve")
        assertTrue(nonAdminResult.isFailure)
        assertTrue(nonAdminResult.exceptionOrNull() is SecurityException)

        val localReject = repo.adminDecideProperty(admin, propId, PropertyStatus.REJECTED, "Local reject attempt")
        assertTrue(localReject.isFailure)
        assertTrue(localReject.exceptionOrNull() is SecurityException)

        val localChanges = repo.adminDecideProperty(admin, propId, PropertyStatus.CHANGES_REQUESTED, "Local change request")
        assertTrue(localChanges.isFailure)
        assertTrue(localChanges.exceptionOrNull() is SecurityException)

        // Property must remain strictly PENDING_APPROVAL until Spring Boot Admin Web approves it
        val unchanged = db.propertyDao().getPropertyById(propId)!!
        assertEquals(PropertyStatus.PENDING_APPROVAL, unchanged.statusEnum)
        assertFalse(db.propertyDao().observeAllApprovedProperties().first().any { it.id == propId })
    }

    @Test
    fun test10_criticalEditTriggersReapprovalAndLogsLocationHistory() = runBlocking {
        val owner = ownerUser()
        val propId = repo.submitNewProperty(owner, sampleDraft(owner.id), emptyList(), emptyList()).getOrThrow()

        // Simulate a backend-synced APPROVED listing in local cache
        val submitted = db.propertyDao().getPropertyById(propId)!!
        db.propertyDao().updateProperty(submitted.copy(status = PropertyStatus.APPROVED.name, verifiedBadge = true))

        val approved = db.propertyDao().getPropertyById(propId)!!
        val edited = approved.copy(priceAmount = 55000L, latitude = 12.975000)
        val reapprovalTriggered = repo.editProperty(owner, edited, listOf("drawable:apartment"), listOf("Lift")).getOrThrow()

        assertTrue(reapprovalTriggered)
        val reloaded = db.propertyDao().getPropertyById(propId)!!
        assertEquals(PropertyStatus.PENDING_APPROVAL, reloaded.statusEnum)
        assertFalse(reloaded.locationVerified)

        val history = db.verificationDao().observeAllLocationHistory().first().filter { it.propertyId == propId }
        assertEquals(2, history.size) // initial + modified coordinates
    }

    @Test
    fun test11_privateDocumentValidationAccessControlAndServerOnlyVerification() = runBlocking {
        val owner = ownerUser()
        val tenant = tenantUser()
        val admin = adminUser()
        val propId = repo.submitNewProperty(owner, sampleDraft(owner.id), emptyList(), emptyList()).getOrThrow()

        // Invalid MIME rejected
        val badMime = repo.uploadPropertyDocument(owner, propId, DocumentType.OWNERSHIP_DEED, "malware.exe", "application/x-msdownload", 1024L, "content://doc/bad")
        assertTrue(badMime.isFailure)

        // Oversized (> 5 MB) rejected
        val tooBig = repo.uploadPropertyDocument(owner, propId, DocumentType.OWNERSHIP_DEED, "huge.pdf", "application/pdf", 6L * 1024L * 1024L, "content://doc/huge")
        assertTrue(tooBig.isFailure)

        // Valid PDF accepted
        val docId = repo.uploadPropertyDocument(owner, propId, DocumentType.OWNERSHIP_DEED, "title_deed.pdf", "application/pdf", 512_000L, "content://doc/deed.pdf").getOrThrow()

        // Tenant blocked from accessing private documents (RBAC)
        val tenantAccess = repo.getPrivateDocumentsAuthorized(tenant, propId)
        assertTrue(tenantAccess.isFailure)
        assertTrue(tenantAccess.exceptionOrNull() is SecurityException)

        // Owner allowed to read their own uploaded document metadata
        assertEquals(1, repo.getPrivateDocumentsAuthorized(owner, propId).getOrThrow().size)

        // C2: Android client cannot locally mark a document verified — backend Admin Web Dashboard only
        val localDocVerify = repo.adminVerifyDocument(admin, docId, DocumentVerificationStatus.APPROVED, "Local bypass")
        assertTrue(localDocVerify.isFailure)
        assertTrue(localDocVerify.exceptionOrNull() is SecurityException)
        assertEquals(DocumentVerificationStatus.PENDING, db.verificationDao().getDocumentById(docId)!!.statusEnum)
    }

    @Test
    fun test12_registrationDuplicateCheckSuspendBlockAndPasswordReset() = runBlocking {
        val admin = adminUser()

        val reg = repo.registerUser("Priya Nair", "priya.audit@outbroker.in", "9876543210", "SecurePass1", UserRole.BUYER, "Bengaluru")
        assertTrue(reg.isSuccess)
        val user = reg.getOrThrow()

        // Duplicate email blocked
        val dup = repo.registerUser("Priya Copy", "priya.audit@outbroker.in", "9876543211", "SecurePass1", UserRole.BUYER, "Bengaluru")
        assertTrue(dup.isFailure)

        // Self-registration as Admin blocked
        val selfAdmin = repo.registerUser("Hacker", "fakeadmin@outbroker.in", "9876543212", "SecurePass1", UserRole.ADMIN, "Bengaluru")
        assertTrue(selfAdmin.isFailure)

        // Password reset updates credentials
        repo.resetPassword("priya.audit@outbroker.in", "NewStrongPass2").getOrThrow()
        assertTrue(repo.login("priya.audit@outbroker.in", "SecurePass1").isFailure)
        assertTrue(repo.login("priya.audit@outbroker.in", "NewStrongPass2").isSuccess)

        // Local client cannot toggle user suspension; backend sync enforces SUSPENDED status
        assertTrue(repo.adminToggleUserStatus(admin, user.id, "Local bypass").isFailure)
        db.userDao().updateUserStatus(user.id, "SUSPENDED")
        assertTrue(repo.login("priya.audit@outbroker.in", "NewStrongPass2").isFailure)
    }
}
