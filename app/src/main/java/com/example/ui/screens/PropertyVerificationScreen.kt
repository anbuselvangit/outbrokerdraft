package com.example.ui.screens

import android.Manifest
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.Verified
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.unit.dp
import com.example.data.model.DocumentType
import com.example.data.model.DocumentVerificationStatus
import com.example.data.model.GpsVerificationLogEntity
import com.example.data.model.GpsVerificationResult
import com.example.data.model.PhotoVerificationStatus
import com.example.data.model.PropertyDocumentEntity
import com.example.data.model.PropertyFull
import com.example.data.repository.DeviceGpsReading
import com.example.data.repository.GeofenceEvaluation
import com.example.data.repository.GpsLocationService
import com.example.ui.components.PropertyMediaImage
import com.example.ui.components.PropertyStatusBadge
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
import com.example.ui.theme.StatusRejectedBg
import com.example.ui.theme.StatusRejectedText
import com.example.ui.theme.SurfaceMuted
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PropertyVerificationScreen(
    propertyFull: PropertyFull,
    gpsLogs: List<GpsVerificationLogEntity>,
    documents: List<PropertyDocumentEntity>,
    lastEvaluation: GeofenceEvaluation?,
    maxAccuracyThresholdMeters: Float,
    onBack: () -> Unit,
    onVerifyGpsOnly: (propertyId: Long, permissionGranted: Boolean, reading: DeviceGpsReading?) -> Unit,
    onVerifyAndUploadLivePhoto: (propertyId: Long, imageRef: String, captureNonce: String, permissionGranted: Boolean, reading: DeviceGpsReading?) -> Unit,
    onUploadDocument: (propertyId: Long, docType: DocumentType, fileName: String, mimeType: String, fileSizeBytes: Long, uri: String) -> Unit
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prop = propertyFull.property

    var isFetchingGps by remember { mutableStateOf(false) }
    var lastLiveReading by remember { mutableStateOf<DeviceGpsReading?>(null) }
    var pendingCaptureFile by remember { mutableStateOf<File?>(null) }
    var pendingCaptureUri by remember { mutableStateOf<Uri?>(null) }
    var pendingActionAfterPermission by remember { mutableStateOf<String?>(null) }
    var selectedDocType by remember { mutableStateOf(DocumentType.OWNERSHIP_DEED) }

    // Real in-app camera capture using FileProvider (anti-gallery spoofing)
    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val capturedFile = pendingCaptureFile
        val capturedUri = pendingCaptureUri
        if (success && capturedFile != null && capturedUri != null) {
            isFetchingGps = true
            scope.launch {
                val permGranted = GpsLocationService.hasForegroundLocationPermission(context)
                val reading = if (permGranted) GpsLocationService.fetchLiveDeviceLocation(context) else null
                lastLiveReading = reading
                val nonceHash = GpsLocationService.computeFileSha256(capturedFile)
                isFetchingGps = false
                onVerifyAndUploadLivePhoto(
                    prop.id,
                    capturedUri.toString(),
                    nonceHash,
                    permGranted,
                    reading
                )
            }
        }
    }

    fun launchCameraVerification() {
        val (file, uri) = GpsLocationService.createFreshCameraCaptureUri(context, prop.id)
        pendingCaptureFile = file
        pendingCaptureUri = uri
        cameraLauncher.launch(uri)
    }

    fun runLiveGpsCheck() {
        isFetchingGps = true
        scope.launch {
            val permGranted = GpsLocationService.hasForegroundLocationPermission(context)
            val reading = if (permGranted) GpsLocationService.fetchLiveDeviceLocation(context) else null
            lastLiveReading = reading
            isFetchingGps = false
            onVerifyGpsOnly(prop.id, permGranted, reading)
        }
    }

    // Foreground location + camera runtime permission request (Play Policy compliant)
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val locOk = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true ||
            GpsLocationService.hasForegroundLocationPermission(context)
        val camOk = grants[Manifest.permission.CAMERA] == true ||
            GpsLocationService.hasCameraPermission(context)

        when (pendingActionAfterPermission) {
            "GPS_ONLY" -> {
                if (locOk) runLiveGpsCheck()
                else onVerifyGpsOnly(prop.id, false, null)
            }
            "CAMERA" -> {
                if (locOk && camOk) launchCameraVerification()
                else onVerifyGpsOnly(prop.id, false, null)
            }
        }
        pendingActionAfterPermission = null
    }

    // Zero-permission SAF document picker for private ownership & legal verification files
    val docPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            val mime = context.contentResolver.getType(uri) ?: "application/pdf"
            var displayName = "property_document"
            var fileSize = 1024L
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (cursor.moveToFirst()) {
                    if (nameIdx >= 0) displayName = cursor.getString(nameIdx) ?: displayName
                    if (sizeIdx >= 0) fileSize = cursor.getLong(sizeIdx)
                }
            }
            onUploadDocument(prop.id, selectedDocType, displayName, mime, fileSize, uri.toString())
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CanvasGrey)
    ) {
        // Header
        Surface(color = PureWhite, shadowElevation = 2.dp, modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("verify_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = InkPrimary)
                    }
                    Column {
                        Text("GPS & Legal Verification", style = MaterialTheme.typography.titleMedium, color = OutbrokerRedDark)
                        Text("#${prop.id} • ${prop.locality}", style = MaterialTheme.typography.labelSmall, color = InkMuted)
                    }
                }
                PropertyStatusBadge(status = prop.statusEnum)
            }
        }

        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            // 1. Registered Geofence Card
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
                            Text("1. Live GPS Geofence Verification", style = MaterialTheme.typography.titleMedium, color = OutbrokerRedDark)
                            if (prop.locationVerified) {
                                Surface(color = StatusApprovedBg, shape = RoundedCornerShape(50)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    ) {
                                        Icon(Icons.Filled.Verified, contentDescription = null, tint = StatusApprovedText, modifier = Modifier.size(14.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("GPS Verified", style = MaterialTheme.typography.labelSmall, color = StatusApprovedText, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }

                        Text(
                            text = "Registered Property Coordinates: %.6f, %.6f\nPermitted Geofence Radius: %.0fm • Max GPS Accuracy Tolerance: ±%.0fm".format(
                                Locale.US,
                                prop.latitude,
                                prop.longitude,
                                prop.geofenceRadiusMeters,
                                maxAccuracyThresholdMeters
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = InkSecondary
                        )
                        Text(
                            text = "Note: Mobile GPS accuracy varies indoors/near tall buildings. Live hardware coordinates are checked against the geofence, accuracy threshold, mock-location flags, and capture uniqueness before accepting verified property photos.",
                            style = MaterialTheme.typography.labelSmall,
                            color = InkMuted
                        )

                        if (lastLiveReading != null) {
                            val r = lastLiveReading!!
                            Surface(color = SurfaceMuted, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                                Text(
                                    text = "Last Device Fix: %.6f, %.6f (±%.1fm) • Mock Flag: %s".format(
                                        Locale.US, r.latitude, r.longitude, r.accuracyMeters, if (r.isMock) "DETECTED" else "None"
                                    ),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = InkPrimary,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }

                        if (lastEvaluation != null) {
                            val bg = if (lastEvaluation.passed) StatusApprovedBg else StatusRejectedBg
                            val fg = if (lastEvaluation.passed) StatusApprovedText else StatusRejectedText
                            Surface(color = bg, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                                Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = if (lastEvaluation.passed) Icons.Filled.CheckCircle else Icons.Filled.ErrorOutline,
                                        contentDescription = null,
                                        tint = fg
                                    )
                                    Spacer(Modifier.width(10.dp))
                                    Column {
                                        Text(lastEvaluation.result.label, style = MaterialTheme.typography.labelLarge, color = fg, fontWeight = FontWeight.Bold)
                                        Text(lastEvaluation.message, style = MaterialTheme.typography.bodySmall, color = fg)
                                    }
                                }
                            }
                        }

                        if (isFetchingGps) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                CircularProgressIndicator(color = OutbrokerRed, modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                                Text("Acquiring high-accuracy live GPS fix...", style = MaterialTheme.typography.bodySmall, color = InkSecondary)
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = {
                                    if (GpsLocationService.hasForegroundLocationPermission(context)) {
                                        runLiveGpsCheck()
                                    } else {
                                        pendingActionAfterPermission = "GPS_ONLY"
                                        permissionLauncher.launch(
                                            arrayOf(
                                                Manifest.permission.ACCESS_FINE_LOCATION,
                                                Manifest.permission.ACCESS_COARSE_LOCATION
                                            )
                                        )
                                    }
                                },
                                border = BorderStroke(1.dp, OutbrokerRed),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = OutbrokerRed),
                                modifier = Modifier.weight(1f).height(48.dp).testTag("check_live_gps_button")
                            ) {
                                Icon(Icons.Filled.GpsFixed, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Check GPS")
                            }
                            Button(
                                onClick = {
                                    if (GpsLocationService.hasForegroundLocationPermission(context) &&
                                        GpsLocationService.hasCameraPermission(context)
                                    ) {
                                        launchCameraVerification()
                                    } else {
                                        pendingActionAfterPermission = "CAMERA"
                                        permissionLauncher.launch(
                                            arrayOf(
                                                Manifest.permission.ACCESS_FINE_LOCATION,
                                                Manifest.permission.ACCESS_COARSE_LOCATION,
                                                Manifest.permission.CAMERA
                                            )
                                        )
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = OutbrokerRed, contentColor = PureWhite),
                                modifier = Modifier.weight(1.3f).height(48.dp).testTag("capture_verified_photo_button")
                            ) {
                                Icon(Icons.Filled.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Live Camera Photo")
                            }
                        }
                    }
                }
            }

            // 2. Uploaded Photos & Verification Status
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = PureWhite),
                    border = BorderStroke(1.dp, BorderHairline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            "2. Property Photos (${propertyFull.verifiedPhotoCount}/${propertyFull.images.size} GPS Verified)",
                            style = MaterialTheme.typography.titleMedium,
                            color = OutbrokerRedDark
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            propertyFull.images.forEach { img ->
                                val isVerified = img.verificationEnum == PhotoVerificationStatus.VERIFIED
                                Column(modifier = Modifier.width(148.dp)) {
                                    Box(modifier = Modifier.fillMaxWidth().height(98.dp)) {
                                        PropertyMediaImage(
                                            imageRef = img.imageRef,
                                            contentDescription = "Property photo",
                                            modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(10.dp))
                                        )
                                        Surface(
                                            color = if (isVerified) StatusApprovedBg else StatusPendingBg,
                                            shape = RoundedCornerShape(6.dp),
                                            modifier = Modifier.align(Alignment.TopStart).padding(6.dp)
                                        ) {
                                            Text(
                                                text = if (isVerified) "GPS Verified" else "Unverified",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (isVerified) StatusApprovedText else StatusPendingText,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        text = if (isVerified && img.distanceMeters != null && img.gpsAccuracyMeters != null) {
                                            "Dist: %.1fm • ±%.1fm".format(Locale.US, img.distanceMeters, img.gpsAccuracyMeters)
                                        } else {
                                            "No live GPS proof"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = InkMuted
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 3. Private Legal & Ownership Documents
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = PureWhite),
                    border = BorderStroke(1.dp, BorderHairline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Lock, contentDescription = null, tint = OutbrokerRed, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("3. Private Ownership & Legal Documents", style = MaterialTheme.typography.titleMedium, color = OutbrokerRedDark)
                        }
                        Text(
                            "Access restricted strictly to you and Administrators (hidden from Tenants & Buyers). Supported: PDF, JPG, PNG (max 5 MB).",
                            style = MaterialTheme.typography.bodySmall,
                            color = InkSecondary
                        )
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            DocumentType.entries.forEach { dt ->
                                FilterChip(
                                    selected = selectedDocType == dt,
                                    onClick = { selectedDocType = dt },
                                    label = { Text(dt.label) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = OutbrokerRedContainer,
                                        selectedLabelColor = OutbrokerRed
                                    )
                                )
                            }
                        }
                        OutlinedButton(
                            onClick = {
                                docPickerLauncher.launch(arrayOf("application/pdf", "image/jpeg", "image/png", "image/webp"))
                            },
                            border = BorderStroke(1.dp, OutbrokerRed),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = OutbrokerRed),
                            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("upload_document_button")
                        ) {
                            Icon(Icons.Filled.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Upload ${selectedDocType.label} (PDF / Image)")
                        }

                        if (documents.isNotEmpty()) {
                            HorizontalDivider(color = BorderHairline)
                            documents.forEach { doc ->
                                val (bg, fg) = when (doc.statusEnum) {
                                    DocumentVerificationStatus.APPROVED -> StatusApprovedBg to StatusApprovedText
                                    DocumentVerificationStatus.REJECTED -> StatusRejectedBg to StatusRejectedText
                                    DocumentVerificationStatus.PENDING -> StatusPendingBg to StatusPendingText
                                }
                                Surface(color = SurfaceMuted, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                                Icon(Icons.Filled.Description, contentDescription = null, tint = OutbrokerRed, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(6.dp))
                                                Text(doc.fileName, style = MaterialTheme.typography.labelLarge, color = InkPrimary)
                                            }
                                            Surface(color = bg, shape = RoundedCornerShape(50)) {
                                                Text(
                                                    doc.statusEnum.label,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = fg,
                                                    fontWeight = FontWeight.Bold,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                        Text("${doc.typeEnum.label} • ${doc.fileSizeBytes / 1024} KB • ${formatTimestamp(doc.createdAt)}", style = MaterialTheme.typography.labelSmall, color = InkMuted)
                                        if (!doc.reviewNote.isNullOrBlank()) {
                                            Text("Admin Note: ${doc.reviewNote}", style = MaterialTheme.typography.bodySmall, color = fg)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 4. Immutable GPS Verification Logs
            item {
                Text("4. Immutable GPS Verification Audit Log (${gpsLogs.size})", style = MaterialTheme.typography.titleMedium, color = OutbrokerRedDark)
            }
            if (gpsLogs.isEmpty()) {
                item {
                    Surface(color = PureWhite, shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, BorderHairline), modifier = Modifier.fillMaxWidth()) {
                        Text(
                            "No GPS verification attempts recorded for this property yet.",
                            style = MaterialTheme.typography.bodySmall,
                            color = InkMuted,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            } else {
                items(gpsLogs, key = { it.id }) { log ->
                    val ok = log.resultEnum == GpsVerificationResult.VERIFIED
                    Card(
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = PureWhite),
                        border = BorderStroke(1.dp, BorderHairline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Surface(
                                    color = if (ok) StatusApprovedBg else StatusRejectedBg,
                                    shape = RoundedCornerShape(6.dp)
                                ) {
                                    Text(
                                        log.resultEnum.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (ok) StatusApprovedText else StatusRejectedText,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                    )
                                }
                                Text(formatTimestamp(log.createdAt), style = MaterialTheme.typography.labelSmall, color = InkMuted)
                            }
                            Text(log.reason, style = MaterialTheme.typography.bodySmall, color = InkPrimary)
                            val coordsText = if (log.capturedLat != null && log.capturedLng != null) {
                                "Captured: %.5f, %.5f • Dist: %.1fm / %.0fm • Acc: ±%.1fm".format(
                                    Locale.US,
                                    log.capturedLat,
                                    log.capturedLng,
                                    log.distanceMeters ?: 0.0,
                                    log.geofenceRadiusMeters,
                                    log.accuracyMeters ?: 0f
                                )
                            } else {
                                "No GPS fix captured"
                            }
                            Text(coordsText, style = MaterialTheme.typography.labelSmall, color = InkMuted)
                        }
                    }
                }
            }
        }
    }
}
