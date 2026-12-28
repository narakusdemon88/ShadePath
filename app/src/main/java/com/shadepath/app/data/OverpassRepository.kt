package com.shadepath.app.data

import com.shadepath.app.model.BuildingFootprint
import com.shadepath.app.model.CityDataset
import com.shadepath.app.model.DataSourceKind
import com.shadepath.app.model.GraphEdge
import com.shadepath.app.model.GraphNode
import com.shadepath.app.model.Landmark
import com.shadepath.app.model.LatLng
import com.shadepath.app.model.LocalPoint
import com.shadepath.app.model.LocalProjection
import com.shadepath.app.model.ParkArea
import com.shadepath.app.model.TreeCanopy
import com.shadepath.app.model.WalkGraph
import com.shadepath.app.model.WaterArea
import com.shadepath.app.model.WayKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Fetches real OpenStreetMap walking paths, buildings, parks, forests/shrine groves,
 * street trees, covered walkways/shotengai arcades, water features, and named landmarks
 * for Tokyo & its suburbs (centered on Fuchu).
 *
 * Includes:
 * - Multiple public Overpass API mirrors with automatic fallback
 * - Local disk caching so visited Tokyo neighborhoods load instantaneously offline
 * - Bounded Nominatim search scoped to Greater Tokyo & Tama suburbs
 */
object OverpassRepository {

    private val OVERPASS_MIRRORS = listOf(
        "https://overpass-api.de/api/interpreter",
        "https://overpass.kumi.systems/api/interpreter",
        "https://maps.mail.ru/osm/tools/overpass/api/interpreter"
    )
    private const val NOMINATIM_ENDPOINT = "https://nominatim.openstreetmap.org/search"
    private const val USER_AGENT = "ShadePathTokyo/1.1 (local-shade-routing-app)"
    private const val CACHE_MAX_AGE_MS = 14L * 24 * 60 * 60 * 1000 // 14 days

    @Volatile
    private var cacheDir: File? = null

    fun initCache(baseDir: File) {
        val dir = File(baseDir, "osm_tokyo_cache")
        if (!dir.exists()) dir.mkdirs()
        cacheDir = dir
    }

    data class PlaceResult(
        val displayName: String,
        val shortName: String,
        val coord: LatLng
    )

