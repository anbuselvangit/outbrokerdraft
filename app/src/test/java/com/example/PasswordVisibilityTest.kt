package com.example

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasStateDescription
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextInputSelection
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.unit.dp
import com.example.ui.screens.AuthGatewayScreen
import com.example.ui.screens.OutbrokerPasswordTextField
import com.example.ui.theme.OutbrokerTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PasswordVisibilityTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val hasPasswordMask = SemanticsMatcher.keyIsDefined(SemanticsProperties.Password)
    private val hasNoPasswordMask = SemanticsMatcher.keyNotDefined(SemanticsProperties.Password)

    @Test
    fun loginPassword_initiallyHidden_togglesVisibility_retainsValue_andDoesNotSubmit() {
        var loginCalls = 0
        var lastSubmittedEmail = ""
        var lastSubmittedPassword = ""

        composeRule.setContent {
            OutbrokerTheme {
                AuthGatewayScreen(
                    pendingOtp = null,
                    onLogin = { email, password, _ ->
                        loginCalls++
                        lastSubmittedEmail = email
                        lastSubmittedPassword = password
                    },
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

        val passwordInput = composeRule.onNodeWithTag("login_password_input")
        val eyeToggle = composeRule.onNodeWithTag("login_password_visibility_toggle")

        // 1. Enter custom password & verify initially hidden with closed eye icon
        passwordInput.performTextClearance()
        passwordInput.performTextInput("MySecret@2026")
        composeRule.waitForIdle()

        passwordInput.assert(hasPasswordMask)
        eyeToggle.assertIsDisplayed()
        eyeToggle.assertContentDescriptionEquals("Show password")
        eyeToggle.assert(hasStateDescription("Password hidden"))

        // 2. Tap eye icon -> readable text, eye open icon, value retained, NO login submit
        eyeToggle.performClick()
        composeRule.waitForIdle()

        passwordInput.assert(hasNoPasswordMask)
        passwordInput.assertTextContains("MySecret@2026")
        eyeToggle.assertContentDescriptionEquals("Hide password")
        eyeToggle.assert(hasStateDescription("Password visible"))
        assertEquals("Toggling visibility must not submit login form", 0, loginCalls)

        // 3. Login works while password is visible
        composeRule.onNodeWithTag("login_submit_button").performClick()
        composeRule.waitForIdle()
        assertEquals(1, loginCalls)
        assertEquals("tenant@outbroker.in", lastSubmittedEmail)
        assertEquals("MySecret@2026", lastSubmittedPassword)

        // 4. Tap eye icon again -> hidden again, eye closed icon, value still retained
        eyeToggle.performClick()
        composeRule.waitForIdle()

        passwordInput.assert(hasPasswordMask)
        eyeToggle.assertContentDescriptionEquals("Show password")
        eyeToggle.assert(hasStateDescription("Password hidden"))

        // 5. Login also works while password is hidden with same intact value
        composeRule.onNodeWithTag("login_submit_button").performClick()
        composeRule.waitForIdle()
        assertEquals(2, loginCalls)
        assertEquals("MySecret@2026", lastSubmittedPassword)
    }

    @Test
    fun passwordField_preservesCursorPositionAcrossVisibilityToggles() {
        var currentPassword by mutableStateOf("Outbroker@123")

        composeRule.setContent {
            OutbrokerTheme {
                OutbrokerPasswordTextField(
                    value = currentPassword,
                    onValueChange = { currentPassword = it },
                    label = "Password",
                    inputTestTag = "cursor_password_input",
                    toggleTestTag = "cursor_password_toggle"
                )
            }
        }
        composeRule.waitForIdle()

        val inputNode = composeRule.onNodeWithTag("cursor_password_input")
        val toggleNode = composeRule.onNodeWithTag("cursor_password_toggle")

        // Place cursor in the middle of the password (index 5)
        inputNode.performTextInputSelection(TextRange(5))
        composeRule.waitForIdle()

        val selectionBefore = inputNode.fetchSemanticsNode().config[SemanticsProperties.TextSelectionRange]
        assertEquals(TextRange(5), selectionBefore)

        // Toggle to visible -> cursor must remain at index 5
        toggleNode.performClick()
        composeRule.waitForIdle()
        val selectionWhenVisible = inputNode.fetchSemanticsNode().config[SemanticsProperties.TextSelectionRange]
        assertEquals("Cursor position must not reset when revealing password", TextRange(5), selectionWhenVisible)

        // Toggle back to hidden -> cursor must still remain at index 5
        toggleNode.performClick()
        composeRule.waitForIdle()
        val selectionWhenHiddenAgain = inputNode.fetchSemanticsNode().config[SemanticsProperties.TextSelectionRange]
        assertEquals("Cursor position must not reset when hiding password", TextRange(5), selectionWhenHiddenAgain)
        assertEquals("Outbroker@123", currentPassword)
    }

    @Test
    fun registrationPassword_togglesVisibility_andValidationStillWorks() {
        var registerCalls = 0
        var lastError = ""

        composeRule.setContent {
            OutbrokerTheme {
                AuthGatewayScreen(
                    pendingOtp = null,
                    onLogin = { _, _, _ -> },
                    onQuickRoleLogin = {},
                    onBeginRegister = { _, _, _, password, _, _, onError ->
                        registerCalls++
                        if (password.length < 6) {
                            lastError = "Password must be at least 6 characters."
                            onError(lastError)
                        }
                    },
                    onVerifyOtp = { _, _ -> },
                    onCancelOtp = {},
                    onResetPassword = { _, _, _, _ -> },
                    onOpenBlueprint = {}
                )
            }
        }
        composeRule.waitForIdle()

        // Switch to Create Account tab
        composeRule.onNodeWithText("Create Account").performClick()
        composeRule.waitForIdle()

        val regPassword = composeRule.onNodeWithTag("reg_password_input")
        val regToggle = composeRule.onNodeWithTag("reg_password_visibility_toggle")

        regPassword.performScrollTo()
        regPassword.performTextInput("abc")
        composeRule.waitForIdle()

        // Initially hidden
        regPassword.assert(hasPasswordMask)
        regToggle.assertContentDescriptionEquals("Show password")

        // Reveal password without submitting
        regToggle.performClick()
        composeRule.waitForIdle()
        regPassword.assert(hasNoPasswordMask)
        regPassword.assertTextContains("abc")
        regToggle.assertContentDescriptionEquals("Hide password")
        assertEquals(0, registerCalls)

        // Password validation still triggers when submitting short password
        composeRule.onNodeWithTag("reg_continue_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(1, registerCalls)
        composeRule.onNodeWithText("Password must be at least 6 characters.").assertIsDisplayed()

        // Toggle hidden again and verify value retained
        regToggle.performClick()
        composeRule.waitForIdle()
        regPassword.assert(hasPasswordMask)
        regToggle.assertContentDescriptionEquals("Show password")
    }

    @Test
    fun resetPasswordDialog_togglesVisibility_andSubmitsEnteredPassword() {
        var resetCalls = 0
        var capturedNewPassword = ""

        composeRule.setContent {
            OutbrokerTheme {
                AuthGatewayScreen(
                    pendingOtp = null,
                    onLogin = { _, _, _ -> },
                    onQuickRoleLogin = {},
                    onBeginRegister = { _, _, _, _, _, _, _ -> },
                    onVerifyOtp = { _, _ -> },
                    onCancelOtp = {},
                    onResetPassword = { _, newPassword, onSuccess, _ ->
                        resetCalls++
                        capturedNewPassword = newPassword
                        onSuccess()
                    },
                    onOpenBlueprint = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("forgot_password_button").performClick()
        composeRule.waitForIdle()

        val resetInput = composeRule.onNodeWithTag("reset_password_input")
        val resetToggle = composeRule.onNodeWithTag("reset_password_visibility_toggle")

        resetInput.performTextInput("FreshPass@99")
        composeRule.waitForIdle()

        // Initially hidden
        resetInput.assert(hasPasswordMask)
        resetToggle.assertContentDescriptionEquals("Show password")

        // Reveal password -> readable, does not submit
        resetToggle.performClick()
        composeRule.waitForIdle()
        resetInput.assert(hasNoPasswordMask)
        resetInput.assertTextContains("FreshPass@99")
        resetToggle.assertContentDescriptionEquals("Hide password")
        assertEquals(0, resetCalls)

        // Hide password again
        resetToggle.performClick()
        composeRule.waitForIdle()
        resetInput.assert(hasPasswordMask)
        resetToggle.assertContentDescriptionEquals("Show password")

        // Submit reset password
        composeRule.onNodeWithTag("confirm_reset_password_button").performClick()
        composeRule.waitForIdle()
        assertEquals(1, resetCalls)
        assertEquals("FreshPass@99", capturedNewPassword)
    }

    @Test
    fun eyeIcon_alignedInsideRightSideOfPasswordInput_onCompactAndExpandedScreens() {
        val screenSizes = listOf(360.dp to 640.dp, 800.dp to 1280.dp)
        var screenIndex by mutableStateOf(0)

        composeRule.setContent {
            val (width, height) = screenSizes[screenIndex]
            OutbrokerTheme {
                Box(modifier = Modifier.size(width = width, height = height)) {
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
        }

        screenSizes.indices.forEach { idx ->
            screenIndex = idx
            composeRule.waitForIdle()

            val inputBounds = composeRule.onNodeWithTag("login_password_input").getUnclippedBoundsInRoot()
            val toggleBounds = composeRule.onNodeWithTag("login_password_visibility_toggle").getUnclippedBoundsInRoot()

            val inputMidX = (inputBounds.left + inputBounds.right) / 2
            assertTrue("Eye icon must be on right half of input field", toggleBounds.left >= inputMidX)
            assertTrue("Eye icon must remain inside right edge of input field", toggleBounds.right <= inputBounds.right)
            assertFalse("Eye icon must have non-zero width", toggleBounds.right <= toggleBounds.left)
        }
    }
}
