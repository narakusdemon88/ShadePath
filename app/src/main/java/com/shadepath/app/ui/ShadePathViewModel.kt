package com.shadepath.app.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.shadepath.app.data.OverpassRepository
import com.shadepath.app.data.SampleCityData
import com.shadepath.app.data.TokyoRegion
import com.shadepath.app.model.CityDataset
import com.shadepath.app.model.ComputedRoute
import com.shadepath.app.model.DataSourceKind
import com.shadepath.app.model.LatLng
import com.shadepath.app.model.LocalPoint
import com.shadepath.app.model.MapMode
import com.shadepath.app.model.MapTapTarget
import com.shadepath.app.model.RouteType
import com.shadepath.app.model.ShadowScene
import com.shadepath.app.model.SolarPosition
import com.shadepath.app.routing.ShadeRouter
import com.shadepath.app.solar.ShadowEngine
import com.shadepath.app.solar.SolarPositionCalculator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.LocalTime

data class ShadePathUiState(
    val mapMode: MapMode = MapMode.LIVE_OSM,
    val offlineFallback: CityDataset,
    val activeCity: CityDataset,
    val activeAreaPresetId: String = TokyoRegion.DEFAULT_PRESET.id,
    val activeRadiusMeters: Double = TokyoRegion.DEFAULT_PRESET.radiusMeters,
    val originNodeId: String,
    val destinationNodeId: String,
    val selectedDate: LocalDate,
    val minutesOfDay: Int,
    val isAnimatingSun: Boolean = false,
    val solarPosition: SolarPosition,
    val shadowScene: ShadowScene,
    val routes: List<ComputedRoute> = emptyList(),
    val selectedRouteType: RouteType = RouteType.SHADIEST,
    val mapTapTarget: MapTapTarget = MapTapTarget.NONE,
    val showUvSheet: Boolean = false,
    val showLegend: Boolean = false,
    val showLocationPickerFor: MapTapTarget = MapTapTarget.NONE,
    val showAreaPicker: Boolean = false,
    val isLoadingOsm: Boolean = false,
    val osmError: String? = null,
    val osmSearchResults: List<OverpassRepository.PlaceResult> = emptyList(),
    val isSearchingPlace: Boolean = false,
    val osmCenter: LatLng = TokyoRegion.DEFAULT_PRESET.center,
    /** Monotonically incremented whenever the map should programmatically recenter. */
    val cameraMoveVersion: Int = 0
) {
    val selectedRoute: ComputedRoute?
        get() = routes.find { it.type == selectedRouteType } ?: routes.firstOrNull()

    val shortestRoute: ComputedRoute?
        get() = routes.find { it.type == RouteType.SHORTEST } ?: routes.firstOrNull()

    val originLabel: String
        get() = activeCity.landmarks.find { it.nodeId == originNodeId }?.name ?: "Start Point"

    val destinationLabel: String
        get() = activeCity.landmarks.find { it.nodeId == destinationNodeId }?.name ?: "End Point"

    val dataStatusSummary: String
        get() = when (activeCity.dataSource) {
            DataSourceKind.LIVE_OSM -> "Live OSM · ${activeCity.buildings.size} bldgs"
            DataSourceKind.CACHED_OSM -> "Cached OSM · ${activeCity.buildings.size} bldgs"
            DataSourceKind.OFFLINE_PREVIEW -> "Offline Preview"
        }
}

class ShadePathViewModel(application: Application) : AndroidViewModel(application) {

    private val offlineFallback: CityDataset = SampleCityData.create()
    // Default to bright summer early-afternoon in Tokyo so shadows & UV benefits shine immediately
    private val initialDate: LocalDate = LocalDate.of(LocalDate.now().year, 7, 15)
    private val initialMinutes: Int = 14 * 60 + 15 // 2:15 PM JST

    private val initialSolar = SolarPositionCalculator.calculate(
        latitudeDeg = offlineFallback.origin.lat,
        longitudeDeg = offlineFallback.origin.lon,
        date = initialDate,
        minutesOfDay = initialMinutes,
        timezoneOffsetHours = TokyoRegion.TIMEZONE_OFFSET_HOURS
    )
    private val initialScene = ShadowEngine.buildShadowScene(offlineFallback, initialSolar)
    private val initialRoutes = ShadeRouter.computeComparisonRoutes(
        city = offlineFallback,
        scene = initialScene,
        originNodeId = offlineFallback.defaultOriginId,
        destinationNodeId = offlineFallback.defaultDestinationId
    )

