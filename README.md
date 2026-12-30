# ShadePath

A native Android walking-route app (**Kotlin + Jetpack Compose + Material 3**) that optimizes paths for **shade** as well as distance—scoped to **Tokyo & its western suburbs**, starting in **Fuchu (府中市)**.

No API keys are required: map tiles, pedestrian networks, buildings, trees, parks, shrine groves, and covered walkways come directly from **OpenStreetMap** (`osmdroid`, Overpass API, and Nominatim), while solar positions, ground shadows, routing, and UV estimates run entirely on-device.

## Features

- **Shade-Aware Walking Router (`ShadeRouter.kt`)**
  - A\* multi-criteria pathfinder comparing **Shortest**, **Balanced**, and **Shadiest** routes side-by-side.
  - Samples edges every 5 m to color-code route polylines per segment (**teal = shaded**, **coral = sunlit**).
- **On-Device Solar & Shadow Engine (`SolarPositionCalculator.kt`, `ShadowEngine.kt`)**
  - NOAA/Spencer solar position calculations for elevation, azimuth, sunrise/sunset window, and clear-sky UV index.
  - 2D convex-hull ground shadow polygon projection for building footprints and tree canopies, plus park, forest/shrine grove (`amenity=place_of_worship`, `landuse=forest`, `natural=wood`), and covered arcade/underpass classification.
- **UV & Heat Exposure Breakdown (`UvExposureModel.kt`)**
  - Estimates ambient vs. effective UV index, UV dose reduction vs. the shortest route, equivalent direct sun minutes (at UV-8), shade-source breakdown bar, and practical sun-safety guidance.
- **Tokyo & Fuchu Real OpenStreetMap Data (`OverpassRepository.kt`, `TokyoRegion.kt`)**
  - Launches centered on **Fuchu Station (`35.672175, 139.480426`)** and fetches real OSM streets, buildings, trees, parks, and bilingual landmarks.
  - Multi-mirror Overpass fallback, 14-day on-device disk caching (`osm_tokyo_cache/`), and Tokyo-bounded Nominatim place search.
  - Curated area presets for **Fuchu** (Fuchu Station, Okunitama Shrine, Fuchuhommachi, Bubaigawara, Fuchu-no-Mori Park, Higashi-Fuchu, Fuchukeiba-seimommae), **West Tokyo Suburbs** (Chofu, Kunitachi, Tachikawa, Kichijoji), and **Central Tokyo** (Shinjuku, Shibuya, Tokyo Station).
  - Includes a lightweight **Fuchu Offline Preview** fallback until live Overpass data finishes downloading.
- **Interactive Controls**
  - **Live GPS (`DeviceLocationTracker.kt`)**: Built-in Android `LocationManager` tracker (Fused/GPS/Network fallback, zero Play Services dependency) with a moving blue dot, accuracy halo, heading indicator, **My Location** FAB, and **"Use my current location (GPS)"** option inside the start/destination picker. Automatically pauses in the background and reloads nearby OSM data when inside Greater Tokyo.
  - Time-of-day slider (5:00 AM – 9:00 PM) with play/pause sun animation, Summer/Winter presets, date picker, and "Now" button.
  - Live `osmdroid` map overlay with sun direction compass, dashed comparison previews, tap-to-route, long-press area loading, and **Load shade data here** when panning.

## Requirements & Setup

- Android Studio (or Gradle 8.8+ / JDK 17–21 with Android SDK 35)
- `minSdk = 26` (Android 8.0+), `targetSdk = 35`

### Build & Run Tests

```bash
gradle testDebugUnitTest assembleDebug
```

Install the built debug APK on a connected device or emulator:

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

## Notes

- Public Overpass API and Nominatim endpoints are rate-limited; fetched Tokyo areas are cached on-device to minimize repeat requests.
- Buildings in OpenStreetMap that omit `height` and `building:levels` tags use realistic Tokyo fallback heights by building type.
- This project contains no API keys or credentials.
