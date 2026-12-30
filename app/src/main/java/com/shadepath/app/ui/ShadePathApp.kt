package com.shadepath.app.ui

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.GpsFixed
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.viewmodel.compose.viewModel
import com.shadepath.app.model.LatLng
import com.shadepath.app.model.MapMode
import com.shadepath.app.model.MapTapTarget
import com.shadepath.app.ui.components.InteractiveShadeMap
import com.shadepath.app.ui.components.LocationPickerDialog
import com.shadepath.app.ui.components.OsmLiveMapView
import com.shadepath.app.ui.components.RouteComparisonCards
import com.shadepath.app.ui.components.SunStatusHeader
import com.shadepath.app.ui.components.TimeDateControlBar
import com.shadepath.app.ui.components.TokyoAreaPickerDialog
import com.shadepath.app.ui.components.UvDetailSheet
import com.shadepath.app.ui.theme.BorderSlate
import com.shadepath.app.ui.theme.IndigoShadow
import com.shadepath.app.ui.theme.MapArcadeFill
import com.shadepath.app.ui.theme.MutedSlate
import com.shadepath.app.ui.theme.NightNavy
import com.shadepath.app.ui.theme.ShadeTeal
import com.shadepath.app.ui.theme.ShadeTealBright
import com.shadepath.app.ui.theme.SunCoral
import kotlin.math.hypot

