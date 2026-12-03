package com.example.ui.screens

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
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Apartment
import androidx.compose.material.icons.filled.Architecture
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import com.example.ui.theme.StatusRejectedBg
import com.example.ui.theme.StatusRejectedText
import com.example.ui.viewmodel.PendingOtpRegistration

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AuthGatewayScreen(
    pendingOtp: PendingOtpRegistration?,
    onLogin: (email: String, password: String, onError: (String) -> Unit) -> Unit,
    onQuickRoleLogin: (UserRole) -> Unit,
    onBeginRegister: (String, String, String, String, UserRole, String, (String) -> Unit) -> Unit,
    onVerifyOtp: (String, (String) -> Unit) -> Unit,
    onCancelOtp: () -> Unit,
    onResetPassword: (email: String, newPassword: String, onSuccess: () -> Unit, onError: (String) -> Unit) -> Unit,
    onOpenBlueprint: () -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var showForgotDialog by remember { mutableStateOf(false) }

    // Login state
    var loginEmail by remember { mutableStateOf("tenant@outbroker.in") }
    var loginPassword by remember { mutableStateOf("Outbroker@123") }

    // Register state
    var regName by remember { mutableStateOf("") }
    var regEmail by remember { mutableStateOf("") }
    var regPhone by remember { mutableStateOf("") }
    var regCity by remember { mutableStateOf("Bengaluru") }
    var regPassword by remember { mutableStateOf("") }
    var regRole by remember { mutableStateOf(UserRole.TENANT) }

    // OTP state
    var otpCode by remember { mutableStateOf("") }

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

            if (pendingOtp != null) {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = PureWhite),
                    border = BorderStroke(1.dp, BorderHairline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(20.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.VerifiedUser, contentDescription = "OTP Verification", tint = OutbrokerRed)
                            Spacer(Modifier.width(8.dp))
                            Text("OTP Phone Verification", style = MaterialTheme.typography.titleLarge, color = OutbrokerRedDark)
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "Enter the 6-digit verification code sent to ${pendingOtp.phone}. (Demo verification code: ${pendingOtp.expectedOtp})",
                            style = MaterialTheme.typography.bodyMedium,
                            color = InkSecondary
                        )
                        Spacer(Modifier.height(14.dp))
                        OutlinedTextField(
                            value = otpCode,
                            onValueChange = { otpCode = it.filter { ch -> ch.isDigit() }.take(6); errorMessage = null },
                            label = { Text("6-Digit OTP") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("otp_input")
                        )
                        if (errorMessage != null) {
                            Spacer(Modifier.height(8.dp))
                            ErrorBanner(errorMessage!!)
                        }
                        Spacer(Modifier.height(16.dp))
                        Button(
                            onClick = { onVerifyOtp(otpCode) { errorMessage = it } },
                            colors = ButtonDefaults.buttonColors(containerColor = OutbrokerRed, contentColor = PureWhite),
                            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("verify_otp_button")
                        ) {
                            Text("Verify & Create ${pendingOtp.role.label} Account")
                        }
                        Spacer(Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = { otpCode = ""; errorMessage = null; onCancelOtp() },
                            modifier = Modifier.fillMaxWidth().height(48.dp)
                        ) {
                            Text("Back to Registration", color = InkPrimary)
                        }
                    }
                }
            } else {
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
                                text = { Text("Sign In", fontWeight = FontWeight.SemiBold) }
                            )
                            Tab(
                                selected = selectedTab == 1,
                                onClick = { selectedTab = 1; errorMessage = null },
                                text = { Text("Create Account", fontWeight = FontWeight.SemiBold) }
                            )
                        }

                        Column(modifier = Modifier.padding(20.dp)) {
                            if (selectedTab == 0) {
                                OutlinedTextField(
                                    value = loginEmail,
                                    onValueChange = { loginEmail = it; errorMessage = null },
                                    label = { Text("Email Address") },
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
                                    ErrorBanner(errorMessage!!)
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
                                    onClick = { showForgotDialog = true },
                                    modifier = Modifier.align(Alignment.End).testTag("forgot_password_button")
                                ) {
                                    Text("Forgot / Reset Password?", color = OutbrokerRed)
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
                                    listOf(UserRole.TENANT, UserRole.BUYER, UserRole.OWNER).forEach { role ->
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
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Spacer(Modifier.height(10.dp))
                                OutbrokerPasswordTextField(
                                    value = regPassword,
                                    onValueChange = { regPassword = it; errorMessage = null },
                                    label = "Password (min 6 characters)",
                                    inputTestTag = "reg_password_input",
                                    toggleTestTag = "reg_password_visibility_toggle"
                                )
                                if (errorMessage != null) {
                                    Spacer(Modifier.height(10.dp))
                                    ErrorBanner(errorMessage!!)
                                }
                                Spacer(Modifier.height(16.dp))
                                Button(
                                    onClick = {
                                        onBeginRegister(regName, regEmail, regPhone, regPassword, regRole, regCity) {
                                            errorMessage = it
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = OutbrokerRed, contentColor = PureWhite),
                                    modifier = Modifier.fillMaxWidth().height(50.dp).testTag("reg_continue_button")
                                ) {
                                    Text("Continue to OTP Verification")
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(20.dp))
                // Quick Connected Role Access (All 4 Roles share the same persistent relational DB)
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = PureWhite),
                    border = BorderStroke(1.dp, BorderHairline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "Quick Role Access (Connected Persistent DB)",
                            style = MaterialTheme.typography.titleSmall,
                            color = OutbrokerRedDark
                        )
                        Text(
                            text = "Test the live Owner Submission -> Admin Approval -> Tenant/Buyer Discovery workflow across all 4 roles.",
                            style = MaterialTheme.typography.bodySmall,
                            color = InkSecondary
                        )
                        Spacer(Modifier.height(12.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            QuickRoleButton(
                                label = "Tenant",
                                icon = Icons.Filled.Person,
                                onClick = { onQuickRoleLogin(UserRole.TENANT) },
                                modifier = Modifier.weight(1f).testTag("quick_role_tenant")
                            )
                            QuickRoleButton(
                                label = "Buyer",
                                icon = Icons.Filled.Key,
                                onClick = { onQuickRoleLogin(UserRole.BUYER) },
                                modifier = Modifier.weight(1f).testTag("quick_role_buyer")
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            QuickRoleButton(
                                label = "Owner",
                                icon = Icons.Filled.Apartment,
                                onClick = { onQuickRoleLogin(UserRole.OWNER) },
                                modifier = Modifier.weight(1f).testTag("quick_role_owner")
                            )
                            QuickRoleButton(
                                label = "Admin",
                                icon = Icons.Filled.AdminPanelSettings,
                                onClick = { onQuickRoleLogin(UserRole.ADMIN) },
                                modifier = Modifier.weight(1f).testTag("quick_role_admin")
                            )
                        }
                        Spacer(Modifier.height(12.dp))
                        HorizontalDivider(color = BorderHairline)
                        Spacer(Modifier.height(12.dp))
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

    if (showForgotDialog) {
        var resetEmail by remember { mutableStateOf(loginEmail) }
        var resetPass by remember { mutableStateOf("") }
        var resetErr by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { showForgotDialog = false },
            containerColor = PureWhite,
            title = { Text("Reset Account Password", color = OutbrokerRedDark) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Enter your registered email and a new password (min 6 characters).",
                        style = MaterialTheme.typography.bodySmall,
                        color = InkSecondary
                    )
                    OutlinedTextField(
                        value = resetEmail,
                        onValueChange = { resetEmail = it; resetErr = null },
                        label = { Text("Registered Email") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("reset_email_input")
                    )
                    OutbrokerPasswordTextField(
                        value = resetPass,
                        onValueChange = { resetPass = it; resetErr = null },
                        label = "New Password",
                        inputTestTag = "reset_password_input",
                        toggleTestTag = "reset_password_visibility_toggle"
                    )
                    if (resetErr != null) {
                        ErrorBanner(resetErr!!)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onResetPassword(
                            resetEmail,
                            resetPass,
                            {
                                loginEmail = resetEmail.trim()
                                loginPassword = resetPass
                                showForgotDialog = false
                            },
                            { resetErr = it }
                        )
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = OutbrokerRed, contentColor = PureWhite),
                    modifier = Modifier.testTag("confirm_reset_password_button")
                ) { Text("Update Password") }
            },
            dismissButton = {
                TextButton(onClick = { showForgotDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun QuickRoleButton(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    OutlinedButton(
        onClick = onClick,
        border = BorderStroke(1.dp, BorderHairline),
        colors = ButtonDefaults.outlinedButtonColors(containerColor = PureWhite, contentColor = InkPrimary),
        modifier = modifier.height(48.dp)
    ) {
        Icon(icon, contentDescription = label, tint = OutbrokerRed, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text(label, style = MaterialTheme.typography.labelLarge)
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
private fun ErrorBanner(message: String) {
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
