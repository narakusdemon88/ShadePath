package com.shadepath.app.ui.components

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import com.shadepath.app.model.CityDataset
import com.shadepath.app.model.ComputedRoute
import com.shadepath.app.model.LocalPoint
import com.shadepath.app.model.RouteType
import com.shadepath.app.model.ShadowScene
import com.shadepath.app.model.UserLocationFix
import com.shadepath.app.model.WayKind
import com.shadepath.app.ui.theme.IndigoShadow
import com.shadepath.app.ui.theme.MapArcadeFill
import com.shadepath.app.ui.theme.MapBackground
import com.shadepath.app.ui.theme.MapBackgroundNight
import com.shadepath.app.ui.theme.MapBuildingLow
import com.shadepath.app.ui.theme.MapBuildingStroke
import com.shadepath.app.ui.theme.MapBuildingTall
import com.shadepath.app.ui.theme.MapParkFill
import com.shadepath.app.ui.theme.MapParkNight
import com.shadepath.app.ui.theme.MapRoadCasing
import com.shadepath.app.ui.theme.MapRoadSurface
import com.shadepath.app.ui.theme.MapTreeCanopy
import com.shadepath.app.ui.theme.MapWaterFill
import com.shadepath.app.ui.theme.MapWaterNight
import com.shadepath.app.ui.theme.NightNavy
import com.shadepath.app.ui.theme.ShadeTeal
import com.shadepath.app.ui.theme.ShadeTealBright
import com.shadepath.app.ui.theme.SunAmber
import com.shadepath.app.ui.theme.SunCoral
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * Interactive vector cartographic map rendered with Jetpack Compose Canvas.
 * Draws city terrain, parks, roads, covered arcades, cast building & tree shadows,
 * multi-route previews, live GPS blue dot, and per-segment Shaded vs Sunlit route coloring.
 */
