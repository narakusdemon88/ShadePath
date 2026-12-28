package com.shadepath.app.ui.components

import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Point
import android.graphics.Typeface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import com.shadepath.app.model.CityDataset
import com.shadepath.app.model.ComputedRoute
import com.shadepath.app.model.LatLng
import com.shadepath.app.model.LocalPoint
import com.shadepath.app.model.RouteType
import com.shadepath.app.model.ShadowScene
import com.shadepath.app.model.UserLocationFix
import com.shadepath.app.model.WayKind
import org.osmdroid.config.Configuration
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.events.MapListener
import org.osmdroid.events.ScrollEvent
import org.osmdroid.events.ZoomEvent
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.views.overlay.Overlay
import kotlin.math.cos
import kotlin.math.sin

/**
 * Live OpenStreetMap tile view powered by osmdroid (no API key required).
 * Renders real-world parks/shrine groves, covered arcades, cast building & tree shadows,
 * multi-route previews, per-segment shaded/sunlit routes, landmark pins, live GPS blue dot,
 * and a sun compass directly over Tokyo & Fuchu street tiles.
 */
@Composable
fun OsmLiveMapView(
    city: CityDataset,
    targetCenter: LatLng,
    cameraMoveVersion: Int,
    shadowScene: ShadowScene,
    routes: List<ComputedRoute>,
    selectedRouteType: RouteType,
    originNodeId: String,
    destinationNodeId: String,
    userLocation: UserLocationFix? = null,
    onMapTap: (LatLng) -> Unit,
    onLongPressLoad: (LatLng) -> Unit,
    onViewportCenterChanged: (LatLng) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    remember {
        Configuration.getInstance().userAgentValue = "ShadePathTokyo/1.1"
        true
    }

    val mapView = remember {
        MapView(context).apply {
            setTileSource(TileSourceFactory.MAPNIK)
            setMultiTouchControls(true)
            minZoomLevel = 12.0
            maxZoomLevel = 20.0
            controller.setZoom(16.6)
            controller.setCenter(GeoPoint(targetCenter.lat, targetCenter.lon))
            addMapListener(
                object : MapListener {
                    override fun onScroll(event: ScrollEvent?): Boolean {
                        val c = mapCenter
                        onViewportCenterChanged(LatLng(c.latitude, c.longitude))
                        return false
                    }

                    override fun onZoom(event: ZoomEvent?): Boolean = false
                }
            )
        }
    }

    // Programmatically recenter when user picks a new Fuchu/Tokyo area preset or taps My Location
    LaunchedEffect(cameraMoveVersion) {
        mapView.controller.animateTo(GeoPoint(targetCenter.lat, targetCenter.lon), 16.6, 550L)
    }

    DisposableEffect(mapView) {
        mapView.onResume()
        onDispose {
            mapView.onPause()
            mapView.onDetach()
        }
    }

    AndroidView(
        modifier = modifier,
        factory = { mapView },
        update = { view ->
            view.overlays.clear()

            view.overlays.add(
                MapEventsOverlay(
                    object : MapEventsReceiver {
                        override fun singleTapConfirmedHelper(p: GeoPoint?): Boolean {
                            if (p != null) onMapTap(LatLng(p.latitude, p.longitude))
                            return true
                        }

                        override fun longPressHelper(p: GeoPoint?): Boolean {
                            if (p != null) onLongPressLoad(LatLng(p.latitude, p.longitude))
                            return true
                        }
                    }
                )
            )

            view.overlays.add(
                ShadeVectorOverlay(
                    city = city,
                    shadowScene = shadowScene,
                    routes = routes,
                    selectedRouteType = selectedRouteType,
                    originNodeId = originNodeId,
                    destinationNodeId = destinationNodeId,
                    userLocation = userLocation
                )
            )
            view.invalidate()
        }
    )
}

