package com.scriptura.metropulse.maps

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import android.widget.FrameLayout
import com.scriptura.metropulse.core.JsonNode
import com.scriptura.metropulse.core.parseJson
import com.scriptura.metropulse.update.httpGetString
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.HillshadeLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.layers.RasterLayer
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.android.style.sources.RasterDemSource
import org.maplibre.android.style.sources.RasterSource
import org.maplibre.android.style.sources.TileSet

/* ── Android native map canvas — MapLibre Native (no webview) ───────────
 * v1.10.0 replaces the old MapLibre-GL-JS-in-a-WebView canvas with the real
 * MapLibre Native engine rendering through AndroidView: native OpenGL
 * vector rendering, native gestures, native place tap lookup and TRUE
 * offline rendering from the installed PMTiles region (MapLibre Native has
 * read pmtiles:// files directly since 11.7). Same bridge protocol, same
 * styles (MapStyles — a direct port of the proven web style), same events. */

private const val TERRAIN_DEM = "https://s3.amazonaws.com/elevation-tiles-prod/terrarium/{z}/{x}/{y}.png"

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
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val engine = remember { AndroidMapEngine() }

    AndroidView(
        factory = { ctx ->
            runCatching { MapLibre.getInstance(ctx) }
            val mv = MapView(ctx)
            mv.layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT,
            )
            mv.onCreate(null)
            engine.attach(mv, bridge, scope)
            mv
        },
        modifier = modifier,
        update = { engine.configure(regionId, mapType, darkTheme, bounds) },
    )

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            val mv = engine.mapView ?: return@LifecycleEventObserver
            when (event) {
                Lifecycle.Event.ON_RESUME -> runCatching { mv.onResume() }
                Lifecycle.Event.ON_PAUSE -> runCatching { mv.onPause() }
                Lifecycle.Event.ON_START -> runCatching { mv.onStart() }
                Lifecycle.Event.ON_STOP -> runCatching { mv.onStop() }
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            engine.detach()
        }
    }
}

/** The MapLibre Native engine: owns the MapView, interprets every MapBridge
 *  command (MapOps) and posts camera/click/place events back. All MapLibre
 *  calls run on the main thread (mapView.post). */
private class AndroidMapEngine {

    var mapView: MapView? = null
        private set

    private var bridge: MapBridge? = null
    private var scope: CoroutineScope? = null
    private var mapRef: MapLibreMap? = null

    private var cfgRegionId: String = ""
    private var cfgMapType: String = "default"
    private var cfgDark: Boolean = false
    private var cfgBounds: List<Double> = emptyList()
    private var pendingFit: Boolean = true

    // bridge-layer state — survives style reloads
    private val markerFeatures = mutableListOf<String>()
    private var routeGeojson: String = MapStyles.emptyFeatureCollection()
    private var routeVisible: Boolean = false
    private var meLngLat: DoubleArray? = null
    private var buildingsOn: Boolean = false
    private val overlayState = HashMap<String, Boolean>()
    private var lastCamSent = 0L

    fun attach(mv: MapView, br: MapBridge, sc: CoroutineScope) {
        mapView = mv
        bridge = br
        scope = sc
        br.nativeHandler = { json -> mv.post { handleOp(json) } }
        mv.getMapAsync { map ->
            mapRef = map
            installListeners(map)
            applyStyle()
        }
    }

    fun detach() {
        bridge?.nativeHandler = null
        mapView?.let { mv ->
            runCatching { mv.onPause(); mv.onStop(); mv.onDestroy() }
        }
        mapView = null
        mapRef = null
    }

    fun configure(regionId: String, mapType: String, dark: Boolean, bounds: List<Double>) {
        val regionChanged = regionId != cfgRegionId
        val typeChanged = mapType != cfgMapType
        val themeChanged = dark != cfgDark
        val boundsChanged = bounds != cfgBounds
        cfgRegionId = regionId
        cfgMapType = mapType
        cfgDark = dark
        cfgBounds = bounds
        if (regionChanged || typeChanged || themeChanged) {
            if (regionChanged) pendingFit = true
            mapView?.post { applyStyle() }
        } else if (boundsChanged && bounds.size == 4) {
            mapView?.post { fitTo(bounds, 48, 13.0) }
        }
    }