@Composable
fun InteractiveShadeMap(
    city: CityDataset,
    shadowScene: ShadowScene,
    routes: List<ComputedRoute>,
    selectedRouteType: RouteType,
    originNodeId: String,
    destinationNodeId: String,
    userLocation: UserLocationFix? = null,
    onMapTap: (LocalPoint) -> Unit,
    modifier: Modifier = Modifier
) {
    var scale by remember(city.id) { mutableFloatStateOf(1f) }
    var pan by remember(city.id) { mutableStateOf(Offset.Zero) }
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }

    val worldBounds = remember(city.id) { computeWorldBounds(city) }
    val isDaylight = shadowScene.solar.isDaylight

    val labelPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textSize = 26f
        }
    }
    val subLabelPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            textSize = 20f
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(if (isDaylight) MapBackground else MapBackgroundNight)
            .onSizeChanged { canvasSize = it }
            .pointerInput(city.id) {
                detectTransformGestures { centroid, panChange, zoomChange, _ ->
                    val newScale = (scale * zoomChange).coerceIn(0.85f, 4.5f)
                    val factor = newScale / scale
                    // Zoom smoothly around the gesture centroid
                    val centerOffset = Offset(centroid.x - canvasSize.width / 2f, centroid.y - canvasSize.height / 2f)
                    pan = (pan - centerOffset) * factor + centerOffset + panChange
                    scale = newScale
                }
            }
            .pointerInput(city.id, worldBounds) {
                detectTapGestures { tapOffset ->
                    if (canvasSize.width == 0 || canvasSize.height == 0) return@detectTapGestures
                    val transform = MapTransform.fit(worldBounds, canvasSize, scale, pan)
                    val localPt = transform.toWorld(tapOffset)
                    onMapTap(localPt)
                }
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val sizeInt = IntSize(size.width.toInt(), size.height.toInt())
            if (sizeInt.width == 0 || sizeInt.height == 0) return@Canvas
            val transform = MapTransform.fit(worldBounds, sizeInt, scale, pan)
            val pxPerMeter = transform.pxPerMeter

            // 1. Water areas
            for (water in city.waterAreas) {
                drawPolygon(water.polygon, transform, if (isDaylight) MapWaterFill else MapWaterNight)
            }

            // 2. Park areas
            for (park in city.parks) {
                drawPolygon(
                    park.polygon,
                    transform,
                    if (isDaylight) MapParkFill else MapParkNight,
                    strokeColor = if (isDaylight) Color(0xFFB7E4C7) else Color(0xFF234538),
                    strokeWidth = 1.5f
                )
            }

            // 3. Pedestrian street network (casing then surface)
            val nodes = city.graph.nodes
            for (edge in city.graph.edges) {
                val a = nodes[edge.fromId]?.point ?: continue
                val b = nodes[edge.toId]?.point ?: continue
                val p0 = transform.toScreen(a)
                val p1 = transform.toScreen(b)
                val widthPx = when (edge.kind) {
                    WayKind.MAIN_AVENUE -> (14f * pxPerMeter).coerceIn(8f, 34f)
                    WayKind.STREET -> (10f * pxPerMeter).coerceIn(6f, 24f)
                    WayKind.COVERED_ARCADE -> (12f * pxPerMeter).coerceIn(7f, 28f)
                    WayKind.PARK_PATH, WayKind.FOOTPATH -> (4.5f * pxPerMeter).coerceIn(3f, 11f)
                }
                val casingColor = if (isDaylight) MapRoadCasing else Color(0xFF293548)
                drawLine(
                    color = casingColor,
                    start = p0,
                    end = p1,
                    strokeWidth = widthPx + 3f,
                    cap = StrokeCap.Round
                )
            }
            for (edge in city.graph.edges) {
                val a = nodes[edge.fromId]?.point ?: continue
                val b = nodes[edge.toId]?.point ?: continue
                val p0 = transform.toScreen(a)
                val p1 = transform.toScreen(b)
                val widthPx = when (edge.kind) {
                    WayKind.MAIN_AVENUE -> (14f * pxPerMeter).coerceIn(8f, 34f)
                    WayKind.STREET -> (10f * pxPerMeter).coerceIn(6f, 24f)
                    WayKind.COVERED_ARCADE -> (12f * pxPerMeter).coerceIn(7f, 28f)
                    WayKind.PARK_PATH, WayKind.FOOTPATH -> (4.5f * pxPerMeter).coerceIn(3f, 11f)
                }
                val surfaceColor = when {
                    !isDaylight && edge.kind == WayKind.COVERED_ARCADE -> Color(0xFF1F4E4B)
                    !isDaylight -> Color(0xFF334155)
                    edge.kind == WayKind.COVERED_ARCADE -> MapArcadeFill
                    edge.kind == WayKind.PARK_PATH -> Color(0xFFF3FAF5)
                    else -> MapRoadSurface
                }
                drawLine(
                    color = surfaceColor,
                    start = p0,
                    end = p1,
                    strokeWidth = widthPx,
                    cap = StrokeCap.Round
                )
                // Dashed canopy stripe for covered arcades so users instantly spot weather/sun shelter
                if (edge.kind == WayKind.COVERED_ARCADE) {
                    drawLine(
                        color = ShadeTeal.copy(alpha = 0.55f),
                        start = p0,
                        end = p1,
                        strokeWidth = (2.5f * pxPerMeter).coerceIn(2f, 6f),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f),
                        cap = StrokeCap.Round
                    )
                }
            }

            // 4. Cast shadows (projected onto streets and plazas)
            if (isDaylight) {
                for (shadow in shadowScene.treeShadows) {
                    drawPolygon(shadow.polygon, transform, IndigoShadow.copy(alpha = 0.14f))
                }
                for (shadow in shadowScene.buildingShadows) {
                    drawPolygon(shadow.polygon, transform, IndigoShadow.copy(alpha = 0.25f))
                }
            }

            // 5. Buildings (subtle height-graded roofs so skyscrapers feel distinct)
            for (building in city.buildings) {
                val heightRatio = ((building.heightMeters - 10.0) / 55.0).coerceIn(0.0, 1.0).toFloat()
                val fill = if (isDaylight) {
                    lerpColor(MapBuildingLow, MapBuildingTall, heightRatio)
                } else {
                    lerpColor(Color(0xFF283548), Color(0xFF1E293B), heightRatio)
                }
                val stroke = if (isDaylight) MapBuildingStroke else Color(0xFF475569)
                drawPolygon(
                    building.polygon,
                    transform,
                    fillColor = fill,
                    strokeColor = stroke,
                    strokeWidth = 1.6f
                )
            }

            // 6. Lush tree canopies on top of ground shadows
            for (tree in city.trees) {
                val centerPx = transform.toScreen(tree.center)
                val rPx = (tree.canopyRadiusMeters * pxPerMeter).toFloat().coerceAtLeast(3f)
                drawCircle(
                    color = if (isDaylight) MapTreeCanopy.copy(alpha = 0.68f) else Color(0xFF15803D).copy(alpha = 0.55f),
                    radius = rPx,
                    center = centerPx
                )
                drawCircle(
                    color = if (isDaylight) Color(0xFF4ADE80).copy(alpha = 0.35f) else Color(0xFF22C55E).copy(alpha = 0.18f),
                    radius = rPx * 0.58f,
                    center = Offset(centerPx.x - rPx * 0.16f, centerPx.y - rPx * 0.16f)
                )
            }

            // 7. Unselected comparison routes (subtle dashed hints for visual comparison)
            for (route in routes) {
                if (route.type == selectedRouteType) continue
                val color = when (route.type) {
                    RouteType.SHORTEST -> SunAmber.copy(alpha = 0.45f)
                    RouteType.BALANCED -> Color(0xFF0284C7).copy(alpha = 0.42f)
                    RouteType.SHADIEST -> ShadeTeal.copy(alpha = 0.42f)
                }
                val stroke = Stroke(
                    width = 5f,
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 10f), 0f)
                )
                val routePath = Path()
                route.segments.forEachIndexed { idx, seg ->
                    val s = transform.toScreen(seg.start)
                    val e = transform.toScreen(seg.end)
                    if (idx == 0) routePath.moveTo(s.x, s.y)
                    routePath.lineTo(e.x, e.y)
                }
                drawPath(routePath, color = color, style = stroke)
            }

            // 8. Selected route: soft white halo + per-segment shaded (teal) vs sunlit (coral/amber)
            val activeRoute = routes.find { it.type == selectedRouteType } ?: routes.firstOrNull()
            if (activeRoute != null) {
                for (seg in activeRoute.segments) {
                    val s = transform.toScreen(seg.start)
                    val e = transform.toScreen(seg.end)
                    drawLine(
                        color = Color.White.copy(alpha = if (isDaylight) 0.92f else 0.35f),
                        start = s,
                        end = e,
                        strokeWidth = 15f,
                        cap = StrokeCap.Round
                    )
                }
                for (seg in activeRoute.segments) {
                    val s = transform.toScreen(seg.start)
                    val e = transform.toScreen(seg.end)
                    val segColor = if (seg.isShaded) ShadeTealBright else SunCoral
                    drawLine(
                        color = segColor,
                        start = s,
                        end = e,
                        strokeWidth = 9.5f,
                        cap = StrokeCap.Round
                    )
                }
            }

            // 9. Landmark subtle labels
            val textColor = if (isDaylight) NightNavy.copy(alpha = 0.78f) else Color(0xFFE2E8F0)
            val haloColor = if (isDaylight) Color.White.copy(alpha = 0.90f) else NightNavy.copy(alpha = 0.85f)
            for (lm in city.landmarks) {
                val isEndpoint = lm.nodeId == originNodeId || lm.nodeId == destinationNodeId
                if (isEndpoint) continue
                val pos = transform.toScreen(lm.point)
                drawCircle(color = Color.White, radius = 5.5f, center = pos)
                drawCircle(color = ShadeTeal.copy(alpha = 0.8f), radius = 3.5f, center = pos)
                if (scale >= 0.95f) {
                    val nc = drawContext.canvas.nativeCanvas
                    subLabelPaint.color = haloColor.toArgb()
                    subLabelPaint.style = Paint.Style.STROKE
                    subLabelPaint.strokeWidth = 5f
                    nc.drawText(lm.name, pos.x, pos.y - 10f, subLabelPaint)
                    subLabelPaint.style = Paint.Style.FILL
                    subLabelPaint.color = textColor.toArgb()
                    nc.drawText(lm.name, pos.x, pos.y - 10f, subLabelPaint)
                }
            }

            // 10. Origin & Destination pins
            nodes[originNodeId]?.let { origin ->
                val pos = transform.toScreen(origin.point)
                drawCircle(color = Color.White, radius = 14f, center = pos)
                drawCircle(color = ShadeTeal, radius = 10f, center = pos)
                drawCircle(color = Color.White, radius = 4f, center = pos)
                drawPinLabel(drawContext.canvas.nativeCanvas, labelPaint, "START", pos.x, pos.y - 20f, ShadeTeal)
            }
            nodes[destinationNodeId]?.let { dest ->
                val pos = transform.toScreen(dest.point)
                drawCircle(color = Color.White, radius = 15f, center = pos)
                drawCircle(color = SunCoral, radius = 11f, center = pos)
                drawCircle(color = Color.White, radius = 4f, center = pos)
                drawPinLabel(drawContext.canvas.nativeCanvas, labelPaint, "END", pos.x, pos.y - 21f, SunCoral)
            }

            // 10b. Live GPS blue dot + accuracy halo
            userLocation?.let { fix ->
                val localPos = city.projection.toLocal(fix.coord)
                val screenPos = transform.toScreen(localPos)
                if (screenPos.x in -40f..(size.width + 40f) && screenPos.y in -40f..(size.height + 40f)) {
                    if (fix.accuracyMeters > 0f) {
                        val accPx = (fix.accuracyMeters * pxPerMeter).coerceIn(18f, 180f)
                        drawCircle(color = Color(0xFF2563EB).copy(alpha = 0.14f), radius = accPx, center = screenPos)
                        drawCircle(color = Color(0xFF2563EB).copy(alpha = 0.35f), radius = accPx, center = screenPos, style = Stroke(1.8f))
                    }
                    fix.bearingDeg?.let { brg ->
                        val rad = Math.toRadians(brg.toDouble())
                        val tip = Offset(
                            screenPos.x + (sin(rad) * 22.0).toFloat(),
                            screenPos.y - (cos(rad) * 22.0).toFloat()
                        )
                        drawLine(
                            color = Color(0xFF2563EB),
                            start = screenPos,
                            end = tip,
                            strokeWidth = 4.5f,
                            cap = StrokeCap.Round
                        )
                    }
                    drawCircle(color = Color.White, radius = 13f, center = screenPos)
                    drawCircle(color = Color(0xFF2563EB), radius = 9f, center = screenPos)
                }
            }

            // 11. Subtle sun ray indicator along top-left edge so users see sun origin immediately
            if (isDaylight) {
                val azRad = Math.toRadians(shadowScene.solar.azimuthDeg)
                val sunDirX = sin(azRad).toFloat()
                val sunDirY = -cos(azRad).toFloat() // screen y is inverted
                val compassCenter = Offset(size.width - 54f, size.height * 0.42f)
                val compassR = 26f
                drawCircle(color = Color.White.copy(alpha = 0.88f), radius = compassR, center = compassCenter)
                drawCircle(color = Color(0xFFE2E8F0), radius = compassR, center = compassCenter, style = Stroke(2f))
                val sunDot = Offset(
                    compassCenter.x + sunDirX * (compassR - 6f),
                    compassCenter.y + sunDirY * (compassR - 6f)
                )
                drawLine(
                    color = SunAmber.copy(alpha = 0.7f),
                    start = compassCenter,
                    end = sunDot,
                    strokeWidth = 3f,
                    cap = StrokeCap.Round
                )
                drawCircle(color = SunAmber, radius = 6.5f, center = sunDot)
                drawCircle(color = IndigoShadow.copy(alpha = 0.45f), radius = 3.5f, center = compassCenter)
            }
        }
    }
}

