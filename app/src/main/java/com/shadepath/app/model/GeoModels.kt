package com.shadepath.app.model

import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/** Geographic coordinate in decimal degrees (WGS84). */
data class LatLng(
    val lat: Double,
    val lon: Double
) {
    /** Great-circle distance in meters using the Haversine formula. */
    fun distanceMetersTo(other: LatLng): Double {
        val earthRadiusM = 6_371_000.0
        val dLat = Math.toRadians(other.lat - lat)
        val dLon = Math.toRadians(other.lon - lon)
        val lat1 = Math.toRadians(lat)
        val lat2 = Math.toRadians(other.lat)
        val a = sin(dLat / 2.0).pow(2) + cos(lat1) * cos(lat2) * sin(dLon / 2.0).pow(2)
        return 2.0 * earthRadiusM * asin(sqrt(a.coerceIn(0.0, 1.0)))
    }
}

/** A live GPS or network location fix from the device. */
data class UserLocationFix(
    val coord: LatLng,
    val accuracyMeters: Float = 0f,
    val bearingDeg: Float? = null,
    val timestampMs: Long = 0L
)

/**
 * Local tangent-plane coordinate in meters relative to a [CityDataset.origin].
 * +x points East, +y points North.
 */
data class LocalPoint(
    val x: Double,
    val y: Double
) {
    fun distanceTo(other: LocalPoint): Double = hypot(other.x - x, other.y - y)
}

/** Converts between [LatLng] and local ENU meters around [origin]. */
class LocalProjection(val origin: LatLng) {
    private val metersPerDegLat = 111_320.0
    private val metersPerDegLon = 111_320.0 * cos(Math.toRadians(origin.lat))

    fun toLocal(coord: LatLng): LocalPoint = LocalPoint(
        x = (coord.lon - origin.lon) * metersPerDegLon,
        y = (coord.lat - origin.lat) * metersPerDegLat
    )

    fun toLatLng(point: LocalPoint): LatLng = LatLng(
        lat = origin.lat + point.y / metersPerDegLat,
        lon = origin.lon + point.x / metersPerDegLon
    )
}

data class BoundingBox(
    val minX: Double,
    val minY: Double,
    val maxX: Double,
    val maxY: Double
) {
    fun contains(p: LocalPoint): Boolean =
        p.x in minX..maxX && p.y in minY..maxY

    companion object {
        fun of(points: List<LocalPoint>): BoundingBox {
            var minX = Double.POSITIVE_INFINITY
            var minY = Double.POSITIVE_INFINITY
            var maxX = Double.NEGATIVE_INFINITY
            var maxY = Double.NEGATIVE_INFINITY
            for (p in points) {
                if (p.x < minX) minX = p.x
                if (p.y < minY) minY = p.y
                if (p.x > maxX) maxX = p.x
                if (p.y > maxY) maxY = p.y
            }
            return BoundingBox(minX, minY, maxX, maxY)
        }
    }
}

enum class ShadeSource {
    SUNLIT,
    BUILDING_SHADOW,
    TREE_CANOPY,
    PARK_SHADE,
    COVERED_WALKWAY,
    NIGHT
}

data class BuildingFootprint(
    val id: String,
    val name: String? = null,
    val polygon: List<LocalPoint>,
    val heightMeters: Double
) {
    val bounds: BoundingBox by lazy { BoundingBox.of(polygon) }
}

data class TreeCanopy(
    val id: String,
    val center: LocalPoint,
    val canopyRadiusMeters: Double,
    val heightMeters: Double = 9.0
)

data class ParkArea(
    val id: String,
    val name: String? = null,
    val polygon: List<LocalPoint>,
    /** Average baseline canopy coverage inside the park (0..1). */
    val shadeFactor: Double = 0.50
) {
    val bounds: BoundingBox by lazy { BoundingBox.of(polygon) }
}

data class WaterArea(
    val id: String,
    val polygon: List<LocalPoint>
)

data class GraphNode(
    val id: String,
    val point: LocalPoint
)

enum class WayKind {
    MAIN_AVENUE,
    STREET,
    FOOTPATH,
    PARK_PATH,
    COVERED_ARCADE
}

data class GraphEdge(
    val id: String,
    val fromId: String,
    val toId: String,
    val lengthMeters: Double,
    val streetName: String? = null,
    val kind: WayKind = WayKind.STREET,
    /** Explicit overhead coverage factor (e.g., arcade/tunnel = 1.0). */
    val staticShade: Double = 0.0
)

