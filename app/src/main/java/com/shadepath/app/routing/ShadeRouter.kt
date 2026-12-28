package com.shadepath.app.routing

import com.shadepath.app.model.CityDataset
import com.shadepath.app.model.ComputedRoute
import com.shadepath.app.model.GraphEdge
import com.shadepath.app.model.LocalPoint
import com.shadepath.app.model.RouteSegment
import com.shadepath.app.model.RouteType
import com.shadepath.app.model.ShadeSource
import com.shadepath.app.model.ShadowScene
import com.shadepath.app.solar.ShadowEngine
import java.util.PriorityQueue
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Multi-criteria walking router using A* search over the pedestrian network.
 * Evaluates shade coverage along every edge against the current [ShadowScene] and
 * computes Shortest, Balanced, and Shadiest route alternatives.
 */
object ShadeRouter {

    /** Typical urban walking speed (~4.86 km/h or ~3.0 mph). */
    const val WALKING_SPEED_MPS = 1.35

    /** Maximum sampling spacing along each street segment for shade classification (meters). */
    private const val SAMPLE_STEP_METERS = 5.0

    data class EvaluatedEdge(
        val edge: GraphEdge,
        val samplesForward: List<RouteSegment>,
        val shadeFraction: Double
    )

    fun evaluateAllEdges(city: CityDataset, scene: ShadowScene): Map<String, EvaluatedEdge> {
        val nodes = city.graph.nodes
        val evaluated = HashMap<String, EvaluatedEdge>(city.graph.edges.size)

        for (edge in city.graph.edges) {
            val fromNode = nodes[edge.fromId] ?: continue
            val toNode = nodes[edge.toId] ?: continue
            val segments = sampleEdgeSegments(
                start = fromNode.point,
                end = toNode.point,
                lengthMeters = edge.lengthMeters,
                streetName = edge.streetName,
                staticShade = edge.staticShade,
                scene = scene,
                parks = city.parks
            )
            val totalLen = segments.sumOf { it.lengthMeters }.coerceAtLeast(1e-6)
            val shadedLen = segments.filter { it.isShaded }.sumOf { it.lengthMeters }
            evaluated[edge.id] = EvaluatedEdge(
                edge = edge,
                samplesForward = segments,
                shadeFraction = (shadedLen / totalLen).coerceIn(0.0, 1.0)
            )
        }
        return evaluated
    }

    fun computeComparisonRoutes(
        city: CityDataset,
        scene: ShadowScene,
        originNodeId: String,
        destinationNodeId: String,
        precomputedEdges: Map<String, EvaluatedEdge>? = null
    ): List<ComputedRoute> {
        if (originNodeId == destinationNodeId) return emptyList()
        val evaluated = precomputedEdges ?: evaluateAllEdges(city, scene)

        val rawShortest = findRoute(city, scene, evaluated, originNodeId, destinationNodeId, RouteType.SHORTEST, null, null)
            ?: return emptyList()
        val shortestDose = UvExposureModel.rawUvDose(
            ambientUv = scene.solar.clearSkyUvIndex,
            totalDistanceMeters = rawShortest.totalDistanceMeters,
            walkingMinutes = rawShortest.walkingMinutes,
            sourceBreakdown = rawShortest.sourceBreakdown
        )

        val shortest = rawShortest.copy(
            uvAssessment = UvExposureModel.assess(
                solar = scene.solar,
                totalDistanceMeters = rawShortest.totalDistanceMeters,
                walkingMinutes = rawShortest.walkingMinutes,
                sourceBreakdown = rawShortest.sourceBreakdown,
                shortestRouteDose = shortestDose
            )
        )

        val balanced = findRoute(
            city, scene, evaluated, originNodeId, destinationNodeId,
            RouteType.BALANCED, shortest.walkingMinutes, shortestDose
        ) ?: shortest.copy(type = RouteType.BALANCED)

        val shadiest = findRoute(
            city, scene, evaluated, originNodeId, destinationNodeId,
            RouteType.SHADIEST, shortest.walkingMinutes, shortestDose
        ) ?: balanced.copy(type = RouteType.SHADIEST)

        return listOf(shortest, balanced, shadiest)
    }

    private data class AStarState(
        val nodeId: String,
        val gScore: Double,
        val fScore: Double
    ) : Comparable<AStarState> {
        override fun compareTo(other: AStarState): Int = this.fScore.compareTo(other.fScore)
    }

    private fun findRoute(
        city: CityDataset,
        scene: ShadowScene,
        evaluated: Map<String, EvaluatedEdge>,
        startId: String,
        goalId: String,
        routeType: RouteType,
        shortestMinutes: Double?,
        shortestDose: Double?
    ): ComputedRoute? {
        val nodes = city.graph.nodes
        val adjacency = city.graph.adjacency
        val goalNode = nodes[goalId] ?: return null
        if (!nodes.containsKey(startId)) return null

        val open = PriorityQueue<AStarState>()
        val bestG = HashMap<String, Double>()
        val cameFrom = HashMap<String, Pair<String, GraphEdge>>()
        val closed = HashSet<String>()

        bestG[startId] = 0.0
        open.add(AStarState(startId, 0.0, nodes[startId]!!.point.distanceTo(goalNode.point)))

        while (open.isNotEmpty()) {
            val current = open.poll() ?: break
            if (current.nodeId == goalId) {
                return reconstructRoute(
                    startId = startId,
                    goalId = goalId,
                    cameFrom = cameFrom,
                    evaluated = evaluated,
                    scene = scene,
                    routeType = routeType,
                    shortestMinutes = shortestMinutes,
                    shortestDose = shortestDose
                )
            }
            if (!closed.add(current.nodeId)) continue

            val neighbors = adjacency[current.nodeId].orEmpty()
            for ((nextId, edge) in neighbors) {
                if (nextId in closed) continue
                val eval = evaluated[edge.id] ?: continue
                val sunFraction = 1.0 - eval.shadeFraction
                val stepCost = edge.lengthMeters * (1.0 + routeType.sunPenalty * sunFraction)
                val tentativeG = current.gScore + stepCost
                if (tentativeG < (bestG[nextId] ?: Double.POSITIVE_INFINITY)) {
                    bestG[nextId] = tentativeG
                    cameFrom[nextId] = current.nodeId to edge
                    val heuristic = nodes[nextId]?.point?.distanceTo(goalNode.point) ?: 0.0
                    open.add(AStarState(nextId, tentativeG, tentativeG + heuristic))
                }
            }
        }
        return null
    }