    /* ── style pipeline ─────────────────────────────────────────────────── */

    private fun glyphsUrl(): String = "asset:///glyphs/{fontstack}/{range}.pbf"

    private fun regionPmtilesUrl(): String? {
        if (cfgRegionId.isBlank()) return null
        val path = MapRegionStore().regionFilePath(cfgRegionId, "map") ?: return null
        return if (path.startsWith("/")) "pmtiles://file://$path" else "pmtiles://file:///" + path
    }

    private fun applyStyle() {
        val map = mapRef ?: return
        val theme = if (cfgDark) "dark" else "light"
        val regionUrl = regionPmtilesUrl()

        when (cfgMapType) {
            "satellite" -> loadJsonStyle(
                map,
                mergeBridgeInto(MapStyles.satellite(theme, glyphsUrl()), theme),
                live = true,
                offlineRender = false,
            )
            "terrain" -> scope?.launch(Dispatchers.Default) {
                val terrainJson = fetchTerrainStyle(theme)
                mapView?.post {
                    if (terrainJson != null) {
                        loadJsonStyle(map, mergeBridgeInto(terrainJson, theme), live = true, offlineRender = false)
                    } else {
                        loadUrlStyle(map, MapStyles.defaultUrl(theme), live = true)
                    }
                }
            }
            else -> {
                if (regionUrl != null) {
                    loadJsonStyle(
                        map,
                        mergeBridgeInto(MapStyles.offline(regionUrl, theme, glyphsUrl()), theme),
                        live = false,
                        offlineRender = true,
                    )
                } else {
                    loadUrlStyle(map, MapStyles.defaultUrl(theme), live = true)
                }
            }
        }
    }

    /** Live default (liberty/dark) style from a URL; bridge layers are added
     *  at runtime after the style loads. */
    private fun loadUrlStyle(map: MapLibreMap, url: String, live: Boolean) {
        currentLive = live
        runCatching {
            map.setStyle(Style.Builder().fromUri(url)) { style -> onStyleLoaded(style, offlineRender = false) }
        }.onFailure {
            loadBareStyle(map)
        }
    }

    private fun loadJsonStyle(map: MapLibreMap, json: String, live: Boolean, offlineRender: Boolean) {
        currentLive = live
        runCatching {
            map.setStyle(Style.Builder().fromJson(json)) { style -> onStyleLoaded(style, offlineRender) }
        }.onFailure {
            loadUrlStyle(map, MapStyles.defaultUrl(if (cfgDark) "dark" else "light"), live = true)
        }
    }

    private fun loadBareStyle(map: MapLibreMap) {
        currentLive = false
        runCatching {
            map.setStyle(
                Style.Builder().fromJson(
                    """{"version":8,"sources":{},"layers":[{"id":"bg","type":"background","paint":{"background-color":"${if (cfgDark) "#0B1020" else "#F7F3EC"}"}}]}""",
                ),
            ) { style -> onStyleLoaded(style, offlineRender = false) }
        }
    }

    /** Terrain style — fetch the liberty/dark JSON, inject the terrarium DEM
     *  source, hillshade layer and the terrain root property (app.js
     *  resolveTerrainStyle parity). Null → fall back to the URL style. */
    private suspend fun fetchTerrainStyle(theme: String): String? {
        val raw = runCatching { httpGetString(MapStyles.defaultUrl(theme), 8000) }.getOrNull()
            ?: return null
        val root = runCatching { parseJson(raw) }.getOrNull() as? JsonNode.Obj ?: return null
        val glyphs = root.map["glyphs"] as? JsonNode.Str
        val withDem = HashMap(root.map)
        withDem["sources"] = addEntry(
            root.map["sources"] as? JsonNode.Obj,
            "dem",
            """{"type":"raster-dem","encoding":"terrarium","tiles":["$TERRAIN_DEM"],"tileSize":256,"maxzoom":15,"attribution":"Terrain © Mapzen, AWS Open Data"}""",
        )
        val layers = (withDem["layers"] as? JsonNode.Arr)?.items ?: return null
        val hillshade = parseJson(
            """{"id":"mp-hillshade","type":"hillshade","source":"dem","paint":{"hillshade-exaggeration":0.4}}""",
        ) ?: return null
        val insertAt = layers.indexOfFirst {
            (it as? JsonNode.Obj)?.map?.get("type") == JsonNode.Str("symbol")
        }
        val newLayers = layers.toMutableList()
        newLayers.add(if (insertAt >= 0) insertAt else newLayers.size, hillshade)
        withDem["layers"] = JsonNode.Arr(newLayers)
        withDem["terrain"] = parseJson("""{"source":"dem","exaggeration":1.35}""") ?: return null
        if (glyphs == null) withDem["glyphs"] = JsonNode.Str(MapStyles.OFM_FONTS)
        return serializeJson(JsonNode.Obj(withDem))
    }

