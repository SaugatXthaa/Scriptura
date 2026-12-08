package com.scriptura.metropulse.maps

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.UIKitView
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.ObjCAction
import kotlinx.cinterop.ObjCSignatureOverride
import kotlinx.cinterop.allocArray
import kotlinx.cinterop.convert
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.useContents
import kotlin.math.pow
import platform.CoreGraphics.CGRectMake
import platform.CoreLocation.CLLocationCoordinate2D
import platform.CoreLocation.CLLocationCoordinate2DMake
import platform.Foundation.NSSelectorFromString
import platform.MapKit.MKAnnotationView
import platform.MapKit.MKMapView
import platform.MapKit.MKMapViewDelegateProtocol
import platform.MapKit.MKMapType
import platform.MapKit.MKMapCamera
import platform.MapKit.MKOverlayProtocol
import platform.MapKit.MKOverlayRenderer
import platform.MapKit.MKPointAnnotation
import platform.MapKit.MKPolyline
import platform.MapKit.MKPolylineRenderer
import platform.MapKit.MKUserTrackingMode
import platform.UIKit.UIColor
import platform.UIKit.UIGestureRecognizer
import platform.UIKit.UIGestureRecognizerStateEnded
import platform.UIKit.UITapGestureRecognizer
import platform.UIKit.UIUserInterfaceStyle
import platform.darwin.NSObject
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue
import platform.Foundation.NSDate

