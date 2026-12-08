package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.GpsVerificationLogEntity
import com.example.data.model.PropertyFull
import com.example.data.repository.DeviceGpsReading
import com.example.data.repository.GpsLocationService
import com.example.ui.components.InAppCameraXCaptureView
import com.example.ui.components.PropertyStatusBadge
import com.example.ui.components.formatTimestamp
import com.example.ui.theme.BorderHairline
import com.example.ui.theme.CanvasGrey
import com.example.ui.theme.InkMuted
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.OutbrokerRed
import com.example.ui.theme.OutbrokerRedContainer
import com.example.ui.theme.PureWhite
import com.example.ui.theme.StatusApprovedBg
import com.example.ui.theme.StatusApprovedText
import com.example.ui.theme.StatusPendingBg
import com.example.ui.theme.StatusPendingText
import com.example.ui.theme.StatusRejectedBg
import com.example.ui.theme.StatusRejectedText
import com.example.ui.viewmodel.VerificationFlowStage
import com.example.ui.viewmodel.VerificationFlowUiState
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale

/**
 * Live Property Verification Screen.
 *
 * Security invariants:
 *  - Uses ONLY in-app CameraX capture (InAppCameraXCaptureView).
 *  - Zero gallery pickers, zero ACTION_PICK, zero GetContent, zero system camera intents.
 *  - Requires BOTH CAMERA and ACCESS_FINE_LOCATION permissions with rationale + Settings shortcut when denied.
 *  - Acquires fresh high-accuracy GPS (getCurrentLocation only, fix timestamp) and uploads multipart JPEG to backend.
 *  - Displays explicit states: permissions, capturing, uploading, pending review, approved, rejected with reason.
 */
