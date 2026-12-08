package com.scriptura.metropulse.maps

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.UIKitView
import com.scriptura.metropulse.core.asArrItems
import com.scriptura.metropulse.core.get
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.ObjCAction
import kotlinx.cinterop.ObjCSignatureOverride
import kotlinx.cinterop.allocArray
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.refTo
import kotlinx.cinterop.convert
import kotlinx.cinterop.sizeOf
import kotlin.math.pow
import kotlinx.cinterop.useContents
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.launch
import platform.CoreGraphics.CGRectMake
import platform.CoreLocation.CLLocationCoordinate2D
import platform.CoreLocation.CLLocationCoordinate2DMake
import platform.Foundation.NSSelectorFromString
import platform.MapKit.MKAnnotationView
import platform.MapKit.MKMapView
import platform.MapKit.MKMapViewDelegateProtocol
import platform.MapKit.MKOverlayProtocol
import platform.MapKit.MKOverlayRenderer
import platform.MapKit.MKPointAnnotation
import platform.MapKit.MKPolyline
import platform.MapKit.MKPolylineRenderer
import platform.MapKit.MKMapTypeSatellite
import platform.MapKit.MKMapTypeStandard
import platform.MapKit.MKMapTypeMutedStandard
import platform.MapKit.MKUserTrackingModeNone
import platform.UIKit.UIColor
import platform.UIKit.UIGestureRecognizer
import platform.UIKit.UIGestureRecognizerStateEnded
import platform.UIKit.UITapGestureRecognizer
import platform.darwin.NSObject
import platform.posix.memcpy
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue

/* ── iOS native map canvas — Apple MapKit (no webview) ──────────────────
 * v1.10.0 replaces the old MapLibre-GL-JS-in-a-WKWebView canvas with the
 * REAL Apple Maps engine (MKMapView): Apple's vector map, place POIs,
 * satellite imagery, 3D buildings + camera pitch, dark mode — the literal
 * "like Apple Maps" rendering. No external framework is linked, so the
 * framework-free kt.ipa pipeline stays exactly as it is.
 *
 * Every MapBridge command is interpreted natively (camera flights, fit
 * bounds, markers, the route polyline, my-location dot) and events are
 * posted back through bridge.onEvent (map-ready / camera / click / places).
 * Offline place search + offline routing run through the common
 * RegionPlaceIndex / OfflineRouter over the installed PMTiles region. */

@OptIn(ExperimentalForeignApi::class)
@Composable
actual fun PlatformMapCanvas(
    regionId: String,
    mapType: String,
    darkTheme: Boolean,
    bounds: List<Double>,
    reloadKey: Int,
    bridge: MapBridge,
    modifier: Modifier,
) {
    val host = remember { IosMapHost(bridge) }
    UIKitView(
        factory = {
            val mv = MKMapView(CGRectMake(0.0, 0.0, 300.0, 300.0))
            host.attach(mv)
            mv
        },
        update = { mv ->
            host.configure(regionId, mapType, darkTheme, bounds)
        },
        onRelease = { host.detach() },
        modifier = modifier,
    )
}

/** Our own search-result markers (Apple renders default red pins). */
private class MpMarkerAnnotation : MKPointAnnotation() {
    var mpLabel: String = ""
}

@OptIn(ExperimentalForeignApi::class)
internal class IosMapHost(private val bridge: MapBridge) : NSObject(), MKMapViewDelegateProtocol {

    private var mapView: MKMapView? = null
    private val markers = mutableListOf<MpMarkerAnnotation>()
    private var routeOverlay: MKPolyline? = null
    private var userLocationOn = false
    private var readyEmitted = false

    private var cfgMapType: String = "default"
    private var cfgDark: Boolean = false
    private var cfgRegionPath: String? = null
    private var lastCamMark: kotlin.time.TimeSource.Monotonic.ValueTimeMark? = null

    fun attach(mv: MKMapView) {
        mapView = mv
        mv.delegate = this
        mv.showsBuildings = true
        mv.showsCompass = true
        mv.showsScale = false
        val tap = UITapGestureRecognizer(target = this, action = NSSelectorFromString("mpTap:"))
        mv.addGestureRecognizer(tap)
    }

    fun detach() {
        bridge.nativeHandler = null
        mapView = null
    }

