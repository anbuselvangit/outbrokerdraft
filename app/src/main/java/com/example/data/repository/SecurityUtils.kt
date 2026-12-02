package com.example.data.repository

import com.example.data.model.DuplicateMatch
import com.example.data.model.PropertyEntity
import java.security.MessageDigest
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

object SecurityUtils {
    private const val APP_SALT = "OUTBROKER_SALT_V1"

    fun hashPassword(plainPassword: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val bytes = digest.digest("$APP_SALT:$plainPassword".toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }

    fun verifyPassword(plainPassword: String, storedHash: String): Boolean {
        return hashPassword(plainPassword) == storedHash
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
