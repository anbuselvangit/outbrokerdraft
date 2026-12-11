package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.GppBad
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PersonOff
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.DatabaseSeeder
import com.example.data.model.AdminActivityLogEntity
import com.example.data.model.AdminAnalytics
import com.example.data.model.AdminSection
import com.example.data.model.ApprovalHistoryEntity
import com.example.data.model.DocumentVerificationStatus
import com.example.data.model.DuplicateMatch
import com.example.data.model.GpsVerificationLogEntity
import com.example.data.model.GpsVerificationResult
import com.example.data.model.PhotoVerificationStatus
import com.example.data.model.PropertyDocumentEntity
import com.example.data.model.PropertyEntity
import com.example.data.model.PropertyFull
import com.example.data.model.PropertyLocationHistoryEntity
import com.example.data.model.PropertyStatus
import com.example.data.model.ReportStatus
import com.example.data.model.ReportWithDetails
import com.example.data.model.UserEntity
import com.example.data.model.UserStatus
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.KpiMetricCard
import com.example.ui.components.PropertyMediaImage
import com.example.ui.components.PropertyStatusBadge
import com.example.ui.components.SectionHeaderRow
import com.example.ui.components.formatInrPrice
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
import com.example.ui.theme.StatusChangesBg
import com.example.ui.theme.StatusChangesText
import com.example.ui.theme.StatusPendingBg
import com.example.ui.theme.StatusPendingText
import com.example.ui.theme.StatusRejectedBg
import com.example.ui.theme.StatusRejectedText
import com.example.ui.theme.SurfaceMuted
import java.util.Locale

@Composable
fun AdminControlCenterScreen(
    activeSection: AdminSection,
    analytics: AdminAnalytics,
    users: List<UserEntity>,
    allProperties: List<PropertyFull>,
    approvalHistory: List<ApprovalHistoryEntity>,
    gpsLogs: List<GpsVerificationLogEntity>,
    locationHistory: List<PropertyLocationHistoryEntity>,
    documents: List<PropertyDocumentEntity>,
    reports: List<ReportWithDetails>,
    activityLogs: List<AdminActivityLogEntity>,
    settings: Map<String, String>,
    getDuplicateMatches: (PropertyEntity) -> List<DuplicateMatch>,
    onSelectSection: (AdminSection) -> Unit,
    onOpenPropertyDetail: (Long) -> Unit,
    onDecideProperty: (Long, PropertyStatus, String) -> Unit,
    onVerifyDocument: (Long, DocumentVerificationStatus, String) -> Unit,
    onToggleUserStatus: (Long, String) -> Unit,
    onResolveReport: (Long, Long, ReportStatus, Boolean, String) -> Unit,
    onUpdateSetting: (String, String) -> Unit,
    onDeleteProperty: (Long) -> Unit,
    backendHealthStatus: String? = null,
    onTestBackendHealth: (String) -> Unit = {}
) {
    var selectedReviewPropertyId by remember { mutableStateOf<Long?>(null) }

    Column(modifier = Modifier.fillMaxSize().background(CanvasGrey)) {
        // Complete 11-Section Mandatory Admin Panel Navigation Strip
        Surface(color = PureWhite, shadowElevation = 2.dp, modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(vertical = 8.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AdminSection.entries.forEach { sec ->
                        val badgeCount = when (sec) {
                            AdminSection.PENDING_PROPERTIES, AdminSection.APPROVAL_VERIFICATION -> analytics.pendingProperties
                            AdminSection.REPORTED_PROPERTIES -> analytics.openReports
                            else -> 0
                        }
                        FilterChip(
                            selected = activeSection == sec,
                            onClick = { onSelectSection(sec) },
                            label = {
                                Text(
                                    text = "${sec.number}. ${sec.shortTitle}" + if (badgeCount > 0) " ($badgeCount)" else "",
                                    fontWeight = if (activeSection == sec) FontWeight.Bold else FontWeight.Medium
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = OutbrokerRed,
                                selectedLabelColor = PureWhite,
                                containerColor = SurfaceMuted,
                                labelColor = InkPrimary
                            ),
                            modifier = Modifier.testTag("admin_nav_${sec.name.lowercase()}")
                        )
                    }
                }
            }
        }

        // Section Router (All 11 Mandatory Sections)
        when (activeSection) {
            AdminSection.DASHBOARD -> AdminDashboardSection(
                analytics = analytics,
                recentLogs = activityLogs.take(5),
                onNavigate = onSelectSection
            )
            AdminSection.USER_MANAGEMENT -> AdminUserManagementSection(
                users = users,
                onToggleUserStatus = onToggleUserStatus
            )
            AdminSection.PROPERTY_MANAGEMENT -> AdminPropertyListSection(
                title = "3. Property Management (All Listings)",
                subtitle = "Master inventory across every status",
                properties = allProperties,
                onReviewInApprovalCenter = {
                    selectedReviewPropertyId = it
                    onSelectSection(AdminSection.APPROVAL_VERIFICATION)
                },
                onOpenDetail = onOpenPropertyDetail,
                onDelete = onDeleteProperty
            )
            AdminSection.APPROVAL_VERIFICATION -> {
                val pendingCandidates = allProperties.filter {
                    it.property.statusEnum == PropertyStatus.PENDING_APPROVAL ||
                        it.property.statusEnum == PropertyStatus.RESUBMITTED ||
                        it.property.statusEnum == PropertyStatus.PENDING_LOCATION_VERIFICATION ||
                        it.property.statusEnum == PropertyStatus.CHANGES_REQUESTED
                }
                val activeTarget = allProperties.firstOrNull { it.property.id == selectedReviewPropertyId }
                    ?: pendingCandidates.firstOrNull()
                    ?: allProperties.firstOrNull()

                AdminApprovalVerificationWorkbench(
                    target = activeTarget,
                    queue = pendingCandidates,
                    approvalHistory = approvalHistory.filter { it.propertyId == activeTarget?.property?.id },
                    propertyGpsLogs = gpsLogs.filter { it.propertyId == activeTarget?.property?.id },
                    propertyLocationHistory = locationHistory.filter { it.propertyId == activeTarget?.property?.id },
                    propertyDocuments = documents.filter { it.propertyId == activeTarget?.property?.id },
                    duplicates = activeTarget?.let { getDuplicateMatches(it.property) }.orEmpty(),
                    onSelectTarget = { selectedReviewPropertyId = it },
                    onDecide = { id, status, reason ->
                        onDecideProperty(id, status, reason)
                        selectedReviewPropertyId = null
                    },
                    onVerifyDocument = onVerifyDocument
                )
            }
            AdminSection.PENDING_PROPERTIES -> AdminPropertyListSection(
                title = "5. Pending Properties Queue",
                subtitle = "Hidden from Tenant & Buyer search until Admin approval",
                properties = allProperties.filter {
                    it.property.statusEnum == PropertyStatus.PENDING_APPROVAL ||
                        it.property.statusEnum == PropertyStatus.RESUBMITTED ||
                        it.property.statusEnum == PropertyStatus.PENDING_LOCATION_VERIFICATION ||
                        it.property.statusEnum == PropertyStatus.CHANGES_REQUESTED
                },
                onReviewInApprovalCenter = {
                    selectedReviewPropertyId = it
                    onSelectSection(AdminSection.APPROVAL_VERIFICATION)
                },
                onOpenDetail = onOpenPropertyDetail,
                onDelete = null
            )
            AdminSection.APPROVED_PROPERTIES -> AdminPropertyListSection(
                title = "6. Approved Properties (Published Live)",
                subtitle = "Verified listings visible in Tenant & Buyer discovery",
                properties = allProperties.filter { it.property.statusEnum == PropertyStatus.APPROVED },
                onReviewInApprovalCenter = {
                    selectedReviewPropertyId = it
                    onSelectSection(AdminSection.APPROVAL_VERIFICATION)
                },
                onOpenDetail = onOpenPropertyDetail,
                onDelete = null
            )
            AdminSection.REJECTED_PROPERTIES -> AdminPropertyListSection(
                title = "7. Rejected Properties Registry",
                subtitle = "Hidden listings with stored rejection reasons, timestamps & admin IDs",
                properties = allProperties.filter { it.property.statusEnum == PropertyStatus.REJECTED },
                onReviewInApprovalCenter = {
                    selectedReviewPropertyId = it
                    onSelectSection(AdminSection.APPROVAL_VERIFICATION)
                },
                onOpenDetail = onOpenPropertyDetail,
                onDelete = onDeleteProperty
            )
            AdminSection.REPORTED_PROPERTIES -> AdminReportedPropertiesSection(
                reports = reports,
                onResolveReport = onResolveReport,
                onInspectProperty = {
                    selectedReviewPropertyId = it
                    onSelectSection(AdminSection.APPROVAL_VERIFICATION)
                }
            )
            AdminSection.ANALYTICS -> AdminAnalyticsSection(analytics = analytics)
            AdminSection.ACTIVITY_LOGS -> AdminActivityLogsSection(logs = activityLogs)
            AdminSection.SETTINGS -> AdminSettingsSection(
                settings = settings,
                backendHealthStatus = backendHealthStatus,
                onUpdateSetting = onUpdateSetting,
                onTestBackendHealth = onTestBackendHealth
            )
        }
    }
}

