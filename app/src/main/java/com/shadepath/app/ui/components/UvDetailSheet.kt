package com.shadepath.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shadepath.app.model.ComputedRoute
import com.shadepath.app.model.ShadeSource
import com.shadepath.app.model.SolarPosition
import com.shadepath.app.ui.theme.BorderSlate
import com.shadepath.app.ui.theme.IndigoShadow
import com.shadepath.app.ui.theme.MapArcadeFill
import com.shadepath.app.ui.theme.MutedSlate
import com.shadepath.app.ui.theme.NightNavy
import com.shadepath.app.ui.theme.ShadeTeal
import com.shadepath.app.ui.theme.ShadeTealContainer
import com.shadepath.app.ui.theme.SunCoral
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UvDetailSheet(
    route: ComputedRoute,
    shortestRoute: ComputedRoute?,
    solar: SolarPosition,
    onDismiss: () -> Unit
) {
    val uv = route.uvAssessment
    val totalDist = route.totalDistanceMeters.coerceAtLeast(1.0)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = Color.White,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "${route.type.label} Route · UV & Heat",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = NightNavy
                    )
                    Text(
                        text = "${route.totalDistanceMeters.roundToInt()} m · ${route.walkingMinutes.roundToInt().coerceAtLeast(1)} min walk · ${route.shadePercent}% shaded",
                        fontSize = 12.5.sp,
                        color = MutedSlate
                    )
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = ShadeTealContainer
                ) {
                    Text(
                        text = uv.level.label,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = ShadeTeal,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }

            Spacer(Modifier.height(16.dp))

            // 3 metric tiles
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                MetricTile(
                    title = "Ambient UV",
                    value = "%.1f".format(uv.ambientUvIndex),
                    subtitle = "Clear sky",
                    modifier = Modifier.weight(1f)
                )
                MetricTile(
                    title = "Route Eff. UV",
                    value = "%.1f".format(uv.effectiveUvIndex),
                    subtitle = if (uv.uvReductionPercentVsShortest > 0) "−${uv.uvReductionPercentVsShortest}% vs short" else uv.heatComfortLabel,
                    highlight = uv.uvReductionPercentVsShortest >= 15,
                    modifier = Modifier.weight(1f)
                )
                MetricTile(
                    title = "Eq. Sun Time",
                    value = "${"%.1f".format(uv.equivalentDirectSunMinutes)}m",
                    subtitle = "at UV-8",
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(Modifier.height(18.dp))

            Text(
                text = "Shade Source Breakdown",
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = NightNavy
            )
            Spacer(Modifier.height(8.dp))

            val orderedSources = listOf(
                Triple(ShadeSource.COVERED_WALKWAY, "Covered Arcade", ShadeTeal),
                Triple(ShadeSource.BUILDING_SHADOW, "Building Shadows", IndigoShadow.copy(alpha = 0.72f)),
                Triple(ShadeSource.TREE_CANOPY, "Tree Canopy", Color(0xFF16A34A)),
                Triple(ShadeSource.PARK_SHADE, "Park Shade", Color(0xFF4ADE80)),
                Triple(ShadeSource.NIGHT, "Nighttime", Color(0xFF334155)),
                Triple(ShadeSource.SUNLIT, "Direct Sun", SunCoral)
            ).filter { (route.sourceBreakdown[it.first] ?: 0.0) > 1.0 }

            // Stacked horizontal bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(14.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .background(Color(0xFFF1F5F9))
            ) {
                orderedSources.forEach { (src, _, color) ->
                    val frac = ((route.sourceBreakdown[src] ?: 0.0) / totalDist).toFloat().coerceAtLeast(0.01f)
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .weight(frac)
                            .background(color)
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            orderedSources.forEach { (src, label, color) ->
                val meters = route.sourceBreakdown[src] ?: 0.0
                val pct = ((meters / totalDist) * 100.0).roundToInt()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(color)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(label, fontSize = 12.5.sp, color = NightNavy)
                    }
                    Text(
                        text = "${meters.roundToInt()} m ($pct%)",
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MutedSlate
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            // Recommendation banner
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = ShadeTealContainer.copy(alpha = 0.55f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Shield,
                        contentDescription = null,
                        tint = ShadeTeal,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "Sun Protection Tip",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = ShadeTeal
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = uv.recommendation,
                            fontSize = 12.5.sp,
                            color = NightNavy
                        )
                        if (shortestRoute != null && route.type != shortestRoute.type && route.shadePercent > shortestRoute.shadePercent) {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "Gains +${route.shadePercent - shortestRoute.shadePercent}% shade coverage vs Shortest for +${"%.1f".format(route.extraMinutesVsShortest)} min.",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = ShadeTeal
                            )
                        }
                    }
                }
            }

            if (solar.isDaylight) {
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.WbSunny,
                        contentDescription = null,
                        tint = Color(0xFFD97706),
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Solar window: Sunrise ${formatClock(solar.sunriseMinutes)} · Sunset ${formatClock(solar.sunsetMinutes)} · Clear-sky model estimate",
                        fontSize = 10.5.sp,
                        color = MutedSlate
                    )
                }
            }
        }
    }
}

@Composable
private fun MetricTile(
    title: String,
    value: String,
    subtitle: String,
    highlight: Boolean = false,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = if (highlight) ShadeTealContainer.copy(alpha = 0.65f) else Color(0xFFF8FAFC),
        border = androidx.compose.foundation.BorderStroke(1.dp, if (highlight) MapArcadeFill else BorderSlate)
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Text(title, fontSize = 10.5.sp, color = MutedSlate, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(2.dp))
            Text(
                text = value,
                fontSize = 19.sp,
                fontWeight = FontWeight.ExtraBold,
                color = if (highlight) ShadeTeal else NightNavy
            )
            Text(subtitle, fontSize = 10.sp, color = if (highlight) ShadeTeal else MutedSlate, maxLines = 1)
        }
    }
}