private class ShadeVectorOverlay(
    private val city: CityDataset,
    private val shadowScene: ShadowScene,
    private val routes: List<ComputedRoute>,
    private val selectedRouteType: RouteType,
    private val originNodeId: String,
    private val destinationNodeId: String,
    private val userLocation: UserLocationFix?
) : Overlay() {

    private val parkFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x2616A34A
        style = Paint.Style.FILL
    }
    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x4A1E293B
        style = Paint.Style.FILL
    }
    private val treeShadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x281E293B
        style = Paint.Style.FILL
    }
    private val arcadePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xAA0D9488.toInt()
        strokeWidth = 7f
        strokeCap = Paint.Cap.ROUND
        style = Paint.Style.STROKE
        pathEffect = DashPathEffect(floatArrayOf(12f, 9f), 0f)
    }
    private val previewRoutePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeWidth = 5.5f
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        style = Paint.Style.STROKE
        pathEffect = DashPathEffect(floatArrayOf(12f, 10f), 0f)
    }
    private val routeHaloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xEBFFFFFF.toInt()
        strokeWidth = 17f
        strokeCap = Paint.Cap.ROUND
        style = Paint.Style.STROKE
    }
    private val shadedRoutePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF0D9488.toInt()
        strokeWidth = 10f
        strokeCap = Paint.Cap.ROUND
        style = Paint.Style.STROKE
    }
    private val sunlitRoutePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFEA580C.toInt()
        strokeWidth = 10f
        strokeCap = Paint.Cap.ROUND
        style = Paint.Style.STROKE
    }
    private val pinFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val labelHaloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xE6FFFFFF.toInt()
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        textSize = 24f
        style = Paint.Style.STROKE
        strokeWidth = 6f
    }
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        textSize = 24f
        style = Paint.Style.FILL
    }
    private val compassPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val scratchPoint = Point()
    private val scratchPath = Path()

    override fun draw(canvas: Canvas, mapView: MapView, shadow: Boolean) {
        if (shadow) return
        val proj = mapView.projection
        val localProj = city.projection

        fun toScreen(pt: LocalPoint): Point {
            val ll = localProj.toLatLng(pt)
            proj.toPixels(GeoPoint(ll.lat, ll.lon), scratchPoint)
            return Point(scratchPoint.x, scratchPoint.y)
        }

        // 1. Subtle park / forest / shrine grove shade zones
        for (park in city.parks) {
            drawLocalPolygon(canvas, park.polygon, ::toScreen, parkFillPaint)
        }

        // 2. Covered walkways / shotengai arcades / underpasses
        val nodes = city.graph.nodes
        for (edge in city.graph.edges) {
            if (edge.kind != WayKind.COVERED_ARCADE) continue
            val a = nodes[edge.fromId]?.point ?: continue
            val b = nodes[edge.toId]?.point ?: continue
            val sa = toScreen(a)
            val sb = toScreen(b)
            canvas.drawLine(sa.x.toFloat(), sa.y.toFloat(), sb.x.toFloat(), sb.y.toFloat(), arcadePaint)
        }

        // 3. Cast building & tree shadows
        if (shadowScene.solar.isDaylight) {
            for (poly in shadowScene.treeShadows) {
                drawLocalPolygon(canvas, poly.polygon, ::toScreen, treeShadowPaint)
            }
            for (poly in shadowScene.buildingShadows) {
                drawLocalPolygon(canvas, poly.polygon, ::toScreen, shadowPaint)
            }
        }

        // 4. Unselected comparison routes (dashed hints)
        for (route in routes) {
            if (route.type == selectedRouteType) continue
            previewRoutePaint.color = when (route.type) {
                RouteType.SHORTEST -> 0x88F59E0B.toInt()
                RouteType.BALANCED -> 0x880284C7.toInt()
                RouteType.SHADIEST -> 0x880F766E.toInt()
            }
            scratchPath.reset()
            route.segments.forEachIndexed { idx, seg ->
                val a = toScreen(seg.start)
                val b = toScreen(seg.end)
                if (idx == 0) scratchPath.moveTo(a.x.toFloat(), a.y.toFloat())
                scratchPath.lineTo(b.x.toFloat(), b.y.toFloat())
            }
            canvas.drawPath(scratchPath, previewRoutePaint)
        }

        // 5. Selected route with crisp white halo + shaded (teal) vs sunlit (coral) segments
        val activeRoute = routes.find { it.type == selectedRouteType } ?: routes.firstOrNull()
        if (activeRoute != null) {
            for (seg in activeRoute.segments) {
                val a = toScreen(seg.start)
                val b = toScreen(seg.end)
                canvas.drawLine(a.x.toFloat(), a.y.toFloat(), b.x.toFloat(), b.y.toFloat(), routeHaloPaint)
            }
            for (seg in activeRoute.segments) {
                val a = toScreen(seg.start)
                val b = toScreen(seg.end)
                val p = if (seg.isShaded) shadedRoutePaint else sunlitRoutePaint
                canvas.drawLine(a.x.toFloat(), a.y.toFloat(), b.x.toFloat(), b.y.toFloat(), p)
            }
        }

        // 6. Named landmark dots
        for (lm in city.landmarks) {
            if (lm.nodeId == originNodeId || lm.nodeId == destinationNodeId) continue
            val p = toScreen(lm.point)
            pinFillPaint.color = 0xFFFFFFFF.toInt()
            canvas.drawCircle(p.x.toFloat(), p.y.toFloat(), 6f, pinFillPaint)
            pinFillPaint.color = 0xFF0F766E.toInt()
            canvas.drawCircle(p.x.toFloat(), p.y.toFloat(), 4f, pinFillPaint)
        }

        // 7. Start & End pins
        nodes[originNodeId]?.let { n ->
            val p = toScreen(n.point)
            pinFillPaint.color = 0xFFFFFFFF.toInt()
            canvas.drawCircle(p.x.toFloat(), p.y.toFloat(), 16f, pinFillPaint)
            pinFillPaint.color = 0xFF0F766E.toInt()
            canvas.drawCircle(p.x.toFloat(), p.y.toFloat(), 11.5f, pinFillPaint)
            drawPinLabel(canvas, "START", p.x.toFloat(), p.y - 22f, 0xFF0F766E.toInt())
        }
        nodes[destinationNodeId]?.let { n ->
            val p = toScreen(n.point)
            pinFillPaint.color = 0xFFFFFFFF.toInt()
            canvas.drawCircle(p.x.toFloat(), p.y.toFloat(), 16f, pinFillPaint)
            pinFillPaint.color = 0xFFEA580C.toInt()
            canvas.drawCircle(p.x.toFloat(), p.y.toFloat(), 11.5f, pinFillPaint)
            drawPinLabel(canvas, "END", p.x.toFloat(), p.y - 22f, 0xFFEA580C.toInt())
        }

        // 7b. Live GPS blue dot + accuracy halo + optional bearing arrow
        userLocation?.let { fix ->
            val geo = GeoPoint(fix.coord.lat, fix.coord.lon)
            proj.toPixels(geo, scratchPoint)
            val ux = scratchPoint.x.toFloat()
            val uy = scratchPoint.y.toFloat()

            if (fix.accuracyMeters > 0f) {
                val metersPerDegLat = 111_320.0
                val offsetNorth = GeoPoint(fix.coord.lat + fix.accuracyMeters / metersPerDegLat, fix.coord.lon)
                val edgePt = Point()
                proj.toPixels(offsetNorth, edgePt)
                val accRadiusPx = kotlin.math.hypot(
                    (edgePt.x - scratchPoint.x).toDouble(),
                    (edgePt.y - scratchPoint.y).toDouble()
                ).toFloat().coerceIn(18f, 220f)
                pinFillPaint.color = 0x222563EB
                canvas.drawCircle(ux, uy, accRadiusPx, pinFillPaint)
                compassPaint.style = Paint.Style.STROKE
                compassPaint.strokeWidth = 2f
                compassPaint.color = 0x552563EB
                canvas.drawCircle(ux, uy, accRadiusPx, compassPaint)
            }

            fix.bearingDeg?.let { brg ->
                val rad = Math.toRadians(brg.toDouble())
                val bx = ux + (sin(rad) * 24.0).toFloat()
                val by = uy - (cos(rad) * 24.0).toFloat()
                compassPaint.style = Paint.Style.STROKE
                compassPaint.strokeWidth = 5f
                compassPaint.color = 0xCC2563EB.toInt()
                canvas.drawLine(ux, uy, bx, by, compassPaint)
            }

            pinFillPaint.color = 0xFFFFFFFF.toInt()
            canvas.drawCircle(ux, uy, 14f, pinFillPaint)
            pinFillPaint.color = 0xFF2563EB.toInt()
            canvas.drawCircle(ux, uy, 9.5f, pinFillPaint)
        }

        // 8. Fixed Sun Direction Compass on screen edge
        if (shadowScene.solar.isDaylight) {
            val azRad = Math.toRadians(shadowScene.solar.azimuthDeg)
            val sunDirX = sin(azRad).toFloat()
            val sunDirY = -cos(azRad).toFloat()
            val cx = canvas.width - 62f
            val cy = canvas.height * 0.41f
            val r = 28f

            compassPaint.style = Paint.Style.FILL
            compassPaint.color = 0xE6FFFFFF.toInt()
            canvas.drawCircle(cx, cy, r, compassPaint)
            compassPaint.style = Paint.Style.STROKE
            compassPaint.strokeWidth = 2.5f
            compassPaint.color = 0xFFE2E8F0.toInt()
            canvas.drawCircle(cx, cy, r, compassPaint)

            val dx = cx + sunDirX * (r - 7f)
            val dy = cy + sunDirY * (r - 7f)
            compassPaint.strokeWidth = 3.5f
            compassPaint.color = 0xCCF59E0B.toInt()
            canvas.drawLine(cx, cy, dx, dy, compassPaint)

            compassPaint.style = Paint.Style.FILL
            compassPaint.color = 0xFFF59E0B.toInt()
            canvas.drawCircle(dx, dy, 7f, compassPaint)
            compassPaint.color = 0x881E293B.toInt()
            canvas.drawCircle(cx, cy, 4f, compassPaint)
        }
    }

    private fun drawPinLabel(canvas: Canvas, text: String, x: Float, y: Float, color: Int) {
        canvas.drawText(text, x, y, labelHaloPaint)
        labelPaint.color = color
        canvas.drawText(text, x, y, labelPaint)
    }

    private fun drawLocalPolygon(
        canvas: Canvas,
        points: List<LocalPoint>,
        toScreen: (LocalPoint) -> Point,
        paint: Paint
    ) {
        if (points.size < 3) return
        scratchPath.reset()
        points.forEachIndexed { idx, pt ->
            val sp = toScreen(pt)
            if (idx == 0) scratchPath.moveTo(sp.x.toFloat(), sp.y.toFloat())
            else scratchPath.lineTo(sp.x.toFloat(), sp.y.toFloat())
        }
        scratchPath.close()
        canvas.drawPath(scratchPath, paint)
    }
}
