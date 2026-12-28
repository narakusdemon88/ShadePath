package com.shadepath.app.data

import com.shadepath.app.model.BuildingFootprint
import com.shadepath.app.model.CityDataset
import com.shadepath.app.model.DataSourceKind
import com.shadepath.app.model.GraphEdge
import com.shadepath.app.model.GraphNode
import com.shadepath.app.model.Landmark
import com.shadepath.app.model.LocalPoint
import com.shadepath.app.model.ParkArea
import com.shadepath.app.model.TreeCanopy
import com.shadepath.app.model.WalkGraph
import com.shadepath.app.model.WayKind

/**
 * Lightweight offline fallback for central Fuchu (府中駅 ↔ 大國魂神社 ↔ 府中本町駅)
 * centered at the real Fuchu Station coordinates (35.672175°N, 139.480426°E, JST).
 *
 * Used strictly as an instant startup/offline preview until real OpenStreetMap data
 * finishes downloading (and cached on disk) via [OverpassRepository].
 */
object SampleCityData {

    fun create(): CityDataset {
        val origin = TokyoRegion.DEFAULT_PRESET.center
        val proj = com.shadepath.app.model.LocalProjection(origin)

        val nodes = mutableMapOf<String, GraphNode>()
        fun addNode(id: String, x: Double, y: Double): GraphNode {
            val n = GraphNode(id, LocalPoint(x, y))
            nodes[id] = n
            return n
        }

        // Approximate real ENU meter layout around Fuchu Station (0,0) heading South toward
        // Keyaki Namiki-dori, Koshu Kaido, Okunitama Shrine (~-520m S), and Fuchuhommachi (~-670m S, -290m W)
        val nStation = addNode("f_station", 0.0, 0.0)          // Fuchu Station (Keio Line)
        val nKururu = addNode("f_kururu", 125.0, -55.0)        // Kururu / Mitten East side
        val nMiyanishi = addNode("f_miyanishi", -130.0, -35.0) // Miyanishi-cho / West exit
        val nKoshuKeyaki = addNode("f_koshu_k", -25.0, -200.0) // Keyaki Namiki × Koshu Kaido crossing
        val nKoshuEast = addNode("f_koshu_e", 145.0, -210.0)   // Koshu Kaido East
        val nKoshuWest = addNode("f_koshu_w", -185.0, -195.0)  // Koshu Kaido West (City Hall side)
        val nKeyakiMid = addNode("f_keyaki_mid", -48.0, -335.0)// Keyaki Namiki-dori zelkova avenue
        val nKeyakiEast = addNode("f_east_ln", 130.0, -355.0)  // East side street
        val nCityHall = addNode("f_city_hall", -225.0, -345.0) // Fuchu City Hall area
        val nShrineGate = addNode("f_torii", -95.0, -430.0)    // Okunitama Shrine Otorii approach
        val nShrineMain = addNode("f_shrine", -135.0, -525.0)  // Okunitama Shrine precinct
        val nShrineEast = addNode("f_east_gate", 95.0, -525.0) // East gate toward Keiba
        val nHonmachiNorth = addNode("f_hm_n", -265.0, -505.0) // Honmachi north road
        val nHonmachi = addNode("f_hommachi", -290.0, -672.0)  // Fuchuhommachi Station (JR)
        val nKyodoWalk = addNode("f_south", -105.0, -650.0)    // South side road

        val edges = mutableListOf<GraphEdge>()
        var eIdx = 0
        fun connect(a: GraphNode, b: GraphNode, name: String, kind: WayKind, staticShade: Double = 0.0) {
            edges.add(
                GraphEdge(
                    id = "fe_${eIdx++}",
                    fromId = a.id,
                    toId = b.id,
                    lengthMeters = a.point.distanceTo(b.point),
                    streetName = name,
                    kind = kind,
                    staticShade = staticShade
                )
            )
        }

        // Station & covered decks
        connect(nStation, nKururu, "Fuchu Station Sky Deck", WayKind.COVERED_ARCADE, 0.88)
        connect(nStation, nMiyanishi, "West Exit Walkway", WayKind.COVERED_ARCADE, 0.85)
        connect(nStation, nKoshuKeyaki, "Keyaki Namiki-dori", WayKind.MAIN_AVENUE)
        connect(nKururu, nKoshuEast, "East Station Street", WayKind.STREET)
        connect(nMiyanishi, nKoshuWest, "Miyanishi-dori", WayKind.STREET)

        // Koshu Kaido (Route 20) — wide, sunlit arterial
        connect(nKoshuWest, nKoshuKeyaki, "Koshu Kaido (Rt 20)", WayKind.MAIN_AVENUE)
        connect(nKoshuKeyaki, nKoshuEast, "Koshu Kaido (Rt 20)", WayKind.MAIN_AVENUE)

        // Keyaki Namiki-dori & flanking streets
        connect(nKoshuKeyaki, nKeyakiMid, "Keyaki Namiki-dori", WayKind.FOOTPATH)
        connect(nKeyakiMid, nShrineGate, "Keyaki Namiki-dori", WayKind.FOOTPATH)
        connect(nKoshuEast, nKeyakiEast, "Hachiman-cho Street", WayKind.STREET)
        connect(nKeyakiMid, nKeyakiEast, "Miyamachi Side Street", WayKind.STREET)
        connect(nKoshuWest, nCityHall, "City Hall Road", WayKind.STREET)
        connect(nCityHall, nKeyakiMid, "Miyanishi Lane", WayKind.STREET)

        // Okunitama Shrine forested precinct
        connect(nShrineGate, nShrineMain, "Okunitama Sando", WayKind.PARK_PATH)
        connect(nKeyakiEast, nShrineEast, "Shrine East Street", WayKind.STREET)
        connect(nShrineMain, nShrineEast, "Okunitama Precinct Path", WayKind.PARK_PATH)
        connect(nCityHall, nHonmachiNorth, "Kyukoshu Kaido", WayKind.STREET)
        connect(nShrineGate, nHonmachiNorth, "West Torii Path", WayKind.FOOTPATH)
        connect(nHonmachiNorth, nHonmachi, "Hommachi Street", WayKind.STREET)
        connect(nShrineMain, nHonmachi, "Shrine South Shortcut", WayKind.PARK_PATH)
        connect(nShrineMain, nKyodoWalk, "South Gate Path", WayKind.PARK_PATH)
        connect(nKyodoWalk, nHonmachi, "Fuchuhommachi Approach", WayKind.STREET)
        connect(nShrineEast, nKyodoWalk, "South Precinct Road", WayKind.STREET)

        fun rect(x1: Int, y1: Int, x2: Int, y2: Int): List<LocalPoint> = listOf(
            LocalPoint(x1.toDouble(), y1.toDouble()),
            LocalPoint(x2.toDouble(), y1.toDouble()),
            LocalPoint(x2.toDouble(), y2.toDouble()),
            LocalPoint(x1.toDouble(), y2.toDouble())
        )

        val buildings = listOf(
            BuildingFootprint("fb_sta", "Fuchu Station", rect(-55, -20, 55, 24), 22.0),
            BuildingFootprint("fb_mitten", "Mitten Fuchu", rect(22, -165, 118, -75), 42.0),
            BuildingFootprint("fb_kururu", "Kururu", rect(138, -165, 215, -70), 34.0),
            BuildingFootprint("fb_foris", "Foris", rect(-112, -165, -42, -75), 26.0),
            BuildingFootprint("fb_west1", "Miyanishi Block", rect(-215, -155, -148, -60), 22.0),
            BuildingFootprint("fb_miya_e", "Miyamachi Bldg", rect(8, -325, 112, -230), 28.0),
            BuildingFootprint("fb_miya_w", "Koshu West Towers", rect(-165, -315, -68, -225), 24.0),
            BuildingFootprint("fb_cityhall", "Fuchu City Hall", rect(-295, -335, -235, -225), 32.0),
            BuildingFootprint("fb_east_res", "Hachiman Blocks", rect(152, -330, 235, -230), 18.0),
            BuildingFootprint("fb_east_s", "Hachiman South", rect(148, -485, 230, -375), 20.0),
            BuildingFootprint("fb_hm_b", "Fuchuhommachi Sta", rect(-330, -695, -250, -650), 18.0),
            BuildingFootprint("fb_hm_w", "Hommachi Apartments", rect(-335, -610, -275, -525), 22.0)
        )

        val parks = listOf(
            ParkArea(
                id = "fp_okunitama",
                name = "Okunitama Shrine Grove",
                polygon = rect(-235, -615, 75, -395),
                shadeFactor = 0.68
            )
        )

        // Iconic Keyaki Namiki-dori zelkova tree avenue + Okunitama shrine forest canopy
        val trees = buildList {
            var tid = 0
            fun tree(x: Double, y: Double, r: Double, h: Double) {
                add(TreeCanopy("ft_${tid++}", LocalPoint(x, y), r, h))
            }
            // Keyaki Namiki double row of tall zelkova trees
            val namikiYs = listOf(-225.0, -260.0, -295.0, -330.0, -365.0, -400.0)
            for (y in namikiYs) {
                val xCenter = -25.0 + (y + 200.0) * 0.28
                tree(xCenter - 11.0, y, 11.5, 16.0)
                tree(xCenter + 11.0, y, 11.5, 16.0)
            }
            // Okunitama Shrine dense forest
            val gx = listOf(-210.0, -165.0, -115.0, -65.0, -15.0, 35.0)
            val gy = listOf(-435.0, -480.0, -525.0, -575.0)
            for (x in gx) {
                for (y in gy) {
                    tree(x, y, 16.0, 17.5)
                }
            }
        }

        // Convert landmark coordinates cleanly through projection so LatLng matches
        val landmarks = listOf(
            Landmark("fl_station", "Fuchu Station (府中駅)", "Keio Line", nStation.id, nStation.point, "Station"),
            Landmark("fl_shrine", "Okunitama Shrine (大國魂神社)", "Shrine forest", nShrineMain.id, nShrineMain.point, "Shrine"),
            Landmark("fl_hommachi", "Fuchuhommachi (府中本町駅)", "JR Nambu / Musashino", nHonmachi.id, nHonmachi.point, "Station"),
            Landmark("fl_keyaki", "Keyaki Namiki-dori", "Zelkova tree avenue", nKeyakiMid.id, nKeyakiMid.point, "Park"),
            Landmark("fl_cityhall", "Fuchu City Hall (府中市役所)", "Civic center", nCityHall.id, nCityHall.point, "Civic"),
            Landmark("fl_kururu", "Kururu / Mitten East", "Shopping district", nKururu.id, nKururu.point, "Place")
        )
        // Sanity check projection reference
        check(proj.origin.lat == origin.lat)

        return CityDataset(
            id = "fuchu_offline_preview",
            name = "Fuchu Station (Offline Preview)",
            origin = origin,
            timezoneOffsetHours = TokyoRegion.TIMEZONE_OFFSET_HOURS,
            widthMeters = 620.0,
            heightMeters = 780.0,
            buildings = buildings,
            trees = trees,
            parks = parks,
            waterAreas = emptyList(),
            graph = WalkGraph(nodes, edges),
            landmarks = landmarks,
            defaultOriginId = nStation.id,
            defaultDestinationId = nHonmachi.id,
            dataSource = DataSourceKind.OFFLINE_PREVIEW
        )
    }
}
