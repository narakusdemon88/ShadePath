package com.shadepath.app.solar

import com.shadepath.app.model.BoundingBox
import com.shadepath.app.model.BuildingFootprint
import com.shadepath.app.model.CityDataset
import com.shadepath.app.model.LocalPoint
import com.shadepath.app.model.ParkArea
import com.shadepath.app.model.ShadeSource
import com.shadepath.app.model.ShadowPolygon
import com.shadepath.app.model.ShadowScene
import com.shadepath.app.model.SolarPosition
import com.shadepath.app.model.TreeCanopy
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.tan

/**
 * Projects 2D ground shadow polygons from building footprints and tree canopies
 * using the current solar azimuth and elevation, and classifies whether any point
 * on the street network is shaded or sunlit.
 */
object ShadowEngine {

    /** Caps shadow length at very low sun angles so polygons stay legible and fast. */
    private const val MAX_SHADOW_RATIO = 4.5
    private const val TREE_CANOPY_SIDES = 10

    fun buildShadowScene(city: CityDataset, solar: SolarPosition): ShadowScene {
        if (!solar.isDaylight) {
            return ShadowScene(solar = solar, buildingShadows = emptyList(), treeShadows = emptyList())
        }

        val (dirX, dirY) = shadowDirectionVector(solar.azimuthDeg)
        val elevRad = Math.toRadians(max(solar.elevationDeg, 6.0))
        val lengthPerMeterHeight = min(1.0 / tan(elevRad), MAX_SHADOW_RATIO)

        val buildingShadows = city.buildings.mapNotNull { building ->
            projectBuildingShadow(building, dirX, dirY, lengthPerMeterHeight)
        }

        val treeShadows = city.trees.map { tree ->
            projectTreeShadow(tree, dirX, dirY, lengthPerMeterHeight)
        }

        return ShadowScene(
            solar = solar,
            buildingShadows = buildingShadows,
            treeShadows = treeShadows
        )
    }

    /**
     * Unit vector in ENU meters pointing *away* from the sun (shadow direction).
     * Solar azimuth is measured clockwise from North (+y):
     * - Sun in East (90°) casts shadows West (-x, 0)
     * - Sun in South (180°) casts shadows North (0, +y)
     * - Sun in West (270°) casts shadows East (+x, 0)
     */
    fun shadowDirectionVector(azimuthDeg: Double): Pair<Double, Double> {
        val azRad = Math.toRadians(azimuthDeg)
        val sunX = sin(azRad)
        val sunY = cos(azRad)
        return -sunX to -sunY
    }

    fun projectBuildingShadow(
        building: BuildingFootprint,
        dirX: Double,
        dirY: Double,
        lengthPerMeterHeight: Double
    ): ShadowPolygon? {
        if (building.polygon.size < 3 || building.heightMeters <= 0.5) return null
        val shiftX = dirX * building.heightMeters * lengthPerMeterHeight
        val shiftY = dirY * building.heightMeters * lengthPerMeterHeight

        val combined = ArrayList<LocalPoint>(building.polygon.size * 2)
        combined.addAll(building.polygon)
        for (pt in building.polygon) {
            combined.add(LocalPoint(pt.x + shiftX, pt.y + shiftY))
        }
        val hull = convexHull(combined)
        if (hull.size < 3) return null
        return ShadowPolygon(
            sourceId = building.id,
            polygon = hull,
            bounds = BoundingBox.of(hull),
            isTree = false
        )
    }

    fun projectTreeShadow(
        tree: TreeCanopy,
        dirX: Double,
        dirY: Double,
        lengthPerMeterHeight: Double
    ): ShadowPolygon {
        // Crown center sits slightly below top of tree
        val crownCenterHeight = tree.heightMeters * 0.58
        val shiftX = dirX * crownCenterHeight * lengthPerMeterHeight
        val shiftY = dirY * crownCenterHeight * lengthPerMeterHeight

        val base = circlePolygon(tree.center, tree.canopyRadiusMeters, TREE_CANOPY_SIDES)
        val shifted = circlePolygon(
            LocalPoint(tree.center.x + shiftX, tree.center.y + shiftY),
            tree.canopyRadiusMeters * 0.92,
            TREE_CANOPY_SIDES
        )
        val combined = ArrayList<LocalPoint>(base.size + shifted.size)
        combined.addAll(base)
        combined.addAll(shifted)
        val hull = convexHull(combined)
        return ShadowPolygon(
            sourceId = tree.id,
            polygon = hull,
            bounds = BoundingBox.of(hull),
            isTree = true
        )
    }