    fun configure(regionId: String, mapType: String, dark: Boolean, bounds: List<Double>) {
        dispatch_async(dispatch_get_main_queue()) {
            val mv = mapView ?: return@dispatch_async
            if (bridge.nativeHandler == null) {
                bridge.nativeHandler = { json ->
                    dispatch_async(dispatch_get_main_queue()) {
                        mapView?.let { handleOp(it, json) }
                    }
                }
            }
            if (mapType != cfgMapType || dark != cfgDark) {
                cfgMapType = mapType
                cfgDark = dark
                applyMapType(mv, mapType, dark)
            }
            if (bounds.size == 4 && bounds[0] != bounds[2]) {
                fitToBounds(mv, bounds, 48.0, 13.0)
            }
            if (!readyEmitted) {
                readyEmitted = true
                bridge.onEvent(mapReadyEventJson(live = true, regionId, mapType))
                bridge.onEvent(styleModeEventJson(live = true))
            }
        }
    }

    /* ── configuration ──────────────────────────────────────────────────── */

    private fun applyMapType(mv: MKMapView, type: String, dark: Boolean) {
        runCatching {
            mv.mapType = when (type) {
                "satellite" -> MKMapTypeSatellite
                "terrain" -> MKMapTypeStandard
                else -> if (dark) MKMapTypeMutedStandard else MKMapTypeStandard
            }
        }
    }

    /* ── camera helpers ─────────────────────────────────────────────────── */

    private fun viewportWidth(mv: MKMapView): Double =
        mv.bounds.useContents { size.width }.coerceAtLeast(320.0)

    /** The on-screen north-south metres of the visible region — used as the
     *  camera altitude (MKMapCamera's eye height) for zoom-like moves. */
    private fun visibleMetres(mv: MKMapView): Double =
        mv.region.useContents { span.latitudeDelta * 111_320.0 }.coerceAtLeast(50.0)

    private fun cameraAt(mv: MKMapView, lat: Double, lng: Double, altitude: Double, pitch: Double, heading: Double) =
        platform.MapKit.MKMapCamera.camera().apply {
            centerCoordinate = CLLocationCoordinate2DMake(lat, lng)
            this.altitude = altitude
            this.pitch = pitch.coerceIn(0.0, 80.0)
            this.heading = heading
        }

    private fun fitToBounds(mv: MKMapView, bounds: List<Double>, padding: Double, maxZoom: Double) {
        runCatching {
            val (cx, cy) = boundsCenter(bounds)
            val zoom = fitZoomForBounds(
                viewportWidth(mv).toFloat(),
                mv.bounds.useContents { size.height }.coerceAtLeast(320.0).toFloat(),
                bounds,
                padding.toFloat(),
                maxZoom,
            )
            val viewportM = metersPerPixel(cy, zoom) * viewportWidth(mv)
            mv.setCamera(
                cameraAt(mv, cy, cx, viewportM * 1.2, 0.0, 0.0),
                animated = true,
            )
        }
    }

    private fun flyTo(
        mv: MKMapView,
        lat: Double,
        lng: Double,
        zoom: Double,
        bearing: Double?,
        pitch: Double?,
        animated: Boolean,
    ) {
        runCatching {
            val dist = metersPerPixel(lat, zoom) * viewportWidth(mv)
            mv.setCamera(
                cameraAt(
                    mv, lat, lng, dist * 1.2,
                    pitch ?: mv.camera.pitch,
                    bearing ?: mv.camera.heading,
                ),
                animated = animated,
            )
        }
    }

    private fun zoomBy(mv: MKMapView, delta: Int) {
        runCatching {
            val factor = 2.0.pw(-delta.toDouble())
            mv.setCamera(
                cameraAt(
                    mv,
                    mv.centerCoordinate.useContents { latitude },
                    mv.centerCoordinate.useContents { longitude },
                    visibleMetres(mv) * factor,
                    mv.camera.pitch,
                    mv.camera.heading,
                ),
                animated = true,
            )
        }
    }

    private fun Double.pw(e: Double): Double = this.pow(e)

    /** IEEE-754 little-endian bytes of [v] written into [out] at [off]. */
    private fun packDoubleLE(v: Double, out: ByteArray, off: Int) {
        val b = v.toRawBits()
        for (k in 0 until 8) out[off + k] = ((b shr (8 * k)) and 0xFF).toByte()
    }

    /* ── op dispatch ────────────────────────────────────────────────────── */

