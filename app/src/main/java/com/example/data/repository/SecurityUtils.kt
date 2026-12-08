package com.example.data.repository

import com.example.data.model.DuplicateMatch
import com.example.data.model.PropertyEntity
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

object SecurityUtils {
    private const val PBKDF2_PREFIX = "pbkdf2_sha256"
    private const val PBKDF2_ITERATIONS = 10_000
    private const val KEY_LENGTH_BITS = 256
    private const val LEGACY_APP_SALT = "OUTBROKER_SALT_V1"
    private val secureRandom = SecureRandom()

    fun hashPassword(plainPassword: String): String {
        val salt = ByteArray(16).also { secureRandom.nextBytes(it) }
        val derived = pbkdf2(plainPassword.toCharArray(), salt, PBKDF2_ITERATIONS, KEY_LENGTH_BITS)
        val saltHex = salt.joinToString("") { "%02x".format(it) }
        val hashHex = derived.joinToString("") { "%02x".format(it) }
        return "$PBKDF2_PREFIX$$PBKDF2_ITERATIONS$$saltHex$$hashHex"
    }

    fun verifyPassword(plainPassword: String, storedHash: String): Boolean {
        if (storedHash.startsWith("$PBKDF2_PREFIX$")) {
            val parts = storedHash.split("$")
            if (parts.size != 4) return false
            val iterations = parts[1].toIntOrNull() ?: return false
            val salt = hexToBytes(parts[2]) ?: return false
            val expected = hexToBytes(parts[3]) ?: return false
            val actual = pbkdf2(plainPassword.toCharArray(), salt, iterations, expected.size * 8)
            return MessageDigest.isEqual(actual, expected)
        }
        // Backward compatibility for legacy hashes
        val digest = MessageDigest.getInstance("SHA-256")
        val legacy = digest.digest("$LEGACY_APP_SALT:$plainPassword".toByteArray(Charsets.UTF_8))
        val legacyHex = legacy.joinToString("") { "%02x".format(it) }
        return MessageDigest.isEqual(legacyHex.toByteArray(Charsets.UTF_8), storedHash.toByteArray(Charsets.UTF_8))
    }

    private fun pbkdf2(password: CharArray, salt: ByteArray, iterations: Int, keyLengthBits: Int): ByteArray {
        val spec = PBEKeySpec(password, salt, iterations, keyLengthBits)
        return try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    private fun hexToBytes(hex: String): ByteArray? {
        if (hex.length % 2 != 0) return null
        return runCatching {
            ByteArray(hex.length / 2) { i ->
                hex.substring(i * 2, i * 2 + 2).toInt(16).toByte()
            }
        }.getOrNull()
    }

    fun isValidEmail(email: String): Boolean {
        val trimmed = email.trim()
        return trimmed.contains("@") && trimmed.contains(".") && trimmed.length >= 5
    }

    fun isValidPhone(phone: String): Boolean {
        val digits = phone.filter { it.isDigit() }
        return digits.length in 10..15
    }

    /**
     * Customer password policy aligned with Spring Boot backend:
     * minimum 8 characters (max 100), containing at least one ASCII letter and one digit.
     */
    fun isValidCustomerPassword(password: String): Boolean {
        if (password.length !in 8..100) return false
        val hasLetter = password.any { it in 'a'..'z' || it in 'A'..'Z' }
        val hasDigit = password.any { it in '0'..'9' }
        return hasLetter && hasDigit
    }

    /**
     * Haversine great-circle distance in kilometers (local parity with PostGIS ST_Distance).
     */
    fun distanceKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val r = 6371.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2).pow(2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2).pow(2)
        val c = 2 * atan2(sqrt(a), sqrt(1 - a))
        return r * c
    }

    /**
     * Detects potential duplicate listings within [radiusMeters] with same purpose/BHK/locality or close price.
     */
    fun detectPotentialDuplicates(
        target: PropertyEntity,
        allProperties: List<PropertyEntity>,
        radiusMeters: Double = 250.0
    ): List<DuplicateMatch> {
        return allProperties
            .filter { it.id != target.id && it.purpose == target.purpose }
            .mapNotNull { candidate ->
                val distMeters = distanceKm(
                    target.latitude, target.longitude,
                    candidate.latitude, candidate.longitude
                ) * 1000.0
                val sameLocality = target.locality.equals(candidate.locality, ignoreCase = true)
                val sameBhk = target.bhk == candidate.bhk
                val priceDiffRatio = if (candidate.priceAmount > 0) {
                    abs(target.priceAmount - candidate.priceAmount).toDouble() / candidate.priceAmount.toDouble()
                } else 1.0

                when {
                    distMeters <= radiusMeters && sameBhk -> DuplicateMatch(
                        matchingPropertyId = candidate.id,
                        matchingTitle = candidate.title,
                        distanceMeters = distMeters,
                        reason = "Within ${distMeters.toInt()}m, identical ${candidate.bhk}BHK & ${candidate.purpose}"
                    )
                    sameLocality && sameBhk && priceDiffRatio <= 0.08 -> DuplicateMatch(
                        matchingPropertyId = candidate.id,
                        matchingTitle = candidate.title,
                        distanceMeters = distMeters,
                        reason = "Same locality (${candidate.locality}), same ${candidate.bhk}BHK & price within 8%"
                    )
                    else -> null
                }
            }
    }

    /**
     * Determines if an edit changes critical fields that require mandatory Admin re-approval.
     */
    fun requiresReapprovalOnEdit(old: PropertyEntity, updated: PropertyEntity): Boolean {
        return old.priceAmount != updated.priceAmount ||
            old.depositAmount != updated.depositAmount ||
            old.purpose != updated.purpose ||
            old.propertyType != updated.propertyType ||
            old.bhk != updated.bhk ||
            old.areaSqft != updated.areaSqft ||
            !old.city.equals(updated.city, ignoreCase = true) ||
            !old.locality.equals(updated.locality, ignoreCase = true) ||
            !old.address.equals(updated.address, ignoreCase = true) ||
            abs(old.latitude - updated.latitude) > 0.0002 ||
            abs(old.longitude - updated.longitude) > 0.0002
    }
}