    /** Classifies the shade state at [point], taking covered walkways and parks into account. */
    fun classifyPoint(
        point: LocalPoint,
        scene: ShadowScene,
        parks: List<ParkArea>,
        staticShade: Double = 0.0
    ): ShadeSource {
        if (staticShade >= 0.75) return ShadeSource.COVERED_WALKWAY
        if (!scene.solar.isDaylight) return ShadeSource.NIGHT

        for (shadow in scene.buildingShadows) {
            if (shadow.bounds.contains(point) && pointInPolygon(point, shadow.polygon)) {
                return ShadeSource.BUILDING_SHADOW
            }
        }
        for (treeShadow in scene.treeShadows) {
            if (treeShadow.bounds.contains(point) && pointInPolygon(point, treeShadow.polygon)) {
                return ShadeSource.TREE_CANOPY
            }
        }
        for (park in parks) {
            if (park.shadeFactor >= 0.45 && park.bounds.contains(point) && pointInPolygon(point, park.polygon)) {
                return ShadeSource.PARK_SHADE
            }
        }
        return ShadeSource.SUNLIT
    }

    /** Ray-casting point-in-polygon check (works for both convex and concave polygons). */
    fun pointInPolygon(point: LocalPoint, polygon: List<LocalPoint>): Boolean {
        if (polygon.size < 3) return false
        var inside = false
        var j = polygon.lastIndex
        for (i in polygon.indices) {
            val xi = polygon[i].x
            val yi = polygon[i].y
            val xj = polygon[j].x
            val yj = polygon[j].y
            val intersects = ((yi > point.y) != (yj > point.y)) &&
                (point.x < (xj - xi) * (point.y - yi) / ((yj - yi).let { if (it == 0.0) 1e-12 else it }) + xi)
            if (intersects) inside = !inside
            j = i
        }
        return inside
    }

    /** Andrew's monotone chain convex hull. */
    fun convexHull(points: List<LocalPoint>): List<LocalPoint> {
        val sorted = points.distinct().sortedWith(compareBy({ it.x }, { it.y }))
        if (sorted.size <= 2) return sorted

        val lower = mutableListOf<LocalPoint>()
        for (p in sorted) {
            while (lower.size >= 2 && cross(lower[lower.size - 2], lower.last(), p) <= 0.0) {
                lower.removeAt(lower.lastIndex)
            }
            lower.add(p)
        }

        val upper = mutableListOf<LocalPoint>()
        for (p in sorted.asReversed()) {
            while (upper.size >= 2 && cross(upper[upper.size - 2], upper.last(), p) <= 0.0) {
                upper.removeAt(upper.lastIndex)
            }
            upper.add(p)
        }

        lower.removeAt(lower.lastIndex)
        upper.removeAt(upper.lastIndex)
        return lower + upper
    }

    private fun cross(o: LocalPoint, a: LocalPoint, b: LocalPoint): Double =
        (a.x - o.x) * (b.y - o.y) - (a.y - o.y) * (b.x - o.x)

    private fun circlePolygon(center: LocalPoint, radius: Double, sides: Int): List<LocalPoint> {
        return List(sides) { i ->
            val angle = 2.0 * PI * i / sides
            LocalPoint(center.x + radius * cos(angle), center.y + radius * sin(angle))
        }
    }

    fun pointNearSegment(p: LocalPoint, a: LocalPoint, b: LocalPoint): Double {
        val dx = b.x - a.x
        val dy = b.y - a.y
        val lenSq = dx * dx + dy * dy
        if (lenSq <= 1e-6) return hypot(p.x - a.x, p.y - a.y)
        val t = (((p.x - a.x) * dx + (p.y - a.y) * dy) / lenSq).coerceIn(0.0, 1.0)
        return hypot(p.x - (a.x + t * dx), p.y - (a.y + t * dy))
    }
}