    private fun reconstructRoute(
        startId: String,
        goalId: String,
        cameFrom: Map<String, Pair<String, GraphEdge>>,
        evaluated: Map<String, EvaluatedEdge>,
        scene: ShadowScene,
        routeType: RouteType,
        shortestMinutes: Double?,
        shortestDose: Double?
    ): ComputedRoute {
        val nodeIds = mutableListOf<String>()
        val edgesReversed = mutableListOf<Pair<String, GraphEdge>>() // Pair(prevNodeId, edge)

        var cursor = goalId
        nodeIds.add(cursor)
        while (cursor != startId) {
            val step = cameFrom[cursor] ?: break
            edgesReversed.add(step)
            cursor = step.first
            nodeIds.add(cursor)
        }
        nodeIds.reverse()
        edgesReversed.reverse()

        val allSegments = mutableListOf<RouteSegment>()
        val breakdown = mutableMapOf<ShadeSource, Double>()
        var totalDist = 0.0
        var shadedDist = 0.0

        for ((prevNodeId, edge) in edgesReversed) {
            val eval = evaluated[edge.id] ?: continue
            val orderedSegments = if (edge.fromId == prevNodeId) {
                eval.samplesForward
            } else {
                eval.samplesForward.asReversed().map { seg ->
                    seg.copy(start = seg.end, end = seg.start)
                }
            }
            for (seg in orderedSegments) {
                allSegments.add(seg)
                totalDist += seg.lengthMeters
                if (seg.isShaded) shadedDist += seg.lengthMeters
                breakdown[seg.source] = (breakdown[seg.source] ?: 0.0) + seg.lengthMeters
            }
        }

        val sunlitDist = (totalDist - shadedDist).coerceAtLeast(0.0)
        val walkMinutes = (totalDist / WALKING_SPEED_MPS) / 60.0
        val extraMin = if (shortestMinutes != null) max(0.0, walkMinutes - shortestMinutes) else 0.0
        val shadePct = if (totalDist > 0.0) ((shadedDist / totalDist) * 100.0).roundToInt().coerceIn(0, 100) else 0

        val uv = UvExposureModel.assess(
            solar = scene.solar,
            totalDistanceMeters = totalDist,
            walkingMinutes = walkMinutes,
            sourceBreakdown = breakdown,
            shortestRouteDose = shortestDose
        )

        return ComputedRoute(
            type = routeType,
            segments = allSegments,
            nodeIds = nodeIds,
            totalDistanceMeters = totalDist,
            shadedDistanceMeters = shadedDist,
            sunlitDistanceMeters = sunlitDist,
            walkingMinutes = walkMinutes,
            extraMinutesVsShortest = extraMin,
            shadePercent = shadePct,
            uvAssessment = uv,
            sourceBreakdown = breakdown
        )
    }

    private fun sampleEdgeSegments(
        start: LocalPoint,
        end: LocalPoint,
        lengthMeters: Double,
        streetName: String?,
        staticShade: Double,
        scene: ShadowScene,
        parks: List<com.shadepath.app.model.ParkArea>
    ): List<RouteSegment> {
        val count = max(3, ceil(lengthMeters / SAMPLE_STEP_METERS).toInt())
        val segLen = lengthMeters / count
        val rawSegments = ArrayList<RouteSegment>(count)

        for (i in 0 until count) {
            val t0 = i.toDouble() / count
            val t1 = (i + 1).toDouble() / count
            val tm = (t0 + t1) * 0.5

            val p0 = LocalPoint(start.x + (end.x - start.x) * t0, start.y + (end.y - start.y) * t0)
            val p1 = LocalPoint(start.x + (end.x - start.x) * t1, start.y + (end.y - start.y) * t1)
            val pm = LocalPoint(start.x + (end.x - start.x) * tm, start.y + (end.y - start.y) * tm)

            val source = ShadowEngine.classifyPoint(pm, scene, parks, staticShade)
            val isShaded = source != ShadeSource.SUNLIT
            rawSegments.add(
                RouteSegment(
                    start = p0,
                    end = p1,
                    lengthMeters = segLen,
                    isShaded = isShaded,
                    source = source,
                    streetName = streetName
                )
            )
        }

        // Merge consecutive segments with identical source to keep rendering fast and crisp
        val merged = mutableListOf<RouteSegment>()
        for (seg in rawSegments) {
            val last = merged.lastOrNull()
            if (last != null && last.source == seg.source) {
                merged[merged.lastIndex] = last.copy(
                    end = seg.end,
                    lengthMeters = last.lengthMeters + seg.lengthMeters
                )
            } else {
                merged.add(seg)
            }
        }
        return merged
    }

    /** Finds the nearest graph node to an arbitrary map tap point. */
    fun findNearestNodeId(city: CityDataset, point: LocalPoint): String? {
        return city.graph.nodes.values.minByOrNull { it.point.distanceTo(point) }?.id
    }
}