@Composable
fun PropertyVerificationScreen(
    propertyFull: PropertyFull,
    gpsLogs: List<GpsVerificationLogEntity>,
    uiState: VerificationFlowUiState,
    onBack: () -> Unit,
    onRefreshStatus: (Long) -> Unit,
    onStartCapture: (Long) -> Unit,
    onCancelCapture: () -> Unit,
    onSubmitCapturedPhoto: (Long, File, DeviceGpsReading?) -> Unit
) {
    BackHandler {
        if (uiState.stage == VerificationFlowStage.CAPTURING) {
            onCancelCapture()
        } else {
            onBack()
        }
    }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prop = propertyFull.property

    var hasCameraPerm by remember { mutableStateOf(GpsLocationService.hasCameraPermission(context)) }
    var hasFineLocationPerm by remember { mutableStateOf(GpsLocationService.hasFineLocationPermission(context)) }
    var permissionDeniedExplicitly by remember { mutableStateOf(false) }
    var isAcquiringGps by remember { mutableStateOf(false) }
    var localCaptureError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(prop.id) {
        onRefreshStatus(prop.id)
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val camOk = grants[Manifest.permission.CAMERA] == true || GpsLocationService.hasCameraPermission(context)
        val fineLocOk = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true || GpsLocationService.hasFineLocationPermission(context)
        hasCameraPerm = camOk
        hasFineLocationPerm = fineLocOk
        if (camOk && fineLocOk) {
            permissionDeniedExplicitly = false
            localCaptureError = null
            onStartCapture(prop.id)
        } else {
            permissionDeniedExplicitly = true
        }
    }

    fun openAppSettings() {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", context.packageName, null)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    fun requestPermissionsOrStartCapture() {
        hasCameraPerm = GpsLocationService.hasCameraPermission(context)
        hasFineLocationPerm = GpsLocationService.hasFineLocationPermission(context)
        if (hasCameraPerm && hasFineLocationPerm) {
            permissionDeniedExplicitly = false
            localCaptureError = null
            onStartCapture(prop.id)
        } else {
            permissionLauncher.launch(
                arrayOf(
                    Manifest.permission.CAMERA,
                    Manifest.permission.ACCESS_FINE_LOCATION
                )
            )
        }
    }

    // Full-screen in-app CameraX capture stage (zero external camera or gallery intents)
    if (uiState.stage == VerificationFlowStage.CAPTURING && hasCameraPerm && hasFineLocationPerm) {
        InAppCameraXCaptureView(
            propertyId = prop.id,
            propertyTitle = prop.title,
            geofenceRadiusMeters = uiState.geofenceRadiusMeters,
            maxAccuracyMeters = uiState.maxAccuracyMeters,
            onCaptured = { capturedFile ->
                isAcquiringGps = true
                localCaptureError = null
                scope.launch {
                    val freshFix = GpsLocationService.fetchFreshHighAccuracyLocation(context)
                    isAcquiringGps = false
                    onSubmitCapturedPhoto(prop.id, capturedFile, freshFix)
                }
            },
            onError = { err ->
                localCaptureError = err
                onCancelCapture()
            },
            onCancel = onCancelCapture
        )
        return
    }

    val effectiveStage = when {
        prop.locationVerified && uiState.stage == VerificationFlowStage.READY -> VerificationFlowStage.APPROVED
        else -> uiState.stage
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CanvasGrey)
    ) {
        // Header
        Surface(color = PureWhite, shadowElevation = 1.dp) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("verification_back_btn")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back to listings",
                        tint = InkPrimary
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Live Photo & GPS Verification",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = InkPrimary
                    )
                    Text(
                        text = prop.title,
                        style = MaterialTheme.typography.bodySmall,
                        color = InkSecondary,
                        maxLines = 1
                    )
                }
                IconButton(
                    onClick = { onRefreshStatus(prop.id) },
                    modifier = Modifier.testTag("verification_refresh_btn")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Refresh,
                        contentDescription = "Refresh verification status",
                        tint = InkPrimary
                    )
                }
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Property Summary & Honest GPS Disclaimer
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = PureWhite),
                    border = BorderStroke(1.dp, BorderHairline)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Registered Property Pin",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = InkPrimary
                            )
                            PropertyStatusBadge(prop.statusEnum)
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "${prop.address}, ${prop.locality}, ${prop.city}",
                            style = MaterialTheme.typography.bodySmall,
                            color = InkSecondary
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = String.format(
                                Locale.US,
                                "Registered: %.5f, %.5f • Verification radius: %.0fm • Max GPS error: ±%.0fm",
                                prop.latitude,
                                prop.longitude,
                                uiState.geofenceRadiusMeters,
                                uiState.maxAccuracyMeters
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = InkMuted
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Note: Smartphone GPS readings are approximate and vary near tall buildings. Photos must be captured live in-app (no gallery uploads) and reviewed by the Administrator.",
                            style = MaterialTheme.typography.bodySmall,
                            color = InkSecondary
                        )
                    }
                }
            }

            // Runtime Permissions Gate & Settings Shortcut
            if (!hasCameraPerm || !hasFineLocationPerm || permissionDeniedExplicitly) {
                item {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = StatusRejectedBg),
                        border = BorderStroke(1.dp, StatusRejectedText.copy(alpha = 0.25f)),
                        modifier = Modifier.testTag("verification_permission_card")
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Filled.ErrorOutline,
                                    contentDescription = null,
                                    tint = StatusRejectedText
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Camera & Precise Location Required",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = StatusRejectedText
                                )
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "OUTBROKER requires live Camera access and Precise (Fine) Location to verify that a fresh photo was taken near the property. Capture is blocked until both permissions are granted.",
                                style = MaterialTheme.typography.bodySmall,
                                color = InkPrimary
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Button(
                                    onClick = { requestPermissionsOrStartCapture() },
                                    colors = ButtonDefaults.buttonColors(containerColor = OutbrokerRed),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("grant_permissions_btn")
                                ) {
                                    Text("Grant Permissions", color = PureWhite, fontWeight = FontWeight.Bold)
                                }
                                OutlinedButton(
                                    onClick = { openAppSettings() },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("open_settings_btn")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Settings,
                                        contentDescription = "Open App Settings",
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("App Settings")
                                }
                            }
                        }
                    }
                }
            }

            // Active State Card (Uploading / Pending Review / Approved / Rejected / Ready)
            item {
                when {
                    isAcquiringGps || effectiveStage == VerificationFlowStage.UPLOADING -> {
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = PureWhite),
                            border = BorderStroke(1.dp, BorderHairline),
                            modifier = Modifier.testTag("verification_uploading_card")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(20.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(28.dp),
                                    color = OutbrokerRed,
                                    strokeWidth = 3.dp
                                )
                                Column {
                                    Text(
                                        text = if (isAcquiringGps) "Acquiring Fresh High-Accuracy GPS Fix..." else "Submitting Verification...",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = InkPrimary
                                    )
                                    Text(
                                        text = uiState.statusMessage ?: "Verifying nonce, fresh GPS fix, and JPEG integrity on server.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = InkSecondary
                                    )
                                }
                            }
                        }
                    }

                    effectiveStage == VerificationFlowStage.APPROVED -> {
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = StatusApprovedBg),
                            border = BorderStroke(1.dp, StatusApprovedText.copy(alpha = 0.25f)),
                            modifier = Modifier.testTag("verification_approved_card")
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Filled.Verified, contentDescription = null, tint = StatusApprovedText)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "Location & Live Photo Approved",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = StatusApprovedText
                                    )
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                MetricsRow(uiState.distanceMeters, uiState.accuracyMeters)
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = "The Administrator approved your live verification capture. You may proceed with listing publication.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = InkPrimary
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                                Button(
                                    onClick = onBack,
                                    colors = ButtonDefaults.buttonColors(containerColor = StatusApprovedText),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("verification_proceed_btn")
                                ) {
                                    Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = PureWhite)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Proceed to My Listings", color = PureWhite, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }

                    effectiveStage == VerificationFlowStage.PENDING_ADMIN_REVIEW -> {
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = StatusPendingBg),
                            border = BorderStroke(1.dp, StatusPendingText.copy(alpha = 0.25f)),
                            modifier = Modifier.testTag("verification_pending_card")
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Filled.HourglassTop, contentDescription = null, tint = StatusPendingText)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "Pending Administrator Review",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = StatusPendingText
                                    )
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                MetricsRow(uiState.distanceMeters, uiState.accuracyMeters)
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = uiState.statusMessage
                                        ?: "Your live photo passed server GPS checks and is queued for Administrator review. You will be notified once approved or if a recapture is needed.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = InkPrimary
                                )
                            }
                        }
                    }

                    effectiveStage == VerificationFlowStage.REJECTED -> {
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = StatusRejectedBg),
                            border = BorderStroke(1.dp, StatusRejectedText.copy(alpha = 0.3f)),
                            modifier = Modifier.testTag("verification_rejected_card")
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Filled.ErrorOutline, contentDescription = null, tint = StatusRejectedText)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "Verification Rejected — Recapture Needed",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = StatusRejectedText
                                    )
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                MetricsRow(uiState.distanceMeters, uiState.accuracyMeters)
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = "Reason: ${uiState.rejectionReason ?: uiState.errorMessage ?: "Please capture a clearer live photo near the property."}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = InkPrimary
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                                Button(
                                    onClick = { requestPermissionsOrStartCapture() },
                                    colors = ButtonDefaults.buttonColors(containerColor = OutbrokerRed),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("verification_recapture_btn")
                                ) {
                                    Icon(Icons.Filled.CameraAlt, contentDescription = null, tint = PureWhite)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Recapture Live Photo", color = PureWhite, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }

                    else -> {
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = PureWhite),
                            border = BorderStroke(1.dp, BorderHairline),
                            modifier = Modifier.testTag("verification_ready_card")
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Filled.GpsFixed, contentDescription = null, tint = OutbrokerRed)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "Capture On-Site Verification Photo",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = InkPrimary
                                    )
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = "Step 1: Request a 10-minute server challenge.\nStep 2: Capture a live in-app photo using CameraX.\nStep 3: Fresh high-accuracy GPS is validated on the server and sent to the Administrator.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = InkSecondary
                                )
                                val err = localCaptureError ?: uiState.errorMessage
                                if (!err.isNullOrBlank()) {
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = OutbrokerRedContainer
                                    ) {
                                        Text(
                                            text = err,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = OutbrokerRed,
                                            modifier = Modifier.padding(10.dp)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(14.dp))
                                Button(
                                    onClick = { requestPermissionsOrStartCapture() },
                                    colors = ButtonDefaults.buttonColors(containerColor = OutbrokerRed),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(50.dp)
                                        .testTag("capture_live_photo_btn")
                                ) {
                                    Icon(Icons.Filled.CameraAlt, contentDescription = null, tint = PureWhite)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Open In-App Camera", color = PureWhite, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }

            // Recent Server-Cached Verification Attempts
            item {
                Text(
                    text = "Recent Verification Attempts (${gpsLogs.size})",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = InkPrimary
                )
            }

            if (gpsLogs.isEmpty()) {
                item {
                    Card(
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = PureWhite),
                        border = BorderStroke(1.dp, BorderHairline)
                    ) {
                        Text(
                            text = "No verification uploads submitted yet for this property.",
                            style = MaterialTheme.typography.bodySmall,
                            color = InkMuted,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            } else {
                items(gpsLogs, key = { it.id }) { log ->
                    Card(
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = PureWhite),
                        border = BorderStroke(1.dp, BorderHairline)
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = log.result,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = InkPrimary
                                )
                                Text(
                                    text = formatTimestamp(log.createdAt),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = InkMuted
                                )
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = log.reason,
                                style = MaterialTheme.typography.bodySmall,
                                color = InkSecondary
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MetricsRow(distanceMeters: Double?, accuracyMeters: Float?) {
    if (distanceMeters == null && accuracyMeters == null) return
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (distanceMeters != null) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = PureWhite
            ) {
                Text(
                    text = String.format(Locale.US, "Distance: %.1fm", distanceMeters),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = InkPrimary,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
        }
        if (accuracyMeters != null) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = PureWhite
            ) {
                Text(
                    text = String.format(Locale.US, "GPS Accuracy: ±%.1fm", accuracyMeters),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = InkPrimary,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
        }
    }
}
