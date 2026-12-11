package com.example.ui.screens

import android.Manifest
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Apartment
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.VerifiedUser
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.repository.GpsLocationService
import kotlinx.coroutines.launch
import java.util.Locale
import com.example.data.model.EnquiryWithDetails
import com.example.data.model.FurnishingType
import com.example.data.model.ListingPurpose
import com.example.data.model.PropertyEntity
import com.example.data.model.PropertyFull
import com.example.data.model.PropertyStatus
import com.example.data.model.PropertyType
import com.example.data.model.TenantPreference
import com.example.data.model.VisitStatus
import com.example.data.model.VisitWithDetails
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.KpiMetricCard
import com.example.ui.components.PropertyListingCard
import com.example.ui.components.PropertyMediaImage
import com.example.ui.components.SectionHeaderRow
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

@Composable
fun OwnerMyPropertiesScreen(
    properties: List<PropertyFull>,
    onAddNew: () -> Unit,
    onOpenProperty: (Long) -> Unit,
    onEditProperty: (PropertyFull) -> Unit,
    onOpenVerification: (Long) -> Unit,
    onDeactivate: (Long) -> Unit,
    onDelete: (Long) -> Unit
) {
    var statusFilter by remember { mutableStateOf<PropertyStatus?>(null) }
    var pendingDeleteId by remember { mutableStateOf<Long?>(null) }
    val filtered = if (statusFilter == null) properties else properties.filter { it.property.statusEnum == statusFilter }

    val approvedCount = properties.count { it.property.statusEnum == PropertyStatus.APPROVED }
    val pendingCount = properties.count {
        it.property.statusEnum == PropertyStatus.PENDING_APPROVAL ||
            it.property.statusEnum == PropertyStatus.RESUBMITTED ||
            it.property.statusEnum == PropertyStatus.PENDING_LOCATION_VERIFICATION
    }
    val rejectedCount = properties.count {
        it.property.statusEnum == PropertyStatus.REJECTED || it.property.statusEnum == PropertyStatus.CHANGES_REQUESTED
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxSize().background(CanvasGrey)
    ) {
        item {
            SectionHeaderRow(
                title = "Owner Property Portfolio",
                subtitle = "GPS photo verification & Admin approval required before public release",
                actionLabel = "+ Post Property",
                onAction = onAddNew
            )
        }
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                KpiMetricCard("Approved", approvedCount.toString(), StatusApprovedText, "Live", modifier = Modifier.weight(1f))
                KpiMetricCard("Pending", pendingCount.toString(), StatusPendingText, "In Review", modifier = Modifier.weight(1f))
                KpiMetricCard("Action Req", rejectedCount.toString(), StatusRejectedText, "Fix & Resubmit", modifier = Modifier.weight(1f))
            }
        }
        item {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = statusFilter == null,
                    onClick = { statusFilter = null },
                    label = { Text("All (${properties.size})") },
                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = OutbrokerRed, selectedLabelColor = PureWhite)
                )
                listOf(
                    PropertyStatus.DRAFT,
                    PropertyStatus.APPROVED,
                    PropertyStatus.PENDING_APPROVAL,
                    PropertyStatus.RESUBMITTED,
                    PropertyStatus.CHANGES_REQUESTED,
                    PropertyStatus.REJECTED
                ).forEach { st ->
                    FilterChip(
                        selected = statusFilter == st,
                        onClick = { statusFilter = if (statusFilter == st) null else st },
                        label = { Text(st.label) },
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = OutbrokerRed, selectedLabelColor = PureWhite)
                    )
                }
            }
        }
        if (filtered.isEmpty()) {
            item {
                EmptyStatePanel(
                    icon = Icons.Filled.Apartment,
                    title = "No Listings in This Category",
                    message = "Submit a property listing to begin GPS verification and Admin review.",
                    ctaLabel = "Post New Property",
                    onCta = onAddNew
                )
            }
        } else {
            items(filtered, key = { it.property.id }) { item ->
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    PropertyListingCard(
                        item = item,
                        onClick = { onOpenProperty(item.property.id) },
                        showFavourite = false,
                        showStatusBadge = true
                    )
                    if (!item.property.rejectionReason.isNullOrBlank()) {
                        val isChanges = item.property.statusEnum == PropertyStatus.CHANGES_REQUESTED
                        Surface(
                            color = if (isChanges) StatusChangesBg else StatusRejectedBg,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Admin Feedback: ${item.property.rejectionReason}",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (isChanges) StatusChangesText else StatusRejectedText,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { onOpenVerification(item.property.id) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (item.property.locationVerified) StatusApprovedText else OutbrokerRed,
                                contentColor = PureWhite
                            ),
                            modifier = Modifier.weight(1.25f).testTag("verify_prop_${item.property.id}")
                        ) {
                            Icon(Icons.Filled.VerifiedUser, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(if (item.property.locationVerified) "GPS & Docs ✓" else "Verify GPS/Docs")
                        }
                        OutlinedButton(
                            onClick = { onEditProperty(item) },
                            border = BorderStroke(1.dp, OutbrokerRed),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = OutbrokerRed),
                            modifier = Modifier.weight(0.9f).testTag("edit_prop_${item.property.id}")
                        ) {
                            Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Edit")
                        }
                        if (item.property.statusEnum == PropertyStatus.APPROVED) {
                            OutlinedButton(
                                onClick = { onDeactivate(item.property.id) },
                                modifier = Modifier.weight(0.95f)
                            ) {
                                Text("Hide", color = InkSecondary)
                            }
                        }
                        OutlinedButton(
                            onClick = { pendingDeleteId = item.property.id },
                            border = BorderStroke(1.dp, BorderHairline),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = StatusRejectedText),
                            modifier = Modifier.testTag("delete_prop_${item.property.id}")
                        ) {
                            Icon(Icons.Filled.Delete, contentDescription = "Delete property", modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        }
    }

    if (pendingDeleteId != null) {
        AlertDialog(
            onDismissRequest = { pendingDeleteId = null },
            containerColor = PureWhite,
            title = { Text("Delete Property Listing?", color = OutbrokerRedDark) },
            text = {
                Text(
                    "This permanently removes the listing, images, and drafts from OUTBROKER. Are you sure you want to continue?",
                    style = MaterialTheme.typography.bodySmall,
                    color = InkSecondary
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDelete(pendingDeleteId!!)
                        pendingDeleteId = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = OutbrokerRed, contentColor = PureWhite),
                    modifier = Modifier.testTag("confirm_delete_property_button")
                ) { Text("Delete Permanently") }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteId = null }) { Text("Cancel") }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OwnerPropertyFormScreen(
    editingProperty: PropertyFull?,
    ownerId: Long,
    onBack: () -> Unit,
    onSubmitNew: (PropertyEntity, List<String>, List<String>, Boolean, () -> Unit) -> Unit,
    onSubmitEdit: (PropertyEntity, List<String>, List<String>, Boolean, () -> Unit) -> Unit
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val existing = editingProperty?.property
    var title by remember { mutableStateOf(existing?.title ?: "") }
    var description by remember { mutableStateOf(existing?.description ?: "") }
    var purpose by remember { mutableStateOf(existing?.purposeEnum ?: ListingPurpose.RENT) }
    var propertyType by remember { mutableStateOf(existing?.typeEnum ?: PropertyType.APARTMENT) }
    var priceText by remember { mutableStateOf(existing?.priceAmount?.toString() ?: "") }
    var depositText by remember { mutableStateOf(existing?.depositAmount?.toString() ?: "100000") }
    var bhk by remember { mutableStateOf(existing?.bhk ?: 2) }
    var bathrooms by remember { mutableStateOf(existing?.bathrooms ?: 2) }
    var areaText by remember { mutableStateOf(existing?.areaSqft?.toString() ?: "1150") }
    var furnishing by remember { mutableStateOf(existing?.furnishingEnum ?: FurnishingType.SEMI_FURNISHED) }
    var tenantPref by remember { mutableStateOf(existing?.tenantPrefEnum ?: TenantPreference.ANY) }
    var availability by remember { mutableStateOf(existing?.availabilityDate ?: "Immediate") }
    var ownershipInfo by remember { mutableStateOf(existing?.ownershipInfo ?: "Freehold Direct Owner") }
    var city by remember { mutableStateOf(existing?.city ?: "Bengaluru") }
    var locality by remember { mutableStateOf(existing?.locality ?: "") }
    var address by remember { mutableStateOf(existing?.address ?: "") }
    var latText by remember { mutableStateOf(existing?.latitude?.toString() ?: "12.9716") }
    var lngText by remember { mutableStateOf(existing?.longitude?.toString() ?: "77.5946") }
    var geofenceRadiusText by remember { mutableStateOf(existing?.geofenceRadiusMeters?.toInt()?.toString() ?: "50") }
    var gpsStatusNote by remember { mutableStateOf<String?>(null) }
    var selectedAmenities by remember { mutableStateOf(editingProperty?.amenities?.toSet() ?: setOf("Covered Parking", "Lift", "24/7 Security")) }
    var imageRefs by remember {
        mutableStateOf(
            editingProperty?.images?.map { it.imageRef } ?: listOf("drawable:apartment")
        )
    }
    var validationError by remember { mutableStateOf<String?>(null) }

    fun fetchCurrentGpsIntoForm() {
        scope.launch {
            val reading = GpsLocationService.fetchFreshHighAccuracyLocation(context)
            if (reading != null) {
                latText = String.format(Locale.US, "%.6f", reading.latitude)
                lngText = String.format(Locale.US, "%.6f", reading.longitude)
                gpsStatusNote = String.format(Locale.US, "Fresh GPS fix captured (±%.1fm estimated accuracy).", reading.accuracyMeters)
            } else {
                gpsStatusNote = "Unable to acquire a fresh high-accuracy GPS fix. Ensure Precise Location is enabled."
            }
        }
    }

    val gpsPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val ok = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true
        if (ok) fetchCurrentGpsIntoForm()
        else gpsStatusNote = "Precise location permission denied. Enter coordinates manually or allow Precise Location."
    }

    // Zero-permission Android Photo Picker (Google Play policy compliant)
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 10)
    ) { uris ->
        if (uris.isNotEmpty()) {
            val realExisting = imageRefs.filterNot { it.startsWith("drawable:") }
            imageRefs = (realExisting + uris.map { it.toString() }).distinct().take(10)
        }
    }

    Column(modifier = Modifier.fillMaxSize().background(CanvasGrey)) {
        Surface(color = PureWhite, shadowElevation = 2.dp, modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = InkPrimary)
                }
                Text(
                    text = if (existing == null) "Post New Property" else "Edit Property Listing",
                    style = MaterialTheme.typography.titleMedium,
                    color = OutbrokerRedDark
                )
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Mandatory Approval Governance Banner
            Surface(
                color = StatusPendingBg,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, OutbrokerRed.copy(alpha = 0.25f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Info, contentDescription = null, tint = StatusPendingText)
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = if (existing == null) {
                            "Mandatory Admin Approval: New listings automatically receive PENDING_APPROVAL and stay hidden from Tenant/Buyer search until verified."
                        } else {
                            "Re-Approval Rule: Editing price, deposit, location, BHK, type, or area on an Approved listing automatically triggers Admin re-approval."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = StatusPendingText
                    )
                }
            }

            // Section 1: Purpose & Type
            FormCard("1. Classification & Pricing") {
                Text("Listing Purpose", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ListingPurpose.entries.forEach { p ->
                        FilterChip(
                            selected = purpose == p,
                            onClick = { purpose = p },
                            label = { Text("For ${p.label}") },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = OutbrokerRed, selectedLabelColor = PureWhite)
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text("Property Category", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    PropertyType.entries.forEach { t ->
                        FilterChip(
                            selected = propertyType == t,
                            onClick = { propertyType = t },
                            label = { Text(t.label) },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = OutbrokerRed, selectedLabelColor = PureWhite)
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it; validationError = null },
                    label = { Text("Property Title *") },
                    placeholder = { Text("e.g., Spacious 2BHK Corner Flat in Indiranagar") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("prop_title_input")
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = priceText,
                        onValueChange = { priceText = it.filter { c -> c.isDigit() }; validationError = null },
                        label = { Text(if (purpose == ListingPurpose.RENT) "Monthly Rent (₹) *" else "Selling Price (₹) *") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("prop_price_input")
                    )
                    if (purpose == ListingPurpose.RENT) {
                        OutlinedTextField(
                            value = depositText,
                            onValueChange = { depositText = it.filter { c -> c.isDigit() } },
                            label = { Text("Deposit (₹)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // Section 2: Specs & Furnishing
            FormCard("2. Specifications & Furnishing") {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = areaText,
                        onValueChange = { areaText = it.filter { c -> c.isDigit() } },
                        label = { Text("Area (sq.ft.) *") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = availability,
                        onValueChange = { availability = it },
                        label = { Text("Availability") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(Modifier.height(10.dp))
                Text("BHK Configuration", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(1, 2, 3, 4, 5).forEach { count ->
                        FilterChip(
                            selected = bhk == count,
                            onClick = { bhk = count; bathrooms = count },
                            label = { Text("$count BHK") },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = OutbrokerRed, selectedLabelColor = PureWhite)
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text("Furnishing", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FurnishingType.entries.forEach { f ->
                        FilterChip(
                            selected = furnishing == f,
                            onClick = { furnishing = f },
                            label = { Text(f.label) },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = OutbrokerRed, selectedLabelColor = PureWhite)
                        )
                    }
                }
                if (purpose == ListingPurpose.RENT) {
                    Spacer(Modifier.height(8.dp))
                    Text("Tenant Preference", style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TenantPreference.entries.forEach { tp ->
                            FilterChip(
                                selected = tenantPref == tp,
                                onClick = { tenantPref = tp },
                                label = { Text(tp.label) },
                                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = OutbrokerRed, selectedLabelColor = PureWhite)
                            )
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Detailed Description") },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            // Section 3: Location, Ownership & Geofence Coordinates
            FormCard("3. Location, Ownership & Geofence (PostGIS Ready)") {
                OutlinedTextField(
                    value = ownershipInfo,
                    onValueChange = { ownershipInfo = it },
                    label = { Text("Property Ownership Information") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = city,
                        onValueChange = { city = it },
                        label = { Text("City *") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = locality,
                        onValueChange = { locality = it; validationError = null },
                        label = { Text("Locality *") },
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("prop_locality_input")
                    )
                }
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = address,
                    onValueChange = { address = it },
                    label = { Text("Full Street Address") },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = latText,
                        onValueChange = { latText = it },
                        label = { Text("Latitude") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = lngText,
                        onValueChange = { lngText = it },
                        label = { Text("Longitude") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(Modifier.height(10.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = geofenceRadiusText,
                        onValueChange = { geofenceRadiusText = it.filter { c -> c.isDigit() } },
                        label = { Text("Geofence Radius (m)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedButton(
                        onClick = {
                            if (GpsLocationService.hasForegroundLocationPermission(context)) {
                                fetchCurrentGpsIntoForm()
                            } else {
                                gpsPermLauncher.launch(
                                    arrayOf(
                                        Manifest.permission.ACCESS_FINE_LOCATION,
                                        Manifest.permission.ACCESS_COARSE_LOCATION
                                    )
                                )
                            }
                        },
                        border = BorderStroke(1.dp, OutbrokerRed),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = OutbrokerRed),
                        modifier = Modifier.weight(1f).height(52.dp).testTag("form_use_current_gps")
                    ) {
                        Icon(Icons.Filled.GpsFixed, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Use Live GPS")
                    }
                }
                if (gpsStatusNote != null) {
                    Spacer(Modifier.height(6.dp))
                    Text(gpsStatusNote!!, style = MaterialTheme.typography.labelSmall, color = InkSecondary)
                }
            }

            // Section 4: Amenities & Photos
            FormCard("4. Amenities & Property Photos") {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("Covered Parking", "Lift", "Power Backup", "24/7 Security", "Gym", "Swimming Pool", "Gated Society", "Balcony", "Wi-Fi Ready").forEach { amenity ->
                        val active = selectedAmenities.contains(amenity)
                        FilterChip(
                            selected = active,
                            onClick = { selectedAmenities = if (active) selectedAmenities - amenity else selectedAmenities + amenity },
                            label = { Text(amenity) },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = OutbrokerRed, selectedLabelColor = PureWhite)
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                val galleryPhotoCount = imageRefs.count { !it.startsWith("drawable:") }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("House Photos ($galleryPhotoCount gallery selected)", style = MaterialTheme.typography.labelLarge)
                        Text(
                            text = "Uploaded to backend for Admin Property Review. Complete Live CameraX GPS Verification separately after submitting.",
                            style = MaterialTheme.typography.bodySmall,
                            color = InkSecondary
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    OutlinedButton(
                        onClick = {
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        border = BorderStroke(1.dp, OutbrokerRed),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = OutbrokerRed),
                        modifier = Modifier.testTag("pick_house_photos_button")
                    ) {
                        Icon(Icons.Filled.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Pick Photos")
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    imageRefs.forEach { ref ->
                        Box(modifier = Modifier.size(84.dp)) {
                            PropertyMediaImage(
                                imageRef = ref,
                                contentDescription = "Selected property photo",
                                modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(10.dp))
                            )
                            if (imageRefs.size > 1) {
                                Surface(
                                    color = OutbrokerRed,
                                    shape = RoundedCornerShape(50),
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(4.dp)
                                        .size(22.dp)
                                        .clickable { imageRefs = imageRefs - ref }
                                ) {
                                    Icon(Icons.Filled.Close, contentDescription = "Remove photo", tint = PureWhite, modifier = Modifier.padding(3.dp))
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text("Or attach verified architectural presets:", style = MaterialTheme.typography.bodySmall, color = InkMuted)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("drawable:apartment" to "Apt", "drawable:villa" to "Villa", "drawable:penthouse" to "Penthouse", "drawable:studio" to "Studio").forEach { (ref, lbl) ->
                        FilterChip(
                            selected = imageRefs.contains(ref),
                            onClick = {
                                imageRefs = if (imageRefs.contains(ref) && imageRefs.size > 1) imageRefs - ref else (imageRefs + ref).distinct()
                            },
                            label = { Text(lbl) },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = OutbrokerRedContainer, selectedLabelColor = OutbrokerRed)
                        )
                    }
                }
            }

            if (validationError != null) {
                Surface(color = StatusRejectedBg, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                    Text(validationError!!, style = MaterialTheme.typography.bodySmall, color = StatusRejectedText, modifier = Modifier.padding(12.dp))
                }
            }

            fun buildEntityOrShowError(): PropertyEntity? {
                val parsedPrice = priceText.toLongOrNull() ?: 0L
                val parsedArea = areaText.toIntOrNull() ?: 0
                val parsedLat = latText.toDoubleOrNull() ?: 12.9716
                val parsedLng = lngText.toDoubleOrNull() ?: 77.5946
                val parsedRadius = geofenceRadiusText.toDoubleOrNull()?.coerceIn(15.0, 500.0) ?: 50.0
                if (title.isBlank() || locality.isBlank() || parsedPrice <= 0L || parsedArea <= 50) {
                    validationError = "Please enter a valid title, locality, positive price, and area (> 50 sq.ft.)."
                    return null
                }
                return PropertyEntity(
                    id = existing?.id ?: 0L,
                    ownerId = ownerId,
                    title = title.trim(),
                    description = description.trim().ifBlank { "Verified direct-owner ${bhk}BHK ${propertyType.label} in $locality, $city." },
                    purpose = purpose.name,
                    propertyType = propertyType.name,
                    priceAmount = parsedPrice,
                    depositAmount = if (purpose == ListingPurpose.RENT) (depositText.toLongOrNull() ?: 0L) else 0L,
                    bhk = bhk,
                    bathrooms = bathrooms,
                    areaSqft = parsedArea,
                    furnishing = furnishing.name,
                    tenantPreference = tenantPref.name,
                    availabilityDate = availability.ifBlank { "Immediate" },
                    ownershipInfo = ownershipInfo.trim().ifBlank { "Freehold Direct Owner" },
                    city = city.trim().ifBlank { "Bengaluru" },
                    locality = locality.trim(),
                    address = address.trim().ifBlank { "$locality, $city" },
                    latitude = parsedLat,
                    longitude = parsedLng,
                    geofenceRadiusMeters = parsedRadius
                )
            }

            if (existing == null) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = {
                            buildEntityOrShowError()?.let { entity ->
                                onSubmitNew(entity, imageRefs, selectedAmenities.toList(), true, onBack)
                            }
                        },
                        border = BorderStroke(1.dp, OutbrokerRed),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = OutbrokerRed),
                        modifier = Modifier.weight(0.9f).height(52.dp).testTag("save_draft_property_button")
                    ) {
                        Text("Save Draft")
                    }
                    Button(
                        onClick = {
                            buildEntityOrShowError()?.let { entity ->
                                onSubmitNew(entity, imageRefs, selectedAmenities.toList(), false, onBack)
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = OutbrokerRed, contentColor = PureWhite),
                        modifier = Modifier.weight(1.3f).height(52.dp).testTag("submit_property_button")
                    ) {
                        Text("Submit for Approval", style = MaterialTheme.typography.titleSmall)
                    }
                }
            } else {
                Button(
                    onClick = {
                        buildEntityOrShowError()?.let { entity ->
                            val submitDraft = existing.statusEnum == PropertyStatus.DRAFT
                            onSubmitEdit(entity, imageRefs, selectedAmenities.toList(), submitDraft, onBack)
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = OutbrokerRed, contentColor = PureWhite),
                    modifier = Modifier.fillMaxWidth().height(52.dp).testTag("submit_property_button")
                ) {
                    Text(
                        text = if (existing.statusEnum == PropertyStatus.DRAFT) "Submit Draft for Admin Approval" else "Save Listing Changes",
                        style = MaterialTheme.typography.titleSmall
                    )
                }
            }
            Spacer(Modifier.height(20.dp))
        }
    }
}

@Composable
private fun FormCard(title: String, content: @Composable () -> Unit) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = PureWhite),
        border = BorderStroke(1.dp, BorderHairline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = OutbrokerRedDark)
            Spacer(Modifier.height(10.dp))
            content()
        }
    }
}

@Composable
fun OwnerLeadsScreen(
    ownerId: Long,
    enquiries: List<EnquiryWithDetails>,
    visits: List<VisitWithDetails>,
    onReplyEnquiry: (enquiryId: Long, senderId: Long, propertyId: Long, reply: String) -> Unit,
    onUpdateVisitStatus: (visitId: Long, visitorId: Long, propertyId: Long, VisitStatus) -> Unit
) {
    val ownerEnquiries = enquiries.filter { it.enquiry.ownerId == ownerId }
    val ownerVisits = visits.filter { it.visit.ownerId == ownerId }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize().background(CanvasGrey)
    ) {
        item {
            SectionHeaderRow(
                title = "Incoming Visit Requests",
                subtitle = "${ownerVisits.size} scheduled property walkthroughs"
            )
        }
        if (ownerVisits.isEmpty()) {
            item {
                EmptyStatePanel(
                    icon = Icons.Filled.CalendarMonth,
                    title = "No Visit Requests Yet",
                    message = "Once your listings are Admin-approved, Tenants and Buyers can book visits here."
                )
            }
        } else {
            items(ownerVisits, key = { "ov_${it.visit.id}" }) { item ->
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = PureWhite),
                    border = BorderStroke(1.dp, BorderHairline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(item.propertyTitle, style = MaterialTheme.typography.titleSmall, color = InkPrimary)
                        Text("Visitor: ${item.visitorName} (${item.visitorPhone})", style = MaterialTheme.typography.bodySmall, color = InkSecondary)
                        Spacer(Modifier.height(4.dp))
                        Text("${item.visit.visitDate} • ${item.visit.timeSlot} • Status: ${item.visit.status}", style = MaterialTheme.typography.bodyMedium, color = OutbrokerRed, fontWeight = FontWeight.SemiBold)
                        if (item.visit.status == VisitStatus.REQUESTED.name) {
                            Spacer(Modifier.height(10.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = { onUpdateVisitStatus(item.visit.id, item.visit.visitorId, item.visit.propertyId, VisitStatus.CONFIRMED) },
                                    colors = ButtonDefaults.buttonColors(containerColor = OutbrokerRed, contentColor = PureWhite),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Confirm")
                                }
                                OutlinedButton(
                                    onClick = { onUpdateVisitStatus(item.visit.id, item.visit.visitorId, item.visit.propertyId, VisitStatus.CANCELLED) },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Decline", color = InkSecondary)
                                }
                            }
                        }
                    }
                }
            }
        }

        item {
            Spacer(Modifier.height(8.dp))
            SectionHeaderRow(
                title = "Tenant & Buyer Enquiries",
                subtitle = "${ownerEnquiries.size} direct inquiries"
            )
        }
        if (ownerEnquiries.isEmpty()) {
            item {
                EmptyStatePanel(
                    icon = Icons.Filled.Forum,
                    title = "No Enquiries Yet",
                    message = "Direct messages from interested Tenants and Buyers will appear here."
                )
            }
        } else {
            items(ownerEnquiries, key = { "oe_${it.enquiry.id}" }) { item ->
                var replyText by remember(item.enquiry.id) { mutableStateOf("") }
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = PureWhite),
                    border = BorderStroke(1.dp, BorderHairline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(item.propertyTitle, style = MaterialTheme.typography.titleSmall, color = InkPrimary)
                        Text("From ${item.senderName} (${item.senderPhone})", style = MaterialTheme.typography.bodySmall, color = InkSecondary)
                        Spacer(Modifier.height(6.dp))
                        Text(item.enquiry.message, style = MaterialTheme.typography.bodyMedium, color = InkPrimary)
                        if (!item.enquiry.ownerReply.isNullOrBlank()) {
                            Spacer(Modifier.height(8.dp))
                            Surface(color = StatusApprovedBg, shape = RoundedCornerShape(8.dp), modifier = Modifier.fillMaxWidth()) {
                                Text("Your Reply: ${item.enquiry.ownerReply}", style = MaterialTheme.typography.bodySmall, color = StatusApprovedText, modifier = Modifier.padding(10.dp))
                            }
                        } else {
                            Spacer(Modifier.height(10.dp))
                            HorizontalDivider(color = BorderHairline)
                            Spacer(Modifier.height(8.dp))
                            OutlinedTextField(
                                value = replyText,
                                onValueChange = { replyText = it },
                                label = { Text("Reply directly to ${item.senderName}") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(Modifier.height(8.dp))
                            Button(
                                onClick = {
                                    if (replyText.isNotBlank()) {
                                        onReplyEnquiry(item.enquiry.id, item.enquiry.senderId, item.enquiry.propertyId, replyText)
                                        replyText = ""
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = OutbrokerRed, contentColor = PureWhite)
                            ) {
                                Text("Send Reply")
                            }
                        }
                    }
                }
            }
        }
    }
}
