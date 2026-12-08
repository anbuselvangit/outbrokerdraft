package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.filled.MarkEmailUnread
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.UserEntity
import com.example.ui.theme.BorderHairline
import com.example.ui.theme.CanvasGrey
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.OutbrokerRed
import com.example.ui.theme.OutbrokerRedDark
import com.example.ui.theme.PureWhite
import com.example.ui.theme.StatusApprovedBg
import com.example.ui.theme.StatusApprovedText
import com.example.ui.theme.StatusPendingBg
import com.example.ui.theme.StatusPendingText
import com.example.ui.viewmodel.EmailOtpUiState

@Composable
fun OtpVerificationScreen(
    user: UserEntity,
    uiState: EmailOtpUiState,
    onSendEmailOtp: () -> Unit,
    onVerifyEmailOtp: (code: String) -> Unit,
    onCheckPhoneStatus: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    var otpCode by rememberSaveable { mutableStateOf("") }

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
                IconButton(onClick = onBack, modifier = Modifier.testTag("otp_screen_back_button")) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = InkPrimary)
                }
                Text("Account Verification", style = MaterialTheme.typography.titleMedium, color = OutbrokerRedDark)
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
                                imageVector = if (user.emailVerified) Icons.Filled.VerifiedUser else Icons.Filled.MarkEmailUnread,
                                contentDescription = "Email OTP Verification",
                                tint = OutbrokerRed
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Email OTP Verification",
                                style = MaterialTheme.typography.titleMedium,
                                color = OutbrokerRedDark
                            )
                        }

                        if (user.emailVerified) {
                            Surface(
                                color = StatusApprovedBg,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "Verified: ${user.email} is confirmed. You can submit, edit, archive, and report properties.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = StatusApprovedText,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        } else {
                            Text(
                                text = "Verify ${uiState.maskedDestination ?: user.email} with a 6-digit single-use code (expires in 10 minutes, max 5 attempts). Unverified accounts cannot submit, edit, archive, or report listings.",
                                style = MaterialTheme.typography.bodySmall,
                                color = InkSecondary
                            )

                            OutlinedTextField(
                                value = otpCode,
                                onValueChange = { otpCode = it.filter { ch -> ch.isDigit() }.take(6) },
                                label = { Text("6-Digit Email OTP") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                enabled = !uiState.isLoading,
                                modifier = Modifier.fillMaxWidth().testTag("email_otp_input")
                            )

                            if (!uiState.statusMessage.isNullOrBlank()) {
                                Surface(
                                    color = StatusApprovedBg,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = uiState.statusMessage,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = StatusApprovedText,
                                        modifier = Modifier.padding(12.dp)
                                    )
                                }
                            }

                            if (!uiState.errorMessage.isNullOrBlank()) {
                                AuthErrorBanner(uiState.errorMessage)
                            }

                            Button(
                                onClick = { onVerifyEmailOtp(otpCode) },
                                enabled = !uiState.isLoading && otpCode.length == 6,
                                colors = ButtonDefaults.buttonColors(containerColor = OutbrokerRed, contentColor = PureWhite),
                                modifier = Modifier.fillMaxWidth().height(50.dp).testTag("verify_email_otp_button")
                            ) {
                                if (uiState.isLoading) {
                                    CircularProgressIndicator(color = PureWhite, modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                                } else {
                                    Text("Verify Email Code")
                                }
                            }

                            OutlinedButton(
                                onClick = onSendEmailOtp,
                                enabled = !uiState.isLoading,
                                border = BorderStroke(1.dp, OutbrokerRed),
                                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("send_email_otp_button")
                            ) {
                                Text(
                                    text = if (uiState.codeSent) "Resend Email OTP" else "Send Email OTP",
                                    color = OutbrokerRed
                                )
                            }
                        }
                    }
                }

                // Honest Phone Verification Status Card (never claims phone verified without an SMS provider)
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = PureWhite),
                    border = BorderStroke(1.dp, BorderHairline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.PhoneAndroid, contentDescription = "Phone Verification", tint = InkSecondary)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Phone Verification (${user.phone})",
                                style = MaterialTheme.typography.titleSmall,
                                color = InkPrimary
                            )
                        }
                        Surface(
                            color = if (user.phoneVerified) StatusApprovedBg else StatusPendingBg,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = if (user.phoneVerified) {
                                    "Phone number verified."
                                } else {
                                    uiState.phoneStatusNote
                                        ?: "Phone number is currently unverified. SMS OTP delivery is not configured on this server."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = if (user.phoneVerified) StatusApprovedText else StatusPendingText,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                        if (!user.phoneVerified) {
                            OutlinedButton(
                                onClick = onCheckPhoneStatus,
                                enabled = !uiState.isLoading,
                                border = BorderStroke(1.dp, BorderHairline),
                                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("check_phone_otp_status_button")
                            ) {
                                Text("Check SMS OTP Availability", color = InkPrimary)
                            }
                        }
                    }
                }

                OutlinedButton(
                    onClick = onBack,
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("otp_continue_to_app_button")
                ) {
                    Text(if (user.emailVerified) "Done" else "Verify Later (Browse Only)", color = InkPrimary)
                }
            }
        }
    }
}