    private fun addEntry(obj: JsonNode.Obj?, key: String, json: String): JsonNode.Obj {
        val base = obj?.map ?: emptyMap()
        val entry = runCatching { parseJson(json) }.getOrNull() ?: return JsonNode.Obj(base)
        return JsonNode.Obj(LinkedHashMap(base).apply { put(key, entry) })
    }

    private var currentLive: Boolean = true

    /** Injects the bridge sources + layers into a style JSON (offline /
     *  satellite styles) before parsing — app.js addBridgeLayers parity. */
    private fun mergeBridgeInto(styleJson: String, theme: String): String {
        val root = runCatching { parseJson(styleJson) }.getOrNull() as? JsonNode.Obj
            ?: return styleJson
        val newMap = HashMap(root.map)
        val sources = newMap["sources"] as? JsonNode.Obj ?: JsonNode.Obj(LinkedHashMap())
        val layers = newMap["layers"] as? JsonNode.Arr ?: JsonNode.Arr(emptyList())
        val bridgeSources = runCatching { parseJson(MapStyles.bridgeLayersJson(theme)) }.getOrNull() as? JsonNode.Obj
        if (bridgeSources != null) {
            val merged = LinkedHashMap(sources.map)
            bridgeSources.map.forEach { (k, v) -> if (!merged.containsKey(k)) merged[k] = v }
            newMap["sources"] = JsonNode.Obj(merged)
        }
        val bridgeLayers = runCatching { parseJson(MapStyles.bridgeStyleLayersJson(theme)) }.getOrNull() as? JsonNode.Arr
        if (bridgeLayers != null) {
            newMap["layers"] = JsonNode.Arr(layers.items + bridgeLayers.items)
        }
        return serializeJson(JsonNode.Obj(newMap))
    }

    private fun serializeJson(node: JsonNode): String = when (node) {
        is JsonNode.Obj -> node.map.entries.joinToString(",", "{", "}") { (k, v) ->
            "\"" + k + "\":" + serializeJson(v)
        }
        is JsonNode.Arr -> node.items.joinToString(",", "[", "]") { serializeJson(it) }
        is JsonNode.Str -> "\"" + node.value.replace("\\", "\\\\").replace("\"", "\\\"")
            .replace("\n", "\\n").replace("\r", "\\r") + "\""
        is JsonNode.Num -> {
            val l = node.value.toLong()
            if (node.value == l.toDouble()) l.toString() else node.value.toString()
        }
        is JsonNode.Bool -> node.value.toString()
        is JsonNode.Null -> "null"
    }

    private fun onStyleLoaded(style: Style, offlineRender: Boolean) {
        addBridgeLayersRuntime(style)
        restoreBridgeState(style)
        bridge?.onEvent(mapReadyEventJson(live = !offlineRender && currentLive, cfgRegionId, cfgMapType))
        bridge?.onEvent(styleModeEventJson(live = !offlineRender && currentLive))
        if (pendingFit && cfgBounds.size == 4) {
            pendingFit = false
            fitTo(cfgBounds, 48, 13.0)
        }
    }

    /* ── runtime bridge layers (for URL styles) ─────────────────────────── */