    private fun handleOp(mv: MKMapView, json: String) {
        when (val op = runCatching { MapOps.parse(json) }.getOrNull() ?: return) {
            is MapOp.SetStyle -> {
                cfgMapType = op.type
                cfgDark = op.theme == "dark"
                applyMapType(mv, op.type, op.theme == "dark")
            }
            is MapOp.SetOfflineRegion -> {
                if (op.bounds.size == 4) fitToBounds(mv, op.bounds, 48.0, 13.0)
                // offline tiles are Apple's business; offline SEARCH and
                // ROUTING still run on the phone through the installed region
                cfgRegionPath = runCatching {
                    MapRegionStore().regionFilePath(op.region, "map")
                }.getOrNull()
            }
            is MapOp.FitBounds -> {
                if (op.w != op.e && op.s != op.n) {
                    fitToBounds(mv, listOf(op.w, op.s, op.e, op.n), op.padding.toDouble(), op.maxZoom)
                }
            }
            is MapOp.FlyTo -> flyTo(mv, op.lat, op.lng, op.zoom, null, null, op.duration > 150)
            is MapOp.FlyToCam -> flyTo(mv, op.lat, op.lng, op.zoom, op.bearing, op.pitch, op.duration > 150)
            is MapOp.JumpTo -> flyTo(mv, op.lat, op.lng, op.zoom, mv.camera.heading, mv.camera.pitch, false)
            is MapOp.ZoomBy -> zoomBy(mv, op.delta)
            is MapOp.ResetNorth -> mv.setCamera(
                cameraAt(
                    mv,
                    mv.centerCoordinate.useContents { latitude },
                    mv.centerCoordinate.useContents { longitude },
                    visibleMetres(mv),
                    mv.camera.pitch,
                    0.0,
                ),
                animated = true,
            )
            is MapOp.SetPitch -> mv.setCamera(
                cameraAt(
                    mv,
                    mv.centerCoordinate.useContents { latitude },
                    mv.centerCoordinate.useContents { longitude },
                    visibleMetres(mv),
                    if (op.enabled) 55.0 else 0.0,
                    mv.camera.heading,
                ),
                animated = true,
            )
            is MapOp.Buildings3d -> mv.showsBuildings = op.visible
            is MapOp.Layer -> { /* Apple's own layer set — no overlay toggles */ }
            is MapOp.Marker -> {
                val ann = MpMarkerAnnotation().apply {
                    mpLabel = op.label
                    setCoordinate(CLLocationCoordinate2DMake(op.lat, op.lng))
                    setTitle(op.label)
                }
                markers.add(ann)
                mv.addAnnotation(ann)
            }
            is MapOp.MarkersClear -> {
                markers.forEach { mv.removeAnnotation(it) }
                markers.clear()
            }
            is MapOp.Route -> {
                routeOverlay?.let { mv.removeOverlay(it) }
                val coords = parseRouteCoords(op.geojson)
                if (coords != null && coords.size >= 2) {
                    val line = memScoped {
                        // pack CLLocationCoordinate2D (lat, lng) pairs into the
                        // C array with plain memcpy — stable across cinterop
                        // versions (no place()/interpretPointed dependency)
                        val arr = allocArray<CLLocationCoordinate2D>(coords.size)
                        val pair = ByteArray(16)
                        coords.forEachIndexed { index, c ->
                            packDoubleLE(c[1], pair, 0)   // latitude
                            packDoubleLE(c[0], pair, 8)   // longitude
                            memcpy(
                                arr + (index * sizeOf<CLLocationCoordinate2D>()),
                                pair.refTo(0),
                                sizeOf<CLLocationCoordinate2D>().convert(),
                            )
                        }
                        MKPolyline.polylineWithCoordinates(coords = arr, count = coords.size.toULong())
                    }
                    if (line != null) {
                        mv.addOverlay(line)
                        routeOverlay = line
                        if (op.bounds.size == 4) fitToBounds(mv, op.bounds, 64.0, 16.0)
                    }
                }
            }
            is MapOp.RouteClear -> {
                routeOverlay?.let { mv.removeOverlay(it) }
                routeOverlay = null
            }
            is MapOp.MyLocation -> {
                if (!userLocationOn) {
                    mv.showsUserLocation = true
                    userLocationOn = true
                }
                mv.setUserTrackingMode(MKUserTrackingModeNone, animated = false)
                mv.setCenterCoordinate(CLLocationCoordinate2DMake(op.lat, op.lng), animated = op.follow)
            }
            is MapOp.MyLocationHide -> {
                mv.showsUserLocation = false
                userLocationOn = false
            }
            is MapOp.QueryRegionPlaces -> {
                val path = cfgRegionPath
                if (path == null) {
                    bridge.onEvent(placesEventJson(emptyList()))
                    return
                }
                GlobalScope.launch(Dispatchers.Default) {
                    val hits = runCatching {
                        RegionPlaceIndex.search(path, op.query).map {
                            PlaceHit(it.name, it.kind, it.lat, it.lng)
                        }
                    }.getOrDefault(emptyList())
                    bridge.onEvent(placesEventJson(hits))
                }
            }
            is MapOp.Unknown -> {}
        }
    }