private fun drawPinLabel(
    canvas: android.graphics.Canvas,
    paint: Paint,
    text: String,
    x: Float,
    y: Float,
    color: Color
) {
    paint.style = Paint.Style.STROKE
    paint.strokeWidth = 6f
    paint.color = Color.White.toArgb()
    canvas.drawText(text, x, y, paint)
    paint.style = Paint.Style.FILL
    paint.color = color.toArgb()
    canvas.drawText(text, x, y, paint)
}

private fun DrawScope.drawPolygon(
    points: List<LocalPoint>,
    transform: MapTransform,
    fillColor: Color,
    strokeColor: Color? = null,
    strokeWidth: Float = 1f
) {
    if (points.size < 3) return
    val path = Path()
    points.forEachIndexed { idx, pt ->
        val s = transform.toScreen(pt)
        if (idx == 0) path.moveTo(s.x, s.y) else path.lineTo(s.x, s.y)
    }
    path.close()
    drawPath(path, color = fillColor)
    if (strokeColor != null) {
        drawPath(path, color = strokeColor, style = Stroke(width = strokeWidth))
    }
}

private fun lerpColor(start: Color, end: Color, fraction: Float): Color {
    val t = fraction.coerceIn(0f, 1f)
    return Color(
        red = start.red + (end.red - start.red) * t,
        green = start.green + (end.green - start.green) * t,
        blue = start.blue + (end.blue - start.blue) * t,
        alpha = start.alpha + (end.alpha - start.alpha) * t
    )
}