    private fun addBridgeLayersRuntime(style: Style) {
        runCatching {
            if (style.getSource("mp-me") == null) {
                style.addSource(GeoJsonSource("mp-me"))
                style.addLayer(
                    CircleLayer("mp-me-halo", "mp-me")
                        .withProperties(
                            PropertyFactory.circleRadius(18f),
                            PropertyFactory.circleColor("#1A73E8"),
                            PropertyFactory.circleOpacity(0.18f),
                            PropertyFactory.circlePitchAlignment(Property.CIRCLE_PITCH_ALIGNMENT_MAP),
                            PropertyFactory.visibility(Property.NONE),
                        ),
                )
                style.addLayer(
                    CircleLayer("mp-me-dot", "mp-me")
                        .withProperties(
                            PropertyFactory.circleRadius(9f),
                            PropertyFactory.circleColor("#1A73E8"),
                            PropertyFactory.circleOpacity(1f),
                            PropertyFactory.circleStrokeWidth(2.5f),
                            PropertyFactory.circleStrokeColor("#FFFFFF"),
                            PropertyFactory.circlePitchAlignment(Property.CIRCLE_PITCH_ALIGNMENT_MAP),
                            PropertyFactory.visibility(Property.NONE),
                        ),
                )
            }
            if (style.getSource("mp-markers") == null) {
                style.addSource(GeoJsonSource("mp-markers"))
                style.addLayer(
                    CircleLayer("mp-marker-dot", "mp-markers")
                        .withProperties(
                            PropertyFactory.circleRadius(8f),
                            PropertyFactory.circleColor(MapStyles.ACCENT),
                            PropertyFactory.circleOpacity(1f),
                            PropertyFactory.circleStrokeWidth(2.5f),
                            PropertyFactory.circleStrokeColor("#FFFFFF"),
                            PropertyFactory.circlePitchAlignment(Property.CIRCLE_PITCH_ALIGNMENT_MAP),
                        ),
                )
                style.addLayer(
                    SymbolLayer("mp-marker-label", "mp-markers")
                        .withProperties(
                            PropertyFactory.textField(Expression.toString(Expression.get("label"))),
                            PropertyFactory.textSize(12f),
                            PropertyFactory.textOffset(arrayOf(0f, 1.6f)),
                            PropertyFactory.textAnchor(Property.TEXT_ANCHOR_TOP),
                        ),
                )
            }
            if (style.getSource("mp-route") == null) {
                style.addSource(GeoJsonSource("mp-route"))
                style.addLayer(
                    LineLayer("mp-route-casing", "mp-route")
                        .withProperties(
                            PropertyFactory.lineColor("#0B3FA0"),
                            PropertyFactory.lineWidth(10f),
                            PropertyFactory.lineOpacity(0.9f),
                            PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
                            PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
                            PropertyFactory.visibility(Property.NONE),
                        ),
                )
                style.addLayer(
                    LineLayer("mp-route-main", "mp-route")
                        .withProperties(
                            PropertyFactory.lineColor("#1A73E8"),
                            PropertyFactory.lineWidth(6f),
                            PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
                            PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
                            PropertyFactory.visibility(Property.NONE),
                        ),
                )
            }
            if (style.getSource("mp-transit") == null) {
                style.addSource(
                    RasterSource(
                        "mp-transit",
                        TileSet(
                            "tilejson",
                            "https://a.tiles.openrailwaymap.org/standard/{z}/{x}/{y}.png",
                            "https://b.tiles.openrailwaymap.org/standard/{z}/{x}/{y}.png",
                            "https://c.tiles.openrailwaymap.org/standard/{z}/{x}/{y}.png",
                        ),
                        256,
                    ),
                )
                style.addLayer(
                    RasterLayer("mp-layer-transit", "mp-transit")
                        .withProperties(PropertyFactory.visibility(Property.NONE)),
                )
            }
            if (style.getSource("mp-biking") == null) {
                style.addSource(
                    RasterSource(
                        "mp-biking",
                        TileSet(
                            "tilejson",
                            "https://a.tile-cyclosm.openstreetmap.fr/cyclosm/{z}/{x}/{y}.png",
                            "https://b.tile-cyclosm.openstreetmap.fr/cyclosm/{z}/{x}/{y}.png",
                        ),
                        256,
                    ),
                )
                style.addLayer(
                    RasterLayer("mp-layer-biking", "mp-biking")
                        .withProperties(PropertyFactory.visibility(Property.NONE)),
                )
            }
            // 3D buildings over URL styles (offline style ships its own)
            if (style.getLayer("building-3d") == null) {
                val vecId = firstVectorSource(style)
                if (vecId != null) style.addLayer(FillExtrusion3d(vecId))
            }
        }
    }

