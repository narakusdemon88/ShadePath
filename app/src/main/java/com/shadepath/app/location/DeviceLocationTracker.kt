package com.shadepath.app.location

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Looper
import androidx.core.content.ContextCompat
import com.shadepath.app.model.LatLng
import com.shadepath.app.model.UserLocationFix

/**
 * Lightweight live GPS / network location tracker using Android's built-in [LocationManager].
 * Zero Google Play Services dependency—works consistently across Android 8.0+ devices.
 */
class DeviceLocationTracker(private val context: Context) {

    private val locationManager: LocationManager? =
        context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager

    private var activeListener: LocationListener? = null

    fun hasLocationPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED

    fun isLocationEnabled(): Boolean {
        val lm = locationManager ?: return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            lm.isLocationEnabled
        } else {
            runCatching {
                lm.isProviderEnabled(LocationManager.GPS_PROVIDER) ||
                    lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
            }.getOrDefault(false)
        }
    }

    /**
     * Begins streaming location fixes to [onFix]. Returns `false` if permission is missing,
     * device location services are turned off, or no provider is available.
     */
    @SuppressLint("MissingPermission")
    fun startUpdates(
        minTimeMs: Long = 2_000L,
        minDistanceMeters: Float = 3f,
        onFix: (UserLocationFix) -> Unit,
        onUnavailable: (String) -> Unit
    ): Boolean {
        if (!hasLocationPermission()) {
            onUnavailable("Location permission is required for live GPS.")
            return false
        }
        val lm = locationManager ?: run {
            onUnavailable("Location service is unavailable on this device.")
            return false
        }
        if (!isLocationEnabled()) {
            onUnavailable("Turn on device location (GPS) to center on your position.")
            return false
        }

        stopUpdates()

        val providers = buildCandidateProviders(lm)
        if (providers.isEmpty()) {
            onUnavailable("No location provider enabled on this device.")
            return false
        }

        // Emit best recent cached fix immediately so UI responds fast while GPS locks on
        var bestLast: UserLocationFix? = null
        val nowMs = System.currentTimeMillis()
        for (provider in providers) {
            val loc = runCatching { lm.getLastKnownLocation(provider) }.getOrNull() ?: continue
            val fix = loc.toFix()
            if (nowMs - fix.timestampMs <= MAX_LAST_KNOWN_AGE_MS && isBetterFix(bestLast, fix)) {
                bestLast = fix
            }
        }
        bestLast?.let(onFix)

        var currentBest = bestLast
        val listener = object : LocationListener {
            override fun onLocationChanged(location: Location) {
                val candidate = location.toFix()
                if (isBetterFix(currentBest, candidate)) {
                    currentBest = candidate
                    onFix(candidate)
                }
            }

            override fun onProviderDisabled(provider: String) {
                if (!isLocationEnabled()) {
                    onUnavailable("Device location was turned off.")
                }
            }

            override fun onProviderEnabled(provider: String) = Unit
        }

        var registeredAny = false
        for (provider in providers) {
            runCatching {
                lm.requestLocationUpdates(
                    provider,
                    minTimeMs,
                    minDistanceMeters,
                    listener,
                    Looper.getMainLooper()
                )
                registeredAny = true
            }
        }

        if (!registeredAny) {
            onUnavailable("Could not start location updates on this device.")
            return false
        }

        activeListener = listener
        return true
    }

    fun stopUpdates() {
        val listener = activeListener ?: return
        activeListener = null
        runCatching { locationManager?.removeUpdates(listener) }
    }

    private fun buildCandidateProviders(lm: LocationManager): List<String> {
        val candidates = mutableListOf<String>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (runCatching { lm.isProviderEnabled(LocationManager.FUSED_PROVIDER) }.getOrDefault(false)) {
                candidates.add(LocationManager.FUSED_PROVIDER)
            }
        }
        if (runCatching { lm.isProviderEnabled(LocationManager.GPS_PROVIDER) }.getOrDefault(false)) {
            candidates.add(LocationManager.GPS_PROVIDER)
        }
        if (runCatching { lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER) }.getOrDefault(false)) {
            candidates.add(LocationManager.NETWORK_PROVIDER)
        }
        return candidates
    }

    private fun Location.toFix(): UserLocationFix = UserLocationFix(
        coord = LatLng(latitude, longitude),
        accuracyMeters = if (hasAccuracy()) accuracy else 0f,
        bearingDeg = if (hasBearing()) bearing else null,
        timestampMs = if (time > 0L) time else System.currentTimeMillis()
    )

    companion object {
        private const val MAX_LAST_KNOWN_AGE_MS = 5 * 60 * 1000L
        private const val SIGNIFICANT_TIME_DELTA_MS = 25_000L
        private const val RELOAD_THRESHOLD_RATIO = 0.60

        /**
         * Determines whether [candidate] should replace [current] fix.
         * Prefers newer fixes when accuracy is comparable, and resists overwriting a fresh
         * accurate GPS fix with a stale or much coarser network fix.
         */
        fun isBetterFix(current: UserLocationFix?, candidate: UserLocationFix): Boolean {
            if (current == null) return true
            val timeDelta = candidate.timestampMs - current.timestampMs
            val isSignificantlyNewer = timeDelta > SIGNIFICANT_TIME_DELTA_MS
            val isSignificantlyOlder = timeDelta < -SIGNIFICANT_TIME_DELTA_MS
            val isNewer = timeDelta >= 0L

            if (isSignificantlyNewer) return true
            if (isSignificantlyOlder) return false

            val accDelta = candidate.accuracyMeters - current.accuracyMeters
            val isMoreAccurate = accDelta < -2f
            val isLessAccurate = accDelta > 2f
            val isSignificantlyLessAccurate = accDelta > 35f

            return when {
                isMoreAccurate -> true
                isNewer && !isLessAccurate -> true
                isNewer && !isSignificantlyLessAccurate -> true
                else -> false
            }
        }

        /**
         * Returns `true` if [userCoord] is far enough from [loadedCenter] that real OSM data
         * should be reloaded around the user's position.
         */
        fun shouldReloadAreaForLocation(
            userCoord: LatLng,
            loadedCenter: LatLng,
            loadedRadiusMeters: Double
        ): Boolean = userCoord.distanceMetersTo(loadedCenter) > loadedRadiusMeters * RELOAD_THRESHOLD_RATIO
    }
}
