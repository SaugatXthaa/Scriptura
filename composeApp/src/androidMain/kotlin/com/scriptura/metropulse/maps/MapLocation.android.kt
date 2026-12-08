package com.scriptura.metropulse.maps

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import androidx.core.content.ContextCompat
import com.scriptura.metropulse.AppContext

/* Android my-location: LocationManager (GPS + network providers) at ~1 Hz.
 * Runtime permission is requested through the tracked foreground activity;
 * MainActivity forwards onRequestPermissionsResult to onPermissionResult. */

actual class MapLocationProvider actual constructor() {

    private val lm: LocationManager? = runCatching {
        AppContext.get().getSystemService(Context.LOCATION_SERVICE) as? LocationManager
    }.getOrNull()

    private var listener: LocationListener? = null
    private var onUpdate: ((Double, Double, Double, Double) -> Unit)? = null

    actual fun hasPermission(): Boolean = runCatching {
        ContextCompat.checkSelfPermission(
            AppContext.get(), Manifest.permission.ACCESS_FINE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(
                AppContext.get(), Manifest.permission.ACCESS_COARSE_LOCATION,
            ) == PackageManager.PERMISSION_GRANTED
    }.getOrDefault(false)

    actual fun requestPermission(onResult: (Boolean) -> Unit) {
        if (hasPermission()) {
            onResult(true)
            return
        }
        val activity = AppContext.activity()
        if (activity == null) {
            onResult(false)
            return
        }
        synchronized(pending) { pending += onResult }
        runCatching {
            activity.requestPermissions(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION,
                ),
                REQUEST_CODE,
            )
        }.onFailure {
            synchronized(pending) { pending.clear() }
            onResult(false)
        }
    }

    actual fun start(onUpdate: (Double, Double, Double, Double) -> Unit) {
        this.onUpdate = onUpdate
        val manager = lm ?: return
        if (!hasPermission()) return
        stopInternal()
        val newListener = LocationListener { loc: Location -> dispatch(loc) }
        listener = newListener
        runCatching {
            if (manager.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
                manager.requestLocationUpdates(
                    LocationManager.GPS_PROVIDER, 1000L, 0f, newListener, AppContext.get().mainLooper,
                )
            }
            if (manager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) {
                manager.requestLocationUpdates(
                    LocationManager.NETWORK_PROVIDER, 2000L, 0f, newListener, AppContext.get().mainLooper,
                )
            }
        }
        /* emit a last-known fix immediately so the dot appears fast */
        runCatching {
            val last = manager.getLastKnownLocation(LocationManager.GPS_PROVIDER)
                ?: manager.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
            if (last != null) dispatch(last)
        }
    }

    private fun dispatch(loc: Location) {
        val cb = onUpdate ?: return
        runCatching { cb(loc.latitude, loc.longitude, loc.accuracy.toDouble(), loc.bearing.toDouble()) }
    }

    private fun stopInternal() {
        val old = listener
        if (old != null) {
            runCatching { lm?.removeUpdates(old) }
            listener = null
        }
    }

    actual fun stop() {
        onUpdate = null
        stopInternal()
    }

    companion object {
        const val PERMISSION_REQUEST_CODE = 0x4D50 /* 'MP' */
        private const val REQUEST_CODE = PERMISSION_REQUEST_CODE
        private val pending = mutableListOf<(Boolean) -> Unit>()

        /** MainActivity.onRequestPermissionsResult forwards here (static —
         *  completes the callbacks of whichever instance asked). */
        fun dispatchPermissionResult(granted: Boolean) {
            val callbacks = synchronized(pending) {
                val c = pending.toList()
                pending.clear()
                c
            }
            callbacks.forEach { runCatching { it(granted) } }
        }
    }
}
