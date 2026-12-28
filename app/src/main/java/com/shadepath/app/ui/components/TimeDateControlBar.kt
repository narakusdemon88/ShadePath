package com.shadepath.app.ui.components

import android.app.DatePickerDialog
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shadepath.app.ui.theme.BorderSlate
import com.shadepath.app.ui.theme.MutedSlate
import com.shadepath.app.ui.theme.NightNavy
import com.shadepath.app.ui.theme.ShadeTeal
import com.shadepath.app.ui.theme.ShadeTealContainer
import com.shadepath.app.ui.theme.SunAmber
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun TimeDateControlBar(
    selectedDate: LocalDate,
    minutesOfDay: Int,
    isAnimating: Boolean,
    onMinutesChange: (Int) -> Unit,
    onDateChange: (LocalDate) -> Unit,
    onTogglePlay: () -> Unit,
    onResetNow: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val dateFormatter = DateTimeFormatter.ofPattern("MMM d", Locale.getDefault())
    val year = selectedDate.year

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    shape = CircleShape,
                    color = if (isAnimating) SunAmber else ShadeTeal,
                    modifier = Modifier
                        .size(30.dp)
                        .clickable(onClick = onTogglePlay)
                ) {
                    Icon(
                        imageVector = if (isAnimating) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (isAnimating) "Pause sun animation" else "Animate sun path",
                        tint = Color.White,
                        modifier = Modifier.padding(5.dp)
                    )
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    text = formatClock(minutesOfDay),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = NightNavy
                )
            }

            // Quick date selector + seasonal presets
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                SeasonChip(
                    label = "Summer",
                    selected = selectedDate.monthValue in 6..8,
                    onClick = { onDateChange(LocalDate.of(year, 7, 15)) }
                )
                SeasonChip(
                    label = "Winter",
                    selected = selectedDate.monthValue == 12 || selectedDate.monthValue in 1..2,
                    onClick = { onDateChange(LocalDate.of(year, 12, 21)) }
                )
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = Color(0xFFF1F5F9),
                    border = BorderStroke(1.dp, BorderSlate),
                    modifier = Modifier.clickable {
                        DatePickerDialog(
                            context,
                            { _, y, m, d -> onDateChange(LocalDate.of(y, m + 1, d)) },
                            selectedDate.year,
                            selectedDate.monthValue - 1,
                            selectedDate.dayOfMonth
                        ).show()
                    }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CalendarMonth,
                            contentDescription = "Pick date",
                            tint = ShadeTeal,
                            modifier = Modifier.size(12.dp)
                        )
                        Spacer(Modifier.width(3.dp))
                        Text(
                            text = selectedDate.format(dateFormatter),
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = NightNavy
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = ShadeTealContainer.copy(alpha = 0.7f),
                    modifier = Modifier.clickable(onClick = onResetNow)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Schedule,
                            contentDescription = "Set to now",
                            tint = ShadeTeal,
                            modifier = Modifier.size(12.dp)
                        )
                        Spacer(Modifier.width(2.dp))
                        Text(
                            text = "Now",
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = ShadeTeal
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(2.dp))

        Slider(
            value = minutesOfDay.toFloat(),
            onValueChange = { onMinutesChange(it.toInt()) },
            valueRange = (5 * 60).toFloat()..(21 * 60).toFloat(),
            colors = SliderDefaults.colors(
                thumbColor = ShadeTeal,
                activeTrackColor = SunAmber,
                inactiveTrackColor = BorderSlate
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(26.dp)
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("5 AM", fontSize = 9.5.sp, color = MutedSlate)
            Text("9 AM", fontSize = 9.5.sp, color = MutedSlate)
            Text("1 PM", fontSize = 9.5.sp, color = MutedSlate)
            Text("5 PM", fontSize = 9.5.sp, color = MutedSlate)
            Text("9 PM", fontSize = 9.5.sp, color = MutedSlate)
        }
    }
}

@Composable
private fun SeasonChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = if (selected) NightNavy else Color(0xFFF1F5F9),
        modifier = Modifier.clickable(onClick = onClick)
    ) {
        Text(
            text = label,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (selected) Color.White else NightNavy,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)
        )
    }
}

fun formatClock(minutesOfDay: Int): String {
    val h24 = (minutesOfDay / 60).coerceIn(0, 23)
    val m = (minutesOfDay % 60).coerceIn(0, 59)
    val period = if (h24 >= 12) "PM" else "AM"
    val h12 = when {
        h24 == 0 -> 12
        h24 > 12 -> h24 - 12
        else -> h24
    }
    return "%d:%02d %s".format(h12, m, period)
}
