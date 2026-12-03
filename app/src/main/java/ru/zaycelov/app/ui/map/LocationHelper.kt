package ru.zaycelov.app.ui.map

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.os.Looper
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import ru.zaycelov.app.data.local.AppLanguage
import ru.zaycelov.app.domain.model.GeoPoint
import kotlin.coroutines.resume
import kotlin.math.roundToInt

/**
 * Foreground-only on-demand location helper and external navigator launcher.
 * Strictly obeys project privacy rules: no background tracking, only triggered when the user
 * explicitly taps the My Location or Route button.
 */
object LocationHelper {

    fun isLocationEnabled(context: Context): Boolean {
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            lm.isLocationEnabled
        } else {
            lm.isProviderEnabled(LocationManager.GPS_PROVIDER) ||
                lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
        }
    }

    @SuppressLint("MissingPermission")
    fun getBestLastKnownLocation(context: Context): GeoPoint? {
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null
        val providers = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                add(LocationManager.FUSED_PROVIDER)
            }
            add(LocationManager.GPS_PROVIDER)
            add(LocationManager.NETWORK_PROVIDER)
            add(LocationManager.PASSIVE_PROVIDER)
        }
        var best: Location? = null
        for (provider in providers) {
            val loc = runCatching { lm.getLastKnownLocation(provider) }.getOrNull() ?: continue
            if (best == null || loc.time > best.time) {
                best = loc
            }
        }
        return best?.let { GeoPoint(it.latitude, it.longitude) }
    }

    /**
     * Actively requests a fresh single foreground fix (up to 10 s timeout),
     * falling back to [getBestLastKnownLocation] if GPS lock takes longer.
     */
    @SuppressLint("MissingPermission")
    suspend fun requestFreshLocation(context: Context): GeoPoint? {
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null
        val provider = pickActiveProvider(lm) ?: return getBestLastKnownLocation(context)

        val fresh = withTimeoutOrNull(10_000L) {
            suspendCancellableCoroutine<Location?> { cont ->
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    val signal = CancellationSignal()
                    cont.invokeOnCancellation { signal.cancel() }
                    runCatching {
                        lm.getCurrentLocation(
                            provider,
                            signal,
                            context.mainExecutor,
                        ) { location ->
                            if (cont.isActive) cont.resume(location)
                        }
                    }.onFailure {
                        if (cont.isActive) cont.resume(null)
                    }
                } else {
                    val listener = object : LocationListener {
                        override fun onLocationChanged(location: Location) {
                            lm.removeUpdates(this)
                            if (cont.isActive) cont.resume(location)
                        }

                        @Deprecated("Deprecated in Android API")
                        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
                        override fun onProviderEnabled(provider: String) = Unit
                        override fun onProviderDisabled(provider: String) = Unit
                    }
                    cont.invokeOnCancellation { runCatching { lm.removeUpdates(listener) } }
                    runCatching {
                        lm.requestLocationUpdates(provider, 0L, 0f, listener, Looper.getMainLooper())
                    }.onFailure {
                        if (cont.isActive) cont.resume(null)
                    }
                }
            }
        }

        return fresh?.let { GeoPoint(it.latitude, it.longitude) }
            ?: getBestLastKnownLocation(context)
    }

    /**
     * Foreground-only continuous GPS stream for active walking/hunting mode so the hunter's
     * blue dot and prohibited-zone geofence ("Анти-штраф") update live while the screen is open.
     * Automatically unregisters updates when cancelled or paused.
     */
    @SuppressLint("MissingPermission")
    fun observeForegroundLocation(
        context: Context,
        minTimeMs: Long = 4_000L,
        minDistanceM: Float = 8f,
    ): Flow<GeoPoint> = callbackFlow {
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
        val provider = lm?.let { pickActiveProvider(it) }
        if (lm == null || provider == null) {
            close()
            return@callbackFlow
        }
        getBestLastKnownLocation(context)?.let { trySend(it) }

        val listener = object : LocationListener {
            override fun onLocationChanged(location: Location) {
                trySend(GeoPoint(location.latitude, location.longitude))
            }

            @Deprecated("Deprecated in Android API")
            override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
            override fun onProviderEnabled(provider: String) = Unit
            override fun onProviderDisabled(provider: String) = Unit
        }
        runCatching {
            lm.requestLocationUpdates(provider, minTimeMs, minDistanceM, listener, Looper.getMainLooper())
        }
        awaitClose {
            runCatching { lm.removeUpdates(listener) }
        }
    }

    private fun pickActiveProvider(lm: LocationManager): String? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && lm.isProviderEnabled(LocationManager.FUSED_PROVIDER)) {
            return LocationManager.FUSED_PROVIDER
        }
        if (lm.isProviderEnabled(LocationManager.GPS_PROVIDER)) return LocationManager.GPS_PROVIDER
        if (lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) return LocationManager.NETWORK_PROVIDER
        return null
    }

    /**
     * Opens the device's installed navigation app (Yandex Navigator/Maps, 2GIS, OsmAnd, Google Maps)
     * directly to [target] coordinates.
     */
    fun openExternalNavigation(context: Context, target: GeoPoint, label: String): Boolean {
        val encodedLabel = Uri.encode(label)
        val uri = Uri.parse("geo:${target.lat},${target.lon}?q=${target.lat},${target.lon}($encodedLabel)")
        val intent = Intent(Intent.ACTION_VIEW, uri).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    fun formatDistanceAndBearing(
        from: GeoPoint,
        to: GeoPoint,
        language: AppLanguage,
    ): String {
        val meters = from.distanceMetersTo(to)
        val bearing = from.bearingDegreesTo(to)
        val compass = if (language == AppLanguage.EN) {
            arrayOf("N", "NE", "E", "SE", "S", "SW", "W", "NW")[((bearing / 45.0).roundToInt()) % 8]
        } else {
            arrayOf("С", "СВ", "В", "ЮВ", "Ю", "ЮЗ", "З", "СЗ")[((bearing / 45.0).roundToInt()) % 8]
        }
        val distText = if (meters >= 1000.0) {
            val km = "%.1f".format(java.util.Locale.US, meters / 1000.0)
            if (language == AppLanguage.EN) "$km km" else "$km км"
        } else {
            val m = meters.roundToInt()
            if (language == AppLanguage.EN) "$m m" else "$m м"
        }
        return "$distText • $compass (${bearing.roundToInt()}°)"
    }
}