    private fun firstVectorSource(style: Style): String? =
        style.sources.firstOrNull { it is org.maplibre.android.style.sources.VectorSource }?.id

/* ── state restore + data updates ──────────────────────────────────── */

    private fun restoreBridgeState(style: Style) {
        setSourceData(style, "mp-markers", markersJson())
        setSourceData(style, "mp-route", routeGeojson)
        val me = meLngLat
        if (me != null) setSourceData(style, "mp-me", meJson(me[0], me[1]))
        setLayerVisibility(style, "mp-route-main", routeVisible)
        setLayerVisibility(style, "mp-route-casing", routeVisible)
        setLayerVisibility(style, "mp-me-halo", me != null)
        setLayerVisibility(style, "mp-me-dot", me != null)
        overlayState.forEach { (id, on) -> setLayerVisibility(style, "mp-layer-$id", on) }
        setLayerVisibility(style, "building-3d", buildingsOn)
    }

    private fun setSourceData(style: Style, id: String, json: String) {
        val src = style.getSource(id) as? GeoJsonSource ?: return
        runCatching { src.setGeoJson(json) }
    }

    private fun setLayerVisibility(style: Style, layerId: String, visible: Boolean) {
        val layer = style.getLayer(layerId) ?: return
        runCatching {
            layer.setProperties(
                PropertyFactory.visibility(if (visible) Property.VISIBLE else Property.NONE),
            )
        }
    }

    private fun markersJson(): String = buildString {
        append("{\"type\":\"FeatureCollection\",\"features\":[")
        markerFeatures.forEachIndexed { i, f -> if (i > 0) append(","); append(f) }
        append("]}")
    }

    private fun meJson(lng: Double, lat: Double): String =
        """{"type":"FeatureCollection","features":[{"type":"Feature","geometry":{"type":"Point","coordinates":[$lng,$lat]}}]}"""

    /* ── camera helpers ─────────────────────────────────────────────────── */

    private fun fitTo(bounds: List<Double>, padding: Int, maxZoom: Double) {
        val map = mapRef ?: return
        val w = bounds[0]; val s = bounds[1]; val e = bounds[2]; val n = bounds[3]
        val (cx, cy) = boundsCenter(bounds)
        val zoom = fitZoomForBounds(
            mapView?.width?.toFloat()?.coerceAtLeast(360f) ?: 720f,
            mapView?.height?.toFloat()?.coerceAtLeast(360f) ?: 1200f,
            bounds,
            padding.toFloat(),
            maxZoom,
        )
        map.animateCamera(
            CameraUpdateFactory.newCameraPosition(
                CameraPosition.Builder()
                    .target(LatLng(cy, cx))
                    .zoom(zoom)
                    .bearing(0.0)
                    .tilt(0.0)
                    .build(),
            ),
            400,
        )
    }

    /* ── events ─────────────────────────────────────────────────────────── */

    private fun installListeners(map: MapLibreMap) {
        map.addOnCameraMoveListener {
            val now = System.currentTimeMillis()
            if (now - lastCamSent < 180) return@addOnCameraMoveListener
            lastCamSent = now
            val pos = map.cameraPosition
            val target = pos.target ?: return@addOnCameraMoveListener
            val mpp = metersPerPixel(target.latitude, pos.zoom.coerceAtLeast(0.0))
            bridge?.onEvent(
                cameraEventJson(
                    target.longitude, target.latitude,
                    pos.zoom, pos.bearing ?: 0.0, pos.tilt ?: 0.0, mpp,
                ),
            )
        }
        map.addOnMapClickListener { point ->
            val name = topNamedFeature(map, point)
            bridge?.onEvent(
                clickEventJson(point.longitude, point.latitude, name?.first, name?.second),
            )
            true
        }
    }