@Composable
private fun AdminDashboardSection(
    analytics: AdminAnalytics,
    recentLogs: List<AdminActivityLogEntity>,
    onNavigate: (AdminSection) -> Unit
) {
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            SectionHeaderRow(
                title = "1. Admin Governance Dashboard",
                subtitle = "Mandatory Pre-Publication Approval Gate Active"
            )
        }
        if (analytics.pendingProperties > 0) {
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = StatusPendingBg),
                    border = BorderStroke(1.dp, StatusPendingText.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${analytics.pendingProperties} Pending Property Approvals",
                                style = MaterialTheme.typography.titleMedium,
                                color = StatusPendingText,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Blocked from public search until verified.",
                                style = MaterialTheme.typography.bodySmall,
                                color = StatusPendingText
                            )
                        }
                        Button(
                            onClick = { onNavigate(AdminSection.APPROVAL_VERIFICATION) },
                            colors = ButtonDefaults.buttonColors(containerColor = OutbrokerRed, contentColor = PureWhite),
                            modifier = Modifier.testTag("admin_open_approval_queue")
                        ) {
                            Text("Review Now")
                        }
                    }
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                KpiMetricCard(
                    "Pending Review",
                    analytics.pendingProperties.toString(),
                    StatusPendingText,
                    "Tap to inspect",
                    onClick = { onNavigate(AdminSection.PENDING_PROPERTIES) },
                    modifier = Modifier.weight(1f)
                )
                KpiMetricCard(
                    "Approved Live",
                    analytics.approvedProperties.toString(),
                    StatusApprovedText,
                    "Public catalog",
                    onClick = { onNavigate(AdminSection.APPROVED_PROPERTIES) },
                    modifier = Modifier.weight(1f)
                )
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                KpiMetricCard(
                    "Rejected",
                    analytics.rejectedProperties.toString(),
                    StatusRejectedText,
                    "Hidden listings",
                    onClick = { onNavigate(AdminSection.REJECTED_PROPERTIES) },
                    modifier = Modifier.weight(1f)
                )
                KpiMetricCard(
                    "Open Reports",
                    analytics.openReports.toString(),
                    OutbrokerRed,
                    "Flagged abuse",
                    onClick = { onNavigate(AdminSection.REPORTED_PROPERTIES) },
                    modifier = Modifier.weight(1f)
                )
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                KpiMetricCard(
                    "Total Users",
                    analytics.totalUsers.toString(),
                    InkPrimary,
                    "${analytics.suspendedUsers} suspended",
                    onClick = { onNavigate(AdminSection.USER_MANAGEMENT) },
                    modifier = Modifier.weight(1f)
                )
                KpiMetricCard(
                    "GPS Audit Logs",
                    "${analytics.verifiedGpsLogs}✓ / ${analytics.rejectedGpsLogs}✗",
                    StatusApprovedText,
                    "${analytics.pendingDocuments} docs pending",
                    onClick = { onNavigate(AdminSection.APPROVAL_VERIFICATION) },
                    modifier = Modifier.weight(1f)
                )
            }
        }
        item {
            Spacer(Modifier.height(4.dp))
            SectionHeaderRow(
                title = "Recent Audit Trail",
                actionLabel = "View All Logs",
                onAction = { onNavigate(AdminSection.ACTIVITY_LOGS) }
            )
        }
        items(recentLogs, key = { it.id }) { log ->
            AuditLogCard(log)
        }
    }
}