    /** Searches places strictly within Greater Tokyo & Tama suburbs via Nominatim. */
    suspend fun searchPlace(query: String): Result<List<PlaceResult>> = withContext(Dispatchers.IO) {
        runCatching {
            val trimmed = query.trim()
            if (trimmed.isEmpty()) return@runCatching emptyList()
            val encoded = URLEncoder.encode(trimmed, "UTF-8")
            val url = URL(
                "$NOMINATIM_ENDPOINT?q=$encoded&format=json&limit=8" +
                    "&viewbox=${TokyoRegion.NOMINATIM_VIEWBOX}&bounded=1&countrycodes=jp"
            )
            val jsonText = httpGet(url)
            val arr = JSONArray(jsonText)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val coord = LatLng(
                        lat = obj.getString("lat").toDouble(),
                        lon = obj.getString("lon").toDouble()
                    )
                    if (!TokyoRegion.isInsideTokyoRegion(coord)) continue
                    val display = obj.getString("display_name")
                    val shortName = obj.optString("name").takeIf { it.isNotBlank() }
                        ?: display.split(",").firstOrNull()?.trim()
                        ?: trimmed
                    add(PlaceResult(displayName = display, shortName = shortName, coord = coord))
                }
            }
        }
    }

    /**
     * Fetches a walkable OSM neighborhood centered at [center] (inside Greater Tokyo).
     * Uses on-device cached Overpass JSON when available unless [forceRefresh] is true.
     */
    suspend fun fetchArea(
        center: LatLng,
        radiusMeters: Double = 450.0,
        areaLabel: String = "Fuchu, Tokyo",
        forceRefresh: Boolean = false
    ): Result<CityDataset> = withContext(Dispatchers.IO) {
        runCatching {
            require(TokyoRegion.isInsideTokyoRegion(center)) {
                "Location is outside the Tokyo & suburbs coverage area."
            }

            val cacheFile = cacheFileFor(center, radiusMeters)
            if (!forceRefresh && cacheFile != null && cacheFile.exists()) {
                val ageMs = System.currentTimeMillis() - cacheFile.lastModified()
                if (ageMs < CACHE_MAX_AGE_MS && cacheFile.length() > 512L) {
                    val cachedJson = cacheFile.readText(Charsets.UTF_8)
                    return@runCatching parseOverpassJson(
                        jsonText = cachedJson,
                        center = center,
                        radiusMeters = radiusMeters,
                        areaLabel = areaLabel,
                        dataSource = DataSourceKind.CACHED_OSM
                    )
                }
            }

            val dLat = radiusMeters / 111_320.0
            val dLon = radiusMeters / (111_320.0 * max(0.2, cos(Math.toRadians(center.lat))))
            val south = center.lat - dLat
            val north = center.lat + dLat
            val west = center.lon - dLon
            val east = center.lon + dLon
            val bbox = "$south,$west,$north,$east"

            val query = """
                [out:json][timeout:25];
                (
                  way["highway"~"^(footway|pedestrian|path|living_street|residential|unclassified|tertiary|secondary|steps|service)$"]["foot"!="no"]($bbox);
                  way["building"]($bbox);
                  way["leisure"~"^(park|garden|nature_reserve)$"]($bbox);
                  way["landuse"="forest"]($bbox);
                  way["natural"~"^(wood|water)$"]($bbox);
                  way["amenity"="place_of_worship"]($bbox);
                  node["natural"="tree"]($bbox);
                  node["railway"="station"]($bbox);
                  node["amenity"~"^(place_of_worship|townhall|library|community_centre|arts_centre)$"]($bbox);
                  node["tourism"~"^(attraction|museum)$"]($bbox);
                );
                out body;
                >;
                out skel qt;
            """.trimIndent()

            val payload = "data=" + URLEncoder.encode(query, "UTF-8")
            var lastError: Throwable? = null
            var responseBody: String? = null

            for (mirror in OVERPASS_MIRRORS) {
                try {
                    responseBody = httpPost(URL(mirror), payload)
                    if (responseBody.contains("\"elements\"")) break
                } catch (e: Exception) {
                    lastError = e
                    responseBody = null
                }
            }

            val body = responseBody ?: run {
                // Fall back to stale cache if offline and we have a previously downloaded copy
                if (cacheFile != null && cacheFile.exists() && cacheFile.length() > 512L) {
                    val stale = cacheFile.readText(Charsets.UTF_8)
                    return@runCatching parseOverpassJson(
                        jsonText = stale,
                        center = center,
                        radiusMeters = radiusMeters,
                        areaLabel = areaLabel,
                        dataSource = DataSourceKind.CACHED_OSM
                    )
                }
                throw lastError ?: IllegalStateException("Could not reach OpenStreetMap Overpass servers.")
            }

            val parsed = parseOverpassJson(
                jsonText = body,
                center = center,
                radiusMeters = radiusMeters,
                areaLabel = areaLabel,
                dataSource = DataSourceKind.LIVE_OSM
            )

            // Save raw JSON to disk cache only after verifying parse succeeded
            runCatching { cacheFile?.writeText(body, Charsets.UTF_8) }
            parsed
        }
    }

    /** Public for unit testing with miniature real-shaped Overpass JSON payloads. */
    internal fun parseOverpassJson(
        jsonText: String,
        center: LatLng,
        radiusMeters: Double,
        areaLabel: String,
        dataSource: DataSourceKind = DataSourceKind.LIVE_OSM
    ): CityDataset {
        val root = JSONObject(jsonText)
        val elements = root.optJSONArray("elements") ?: error("No OpenStreetMap elements returned.")
        val projection = LocalProjection(center)

        val osmNodes = HashMap<Long, LocalPoint>()
        val osmWays = mutableListOf<JSONObject>()
        val trees = mutableListOf<TreeCanopy>()
        val rawNamedPois = mutableListOf<Triple<String, LocalPoint, Pair<String, String>>>() // name, pt, (subtitle, category)

        for (i in 0 until elements.length()) {
            val el = elements.getJSONObject(i)
            when (el.optString("type")) {
                "node" -> {
                    val id = el.getLong("id")
                    val lat = el.getDouble("lat")
                    val lon = el.getDouble("lon")
                    val pt = projection.toLocal(LatLng(lat, lon))
                    osmNodes[id] = pt
                    val tags = el.optJSONObject("tags") ?: continue

                    if (tags.optString("natural") == "tree") {
                        val crown = tags.optString("diameter_crown").toDoubleOrNull()?.div(2.0) ?: 5.5
                        val height = parseHeightMeters(tags.optString("height"), null) ?: 10.5
                        trees.add(TreeCanopy("osm_t_$id", pt, crown.coerceIn(3.0, 14.0), height))
                    } else {
                        extractPoi(tags)?.let { (name, sub, cat) ->
                            rawNamedPois.add(Triple(name, pt, sub to cat))
                        }
                    }
                }
                "way" -> osmWays.add(el)
            }
        }

        val buildings = mutableListOf<BuildingFootprint>()
        val parks = mutableListOf<ParkArea>()
        val waterAreas = mutableListOf<WaterArea>()
        val graphNodes = mutableMapOf<String, GraphNode>()
        val graphEdges = mutableListOf<GraphEdge>()
        var edgeCounter = 0

        for (way in osmWays) {
            val wayId = way.getLong("id")
            val tags = way.optJSONObject("tags") ?: continue
            val nds = way.optJSONArray("nodes") ?: continue
            val pts = mutableListOf<LocalPoint>()
            val ndIds = mutableListOf<Long>()
            for (j in 0 until nds.length()) {
                val nid = nds.getLong(j)
                val p = osmNodes[nid] ?: continue
                pts.add(p)
                ndIds.add(nid)
            }
            if (pts.size < 2) continue

            val closedPolygon = pts.size >= 4
            when {
                tags.has("building") && closedPolygon -> {
                    val poly = if (pts.first() == pts.last()) pts.dropLast(1) else pts
                    val height = parseHeightMeters(
                        heightTag = tags.optString("height").takeIf { it.isNotBlank() },
                        levelsTag = tags.optString("building:levels").takeIf { it.isNotBlank() }
                    ) ?: inferTokyoBuildingHeight(tags.optString("building"))
                    val name = formatOsmName(tags)
                    buildings.add(
                        BuildingFootprint(
                            id = "osm_b_$wayId",
                            name = name,
                            polygon = poly,
                            heightMeters = height.coerceIn(4.0, 220.0)
                        )
                    )
                    if (name != null && (tags.optString("building") in setOf("station", "commercial", "retail", "public", "civic", "university", "museum", "library") || tags.has("amenity"))) {
                        val centroid = polygonCentroid(poly)
                        rawNamedPois.add(Triple(name, centroid, "Building" to "Place"))
                    }
                }

                (tags.optString("leisure") in setOf("park", "garden", "nature_reserve") ||
                    tags.optString("landuse") == "forest" ||
                    tags.optString("natural") == "wood" ||
                    tags.optString("amenity") == "place_of_worship") && closedPolygon -> {
                    val poly = if (pts.first() == pts.last()) pts.dropLast(1) else pts
                    val shadeFactor = when {
                        tags.optString("landuse") == "forest" || tags.optString("natural") == "wood" -> 0.72
                        tags.optString("amenity") == "place_of_worship" -> 0.62 // Tokyo shrines like Okunitama have dense tree groves
                        else -> 0.48
                    }
                    val name = formatOsmName(tags)
                    parks.add(
                        ParkArea(
                            id = "osm_p_$wayId",
                            name = name,
                            polygon = poly,
                            shadeFactor = shadeFactor
                        )
                    )
                    if (name != null) {
                        val cat = if (tags.optString("amenity") == "place_of_worship") "Shrine" else "Park"
                        val sub = if (cat == "Shrine") "Shrine Precinct (tree-shaded)" else "Park / Green space"
                        rawNamedPois.add(Triple(name, polygonCentroid(poly), sub to cat))
                    }
                }

                tags.optString("natural") == "water" && closedPolygon -> {
                    val poly = if (pts.first() == pts.last()) pts.dropLast(1) else pts
                    waterAreas.add(WaterArea("osm_w_$wayId", poly))
                }

                tags.has("highway") -> {
                    val hw = tags.optString("highway")
                    val coveredTag = tags.optString("covered")
                    val layerTag = tags.optString("layer").toIntOrNull() ?: 0
                    val covered = coveredTag in setOf("yes", "arcade", "colonnade", "roof") ||
                        tags.optString("tunnel") == "yes" ||
                        tags.optString("indoor") == "yes" ||
                        layerTag < 0
                    val kind = when {
                        covered -> WayKind.COVERED_ARCADE
                        hw in setOf("footway", "pedestrian", "path", "steps") -> WayKind.FOOTPATH
                        hw in setOf("secondary", "tertiary") -> WayKind.MAIN_AVENUE
                        else -> WayKind.STREET
                    }
                    val streetName = formatOsmName(tags) ?: hw.replace('_', ' ')
                    for (j in 0 until ndIds.lastIndex) {
                        val aKey = "osm_${ndIds[j]}"
                        val bKey = "osm_${ndIds[j + 1]}"
                        val aPt = osmNodes[ndIds[j]] ?: continue
                        val bPt = osmNodes[ndIds[j + 1]] ?: continue
                        if (aKey == bKey) continue
                        graphNodes.putIfAbsent(aKey, GraphNode(aKey, aPt))
                        graphNodes.putIfAbsent(bKey, GraphNode(bKey, bPt))
                        graphEdges.add(
                            GraphEdge(
                                id = "osm_e_${edgeCounter++}",
                                fromId = aKey,
                                toId = bKey,
                                lengthMeters = aPt.distanceTo(bPt),
                                streetName = streetName,
                                kind = kind,
                                staticShade = if (covered) 0.95 else 0.0
                            )
                        )
                    }
                }
            }
        }

        if (graphNodes.size < 2 || graphEdges.isEmpty()) {
            error("Not enough walkable streets found in this area. Try another Tokyo preset.")
        }

        // Keep only the largest connected component so A* routing always finds a valid path
        val rawGraph = WalkGraph(graphNodes, graphEdges)
        val largestComponent = findLargestConnectedComponent(rawGraph)
        val filteredNodes = graphNodes.filterKeys { it in largestComponent }
        val filteredEdges = graphEdges.filter { it.fromId in largestComponent && it.toId in largestComponent }
        val cleanGraph = WalkGraph(filteredNodes, filteredEdges)

        // Snap real named OSM POIs to the nearest walkable graph node and deduplicate by name
        val seenNames = HashSet<String>()
        val landmarks = mutableListOf<Landmark>()
        var lmIdx = 0
        for ((name, pt, meta) in rawNamedPois.sortedBy {
            when (it.third.second) {
                "Station" -> 0
                "Shrine" -> 1
                "Park" -> 2
                else -> 3
            }
        }) {
            val key = name.lowercase()
            if (!seenNames.add(key)) continue
            val nearest = filteredNodes.values.minByOrNull { it.point.distanceTo(pt) } ?: continue
            if (nearest.point.distanceTo(pt) > 220.0) continue
            landmarks.add(
                Landmark(
                    id = "osm_lm_${lmIdx++}",
                    name = name,
                    subtitle = meta.first,
                    nodeId = nearest.id,
                    point = nearest.point,
                    category = meta.second
                )
            )
            if (landmarks.size >= 18) break
        }

        // Choose a great default origin & destination (~280–650 m apart)
        val (defaultStartId, defaultEndId) = chooseDefaultEndpoints(filteredNodes, landmarks)

        if (landmarks.none { it.nodeId == defaultStartId }) {
            filteredNodes[defaultStartId]?.let { n ->
                landmarks.add(0, Landmark("osm_start", "$areaLabel Start", "Origin point", n.id, n.point, "Start"))
            }
        }
        if (landmarks.none { it.nodeId == defaultEndId }) {
            filteredNodes[defaultEndId]?.let { n ->
                landmarks.add(1.coerceAtMost(landmarks.size), Landmark("osm_end", "$areaLabel Destination", "Finish point", n.id, n.point, "End"))
            }
        }

        return CityDataset(
            id = "tokyo_${(center.lat * 10000).roundToInt()}_${(center.lon * 10000).roundToInt()}",
            name = areaLabel,
            origin = center,
            timezoneOffsetHours = TokyoRegion.TIMEZONE_OFFSET_HOURS,
            widthMeters = radiusMeters * 2.0,
            heightMeters = radiusMeters * 2.0,
            buildings = buildings,
            trees = trees,
            parks = parks,
            waterAreas = waterAreas,
            graph = cleanGraph,
            landmarks = landmarks,
            defaultOriginId = defaultStartId,
            defaultDestinationId = defaultEndId,
            dataSource = dataSource
        )
    }

    private fun chooseDefaultEndpoints(
        nodes: Map<String, GraphNode>,
        landmarks: List<Landmark>
    ): Pair<String, String> {
        val station = landmarks.firstOrNull { it.category == "Station" }
        if (station != null) {
            val partner = landmarks.firstOrNull {
                it.nodeId != station.nodeId && it.point.distanceTo(station.point) in 220.0..680.0
            }
            if (partner != null) return station.nodeId to partner.nodeId
        }
        if (landmarks.size >= 2) {
            val first = landmarks.first()
            val goodPartner = landmarks.firstOrNull {
                it.nodeId != first.nodeId && it.point.distanceTo(first.point) in 250.0..700.0
            }
            if (goodPartner != null) return first.nodeId to goodPartner.nodeId
        }

        val sortedByLat = nodes.values.sortedByDescending { it.point.y }
        val northNode = sortedByLat.getOrNull((sortedByLat.size * 0.2).toInt()) ?: sortedByLat.first()
        val southNode = sortedByLat.getOrNull((sortedByLat.size * 0.8).toInt()) ?: sortedByLat.last()
        return northNode.id to southNode.id
    }

    private fun extractPoi(tags: JSONObject): Triple<String, String, String>? {
        val name = formatOsmName(tags) ?: return null
        return when {
            tags.optString("railway") == "station" -> Triple(name, "Train Station", "Station")
            tags.optString("amenity") == "place_of_worship" -> Triple(name, "Shrine / Temple", "Shrine")
            tags.optString("amenity") == "townhall" -> Triple(name, "City Hall", "Civic")
            tags.optString("amenity") == "library" -> Triple(name, "Library", "Culture")
            tags.optString("amenity") in setOf("arts_centre", "community_centre") -> Triple(name, "Community / Arts", "Culture")
            tags.optString("tourism") in setOf("attraction", "museum") -> Triple(name, "Landmark", "Place")
            else -> null
        }
    }

    private fun formatOsmName(tags: JSONObject): String? {
        val en = tags.optString("name:en").takeIf { it.isNotBlank() }
        val ja = tags.optString("name").takeIf { it.isNotBlank() }
        return when {
            en != null && ja != null && en != ja -> "$en ($ja)"
            en != null -> en
            ja != null -> ja
            else -> null
        }
    }

    private fun parseHeightMeters(heightTag: String?, levelsTag: String?): Double? {
        if (!heightTag.isNullOrBlank()) {
            val cleaned = heightTag.replace("m", "", ignoreCase = true).trim().split(" ").firstOrNull()
            val numeric = cleaned?.toDoubleOrNull()
            if (numeric != null && numeric > 0.5) return numeric
        }
        if (!levelsTag.isNullOrBlank()) {
            val levels = levelsTag.trim().toDoubleOrNull()
            if (levels != null && levels > 0.0) return levels * 3.3
        }
        return null
    }

    /**
     * Realistic fallback heights for Tokyo OSM building polygons that omit explicit
     * `height` or `building:levels` tags.
     */
    private fun inferTokyoBuildingHeight(buildingTag: String): Double = when (buildingTag) {
        "office", "commercial", "hotel", "tower" -> 28.0
        "apartments", "dormitory" -> 18.0
        "retail", "train_station", "station", "public", "civic", "school", "university" -> 15.0
        "temple", "shrine", "church" -> 11.0
        "house", "detached", "residential" -> 8.5
        "garage", "shed", "roof", "kiosk" -> 4.5
        else -> 12.0
    }

    private fun polygonCentroid(poly: List<LocalPoint>): LocalPoint {
        if (poly.isEmpty()) return LocalPoint(0.0, 0.0)
        return LocalPoint(poly.sumOf { it.x } / poly.size, poly.sumOf { it.y } / poly.size)
    }

    private fun findLargestConnectedComponent(graph: WalkGraph): Set<String> {
        val visited = HashSet<String>()
        var best = emptySet<String>()
        val adj = graph.adjacency

        for (start in graph.nodes.keys) {
            if (start in visited) continue
            val comp = HashSet<String>()
            val queue = ArrayDeque<String>()
            queue.add(start)
            visited.add(start)
            while (queue.isNotEmpty()) {
                val cur = queue.removeFirst()
                comp.add(cur)
                for ((nxt, _) in adj[cur].orEmpty()) {
                    if (visited.add(nxt)) queue.add(nxt)
                }
            }
            if (comp.size > best.size) best = comp
        }
        return best
    }

    private fun cacheFileFor(center: LatLng, radiusMeters: Double): File? {
        val dir = cacheDir ?: return null
        val key = "area_${(center.lat * 10000).roundToInt()}_${(center.lon * 10000).roundToInt()}_${radiusMeters.roundToInt()}.json"
        return File(dir, key)
    }

    private fun httpGet(url: URL): String {
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 10_000
            readTimeout = 15_000
            setRequestProperty("User-Agent", USER_AGENT)
        }
        return conn.useResponseBody()
    }

    private fun httpPost(url: URL, formBody: String): String {
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = 10_000
            readTimeout = 25_000
            setRequestProperty("User-Agent", USER_AGENT)
            setRequestProperty("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8")
        }
        conn.outputStream.use { it.write(formBody.toByteArray(Charsets.UTF_8)) }
        return conn.useResponseBody()
    }

    private fun HttpURLConnection.useResponseBody(): String {
        return try {
            val code = responseCode
            val stream = if (code in 200..299) inputStream else errorStream
            val text = BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { it.readText() }
            if (code !in 200..299) {
                error("HTTP $code: ${text.take(160)}")
            }
            text
        } finally {
            disconnect()
        }
    }
}