@Composable
fun ShadePathApp(viewModel: ShadePathViewModel = viewModel()) {
    val state by viewModel.uiState.collectAsState()
    var viewportCenter by remember { mutableStateOf(state.osmCenter) }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        val granted = (result[Manifest.permission.ACCESS_FINE_LOCATION] == true) ||
            (result[Manifest.permission.ACCESS_COARSE_LOCATION] == true)
        viewModel.onLocationPermissionResult(granted)
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> viewModel.pauseLocationUpdates()
                Lifecycle.Event.ON_RESUME -> viewModel.resumeLocationUpdatesIfTracking()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val requestMyLocation: () -> Unit = {
        viewModel.onMyLocationButtonClick()
        if (!viewModel.hasLocationPermission()) {
            locationPermissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        }
    }

    val pannedAwayFromLoaded = remember(viewportCenter, state.activeCity.origin) {
        val dLat = viewportCenter.lat - state.activeCity.origin.lat
        val dLon = viewportCenter.lon - state.activeCity.origin.lon
        hypot(dLat * 111_320.0, dLon * 90_500.0) > 220.0
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // 1. Primary map: real OpenStreetMap tiles for Fuchu & Tokyo (with optional offline vector view)
        if (state.mapMode == MapMode.LIVE_OSM) {
            OsmLiveMapView(
                city = state.activeCity,
                targetCenter = state.osmCenter,
                cameraMoveVersion = state.cameraMoveVersion,
                shadowScene = state.shadowScene,
                routes = state.routes,
                selectedRouteType = state.selectedRouteType,
                originNodeId = state.originNodeId,
                destinationNodeId = state.destinationNodeId,
                userLocation = state.userLocation,
                onMapTap = viewModel::onOsmMapTap,
                onLongPressLoad = { coord ->
                    viewModel.loadLiveOsmArea(coord, "Tokyo Custom Spot", radiusMeters = 420.0, recenterCamera = true)
                },
                onViewportCenterChanged = { c -> viewportCenter = c },
                modifier = Modifier.fillMaxSize()
            )
        } else {
            InteractiveShadeMap(
                city = state.activeCity,
                shadowScene = state.shadowScene,
                routes = state.routes,
                selectedRouteType = state.selectedRouteType,
                originNodeId = state.originNodeId,
                destinationNodeId = state.destinationNodeId,
                userLocation = state.userLocation,
                onMapTap = viewModel::onMapTap,
                modifier = Modifier.fillMaxSize()
            )
        }

        // 2. Top floating solar header + Tokyo/Fuchu area selector + route endpoints
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 8.dp)
                .align(Alignment.TopCenter)
        ) {
            SunStatusHeader(
                cityName = state.activeCity.name,
                dataStatusSummary = state.dataStatusSummary,
                solar = state.solarPosition,
                originLabel = state.originLabel,
                destinationLabel = state.destinationLabel,
                onOriginClick = { viewModel.openLocationPicker(MapTapTarget.ORIGIN) },
                onDestinationClick = { viewModel.openLocationPicker(MapTapTarget.DESTINATION) },
                onSwapClick = viewModel::swapEndpoints,
                onOpenAreaPicker = { viewModel.setShowAreaPicker(true) },
                onToggleLegend = viewModel::toggleLegend
            )

            AnimatedVisibility(visible = state.mapTapTarget != MapTapTarget.NONE, enter = fadeIn(), exit = fadeOut()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = NightNavy.copy(alpha = 0.92f),
                    modifier = Modifier.padding(top = 8.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.TouchApp,
                            contentDescription = null,
                            tint = Color(0xFF5EEAD4),
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (state.mapTapTarget == MapTapTarget.ORIGIN) {
                                "Tap map to set starting point"
                            } else {
                                "Tap map to set destination"
                            },
                            fontSize = 12.sp,
                            color = Color.White,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            AnimatedVisibility(visible = state.showLegend, enter = fadeIn(), exit = fadeOut()) {
                MapLegendCard(modifier = Modifier.padding(top = 8.dp))
            }

            if (state.isLoadingOsm) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color.White.copy(alpha = 0.96f),
                    shadowElevation = 4.dp,
                    modifier = Modifier.padding(top = 8.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(
                            color = ShadeTeal,
                            strokeWidth = 2.5.dp,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Loading real OpenStreetMap data for ${state.activeCity.name.replace(" (Offline Preview)", "")}…",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = NightNavy
                        )
                    }
                }
            }

            state.osmError?.let { errorMsg ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFFFEF2F2),
                    border = BorderStroke(1.dp, Color(0xFFFECACA)),
                    modifier = Modifier.padding(top = 8.dp)
                ) {
                    Text(
                        text = errorMsg,
                        fontSize = 11.sp,
                        color = Color(0xFF991B1B),
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }

            state.locationStatusMessage?.let { gpsMsg ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFFEFF6FF),
                    border = BorderStroke(1.dp, Color(0xFFBFDBFE)),
                    modifier = Modifier
                        .padding(top = 8.dp)
                        .clickable { viewModel.dismissLocationMessage() }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (state.isWaitingForGpsFix) {
                            CircularProgressIndicator(
                                color = Color(0xFF2563EB),
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(13.dp)
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.GpsFixed,
                                contentDescription = null,
                                tint = Color(0xFF2563EB),
                                modifier = Modifier.size(14.dp)
                            )
                        }
                        Spacer(Modifier.width(7.dp))
                        Text(
                            text = gpsMsg,
                            fontSize = 11.sp,
                            color = Color(0xFF1E3A8A),
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Spacer(Modifier.width(6.dp))
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Dismiss",
                            tint = Color(0xFF1E3A8A).copy(alpha = 0.7f),
                            modifier = Modifier.size(13.dp)
                        )
                    }
                }
            }
        }

        // Right-edge compact map controls (My Location GPS / Refresh OSM / Toggle vector view)
        Column(
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 12.dp, bottom = 92.dp)
        ) {
            SmallFloatingActionButton(
                onClick = requestMyLocation,
                containerColor = if (state.isGpsOriginActive || state.isLocationTracking) {
                    Color(0xFF2563EB)
                } else {
                    Color.White
                },
                contentColor = if (state.isGpsOriginActive || state.isLocationTracking) {
                    Color.White
                } else {
                    Color(0xFF2563EB)
                }
            ) {
                if (state.isWaitingForGpsFix) {
                    CircularProgressIndicator(
                        color = if (state.isLocationTracking) Color.White else Color(0xFF2563EB),
                        strokeWidth = 2.2.dp,
                        modifier = Modifier.size(18.dp)
                    )
                } else {
                    Icon(Icons.Rounded.MyLocation, contentDescription = "My location (GPS)")
                }
            }
            SmallFloatingActionButton(
                onClick = viewModel::forceRefreshCurrentArea,
                containerColor = Color.White,
                contentColor = ShadeTeal
            ) {
                Icon(Icons.Rounded.Refresh, contentDescription = "Refresh live OSM data")
            }
            SmallFloatingActionButton(
                onClick = viewModel::toggleMapViewMode,
                containerColor = Color.White,
                contentColor = if (state.mapMode == MapMode.DEMO_CITY) ShadeTeal else NightNavy
            ) {
                Icon(Icons.Rounded.Layers, contentDescription = "Toggle map tiles vs vector view")
            }
        }

        AnimatedVisibility(
            visible = state.mapMode == MapMode.LIVE_OSM && pannedAwayFromLoaded && !state.isLoadingOsm,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 266.dp)
        ) {
            ExtendedFloatingActionButton(
                onClick = {
                    val target: LatLng = viewportCenter
                    viewModel.loadLiveOsmArea(
                        center = target,
                        label = "Tokyo Map Area",
                        radiusMeters = 430.0,
                        forceRefresh = false,
                        recenterCamera = false
                    )
                },
                containerColor = ShadeTeal,
                contentColor = Color.White,
                icon = { Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp)) },
                text = { Text("Load shade data here", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
            )
        }

        // 3. Bottom floating route comparison & time-of-day sheet
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            shape = RoundedCornerShape(24.dp),
            color = Color.White.copy(alpha = 0.97f),
            shadowElevation = 10.dp,
            border = BorderStroke(1.dp, BorderSlate.copy(alpha = 0.9f))
        ) {
            Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                RouteComparisonCards(
                    routes = state.routes,
                    selectedRouteType = state.selectedRouteType,
                    onSelectRoute = viewModel::selectRouteType,
                    onOpenUvDetails = { viewModel.setShowUvSheet(true) }
                )

                Spacer(Modifier.height(10.dp))

                TimeDateControlBar(
                    selectedDate = state.selectedDate,
                    minutesOfDay = state.minutesOfDay,
                    isAnimating = state.isAnimatingSun,
                    onMinutesChange = viewModel::setMinutesOfDay,
                    onDateChange = viewModel::setDate,
                    onTogglePlay = viewModel::toggleSunAnimation,
                    onResetNow = viewModel::setNow
                )
            }
        }

        // 4. UV & Heat Breakdown modal bottom sheet
        val selectedRoute = state.selectedRoute
        if (state.showUvSheet && selectedRoute != null) {
            UvDetailSheet(
                route = selectedRoute,
                shortestRoute = state.shortestRoute,
                solar = state.solarPosition,
                onDismiss = { viewModel.setShowUvSheet(false) }
            )
        }

        // 5. Landmark / Tokyo search location picker dialog
        if (state.showLocationPickerFor != MapTapTarget.NONE) {
            val pickerTarget = state.showLocationPickerFor
            LocationPickerDialog(
                target = pickerTarget,
                areaName = state.activeCity.name.replace(" (Offline Preview)", ""),
                landmarks = state.activeCity.landmarks,
                searchResults = state.osmSearchResults,
                isSearching = state.isSearchingPlace,
                onSelectLandmark = { lm ->
                    if (pickerTarget == MapTapTarget.ORIGIN) {
                        viewModel.setOriginNode(lm.nodeId)
                    } else {
                        viewModel.setDestinationNode(lm.nodeId)
                    }
                },
                onUseCurrentLocation = {
                    viewModel.useCurrentLocationAs(pickerTarget)
                    if (!viewModel.hasLocationPermission()) {
                        locationPermissionLauncher.launch(
                            arrayOf(
                                Manifest.permission.ACCESS_FINE_LOCATION,
                                Manifest.permission.ACCESS_COARSE_LOCATION
                            )
                        )
                    }
                },
                onPickOnMap = { viewModel.startMapTapSelection(pickerTarget) },
                onSearchOsmPlace = viewModel::searchPlace,
                onLoadOsmLocation = { coord, name ->
                    viewModel.clearOsmSearch()
                    viewModel.loadLiveOsmArea(coord, name, radiusMeters = 430.0, recenterCamera = true)
                },
                onDismiss = viewModel::closeLocationPicker
            )
        }

        // 6. Tokyo & Fuchu Area Switcher dialog
        if (state.showAreaPicker) {
            TokyoAreaPickerDialog(
                activePresetId = state.activeAreaPresetId,
                searchResults = state.osmSearchResults,
                isSearching = state.isSearchingPlace,
                onSelectPreset = { preset -> viewModel.selectAreaPreset(preset) },
                onSearchPlace = viewModel::searchPlace,
                onSelectSearchResult = { coord, name ->
                    viewModel.clearOsmSearch()
                    viewModel.loadLiveOsmArea(coord, name, radiusMeters = 430.0, recenterCamera = true)
                },
                onDismiss = { viewModel.setShowAreaPicker(false) }
            )
        }
    }
}

@Composable
private fun MapLegendCard(modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = Color.White.copy(alpha = 0.95f),
        shadowElevation = 4.dp,
        border = BorderStroke(1.dp, BorderSlate)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Text("Map Legend", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = NightNavy)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                LegendItem(ShadeTealBright, "Shaded path")
                LegendItem(SunCoral, "Sunlit path")
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                LegendItem(IndigoShadow.copy(alpha = 0.35f), "Cast shadow")
                LegendItem(MapArcadeFill, "Covered / roof")
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                LegendItem(Color(0xFF16A34A).copy(alpha = 0.45f), "Park / shrine grove")
            }
            Text(
                text = "Tap map to route · Long-press anywhere in Tokyo to load",
                fontSize = 10.sp,
                color = MutedSlate
            )
        }
    }
}

@Composable
private fun LegendItem(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(color)
        )
        Spacer(Modifier.width(5.dp))
        Text(label, fontSize = 11.sp, color = NightNavy)
    }
}