@Composable
private fun AdminApprovalVerificationWorkbench(
    target: PropertyFull?,
    queue: List<PropertyFull>,
    approvalHistory: List<ApprovalHistoryEntity>,
    propertyGpsLogs: List<GpsVerificationLogEntity>,
    propertyLocationHistory: List<PropertyLocationHistoryEntity>,
    propertyDocuments: List<PropertyDocumentEntity>,
    duplicates: List<DuplicateMatch>,
    onSelectTarget: (Long) -> Unit,
    onDecide: (Long, PropertyStatus, String) -> Unit,
    onVerifyDocument: (Long, DocumentVerificationStatus, String) -> Unit
) {
    var checkPhotos by remember(target?.property?.id) { mutableStateOf(false) }
    var checkLocation by remember(target?.property?.id) { mutableStateOf(false) }
    var checkPrice by remember(target?.property?.id) { mutableStateOf(false) }
    var checkOwner by remember(target?.property?.id) { mutableStateOf(false) }

    var pendingDecisionType by remember { mutableStateOf<PropertyStatus?>(null) }
    var reasonInput by remember { mutableStateOf("") }
    var rejectingDocId by remember { mutableStateOf<Long?>(null) }
    var docRejectReason by remember { mutableStateOf("") }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            SectionHeaderRow(
                title = "4. Property Approval & Verification Center",
                subtitle = "No property publishes without verified Admin approval"
            )
        }

        if (queue.isNotEmpty()) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    queue.forEach { item ->
                        FilterChip(
                            selected = target?.property?.id == item.property.id,
                            onClick = { onSelectTarget(item.property.id) },
                            label = { Text("#${item.property.id} ${item.property.locality}") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = OutbrokerRedContainer,
                                selectedLabelColor = OutbrokerRed
                            )
                        )
                    }
                }
            }
        }

        if (target == null) {
            item {
                EmptyStatePanel(
                    icon = Icons.Filled.VerifiedUser,
                    title = "Approval Queue Clear",
                    message = "All owner property submissions have been verified."
                )
            }
        } else {
            val p = target.property
            // Duplicate Detection Warning Banner
            if (duplicates.isNotEmpty()) {
                item {
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = StatusRejectedBg),
                        border = BorderStroke(1.dp, StatusRejectedText.copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Filled.Warning, contentDescription = "Duplicate Warning", tint = StatusRejectedText)
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "Duplicate Listing Alert (${duplicates.size} match)",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = StatusRejectedText,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Spacer(Modifier.height(6.dp))
                            duplicates.forEach { match ->
                                Text(
                                    text = "• Matches #${match.matchingPropertyId} '${match.matchingTitle}': ${match.reason}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = StatusRejectedText
                                )
                            }
                        }
                    }
                }
            }

            // Full Property Inspection Card
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = PureWhite),
                    border = BorderStroke(1.dp, BorderHairline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Listing #${p.id} • ${p.purposeEnum.label}", style = MaterialTheme.typography.labelLarge, color = OutbrokerRed)
                            PropertyStatusBadge(status = p.statusEnum)
                        }
                        Text(p.title, style = MaterialTheme.typography.titleLarge, color = InkPrimary)

                        // Image Inspection Strip with GPS Verification Evidence
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            target.images.ifEmpty {
                                listOf(com.example.data.model.PropertyImageEntity(propertyId = p.id, imageRef = "drawable:apartment"))
                            }.forEach { img ->
                                val isGpsVerified = img.verificationEnum == PhotoVerificationStatus.VERIFIED
                                Column(modifier = Modifier.width(144.dp)) {
                                    Box(modifier = Modifier.fillMaxWidth().height(92.dp)) {
                                        PropertyMediaImage(
                                            imageRef = img.imageRef,
                                            contentDescription = "Inspection photo",
                                            modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(10.dp))
                                        )
                                        Surface(
                                            color = if (isGpsVerified) StatusApprovedBg else StatusRejectedBg,
                                            shape = RoundedCornerShape(6.dp),
                                            modifier = Modifier.align(Alignment.TopStart).padding(5.dp)
                                        ) {
                                            Text(
                                                text = if (isGpsVerified) "GPS Verified" else "Unverified",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (isGpsVerified) StatusApprovedText else StatusRejectedText,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                    Spacer(Modifier.height(3.dp))
                                    Text(
                                        text = if (isGpsVerified && img.distanceMeters != null) {
                                            "Dist: %.1fm • ±%.1fm".format(Locale.US, img.distanceMeters, img.gpsAccuracyMeters ?: 0f)
                                        } else {
                                            "No geofence proof"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = InkMuted
                                    )
                                }
                            }
                        }

                        HorizontalDivider(color = BorderHairline)
                        InspectRow("Price / Rent", "${formatInrPrice(p.priceAmount, p.purposeEnum)} (Deposit: ₹${p.depositAmount})")
                        InspectRow("Specs", "${p.bhk} BHK • ${p.bathrooms} Bath • ${p.areaSqft} sq.ft. (₹${p.pricePerSqft}/sq.ft.)")
                        InspectRow("Ownership", p.ownershipInfo)
                        InspectRow("Location", "${p.address}, ${p.city}")
                        InspectRow("GPS Geofence", "%.5f, %.5f (Radius: %.0fm • Verified: %s)".format(Locale.US, p.latitude, p.longitude, p.geofenceRadiusMeters, if (p.locationVerified) "YES" else "NO"))
                        InspectRow("Owner Identity", "${target.ownerName} • ${target.ownerPhone} • ${target.ownerEmail}")
                        InspectRow("Submitted At", formatTimestamp(p.updatedAt))
                        Text(p.description, style = MaterialTheme.typography.bodySmall, color = InkSecondary)
                        if (p.statusEnum != PropertyStatus.APPROVED) {
                            HorizontalDivider(color = BorderHairline)
                            Button(
                                onClick = {
                                    onDecide(
                                        p.id,
                                        PropertyStatus.APPROVED,
                                        "House photos & property details verified. Approved and published live."
                                    )
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = StatusApprovedText, contentColor = PureWhite),
                                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("admin_quick_approve_button")
                            ) {
                                Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Approve & Publish Live", fontWeight = FontWeight.Bold)
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = {
                                        reasonInput = ""
                                        pendingDecisionType = PropertyStatus.CHANGES_REQUESTED
                                    },
                                    border = BorderStroke(1.dp, StatusChangesText),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = StatusChangesText),
                                    modifier = Modifier.weight(1f).height(48.dp).testTag("admin_quick_changes_button")
                                ) {
                                    Icon(Icons.Filled.EditNote, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Changes")
                                }
                                Button(
                                    onClick = {
                                        reasonInput = ""
                                        pendingDecisionType = PropertyStatus.REJECTED
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = OutbrokerRed, contentColor = PureWhite),
                                    modifier = Modifier.weight(1f).height(48.dp).testTag("admin_quick_reject_button")
                                ) {
                                    Icon(Icons.Filled.GppBad, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Reject")
                                }
                            }
                        }
                    }
                }
            }

            // Private Ownership & Legal Document Verification Panel
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = PureWhite),
                    border = BorderStroke(1.dp, BorderHairline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Private Legal Documents (${propertyDocuments.size})", style = MaterialTheme.typography.titleMedium, color = OutbrokerRedDark)
                        if (propertyDocuments.isEmpty()) {
                            Text("No ownership or registration documents uploaded yet.", style = MaterialTheme.typography.bodySmall, color = InkMuted)
                        } else {
                            propertyDocuments.forEach { doc ->
                                val (bg, fg) = when (doc.statusEnum) {
                                    DocumentVerificationStatus.APPROVED -> StatusApprovedBg to StatusApprovedText
                                    DocumentVerificationStatus.REJECTED -> StatusRejectedBg to StatusRejectedText
                                    DocumentVerificationStatus.PENDING -> StatusPendingBg to StatusPendingText
                                }
                                Surface(color = SurfaceMuted, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                            Text("${doc.typeEnum.label}: ${doc.fileName}", style = MaterialTheme.typography.labelLarge, color = InkPrimary, modifier = Modifier.weight(1f))
                                            Surface(color = bg, shape = RoundedCornerShape(50)) {
                                                Text(doc.statusEnum.label, style = MaterialTheme.typography.labelSmall, color = fg, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp))
                                            }
                                        }
                                        Text("${doc.mimeType} • ${doc.fileSizeBytes / 1024} KB • ${formatTimestamp(doc.createdAt)}", style = MaterialTheme.typography.labelSmall, color = InkMuted)
                                        if (!doc.reviewNote.isNullOrBlank()) {
                                            Text("Note: ${doc.reviewNote}", style = MaterialTheme.typography.bodySmall, color = fg)
                                        }
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Button(
                                                onClick = { onVerifyDocument(doc.id, DocumentVerificationStatus.APPROVED, "Ownership document verified against listing.") },
                                                colors = ButtonDefaults.buttonColors(containerColor = StatusApprovedText, contentColor = PureWhite),
                                                modifier = Modifier.weight(1f).testTag("admin_approve_doc_${doc.id}")
                                            ) { Text("Approve Doc") }
                                            OutlinedButton(
                                                onClick = {
                                                    docRejectReason = ""
                                                    rejectingDocId = doc.id
                                                },
                                                border = BorderStroke(1.dp, OutbrokerRed),
                                                colors = ButtonDefaults.outlinedButtonColors(contentColor = OutbrokerRed),
                                                modifier = Modifier.weight(1f).testTag("admin_reject_doc_${doc.id}")
                                            ) { Text("Reject Doc") }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // GPS Verification Audit Logs & Location Change History
            if (propertyGpsLogs.isNotEmpty() || propertyLocationHistory.isNotEmpty()) {
                item {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = PureWhite),
                        border = BorderStroke(1.dp, BorderHairline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("GPS Verification Logs (${propertyGpsLogs.size}) & Location History (${propertyLocationHistory.size})", style = MaterialTheme.typography.titleMedium, color = OutbrokerRedDark)
                            propertyGpsLogs.take(5).forEach { log ->
                                val ok = log.resultEnum == GpsVerificationResult.VERIFIED
                                Surface(color = if (ok) StatusApprovedBg else StatusRejectedBg, shape = RoundedCornerShape(8.dp), modifier = Modifier.fillMaxWidth()) {
                                    Column(modifier = Modifier.padding(10.dp)) {
                                        Text("${log.resultEnum.label} • ${formatTimestamp(log.createdAt)}", style = MaterialTheme.typography.labelSmall, color = if (ok) StatusApprovedText else StatusRejectedText, fontWeight = FontWeight.Bold)
                                        Text(log.reason, style = MaterialTheme.typography.bodySmall, color = if (ok) StatusApprovedText else StatusRejectedText)
                                    }
                                }
                            }
                            if (propertyLocationHistory.isNotEmpty()) {
                                HorizontalDivider(color = BorderHairline)
                                propertyLocationHistory.take(4).forEach { lh ->
                                    Text(
                                        text = "Location: %.5f, %.5f (%.0fm) — %s (%s)".format(Locale.US, lh.newLat, lh.newLng, lh.geofenceRadiusMeters, lh.note, lh.changedByName),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = InkSecondary
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Verification Checklist + Decision Controls
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = PureWhite),
                    border = BorderStroke(1.dp, BorderHairline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text("Mandatory Verification Checklist", style = MaterialTheme.typography.titleMedium, color = OutbrokerRedDark)
                        ChecklistRow("Photos verified authentic & unwatermarked", checkPhotos) { checkPhotos = it }
                        ChecklistRow("Location address & PostGIS coordinates validated", checkLocation) { checkLocation = it }
                        ChecklistRow("Rent/Price aligns with locality benchmark", checkPrice) { checkPrice = it }
                        ChecklistRow("Direct Owner identity verified (no broker)", checkOwner) { checkOwner = it }

                        Spacer(Modifier.height(12.dp))
                        Button(
                            onClick = { onDecide(p.id, PropertyStatus.APPROVED, "Verified images, coordinates, price & direct owner identity. Approved for public discovery.") },
                            colors = ButtonDefaults.buttonColors(containerColor = StatusApprovedText, contentColor = PureWhite),
                            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("admin_approve_button")
                        ) {
                            Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Approve & Publish Live")
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = {
                                    reasonInput = ""
                                    pendingDecisionType = PropertyStatus.CHANGES_REQUESTED
                                },
                                border = BorderStroke(1.dp, StatusChangesText),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = StatusChangesText),
                                modifier = Modifier.weight(1f).height(48.dp).testTag("admin_request_changes_button")
                            ) {
                                Icon(Icons.Filled.EditNote, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Request Changes")
                            }
                            Button(
                                onClick = {
                                    reasonInput = ""
                                    pendingDecisionType = PropertyStatus.REJECTED
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = OutbrokerRed, contentColor = PureWhite),
                                modifier = Modifier.weight(1f).height(48.dp).testTag("admin_reject_button")
                            ) {
                                Icon(Icons.Filled.GppBad, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Reject")
                            }
                        }
                    }
                }
            }

            // Approval History
            if (approvalHistory.isNotEmpty()) {
                item {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = PureWhite),
                        border = BorderStroke(1.dp, BorderHairline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text("Approval History Ledger", style = MaterialTheme.typography.titleMedium, color = OutbrokerRedDark)
                            Spacer(Modifier.height(8.dp))
                            approvalHistory.forEach { h ->
                                Text("${h.previousStatus} → ${h.newStatus}", style = MaterialTheme.typography.labelLarge, color = InkPrimary)
                                Text(h.decisionNote, style = MaterialTheme.typography.bodySmall, color = InkSecondary)
                                Text("${h.adminName} • ${formatTimestamp(h.createdAt)}", style = MaterialTheme.typography.labelSmall, color = InkMuted)
                                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), color = BorderHairline)
                            }
                        }
                    }
                }
            }
        }
    }

    if (pendingDecisionType != null && target != null) {
        val isReject = pendingDecisionType == PropertyStatus.REJECTED
        AlertDialog(
            onDismissRequest = { pendingDecisionType = null },
            containerColor = PureWhite,
            title = {
                Text(
                    if (isReject) "Mandatory Rejection Reason" else "Request Changes from Owner",
                    color = OutbrokerRedDark
                )
            },
            text = {
                Column {
                    Text(
                        text = if (isReject) "Rejected listings stay hidden and this reason is logged and sent to the Owner."
                        else "Explain what the Owner must fix before resubmitting.",
                        style = MaterialTheme.typography.bodySmall,
                        color = InkSecondary
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = reasonInput,
                        onValueChange = { reasonInput = it },
                        label = { Text(if (isReject) "Rejection Reason *" else "Required Changes *") },
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth().testTag("admin_reason_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (reasonInput.isNotBlank()) {
                            onDecide(target.property.id, pendingDecisionType!!, reasonInput)
                            pendingDecisionType = null
                        }
                    },
                    enabled = reasonInput.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = OutbrokerRed, contentColor = PureWhite),
                    modifier = Modifier.testTag("admin_confirm_reason_button")
                ) { Text(if (isReject) "Confirm Rejection" else "Send Request") }
            },
            dismissButton = {
                TextButton(onClick = { pendingDecisionType = null }) { Text("Cancel") }
            }
        )
    }

    if (rejectingDocId != null) {
        AlertDialog(
            onDismissRequest = { rejectingDocId = null },
            containerColor = PureWhite,
            title = { Text("Reject Verification Document", color = OutbrokerRedDark) },
            text = {
                OutlinedTextField(
                    value = docRejectReason,
                    onValueChange = { docRejectReason = it },
                    label = { Text("Rejection Reason *") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (docRejectReason.isNotBlank()) {
                            onVerifyDocument(rejectingDocId!!, DocumentVerificationStatus.REJECTED, docRejectReason)
                            rejectingDocId = null
                        }
                    },
                    enabled = docRejectReason.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = OutbrokerRed, contentColor = PureWhite)
                ) { Text("Reject Document") }
            },
            dismissButton = {
                TextButton(onClick = { rejectingDocId = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun ChecklistRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().clickable { onCheckedChange(!checked) }
    ) {
        Checkbox(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = CheckboxDefaults.colors(checkedColor = OutbrokerRed)
        )
        Text(label, style = MaterialTheme.typography.bodySmall, color = InkPrimary)
    }
}

@Composable
private fun InspectRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = InkMuted, modifier = Modifier.weight(0.35f))
        Text(value, style = MaterialTheme.typography.bodySmall, color = InkPrimary, fontWeight = FontWeight.Medium, modifier = Modifier.weight(0.65f))
    }
}

