package com.shadepath.app

import com.shadepath.app.data.SampleCityData
import com.shadepath.app.model.RouteType
import com.shadepath.app.model.ShadeSource
import com.shadepath.app.routing.ShadeRouter
import com.shadepath.app.routing.UvExposureModel
import com.shadepath.app.solar.ShadowEngine
import com.shadepath.app.solar.SolarPositionCalculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class ShadeRouterTest {

    @Test
    fun shadiestRouteOffersMoreShadeThanShortestInMiddaySun() {
        val city = SampleCityData.create()
        val solar = SolarPositionCalculator.calculate(
            latitudeDeg = city.origin.lat,
            longitudeDeg = city.origin.lon,
            date = LocalDate.of(2026, 7, 15),
            minutesOfDay = 13 * 60 + 30,
            timezoneOffsetHours = city.timezoneOffsetHours
        )
        val scene = ShadowEngine.buildShadowScene(city, solar)
        val routes = ShadeRouter.computeComparisonRoutes(
            city = city,
            scene = scene,
            originNodeId = city.defaultOriginId,
            destinationNodeId = city.defaultDestinationId
        )

        assertEquals(3, routes.size)
        val shortest = routes.first { it.type == RouteType.SHORTEST }
        val balanced = routes.first { it.type == RouteType.BALANCED }
        val shadiest = routes.first { it.type == RouteType.SHADIEST }

        assertTrue("Shadiest distance should be >= Shortest", shadiest.totalDistanceMeters >= shortest.totalDistanceMeters - 1e-3)
        assertTrue(
            "Shadiest (${shadiest.shadePercent}%) should have >= shade than Balanced (${balanced.shadePercent}%)",
            shadiest.shadePercent >= balanced.shadePercent
        )
        assertTrue(
            "Balanced (${balanced.shadePercent}%) should have >= shade than Shortest (${shortest.shadePercent}%)",
            balanced.shadePercent >= shortest.shadePercent
        )

        // Cross-town trip across sunlit Koshu Kaido vs detouring through Okunitama Shrine forest
        val crossRoutes = ShadeRouter.computeComparisonRoutes(
            city = city,
            scene = scene,
            originNodeId = "f_city_hall",
            destinationNodeId = "f_east_gate"
        )
        val crossShort = crossRoutes.first { it.type == RouteType.SHORTEST }
        val crossShade = crossRoutes.first { it.type == RouteType.SHADIEST }
        assertTrue(
            "Cross-town Shadiest (${crossShade.shadePercent}%) should strictly exceed Shortest (${crossShort.shadePercent}%)",
            crossShade.shadePercent > crossShort.shadePercent
        )
        assertTrue(
            "Shadiest should lower UV dose vs Shortest (got ${crossShade.uvAssessment.uvReductionPercentVsShortest}%)",
            crossShade.uvAssessment.uvReductionPercentVsShortest > 0
        )
    }

    @Test
    fun uvExposureModelRewardsShadeCoverage() {
        val solar = SolarPositionCalculator.calculate(
            latitudeDeg = 35.66,
            longitudeDeg = 139.70,
            date = LocalDate.of(2026, 7, 15),
            minutesOfDay = 12 * 60 + 30,
            timezoneOffsetHours = 9.0
        )
        val sunnyDose = UvExposureModel.rawUvDose(
            ambientUv = solar.clearSkyUvIndex,
            totalDistanceMeters = 500.0,
            walkingMinutes = 6.2,
            sourceBreakdown = mapOf(ShadeSource.SUNLIT to 500.0)
        )
        val shaded = UvExposureModel.assess(
            solar = solar,
            totalDistanceMeters = 600.0,
            walkingMinutes = 7.4,
            sourceBreakdown = mapOf(
                ShadeSource.BUILDING_SHADOW to 300.0,
                ShadeSource.COVERED_WALKWAY to 200.0,
                ShadeSource.SUNLIT to 100.0
            ),
            shortestRouteDose = sunnyDose
        )
        assertTrue("Shaded route should cut UV significantly, got ${shaded.uvReductionPercentVsShortest}%", shaded.uvReductionPercentVsShortest >= 50)
        assertTrue("Effective UV should be well below ambient", shaded.effectiveUvIndex < shaded.ambientUvIndex * 0.5)
    }
}