    /* ── route geojson → coordinate list ───────────────────────────────── */

    private fun parseRouteCoords(geojson: String): List<DoubleArray>? {
        val root = runCatching { com.scriptura.metropulse.core.parseJson(geojson) }.getOrNull() ?: return null
        val coordsNode = root["geometry"]?.get("coordinates")?.asArrItems()
            ?: root["coordinates"]?.asArrItems()
            ?: return null
        val out = mutableListOf<DoubleArray>()
        for (pair in coordsNode) {
            val arr = pair.asArrItems() ?: continue
            val lng = (arr.getOrNull(0) as? com.scriptura.metropulse.core.JsonNode.Num)?.value ?: continue
            val lat = (arr.getOrNull(1) as? com.scriptura.metropulse.core.JsonNode.Num)?.value ?: continue
            out.add(doubleArrayOf(lng, lat))
        }
        return out.takeIf { it.isNotEmpty() }
    }

    /* ── gestures + delegate events ────────────────────────────────────── */

    @ObjCAction
    fun mpTap(gesture: UIGestureRecognizer) {
        if (gesture.state != UIGestureRecognizerStateEnded) return
        val mv = mapView ?: return
        runCatching {
            val point = gesture.locationInView(mv)
            mv.convertPoint(point, toCoordinateFromView = mv).useContents {
                bridge.onEvent(clickEventJson(this.longitude, this.latitude, null, null))
            }
        }
    }

    override fun mapView(mapView: MKMapView, didSelectAnnotationView: MKAnnotationView) {
        val ann = didSelectAnnotationView.annotation as? MKPointAnnotation ?: return
        val title = ann.title ?: return
        if (title.isBlank()) return
        ann.coordinate.useContents {
            bridge.onEvent(clickEventJson(this.longitude, this.latitude, title, "poi"))
        }
        runCatching { mapView.deselectAnnotation(ann, animated = false) }
    }

    @Suppress("CONFLICTING_OVERLOADS", "PARAMETER_NAME_CHANGED_ON_OVERRIDE")
    @ObjCSignatureOverride
    override fun mapView(mapView: MKMapView, rendererForOverlay: MKOverlayProtocol): MKOverlayRenderer {
        val polyline = rendererForOverlay as? MKPolyline ?: return MKOverlayRenderer(rendererForOverlay)
        val r = MKPolylineRenderer(polyline).apply {
            setStrokeColor(UIColor.colorWithRed(0.102, green = 0.451, blue = 0.910, alpha = 1.0))
            setLineWidth(6.0)
        }
        return r
    }

    override fun mapView(mapView: MKMapView, regionDidChangeAnimated: Boolean) {
        val mark = kotlin.time.TimeSource.Monotonic.markNow()
        val sinceLast = lastCamMark?.elapsedNow()?.inWholeMilliseconds ?: Long.MAX_VALUE
        if (sinceLast < 180) return
        lastCamMark = mark
        runCatching {
            val heightPx = mapView.bounds.useContents { size.height }.coerceAtLeast(1.0)
            val metersPerPx = mapView.region.useContents { span.latitudeDelta * 110_574.0 / heightPx }
            mapView.centerCoordinate.useContents {
                val zoom = kotlin.math.log2(156543.03392 * kotlin.math.cos(this.latitude * kotlin.math.PI / 180.0) / metersPerPx)
                bridge.onEvent(
                    cameraEventJson(
                        this.longitude, this.latitude,
                        zoom.coerceIn(1.0, 22.0),
                        mapView.camera.heading, mapView.camera.pitch, metersPerPx,
                    ),
                )
            }
        }
    }
}
