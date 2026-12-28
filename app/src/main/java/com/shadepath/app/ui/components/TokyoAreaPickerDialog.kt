package com.shadepath.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.LocationCity
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.shadepath.app.data.OverpassRepository
import com.shadepath.app.data.TokyoRegion
import com.shadepath.app.model.LatLng
import com.shadepath.app.ui.theme.BorderSlate
import com.shadepath.app.ui.theme.MutedSlate
import com.shadepath.app.ui.theme.NightNavy
import com.shadepath.app.ui.theme.ShadeTeal
import com.shadepath.app.ui.theme.ShadeTealContainer

/**
 * Area selector scoped to Tokyo & its western suburbs, with Fuchu City highlighted first
 * plus Tokyo-bounded Nominatim place search.
 */
@Composable
fun TokyoAreaPickerDialog(
    activePresetId: String,
    searchResults: List<OverpassRepository.PlaceResult>,
    isSearching: Boolean,
    onSelectPreset: (TokyoRegion.AreaPreset) -> Unit,
    onSearchPlace: (String) -> Unit,
    onSelectSearchResult: (LatLng, String) -> Unit,
    onDismiss: () -> Unit
) {
    var query by remember { mutableStateOf("") }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = Color.White,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(18.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.LocationCity,
                        contentDescription = null,
                        tint = ShadeTeal,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Column {
                        Text(
                            text = "Tokyo & Suburbs",
                            fontSize = 17.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = NightNavy
                        )
                        Text(
                            text = "Real OpenStreetMap data · Cached for offline use",
                            fontSize = 11.sp,
                            color = MutedSlate
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))

                // Tokyo-bounded place search
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = { Text("Search Fuchu or Tokyo…", fontSize = 12.5.sp) },
                        singleLine = true,
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp)
                    )
                    Button(
                        onClick = { onSearchPlace(query) },
                        colors = ButtonDefaults.buttonColors(containerColor = ShadeTeal),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("Find", fontSize = 12.5.sp)
                    }
                }

                if (isSearching) {
                    Spacer(Modifier.height(10.dp))
                    CircularProgressIndicator(
                        color = ShadeTeal,
                        strokeWidth = 2.5.dp,
                        modifier = Modifier
                            .size(22.dp)
                            .align(Alignment.CenterHorizontally)
                    )
                }

                if (searchResults.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Search Results (Tokyo)",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = ShadeTeal
                    )
                    LazyColumn(modifier = Modifier.heightIn(max = 150.dp)) {
                        items(searchResults) { res ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onSelectSearchResult(res.coord, res.shortName)
                                        onDismiss()
                                    }
                                    .padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Rounded.Place, contentDescription = null, tint = ShadeTeal, modifier = Modifier.size(17.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = res.displayName,
                                    fontSize = 12.sp,
                                    color = NightNavy,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            HorizontalDivider(color = BorderSlate.copy(alpha = 0.7f))
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))

                LazyColumn(modifier = Modifier.heightIn(max = 360.dp)) {
                    TokyoRegion.Group.entries.forEach { group ->
                        val itemsInGroup = TokyoRegion.PRESETS.filter { it.group == group }
                        item(key = "hdr_${group.name}") {
                            Text(
                                text = group.label,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = if (group == TokyoRegion.Group.FUCHU) ShadeTeal else MutedSlate,
                                modifier = Modifier.padding(top = 8.dp, bottom = 4.dp)
                            )
                        }
                        items(itemsInGroup, key = { it.id }) { preset ->
                            val selected = preset.id == activePresetId
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (selected) ShadeTealContainer.copy(alpha = 0.65f) else Color.Transparent,
                                border = if (selected) BorderStroke(1.dp, ShadeTeal.copy(alpha = 0.5f)) else null,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onSelectPreset(preset) }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(
                                                text = preset.name,
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = NightNavy
                                            )
                                            Spacer(Modifier.width(6.dp))
                                            Text(
                                                text = preset.japaneseName,
                                                fontSize = 11.sp,
                                                color = MutedSlate
                                            )
                                        }
                                        Text(
                                            text = preset.subtitle,
                                            fontSize = 10.5.sp,
                                            color = MutedSlate
                                        )
                                    }
                                    if (selected) {
                                        Icon(
                                            imageVector = Icons.Rounded.CheckCircle,
                                            contentDescription = "Selected",
                                            tint = ShadeTeal,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
