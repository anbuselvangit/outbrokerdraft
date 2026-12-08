package com.example.data.repository

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.os.Build
import androidx.core.content.ContextCompat
import com.google.android.gms.location.CurrentLocationRequest
import com.google.android.gms.location.Granularity
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.File
import kotlin.coroutines.resume

/**
 * Hardware GPS & in-app capture helper for OUTBROKER live verification.
 *
 * Security invariants:
 *  - Strictly requires ACCESS_FINE_LOCATION (never coarse-only).
 *  - Uses ONLY a fresh high-accuracy fix from FusedLocationProviderClient.getCurrentLocation.
 *  - NEVER falls back to getLastKnownLocation / cached coordinates.
 *  - Stamps capturedAtMillis from Location.getTime() (the hardware fix timestamp), never System.currentTimeMillis().
 *  - Reports Location.isMock (API 31+) / isFromMockProvider (API < 31) directly to the backend.
 */
object GpsLocationService {

    fun hasFineLocationPermission(context: Context): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun hasForegroundLocationPermission(context: Context): Boolean = hasFineLocationPermission(context)

    fun hasCameraPermission(context: Context): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
    }

    @Suppress("DEPRECATION")
    private fun isLocationMock(location: Location): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            location.isMock
        } else {
            location.isFromMockProvider
        }
    }

    /**
     * Fetches a fresh high-accuracy hardware GPS fix via FusedLocationProviderClient.getCurrentLocation.
     * Returns null if permission is missing or if no fresh satellite/fused fix is obtainable.
     */
    @SuppressLint("MissingPermission")
    suspend fun fetchFreshHighAccuracyLocation(context: Context): DeviceGpsReading? {
        if (!hasFineLocationPermission(context)) return null

        val rawLocation = fetchFreshFromFusedClient(context) ?: return null
        if (rawLocation.time <= 0L) return null

        return DeviceGpsReading(
            latitude = rawLocation.latitude,
            longitude = rawLocation.longitude,
            accuracyMeters = rawLocation.accuracy,
            isMock = isLocationMock(rawLocation),
            capturedAtMillis = rawLocation.time
        )
    }

    @SuppressLint("MissingPermission")
    private suspend fun fetchFreshFromFusedClient(context: Context): Location? =
        suspendCancellableCoroutine { cont ->
            runCatching {
                val client = LocationServices.getFusedLocationProviderClient(context)
                val cts = CancellationTokenSource()
                cont.invokeOnCancellation { cts.cancel() }

                val request = CurrentLocationRequest.Builder()
                    .setPriority(Priority.PRIORITY_HIGH_ACCURACY)
                    .setGranularity(Granularity.GRANULARITY_FINE)
                    .setMaxUpdateAgeMillis(0L) // Force a brand-new fix; never return a cached location
                    .setDurationMillis(15_000L)
                    .build()

                client.getCurrentLocation(request, cts.token)
                    .addOnSuccessListener { loc ->
                        if (cont.isActive) cont.resume(loc)
                    }
                    .addOnFailureListener {
                        if (cont.isActive) cont.resume(null)
                    }
            }.onFailure {
                if (cont.isActive) cont.resume(null)
            }
        }

    /**
     * Creates a temporary JPEG file inside app-private cache storage for CameraX ImageCapture.
     */
    fun createPrivateCaptureFile(context: Context, propertyId: Long): File {
        val dir = File(context.cacheDir, "camerax_verifications").apply { mkdirs() }
        return File(dir, "live_prop_${propertyId}_${System.nanoTime()}.jpg")
    }
}