    private val _uiState = MutableStateFlow(
        ShadePathUiState(
            mapMode = MapMode.LIVE_OSM,
            offlineFallback = offlineFallback,
            activeCity = offlineFallback,
            activeAreaPresetId = TokyoRegion.DEFAULT_PRESET.id,
            activeRadiusMeters = TokyoRegion.DEFAULT_PRESET.radiusMeters,
            originNodeId = offlineFallback.defaultOriginId,
            destinationNodeId = offlineFallback.defaultDestinationId,
            selectedDate = initialDate,
            minutesOfDay = initialMinutes,
            solarPosition = initialSolar,
            shadowScene = initialScene,
            routes = initialRoutes,
            selectedRouteType = RouteType.SHADIEST,
            osmCenter = TokyoRegion.DEFAULT_PRESET.center
        )
    )
    val uiState: StateFlow<ShadePathUiState> = _uiState.asStateFlow()

    private var animationJob: Job? = null
    private var recomputeJob: Job? = null
    private var loadJob: Job? = null

    init {
        OverpassRepository.initCache(application.filesDir)
        // Automatically load real OpenStreetMap data for Fuchu Station on launch (cached after first fetch)
        selectAreaPreset(TokyoRegion.DEFAULT_PRESET, forceRefresh = false)
    }

    fun setMinutesOfDay(minutes: Int) {
        val clamped = minutes.coerceIn(5 * 60, 21 * 60)
        _uiState.update { it.copy(minutesOfDay = clamped) }
        scheduleRecompute()
    }

    fun setDate(date: LocalDate) {
        _uiState.update { it.copy(selectedDate = date) }
        scheduleRecompute()
    }

    fun setNow() {
        stopAnimation()
        val now = LocalTime.now()
        _uiState.update {
            it.copy(
                selectedDate = LocalDate.now(),
                minutesOfDay = (now.hour * 60 + now.minute).coerceIn(5 * 60, 21 * 60)
            )
        }
        scheduleRecompute()
    }

    fun toggleSunAnimation() {
        if (_uiState.value.isAnimatingSun) {
            stopAnimation()
        } else {
            _uiState.update { it.copy(isAnimatingSun = true) }
            animationJob = viewModelScope.launch {
                while (true) {
                    val cur = _uiState.value.minutesOfDay
                    val next = if (cur >= 20 * 60 + 30) 6 * 60 else cur + 15
                    _uiState.update { it.copy(minutesOfDay = next) }
                    recomputeNow()
                    delay(130L)
                }
            }
        }
    }

    private fun stopAnimation() {
        animationJob?.cancel()
        animationJob = null
        _uiState.update { it.copy(isAnimatingSun = false) }
    }

    fun selectRouteType(type: RouteType) {
        _uiState.update { it.copy(selectedRouteType = type) }
    }

    fun swapEndpoints() {
        _uiState.update {
            it.copy(
                originNodeId = it.destinationNodeId,
                destinationNodeId = it.originNodeId
            )
        }
        scheduleRecompute()
    }

    fun setOriginNode(nodeId: String) {
        val state = _uiState.value
        val newDest = if (nodeId == state.destinationNodeId) state.originNodeId else state.destinationNodeId
        _uiState.update {
            it.copy(
                originNodeId = nodeId,
                destinationNodeId = newDest,
                mapTapTarget = MapTapTarget.NONE,
                showLocationPickerFor = MapTapTarget.NONE
            )
        }
        scheduleRecompute()
    }

    fun setDestinationNode(nodeId: String) {
        val state = _uiState.value
        val newOrigin = if (nodeId == state.originNodeId) state.destinationNodeId else state.originNodeId
        _uiState.update {
            it.copy(
                originNodeId = newOrigin,
                destinationNodeId = nodeId,
                mapTapTarget = MapTapTarget.NONE,
                showLocationPickerFor = MapTapTarget.NONE
            )
        }
        scheduleRecompute()
    }

    fun onMapTap(localPoint: LocalPoint) {
        val state = _uiState.value
        val nearest = ShadeRouter.findNearestNodeId(state.activeCity, localPoint) ?: return
        when (state.mapTapTarget) {
            MapTapTarget.ORIGIN -> setOriginNode(nearest)
            MapTapTarget.DESTINATION -> setDestinationNode(nearest)
            MapTapTarget.NONE -> {
                if (nearest != state.originNodeId) {
                    setDestinationNode(nearest)
                }
            }
        }
    }

    fun onOsmMapTap(coord: LatLng) {
        val state = _uiState.value
        val local = state.activeCity.projection.toLocal(coord)
        onMapTap(local)
    }

    fun openLocationPicker(target: MapTapTarget) {
        _uiState.update { it.copy(showLocationPickerFor = target) }
    }

    fun closeLocationPicker() {
        _uiState.update { it.copy(showLocationPickerFor = MapTapTarget.NONE) }
    }

    fun setShowAreaPicker(show: Boolean) {
        _uiState.update { it.copy(showAreaPicker = show) }
    }

    fun startMapTapSelection(target: MapTapTarget) {
        _uiState.update { it.copy(mapTapTarget = target, showLocationPickerFor = MapTapTarget.NONE) }
    }