@Composable
private fun AdminPropertyListSection(
    title: String,
    subtitle: String,
    properties: List<PropertyFull>,
    onReviewInApprovalCenter: (Long) -> Unit,
    onOpenDetail: (Long) -> Unit,
    onDelete: ((Long) -> Unit)?
) {
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item { SectionHeaderRow(title = title, subtitle = "$subtitle (${properties.size})") }
        if (properties.isEmpty()) {
            item {
                EmptyStatePanel(
                    icon = Icons.Filled.VerifiedUser,
                    title = "No Listings Here",
                    message = "There are currently no properties matching this moderation status."
                )
            }
        } else {
            items(properties, key = { it.property.id }) { item ->
                val p = item.property
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = PureWhite),
                    border = BorderStroke(1.dp, BorderHairline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("#${p.id} • ${p.city}", style = MaterialTheme.typography.labelMedium, color = InkMuted)
                            PropertyStatusBadge(status = p.statusEnum)
                        }
                        Text(p.title, style = MaterialTheme.typography.titleMedium, color = InkPrimary)
                        Text(
                            "${formatInrPrice(p.priceAmount, p.purposeEnum)} • ${p.bhk} BHK • Owner: ${item.ownerName}",
                            style = MaterialTheme.typography.bodySmall,
                            color = InkSecondary
                        )
                        if (!p.reviewedByAdminName.isNullOrBlank()) {
                            Text(
                                "Reviewed by ${p.reviewedByAdminName} • ${formatTimestamp(p.reviewedAt)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = InkMuted
                            )
                        }
                        if (!p.rejectionReason.isNullOrBlank()) {
                            Surface(color = StatusRejectedBg, shape = RoundedCornerShape(8.dp), modifier = Modifier.fillMaxWidth()) {
                                Text("Reason: ${p.rejectionReason}", style = MaterialTheme.typography.bodySmall, color = StatusRejectedText, modifier = Modifier.padding(8.dp))
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { onReviewInApprovalCenter(p.id) },
                                colors = ButtonDefaults.buttonColors(containerColor = OutbrokerRed, contentColor = PureWhite),
                                modifier = Modifier.weight(1f)
                            ) { Text("Inspect & Decide") }
                            OutlinedButton(onClick = { onOpenDetail(p.id) }) { Text("Preview", color = InkPrimary) }
                            if (onDelete != null) {
                                OutlinedButton(onClick = { onDelete(p.id) }) { Text("Delete", color = StatusRejectedText) }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminUserManagementSection(
    users: List<UserEntity>,
    onToggleUserStatus: (Long, String) -> Unit
) {
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            SectionHeaderRow(
                title = "2. User Management",
                subtitle = "${users.size} registered accounts across Tenant, Buyer, Owner & Admin"
            )
        }
        items(users, key = { it.id }) { user ->
            val isSuspended = user.statusEnum == UserStatus.SUSPENDED
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = PureWhite),
                border = BorderStroke(1.dp, BorderHairline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(user.fullName, style = MaterialTheme.typography.titleSmall, color = InkPrimary)
                            Surface(color = OutbrokerRedContainer, shape = RoundedCornerShape(50)) {
                                Text(user.role, style = MaterialTheme.typography.labelSmall, color = OutbrokerRed, modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp))
                            }
                        }
                        Text("${user.email} • ${user.phone}", style = MaterialTheme.typography.bodySmall, color = InkSecondary)
                        Text(
                            text = "Status: ${user.statusEnum.label} • OTP Verified: ${if (user.otpVerified) "Yes" else "No"}",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isSuspended) StatusRejectedText else StatusApprovedText
                        )
                    }
                    if (user.role != "ADMIN") {
                        OutlinedButton(
                            onClick = {
                                onToggleUserStatus(
                                    user.id,
                                    if (isSuspended) "Reinstated after admin review." else "Suspended by Admin moderation."
                                )
                            },
                            border = BorderStroke(1.dp, if (isSuspended) StatusApprovedText else OutbrokerRed),
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = if (isSuspended) StatusApprovedText else OutbrokerRed
                            )
                        ) {
                            Icon(Icons.Filled.PersonOff, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(if (isSuspended) "Activate" else "Suspend")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminReportedPropertiesSection(
    reports: List<ReportWithDetails>,
    onResolveReport: (Long, Long, ReportStatus, Boolean, String) -> Unit,
    onInspectProperty: (Long) -> Unit
) {
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            SectionHeaderRow(
                title = "8. Reported Properties Moderation",
                subtitle = "${reports.count { it.report.status == ReportStatus.OPEN.name }} open reports"
            )
        }
        if (reports.isEmpty()) {
            item {
                EmptyStatePanel(
                    icon = Icons.Filled.Flag,
                    title = "No Reported Properties",
                    message = "Listings flagged by Tenants or Buyers will appear here for moderation."
                )
            }
        } else {
            items(reports, key = { it.report.id }) { item ->
                val r = item.report
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = PureWhite),
                    border = BorderStroke(1.dp, BorderHairline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(r.reasonCategory, style = MaterialTheme.typography.titleSmall, color = OutbrokerRed)
                            Text(r.status, style = MaterialTheme.typography.labelMedium, color = InkSecondary)
                        }
                        Text("Property: ${item.propertyTitle}", style = MaterialTheme.typography.bodyMedium, color = InkPrimary)
                        Text("Reported by ${item.reporterName}: ${r.details}", style = MaterialTheme.typography.bodySmall, color = InkSecondary)
                        if (r.status == ReportStatus.OPEN.name) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = { onResolveReport(r.id, r.propertyId, ReportStatus.RESOLVED, true, "Unpublished pending re-verification.") },
                                    colors = ButtonDefaults.buttonColors(containerColor = OutbrokerRed, contentColor = PureWhite),
                                    modifier = Modifier.weight(1f)
                                ) { Text("Hold Listing") }
                                OutlinedButton(
                                    onClick = { onResolveReport(r.id, r.propertyId, ReportStatus.DISMISSED, false, "Verified valid listing.") },
                                    modifier = Modifier.weight(1f)
                                ) { Text("Dismiss", color = InkPrimary) }
                                OutlinedButton(onClick = { onInspectProperty(r.propertyId) }) { Text("Inspect") }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminAnalyticsSection(analytics: AdminAnalytics) {
    val total = analytics.totalProperties.coerceAtLeast(1)
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            SectionHeaderRow(
                title = "9. Platform Analytics",
                subtitle = "Live inventory health, moderation ratios & city coverage"
            )
        }
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = PureWhite),
                border = BorderStroke(1.dp, BorderHairline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Listing Status Distribution", style = MaterialTheme.typography.titleMedium, color = OutbrokerRedDark)
                    AnalyticsBar("Approved (Live)", analytics.approvedProperties, total, StatusApprovedText)
                    AnalyticsBar("Pending Approval", analytics.pendingProperties, total, StatusPendingText)
                    AnalyticsBar("Changes Requested", analytics.changesRequestedProperties, total, StatusChangesText)
                    AnalyticsBar("Rejected", analytics.rejectedProperties, total, StatusRejectedText)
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
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Rent vs. Sale Inventory & Cities", style = MaterialTheme.typography.titleMedium, color = OutbrokerRedDark)
                    AnalyticsBar("Rental Listings", analytics.rentCount, total, OutbrokerRed)
                    AnalyticsBar("Sale Listings", analytics.saleCount, total, InkPrimary)
                    HorizontalDivider(color = BorderHairline)
                    analytics.cityCounts.forEach { (city, count) ->
                        AnalyticsBar(city, count, total, OutbrokerRedDark)
                    }
                }
            }
        }
    }
}