    /** Named feature at a tap point — app.js topNamedFeature parity. */
    private fun topNamedFeature(map: MapLibreMap, point: LatLng): Pair<String, String>? {
        return runCatching {
            val screen = map.projection.toScreenLocation(point)
            val feats = map.queryRenderedFeatures(screen)
            var any: Pair<String, String>? = null
            for (f in feats) {
                val props = f.properties() ?: continue
                val nameLatin = gsonStr(props, "name:latin")
                val name = nameLatin ?: gsonStr(props, "name") ?: continue
                val kind = gsonStr(props, "class") ?: gsonStr(props, "type") ?: "map"
                val p = name to kind
                return@runCatching p
            }
            any
        }.getOrNull()
    }

    private fun gsonStr(obj: com.google.gson.JsonObject, key: String): String? {
        val el = obj.get(key) ?: return null
        if (el.isJsonNull) return null
        val s = runCatching { el.asString }.getOrNull() ?: return null
        return s.takeUnless { it.isBlank() }
    }

    /* ── op dispatch ────────────────────────────────────────────────────── */

    private fun handleOp(json: String) {
        when (val op = runCatching { MapOps.parse(json) }.getOrNull() ?: return) {
            is MapOp.SetStyle -> {
                cfgMapType = op.type
                cfgDark = op.theme == "dark"
                applyStyle()
            }
            is MapOp.SetOfflineRegion -> {
                cfgRegionId = op.region
                if (op.bounds.size == 4) {
                    cfgBounds = op.bounds
                    pendingFit = true
                }
                applyStyle()
            }
            is MapOp.FitBounds -> {
                if (op.w != op.e && op.s != op.n) {
                    cfgBounds = listOf(op.w, op.s, op.e, op.n)
                    fitTo(cfgBounds, op.padding, op.maxZoom)
                }
            }
            is MapOp.FlyTo -> animateTo(LatLng(op.lat, op.lng), op.zoom, null, null, op.duration)
            is MapOp.FlyToCam -> animateTo(LatLng(op.lat, op.lng), op.zoom, op.bearing, op.pitch, op.duration)
            is MapOp.JumpTo -> {
                mapRef?.moveCamera(
                    CameraUpdateFactory.newCameraPosition(
                        CameraPosition.Builder().target(LatLng(op.lat, op.lng)).zoom(op.zoom).build(),
                    ),
                )
            }
            is MapOp.ZoomBy -> {
                val map = mapRef ?: return
                map.animateCamera(
                    CameraUpdateFactory.zoomTo((map.cameraPosition.zoom + op.delta).coerceIn(1.0, 22.0)),
                    250,
                )
            }
            is MapOp.ResetNorth -> retarget(bearing = 0.0)
            is MapOp.SetPitch -> retarget(tilt = if (op.enabled) 55.0 else 0.0)
            is MapOp.Buildings3d -> {
                buildingsOn = op.visible
                mapRef?.style?.let { setLayerVisibility(it, "building-3d", op.visible) }
            }
            is MapOp.Layer -> {
                overlayState[op.id] = op.visible
                mapRef?.style?.let { setLayerVisibility(it, "mp-layer-${op.id}", op.visible) }
            }
            is MapOp.Marker -> {
                markerFeatures.add(
                    """{"type":"Feature","geometry":{"type":"Point","coordinates":[${op.lng},${op.lat}]},"properties":{"label":${jsonStr(op.label)}}}""",
                )
                mapRef?.style?.let { setSourceData(it, "mp-markers", markersJson()) }
            }
            is MapOp.MarkersClear -> {
                markerFeatures.clear()
                mapRef?.style?.let { setSourceData(it, "mp-markers", markersJson()) }
            }
            is MapOp.Route -> {
                routeGeojson = op.geojson
                routeVisible = true
                mapRef?.style?.let {
                    setSourceData(it, "mp-route", op.geojson)
                    setLayerVisibility(it, "mp-route-main", true)
                    setLayerVisibility(it, "mp-route-casing", true)
                }
                if (op.bounds.size == 4) fitTo(op.bounds, 64, 16.0)
            }
            is MapOp.RouteClear -> {
                routeGeojson = MapStyles.emptyFeatureCollection()
                routeVisible = false
                mapRef?.style?.let {
                    setSourceData(it, "mp-route", routeGeojson)
                    setLayerVisibility(it, "mp-route-main", false)
                    setLayerVisibility(it, "mp-route-casing", false)
                }
            }
            is MapOp.MyLocation -> {
                meLngLat = doubleArrayOf(op.lng, op.lat)
                mapRef?.style?.let {
                    setSourceData(it, "mp-me", meJson(op.lng, op.lat))
                    setLayerVisibility(it, "mp-me-halo", true)
                    setLayerVisibility(it, "mp-me-dot", true)
                }
                if (op.follow) {
                    val map = mapRef ?: return
                    map.animateCamera(
                        CameraUpdateFactory.newCameraPosition(
                            CameraPosition.Builder()
                                .target(LatLng(op.lat, op.lng))
                                .zoom(map.cameraPosition.zoom.coerceAtLeast(16.5))
                                .bearing(map.cameraPosition.bearing ?: 0.0)
                                .tilt(map.cameraPosition.tilt ?: 0.0)
                                .build(),
                        ),
                        600,
                    )
                }
            }
            is MapOp.MyLocationHide -> {
                meLngLat = null
                mapRef?.style?.let {
                    setLayerVisibility(it, "mp-me-halo", false)
                    setLayerVisibility(it, "mp-me-dot", false)
                }
            }
            is MapOp.QueryRegionPlaces -> {
                val br = bridge ?: return
                val region = cfgRegionId
                if (region.isBlank()) {
                    br.onEvent(placesEventJson(emptyList()))
                    return
                }
                val path = MapRegionStore().regionFilePath(region, "map") ?: run {
                    br.onEvent(placesEventJson(emptyList()))
                    return
                }
                scope?.launch(Dispatchers.Default) {
                    val hits = runCatching {
                        RegionPlaceIndex.search(path, op.query).map {
                            PlaceHit(it.name, it.kind, it.lat, it.lng)
                        }
                    }.getOrDefault(emptyList())
                    br.onEvent(placesEventJson(hits))
                }
            }
            is MapOp.Unknown -> {}
        }
    }

