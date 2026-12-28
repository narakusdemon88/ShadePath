package com.shadepath.app

import com.shadepath.app.data.OverpassRepository
import com.shadepath.app.data.TokyoRegion
import com.shadepath.app.model.DataSourceKind
import com.shadepath.app.model.LatLng
import com.shadepath.app.model.RouteType
import com.shadepath.app.model.WayKind
import com.shadepath.app.routing.ShadeRouter
import com.shadepath.app.solar.ShadowEngine
import com.shadepath.app.solar.SolarPositionCalculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class TokyoOverpassParserTest {

    @Test
    fun tokyoRegionBoundsIncludeFuchuAndSuburbsAndExcludeOutsideCities() {
        assertTrue(TokyoRegion.isInsideTokyoRegion(LatLng(35.672175, 139.480426))) // Fuchu
        assertTrue(TokyoRegion.isInsideTokyoRegion(LatLng(35.697889, 139.413944))) // Tachikawa
        assertTrue(TokyoRegion.isInsideTokyoRegion(LatLng(35.651861, 139.544389))) // Chofu
        assertTrue(TokyoRegion.isInsideTokyoRegion(LatLng(35.690830, 139.700280))) // Shinjuku
        assertTrue(TokyoRegion.isInsideTokyoRegion(LatLng(35.681110, 139.766670))) // Tokyo Sta

        assertFalse(TokyoRegion.isInsideTokyoRegion(LatLng(34.6937, 135.5023))) // Osaka
        assertFalse(TokyoRegion.isInsideTokyoRegion(LatLng(40.7128, -74.0060))) // New York
    }

    @Test
    fun parsesFuchuOverpassJsonIntoRoutableShadeDataset() {
        val sampleJson = """
            {
              "elements": [
                {"type":"node","id":1,"lat":35.6722,"lon":139.4804,"tags":{"railway":"station","name":"府中","name:en":"Fuchu Station"}},
                {"type":"node","id":2,"lat":35.6710,"lon":139.4804},
                {"type":"node","id":3,"lat":35.6685,"lon":139.4795},
                {"type":"node","id":4,"lat":35.6675,"lon":139.4790,"tags":{"amenity":"place_of_worship","name":"大國魂神社","name:en":"Okunitama Shrine"}},
                {"type":"node","id":5,"lat":35.6710,"lon":139.4818},
                {"type":"node","id":6,"lat":35.6685,"lon":139.4818},
                {"type":"node","id":7,"lat":35.6700,"lon":139.4805,"tags":{"natural":"tree","diameter_crown":"10","height":"14"}},
                {"type":"node","id":10,"lat":35.6715,"lon":139.4807},
                {"type":"node","id":11,"lat":35.6715,"lon":139.4815},
                {"type":"node","id":12,"lat":35.6705,"lon":139.4815},
                {"type":"node","id":13,"lat":35.6705,"lon":139.4807},
                {"type":"node","id":20,"lat":35.6688,"lon":139.4785},
                {"type":"node","id":21,"lat":35.6688,"lon":139.4802},
                {"type":"node","id":22,"lat":35.6668,"lon":139.4802},
                {"type":"node","id":23,"lat":35.6668,"lon":139.4785},

                {"type":"way","id":100,"nodes":[1,2,3,4],"tags":{"highway":"footway","name":"Keyaki Namiki-dori"}},
                {"type":"way","id":101,"nodes":[1,5],"tags":{"highway":"pedestrian","covered":"yes","name":"Station Deck"}},
                {"type":"way","id":102,"nodes":[5,6,4],"tags":{"highway":"residential","name":"East Side Street"}},
                {"type":"way","id":200,"nodes":[10,11,12,13,10],"tags":{"building":"commercial","building:levels":"10","name":"Mitten Fuchu"}},
                {"type":"way","id":300,"nodes":[20,21,22,23,20],"tags":{"amenity":"place_of_worship","name":"大國魂神社","name:en":"Okunitama Shrine"}}
              ]
            }
        """.trimIndent()

        val city = OverpassRepository.parseOverpassJson(
            jsonText = sampleJson,
            center = TokyoRegion.DEFAULT_PRESET.center,
            radiusMeters = 520.0,
            areaLabel = "Fuchu Station",
            dataSource = DataSourceKind.LIVE_OSM
        )

        assertEquals(DataSourceKind.LIVE_OSM, city.dataSource)
        assertEquals(1, city.buildings.size)
        assertEquals(33.0, city.buildings.first().heightMeters, 0.1) // 10 levels * 3.3m
        assertEquals(1, city.trees.size)
        assertEquals(1, city.parks.size)
        assertTrue(city.parks.first().shadeFactor >= 0.6)
        assertTrue(city.graph.edges.any { it.kind == WayKind.COVERED_ARCADE && it.staticShade >= 0.9 })
        assertTrue(city.landmarks.any { it.name.contains("Fuchu Station") })
        assertTrue(city.landmarks.any { it.name.contains("Okunitama Shrine") })

        val solar = SolarPositionCalculator.calculate(
            latitudeDeg = city.origin.lat,
            longitudeDeg = city.origin.lon,
            date = LocalDate.of(2026, 7, 15),
            minutesOfDay = 13 * 60 + 30,
            timezoneOffsetHours = TokyoRegion.TIMEZONE_OFFSET_HOURS
        )
        val scene = ShadowEngine.buildShadowScene(city, solar)
        val routes = ShadeRouter.computeComparisonRoutes(
            city = city,
            scene = scene,
            originNodeId = city.defaultOriginId,
            destinationNodeId = city.defaultDestinationId
        )
        assertEquals(3, routes.size)
        val shadiest = routes.first { it.type == RouteType.SHADIEST }
        val shortest = routes.first { it.type == RouteType.SHORTEST }
        assertTrue(shadiest.shadePercent >= shortest.shadePercent)
    }
}
