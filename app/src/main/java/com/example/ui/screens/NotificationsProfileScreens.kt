package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Architecture
import androidx.compose.material.icons.filled.MarkEmailUnread
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.NotificationEntity
import com.example.data.model.UserEntity
import com.example.data.model.UserRole
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.SectionHeaderRow
import com.example.ui.components.formatTimestamp
import com.example.ui.theme.BorderHairline
import com.example.ui.theme.CanvasGrey
import com.example.ui.theme.InkMuted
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

@Composable
fun NotificationsCenterScreen(
    notifications: List<NotificationEntity>,
    onBack: () -> Unit,
    onMarkRead: (Long) -> Unit,
    onMarkAllRead: () -> Unit,
    onOpenProperty: (Long) -> Unit
) {
    BackHandler(onBack = onBack)

    Column(modifier = Modifier.fillMaxSize().background(CanvasGrey)) {
        Surface(color = PureWhite, shadowElevation = 2.dp, modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = InkPrimary)
                    }
                    Text("Notifications", style = MaterialTheme.typography.titleMedium, color = OutbrokerRedDark)
                }
                if (notifications.any { !it.isRead }) {
                    OutlinedButton(onClick = onMarkAllRead, border = BorderStroke(1.dp, OutbrokerRed)) {
                        Text("Mark All Read", color = OutbrokerRed, style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }

        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            if (notifications.isEmpty()) {
                item {
                    EmptyStatePanel(
                        icon = Icons.Filled.Notifications,
                        title = "All Caught Up",
                        message = "Approval updates, enquiries, and visit confirmations appear here."
                    )
                }
            } else {
                items(notifications, key = { it.id }) { notif ->
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = if (notif.isRead) PureWhite else OutbrokerRedContainer.copy(alpha = 0.45f)),
                        border = BorderStroke(1.dp, if (notif.isRead) BorderHairline else OutbrokerRed.copy(alpha = 0.35f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                onMarkRead(notif.id)
                                notif.relatedPropertyId?.let(onOpenProperty)
                            }
                    ) {
                        Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.Top) {
                            if (!notif.isRead) {
                                Box(
                                    modifier = Modifier
                                        .padding(top = 5.dp)
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(OutbrokerRed)
                                )
                                Spacer(Modifier.width(10.dp))
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(notif.title, style = MaterialTheme.typography.titleSmall, color = InkPrimary)
                                Spacer(Modifier.height(2.dp))
                                Text(notif.body, style = MaterialTheme.typography.bodySmall, color = InkSecondary)
                                Spacer(Modifier.height(4.dp))
                                Text(formatTimestamp(notif.createdAt), style = MaterialTheme.typography.labelSmall, color = InkMuted)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ProfileAndRoleHubScreen(
    user: UserEntity,
    backendBaseUrl: String = com.example.BuildConfig.OUTBROKER_API_BASE_URL,
    backendHealthStatus: String? = null,
    hasBackendToken: Boolean = false,
    isSyncingBackend: Boolean = false,
    onSaveBackendUrl: (String) -> Unit = {},
    onCheckBackendHealth: (String) -> Unit = {},
    onSyncBackend: () -> Unit = {},
    onOpenEmailVerification: () -> Unit = {},
    onOpenBlueprint: () -> Unit,
    onOpenDebugAdminSandbox: (() -> Unit)? = null,
    onLogout: () -> Unit
) {
    var serverUrlInput by androidx.compose.runtime.remember(backendBaseUrl) {
        androidx.compose.runtime.mutableStateOf(backendBaseUrl)
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxSize().background(CanvasGrey)
    ) {
        item {
            SectionHeaderRow(
                title = "Account & Role Access",
                subtitle = "Customer roles connected to OUTBROKER backend (Tenant, Buyer, Owner, Seller, Broker)"
            )
        }
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = PureWhite),
                border = BorderStroke(1.dp, BorderHairline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier.size(54.dp).clip(CircleShape).background(OutbrokerRedContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Filled.Person, contentDescription = null, tint = OutbrokerRed, modifier = Modifier.size(28.dp))
                        }
                        Spacer(Modifier.width(14.dp))
                        Column {
                            Text(user.fullName, style = MaterialTheme.typography.titleLarge, color = InkPrimary)
                            Surface(color = OutbrokerRed, shape = RoundedCornerShape(50)) {
                                Text(
                                    text = user.roleEnum.badge,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = PureWhite,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }
                    HorizontalDivider(color = BorderHairline)
                    Text("Email: ${user.email}", style = MaterialTheme.typography.bodyMedium, color = InkSecondary)
                    Text("Phone: ${user.phone}", style = MaterialTheme.typography.bodyMedium, color = InkSecondary)
                    Text("City: ${user.city}", style = MaterialTheme.typography.bodyMedium, color = InkSecondary)
                    Surface(
                        color = if (user.emailVerified) StatusApprovedBg else StatusPendingBg,
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = "Status: ${user.statusEnum.label}" +
                                (if (user.emailVerified) " • Email Verified" else " • Email Unverified") +
                                (if (user.phoneVerified) " • Phone Verified" else " • Phone Unverified") +
                                (if (hasBackendToken) " • Encrypted JWT Active" else ""),
                            style = MaterialTheme.typography.labelMedium,
                            color = if (user.emailVerified) StatusApprovedText else StatusPendingText,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
            }
        }

        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = PureWhite),
                border = BorderStroke(1.dp, BorderHairline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Spring Boot Backend & Live Sync",
                        style = MaterialTheme.typography.titleMedium,
                        color = OutbrokerRedDark
                    )
                    Text(
                        text = "Connect to your local PostgreSQL/Spring Boot server (Emulator: http://10.0.2.2:8080/api/v1/, Physical Phone: http://<LAN-IP>:8080/api/v1/) to sync approved listings and submit properties to the Admin Web Approval Queue.",
                        style = MaterialTheme.typography.bodySmall,
                        color = InkSecondary
                    )
                    androidx.compose.material3.OutlinedTextField(
                        value = serverUrlInput,
                        onValueChange = { serverUrlInput = it },
                        label = { Text("Backend API Base URL") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("backend_base_url_input")
                    )
                    if (!backendHealthStatus.isNullOrBlank()) {
                        Surface(
                            color = OutbrokerRedContainer.copy(alpha = 0.45f),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = backendHealthStatus,
                                style = MaterialTheme.typography.bodySmall,
                                color = InkPrimary,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = { onCheckBackendHealth(serverUrlInput) },
                            border = BorderStroke(1.dp, OutbrokerRed),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = OutbrokerRed),
                            modifier = Modifier.weight(1f).height(46.dp).testTag("test_backend_health_button")
                        ) {
                            Text("Test Health", style = MaterialTheme.typography.labelMedium)
                        }
                        Button(
                            onClick = {
                                onSaveBackendUrl(serverUrlInput)
                                onSyncBackend()
                            },
                            enabled = !isSyncingBackend,
                            colors = ButtonDefaults.buttonColors(containerColor = OutbrokerRed, contentColor = PureWhite),
                            modifier = Modifier.weight(1f).height(46.dp).testTag("sync_backend_now_button")
                        ) {
                            Text(
                                if (isSyncingBackend) "Syncing..." else "Sync Now",
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                    }
                }
            }
        }

        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = PureWhite),
                border = BorderStroke(1.dp, BorderHairline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = if (user.emailVerified) Icons.Filled.VerifiedUser else Icons.Filled.MarkEmailUnread,
                            contentDescription = null,
                            tint = OutbrokerRed
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Email & Phone Verification", style = MaterialTheme.typography.titleMedium, color = OutbrokerRedDark)
                    }
                    Text(
                        text = if (user.emailVerified) {
                            "Your email address is verified. Phone verification remains unverified unless an SMS gateway is configured."
                        } else {
                            "Verify your email address via 6-digit OTP to submit, edit, archive, or report properties."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = InkSecondary
                    )
                    Button(
                        onClick = onOpenEmailVerification,
                        colors = ButtonDefaults.buttonColors(containerColor = OutbrokerRed, contentColor = PureWhite),
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("profile_verify_email_button")
                    ) {
                        Text(if (user.emailVerified) "View Verification Status" else "Verify Email via OTP")
                    }
                }
            }
        }

        item {
            OutlinedButton(
                onClick = onOpenBlueprint,
                border = BorderStroke(1.5.dp, OutbrokerRed),
                colors = ButtonDefaults.outlinedButtonColors(containerColor = PureWhite, contentColor = OutbrokerRed),
                modifier = Modifier.fillMaxWidth().height(50.dp).testTag("profile_open_blueprint")
            ) {
                Icon(Icons.Filled.Architecture, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Explore 18-Section Blueprint & SQL/API Docs")
            }
        }

        if (com.example.BuildConfig.DEBUG && onOpenDebugAdminSandbox != null) {
            item {
                OutlinedButton(
                    onClick = onOpenDebugAdminSandbox,
                    border = BorderStroke(1.5.dp, StatusPendingText),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = StatusPendingBg,
                        contentColor = StatusPendingText
                    ),
                    modifier = Modifier.fillMaxWidth().height(50.dp).testTag("debug_preview_admin_dashboard_button")
                ) {
                    Icon(Icons.Filled.VerifiedUser, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Preview Admin Approval Dashboard (Debug)", fontWeight = FontWeight.SemiBold)
                }
            }
        }

        item {
            Button(
                onClick = onLogout,
                colors = ButtonDefaults.buttonColors(containerColor = OutbrokerRed, contentColor = PureWhite),
                modifier = Modifier.fillMaxWidth().height(50.dp).testTag("logout_button")
            ) {
                Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Sign Out")
            }
        }
    }
}
