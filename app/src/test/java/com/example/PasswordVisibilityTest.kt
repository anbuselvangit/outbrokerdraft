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
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextInputSelection
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.unit.dp
import com.example.ui.screens.AuthGatewayScreen
import com.example.ui.screens.ForgotResetPasswordScreen
import com.example.ui.screens.OutbrokerPasswordTextField
import com.example.ui.theme.OutbrokerTheme
import com.example.ui.viewmodel.PasswordResetUiState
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
                    onLogin = { email, password, _ ->
                        loginCalls++
                        lastSubmittedEmail = email
                        lastSubmittedPassword = password
                    },
                    onRegister = { _, _, _, _, _, _, _ -> },
                    onOpenForgotPassword = {},
                    onOpenBlueprint = {}
                )
            }
        }
        composeRule.waitForIdle()

        val emailInput = composeRule.onNodeWithTag("login_email_input")
        val passwordInput = composeRule.onNodeWithTag("login_password_input")
        val eyeToggle = composeRule.onNodeWithTag("login_password_visibility_toggle")

        // 1. Enter custom email & password (fields start blank — no hardcoded demo values)
        emailInput.performTextInput("customer@example.test")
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
        assertEquals("customer@example.test", lastSubmittedEmail)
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
        var currentPassword by mutableStateOf("SamplePass99")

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

        inputNode.performTextInputSelection(TextRange(5))
        composeRule.waitForIdle()

        val selectionBefore = inputNode.fetchSemanticsNode().config[SemanticsProperties.TextSelectionRange]
        assertEquals(TextRange(5), selectionBefore)

        toggleNode.performClick()
        composeRule.waitForIdle()
        val selectionWhenVisible = inputNode.fetchSemanticsNode().config[SemanticsProperties.TextSelectionRange]
        assertEquals("Cursor position must not reset when revealing password", TextRange(5), selectionWhenVisible)

        toggleNode.performClick()
        composeRule.waitForIdle()
        val selectionWhenHiddenAgain = inputNode.fetchSemanticsNode().config[SemanticsProperties.TextSelectionRange]
        assertEquals("Cursor position must not reset when hiding password", TextRange(5), selectionWhenHiddenAgain)
        assertEquals("SamplePass99", currentPassword)
    }

    @Test
    fun registrationPassword_togglesVisibility_andValidationStillWorks() {
        var registerCalls = 0
        var lastError = ""

        composeRule.setContent {
            OutbrokerTheme {
                AuthGatewayScreen(
                    onLogin = { _, _, _ -> },
                    onRegister = { _, _, _, password, _, _, onError ->
                        registerCalls++
                        if (password.length < 8) {
                            lastError = "Password must be at least 8 characters and include a letter and digit."
                            onError(lastError)
                        }
                    },
                    onOpenForgotPassword = {},
                    onOpenBlueprint = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("auth_tab_create_account").performClick()
        composeRule.waitForIdle()

        val regPassword = composeRule.onNodeWithTag("reg_password_input")
        val regToggle = composeRule.onNodeWithTag("reg_password_visibility_toggle")

        regPassword.performScrollTo()
        regPassword.performTextInput("abc")
        composeRule.waitForIdle()

        regPassword.assert(hasPasswordMask)
        regToggle.assertContentDescriptionEquals("Show password")

        regToggle.performClick()
        composeRule.waitForIdle()
        regPassword.assert(hasNoPasswordMask)
        regPassword.assertTextContains("abc")
        regToggle.assertContentDescriptionEquals("Hide password")
        assertEquals(0, registerCalls)

        composeRule.onNodeWithTag("reg_submit_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(1, registerCalls)
        composeRule.onNodeWithText("Password must be at least 8 characters and include a letter and digit.").assertIsDisplayed()

        regToggle.performClick()
        composeRule.waitForIdle()
        regPassword.assert(hasPasswordMask)
        regToggle.assertContentDescriptionEquals("Show password")
    }

    @Test
    fun forgotResetPasswordScreen_togglesVisibility_andSubmitsEnteredCodeAndPassword() {
        var resetCalls = 0
        var capturedCode = ""
        var capturedNewPassword = ""

        composeRule.setContent {
            OutbrokerTheme {
                ForgotResetPasswordScreen(
                    uiState = PasswordResetUiState(
                        step = 2,
                        email = "owner@example.test",
                        infoMessage = "If an account exists for that email, a 6-digit password reset code has been sent."
                    ),
                    onRequestCode = {},
                    onConfirmReset = { _, code, newPassword, onSuccess ->
                        resetCalls++
                        capturedCode = code
                        capturedNewPassword = newPassword
                        onSuccess()
                    },
                    onBack = {}
                )
            }
        }
        composeRule.waitForIdle()

        val codeInput = composeRule.onNodeWithTag("reset_code_input")
        val resetInput = composeRule.onNodeWithTag("reset_new_password_input")
        val confirmInput = composeRule.onNodeWithTag("reset_confirm_password_input")
        val resetToggle = composeRule.onNodeWithTag("reset_new_password_visibility_toggle")

        codeInput.performTextInput("482910")
        resetInput.performTextInput("FreshPass99")
        confirmInput.performTextInput("FreshPass99")
        composeRule.waitForIdle()

        resetInput.assert(hasPasswordMask)
        resetToggle.assertContentDescriptionEquals("Show password")

        resetToggle.performClick()
        composeRule.waitForIdle()
        resetInput.assert(hasNoPasswordMask)
        resetInput.assertTextContains("FreshPass99")
        resetToggle.assertContentDescriptionEquals("Hide password")
        assertEquals(0, resetCalls)

        resetToggle.performClick()
        composeRule.waitForIdle()
        resetInput.assert(hasPasswordMask)

        composeRule.onNodeWithTag("reset_confirm_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(1, resetCalls)
        assertEquals("482910", capturedCode)
        assertEquals("FreshPass99", capturedNewPassword)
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
                        onLogin = { _, _, _ -> },
                        onRegister = { _, _, _, _, _, _, _ -> },
                        onOpenForgotPassword = {},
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
