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
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.SwapHoriz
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
    onSwitchRoleAccount: (UserRole) -> Unit,
    onOpenBlueprint: () -> Unit,
    onLogout: () -> Unit
) {
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxSize().background(CanvasGrey)
    ) {
        item {
            SectionHeaderRow(
                title = "Account & Role Access",
                subtitle = "Persistent relational storage active across all 4 roles"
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
                    Surface(color = StatusApprovedBg, shape = RoundedCornerShape(8.dp)) {
                        Text(
                            text = "Account Status: ${user.statusEnum.label} • OTP Verified",
                            style = MaterialTheme.typography.labelMedium,
                            color = StatusApprovedText,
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
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.SwapHoriz, contentDescription = null, tint = OutbrokerRed)
                        Spacer(Modifier.width(8.dp))
                        Text("Switch Role Dashboard (Same Connected DB)", style = MaterialTheme.typography.titleMedium, color = OutbrokerRedDark)
                    }
                    Text(
                        text = "Test end-to-end integration: post a listing as Owner -> verify & approve as Admin -> discover live as Tenant or Buyer.",
                        style = MaterialTheme.typography.bodySmall,
                        color = InkSecondary
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        RoleSwitchChip(UserRole.TENANT, user.roleEnum == UserRole.TENANT, onSwitchRoleAccount, Modifier.weight(1f))
                        RoleSwitchChip(UserRole.BUYER, user.roleEnum == UserRole.BUYER, onSwitchRoleAccount, Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        RoleSwitchChip(UserRole.OWNER, user.roleEnum == UserRole.OWNER, onSwitchRoleAccount, Modifier.weight(1f))
                        RoleSwitchChip(UserRole.ADMIN, user.roleEnum == UserRole.ADMIN, onSwitchRoleAccount, Modifier.weight(1f))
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

@Composable
private fun RoleSwitchChip(
    role: UserRole,
    isCurrent: Boolean,
    onSelect: (UserRole) -> Unit,
    modifier: Modifier = Modifier
) {
    if (isCurrent) {
        Button(
            onClick = {},
            colors = ButtonDefaults.buttonColors(containerColor = OutbrokerRed, contentColor = PureWhite),
            modifier = modifier.height(46.dp)
        ) {
            Text("${role.label} (Active)", style = MaterialTheme.typography.labelMedium)
        }
    } else {
        OutlinedButton(
            onClick = { onSelect(role) },
            border = BorderStroke(1.dp, BorderHairline),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = InkPrimary),
            modifier = modifier.height(46.dp).testTag("switch_role_${role.name.lowercase()}")
        ) {
            Text(role.label, style = MaterialTheme.typography.labelMedium)
        }
    }
}