    private fun animateTo(target: LatLng, zoom: Double?, bearing: Double?, tilt: Double?, durationMs: Int) {
        val map = mapRef ?: return
        val b = CameraPosition.Builder().target(target)
        b.zoom(zoom ?: map.cameraPosition.zoom)
        b.bearing(bearing ?: map.cameraPosition.bearing ?: 0.0)
        b.tilt(tilt ?: map.cameraPosition.tilt ?: 0.0)
        map.animateCamera(CameraUpdateFactory.newCameraPosition(b.build()), durationMs.coerceIn(150, 2500))
    }

    private fun retarget(bearing: Double? = null, tilt: Double? = null) {
        val map = mapRef ?: return
        val b = CameraPosition.Builder().target(map.cameraPosition.target ?: return)
        b.zoom(map.cameraPosition.zoom)
        b.bearing(bearing ?: map.cameraPosition.bearing ?: 0.0)
        b.tilt(tilt ?: map.cameraPosition.tilt ?: 0.0)
        map.animateCamera(CameraUpdateFactory.newCameraPosition(b.build()), 350)
    }

    private fun jsonStr(s: String): String = "\"" +
        s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n") + "\""
}

/** The 3D-building fill-extrusion layer added over live URL styles. */
private fun FillExtrusion3d(vecId: String) =
    org.maplibre.android.style.layers.FillExtrusionLayer("building-3d", vecId)
        .withProperties(
            PropertyFactory.fillExtrusionColor("#D8CBB4"),
            PropertyFactory.fillExtrusionHeight(Expression.coalesce(Expression.get("render_height"), Expression.literal(8.0))),
            PropertyFactory.fillExtrusionBase(Expression.coalesce(Expression.get("render_min_height"), Expression.literal(0.0))),
            PropertyFactory.fillExtrusionOpacity(0.85f),
            PropertyFactory.visibility(Property.NONE),
        )
