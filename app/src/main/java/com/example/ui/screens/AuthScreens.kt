package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Architecture
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockReset
import androidx.compose.material.icons.filled.MarkEmailRead
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.data.model.UserRole
import com.example.ui.components.OutbrokerBrandWordmark
import com.example.ui.theme.BorderHairline
import com.example.ui.theme.CanvasGrey
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.OutbrokerRed
import com.example.ui.theme.OutbrokerRedContainer
import com.example.ui.theme.OutbrokerRedDark
import com.example.ui.theme.PureWhite
import com.example.ui.theme.StatusApprovedBg
import com.example.ui.theme.StatusApprovedText
import com.example.ui.theme.StatusPendingBg
import com.example.ui.theme.StatusPendingText
import com.example.ui.theme.StatusRejectedBg
import com.example.ui.theme.StatusRejectedText
import com.example.ui.viewmodel.PasswordResetUiState

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AuthGatewayScreen(
    onLogin: (email: String, password: String, onError: (String) -> Unit) -> Unit,
    onRegister: (String, String, String, String, UserRole, String, (String) -> Unit) -> Unit,
    onOpenForgotPassword: (prefillEmail: String) -> Unit,
    onOpenBlueprint: () -> Unit,
    onDevDummyLogin: (email: String, password: String, role: UserRole, onError: (String) -> Unit) -> Unit = { _, _, _, _ -> },
    onOpenDebugAdminSandbox: ((onError: (String) -> Unit) -> Unit)? = null,
    backendBaseUrl: String = BuildConfig.OUTBROKER_API_BASE_URL,
    backendHealthStatus: String? = null,
    onSaveBackendUrl: (String) -> Unit = {},
    onCheckBackendHealth: (String) -> Unit = {}
) {
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var editableBackendUrl by remember(backendBaseUrl) { mutableStateOf(backendBaseUrl) }

    // Login state (empty by default — zero prefilled or hardcoded demo credentials)
    var loginEmail by rememberSaveable { mutableStateOf("") }
    var loginPassword by rememberSaveable { mutableStateOf("") }
    var devRole by remember { mutableStateOf(UserRole.OWNER) }

    // Register state
    var regName by rememberSaveable { mutableStateOf("") }
    var regEmail by rememberSaveable { mutableStateOf("") }
    var regPhone by rememberSaveable { mutableStateOf("") }
    var regCity by rememberSaveable { mutableStateOf("Bengaluru") }
    var regPassword by rememberSaveable { mutableStateOf("") }
    var regRole by remember { mutableStateOf(UserRole.TENANT) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(CanvasGrey),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 560.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            OutbrokerBrandWordmark()
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Zero-Brokerage Real Estate • Admin-Verified Listings",
                style = MaterialTheme.typography.bodySmall,
                color = InkSecondary
            )
            Spacer(Modifier.height(20.dp))

            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = PureWhite),
                border = BorderStroke(1.dp, BorderHairline),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column {
                    TabRow(
                        selectedTabIndex = selectedTab,
                        containerColor = PureWhite,
                        contentColor = OutbrokerRed,
                        indicator = { tabPositions ->
                            TabRowDefaults.SecondaryIndicator(
                                modifier = Modifier.tabIndicatorOffset(tabPositions[selectedTab]),
                                color = OutbrokerRed
                            )
                        }
                    ) {
                        Tab(
                            selected = selectedTab == 0,
                            onClick = { selectedTab = 0; errorMessage = null },
                            text = { Text("Sign In", fontWeight = FontWeight.SemiBold) },
                            modifier = Modifier.testTag("auth_tab_sign_in")
                        )
                        Tab(
                            selected = selectedTab == 1,
                            onClick = { selectedTab = 1; errorMessage = null },
                            text = { Text("Create Account", fontWeight = FontWeight.SemiBold) },
                            modifier = Modifier.testTag("auth_tab_create_account")
                        )
                    }

                    Column(modifier = Modifier.padding(20.dp)) {
                        if (selectedTab == 0) {
                            OutlinedTextField(
                                value = loginEmail,
                                onValueChange = { loginEmail = it; errorMessage = null },
                                label = { Text("Email Address") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("login_email_input")
                            )
                            Spacer(Modifier.height(12.dp))
                            OutbrokerPasswordTextField(
                                value = loginPassword,
                                onValueChange = { loginPassword = it; errorMessage = null },
                                label = "Password",
                                inputTestTag = "login_password_input",
                                toggleTestTag = "login_password_visibility_toggle"
                            )
                            if (errorMessage != null) {
                                Spacer(Modifier.height(10.dp))
                                AuthErrorBanner(errorMessage!!)
                            }
                            Spacer(Modifier.height(16.dp))
                            Button(
                                onClick = { onLogin(loginEmail, loginPassword) { errorMessage = it } },
                                colors = ButtonDefaults.buttonColors(containerColor = OutbrokerRed, contentColor = PureWhite),
                                modifier = Modifier.fillMaxWidth().height(50.dp).testTag("login_submit_button")
                            ) {
                                Icon(Icons.Filled.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Sign In to OUTBROKER")
                            }
                            Spacer(Modifier.height(6.dp))
                            TextButton(
                                onClick = { onOpenForgotPassword(loginEmail) },
                                modifier = Modifier.align(Alignment.End).testTag("forgot_password_button")
                            ) {
                                Text("Forgot / Reset Password?", color = OutbrokerRed)
                            }
                            if (BuildConfig.DEBUG) {
                                Spacer(Modifier.height(10.dp))
                                HorizontalDivider(color = BorderHairline)
                                Spacer(Modifier.height(12.dp))
                                Surface(
                                    color = StatusPendingBg,
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(1.dp, StatusPendingText.copy(alpha = 0.28f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(14.dp)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Icon(
                                                Icons.Filled.Science,
                                                contentDescription = null,
                                                tint = StatusPendingText,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Text(
                                                text = "DEV MODE — STANDALONE DUMMY SIGN IN",
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = StatusPendingText
                                            )
                                        }
                                        Spacer(Modifier.height(6.dp))
                                        Text(
                                            text = "Dev Test Login: enter test 1 / 123456 for Owner (or any email & password + role below), or admin / 123456 to open the Debug Emulator Admin Review Sandbox and approve submitted photos.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = InkSecondary
                                        )
                                        if (onOpenDebugAdminSandbox != null) {
                                            Spacer(Modifier.height(10.dp))
                                            Button(
                                                onClick = {
                                                    errorMessage = null
                                                    onOpenDebugAdminSandbox { errorMessage = it }
                                                },
                                                colors = ButtonDefaults.buttonColors(
                                                    containerColor = StatusPendingText,
                                                    contentColor = PureWhite
                                                ),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(48.dp)
                                                    .testTag("dev_open_admin_sandbox_button")
                                            ) {
                                                Icon(Icons.Filled.VerifiedUser, contentDescription = null, modifier = Modifier.size(18.dp))
                                                Spacer(Modifier.width(8.dp))
                                                Text(
                                                    text = "Open Admin Approval Dashboard (Debug)",
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                            }
                                        }
                                        Spacer(Modifier.height(10.dp))
                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            listOf(
                                                UserRole.OWNER,
                                                UserRole.BUYER,
                                                UserRole.TENANT,
                                                UserRole.SELLER,
                                                UserRole.BROKER
                                            ).forEach { roleOption ->
                                                FilterChip(
                                                    selected = devRole == roleOption,
                                                    onClick = { devRole = roleOption; errorMessage = null },
                                                    label = { Text(roleOption.label) },
                                                    colors = FilterChipDefaults.filterChipColors(
                                                        selectedContainerColor = OutbrokerRed,
                                                        selectedLabelColor = PureWhite
                                                    ),
                                                    modifier = Modifier.testTag("dev_role_chip_${roleOption.name.lowercase()}")
                                                )
                                            }
                                        }
                                        Spacer(Modifier.height(10.dp))
                                        OutlinedButton(
                                            onClick = {
                                                errorMessage = null
                                                onDevDummyLogin(loginEmail, loginPassword, devRole) { errorMessage = it }
                                            },
                                            border = BorderStroke(1.5.dp, OutbrokerRed),
                                            colors = ButtonDefaults.outlinedButtonColors(
                                                containerColor = PureWhite,
                                                contentColor = OutbrokerRed
                                            ),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(48.dp)
                                                .testTag("dev_dummy_sign_in_button")
                                        ) {
                                            Icon(Icons.Filled.Science, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(8.dp))
                                            Text(
                                                text = "Dummy Sign In (${devRole.label})",
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                    }
                                }
                            }
                        } else {
                            Text(
                                text = "Select Your Role",
                                style = MaterialTheme.typography.labelLarge,
                                color = InkPrimary
                            )
                            Spacer(Modifier.height(8.dp))
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                listOf(
                                    UserRole.TENANT,
                                    UserRole.BUYER,
                                    UserRole.OWNER,
                                    UserRole.SELLER,
                                    UserRole.BROKER
                                ).forEach { role ->
                                    FilterChip(
                                        selected = regRole == role,
                                        onClick = { regRole = role },
                                        label = { Text(role.label) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = OutbrokerRedContainer,
                                            selectedLabelColor = OutbrokerRed
                                        )
                                    )
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                            OutlinedTextField(
                                value = regName,
                                onValueChange = { regName = it; errorMessage = null },
                                label = { Text("Full Name") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("reg_name_input")
                            )
                            Spacer(Modifier.height(10.dp))
                            OutlinedTextField(
                                value = regEmail,
                                onValueChange = { regEmail = it; errorMessage = null },
                                label = { Text("Email Address") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("reg_email_input")
                            )
                            Spacer(Modifier.height(10.dp))
                            OutlinedTextField(
                                value = regPhone,
                                onValueChange = { regPhone = it; errorMessage = null },
                                label = { Text("Mobile Number") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("reg_phone_input")
                            )
                            Spacer(Modifier.height(10.dp))
                            OutlinedTextField(
                                value = regCity,
                                onValueChange = { regCity = it },
                                label = { Text("City") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("reg_city_input")
                            )
                            Spacer(Modifier.height(10.dp))
                            OutbrokerPasswordTextField(
                                value = regPassword,
                                onValueChange = { regPassword = it; errorMessage = null },
                                label = "Password (min 8 chars, letter & digit)",
                                inputTestTag = "reg_password_input",
                                toggleTestTag = "reg_password_visibility_toggle"
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = "Email OTP verification is required after registration before submitting, editing, deleting, or reporting listings.",
                                style = MaterialTheme.typography.bodySmall,
                                color = InkSecondary
                            )
                            if (errorMessage != null) {
                                Spacer(Modifier.height(10.dp))
                                AuthErrorBanner(errorMessage!!)
                            }
                            Spacer(Modifier.height(16.dp))
                            Button(
                                onClick = {
                                    onRegister(regName, regEmail, regPhone, regPassword, regRole, regCity) {
                                        errorMessage = it
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = OutbrokerRed, contentColor = PureWhite),
                                modifier = Modifier.fillMaxWidth().height(50.dp).testTag("reg_submit_button")
                            ) {
                                Text("Create Account & Verify Email")
                            }
                        }
                    }
                }
            }

            if (BuildConfig.DEBUG) {
                Spacer(Modifier.height(16.dp))
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = PureWhite),
                    border = BorderStroke(1.dp, BorderHairline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Filled.CloudDone, contentDescription = null, tint = OutbrokerRed, modifier = Modifier.size(18.dp))
                            Text(
                                text = "Local Backend Server (Dev)",
                                style = MaterialTheme.typography.titleSmall,
                                color = OutbrokerRedDark
                            )
                        }
                        Text(
                            text = "Emulator on your Windows laptop uses http://10.0.2.2:8080/api/v1/ (start with start-outbroker.bat). On a physical phone or cloud preview, enter your LAN IP or HTTPS tunnel URL.",
                            style = MaterialTheme.typography.bodySmall,
                            color = InkSecondary
                        )
                        OutlinedTextField(
                            value = editableBackendUrl,
                            onValueChange = { editableBackendUrl = it },
                            label = { Text("Backend API Base URL") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("auth_backend_url_input")
                        )
                        if (!backendHealthStatus.isNullOrBlank()) {
                            Surface(
                                color = if (backendHealthStatus.contains("Online", ignoreCase = true) ||
                                    backendHealthStatus.contains("Healthy", ignoreCase = true) ||
                                    backendHealthStatus.contains("UP", ignoreCase = true)
                                ) StatusApprovedBg else StatusRejectedBg,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = backendHealthStatus,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (backendHealthStatus.contains("Online", ignoreCase = true) ||
                                        backendHealthStatus.contains("Healthy", ignoreCase = true) ||
                                        backendHealthStatus.contains("UP", ignoreCase = true)
                                    ) StatusApprovedText else StatusRejectedText,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { onSaveBackendUrl(editableBackendUrl) },
                                border = BorderStroke(1.dp, OutbrokerRed),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = OutbrokerRed),
                                modifier = Modifier.weight(1f).height(46.dp).testTag("auth_save_backend_url_button")
                            ) {
                                Text("Save URL")
                            }
                            Button(
                                onClick = {
                                    onSaveBackendUrl(editableBackendUrl)
                                    onCheckBackendHealth(editableBackendUrl)
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = OutbrokerRed, contentColor = PureWhite),
                                modifier = Modifier.weight(1f).height(46.dp).testTag("auth_test_backend_button")
                            ) {
                                Text("Test Server")
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = PureWhite),
                border = BorderStroke(1.dp, BorderHairline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Platform Architecture & Documentation",
                        style = MaterialTheme.typography.titleSmall,
                        color = OutbrokerRedDark
                    )
                    Text(
                        text = "All customer authentication, OTP verification, and property moderation are enforced directly by the OUTBROKER backend.",
                        style = MaterialTheme.typography.bodySmall,
                        color = InkSecondary
                    )
                    HorizontalDivider(color = BorderHairline)
                    OutlinedButton(
                        onClick = onOpenBlueprint,
                        border = BorderStroke(1.dp, OutbrokerRed),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = OutbrokerRed),
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("open_blueprint_from_auth")
                    ) {
                        Icon(Icons.Filled.Architecture, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Open 18-Section NoBroker Teardown & Blueprint")
                    }
                }
            }
        }
    }
}

@Composable
fun ForgotResetPasswordScreen(
    uiState: PasswordResetUiState,
    onRequestCode: (email: String) -> Unit,
    onConfirmReset: (email: String, code: String, newPassword: String, onSuccess: () -> Unit) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    var email by rememberSaveable(uiState.email) { mutableStateOf(uiState.email) }
    var code by rememberSaveable { mutableStateOf("") }
    var newPassword by rememberSaveable { mutableStateOf("") }
    var confirmPassword by rememberSaveable { mutableStateOf("") }
    var localError by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CanvasGrey)
    ) {
        Surface(color = PureWhite, shadowElevation = 2.dp, modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("forgot_password_back_button")) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to Sign In", tint = InkPrimary)
                }
                Text("Reset Password", style = MaterialTheme.typography.titleMedium, color = OutbrokerRedDark)
            }
        }

        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 560.dp)
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = PureWhite),
                    border = BorderStroke(1.dp, BorderHairline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = if (uiState.step == 1) Icons.Filled.LockReset else Icons.Filled.MarkEmailRead,
                                contentDescription = null,
                                tint = OutbrokerRed
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = if (uiState.step == 1) "Step 1: Request Reset Code" else "Step 2: Enter Code & New Password",
                                style = MaterialTheme.typography.titleMedium,
                                color = OutbrokerRedDark
                            )
                        }

                        Text(
                            text = if (uiState.step == 1) {
                                "Enter your registered email address. If an account exists, we will send a single-use 6-digit code valid for 10 minutes."
                            } else {
                                "Enter the 6-digit reset code from your email and choose a new password (at least 8 characters with a letter and a digit). All active sessions will be signed out."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = InkSecondary
                        )

                        OutlinedTextField(
                            value = email,
                            onValueChange = { email = it; localError = null },
                            label = { Text("Registered Email Address") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                            singleLine = true,
                            enabled = !uiState.isLoading,
                            modifier = Modifier.fillMaxWidth().testTag("forgot_email_input")
                        )

                        if (uiState.step == 2) {
                            OutlinedTextField(
                                value = code,
                                onValueChange = { code = it.filter { ch -> ch.isDigit() }.take(6); localError = null },
                                label = { Text("6-Digit Reset Code") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                enabled = !uiState.isLoading,
                                modifier = Modifier.fillMaxWidth().testTag("reset_code_input")
                            )
                            OutbrokerPasswordTextField(
                                value = newPassword,
                                onValueChange = { newPassword = it; localError = null },
                                label = "New Password (min 8 chars, letter & digit)",
                                inputTestTag = "reset_new_password_input",
                                toggleTestTag = "reset_new_password_visibility_toggle"
                            )
                            OutbrokerPasswordTextField(
                                value = confirmPassword,
                                onValueChange = { confirmPassword = it; localError = null },
                                label = "Confirm New Password",
                                inputTestTag = "reset_confirm_password_input",
                                toggleTestTag = "reset_confirm_password_visibility_toggle"
                            )
                        }

                        if (!uiState.infoMessage.isNullOrBlank()) {
                            Surface(
                                color = StatusApprovedBg,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = uiState.infoMessage,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = StatusApprovedText,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        }

                        val displayError = localError ?: uiState.errorMessage
                        if (!displayError.isNullOrBlank()) {
                            AuthErrorBanner(displayError)
                        }

                        if (uiState.step == 1) {
                            Button(
                                onClick = { onRequestCode(email) },
                                enabled = !uiState.isLoading,
                                colors = ButtonDefaults.buttonColors(containerColor = OutbrokerRed, contentColor = PureWhite),
                                modifier = Modifier.fillMaxWidth().height(50.dp).testTag("forgot_request_code_button")
                            ) {
                                if (uiState.isLoading) {
                                    CircularProgressIndicator(color = PureWhite, modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                                } else {
                                    Text("Send 6-Digit Reset Code")
                                }
                            }
                        } else {
                            Button(
                                onClick = {
                                    if (newPassword != confirmPassword) {
                                        localError = "Passwords do not match."
                                    } else {
                                        onConfirmReset(email, code, newPassword, onBack)
                                    }
                                },
                                enabled = !uiState.isLoading,
                                colors = ButtonDefaults.buttonColors(containerColor = OutbrokerRed, contentColor = PureWhite),
                                modifier = Modifier.fillMaxWidth().height(50.dp).testTag("reset_confirm_button")
                            ) {
                                if (uiState.isLoading) {
                                    CircularProgressIndicator(color = PureWhite, modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                                } else {
                                    Text("Reset Password")
                                }
                            }
                            OutlinedButton(
                                onClick = { onRequestCode(email) },
                                enabled = !uiState.isLoading,
                                border = BorderStroke(1.dp, OutbrokerRed),
                                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("forgot_resend_code_button")
                            ) {
                                Text("Resend Reset Code", color = OutbrokerRed)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun OutbrokerPasswordTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    inputTestTag: String,
    toggleTestTag: String,
    modifier: Modifier = Modifier
) {
    var passwordVisible by rememberSaveable { mutableStateOf(false) }
    var fieldValue by remember {
        mutableStateOf(TextFieldValue(text = value, selection = TextRange(value.length)))
    }
    if (fieldValue.text != value) {
        val clampedStart = fieldValue.selection.start.coerceIn(0, value.length)
        val clampedEnd = fieldValue.selection.end.coerceIn(0, value.length)
        fieldValue = fieldValue.copy(text = value, selection = TextRange(clampedStart, clampedEnd))
    }

    OutlinedTextField(
        value = fieldValue,
        onValueChange = { updated ->
            fieldValue = updated
            if (updated.text != value) {
                onValueChange(updated.text)
            }
        },
        label = { Text(label) },
        visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Password,
            autoCorrectEnabled = false
        ),
        singleLine = true,
        trailingIcon = {
            IconButton(
                onClick = { passwordVisible = !passwordVisible },
                modifier = Modifier
                    .testTag(toggleTestTag)
                    .semantics {
                        stateDescription = if (passwordVisible) "Password visible" else "Password hidden"
                    }
            ) {
                Icon(
                    imageVector = if (passwordVisible) Icons.Filled.Visibility else Icons.Filled.VisibilityOff,
                    contentDescription = if (passwordVisible) "Hide password" else "Show password",
                    tint = if (passwordVisible) OutbrokerRed else InkSecondary
                )
            }
        },
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = OutbrokerRed,
            focusedLabelColor = OutbrokerRed,
            cursorColor = OutbrokerRed
        ),
        modifier = modifier
            .fillMaxWidth()
            .testTag(inputTestTag)
    )
}

@Composable
internal fun AuthErrorBanner(message: String) {
    Surface(
        color = StatusRejectedBg,
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodySmall,
            color = StatusRejectedText,
            modifier = Modifier.padding(12.dp)
        )
    }
}
