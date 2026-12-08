package com.scriptura.metropulse.maps

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.useContents
import platform.CoreLocation.CLLocation
import platform.CoreLocation.CLLocationManager
import platform.CoreLocation.CLLocationManagerDelegateProtocol
import platform.CoreLocation.kCLAuthorizationStatusAuthorizedAlways
import platform.CoreLocation.kCLAuthorizationStatusAuthorizedWhenInUse
import platform.CoreLocation.kCLLocationAccuracyBestForNavigation
import platform.darwin.NSObject

/* iOS my-location: CLLocationManager, when-in-use authorization (the
 * Info.plist carries NSLocationWhenInUseUsageDescription), ~1 s updates.
 * The delegate dispatches fixes to the Maps screen callback. */

@OptIn(ExperimentalForeignApi::class)
actual class MapLocationProvider actual constructor() : NSObject(),
    CLLocationManagerDelegateProtocol {

    private val manager = CLLocationManager()
    private var onUpdate: ((Double, Double, Double, Double) -> Unit)? = null
    private var permissionCallback: ((Boolean) -> Unit)? = null

    init {
        manager.delegate = this
    }

    private fun statusGranted(): Boolean {
        val status = manager.authorizationStatus
        return status == kCLAuthorizationStatusAuthorizedWhenInUse ||
            status == kCLAuthorizationStatusAuthorizedAlways
    }

    actual fun hasPermission(): Boolean = runCatching { statusGranted() }.getOrDefault(false)

    actual fun requestPermission(onResult: (Boolean) -> Unit) {
        if (hasPermission()) {
            onResult(true)
            return
        }
        permissionCallback = onResult
        runCatching { manager.requestWhenInUseAuthorization() }
            .onFailure { onResult(false) }
    }

    actual fun start(onUpdate: (Double, Double, Double, Double) -> Unit) {
        this.onUpdate = onUpdate
        runCatching {
            manager.desiredAccuracy = kCLLocationAccuracyBestForNavigation
            manager.startUpdatingLocation()
        }
        /* emit last-known fix immediately when present */
        runCatching {
            manager.location?.let { dispatch(it) }
        }
    }

    actual fun stop() {
        onUpdate = null
        runCatching { manager.stopUpdatingLocation() }
    }

    private fun dispatch(loc: CLLocation) {
        val cb = onUpdate ?: return
        runCatching {
            /* coordinate is a C struct — read fields via useContents */
            loc.coordinate.useContents { Pair(latitude, longitude) }.let { (lat, lng) ->
                cb(lat, lng, loc.horizontalAccuracy, loc.course)
            }
        }
    }

    /* ── CLLocationManagerDelegate ─────────────────────────────────── */

    override fun locationManagerDidChangeAuthorization(manager: CLLocationManager) {
        val granted = runCatching { statusGranted() }.getOrDefault(false)
        permissionCallback?.let { it(granted) }
        permissionCallback = null
    }

    override fun locationManager(manager: CLLocationManager, didUpdateLocations: List<*>) {
        val last = didUpdateLocations.lastOrNull() as? CLLocation ?: return
        dispatch(last)
    }
}