    fun setShowUvSheet(show: Boolean) {
        _uiState.update { it.copy(showUvSheet = show) }
    }

    fun toggleLegend() {
        _uiState.update { it.copy(showLegend = !it.showLegend) }
    }

    /** Switches between real OpenStreetMap tiles (default) and lightweight offline vector preview. */
    fun toggleMapViewMode() {
        _uiState.update {
            it.copy(mapMode = if (it.mapMode == MapMode.LIVE_OSM) MapMode.DEMO_CITY else MapMode.LIVE_OSM)
        }
    }

    fun selectAreaPreset(preset: TokyoRegion.AreaPreset, forceRefresh: Boolean = false) {
        _uiState.update {
            it.copy(
                activeAreaPresetId = preset.id,
                activeRadiusMeters = preset.radiusMeters,
                showAreaPicker = false
            )
        }
        loadLiveOsmArea(
            center = preset.center,
            label = preset.name,
            radiusMeters = preset.radiusMeters,
            forceRefresh = forceRefresh,
            recenterCamera = true
        )
    }

    fun forceRefreshCurrentArea() {
        val state = _uiState.value
        loadLiveOsmArea(
            center = state.osmCenter,
            label = state.activeCity.name.replace(" (Offline Preview)", ""),
            radiusMeters = state.activeRadiusMeters,
            forceRefresh = true,
            recenterCamera = false
        )
    }

    fun loadLiveOsmArea(
        center: LatLng,
        label: String = "Tokyo Area",
        radiusMeters: Double = 440.0,
        forceRefresh: Boolean = false,
        recenterCamera: Boolean = true
    ) {
        if (!TokyoRegion.isInsideTokyoRegion(center)) {
            _uiState.update {
                it.copy(osmError = "Please stay inside Tokyo & Tama suburbs (centered on Fuchu).")
            }
            return
        }

        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoadingOsm = true,
                    osmError = null,
                    osmCenter = center,
                    activeRadiusMeters = radiusMeters,
                    cameraMoveVersion = if (recenterCamera) it.cameraMoveVersion + 1 else it.cameraMoveVersion
                )
            }
            val result = OverpassRepository.fetchArea(
                center = center,
                radiusMeters = radiusMeters,
                areaLabel = label,
                forceRefresh = forceRefresh
            )
            result.onSuccess { city ->
                _uiState.update {
                    it.copy(
                        isLoadingOsm = false,
                        activeCity = city,
                        originNodeId = city.defaultOriginId,
                        destinationNodeId = city.defaultDestinationId,
                        osmError = null,
                        mapMode = MapMode.LIVE_OSM,
                        cameraMoveVersion = if (recenterCamera) it.cameraMoveVersion + 1 else it.cameraMoveVersion
                    )
                }
                recomputeNow()
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isLoadingOsm = false,
                        osmError = "Live OSM unavailable (${err.message?.take(60) ?: "network error"}). Showing current data."
                    )
                }
            }
        }
    }

    fun searchPlace(query: String) {
        if (query.trim().length < 2) {
            _uiState.update { it.copy(osmSearchResults = emptyList()) }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isSearchingPlace = true, osmError = null) }
            val res = OverpassRepository.searchPlace(query)
            res.onSuccess { list ->
                _uiState.update { it.copy(isSearchingPlace = false, osmSearchResults = list) }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isSearchingPlace = false,
                        osmError = err.message ?: "Tokyo place search failed"
                    )
                }
            }
        }
    }

    fun clearOsmSearch() {
        _uiState.update { it.copy(osmSearchResults = emptyList(), osmError = null) }
    }

    private fun scheduleRecompute() {
        recomputeJob?.cancel()
        recomputeJob = viewModelScope.launch {
            recomputeNow()
        }
    }

    private suspend fun recomputeNow() {
        val snapshot = _uiState.value
        val (solar, scene, routes) = withContext(Dispatchers.Default) {
            val s = SolarPositionCalculator.calculate(
                latitudeDeg = snapshot.activeCity.origin.lat,
                longitudeDeg = snapshot.activeCity.origin.lon,
                date = snapshot.selectedDate,
                minutesOfDay = snapshot.minutesOfDay,
                timezoneOffsetHours = TokyoRegion.TIMEZONE_OFFSET_HOURS
            )
            val sc = ShadowEngine.buildShadowScene(snapshot.activeCity, s)
            val rt = ShadeRouter.computeComparisonRoutes(
                city = snapshot.activeCity,
                scene = sc,
                originNodeId = snapshot.originNodeId,
                destinationNodeId = snapshot.destinationNodeId
            )
            Triple(s, sc, rt)
        }
        _uiState.update {
            it.copy(
                solarPosition = solar,
                shadowScene = scene,
                routes = routes
            )
        }
    }

    override fun onCleared() {
        super.onCleared()
        stopAnimation()
        recomputeJob?.cancel()
        loadJob?.cancel()
    }
}
