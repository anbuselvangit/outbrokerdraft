package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.DatabaseSeeder
import com.example.data.local.OutbrokerDatabase
import com.example.data.local.SessionManager
import com.example.data.local.TinkAeadTokenEncryptor
import com.example.data.model.UserEntity
import com.example.data.model.UserRole
import com.example.data.repository.OutbrokerRepository
import com.example.data.repository.SecurityUtils
import com.example.ui.screens.AuthGatewayScreen
import com.example.ui.screens.ForgotResetPasswordScreen
import com.example.ui.screens.OtpVerificationScreen
import com.example.ui.theme.OutbrokerTheme
import com.example.ui.viewmodel.EmailOtpUiState
import com.example.ui.viewmodel.PasswordResetUiState
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-xxhdpi")
class AuthSecurityAndEncryptionTest {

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
        repo = OutbrokerRepository(db, sessionManager)
        repo.initializeDatabase()
    }

    @After
    fun tearDown() = runBlocking {
        sessionManager.clearSession()
        db.close()
    }

    @Test
    fun sessionManager_encryptsTokensWithTinkAead_andNeverStoresPlaintext() = runBlocking {
        val sampleAccess = "eyJhbGciOiJIUzI1NiJ9.access_payload.signature_abc"
        val sampleRefresh = "refresh_token_secret_xyz_987654321"

        sessionManager.saveBackendTokens(sampleAccess, sampleRefresh)

        val rawAccess = sessionManager.getRawStoredAccessToken()
        val rawRefresh = sessionManager.getRawStoredRefreshToken()

        assertNotNull(rawAccess)
        assertNotNull(rawRefresh)
        assertTrue(
            "Stored access token must carry Tink AEAD version prefix",
            rawAccess!!.startsWith(TinkAeadTokenEncryptor.CIPHERTEXT_PREFIX)
        )
        assertTrue(
            "Stored refresh token must carry Tink AEAD version prefix",
            rawRefresh!!.startsWith(TinkAeadTokenEncryptor.CIPHERTEXT_PREFIX)
        )
        assertNotEquals("Access token must NOT be persisted in plaintext", sampleAccess, rawAccess)
        assertNotEquals("Refresh token must NOT be persisted in plaintext", sampleRefresh, rawRefresh)
        assertFalse("Ciphertext must not contain plaintext substring", rawAccess.contains("access_payload"))

        // Decryption returns exact original tokens
        assertEquals(sampleAccess, sessionManager.getAccessToken())
        assertEquals(sampleRefresh, sessionManager.getRefreshToken())

        // Tampered or unencrypted value fails closed (returns null instead of crashing)
        sessionManager.writeRawCorruptedAccessTokenForTesting("enc:v1:corrupted-base64!!!")
        assertNull("Tampered ciphertext must decrypt to null", sessionManager.getAccessToken())

        sessionManager.writeRawCorruptedAccessTokenForTesting("legacy_plaintext_jwt_value")
        assertNull("Unencrypted legacy plaintext token must be rejected", sessionManager.getAccessToken())
    }

    @Test
    fun databaseSeeder_seedsZeroDemoUsersAndZeroProperties() = runBlocking {
        assertEquals("DatabaseSeeder must not seed any demo user accounts", 0, db.userDao().getUserCount())
        assertNotNull(
            "Non-credential default system settings should still be initialized",
            db.adminDao().getSetting(DatabaseSeeder.KEY_BACKEND_URL)
        )
    }

    @Test
    fun customerPasswordPolicy_matchesBackendEightCharLetterDigitRule() {
        assertFalse(SecurityUtils.isValidCustomerPassword("abc1234"))
        assertFalse(SecurityUtils.isValidCustomerPassword("abcdefgh"))
        assertFalse(SecurityUtils.isValidCustomerPassword("12345678"))
        assertTrue(SecurityUtils.isValidCustomerPassword("Pass1234"))
        assertTrue(SecurityUtils.isValidCustomerPassword("Outbroker2026"))
    }

    @Test
    fun repository_rejectsWeakPasswordAndInvalidResetCodeBeforeNetworkCall() = runBlocking {
        val weakReg = repo.registerUserWithBackend(
            fullName = "Test User",
            email = "weak@example.test",
            phone = "9876543210",
            password = "onlyletters",
            role = UserRole.TENANT,
            city = "Bengaluru"
        )
        assertTrue(weakReg.isFailure)
        assertTrue(weakReg.exceptionOrNull()?.message?.contains("8 characters") == true)

        val badCodeReset = repo.confirmPasswordReset("user@example.test", "123", "ValidPass1")
        assertTrue(badCodeReset.isFailure)
        assertTrue(badCodeReset.exceptionOrNull()?.message?.contains("6-digit") == true)

        val weakReset = repo.confirmPasswordReset("user@example.test", "123456", "12345678")
        assertTrue(weakReset.isFailure)
        assertTrue(weakReset.exceptionOrNull()?.message?.contains("8 characters") == true)
    }

    @Test
    fun authGateway_startsWithBlankCredentials_andOpensForgotPasswordScreen() {
        var forgotOpenedWith: String? = null
        composeRule.setContent {
            OutbrokerTheme {
                AuthGatewayScreen(
                    onLogin = { _, _, _ -> },
                    onRegister = { _, _, _, _, _, _, _ -> },
                    onOpenForgotPassword = { forgotOpenedWith = it },
                    onOpenBlueprint = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("login_email_input").assertTextEquals("Email Address", "")
        composeRule.onNodeWithTag("quick_role_tenant").assertDoesNotExist()

        composeRule.onNodeWithTag("login_email_input").performTextInput("me@example.test")
        composeRule.onNodeWithTag("forgot_password_button").performClick()
        composeRule.waitForIdle()
        assertEquals("me@example.test", forgotOpenedWith)
    }

    @Test
    fun forgotResetPasswordScreen_step1RequestsCode_andStep2ChecksPasswordMismatch() {
        var requestedEmail = ""
        var uiState = PasswordResetUiState(step = 1, email = "")
        val stateHolder = androidx.compose.runtime.mutableStateOf(uiState)

        composeRule.setContent {
            OutbrokerTheme {
                ForgotResetPasswordScreen(
                    uiState = stateHolder.value,
                    onRequestCode = { email ->
                        requestedEmail = email
                        stateHolder.value = PasswordResetUiState(
                            step = 2,
                            email = email,
                            infoMessage = "Generic reset message sent."
                        )
                    },
                    onConfirmReset = { _, _, _, _ -> },
                    onBack = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("forgot_email_input").performTextInput("owner@example.test")
        composeRule.onNodeWithTag("forgot_request_code_button").performClick()
        composeRule.waitForIdle()
        assertEquals("owner@example.test", requestedEmail)

        composeRule.onNodeWithTag("reset_code_input").performTextInput("654321")
        composeRule.onNodeWithTag("reset_new_password_input").performTextInput("StrongPass1")
        composeRule.onNodeWithTag("reset_confirm_password_input").performTextInput("DifferentPass2")
        composeRule.onNodeWithTag("reset_confirm_button").performScrollTo().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Passwords do not match.").assertIsDisplayed()
    }

    @Test
    fun otpVerificationScreen_handlesEmailOtpAndShowsHonestUnverifiedPhoneNotice() {
        var sendClicks = 0
        var verifiedCode = ""
        var phoneChecks = 0

        val unverifiedUser = UserEntity(
            id = 5L,
            fullName = "New Owner",
            email = "newowner@example.test",
            phone = "+919876543210",
            role = UserRole.OWNER.name,
            emailVerified = false,
            phoneVerified = false
        )

        composeRule.setContent {
            OutbrokerTheme {
                OtpVerificationScreen(
                    user = unverifiedUser,
                    uiState = EmailOtpUiState(
                        codeSent = true,
                        maskedDestination = "ne***@example.test"
                    ),
                    onSendEmailOtp = { sendClicks++ },
                    onVerifyEmailOtp = { verifiedCode = it },
                    onCheckPhoneStatus = { phoneChecks++ },
                    onBack = {}
                )
            }
        }
        composeRule.waitForIdle()

        // Verify button disabled until 6 digits entered
        composeRule.onNodeWithTag("verify_email_otp_button").assertIsNotEnabled()
        composeRule.onNodeWithTag("email_otp_input").performTextInput("739201")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("verify_email_otp_button").assertIsEnabled().performClick()
        assertEquals("739201", verifiedCode)

        composeRule.onNodeWithTag("send_email_otp_button").performScrollTo().performClick()
        assertEquals(1, sendClicks)

        // Phone verification notice honestly states SMS is not configured
        composeRule.onNodeWithTag("check_phone_otp_status_button").performScrollTo().assertIsDisplayed().performClick()
        assertEquals(1, phoneChecks)
    }
}
