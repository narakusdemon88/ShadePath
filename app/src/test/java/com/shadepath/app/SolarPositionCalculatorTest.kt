package com.shadepath.app

import com.shadepath.app.solar.SolarPositionCalculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class SolarPositionCalculatorTest {

    @Test
    fun summerNoonIsHigherAndHasHigherUvThanWinterNoon() {
        val summer = SolarPositionCalculator.calculate(
            latitudeDeg = 35.66,
            longitudeDeg = 139.70,
            date = LocalDate.of(2026, 6, 21),
            minutesOfDay = 12 * 60,
            timezoneOffsetHours = 9.0
        )
        val winter = SolarPositionCalculator.calculate(
            latitudeDeg = 35.66,
            longitudeDeg = 139.70,
            date = LocalDate.of(2026, 12, 21),
            minutesOfDay = 12 * 60,
            timezoneOffsetHours = 9.0
        )

        assertTrue("Summer sun should be much higher than winter", summer.elevationDeg > winter.elevationDeg + 40.0)
        assertTrue("Summer UV should exceed winter UV", summer.clearSkyUvIndex > winter.clearSkyUvIndex + 4.0)
        assertTrue("Summer midday should be daylight", summer.isDaylight)
    }

    @Test
    fun morningSunIsEastAndAfternoonSunIsWest() {
        val morning = SolarPositionCalculator.calculate(
            latitudeDeg = 35.66,
            longitudeDeg = 139.70,
            date = LocalDate.of(2026, 7, 15),
            minutesOfDay = 8 * 60,
            timezoneOffsetHours = 9.0
        )
        val afternoon = SolarPositionCalculator.calculate(
            latitudeDeg = 35.66,
            longitudeDeg = 139.70,
            date = LocalDate.of(2026, 7, 15),
            minutesOfDay = 16 * 60,
            timezoneOffsetHours = 9.0
        )

        assertTrue("Morning azimuth should be East-ish (40..135), got ${morning.azimuthDeg}", morning.azimuthDeg in 40.0..135.0)
        assertTrue("Afternoon azimuth should be West-ish (225..310), got ${afternoon.azimuthDeg}", afternoon.azimuthDeg in 225.0..310.0)
    }

    @Test
    fun midnightIsNotDaylightAndHasZeroUv() {
        val night = SolarPositionCalculator.calculate(
            latitudeDeg = 35.66,
            longitudeDeg = 139.70,
            date = LocalDate.of(2026, 7, 15),
            minutesOfDay = 1 * 60,
            timezoneOffsetHours = 9.0
        )
        assertFalse(night.isDaylight)
        assertEquals(0.0, night.clearSkyUvIndex, 1e-6)
    }
}
