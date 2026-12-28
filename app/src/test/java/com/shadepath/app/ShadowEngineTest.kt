package com.shadepath.app

import com.shadepath.app.model.BuildingFootprint
import com.shadepath.app.model.LocalPoint
import com.shadepath.app.solar.ShadowEngine
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ShadowEngineTest {

    @Test
    fun eastSunCastsShadowToTheWest() {
        val (dirX, dirY) = ShadowEngine.shadowDirectionVector(90.0)
        assertTrue("Shadow X should point West (<0), got $dirX", dirX < -0.95)
        assertTrue("Shadow Y should be near 0, got $dirY", kotlin.math.abs(dirY) < 0.05)

        val tower = BuildingFootprint(
            id = "tower",
            polygon = listOf(
                LocalPoint(100.0, 100.0),
                LocalPoint(120.0, 100.0),
                LocalPoint(120.0, 120.0),
                LocalPoint(100.0, 120.0)
            ),
            heightMeters = 30.0
        )
        val shadow = ShadowEngine.projectBuildingShadow(tower, dirX, dirY, 1.0)
        assertNotNull(shadow)
        // Point 20m west of tower should be in shadow
        assertTrue(ShadowEngine.pointInPolygon(LocalPoint(80.0, 110.0), shadow!!.polygon))
        // Point 10m east of tower should remain sunlit
        assertFalse(ShadowEngine.pointInPolygon(LocalPoint(130.0, 110.0), shadow.polygon))
    }

    @Test
    fun southSunCastsShadowToTheNorth() {
        val (dirX, dirY) = ShadowEngine.shadowDirectionVector(180.0)
        assertTrue("Shadow X should be near 0, got $dirX", kotlin.math.abs(dirX) < 0.05)
        assertTrue("Shadow Y should point North (>0), got $dirY", dirY > 0.95)
    }
}
