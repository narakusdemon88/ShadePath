package com.shadepath.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DirectionsWalk
import androidx.compose.material.icons.rounded.Forest
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shadepath.app.model.ComputedRoute
import com.shadepath.app.model.RouteType
import com.shadepath.app.ui.theme.BorderSlate
import com.shadepath.app.ui.theme.MutedSlate
import com.shadepath.app.ui.theme.NightNavy
import com.shadepath.app.ui.theme.ShadeTeal
import com.shadepath.app.ui.theme.ShadeTealBright
import com.shadepath.app.ui.theme.ShadeTealContainer
import com.shadepath.app.ui.theme.SunAmber
import com.shadepath.app.ui.theme.SunContainer
import com.shadepath.app.ui.theme.SunCoral
import kotlin.math.roundToInt

/**
 * Side-by-side comparison strip for Shortest, Balanced, and Shadiest walking routes.
 */
@Composable
fun RouteComparisonCards(
    routes: List<ComputedRoute>,
    selectedRouteType: RouteType,
    onSelectRoute: (RouteType) -> Unit,
    onOpenUvDetails: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            routes.forEach { route ->
                RouteCard(
                    route = route,
                    isSelected = route.type == selectedRouteType,
                    onClick = { onSelectRoute(route.type) },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        val selected = routes.find { it.type == selectedRouteType } ?: routes.firstOrNull()
        if (selected != null) {
            Spacer(Modifier.height(8.dp))
            // Compact summary bar highlighting UV savings & heat comfort, tappable for full sheet
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (selected.uvAssessment.uvReductionPercentVsShortest >= 15) {
                    ShadeTealContainer.copy(alpha = 0.7f)
                } else {
                    Color(0xFFF1F5F9)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onOpenUvDetails)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Shield,
                            contentDescription = null,
                            tint = if (selected.uvAssessment.uvReductionPercentVsShortest >= 15) ShadeTeal else SunCoral,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        val detailText = when {
                            selected.uvAssessment.ambientUvIndex < 0.2 ->
                                "Night walk · Zero UV exposure"
                            selected.uvAssessment.uvReductionPercentVsShortest > 0 ->
                                "−${selected.uvAssessment.uvReductionPercentVsShortest}% UV vs Shortest · ${selected.uvAssessment.heatComfortLabel}"
                            else ->
                                "Eff. UV ${"%.1f".format(selected.uvAssessment.effectiveUvIndex)} · ${selected.uvAssessment.heatComfortLabel}"
                        }
                        Text(
                            text = detailText,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = NightNavy,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "UV Details ›",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = ShadeTeal
                    )
                }
            }
        }
    }
}

@Composable
private fun RouteCard(
    route: ComputedRoute,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = when (route.type) {
        RouteType.SHORTEST -> SunAmber
        RouteType.BALANCED -> Color(0xFF0284C7)
        RouteType.SHADIEST -> ShadeTeal
    }
    val bgColor by animateColorAsState(
        if (isSelected) {
            when (route.type) {
                RouteType.SHORTEST -> SunContainer.copy(alpha = 0.58f)
                RouteType.BALANCED -> Color(0xFFE0F2FE).copy(alpha = 0.72f)
                RouteType.SHADIEST -> ShadeTealContainer.copy(alpha = 0.78f)
            }
        } else {
            Color(0xFFF8FAFC)
        },
        label = "cardBg"
    )
    val icon = when (route.type) {
        RouteType.SHORTEST -> Icons.Rounded.DirectionsWalk
        RouteType.BALANCED -> Icons.Rounded.Route
        RouteType.SHADIEST -> Icons.Rounded.Forest
    }

    Surface(
        modifier = modifier.clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = bgColor,
        border = BorderStroke(
            width = if (isSelected) 2.dp else 1.dp,
            color = if (isSelected) accent else BorderSlate
        )
    ) {
        Column(modifier = Modifier.padding(horizontal = 9.dp, vertical = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = icon,
                    contentDescription = route.type.label,
                    tint = accent,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    text = route.type.label,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = NightNavy,
                    maxLines = 1
                )
            }

            Spacer(Modifier.height(4.dp))

            // Primary metric: Shade %
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    text = "${route.shadePercent}%",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = if (route.shadePercent >= 60) ShadeTeal else NightNavy
                )
                Spacer(Modifier.width(3.dp))
                Text(
                    text = "shade",
                    fontSize = 10.sp,
                    color = MutedSlate,
                    modifier = Modifier.padding(bottom = 2.dp)
                )
            }

            Spacer(Modifier.height(4.dp))

            // Thin shaded vs sunlit proportion bar
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(5.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(SunCoral.copy(alpha = 0.72f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth((route.shadePercent / 100f).coerceIn(0f, 1f))
                        .background(ShadeTealBright)
                )
            }

            Spacer(Modifier.height(5.dp))

            val distText = "${route.totalDistanceMeters.roundToInt()} m"
            val minText = "${route.walkingMinutes.roundToInt().coerceAtLeast(1)} min"
            Text(
                text = "$minText · $distText",
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = NightNavy
            )
            val deltaText = if (route.extraMinutesVsShortest >= 0.4) {
                "+${"%.1f".format(route.extraMinutesVsShortest)} min"
            } else {
                "Fastest"
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = deltaText,
                    fontSize = 10.sp,
                    color = MutedSlate
                )
                if (route.uvAssessment.ambientUvIndex >= 0.2) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.WbSunny,
                            contentDescription = null,
                            tint = SunCoral,
                            modifier = Modifier.size(10.dp)
                        )
                        Spacer(Modifier.width(2.dp))
                        Text(
                            text = "${"%.1f".format(route.uvAssessment.effectiveUvIndex)}",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = NightNavy
                        )
                    }
                }
            }
        }
    }
}
