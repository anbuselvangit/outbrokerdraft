package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.outlined.FavoriteBorder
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.ApprovalHistoryEntity
import com.example.data.model.ListingPurpose
import com.example.data.model.PhotoVerificationStatus
import com.example.data.model.PropertyFull
import com.example.data.model.UserRole
import com.example.ui.components.PropertyMediaImage
import com.example.ui.components.PropertyStatusBadge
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
import com.example.ui.theme.StatusRejectedBg
import com.example.ui.theme.StatusRejectedText
import com.example.ui.theme.SurfaceMuted
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PropertyDetailScreen(
    propertyFull: PropertyFull,
    viewerRole: UserRole,
    approvalHistory: List<ApprovalHistoryEntity>,
    onBack: () -> Unit,
    onToggleFavourite: () -> Unit,
    onSendEnquiry: (String, () -> Unit) -> Unit,
    onScheduleVisit: (String, String, String, () -> Unit) -> Unit,
    onReportProperty: (String, String, () -> Unit) -> Unit
) {
    BackHandler(onBack = onBack)

    val prop = propertyFull.property
    val images = propertyFull.images.ifEmpty {
        listOf(com.example.data.model.PropertyImageEntity(propertyId = prop.id, imageRef = "drawable:apartment"))
    }
    val pagerState = rememberPagerState(pageCount = { images.size })

    var showGalleryLightbox by remember { mutableStateOf(false) }
    var showEnquiryDialog by remember { mutableStateOf(false) }
    var showVisitDialog by remember { mutableStateOf(false) }
    var showReportDialog by remember { mutableStateOf(false) }

    val canTransact = viewerRole == UserRole.TENANT || viewerRole == UserRole.BUYER

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CanvasGrey)
    ) {
        // Top Header Bar
        Surface(color = PureWhite, shadowElevation = 2.dp, modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("detail_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = InkPrimary)
                    }
                    Text("Property Details", style = MaterialTheme.typography.titleMedium, color = InkPrimary)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (canTransact) {
                        IconButton(onClick = onToggleFavourite, modifier = Modifier.testTag("detail_fav_button")) {
                            Icon(
                                imageVector = if (propertyFull.isFavourited) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                                contentDescription = "Save favourite",
                                tint = if (propertyFull.isFavourited) OutbrokerRed else InkSecondary
                            )
                        }
                        IconButton(onClick = { showReportDialog = true }, modifier = Modifier.testTag("detail_report_button")) {
                            Icon(Icons.Filled.Flag, contentDescription = "Report listing", tint = InkSecondary)
                        }
                    }
                }
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
        ) {
            // Image Carousel
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 10f)
                    .clickable { showGalleryLightbox = true }
            ) {
                HorizontalPager(state = pagerState, modifier = Modifier.fillMaxSize()) { page ->
                    PropertyMediaImage(
                        imageRef = images[page].imageRef,
                        contentDescription = "${prop.title} photo ${page + 1}",
                        modifier = Modifier.fillMaxSize()
                    )
                }
                val activeImage = images[pagerState.currentPage]
                Surface(
                    color = if (activeImage.verificationEnum == PhotoVerificationStatus.VERIFIED) StatusApprovedBg else InkPrimary.copy(alpha = 0.78f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.align(Alignment.BottomStart).padding(12.dp)
                ) {
                    Text(
                        text = if (activeImage.verificationEnum == PhotoVerificationStatus.VERIFIED) {
                            val dist = activeImage.distanceMeters?.let { "%.1fm".format(Locale.US, it) } ?: "in geofence"
                            "GPS Verified Photo ($dist)"
                        } else {
                            "Unverified Photo"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (activeImage.verificationEnum == PhotoVerificationStatus.VERIFIED) StatusApprovedText else PureWhite,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
                Surface(
                    color = InkPrimary.copy(alpha = 0.78f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.align(Alignment.BottomEnd).padding(12.dp)
                ) {
                    Text(
                        text = "${pagerState.currentPage + 1} / ${images.size} • Tap to expand",
                        style = MaterialTheme.typography.labelSmall,
                        color = PureWhite,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
                Box(modifier = Modifier.align(Alignment.TopStart).padding(12.dp)) {
                    PropertyStatusBadge(status = prop.statusEnum)
                }
            }

            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Main Price & Title Card
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = PureWhite),
                    border = BorderStroke(1.dp, BorderHairline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = formatInrPrice(prop.priceAmount, prop.purposeEnum),
                                style = MaterialTheme.typography.headlineMedium,
                                color = OutbrokerRed,
                                fontWeight = FontWeight.ExtraBold
                            )
                            if (prop.verifiedBadge) {
                                Surface(color = StatusApprovedBg, shape = RoundedCornerShape(50)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                    ) {
                                        Icon(Icons.Filled.Verified, contentDescription = null, tint = StatusApprovedText, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Admin Verified", style = MaterialTheme.typography.labelSmall, color = StatusApprovedText, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(prop.title, style = MaterialTheme.typography.titleLarge, color = InkPrimary)
                        Spacer(Modifier.height(4.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.LocationOn, contentDescription = null, tint = OutbrokerRed, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(prop.address, style = MaterialTheme.typography.bodyMedium, color = InkSecondary)
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Coordinates: %.5f° N, %.5f° E • Geofence: %.0fm • ${prop.city}".format(
                                Locale.US,
                                prop.latitude,
                                prop.longitude,
                                prop.geofenceRadiusMeters
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = InkMuted
                        )
                        if (prop.locationVerified) {
                            Spacer(Modifier.height(6.dp))
                            Surface(color = StatusApprovedBg, shape = RoundedCornerShape(8.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                ) {
                                    Icon(Icons.Filled.Verified, contentDescription = "Verified GPS Location", tint = StatusApprovedText, modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = "Verified GPS Location • ${propertyFull.verifiedPhotoCount} live geofenced photo(s)",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = StatusApprovedText,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }

                        if (!prop.rejectionReason.isNullOrBlank()) {
                            Spacer(Modifier.height(10.dp))
                            Surface(color = StatusRejectedBg, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text("Admin Review Note", style = MaterialTheme.typography.labelMedium, color = StatusRejectedText, fontWeight = FontWeight.Bold)
                                    Text(prop.rejectionReason, style = MaterialTheme.typography.bodySmall, color = StatusRejectedText)
                                }
                            }
                        }
                    }
                }

                // Specs Grid Card
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = PureWhite),
                    border = BorderStroke(1.dp, BorderHairline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text("Property Specifications", style = MaterialTheme.typography.titleMedium, color = OutbrokerRedDark)
                        Spacer(Modifier.height(10.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            SpecGridTile("Type", prop.typeEnum.label, Modifier.weight(1f))
                            SpecGridTile("Configuration", "${prop.bhk} BHK • ${prop.bathrooms} Bath", Modifier.weight(1f))
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            SpecGridTile("Built-up Area", "${prop.areaSqft} sq.ft.", Modifier.weight(1f))
                            SpecGridTile("Furnishing", prop.furnishingEnum.label, Modifier.weight(1f))
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            if (prop.purposeEnum == ListingPurpose.RENT) {
                                SpecGridTile("Security Deposit", "₹${prop.depositAmount}", Modifier.weight(1f))
                                SpecGridTile("Tenant Pref", prop.tenantPrefEnum.label, Modifier.weight(1f))
                            } else {
                                SpecGridTile("Price / sq.ft.", "₹${prop.pricePerSqft}", Modifier.weight(1f))
                                SpecGridTile("Possession", prop.availabilityDate, Modifier.weight(1f))
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        Text("Overview", style = MaterialTheme.typography.titleSmall, color = InkPrimary)
                        Spacer(Modifier.height(4.dp))
                        Text(prop.description, style = MaterialTheme.typography.bodyMedium, color = InkSecondary)
                    }
                }

                // Amenities Card
                if (propertyFull.amenities.isNotEmpty()) {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = PureWhite),
                        border = BorderStroke(1.dp, BorderHairline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text("Verified Amenities", style = MaterialTheme.typography.titleMedium, color = OutbrokerRedDark)
                            Spacer(Modifier.height(10.dp))
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                propertyFull.amenities.forEach { amenity ->
                                    Surface(
                                        color = OutbrokerRedContainer,
                                        shape = RoundedCornerShape(8.dp)
                                    ) {
                                        Text(
                                            text = amenity,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = OutbrokerRedDark,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Direct Owner Card
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = PureWhite),
                    border = BorderStroke(1.dp, BorderHairline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier.size(48.dp).background(OutbrokerRedContainer, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Filled.Person, contentDescription = "Owner", tint = OutbrokerRed)
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Direct Property Owner", style = MaterialTheme.typography.labelSmall, color = OutbrokerRed)
                            Text(propertyFull.ownerName, style = MaterialTheme.typography.titleMedium, color = InkPrimary)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Filled.Phone, contentDescription = null, tint = InkSecondary, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(propertyFull.ownerPhone, style = MaterialTheme.typography.bodySmall, color = InkSecondary)
                            }
                        }
                    }
                }

                // Approval Audit History (visible to Owner/Seller/Broker & Admin)
                if ((viewerRole.canSubmitListings || viewerRole == UserRole.ADMIN) && approvalHistory.isNotEmpty()) {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = PureWhite),
                        border = BorderStroke(1.dp, BorderHairline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text("Verification & Approval History", style = MaterialTheme.typography.titleMedium, color = OutbrokerRedDark)
                            Spacer(Modifier.height(10.dp))
                            approvalHistory.forEach { entry ->
                                Column(modifier = Modifier.padding(vertical = 6.dp)) {
                                    Text(
                                        text = "${entry.previousStatus} → ${entry.newStatus}",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = InkPrimary
                                    )
                                    Text(entry.decisionNote, style = MaterialTheme.typography.bodySmall, color = InkSecondary)
                                    Text(
                                        text = "By ${entry.adminName} • ${formatTimestamp(entry.createdAt)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = InkMuted
                                    )
                                }
                                HorizontalDivider(color = BorderHairline)
                            }
                        }
                    }
                }
            }
        }

        // Bottom Sticky Action Bar for Tenant & Buyer
        if (canTransact) {
            Surface(color = PureWhite, shadowElevation = 8.dp, modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = { showVisitDialog = true },
                        border = BorderStroke(1.5.dp, OutbrokerRed),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = OutbrokerRed),
                        modifier = Modifier.weight(1f).height(48.dp).testTag("schedule_visit_button")
                    ) {
                        Icon(Icons.Filled.CalendarMonth, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Schedule Visit")
                    }
                    Button(
                        onClick = { showEnquiryDialog = true },
                        colors = ButtonDefaults.buttonColors(containerColor = OutbrokerRed, contentColor = PureWhite),
                        modifier = Modifier.weight(1f).height(48.dp).testTag("contact_owner_button")
                    ) {
                        Icon(Icons.Filled.Forum, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Contact Owner")
                    }
                }
            }
        }
    }

    // Fullscreen Image Gallery Lightbox
    if (showGalleryLightbox) {
        Dialog(
            onDismissRequest = { showGalleryLightbox = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
                HorizontalPager(state = pagerState, modifier = Modifier.fillMaxSize()) { page ->
                    PropertyMediaImage(
                        imageRef = images[page].imageRef,
                        contentDescription = "Gallery image ${page + 1}",
                        modifier = Modifier.fillMaxSize()
                    )
                }
                IconButton(
                    onClick = { showGalleryLightbox = false },
                    modifier = Modifier.align(Alignment.TopEnd).padding(20.dp).background(Color.Black.copy(alpha = 0.6f), CircleShape)
                ) {
                    Icon(Icons.Filled.Close, contentDescription = "Close gallery", tint = PureWhite)
                }
            }
        }
    }

    // Contact Owner Enquiry Dialog
    if (showEnquiryDialog) {
        var msg by remember { mutableStateOf("Hi, I am interested in '${prop.title}'. Is it still available for inspection?") }
        AlertDialog(
            onDismissRequest = { showEnquiryDialog = false },
            containerColor = PureWhite,
            title = { Text("Contact ${propertyFull.ownerName}", color = OutbrokerRedDark) },
            text = {
                OutlinedTextField(
                    value = msg,
                    onValueChange = { msg = it },
                    label = { Text("Your Message") },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth().testTag("enquiry_message_input")
                )
            },
            confirmButton = {
                Button(
                    onClick = { onSendEnquiry(msg) { showEnquiryDialog = false } },
                    colors = ButtonDefaults.buttonColors(containerColor = OutbrokerRed, contentColor = PureWhite)
                ) { Text("Send Enquiry") }
            },
            dismissButton = {
                TextButton(onClick = { showEnquiryDialog = false }) { Text("Cancel") }
            }
        )
    }

    // Schedule Visit Dialog
    if (showVisitDialog) {
        var selectedDate by remember { mutableStateOf("Sat, 14 Dec") }
        var selectedSlot by remember { mutableStateOf("11:00 AM - 12:00 PM") }
        var notes by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showVisitDialog = false },
            containerColor = PureWhite,
            title = { Text("Schedule Property Visit", color = OutbrokerRedDark) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Choose Date", style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("Fri, 13 Dec", "Sat, 14 Dec", "Sun, 15 Dec").forEach { d ->
                            FilterChip(
                                selected = selectedDate == d,
                                onClick = { selectedDate = d },
                                label = { Text(d) },
                                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = OutbrokerRed, selectedLabelColor = PureWhite)
                            )
                        }
                    }
                    Text("Choose Time Slot", style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("10:00 AM - 11:00 AM", "11:00 AM - 12:00 PM", "4:00 PM - 5:00 PM").forEach { s ->
                            FilterChip(
                                selected = selectedSlot == s,
                                onClick = { selectedSlot = s },
                                label = { Text(s) },
                                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = OutbrokerRed, selectedLabelColor = PureWhite)
                            )
                        }
                    }
                    OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it },
                        label = { Text("Notes for Owner (Optional)") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = { onScheduleVisit(selectedDate, selectedSlot, notes) { showVisitDialog = false } },
                    colors = ButtonDefaults.buttonColors(containerColor = OutbrokerRed, contentColor = PureWhite)
                ) { Text("Confirm Request") }
            },
            dismissButton = {
                TextButton(onClick = { showVisitDialog = false }) { Text("Cancel") }
            }
        )
    }

    // Report Suspicious Listing Dialog
    if (showReportDialog) {
        var category by remember { mutableStateOf("Suspected Broker") }
        var details by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showReportDialog = false },
            containerColor = PureWhite,
            title = { Text("Report Suspicious Listing", color = OutbrokerRedDark) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        listOf("Suspected Broker", "Fake Photos", "Incorrect Price", "Duplicate Listing").forEach { cat ->
                            FilterChip(
                                selected = category == cat,
                                onClick = { category = cat },
                                label = { Text(cat) },
                                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = OutbrokerRed, selectedLabelColor = PureWhite)
                            )
                        }
                    }
                    OutlinedTextField(
                        value = details,
                        onValueChange = { details = it },
                        label = { Text("Describe the issue for Admin review") },
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = { onReportProperty(category, details) { showReportDialog = false } },
                    colors = ButtonDefaults.buttonColors(containerColor = OutbrokerRed, contentColor = PureWhite)
                ) { Text("Submit Report") }
            },
            dismissButton = {
                TextButton(onClick = { showReportDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun SpecGridTile(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        color = SurfaceMuted,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, BorderHairline),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = InkMuted)
            Spacer(Modifier.height(2.dp))
            Text(value, style = MaterialTheme.typography.titleSmall, color = InkPrimary)
        }
    }
}