@Composable
private fun AnalyticsBar(label: String, count: Int, total: Int, color: androidx.compose.ui.graphics.Color) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.bodySmall, color = InkPrimary)
            Text("$count (${(count * 100) / total}%)", style = MaterialTheme.typography.labelMedium, color = color, fontWeight = FontWeight.Bold)
        }
        LinearProgressIndicator(
            progress = { count.toFloat() / total.toFloat() },
            color = color,
            trackColor = SurfaceMuted,
            modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(50))
        )
    }
}

@Composable
private fun AdminActivityLogsSection(logs: List<AdminActivityLogEntity>) {
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            SectionHeaderRow(
                title = "10. Immutable Admin Activity Logs",
                subtitle = "Full audit trail of approvals, rejections, suspensions & config updates"
            )
        }
        if (logs.isEmpty()) {
            item {
                EmptyStatePanel(
                    icon = Icons.Filled.History,
                    title = "No Activity Logged Yet",
                    message = "Every admin moderation action is recorded here automatically."
                )
            }
        } else {
            items(logs, key = { it.id }) { log -> AuditLogCard(log) }
        }
    }
}

@Composable
private fun AuditLogCard(log: AdminActivityLogEntity) {
    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = PureWhite),
        border = BorderStroke(1.dp, BorderHairline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Surface(color = OutbrokerRedContainer, shape = RoundedCornerShape(6.dp)) {
                    Text(log.actionType, style = MaterialTheme.typography.labelSmall, color = OutbrokerRed, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp))
                }
                Text(formatTimestamp(log.createdAt), style = MaterialTheme.typography.labelSmall, color = InkMuted)
            }
            Text(log.summary, style = MaterialTheme.typography.bodySmall, color = InkPrimary)
            Text("Admin: ${log.adminName} (#${log.adminId}) • Target: ${log.targetType} #${log.targetId}", style = MaterialTheme.typography.labelSmall, color = InkMuted)
        }
    }
}

