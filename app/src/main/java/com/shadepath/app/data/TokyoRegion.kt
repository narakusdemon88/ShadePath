package com.shadepath.app.data

import com.shadepath.app.model.LatLng

/**
 * Defines the Greater Tokyo & Tama suburbs service region and curated neighborhood presets,
 * centered on Fuchu City (府中市). Coordinates are sourced from Wikipedia/OpenStreetMap station
 * and landmark positions.
 */
object TokyoRegion {

    const val TIMEZONE_OFFSET_HOURS = 9.0 // JST (UTC+9)

    // Greater Tokyo & Tama suburbs bounds (West: Hachioji edge .. East: Edogawa/Bay; South: Machida/Kawasaki border .. North: Saitama border)
    const val MIN_LAT = 35.52
    const val MAX_LAT = 35.82
    const val MIN_LON = 139.26
    const val MAX_LON = 139.92

    /** Nominatim viewbox string: left,top,right,bottom */
    const val NOMINATIM_VIEWBOX = "$MIN_LON,$MAX_LAT,$MAX_LON,$MIN_LAT"

    enum class Group(val label: String) {
        FUCHU("Fuchu"),
        TAMA("West Tokyo Suburbs"),
        CENTRAL("Central Tokyo")
    }

    data class AreaPreset(
        val id: String,
        val name: String,
        val japaneseName: String,
        val subtitle: String,
        val center: LatLng,
        val radiusMeters: Double = 420.0,
        val group: Group
    )

    val DEFAULT_PRESET = AreaPreset(
        id = "fuchu_station",
        name = "Fuchu Station",
        japaneseName = "府中駅",
        subtitle = "Keyaki Namiki & Okunitama Shrine",
        center = LatLng(35.672175, 139.480426),
        radiusMeters = 520.0,
        group = Group.FUCHU
    )

    val PRESETS: List<AreaPreset> = listOf(
        DEFAULT_PRESET,
        AreaPreset(
            id = "okunitama_shrine",
            name = "Okunitama Shrine",
            japaneseName = "大國魂神社",
            subtitle = "Shrine forest & Fuchuhommachi",
            center = LatLng(35.667464, 139.478942),
            radiusMeters = 450.0,
            group = Group.FUCHU
        ),
        AreaPreset(
            id = "fuchuhommachi",
            name = "Fuchuhommachi",
            japaneseName = "府中本町駅",
            subtitle = "JR Nambu & Musashino Line hub",
            center = LatLng(35.666111, 139.477222),
            radiusMeters = 440.0,
            group = Group.FUCHU
        ),
        AreaPreset(
            id = "bubaigawara",
            name = "Bubaigawara",
            japaneseName = "分倍河原駅",
            subtitle = "Keio & JR Nambu interchange",
            center = LatLng(35.668400, 139.468600),
            radiusMeters = 440.0,
            group = Group.FUCHU
        ),
        AreaPreset(
            id = "fuchu_no_mori",
            name = "Fuchu-no-Mori Park",
            japaneseName = "府中の森公園",
            subtitle = "17 ha shaded metropolitan park",
            center = LatLng(35.675000, 139.491670),
            radiusMeters = 480.0,
            group = Group.FUCHU
        ),
        AreaPreset(
            id = "higashi_fuchu",
            name = "Higashi-Fuchu",
            japaneseName = "東府中駅",
            subtitle = "Keio Line & Art Theater side",
            center = LatLng(35.668900, 139.495300),
            radiusMeters = 440.0,
            group = Group.FUCHU
        ),
        AreaPreset(
            id = "fuchukeiba",
            name = "Fuchukeiba-seimommae",
            japaneseName = "府中競馬正門前",
            subtitle = "Racecourse promenade",
            center = LatLng(35.668317, 139.486036),
            radiusMeters = 440.0,
            group = Group.FUCHU
        ),
        // Neighboring Tama suburbs
        AreaPreset(
            id = "chofu",
            name = "Chofu",
            japaneseName = "調布駅",
            subtitle = "Keio Line express stop",
            center = LatLng(35.651861, 139.544389),
            radiusMeters = 420.0,
            group = Group.TAMA
        ),
        AreaPreset(
            id = "kunitachi",
            name = "Kunitachi",
            japaneseName = "国立駅",
            subtitle = "Daigaku-dori tree avenue",
            center = LatLng(35.699444, 139.446667),
            radiusMeters = 440.0,
            group = Group.TAMA
        ),
        AreaPreset(
            id = "tachikawa",
            name = "Tachikawa",
            japaneseName = "立川駅",
            subtitle = "Green Springs & deck walkways",
            center = LatLng(35.697889, 139.413944),
            radiusMeters = 440.0,
            group = Group.TAMA
        ),
        AreaPreset(
            id = "kichijoji",
            name = "Kichijoji",
            japaneseName = "吉祥寺駅",
            subtitle = "Sun Road arcade & Inokashira",
            center = LatLng(35.702780, 139.580000),
            radiusMeters = 420.0,
            group = Group.TAMA
        ),
        // Central Tokyo reference hubs
        AreaPreset(
            id = "shinjuku",
            name = "Shinjuku",
            japaneseName = "新宿駅",
            subtitle = "West Shinjuku skyscraper canyons",
            center = LatLng(35.690830, 139.700280),
            radiusMeters = 400.0,
            group = Group.CENTRAL
        ),
        AreaPreset(
            id = "shibuya",
            name = "Shibuya",
            japaneseName = "渋谷駅",
            subtitle = "High-rise transit district",
            center = LatLng(35.658610, 139.701110),
            radiusMeters = 380.0,
            group = Group.CENTRAL
        ),
        AreaPreset(
            id = "tokyo_sta",
            name = "Tokyo Station",
            japaneseName = "東京駅",
            subtitle = "Marunouchi towers & plazas",
            center = LatLng(35.681110, 139.766670),
            radiusMeters = 420.0,
            group = Group.CENTRAL
        )
    )

    fun isInsideTokyoRegion(coord: LatLng): Boolean =
        coord.lat in MIN_LAT..MAX_LAT && coord.lon in MIN_LON..MAX_LON

    fun findPreset(id: String): AreaPreset? = PRESETS.find { it.id == id }
}