private data class WorldBounds(val minX: Double, val minY: Double, val maxX: Double, val maxY: Double) {
    val width: Double get() = (maxX - minX).coerceAtLeast(50.0)
    val height: Double get() = (maxY - minY).coerceAtLeast(50.0)
    val centerX: Double get() = (minX + maxX) * 0.5
    val centerY: Double get() = (minY + maxY) * 0.5
}

private fun computeWorldBounds(city: CityDataset): WorldBounds {
    val pts = city.graph.nodes.values.map { it.point }
    if (pts.isEmpty()) return WorldBounds(0.0, 0.0, city.widthMeters, city.heightMeters)
    var minX = pts.minOf { it.x } - 75.0
    var maxX = pts.maxOf { it.x } + 75.0
    var minY = pts.minOf { it.y } - 90.0
    var maxY = pts.maxOf { it.y } + 75.0
    if (city.waterAreas.isNotEmpty()) {
        minY = min(minY, 0.0)
    }
    return WorldBounds(minX, minY, maxX, maxY)
}

private class MapTransform(
    val centerX: Double,
    val centerY: Double,
    val screenCenterX: Float,
    val screenCenterY: Float,
    val pxPerMeter: Float
) {
    fun toScreen(point: LocalPoint): Offset = Offset(
        x = screenCenterX + ((point.x - centerX) * pxPerMeter).toFloat(),
        y = screenCenterY - ((point.y - centerY) * pxPerMeter).toFloat()
    )

    fun toWorld(screen: Offset): LocalPoint = LocalPoint(
        x = centerX + (screen.x - screenCenterX) / pxPerMeter,
        y = centerY - (screen.y - screenCenterY) / pxPerMeter
    )

    companion object {
        fun fit(bounds: WorldBounds, size: IntSize, scale: Float, pan: Offset): MapTransform {
            val usableW = size.width * 0.94f
            // Reserve extra vertical breathing room for top header & bottom comparison sheet
            val usableH = size.height * 0.50f
            val basePxPerMeter = min(usableW / bounds.width.toFloat(), usableH / bounds.height.toFloat())
            val effectivePx = basePxPerMeter * scale
            // Shift center slightly upward so routes sit cleanly between top bar and bottom card
            val centerOffsetY = -size.height * 0.085f
            return MapTransform(
                centerX = bounds.centerX,
                centerY = bounds.centerY,
                screenCenterX = size.width / 2f + pan.x,
                screenCenterY = size.height / 2f + centerOffsetY + pan.y,
                pxPerMeter = effectivePx
            )
        }
    }
}
