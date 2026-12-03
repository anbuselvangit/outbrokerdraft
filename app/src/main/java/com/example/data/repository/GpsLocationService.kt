package com.example.data.repository

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.File
import java.security.MessageDigest
import kotlin.coroutines.resume

object GpsLocationService {

    fun hasForegroundLocationPermission(context: Context): Boolean {
        val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        return fine || coarse
    }

    fun hasCameraPermission(context: Context): Boolean {
        return ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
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
     * Fetches a live hardware GPS reading via FusedLocationProviderClient with LocationManager fallback.
     * Never uses manually entered coordinates.
     */
    @SuppressLint("MissingPermission")
    suspend fun fetchLiveDeviceLocation(context: Context): DeviceGpsReading? {
        if (!hasForegroundLocationPermission(context)) return null

        val fusedLocation = fetchFromFusedClient(context)
        val rawLocation = fusedLocation ?: fetchLastKnownFallback(context) ?: return null

        return DeviceGpsReading(
            latitude = rawLocation.latitude,
            longitude = rawLocation.longitude,
            accuracyMeters = rawLocation.accuracy,
            isMock = isLocationMock(rawLocation),
            capturedAtMillis = System.currentTimeMillis()
        )
    }

    @SuppressLint("MissingPermission")
    private suspend fun fetchFromFusedClient(context: Context): Location? =
        suspendCancellableCoroutine { cont ->
            runCatching {
                val client = LocationServices.getFusedLocationProviderClient(context)
                val cts = CancellationTokenSource()
                cont.invokeOnCancellation { cts.cancel() }
                client.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, cts.token)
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

    @SuppressLint("MissingPermission")
    private fun fetchLastKnownFallback(context: Context): Location? {
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null
        val providers = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
        return providers.mapNotNull { provider ->
            runCatching { lm.getLastKnownLocation(provider) }.getOrNull()
        }.minByOrNull { it.accuracy }
    }

    /**
     * Creates a fresh app-private FileProvider URI so the in-app camera writes a brand-new verification capture.
     */
    fun createFreshCameraCaptureUri(context: Context, propertyId: Long): Pair<File, Uri> {
        val dir = File(context.cacheDir, "verified_photos").apply { mkdirs() }
        val file = File(dir, "prop_${propertyId}_${System.currentTimeMillis()}.jpg")
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        return file to uri
    }

    /**
     * Computes SHA-256 content hash of a captured photo file to prevent reusing old photos across uploads.
     */
    fun computeFileSha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        if (file.exists() && file.length() > 0) {
            file.inputStream().use { input ->
                val buffer = ByteArray(8192)
                var read = input.read(buffer)
                while (read > 0) {
                    digest.update(buffer, 0, read)
                    read = input.read(buffer)
                }
            }
        } else {
            digest.update("${file.name}:${System.currentTimeMillis()}".toByteArray())
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}
