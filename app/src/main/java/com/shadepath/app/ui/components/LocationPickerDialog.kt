package com.shadepath.app.ui.components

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
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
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
import com.shadepath.app.model.Landmark
import com.shadepath.app.model.LatLng
import com.shadepath.app.model.MapTapTarget
import com.shadepath.app.ui.theme.BorderSlate
import com.shadepath.app.ui.theme.MutedSlate
import com.shadepath.app.ui.theme.NightNavy
import com.shadepath.app.ui.theme.ShadeTeal
import com.shadepath.app.ui.theme.SunCoral

@Composable
fun LocationPickerDialog(
    target: MapTapTarget,
    areaName: String,
    landmarks: List<Landmark>,
    searchResults: List<OverpassRepository.PlaceResult>,
    isSearching: Boolean,
    onSelectLandmark: (Landmark) -> Unit,
    onUseCurrentLocation: () -> Unit,
    onPickOnMap: () -> Unit,
    onSearchOsmPlace: (String) -> Unit,
    onLoadOsmLocation: (LatLng, String) -> Unit,
    onDismiss: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    val title = if (target == MapTapTarget.ORIGIN) "Choose Starting Point" else "Choose Destination"
    val accent = if (target == MapTapTarget.ORIGIN) ShadeTeal else SunCoral

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = Color.White,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(18.dp)) {
                Text(title, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, color = NightNavy)
                Spacer(Modifier.height(10.dp))

                Button(
                    onClick = onUseCurrentLocation,
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB)),
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MyLocation,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Use my current location (GPS)", color = Color.White, fontWeight = FontWeight.SemiBold)
                }

                Spacer(Modifier.height(8.dp))

                OutlinedButton(
                    onClick = onPickOnMap,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.TouchApp,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Tap directly on the map", color = NightNavy, fontWeight = FontWeight.SemiBold)
                }

                Spacer(Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = { Text("Jump to Tokyo place…", fontSize = 12.5.sp) },
                        singleLine = true,
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp)
                    )
                    Button(
                        onClick = { onSearchOsmPlace(query) },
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
                        modifier = Modifier
                            .size(22.dp)
                            .align(Alignment.CenterHorizontally)
                    )
                }

                if (searchResults.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Tokyo Search Results (load area):",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MutedSlate
                    )
                    LazyColumn(modifier = Modifier.heightIn(max = 160.dp)) {
                        items(searchResults) { res ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onLoadOsmLocation(res.coord, res.shortName)
                                        onDismiss()
                                    }
                                    .padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Rounded.Place, contentDescription = null, tint = ShadeTeal, modifier = Modifier.size(17.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    res.displayName,
                                    fontSize = 12.sp,
                                    color = NightNavy,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            HorizontalDivider(color = BorderSlate)
                        }
                    }
                }

                if (landmarks.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "Places in $areaName",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = MutedSlate
                    )
                    Spacer(Modifier.height(4.dp))
                    LazyColumn(modifier = Modifier.heightIn(max = 260.dp)) {
                        items(landmarks, key = { it.id }) { lm ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onSelectLandmark(lm) }
                                    .padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Place,
                                    contentDescription = null,
                                    tint = accent,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        lm.name,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = NightNavy,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(lm.subtitle, fontSize = 10.5.sp, color = MutedSlate)
                                }
                                Text(lm.category, fontSize = 10.sp, color = MutedSlate)
                            }
                            HorizontalDivider(color = BorderSlate.copy(alpha = 0.7f))
                        }
                    }
                }
            }
        }
    }
}
