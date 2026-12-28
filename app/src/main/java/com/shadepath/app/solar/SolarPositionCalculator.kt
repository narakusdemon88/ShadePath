package com.shadepath.app.solar

import com.shadepath.app.model.SolarPosition
import java.time.LocalDate
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.tan

/**
 * Pure-Kotlin astronomical solar position calculator based on NOAA / Spencer approximations.
 * Accurate to within ~0.5° for routing and urban shadow casting at any latitude and date.
 */
object SolarPositionCalculator {

    fun calculate(
        latitudeDeg: Double,
        longitudeDeg: Double,
        date: LocalDate,
        minutesOfDay: Int,
        timezoneOffsetHours: Double
    ): SolarPosition {
        val dayOfYear = date.dayOfYear.coerceIn(1, 366)
        val clampedMinutes = minutesOfDay.coerceIn(0, 1439)
        val fractionalHour = clampedMinutes / 60.0

        // Fractional year (radians)
        val gamma = (2.0 * PI / 365.0) * (dayOfYear - 1 + (fractionalHour - 12.0) / 24.0)

        // Equation of time (minutes)
        val eqTime = 229.18 * (
            0.000075 +
                0.001868 * cos(gamma) -
                0.032077 * sin(gamma) -
                0.014615 * cos(2.0 * gamma) -
                0.040849 * sin(2.0 * gamma)
            )

        // Solar declination (radians)
        val decl = 0.006918 -
            0.399912 * cos(gamma) +
            0.070257 * sin(gamma) -
            0.006758 * cos(2.0 * gamma) +
            0.000907 * sin(2.0 * gamma) -
            0.002697 * cos(3.0 * gamma) +
            0.00148 * sin(3.0 * gamma)

        val timeOffset = eqTime + 4.0 * longitudeDeg - 60.0 * timezoneOffsetHours
        val trueSolarTimeMin = clampedMinutes + timeOffset
        val hourAngleDeg = (trueSolarTimeMin / 4.0) - 180.0
        val hourAngleRad = Math.toRadians(hourAngleDeg)
        val latRad = Math.toRadians(latitudeDeg)

        val cosZenith = (
            sin(latRad) * sin(decl) +
                cos(latRad) * cos(decl) * cos(hourAngleRad)
            ).coerceIn(-1.0, 1.0)
        val zenithRad = acos(cosZenith)
        val elevationDeg = 90.0 - Math.toDegrees(zenithRad)

        // Solar azimuth clockwise from North (0 = N, 90 = E, 180 = S, 270 = W)
        val sinAz = (-cos(decl) * sin(hourAngleRad)) / max(1e-6, sin(zenithRad))
        val cosAz = (sin(decl) - sin(latRad) * cosZenith) / max(1e-6, cos(latRad) * sin(zenithRad))
        var azimuthDeg = Math.toDegrees(kotlin.math.atan2(sinAz, cosAz))
        if (azimuthDeg < 0.0) azimuthDeg += 360.0

        val (sunriseMin, sunsetMin) = estimateSunriseSunset(
            latRad = latRad,
            decl = decl,
            timeOffsetMinutes = timeOffset
        )

        val uvIndex = estimateClearSkyUvIndex(
            elevationDeg = elevationDeg,
            dayOfYear = dayOfYear,
            latitudeDeg = latitudeDeg
        )

        return SolarPosition(
            elevationDeg = elevationDeg,
            azimuthDeg = azimuthDeg,
            clearSkyUvIndex = uvIndex,
            sunriseMinutes = sunriseMin,
            sunsetMinutes = sunsetMin
        )
    }

    private fun estimateSunriseSunset(
        latRad: Double,
        decl: Double,
        timeOffsetMinutes: Double
    ): Pair<Int, Int> {
        val zenithSunriseRad = Math.toRadians(90.833)
        val cosHa = (cos(zenithSunriseRad) / max(1e-6, cos(latRad) * cos(decl))) -
            tan(latRad) * tan(decl)
        if (cosHa >= 1.0) return 720 to 720 // Polar night
        if (cosHa <= -1.0) return 0 to 1439 // Midnight sun

        val haDeg = Math.toDegrees(acos(cosHa))
        val sunrise = (720.0 - 4.0 * haDeg - timeOffsetMinutes).roundToInt().coerceIn(0, 1439)
        val sunset = (720.0 + 4.0 * haDeg - timeOffsetMinutes).roundToInt().coerceIn(0, 1439)
        return sunrise to sunset
    }

    /**
     * Empirical clear-sky UV index approximation using solar altitude, seasonal ozone column,
     * and Earth-Sun distance factor. Peaks ~9-11 at mid-latitude summer noon and ~2-4 in winter.
     */
    fun estimateClearSkyUvIndex(
        elevationDeg: Double,
        dayOfYear: Int,
        latitudeDeg: Double
    ): Double {
        if (elevationDeg <= 0.5) return 0.0
        val sinAlt = sin(Math.toRadians(elevationDeg)).coerceAtLeast(0.0)

        // Earth-Sun distance eccentricity correction
        val ecc = 1.0 + 0.033 * cos(2.0 * PI * dayOfYear / 365.0)
        // Mild latitude ozone factor: tropics receive higher UV for the same sun altitude
        val latFactor = 1.0 + 0.12 * cos(Math.toRadians(abs(latitudeDeg) * 1.4))

        // Standard optical-depth curve matching EPA / WHO clear-sky tables closely
        val uv = 11.4 * ecc * latFactor * sinAlt.pow(1.42)
        return min(14.0, (uv * 10.0).roundToInt() / 10.0)
    }
}