data class WalkGraph(
    val nodes: Map<String, GraphNode>,
    val edges: List<GraphEdge>
) {
    val adjacency: Map<String, List<Pair<String, GraphEdge>>> by lazy {
        val map = mutableMapOf<String, MutableList<Pair<String, GraphEdge>>>()
        for (edge in edges) {
            map.getOrPut(edge.fromId) { mutableListOf() }.add(edge.toId to edge)
            map.getOrPut(edge.toId) { mutableListOf() }.add(edge.fromId to edge)
        }
        map
    }
}

data class Landmark(
    val id: String,
    val name: String,
    val subtitle: String,
    val nodeId: String,
    val point: LocalPoint,
    val category: String = "Place"
)

data class CityDataset(
    val id: String,
    val name: String,
    val origin: LatLng,
    val timezoneOffsetHours: Double,
    val widthMeters: Double,
    val heightMeters: Double,
    val buildings: List<BuildingFootprint>,
    val trees: List<TreeCanopy>,
    val parks: List<ParkArea>,
    val waterAreas: List<WaterArea>,
    val graph: WalkGraph,
    val landmarks: List<Landmark>,
    val defaultOriginId: String,
    val defaultDestinationId: String,
    val dataSource: DataSourceKind = DataSourceKind.OFFLINE_PREVIEW
) {
    val projection: LocalProjection = LocalProjection(origin)
}

enum class DataSourceKind(val badgeLabel: String) {
    LIVE_OSM("Live OSM"),
    CACHED_OSM("Cached OSM"),
    OFFLINE_PREVIEW("Offline Preview")
}

/** Astronomical sun angles and estimated clear-sky UV index. */
data class SolarPosition(
    /** Angle above horizon in degrees (-90..+90). Negative means sun is below horizon. */
    val elevationDeg: Double,
    /** Compass bearing clockwise from North in degrees (0=N, 90=E, 180=S, 270=W). */
    val azimuthDeg: Double,
    /** Estimated clear-sky UV index (0..14+). */
    val clearSkyUvIndex: Double,
    /** Approximate local sunrise time in minutes from midnight. */
    val sunriseMinutes: Int,
    /** Approximate local sunset time in minutes from midnight. */
    val sunsetMinutes: Int
) {
    val isDaylight: Boolean get() = elevationDeg > 0.5
}

/** Projected ground shadow polygon cast by a building or tree canopy. */
data class ShadowPolygon(
    val sourceId: String,
    val polygon: List<LocalPoint>,
    val bounds: BoundingBox,
    val isTree: Boolean = false
)

/** Precomputed shadow geometry for a single solar timestamp. */
data class ShadowScene(
    val solar: SolarPosition,
    val buildingShadows: List<ShadowPolygon>,
    val treeShadows: List<ShadowPolygon>
)

data class RouteSegment(
    val start: LocalPoint,
    val end: LocalPoint,
    val lengthMeters: Double,
    val isShaded: Boolean,
    val source: ShadeSource,
    val streetName: String? = null
)

enum class RouteType(
    val label: String,
    val shortDescription: String,
    val sunPenalty: Double
) {
    SHORTEST("Shortest", "Fastest direct path", 0.0),
    BALANCED("Balanced", "Good shade, small detour", 1.75),
    SHADIEST("Shadiest", "Maximum sun protection", 6.5)
}

enum class UvLevel(val label: String) {
    NONE("Night / None"),
    LOW("Low"),
    MODERATE("Moderate"),
    HIGH("High"),
    VERY_HIGH("Very High"),
    EXTREME("Extreme")
}

data class UvAssessment(
    /** Ambient clear-sky UV index for the chosen time/date/location. */
    val ambientUvIndex: Double,
    /** Average effective UV index experienced along the route after shade attenuation. */
    val effectiveUvIndex: Double,
    /** Equivalent minutes of unobstructed midday-strength sun exposure. */
    val equivalentDirectSunMinutes: Double,
    /** Relative UV dose reduction versus walking the Shortest route (0..100). */
    val uvReductionPercentVsShortest: Int,
    /** Qualitative heat/UV risk category. */
    val level: UvLevel,
    /** Qualitative thermal comfort summary. */
    val heatComfortLabel: String,
    /** Concise guidance tailored to the route's UV profile. */
    val recommendation: String
)

data class ComputedRoute(
    val type: RouteType,
    val segments: List<RouteSegment>,
    val nodeIds: List<String>,
    val totalDistanceMeters: Double,
    val shadedDistanceMeters: Double,
    val sunlitDistanceMeters: Double,
    val walkingMinutes: Double,
    val extraMinutesVsShortest: Double,
    val shadePercent: Int,
    val uvAssessment: UvAssessment,
    val sourceBreakdown: Map<ShadeSource, Double>
)

enum class MapMode {
    DEMO_CITY,
    LIVE_OSM
}

enum class MapTapTarget {
    NONE,
    ORIGIN,
    DESTINATION
}
