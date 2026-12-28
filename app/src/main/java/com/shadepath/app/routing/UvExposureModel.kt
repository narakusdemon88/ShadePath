package com.shadepath.app.routing

import com.shadepath.app.model.ShadeSource
import com.shadepath.app.model.SolarPosition
import com.shadepath.app.model.UvAssessment
import com.shadepath.app.model.UvLevel
import kotlin.math.roundToInt

/**
 * Estimates UV dose and thermal comfort along a walking route based on ambient clear-sky
 * UV index and how much distance is spent in direct sun vs building, tree, park, or covered shade.
 */
object UvExposureModel {

    /**
     * Transmission factor representing the fraction of ambient clear-sky UV that still
     * reaches a pedestrian (sky-view diffuse radiation + canopy permeability).
     */
    fun uvTransmissionFor(source: ShadeSource): Double = when (source) {
        ShadeSource.SUNLIT -> 1.00
        ShadeSource.PARK_SHADE -> 0.42
        ShadeSource.TREE_CANOPY -> 0.30
        ShadeSource.BUILDING_SHADOW -> 0.22
        ShadeSource.COVERED_WALKWAY -> 0.06
        ShadeSource.NIGHT -> 0.00
    }

    /** Computes the raw UV dose integral (UV index * minutes) for comparison across routes. */
    fun rawUvDose(
        ambientUv: Double,
        totalDistanceMeters: Double,
        walkingMinutes: Double,
        sourceBreakdown: Map<ShadeSource, Double>
    ): Double {
        if (ambientUv <= 0.0 || totalDistanceMeters <= 0.0 || walkingMinutes <= 0.0) return 0.0
        var weightedTransmission = 0.0
        for ((source, meters) in sourceBreakdown) {
            weightedTransmission += (meters / totalDistanceMeters) * uvTransmissionFor(source)
        }
        return ambientUv * weightedTransmission * walkingMinutes
    }

    fun assess(
        solar: SolarPosition,
        totalDistanceMeters: Double,
        walkingMinutes: Double,
        sourceBreakdown: Map<ShadeSource, Double>,
        shortestRouteDose: Double?
    ): UvAssessment {
        val ambientUv = solar.clearSkyUvIndex
        if (!solar.isDaylight || ambientUv < 0.2) {
            return UvAssessment(
                ambientUvIndex = 0.0,
                effectiveUvIndex = 0.0,
                equivalentDirectSunMinutes = 0.0,
                uvReductionPercentVsShortest = 0,
                level = UvLevel.NONE,
                heatComfortLabel = "Cool & dark",
                recommendation = "Sun is below the horizon—shortest route has zero solar UV exposure."
            )
        }

        val dose = rawUvDose(ambientUv, totalDistanceMeters, walkingMinutes, sourceBreakdown)
        val effectiveUv = if (walkingMinutes > 0.0) (dose / walkingMinutes) else ambientUv
        // Equivalent minutes of direct UV-8 midday sun
        val eqDirectSunMin = dose / 8.0

        val reductionPct = if (shortestRouteDose != null && shortestRouteDose > 1e-4) {
            (((shortestRouteDose - dose) / shortestRouteDose) * 100.0).roundToInt().coerceIn(0, 99)
        } else {
            0
        }

        val level = when {
            effectiveUv < 2.5 -> UvLevel.LOW
            effectiveUv < 5.0 -> UvLevel.MODERATE
            effectiveUv < 7.5 -> UvLevel.HIGH
            effectiveUv < 10.0 -> UvLevel.VERY_HIGH
            else -> UvLevel.EXTREME
        }

        val shadedRatio = 1.0 - ((sourceBreakdown[ShadeSource.SUNLIT] ?: 0.0) / totalDistanceMeters.coerceAtLeast(1.0))
        val heatComfort = when {
            ambientUv < 3.0 -> "Comfortable"
            shadedRatio >= 0.72 -> "Noticeably cooler"
            shadedRatio >= 0.45 -> "Mild heat relief"
            ambientUv >= 7.0 -> "Strong radiant heat"
            else -> "Warm in direct sun"
        }

        val advice = when (level) {
            UvLevel.NONE -> "No UV protection needed right now."
            UvLevel.LOW -> "Minimal UV risk. Sunglasses are helpful in bright glare."
            UvLevel.MODERATE -> if (reductionPct >= 20) {
                "Great pick—cuts UV dose by $reductionPct%. Hat or SPF 30+ recommended."
            } else {
                "Moderate UV. Consider SPF 30+ sunscreen and a light brimmed hat."
            }
            UvLevel.HIGH -> if (reductionPct >= 20) {
                "Saves $reductionPct% UV dose vs Shortest. Wear SPF 30+, sunglasses, and carry water."
            } else {
                "High sun exposure on this path. Try the Balanced or Shadiest option if time allows."
            }
            UvLevel.VERY_HIGH, UvLevel.EXTREME -> if (reductionPct >= 20) {
                "Critical relief: cuts UV by $reductionPct%. Stay hydrated and apply SPF 50+."
            } else {
                "Intense UV! Switch to the Shadiest route, wear SPF 50+, and limit exposed skin."
            }
        }

        return UvAssessment(
            ambientUvIndex = roundOneDecimal(ambientUv),
            effectiveUvIndex = roundOneDecimal(effectiveUv),
            equivalentDirectSunMinutes = roundOneDecimal(eqDirectSunMin),
            uvReductionPercentVsShortest = reductionPct,
            level = level,
            heatComfortLabel = heatComfort,
            recommendation = advice
        )
    }

    private fun roundOneDecimal(value: Double): Double = (value * 10.0).roundToInt() / 10.0
}
