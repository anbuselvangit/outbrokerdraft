package com.example

import android.Manifest
import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.repository.GpsLocationService
import com.example.data.repository.OutbrokerRepository
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File

/**
 * Automated Android verification security tests:
 *  1. Confirms there is NO gallery picker (ACTION_PICK, GetContent, PickVisualMedia, OpenDocument)
 *     or external system camera intent (TakePicture, ACTION_IMAGE_CAPTURE) in the live verification flow.
 *  2. Confirms GpsLocationService requires ACCESS_FINE_LOCATION (rejects coarse-only) and never falls back to last-known location.
 *  3. Confirms local-only verifyAndSaveLivePropertyPhoto path has been permanently removed from OutbrokerRepository.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class LivePhotoVerificationSecurityTest {

    @Test
    fun verificationFlowHasNoGalleryPickerOrSystemCameraIntent() {
        val candidateRoots = listOf(
            File("src/main/java/com/example/ui/screens/PropertyVerificationScreen.kt"),
            File("app/src/main/java/com/example/ui/screens/PropertyVerificationScreen.kt")
        )
        val screenFile = candidateRoots.firstOrNull { it.exists() }
        assertTrue("PropertyVerificationScreen.kt must exist for static audit", screenFile != null)

        val cameraFile = listOf(
            File("src/main/java/com/example/ui/components/InAppCameraXCaptureView.kt"),
            File("app/src/main/java/com/example/ui/components/InAppCameraXCaptureView.kt")
        ).firstOrNull { it.exists() }
        assertTrue("InAppCameraXCaptureView.kt must exist for static audit", cameraFile != null)

        val screenCode = stripComments(screenFile!!.readText())
        val cameraCode = stripComments(cameraFile!!.readText())
        val combined = "$screenCode\n$cameraCode"

        val forbiddenApis = listOf(
            "ACTION_PICK",
            "ACTION_GET_CONTENT",
            "ACTION_OPEN_DOCUMENT",
            "ACTION_IMAGE_CAPTURE",
            "ActivityResultContracts.GetContent",
            "ActivityResultContracts.OpenDocument",
            "ActivityResultContracts.PickVisualMedia",
            "ActivityResultContracts.PickMultipleVisualMedia",
            "ActivityResultContracts.TakePicture",
            "getLastKnownLocation",
            "lastLocation"
        )
        for (forbidden in forbiddenApis) {
            assertFalse(
                "Forbidden picker/external-camera/last-known API '$forbidden' found in live verification flow!",
                combined.contains(forbidden)
            )
        }

        // Must use CameraX in-app capture
        assertTrue("InAppCameraXCaptureView must use CameraX ImageCapture", cameraCode.contains("ImageCapture"))
        assertTrue("InAppCameraXCaptureView must use CameraX PreviewView", cameraCode.contains("PreviewView"))
    }

    @Test
    fun gpsLocationServiceRequiresFineLocationAndNeverFallsBackToLastKnown() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val shadowApp = shadowOf(app)

        // Coarse-only permission must NOT satisfy fine location requirement
        shadowApp.grantPermissions(Manifest.permission.ACCESS_COARSE_LOCATION)
        shadowApp.denyPermissions(Manifest.permission.ACCESS_FINE_LOCATION)

        assertFalse(
            "Coarse-only permission must be rejected for live property verification",
            GpsLocationService.hasFineLocationPermission(app as Context)
        )
        assertNull(
            "fetchFreshHighAccuracyLocation must return null when ACCESS_FINE_LOCATION is denied",
            GpsLocationService.fetchFreshHighAccuracyLocation(app)
        )

        // Verify source code never references lastLocation / getLastKnownLocation / System.currentTimeMillis for GPS timestamp
        val gpsFile = listOf(
            File("src/main/java/com/example/data/repository/GpsLocationService.kt"),
            File("app/src/main/java/com/example/data/repository/GpsLocationService.kt")
        ).firstOrNull { it.exists() }
        assertTrue("GpsLocationService.kt must exist", gpsFile != null)
        val gpsCode = stripComments(gpsFile!!.readText())
        assertFalse(gpsCode.contains("lastLocation"))
        assertFalse(gpsCode.contains("getLastKnownLocation"))
        assertFalse(gpsCode.contains("System.currentTimeMillis"))
        assertTrue(gpsCode.contains("getCurrentLocation"))
        assertTrue(gpsCode.contains("rawLocation.time"))
    }

    @Test
    fun localOnlyPhotoVerificationMethodRemovedFromRepository() {
        val methodNames = OutbrokerRepository::class.java.declaredMethods.map { it.name }
        assertFalse(
            "Local-only verifyAndSaveLivePropertyPhoto must be removed",
            methodNames.contains("verifyAndSaveLivePropertyPhoto")
        )
        assertTrue(
            "Server-authoritative requestVerificationChallenge must exist",
            methodNames.any { it.contains("requestVerificationChallenge") }
        )
        assertTrue(
            "Server-authoritative submitLivePhotoVerificationToServer must exist",
            methodNames.any { it.contains("submitLivePhotoVerificationToServer") }
        )
    }

    @Test
    fun serverErrorEnvelopeParsingHandles400_413_415Payloads() {
        val geofenceJson = """
            {
              "success": false,
              "message": "Captured location is 142.5m from registered property pin (limit 50m).",
              "data": {
                "passed": false,
                "status": "AUTO_REJECTED",
                "resultCode": "REJECTED_OUTSIDE_GEOFENCE",
                "distanceMeters": 142.5,
                "accuracyMeters": 9.2,
                "geofenceRadiusMeters": 50.0,
                "maxAccuracyMeters": 20.0,
                "message": "Captured location is 142.5m from registered property pin (limit 50m)."
              }
            }
        """.trimIndent()

        val parsed400 = com.example.data.remote.NetworkModule.parseVerificationUploadErrorEnvelope(geofenceJson)
        org.junit.Assert.assertNotNull(parsed400)
        org.junit.Assert.assertFalse(parsed400!!.success)
        org.junit.Assert.assertEquals("REJECTED_OUTSIDE_GEOFENCE", parsed400.data?.resultCode)
        org.junit.Assert.assertEquals(142.5, parsed400.data?.distanceMeters ?: 0.0, 0.01)
        org.junit.Assert.assertFalse(parsed400.data?.passed ?: true)

        val tooLargeJson = """
            {
              "success": false,
              "message": "Verification photo exceeds maximum allowed size of 5 MB.",
              "data": {
                "passed": false,
                "status": "AUTO_REJECTED",
                "resultCode": "REJECTED_PHOTO_TOO_LARGE",
                "message": "Verification photo exceeds maximum allowed size of 5 MB."
              }
            }
        """.trimIndent()
        val parsed413 = com.example.data.remote.NetworkModule.parseVerificationUploadErrorEnvelope(tooLargeJson)
        org.junit.Assert.assertEquals("REJECTED_PHOTO_TOO_LARGE", parsed413?.data?.resultCode)

        val unsupportedJson = """
            {
              "success": false,
              "message": "Unsupported image format. Only JPEG images are accepted.",
              "data": {
                "passed": false,
                "status": "AUTO_REJECTED",
                "resultCode": "REJECTED_INVALID_IMAGE",
                "message": "Unsupported image format. Only JPEG images are accepted."
              }
            }
        """.trimIndent()
        val parsed415 = com.example.data.remote.NetworkModule.parseVerificationUploadErrorEnvelope(unsupportedJson)
        org.junit.Assert.assertEquals("REJECTED_INVALID_IMAGE", parsed415?.data?.resultCode)
    }

    private fun stripComments(source: String): String {
        val withoutBlock = source.replace(Regex("/\\*[\\s\\S]*?\\*/"), "")
        return withoutBlock.replace(Regex("//.*"), "")
    }
}