/* ── iOS native map canvas — Apple MapKit (no webview) ──────────────────
 * v1.10.0 replaces the old MapLibre-GL-JS-in-a-WKWebView canvas with the
 * REAL Apple Maps engine (MKMapView): Apple's vector map, place POIs,
 * satellite imagery, flyover 3D terrain and buildings, dark mode — the
 * literal "like Apple Maps" rendering. No external framework is linked, so
 * the framework-free kt.ipa pipeline stays exactly as it is.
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
    private var lastCamSent = 0L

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
                "satellite" -> MKMapType.MKMapTypeSatellite
                "terrain" -> MKMapType.MKMapTypeStandard
                else -> if (dark) MKMapType.MKMapTypeMutedStandard else MKMapType.MKMapTypeStandard
            }
            mv.overrideUserInterfaceStyle =
                if (dark) UIUserInterfaceStyle.UIUserInterfaceStyleDark
                else UIUserInterfaceStyle.UIUserInterfaceStyleLight
        }
    }

    /* ── camera helpers ─────────────────────────────────────────────────── */

    private fun viewportWidth(mv: MKMapView): Double =
        mv.bounds.useContents { size.width }.coerceAtLeast(320.0)

    private fun fitToBounds(mv: MKMapView, bounds: List<Double>, padding: Double, maxZoom: Double) {
        runCatching {
            val w = bounds[0]; val s = bounds[1]; val e = bounds[2]; val n = bounds[3]
            val (cx, cy) = boundsCenter(bounds)
            val zoom = fitZoomForBounds(
                viewportWidth(mv).toFloat(),
                mv.bounds.useContents { size.height }.coerceAtLeast(320.0).toFloat(),
                bounds,
                padding.toFloat(),
                maxZoom,
            )
            val viewportM = metersPerPixel(cy, zoom) * viewportWidth(mv)
            val camera = MKMapCamera.cameraLookingAtCenterCoordinate(
                centerCoordinate = CLLocationCoordinate2DMake(cy, cx),
                fromEyeCoordinate = CLLocationCoordinate2DMake(cy, cx),
                forAltitude = viewportM * 1.2,
                pitch = 0.0,
                heading = 0.0,
            )
            mv.setCamera(camera, animated = true)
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
            val camera = MKMapCamera.cameraLookingAtCenterCoordinate(
                centerCoordinate = CLLocationCoordinate2DMake(lat, lng),
                fromEyeCoordinate = CLLocationCoordinate2DMake(lat, lng),
                forAltitude = dist * 1.2,
                pitch = (pitch ?: mv.camera.pitch).coerceIn(0.0, 80.0),
                heading = bearing ?: mv.camera.heading,
            )
            mv.setCamera(camera, animated = animated)
        }
    }

    private fun zoomBy(mv: MKMapView, delta: Int) {
        runCatching {
            val factor = 2.0.pw(-delta.toDouble())
            val dist = mv.centerCoordinateDistance * factor
            val c = mv.camera
            val camera = MKMapCamera.cameraLookingAtCenterCoordinate(
                centerCoordinate = mv.centerCoordinate,
                fromEyeCoordinate = mv.centerCoordinate,
                forAltitude = dist,
                pitch = c.pitch,
                heading = c.heading,
            )
            mv.setCamera(camera, animated = true)
        }
    }

    private fun Double.pw(e: Double): Double = this.pow(e)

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
            is MapOp.ResetNorth -> {
                val c = mv.camera
                val cam = MKMapCamera.cameraLookingAtCenterCoordinate(
                    centerCoordinate = mv.centerCoordinate,
                    fromEyeCoordinate = mv.centerCoordinate,
                    forAltitude = mv.centerCoordinateDistance,
                    pitch = c.pitch,
                    heading = 0.0,
                )
                mv.setCamera(cam, animated = true)
            }
            is MapOp.SetPitch -> {
                val c = mv.camera
                val cam = MKMapCamera.cameraLookingAtCenterCoordinate(
                    centerCoordinate = mv.centerCoordinate,
                    fromEyeCoordinate = mv.centerCoordinate,
                    forAltitude = mv.centerCoordinateDistance,
                    pitch = if (op.enabled) 55.0 else 0.0,
                    heading = c.heading,
                )
                mv.setCamera(cam, animated = true)
            }
            is MapOp.Buildings3d -> mv.showsBuildings = op.visible
            is MapOp.Layer -> { /* Apple's own layer set — no overlay toggles */ }
            is MapOp.Marker -> {
                val ann = MpMarkerAnnotation().apply {
                    mpLabel = op.label
                    coordinate = CLLocationCoordinate2DMake(op.lat, op.lng)
                    title = op.label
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
                        val arr = allocArray<CLLocationCoordinate2D>(coords.size)
                        coords.forEachIndexed { i, c ->
                            (arr + i).pointed.latitude = c[1]
                            (arr + i).pointed.longitude = c[0]
                        }
                        MKPolyline.polylineWithCoordinates(arr, coords.size.convert())
                    }
                    mv.addOverlay(line)
                    routeOverlay = line
                    if (op.bounds.size == 4) fitToBounds(mv, op.bounds, 64.0, 16.0)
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
                mv.setUserTrackingMode(MKUserTrackingMode.MKUserTrackingModeNone, animated = false)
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
                kotlinx.coroutines.GlobalScope.launch(kotlinx.coroutines.Dispatchers.Default) {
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

    @ObjCSignatureOverride
    override fun mapView(mapView: MKMapView, didSelectAnnotationView: MKAnnotationView) {
        val ann = didSelectAnnotationView.annotation as? MKPointAnnotation ?: return
        val title = ann.title ?: return
        if (title.isBlank()) return
        ann.coordinate.useContents {
            bridge.onEvent(clickEventJson(this.longitude, this.latitude, title, "poi"))
        }
        runCatching { mapView.deselectAnnotation(ann, animated = false) }
    }

    @ObjCSignatureOverride
    override fun mapView(mapView: MKMapView, rendererFor: MKOverlayProtocol): MKOverlayRenderer {
        if (rendererFor is MKPolyline) {
            val r = MKPolylineRenderer(rendererFor)
            r.strokeColor = UIColor.colorWithRed(0.102, green = 0.451, blue = 0.910, alpha = 1.0)
            r.lineWidth = 6.0
            return r
        }
        return MKOverlayRenderer(rendererFor)
    }

    @ObjCSignatureOverride
    override fun mapView(mapView: MKMapView, regionDidChangeAnimated: Boolean) {
        val now = (NSDate().timeIntervalSince1970 * 1000).toLong()
        if (now - lastCamSent < 180) return
        lastCamSent = now
        runCatching {
            val heightPx = mapView.bounds.useContents { size.height }.coerceAtLeast(1.0)
            val metersPerPx = mapView.region.useContents { span.latitudeDelta * 110_574.0 / heightPx }
            mapView.centerCoordinate.useContents {
                val zoom = kotlin.math.log2(156543.03392 * kotlin.math.cos(this.latitude * Math.PI / 180.0) / metersPerPx)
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