@Composable
private fun AdminSettingsSection(
    settings: Map<String, String>,
    backendHealthStatus: String?,
    onUpdateSetting: (String, String) -> Unit,
    onTestBackendHealth: (String) -> Unit
) {
    var expiryDays by remember(settings) { mutableStateOf(settings[DatabaseSeeder.KEY_EXPIRY_DAYS] ?: "90") }
    var dupRadius by remember(settings) { mutableStateOf(settings[DatabaseSeeder.KEY_DUPLICATE_RADIUS_M] ?: "250") }
    var geofenceRadius by remember(settings) { mutableStateOf(settings[DatabaseSeeder.KEY_GEOFENCE_RADIUS_M] ?: "50") }
    var gpsAccuracyThreshold by remember(settings) { mutableStateOf(settings[DatabaseSeeder.KEY_GPS_ACCURACY_THRESHOLD_M] ?: "20") }
    var reapprovalEnabled by remember(settings) { mutableStateOf(settings[DatabaseSeeder.KEY_REAPPROVAL_ON_EDIT] != "false") }
    var backendUrl by remember(settings) { mutableStateOf(settings[DatabaseSeeder.KEY_BACKEND_URL] ?: "http://10.0.2.2:8080/api/v1/") }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            SectionHeaderRow(
                title = "11. Platform Governance Settings",
                subtitle = "Persisted configuration for GPS geofencing, moderation & Spring Boot endpoint"
            )
        }
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = PureWhite),
                border = BorderStroke(1.dp, BorderHairline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Trigger Re-Approval on Critical Edits", style = MaterialTheme.typography.titleSmall, color = InkPrimary)
                            Text("Reverts Approved listings to PENDING_APPROVAL when price, location, or BHK changes.", style = MaterialTheme.typography.bodySmall, color = InkSecondary)
                        }
                        Switch(
                            checked = reapprovalEnabled,
                            onCheckedChange = {
                                reapprovalEnabled = it
                                onUpdateSetting(DatabaseSeeder.KEY_REAPPROVAL_ON_EDIT, it.toString())
                            },
                            colors = SwitchDefaults.colors(checkedThumbColor = PureWhite, checkedTrackColor = OutbrokerRed)
                        )
                    }
                    HorizontalDivider(color = BorderHairline)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = geofenceRadius,
                            onValueChange = { geofenceRadius = it.filter { c -> c.isDigit() } },
                            label = { Text("Geofence Radius (m)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = gpsAccuracyThreshold,
                            onValueChange = { gpsAccuracyThreshold = it.filter { c -> c.isDigit() } },
                            label = { Text("Max GPS Accuracy (m)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    OutlinedTextField(
                        value = expiryDays,
                        onValueChange = { expiryDays = it.filter { c -> c.isDigit() } },
                        label = { Text("Auto-Expiry Duration (Days)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = dupRadius,
                        onValueChange = { dupRadius = it.filter { c -> c.isDigit() } },
                        label = { Text("Duplicate Detection Radius (Meters)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = backendUrl,
                        onValueChange = { backendUrl = it },
                        label = { Text("Spring Boot API Base URL (/api/v1/)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (!backendHealthStatus.isNullOrBlank()) {
                        val isOk = backendHealthStatus.startsWith("Connected")
                        Surface(
                            color = if (isOk) StatusApprovedBg else StatusPendingBg,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = backendHealthStatus,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (isOk) StatusApprovedText else StatusPendingText,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                    OutlinedButton(
                        onClick = { onTestBackendHealth(backendUrl) },
                        border = BorderStroke(1.dp, OutbrokerRed),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = OutbrokerRed),
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("admin_test_backend_health")
                    ) {
                        Text("Test Backend Connection (GET /api/v1/health)")
                    }
                    Button(
                        onClick = {
                            onUpdateSetting(DatabaseSeeder.KEY_GEOFENCE_RADIUS_M, geofenceRadius.ifBlank { "50" })
                            onUpdateSetting(DatabaseSeeder.KEY_GPS_ACCURACY_THRESHOLD_M, gpsAccuracyThreshold.ifBlank { "20" })
                            onUpdateSetting(DatabaseSeeder.KEY_EXPIRY_DAYS, expiryDays.ifBlank { "90" })
                            onUpdateSetting(DatabaseSeeder.KEY_DUPLICATE_RADIUS_M, dupRadius.ifBlank { "250" })
                            onUpdateSetting(DatabaseSeeder.KEY_BACKEND_URL, backendUrl.trim())
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = OutbrokerRed, contentColor = PureWhite),
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                    ) {
                        Text("Save Governance Settings")
                    }
                }
            }
        }
    }
}
