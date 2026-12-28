package com.shadepath.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LocationCity
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shadepath.app.model.SolarPosition
import com.shadepath.app.ui.theme.BorderSlate
import com.shadepath.app.ui.theme.MutedSlate
import com.shadepath.app.ui.theme.NightNavy
import com.shadepath.app.ui.theme.ShadeTeal
import com.shadepath.app.ui.theme.ShadeTealContainer
import com.shadepath.app.ui.theme.SunAmber
import com.shadepath.app.ui.theme.SunCoral
import com.shadepath.app.ui.theme.UvExtremePurple
import com.shadepath.app.ui.theme.UvHighOrange
import com.shadepath.app.ui.theme.UvLowGreen
import com.shadepath.app.ui.theme.UvModerateYellow
import com.shadepath.app.ui.theme.UvVeryHighRed
import kotlin.math.roundToInt

@Composable
fun SunStatusHeader(
    cityName: String,
    dataStatusSummary: String,
    solar: SolarPosition,
    originLabel: String,
    destinationLabel: String,
    onOriginClick: () -> Unit,
    onDestinationClick: () -> Unit,
    onSwapClick: () -> Unit,
    onOpenAreaPicker: () -> Unit,
    onToggleLegend: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = Color.White.copy(alpha = 0.96f),
        shadowElevation = 6.dp,
        border = BorderStroke(1.dp, BorderSlate.copy(alpha = 0.8f))
    ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(if (solar.isDaylight) Color(0xFFFEF3C7) else Color(0xFF1E293B)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (solar.isDaylight) Icons.Rounded.WbSunny else Icons.Rounded.DarkMode,
                            contentDescription = null,
                            tint = if (solar.isDaylight) SunAmber else Color(0xFFE2E8F0),
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "ShadePath",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 15.sp
                                ),
                                color = NightNavy
                            )
                            Spacer(Modifier.width(6.dp))
                            UvChip(uvIndex = solar.clearSkyUvIndex, isDaylight = solar.isDaylight)
                        }
                        val sunSummary = if (solar.isDaylight) {
                            "Sun ${solar.elevationDeg.roundToInt()}° ${compassBearing(solar.azimuthDeg)} · $dataStatusSummary"
                        } else {
                            "After sunset · $dataStatusSummary"
                        }
                        Text(
                            text = sunSummary,
                            fontSize = 10.5.sp,
                            color = MutedSlate,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    // Prominent Tokyo/Fuchu Area Switcher chip
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = ShadeTealContainer,
                        modifier = Modifier.clickable { onOpenAreaPicker() }
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 8.dp, end = 4.dp, top = 5.dp, bottom = 5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.LocationCity,
                                contentDescription = "Switch Tokyo area",
                                tint = ShadeTeal,
                                modifier = Modifier.size(13.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = cityName.replace(" (Offline Preview)", "").replace(" Station", ""),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = ShadeTeal,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Icon(
                                imageVector = Icons.Rounded.ArrowDropDown,
                                contentDescription = null,
                                tint = ShadeTeal,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                    IconButton(
                        onClick = onToggleLegend,
                        modifier = Modifier.size(30.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Info,
                            contentDescription = "Map Legend",
                            tint = MutedSlate,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color(0xFFF8FAFC),
                border = BorderStroke(1.dp, BorderSlate)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 10.dp, end = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        EndpointRow(
                            icon = Icons.Rounded.MyLocation,
                            iconTint = ShadeTeal,
                            prefix = "From",
                            value = originLabel,
                            onClick = onOriginClick
                        )
                        HorizontalDivider(color = BorderSlate.copy(alpha = 0.8f), thickness = 1.dp)
                        EndpointRow(
                            icon = Icons.Rounded.Place,
                            iconTint = SunCoral,
                            prefix = "To",
                            value = destinationLabel,
                            onClick = onDestinationClick
                        )
                    }
                    IconButton(onClick = onSwapClick) {
                        Icon(
                            imageVector = Icons.Rounded.SwapVert,
                            contentDescription = "Swap start and destination",
                            tint = ShadeTeal
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EndpointRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    iconTint: Color,
    prefix: String,
    value: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = prefix,
            tint = iconTint,
            modifier = Modifier.size(16.dp)
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = value,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            color = NightNavy,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun UvChip(uvIndex: Double, isDaylight: Boolean) {
    val bg = when {
        !isDaylight || uvIndex < 0.2 -> Color(0xFFE2E8F0)
        uvIndex < 3.0 -> UvLowGreen.copy(alpha = 0.14f)
        uvIndex < 6.0 -> UvModerateYellow.copy(alpha = 0.16f)
        uvIndex < 8.0 -> UvHighOrange.copy(alpha = 0.16f)
        uvIndex < 11.0 -> UvVeryHighRed.copy(alpha = 0.16f)
        else -> UvExtremePurple.copy(alpha = 0.16f)
    }
    val fg = when {
        !isDaylight || uvIndex < 0.2 -> MutedSlate
        uvIndex < 3.0 -> UvLowGreen
        uvIndex < 6.0 -> UvModerateYellow
        uvIndex < 8.0 -> UvHighOrange
        uvIndex < 11.0 -> UvVeryHighRed
        else -> UvExtremePurple
    }
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(bg)
            .padding(horizontal = 6.dp, vertical = 2.dp)
    ) {
        Text(
            text = if (!isDaylight) "UV 0" else "UV ${"%.1f".format(uvIndex)}",
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            color = fg
        )
    }
}

fun compassBearing(azimuthDeg: Double): String {
    val dirs = arrayOf("N", "NE", "E", "SE", "S", "SW", "W", "NW")
    val idx = (((azimuthDeg % 360.0) + 360.0) % 360.0 / 45.0).roundToInt() % 8
    return dirs[idx]
}
