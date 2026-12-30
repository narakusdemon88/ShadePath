package com.shadepath.app

import com.shadepath.app.data.SampleCityData
import com.shadepath.app.data.TokyoRegion
import com.shadepath.app.location.DeviceLocationTracker
import com.shadepath.app.model.LatLng
import com.shadepath.app.model.UserLocationFix
import com.shadepath.app.routing.ShadeRouter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LocationHelpersTest {

    @Test
    fun haversineDistanceMatchesKnownFuchuStationDistances() {
        val fuchuStation = LatLng(35.672175, 139.480426)
        val okunitama = LatLng(35.667464, 139.478942)
        val hommachi = LatLng(35.666111, 139.477222)

        assertEquals(0.0, fuchuStation.distanceMetersTo(fuchuStation), 0.01)

        val dShrine = fuchuStation.distanceMetersTo(okunitama)
        assertTrue("Fuchu Sta -> Okunitama should be ~540 m, got $dShrine", dShrine in 480.0..600.0)

        val dHommachi = fuchuStation.distanceMetersTo(hommachi)
        assertTrue("Fuchu Sta -> Fuchuhommachi should be ~730 m, got $dHommachi", dHommachi in 670.0..800.0)
    }

    @Test
    fun isBetterFixPrefersFreshAccurateFixesAndRejectsStaleOrMuchCoarserOnes() {
        val baseTime = 1_700_000_000_000L
        val goodGps = UserLocationFix(
            coord = LatLng(35.6722, 139.4804),
            accuracyMeters = 8f,
            timestampMs = baseTime
        )

        // First fix always wins
        assertTrue(DeviceLocationTracker.isBetterFix(null, goodGps))

        // Older fix rejected
        val older = goodGps.copy(timestampMs = baseTime - 30_000L, accuracyMeters = 5f)
        assertFalse(DeviceLocationTracker.isBetterFix(goodGps, older))

        // Slightly newer but dramatically coarser network fix rejected
        val coarseNetwork = goodGps.copy(timestampMs = baseTime + 5_000L, accuracyMeters = 120f)
        assertFalse(DeviceLocationTracker.isBetterFix(goodGps, coarseNetwork))

        // Better accuracy at same time accepted
        val tighter = goodGps.copy(timestampMs = baseTime, accuracyMeters = 4f)
        assertTrue(DeviceLocationTracker.isBetterFix(goodGps, tighter))

        // Much newer fix accepted even if slightly less accurate
        val muchNewer = goodGps.copy(timestampMs = baseTime + 40_000L, accuracyMeters = 50f)
        assertTrue(DeviceLocationTracker.isBetterFix(goodGps, muchNewer))
    }

    @Test
    fun shouldReloadAreaTriggersWhenFarFromLoadedCenter() {
        val center = TokyoRegion.DEFAULT_PRESET.center // Fuchu Station
        val radius = 520.0

        // Standing 100 m away inside Fuchu Station area -> no reload needed
        val nearby = LatLng(35.6713, 139.4804)
        assertFalse(DeviceLocationTracker.shouldReloadAreaForLocation(nearby, center, radius))

        // Standing at Okunitama Shrine (~540 m away) -> reload centered around user
        val okunitama = LatLng(35.667464, 139.478942)
        assertTrue(DeviceLocationTracker.shouldReloadAreaForLocation(okunitama, center, radius))
    }

    @Test
    fun snapsLiveFuchuGpsFixToNearestWalkableNode() {
        val city = SampleCityData.create()
        val nearStation = city.projection.toLocal(LatLng(35.6721, 139.4805))
        val snapped = ShadeRouter.findNearestNodeId(city, nearStation)
        assertNotNull(snapped)
        assertEquals("f_station", snapped)
    }
}
