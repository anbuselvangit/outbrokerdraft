package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.OutbrokerDatabase
import com.example.data.local.SessionManager
import com.example.data.local.TinkAeadTokenEncryptor
import com.example.data.model.ListingPurpose
import com.example.data.model.PropertyEntity
import com.example.data.model.PropertyImageEntity
import com.example.data.model.PropertyStatus
import com.example.data.model.UserRole
import com.example.data.repository.OutbrokerRepository
import com.example.ui.screens.AuthGatewayScreen
import com.example.ui.theme.OutbrokerTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-xxhdpi")
class DevSignInAndHousePhotoFlowTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var db: OutbrokerDatabase
    private lateinit var sessionManager: SessionManager
    private lateinit var repo: OutbrokerRepository

    @Before
    fun setUp() = runBlocking {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, OutbrokerDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        sessionManager = SessionManager(context, TinkAeadTokenEncryptor.forInMemoryTesting())
        sessionManager.clearSession()
        repo = OutbrokerRepository(db, sessionManager, context)
    }

    @After
    fun tearDown() = runBlocking {
        sessionManager.clearSession()
        db.close()
    }

    @Test
    fun testA_authGatewayShowsDebugDummySignInWithCustomerRolesOnlyAndNoAdminChip() {
        var capturedEmail = ""
        var capturedPassword = ""
        var capturedRole: UserRole? = null

        composeRule.setContent {
            OutbrokerTheme {
                AuthGatewayScreen(
                    onLogin = { _, _, _ -> },
                    onRegister = { _, _, _, _, _, _, _ -> },
                    onOpenForgotPassword = {},
                    onOpenBlueprint = {},
                    onDevDummyLogin = { email, password, role, _ ->
                        capturedEmail = email
                        capturedPassword = password
                        capturedRole = role
                    }
                )
            }
        }
        composeRule.waitForIdle()

        // Admin role must NEVER appear in customer Dummy Sign In chips
        composeRule.onNodeWithTag("dev_role_chip_admin").assertDoesNotExist()
        composeRule.onNodeWithTag("dev_role_chip_owner").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("dev_role_chip_buyer").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("dev_role_chip_tenant").performScrollTo().assertIsDisplayed()

        composeRule.onNodeWithTag("login_email_input").performScrollTo().performTextInput("random.tester@dev.local")
        composeRule.onNodeWithTag("login_password_input").performScrollTo().performTextInput("any-pass-123")
        composeRule.onNodeWithTag("dev_role_chip_buyer").performScrollTo().performClick()
        composeRule.onNodeWithTag("dev_dummy_sign_in_button").performScrollTo().performClick()
        composeRule.waitForIdle()

        assertEquals("random.tester@dev.local", capturedEmail)
        assertEquals("any-pass-123", capturedPassword)
        assertEquals(UserRole.BUYER, capturedRole)
    }

    @Test
    fun testRoleSeparation_devLoginWithBackendRejectsAdminBeforeNetworkCall() = runBlocking {
        val result = repo.devLoginWithBackend("admin@outbroker.in", "anypass", UserRole.ADMIN)
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is SecurityException)
    }

    @Test
    fun testQuickTest1LoginWorksInDebugBuilds() = runBlocking {
        // Point to an unreachable local port so test verifies offline preview fallback cleanly
        sessionManager.saveBackendBaseUrl("http://127.0.0.1:1/api/v1/")
        val result = repo.loginWithBackend("test 1", "123456")
        assertTrue("test 1 / 123456 should sign in cleanly in debug builds", result.isSuccess)
        val user = result.getOrNull()!!.user
        assertEquals(UserRole.OWNER, user.roleEnum)
        assertEquals("test1@dev.outbroker.local", user.email)
        assertTrue(user.emailVerified)
    }

    @Test
    fun testCAndI_resolveImageUrlAndDiscoverVisibilityGating() = runBlocking {
        assertEquals(
            "http://10.0.2.2:8080/api/v1/properties/55/images/99/content",
            OutbrokerRepository.resolveImageUrl(
                "/api/v1/properties/55/images/99/content",
                "http://10.0.2.2:8080/api/v1/"
            )
        )

        val ownerId = db.userDao().insertUser(
            com.example.data.model.UserEntity(
                fullName = "Dev Test Owner",
                email = "owner.discover.test@dev.local",
                phone = "+919900001122",
                role = UserRole.OWNER.name,
                emailVerified = true
            )
        )

        // Pending property must NEVER appear in public Discover query
        val pendingId = db.propertyDao().insertProperty(
            PropertyEntity(
                ownerId = ownerId,
                title = "Hidden Pending House",
                description = "Pending admin approval",
                purpose = ListingPurpose.RENT.name,
                propertyType = "APARTMENT",
                priceAmount = 32000L,
                depositAmount = 100000L,
                bhk = 2,
                bathrooms = 2,
                areaSqft = 1100,
                furnishing = "SEMI_FURNISHED",
                availabilityDate = "Immediate",
                city = "Bengaluru",
                locality = "Indiranagar",
                address = "100 Feet Road",
                latitude = 12.9716,
                longitude = 77.5946,
                status = PropertyStatus.PENDING_APPROVAL.name,
                remotePropertyId = 55L
            )
        )
        db.propertyDao().insertImages(
            listOf(
                PropertyImageEntity(
                    propertyId = pendingId,
                    uploaderId = ownerId,
                    imageRef = "http://10.0.2.2:8080/api/v1/properties/55/images/99/content",
                    isCover = true,
                    sortOrder = 0
                )
            )
        )

        val beforeApproval = db.propertyDao().observeApprovedPropertiesByPurpose(ListingPurpose.RENT.name).first()
        assertFalse(beforeApproval.any { it.id == pendingId })

        // After Admin approves the property, it appears in Discover with its uploaded house photo URL
        val stored = db.propertyDao().getPropertyById(pendingId)!!
        db.propertyDao().updateProperty(stored.copy(status = PropertyStatus.APPROVED.name, verifiedBadge = true))

        val afterApproval = db.propertyDao().observeApprovedPropertiesByPurpose(ListingPurpose.RENT.name).first()
        assertTrue(afterApproval.any { it.id == pendingId })
        val approvedImages = db.propertyDao().getImagesForProperty(pendingId)
        assertEquals(
            "http://10.0.2.2:8080/api/v1/properties/55/images/99/content",
            approvedImages.first().imageRef
        )
    }

    @Test
    fun testDebugAdminSandboxLoginAndSingleTapApproveFlow() = runBlocking {
        // 1. Owner signs in with 'test 1' / '123456' in offline debug preview and submits a house + photo
        val ownerLogin = repo.loginWithBackend("test 1", "123456")
        assertTrue(ownerLogin.isSuccess)
        val owner = ownerLogin.getOrThrow().user
        assertEquals(UserRole.OWNER, owner.roleEnum)
        assertFalse(sessionManager.isDebugAdminSandbox())

        val submitResult = repo.submitNewProperty(
            actor = owner,
            draft = PropertyEntity(
                ownerId = owner.id,
                title = "Test 1 Sunlit 2BHK",
                description = "Owner test submission in AI Studio emulator",
                purpose = ListingPurpose.RENT.name,
                propertyType = "APARTMENT",
                priceAmount = 28000L,
                depositAmount = 80000L,
                bhk = 2,
                bathrooms = 2,
                areaSqft = 1050,
                furnishing = "SEMI_FURNISHED",
                availabilityDate = "Immediate",
                city = "Bengaluru",
                locality = "HSR Layout",
                address = "27th Main Road",
                latitude = 12.9121,
                longitude = 77.6446
            ),
            imageRefs = listOf("drawable:apartment"),
            amenities = listOf("Parking", "Lift"),
            saveAsDraft = false
        )
        assertTrue(submitResult.isSuccess)
        val propId = submitResult.getOrThrow()

        // Hidden from Marketplace before Admin approves
        val beforeApprove = db.propertyDao().observeApprovedPropertiesByPurpose(ListingPurpose.RENT.name).first()
        assertFalse(beforeApprove.any { it.id == propId })

        // 2. Owner signs out, Admin signs in with 'admin' / '123456'
        repo.logout()
        val adminLogin = repo.loginWithBackend("admin", "123456")
        assertTrue(adminLogin.isSuccess)
        val admin = adminLogin.getOrThrow().user
        assertEquals(UserRole.ADMIN, admin.roleEnum)
        assertTrue(sessionManager.isDebugAdminSandbox())

        // Production server-authority guard MUST remain strictly blocked (403)
        val prodGuard = repo.adminDecideProperty(admin, propId, PropertyStatus.APPROVED, "Should stay blocked")
        assertTrue(prodGuard.isFailure)

        // 3. Single-tap Debug Sandbox Approve publishes listing immediately
        val approveResult = repo.debugSandboxDecideProperty(
            admin = admin,
            propertyId = propId,
            decision = PropertyStatus.APPROVED,
            reasonOrNote = "Approved in emulator sandbox"
        )
        assertTrue(approveResult.isSuccess)

        val published = db.propertyDao().getPropertyById(propId)!!
        assertEquals(PropertyStatus.APPROVED, published.statusEnum)
        assertTrue(published.verifiedBadge)

        val afterApprove = db.propertyDao().observeApprovedPropertiesByPurpose(ListingPurpose.RENT.name).first()
        assertTrue(afterApprove.any { it.id == propId })

        // Owner receives an approval notification
        val ownerNotifications = db.interactionDao().observeUserNotifications(owner.id).first()
        assertTrue(ownerNotifications.any { it.relatedPropertyId == propId && it.title.contains("Approved", ignoreCase = true) })

        // 4. Logout clears the debug admin sandbox flag
        repo.logout()
        assertFalse(sessionManager.isDebugAdminSandbox())

        // 5. Direct one-tap debug sandbox launch also enters ADMIN sandbox cleanly
        val directOpen = repo.openDebugAdminSandbox()
        assertTrue(directOpen.isSuccess)
        assertEquals(UserRole.ADMIN, directOpen.getOrThrow().user.roleEnum)
        assertTrue(sessionManager.isDebugAdminSandbox())
    }
}
