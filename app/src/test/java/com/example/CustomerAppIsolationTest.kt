package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.OutbrokerDatabase
import com.example.data.local.SessionManager
import com.example.data.model.UserEntity
import com.example.data.model.UserRole
import com.example.data.repository.OutbrokerRepository
import com.example.ui.screens.AuthGatewayScreen
import com.example.ui.screens.ProfileAndRoleHubScreen
import com.example.ui.theme.OutbrokerTheme
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-xxhdpi")
class CustomerAppIsolationTest {

    @get:Rule
    val composeRule = createComposeRule()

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

    @Test
    fun authGateway_showsOnlyTenantBuyerOwner_andHidesAdminCompletely() {
        composeRule.setContent {
            OutbrokerTheme {
                AuthGatewayScreen(
                    pendingOtp = null,
                    onLogin = { _, _, _ -> },
                    onQuickRoleLogin = {},
                    onBeginRegister = { _, _, _, _, _, _, _ -> },
                    onVerifyOtp = { _, _ -> },
                    onCancelOtp = {},
                    onResetPassword = { _, _, _, _ -> },
                    onOpenBlueprint = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("quick_role_tenant").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("quick_role_buyer").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("quick_role_owner").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("quick_role_admin").assertDoesNotExist()

        // Registration tab must also only list Tenant, Buyer, Owner (no Admin option)
        composeRule.onNodeWithText("Create Account").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertTrue(composeRule.onAllNodesWithText("Tenant").fetchSemanticsNodes().size >= 2)
        assertTrue(composeRule.onAllNodesWithText("Buyer").fetchSemanticsNodes().size >= 2)
        assertTrue(composeRule.onAllNodesWithText("Owner").fetchSemanticsNodes().size >= 2)
        composeRule.onNodeWithText("Admin").assertDoesNotExist()
    }

    @Test
    fun profileHub_showsOnlyCustomerRoleSwitchers_andExcludesAdmin() {
        val sampleTenant = UserEntity(
            id = 1L,
            fullName = "Aarav Tenant",
            email = "tenant@outbroker.in",
            phone = "+91 9876543210",
            passwordHash = "hash",
            role = UserRole.TENANT.name,
            city = "Bengaluru"
        )

        composeRule.setContent {
            OutbrokerTheme {
                ProfileAndRoleHubScreen(
                    user = sampleTenant,
                    onSwitchRoleAccount = {},
                    onOpenBlueprint = {},
                    onLogout = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("switch_role_buyer").assertIsDisplayed()
        composeRule.onNodeWithTag("switch_role_owner").assertIsDisplayed()
        composeRule.onNodeWithTag("switch_role_admin").assertDoesNotExist()
    }

    @Test
    fun repository_blocksAdminLoginAndQuickDemoLogin_onCustomerApp() = runBlocking {
        val adminCredLogin = repo.login("admin@outbroker.in", "Outbroker@123")
        assertTrue("Admin password login must be blocked on customer Android app", adminCredLogin.isFailure)
        assertTrue(adminCredLogin.exceptionOrNull() is SecurityException)

        val adminQuickLogin = repo.quickDemoLogin("admin@outbroker.in")
        assertTrue("Admin quick demo login must be blocked on customer Android app", adminQuickLogin.isFailure)
        assertTrue(adminQuickLogin.exceptionOrNull() is SecurityException)

        // Customer roles still work normally
        val tenantLogin = repo.login("tenant@outbroker.in", "Outbroker@123")
        assertTrue("Tenant login must succeed on customer Android app", tenantLogin.isSuccess)
    }

    @Test
    fun springApiContract_excludesAllAdminEndpoints_enforcingC2Isolation() {
        val paths = com.example.data.remote.OutbrokerSpringApi::class.java.declaredMethods.flatMap { method ->
            listOfNotNull(
                method.getAnnotation(retrofit2.http.GET::class.java)?.value,
                method.getAnnotation(retrofit2.http.POST::class.java)?.value,
                method.getAnnotation(retrofit2.http.PUT::class.java)?.value,
                method.getAnnotation(retrofit2.http.PATCH::class.java)?.value,
                method.getAnnotation(retrofit2.http.DELETE::class.java)?.value
            )
        }.map { it.lowercase() }

        assertTrue("Expected customer Retrofit endpoints to be declared", paths.isNotEmpty())
        assertTrue(
            "Customer Retrofit interface must not expose any admin or approval-mutation endpoints: $paths",
            paths.none {
                it.startsWith("admin/") ||
                    it.contains("/admin/") ||
                    it.endsWith("/approve") ||
                    it.endsWith("/reject") ||
                    it.endsWith("/request-changes")
            }
        )
    }

    @Test
    fun canonicalSixRoles_sellerAndBrokerCanSubmit_andAssignPersistentClientSubmissionId() = runBlocking {
        assertTrue("OWNER must be allowed to submit listings", UserRole.OWNER.canSubmitListings)
        assertTrue("SELLER must be allowed to submit listings", UserRole.SELLER.canSubmitListings)
        assertTrue("BROKER must be allowed to submit listings", UserRole.BROKER.canSubmitListings)
        assertTrue("TENANT must be a customer role", UserRole.TENANT.isCustomerRole)
        assertTrue("BUYER must be a customer role", UserRole.BUYER.isCustomerRole)
        assertTrue("ADMIN must NOT be a customer role", !UserRole.ADMIN.isCustomerRole)

        val owner = repo.login("owner@outbroker.in", "Outbroker@123").getOrThrow()
        val draft = com.example.data.model.PropertyEntity(
            ownerId = owner.id,
            title = "Whitefield Direct Owner Flat",
            description = "2BHK verified flat near metro",
            purpose = com.example.data.model.ListingPurpose.RENT.name,
            propertyType = com.example.data.model.PropertyType.APARTMENT.name,
            priceAmount = 32000L,
            depositAmount = 120000L,
            bhk = 2,
            bathrooms = 2,
            areaSqft = 1120,
            furnishing = com.example.data.model.FurnishingType.SEMI_FURNISHED.name,
            tenantPreference = com.example.data.model.TenantPreference.ANY.name,
            availabilityDate = "Immediate",
            ownershipInfo = "Freehold Direct Owner",
            city = "Bengaluru",
            locality = "Whitefield",
            address = "ITPL Main Road",
            latitude = 12.9698,
            longitude = 77.7500
        )
        val createdId = repo.submitNewProperty(
            actor = owner,
            draft = draft,
            imageRefs = listOf("https://example.com/photo1.jpg"),
            amenities = listOf("Lift", "Security"),
            saveAsDraft = false
        ).getOrThrow()
        val saved = db.propertyDao().getPropertyById(createdId)
        assertTrue("Listing must persist a non-blank clientSubmissionId for offline sync dedup", !saved?.clientSubmissionId.isNullOrBlank())
        assertTrue("New Android submission must default to PENDING_APPROVAL", saved?.status == com.example.data.model.PropertyStatus.PENDING_APPROVAL.name)
    }
}
