package com.scriptura.metropulse.maps

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.scriptura.metropulse.core.ScBody
import com.scriptura.metropulse.core.ScDisplay
import com.scriptura.metropulse.ui.ScCheckIcon
import com.scriptura.metropulse.ui.ScCloseIcon
import com.scriptura.metropulse.ui.ScSearchIcon
import com.scriptura.metropulse.ui.scColors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/* ── Maps — a full Google/Apple-Maps-class screen ────────────────────────
 * The MapLibre canvas fills the ENTIRE screen (edge to edge, behind the
 * status bar — no header rows squeezing it) and every visible control is a
 * native Compose overlay: floating search pill with live results, round
 * button stack (layers / 3D / my-location / zoom / compass), scale bar,
 * place card with Directions, route panel with turn steps, voice-guidance
 * navigation, night mode and the offline region manager. */

private val MAP_TYPES = listOf(
    "default" to "Default",
    "satellite" to "Satellite",
    "terrain" to "Terrain",
)

@Composable
fun MapsScreen(dark: Boolean, onClose: () -> Unit) {
    val theme = scColors()
    val scope = rememberCoroutineScope()
    val controller = remember(scope) { MapsController(scope) }
    val store = remember { MapRegionStore() }
    val bridge = remember(scope) { MapBridge(scope) }
    val location = remember { MapLocationProvider() }
    val tts = remember { MapTts() }
    val guidance = remember(tts) { VoiceGuidance(tts) }

    var selectedId by remember { mutableStateOf<String?>(null) }
    var showRegions by remember { mutableStateOf(false) }
    var showLayers by remember { mutableStateOf(false) }
    var mapType by remember { mutableStateOf("default") }
    var reloadKey by remember { mutableIntStateOf(0) }

    /* search */
    var query by remember { mutableStateOf("") }
    var searching by remember { mutableStateOf(false) }
    var onlineResults by remember { mutableStateOf<List<MapSearchResult>>(emptyList()) }
    var suppressSearch by remember { mutableStateOf(false) }

    /* place card */
    var place by remember { mutableStateOf<MapSearchResult?>(null) }
    var locating by remember { mutableStateOf(false) }

    /* route + navigation */
    var routeProfile by remember { mutableStateOf(RouteProfile.DRIVE) }
    var route by remember { mutableStateOf<MapRoute?>(null) }
    var routeLoading by remember { mutableStateOf(false) }
    var routeError by remember { mutableStateOf<String?>(null) }
    var showSteps by remember { mutableStateOf(false) }
    var navigating by remember { mutableStateOf(false) }

    /* my location */
    var myLocationOn by remember { mutableStateOf(false) }
    var myLoc by remember { mutableStateOf(doubleArrayOf(0.0, 0.0)) }
    var locationJob by remember { mutableStateOf<Job?>(null) }
    // navigation HUD state (Google-Maps-class turn-by-turn)
    var nav by remember { mutableStateOf<NavInfo?>(null) }
    var speedKmh by remember { mutableStateOf(0f) }
    var voiceOn by remember { mutableStateOf(true) }
    var lastFixMark by remember { mutableStateOf<kotlin.time.TimeSource.Monotonic.ValueTimeMark?>(null) }
    var lastFixLoc by remember { mutableStateOf(doubleArrayOf(0.0, 0.0)) }

    /* overlays + 3D */
    var layerTransit by remember { mutableStateOf(false) }
    var layerBiking by remember { mutableStateOf(false) }
    var layerStreet by remember { mutableStateOf(false) }
    var buildings by remember { mutableStateOf(false) }
    var pitch3d by remember { mutableStateOf(false) }

    var toast by remember { mutableStateOf<String?>(null) }

    /* ═══ handlers (declared BEFORE the UI that references them) ══════ */

    fun requestRoute(destination: MapSearchResult?, profile: RouteProfile) {
        val dest = destination
        val from = if (myLoc[0] != 0.0 || myLoc[1] != 0.0) {
            Pair(myLoc[0], myLoc[1])
        } else {
            Pair(bridge.camera.lat, bridge.camera.lng)
        }
        val to = dest?.let { Pair(it.lat, it.lng) }
        if (to == null) {
            routeError = "Pick a destination first."
            return
        }
        routeLoading = true
        routeError = null
        val regionForRouting = if (controller.isInstalled(selectedId)) selectedId else null
        scope.launch {
            val fetched = runCatching {
                MapRouting.route(profile, from.first, from.second, to.first, to.second, regionForRouting)
            }.getOrNull()
            routeLoading = false
            if (fetched == null) {
                routeError = "Couldn't find a route — connect to the internet, or download this region for offline routing."
            } else {
                route = fetched
                if (fetched.offline) {
                    toast = "Offline route — computed on your phone"
                }
                bridge.route(fetched.geojson, fetched.bounds)
                showSteps = false
            }
        }
    }

    fun stopNavigation() {
        navigating = false
        nav = null
        speedKmh = 0f
        guidance.stop()
        location.stop()
    }

    fun onFix(lat: Double, lng: Double, follow: Boolean) {
        myLoc[0] = lat; myLoc[1] = lng
        bridge.myLocation(lng, lat, follow = follow)
        // speed from consecutive fixes (m/s → km/h), smoothed
        val mark = kotlin.time.TimeSource.Monotonic.markNow()
        val prevMark = lastFixMark
        val prev = lastFixLoc
        if (prevMark != null && (prev[0] != 0.0 || prev[1] != 0.0)) {
            val dt = prevMark.elapsedNow().inWholeMilliseconds / 1000.0
            if (dt > 0.5 && dt < 30.0) {
                val mps = haversineM(prev[0], prev[1], lat, lng) / dt
                val kmh = (mps * 3.6).toFloat()
                speedKmh = if (kmh < 3f) 0f else (speedKmh * 0.6f + kmh * 0.4f).coerceAtMost(200f)
            }
        }
        lastFixMark = mark
        lastFixLoc[0] = lat; lastFixLoc[1] = lng
        if (navigating) {
            guidance.onLocation(lat, lng, route)
            nav = guidance.navInfo(lat, lng, route)
            bridge.flyToCam(lng, lat, zoom = 17.0, bearing = 0.0, pitch = 45.0, duration = 500)
        }
    }

    fun beginMyLocation() {
        myLocationOn = true
        locationJob = scope.launch {
            location.start { lat, lng, _, _ -> onFix(lat, lng, follow = false) }
        }
        toast = "Finding your location…"
    }

    fun startNavigation() {
        val r = route ?: return
        navigating = true
        nav = null
        guidance.begin(r)
        if (!voiceOn) guidance.mute()
        locationJob = scope.launch {
            location.start { lat, lng, _, _ -> onFix(lat, lng, follow = true) }
        }
    }

    fun toggleMyLocation() {
        if (myLocationOn) {
            myLocationOn = false
            location.stop()
            bridge.myLocationHide()
            if (navigating) stopNavigation()
        } else if (location.hasPermission()) {
            beginMyLocation()
        } else {
            location.requestPermission { granted ->
                if (granted) beginMyLocation()
                else toast = "Location permission needed for My Location"
            }
        }
    }

    /* ═══ one-time bootstrap ══════════════════════════════════════════ */

    LaunchedEffect(Unit) {
        store.ensureBundledDemoRegion()
        controller.refreshCatalog()
        controller.refreshInstalled()
        if (selectedId == null) selectedId = controller.pickDefaultRegion()
    }

    /* the catalog completes async — re-pick once entries arrive */
    LaunchedEffect(controller.entries.size, controller.installed.size) {
        if (selectedId == null) selectedId = controller.pickDefaultRegion()
    }

    /* toast auto-dismiss */
    LaunchedEffect(toast) {
        if (toast != null) {
            delay(4200)
            if (toast != null) toast = null
        }
    }

    /* map tap → place card (name from rendered features, reverse geocode) */
    LaunchedEffect(Unit) {
        bridge.onMapTap = { tap ->
            scope.launch {
                place = MapSearchResult(
                    name = tap.name ?: "Dropped pin",
                    detail = "",
                    lat = tap.lat, lng = tap.lng,
                    kind = tap.kind ?: "pin",
                )
                bridge.marker(tap.lng, tap.lat, "")
                if (tap.name == null) {
                    locating = true
                    val rev = runCatching {
                        MapSearch.reverseGeocode(tap.lat, tap.lng)
                    }.getOrNull()
                    locating = false
                    if (rev != null) {
                        place = rev
                        bridge.marker(rev.lng, rev.lat, "")
                    }
                }
            }
        }
    }

    /* live search: debounce 350 ms — Photon + offline region matches */
    LaunchedEffect(query) {
        val q = query.trim()
        if (q.length < 2) {
            onlineResults = emptyList()
            searching = false
            return@LaunchedEffect
        }
        if (suppressSearch) {
            suppressSearch = false
            return@LaunchedEffect
        }
        searching = true
        delay(350)
        if (q != query.trim()) return@LaunchedEffect
        bridge.queryRegionPlaces(q)
        val hits = runCatching { MapSearch.geocode(q) }.getOrDefault(emptyList())
        onlineResults = hits
        searching = false
    }

    /* offline region switch → canvas fallback style + fit */
    LaunchedEffect(selectedId, controller.installed.size, reloadKey) {
        val entry = controller.entryFor(selectedId)
        if (entry != null && controller.isInstalled(selectedId) && entry.boundsValid) {
            bridge.setOfflineRegion(entry.id, entry.bounds)
        }
    }

    /* map type switch → live style command */
    LaunchedEffect(mapType, dark) {
        bridge.setStyle(mapType, if (dark) "dark" else "light")
    }

    /* ═══ UI ══════════════════════════════════════════════════════════ */

    Box(Modifier.fillMaxSize().background(theme.background)) {

        /* the canvas — NATIVE map engine, full bleed edge to edge
         * (Android: MapLibre Native · iOS: Apple MapKit) */
        PlatformMapCanvas(
            regionId = if (controller.isInstalled(selectedId)) selectedId.orEmpty() else "",
            mapType = mapType,
            darkTheme = dark,
            bounds = if (controller.isInstalled(selectedId)) {
                controller.entryFor(selectedId)?.bounds.orEmpty()
            } else emptyList(),
            reloadKey = reloadKey,
            bridge = bridge,
            modifier = Modifier.fillMaxSize(),
        )

        /* ── NAVIGATION HUD (Google-Maps-class turn-by-turn) ────────── */
        if (navigating) {
            NavigationHud(
                nav = nav,
                speedKmh = speedKmh,
                voiceOn = voiceOn,
                onToggleVoice = {
                    voiceOn = !voiceOn
                    if (voiceOn) guidance.unmute() else guidance.mute()
                },
                onEnd = { stopNavigation(); navigating = false },
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
            )
        }

        /* ── TOP: close + search pill + results dropdown ────────────── */
        androidx.compose.animation.AnimatedVisibility(
            visible = !navigating,
            modifier = Modifier.align(Alignment.TopCenter),
            enter = fadeIn(),
            exit = fadeOut(),
        ) {
        Column(
            Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                MapRoundButton(
                    icon = { m, c -> ScCloseIcon(m, c) },
                    tint = theme.foreground,
                ) { onClose() }
                Spacer(Modifier.width(10.dp))
                Row(
                    Modifier
                        .weight(1f)
                        .heightIn(min = 44.dp)
                        .clip(RoundedCornerShape(24.dp))
                        .background(theme.card)
                        .border(0.5.dp, theme.border.copy(alpha = 0.5f), RoundedCornerShape(24.dp))
                        .shadow(6.dp, RoundedCornerShape(24.dp))
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ScSearchIcon(Modifier.size(16.dp), theme.mutedFg)
                    Spacer(Modifier.width(10.dp))
                    Box(Modifier.weight(1f)) {
                        if (query.isEmpty()) {
                            Text(
                                "Search Maps",
                                fontFamily = ScBody,
                                fontSize = 14.sp,
                                color = theme.mutedFg,
                            )
                        }
                        BasicTextField(
                            value = query,
                            onValueChange = { query = it },
                            singleLine = true,
                            textStyle = TextStyle(
                                fontFamily = ScBody,
                                fontSize = 14.sp,
                                color = theme.foreground,
                            ),
                            cursorBrush = SolidColor(theme.accent),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    if (query.isNotEmpty()) {
                        Spacer(Modifier.width(8.dp))
                        Box(
                            Modifier
                                .size(22.dp)
                                .clickable {
                                    query = ""
                                    onlineResults = emptyList()
                                    place = null
                                    route = null
                                    routeError = null
                                    bridge.markersClear()
                                    bridge.routeClear()
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            ScCloseIcon(Modifier.size(16.dp), theme.mutedFg)
                        }
                    }
                }
            }

            /* merged results: offline region hits first, then Photon */
            val merged = onlineResults + bridge.offlinePlaces.map {
                MapSearchResult(it.name, "Offline region", it.lat, it.lng, it.kind, offline = true)
            }
            AnimatedVisibility(visible = merged.isNotEmpty() && query.trim().length >= 2) {
                Column(
                    Modifier
                        .padding(top = 8.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(theme.card)
                        .border(0.5.dp, theme.border.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
                        .shadow(8.dp, RoundedCornerShape(16.dp))
                        .heightIn(max = 320.dp),
                ) {
                    LazyColumn {
                        items(merged) { hit ->
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        suppressSearch = true
                                        place = hit
                                        query = hit.name
                                        onlineResults = emptyList()
                                        bridge.markersClear()
                                        bridge.flyTo(hit.lng, hit.lat, zoom = 15.5)
                                        bridge.marker(hit.lng, hit.lat, hit.name)
                                    }
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        hit.name,
                                        fontFamily = ScBody,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = theme.foreground,
                                    )
                                    if (hit.detail.isNotBlank()) {
                                        Text(
                                            hit.detail,
                                            fontFamily = ScBody,
                                            fontSize = 11.sp,
                                            color = theme.mutedFg,
                                        )
                                    }
                                }
                                if (hit.offline) {
                                    Text(
                                        "OFFLINE",
                                        fontFamily = ScBody,
                                        fontSize = 9.sp,
                                        letterSpacing = 1.sp,
                                        color = theme.accent,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        }

        /* ── RIGHT: control stack ───────────────────────────────────── */
        androidx.compose.animation.AnimatedVisibility(
            visible = !navigating,
            modifier = Modifier.align(Alignment.CenterEnd),
            enter = fadeIn(),
            exit = fadeOut(),
        ) {
        Column(
            Modifier
                .padding(end = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            MapRoundButton(
                icon = { m, c -> LayersGlyph(m, c) },
                tint = theme.foreground,
            ) { showLayers = true }
            MapRoundButton(
                icon = { m, c -> CubeGlyph(m, c) },
                tint = if (pitch3d) theme.accent else theme.foreground,
            ) {
                pitch3d = !pitch3d
                bridge.setPitch(pitch3d)
            }
            MapRoundButton(
                icon = { m, c -> TargetGlyph(m, c) },
                tint = if (myLocationOn) theme.accent else theme.foreground,
            ) { toggleMyLocation() }
            MapRoundButton(
                icon = { m, c -> PlusGlyph(m, c) },
                tint = theme.foreground,
            ) { bridge.zoomBy(1) }
            MapRoundButton(
                icon = { m, c -> MinusGlyph(m, c) },
                tint = theme.foreground,
            ) { bridge.zoomBy(-1) }
            AnimatedVisibility(
                visible = kotlin.math.abs(bridge.camera.bearing) > 1.0,
                enter = fadeIn(),
                exit = fadeOut(),
            ) {
                MapRoundButton(
                    icon = { m, c -> CompassGlyph(m, c) },
                    tint = theme.foreground,
                ) { bridge.resetNorth() }
            }
        }

        }

        /* ── scale bar (bottom-left) ────────────────────────────────── */
        val scaleM = bridge.camera.scaleBarMeters()
        if (scaleM > 0) {
            Row(
                Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 14.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(theme.card.copy(alpha = 0.85f))
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.width(44.dp).height(8.dp)) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(2.dp)
                            .align(Alignment.Center)
                            .background(theme.foreground.copy(alpha = 0.8f)),
                    )
                    Box(
                        Modifier
                            .width(1.5.dp)
                            .height(7.dp)
                            .align(Alignment.CenterStart)
                            .background(theme.foreground.copy(alpha = 0.8f)),
                    )
                    Box(
                        Modifier
                            .width(1.5.dp)
                            .height(7.dp)
                            .align(Alignment.CenterEnd)
                            .background(theme.foreground.copy(alpha = 0.8f)),
                    )
                }
                Spacer(Modifier.width(6.dp))
                Text(
                    formatDistance(scaleM),
                    fontFamily = ScBody,
                    fontSize = 10.sp,
                    color = theme.foreground,
                )
            }
        }

        /* ── status toast ───────────────────────────────────────────── */
        val statusMsg = when {
            toast != null -> toast
            !bridge.liveMode && bridge.mapReady -> "Offline — showing the downloaded region"
            !bridge.mapReady -> "Loading map…"
            else -> null
        }
        AnimatedVisibility(
            visible = statusMsg != null,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 130.dp),
            enter = fadeIn(),
            exit = fadeOut(),
        ) {
            Text(
                statusMsg.orEmpty(),
                fontFamily = ScBody,
                fontSize = 11.sp,
                color = theme.foreground,
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .background(theme.card.copy(alpha = 0.92f))
                    .border(0.5.dp, theme.border.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            )
        }

        /* ── BOTTOM: place card ↔ route panel ───────────────────────── */
        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 8.dp),
        ) {
            AnimatedVisibility(
                visible = place != null && route == null && routeError == null && !routeLoading,
                enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
                exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
            ) {
                PlaceCard(
                    place = place,
                    locating = locating,
                    onDismiss = {
                        place = null
                        bridge.markersClear()
                    },
                    onDirections = {
                        val p = place
                        place = null
                        if (p != null) requestRoute(p, routeProfile)
                    },
                )
            }
            AnimatedVisibility(
                visible = route != null || routeLoading || routeError != null,
                enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
                exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
            ) {
                RoutePanel(
                    route = route,
                    loading = routeLoading,
                    error = routeError,
                    profile = routeProfile,
                    navigating = navigating,
                    showSteps = showSteps,
                    onProfile = { p ->
                        routeProfile = p
                        val dest = place ?: route?.endPlace()
                        if (dest != null) requestRoute(dest, p)
                    },
                    onStart = { startNavigation() },
                    onStop = { stopNavigation() },
                    onToggleSteps = { showSteps = !showSteps },
                    onClear = {
                        route = null
                        routeError = null
                        showSteps = false
                        navigating = false
                        guidance.stop()
                        bridge.routeClear()
                    },
                )
            }
        }
    }

    /* ── dialogs ────────────────────────────────────────────────────── */
    if (showRegions) {
        RegionManagerDialog(
            controller = controller,
            selectedId = selectedId,
            onSelect = { id ->
                selectedId = id
                reloadKey++
                showRegions = false
            },
            onDismiss = { showRegions = false },
        )
    }
    if (showLayers) {
        LayersDialog(
            mapType = mapType,
            pitch3d = pitch3d,
            buildings = buildings,
            transit = layerTransit,
            biking = layerBiking,
            street = layerStreet,
            onMapType = {
                mapType = it
                bridge.setStyle(it, if (dark) "dark" else "light")
            },
            onPitch = {
                pitch3d = it
                bridge.setPitch(it)
            },
            onBuildings = {
                buildings = it
                bridge.buildings3d(it)
            },
            onLayer = { id, visible ->
                when (id) {
                    "transit" -> layerTransit = visible
                    "biking" -> layerBiking = visible
                    "street" -> layerStreet = visible
                }
                bridge.layer(id, visible)
            },
            onDismiss = { showLayers = false },
        )
    }
}

/** End-point approximation of a route for re-routing with another profile. */
private fun MapRoute.endPlace(): MapSearchResult? {
    if (bounds.size != 4) return null
    return MapSearchResult(
        name = "Route destination",
        detail = "",
        lat = bounds[3], lng = bounds[2],
        kind = "pin",
    )
}

/* ── round map control button (Google-Maps-style floating circle) ──────── */

@Composable
private fun MapRoundButton(
    icon: @Composable (Modifier, Color) -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    tint: Color? = null,
    /* onClick LAST so call sites can use a trailing lambda */
    onClick: () -> Unit,
) {
    val theme = scColors()
    Box(
        modifier
            .size(size)
            .clip(CircleShape)
            .background(theme.card.copy(alpha = 0.96f))
            .border(0.5.dp, theme.border.copy(alpha = 0.5f), CircleShape)
            .shadow(4.dp, CircleShape)
            .clickable { onClick() },
        contentAlignment = Alignment.Center,
    ) {
        icon(Modifier.size(19.dp), tint ?: theme.foreground)
    }
}

/* ── map glyphs drawn locally (dependency-free) ────────────────────────── */

@Composable
private fun LayersGlyph(m: Modifier, c: Color) {
    Canvas(m) {
        val w = size.width
        val h = size.height
        fun diamond(offsetY: Float): Path = Path().apply {
            moveTo(w / 2f, offsetY)
            lineTo(w, h * 0.33f + offsetY)
            lineTo(w / 2f, h * 0.66f + offsetY)
            lineTo(0f, h * 0.33f + offsetY)
            close()
        }
        drawPath(diamond(-h * 0.28f), color = c.copy(alpha = 0.35f))
        drawPath(diamond(-h * 0.14f), color = c.copy(alpha = 0.6f))
        drawPath(diamond(0f), color = c)
    }
}

@Composable
private fun CubeGlyph(m: Modifier, c: Color) {
    Canvas(m) {
        val w = size.width
        val h = size.height
        val stroke = 1.6f
        fun line(x1: Float, y1: Float, x2: Float, y2: Float) {
            drawLine(c, androidx.compose.ui.geometry.Offset(x1, y1),
                androidx.compose.ui.geometry.Offset(x2, y2), strokeWidth = stroke)
        }
        /* isometric cube */
        line(w * 0.5f, 0f, w, h * 0.25f)
        line(w * 0.5f, 0f, 0f, h * 0.25f)
        line(0f, h * 0.25f, w * 0.5f, h * 0.5f)
        line(w, h * 0.25f, w * 0.5f, h * 0.5f)
        line(0f, h * 0.25f, 0f, h * 0.75f)
        line(w, h * 0.25f, w, h * 0.75f)
        line(0f, h * 0.75f, w * 0.5f, h)
        line(w, h * 0.75f, w * 0.5f, h)
        line(w * 0.5f, h * 0.5f, w * 0.5f, h)
    }
}

@Composable
private fun TargetGlyph(m: Modifier, c: Color) {
    Canvas(m) {
        val w = size.width
        val h = size.height
        val r = w * 0.32f
        drawCircle(color = c, radius = r, center = center, style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.8f))
        drawCircle(color = c, radius = w * 0.12f, center = center)
        fun tick(x1: Float, y1: Float, x2: Float, y2: Float) {
            drawLine(c, androidx.compose.ui.geometry.Offset(x1, y1),
                androidx.compose.ui.geometry.Offset(x2, y2), strokeWidth = 1.8f)
        }
        tick(w / 2f, 0f, w / 2f, h * 0.16f)
        tick(w / 2f, h * 0.84f, w / 2f, h)
        tick(0f, h / 2f, w * 0.16f, h / 2f)
        tick(w * 0.84f, h / 2f, w, h / 2f)
    }
}

@Composable
private fun PlusGlyph(m: Modifier, c: Color) {
    Canvas(m) {
        drawLine(c, androidx.compose.ui.geometry.Offset(size.width / 2f, 0f),
            androidx.compose.ui.geometry.Offset(size.width / 2f, size.height), strokeWidth = 2f)
        drawLine(c, androidx.compose.ui.geometry.Offset(0f, size.height / 2f),
            androidx.compose.ui.geometry.Offset(size.width, size.height / 2f), strokeWidth = 2f)
    }
}

@Composable
private fun MinusGlyph(m: Modifier, c: Color) {
    Canvas(m) {
        drawLine(c, androidx.compose.ui.geometry.Offset(0f, size.height / 2f),
            androidx.compose.ui.geometry.Offset(size.width, size.height / 2f), strokeWidth = 2f)
    }
}

@Composable
private fun CompassGlyph(m: Modifier, c: Color) {
    Canvas(m) {
        val w = size.width
        val h = size.height
        val needle = Path().apply {
            moveTo(w / 2f, 0f)
            lineTo(w * 0.72f, h * 0.6f)
            lineTo(w / 2f, h * 0.45f)
            lineTo(w * 0.28f, h * 0.6f)
            close()
        }
        drawPath(needle, color = c)
    }
}

@Composable
private fun NavArrowGlyph(m: Modifier, c: Color) {
    Canvas(m) {
        val w = size.width
        val h = size.height
        val path = Path().apply {
            moveTo(w / 2f, 0f)
            lineTo(w, h * 0.9f)
            lineTo(w / 2f, h * 0.66f)
            lineTo(0f, h * 0.9f)
            close()
        }
        drawPath(path, color = c)
    }
}

/* ── place card ────────────────────────────────────────────────────────── */

/* ── navigation HUD (turn-by-turn) ─────────────────────────────────────── */

@Composable
private fun NavigationHud(
    nav: NavInfo?,
    speedKmh: Float,
    voiceOn: Boolean,
    onToggleVoice: () -> Unit,
    onEnd: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val theme = scColors()
    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        // instruction banner — Google-style rounded card
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(Color(0xFF1A73E8))
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            NavArrowGlyph(Modifier.size(22.dp), Color.White)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    nav?.instruction ?: "Navigating…",
                    fontFamily = ScBody,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 2,
                )
                if (nav != null && !nav.arrived && nav.distanceToStepM > 5.0) {
                    Text(
                        "in " + formatDistance(nav.distanceToStepM),
                        fontFamily = ScBody,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White.copy(alpha = 0.85f),
                    )
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        // bottom-of-banner strip: remaining + ETA-ish + voice + end
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(theme.card)
                .border(0.5.dp, theme.border.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    nav?.remainingM?.let { formatDistance(it) } ?: "—",
                    fontFamily = ScDisplay,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = theme.foreground,
                )
                Text(
                    "remaining",
                    fontFamily = ScBody,
                    fontSize = 10.sp,
                    color = theme.mutedFg,
                )
            }
            // voice toggle
            Box(
                Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(if (voiceOn) theme.accent.copy(alpha = 0.15f) else theme.background)
                    .border(
                        0.5.dp,
                        (if (voiceOn) theme.accent else theme.border).copy(alpha = 0.6f),
                        CircleShape,
                    )
                    .clickable { onToggleVoice() },
                contentAlignment = Alignment.Center,
            ) {
                ScSpeakerGlyph(Modifier.size(18.dp), if (voiceOn) theme.accent else theme.mutedFg)
            }
            Spacer(Modifier.width(8.dp))
            Box(
                Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFFEF4444))
                    .clickable { onEnd() }
                    .padding(horizontal = 14.dp, vertical = 10.dp),
            ) {
                Text(
                    "End",
                    fontFamily = ScBody,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                )
            }
        }
        // speed badge
        if (speedKmh > 1f) {
            Spacer(Modifier.height(8.dp))
            Row(
                Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .background(theme.card.copy(alpha = 0.95f))
                    .border(0.5.dp, theme.border.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                Text(
                    speedKmh.toInt().toString(),
                    fontFamily = ScDisplay,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = theme.foreground,
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    "km/h",
                    fontFamily = ScBody,
                    fontSize = 10.sp,
                    color = theme.mutedFg,
                    modifier = Modifier.padding(bottom = 2.dp),
                )
            }
        }
    }
}

@Composable
private fun ScSpeakerGlyph(m: Modifier, c: Color) {
    Canvas(m) {
        val w = size.width
        val h = size.height
        val body = Path().apply {
            moveTo(w * 0.05f, h * 0.40f)
            lineTo(w * 0.28f, h * 0.40f)
            lineTo(w * 0.52f, h * 0.20f)
            lineTo(w * 0.52f, h * 0.80f)
            lineTo(w * 0.28f, h * 0.60f)
            lineTo(w * 0.05f, h * 0.60f)
            close()
        }
        drawPath(body, c)
        if (w > 0) {
            val stroke = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round)
            drawArc(c, startAngle = -55f, sweepAngle = 55f, useCenter = false,
                topLeft = Offset(w * 0.50f, h * 0.32f), size = Size(w * 0.30f, h * 0.36f), style = stroke)
        }
    }
}

@Composable
private fun PlaceCard(
    place: MapSearchResult?,
    locating: Boolean,
    onDismiss: () -> Unit,
    onDirections: () -> Unit,
) {
    val theme = scColors()
    if (place == null) return
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(theme.card)
            .border(0.5.dp, theme.border.copy(alpha = 0.5f), RoundedCornerShape(18.dp))
            .shadow(10.dp, RoundedCornerShape(18.dp))
            .padding(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    place.name,
                    fontFamily = ScDisplay,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = theme.foreground,
                )
                if (locating) {
                    Text(
                        "Looking up address…",
                        fontFamily = ScBody,
                        fontSize = 11.sp,
                        color = theme.mutedFg,
                    )
                } else if (place.detail.isNotBlank()) {
                    Text(
                        place.detail,
                        fontFamily = ScBody,
                        fontSize = 11.sp,
                        color = theme.mutedFg,
                    )
                } else {
                    Text(
                        formatCoord(place.lat) + ", " + formatCoord(place.lng),
                        fontFamily = ScBody,
                        fontSize = 11.sp,
                        color = theme.mutedFg,
                    )
                }
            }
            Box(Modifier.size(24.dp).clickable { onDismiss() }, contentAlignment = Alignment.Center) {
                ScCloseIcon(Modifier.size(18.dp), theme.mutedFg)
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(theme.primary)
                    .clickable { onDirections() }
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                NavArrowGlyph(Modifier.size(14.dp), theme.primaryFg)
                Spacer(Modifier.width(6.dp))
                Text(
                    "Directions",
                    fontFamily = ScBody,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = theme.primaryFg,
                )
            }
            Row(
                Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .border(1.dp, theme.border.copy(alpha = 0.6f), RoundedCornerShape(12.dp))
                    .clickable {
                        com.scriptura.metropulse.core.shareText(
                            place.name + "\n" + place.detail + "\n" +
                                "https://www.google.com/maps/search/?api=1&query=" +
                                place.lat + "," + place.lng,
                        )
                    }
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ScShareGlyph(Modifier.size(13.dp), theme.foreground)
                Spacer(Modifier.width(6.dp))
                Text(
                    "Share",
                    fontFamily = ScBody,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = theme.foreground,
                )
            }
        }
    }
}

@Composable
private fun ScShareGlyph(m: Modifier, c: Color) {
    Canvas(m) {
        // three-node share glyph (lucide Share-2)
        val stroke = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round)
        drawCircle(c, 2.1.dp.toPx(), center = Offset(size.width * 0.82f, size.height * 0.18f), style = stroke)
        drawCircle(c, 2.1.dp.toPx(), center = Offset(size.width * 0.82f, size.height * 0.82f), style = stroke)
        drawCircle(c, 2.1.dp.toPx(), center = Offset(size.width * 0.18f, size.height * 0.50f), style = stroke)
        drawLine(c, Offset(size.width * 0.18f, size.height * 0.50f), Offset(size.width * 0.82f, size.height * 0.18f), stroke.width, StrokeCap.Round)
        drawLine(c, Offset(size.width * 0.18f, size.height * 0.50f), Offset(size.width * 0.82f, size.height * 0.82f), stroke.width, StrokeCap.Round)
    }
}

private fun formatCoord(v: Double): String {
    val scaled = kotlin.math.round(v * 100000.0).toLong()
    val sign = if (scaled < 0) "-" else ""
    val a = kotlin.math.abs(scaled)
    return sign.toString() + (a / 100000L) + "." + (a % 100000L).toString().padStart(5, '0')
}

/* ── route panel ───────────────────────────────────────────────────────── */

@Composable
private fun RoutePanel(
    route: MapRoute?,
    loading: Boolean,
    error: String?,
    profile: RouteProfile,
    navigating: Boolean,
    showSteps: Boolean,
    onProfile: (RouteProfile) -> Unit,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onToggleSteps: () -> Unit,
    onClear: () -> Unit,
) {
    val theme = scColors()
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(theme.card)
            .border(0.5.dp, theme.border.copy(alpha = 0.5f), RoundedCornerShape(18.dp))
            .shadow(10.dp, RoundedCornerShape(18.dp))
            .padding(16.dp),
    ) {
        /* profile chips */
        Row(verticalAlignment = Alignment.CenterVertically) {
            RouteProfile.entries.forEach { p ->
                val active = p == profile
                Box(
                    Modifier
                        .padding(end = 8.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (active) theme.accent.copy(alpha = 0.15f) else theme.background)
                        .border(
                            0.5.dp,
                            (if (active) theme.accent else theme.border).copy(alpha = if (active) 0.7f else 0.4f),
                            RoundedCornerShape(10.dp),
                        )
                        .clickable { onProfile(p) }
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                ) {
                    Text(
                        p.label,
                        fontFamily = ScBody,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (active) theme.accent else theme.mutedFg,
                    )
                }
            }
            Spacer(Modifier.weight(1f))
            Box(Modifier.size(24.dp).clickable { onClear() }, contentAlignment = Alignment.Center) {
                ScCloseIcon(Modifier.size(18.dp), theme.mutedFg)
            }
        }

        Spacer(Modifier.height(10.dp))
        when {
            loading -> Text(
                "Finding the best route…",
                fontFamily = ScBody, fontSize = 13.sp, color = theme.mutedFg,
            )
            error != null -> Text(
                error,
                fontFamily = ScBody, fontSize = 12.sp,
                color = Color(0xFFEF4444),
            )
            route != null -> {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                formatDistance(route.distanceM),
                                fontFamily = ScDisplay,
                                fontSize = 22.sp,
                                fontWeight = FontWeight.Bold,
                                color = theme.foreground,
                            )
                            if (route.offline) {
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    "OFFLINE ROUTE",
                                    fontFamily = ScBody,
                                    fontSize = 8.5.sp,
                                    letterSpacing = 1.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = theme.accent,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(theme.accent.copy(alpha = 0.12f))
                                        .padding(horizontal = 6.dp, vertical = 3.dp),
                                )
                            }
                        }
                        Text(
                            formatDuration(route.durationS),
                            fontFamily = ScBody,
                            fontSize = 12.sp,
                            color = theme.mutedFg,
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    if (navigating) {
                        Box(
                            Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0xFFEF4444))
                                .clickable { onStop() }
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                        ) {
                            Text(
                                "STOP",
                                fontFamily = ScBody,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = 1.sp,
                                color = Color.White,
                            )
                        }
                    } else {
                        Column(horizontalAlignment = Alignment.End) {
                            Box(
                                Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(theme.primary)
                                    .clickable { onStart() }
                                    .padding(horizontal = 16.dp, vertical = 10.dp),
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    NavArrowGlyph(Modifier.size(13.dp), theme.primaryFg)
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        "START",
                                        fontFamily = ScBody,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        letterSpacing = 1.sp,
                                        color = theme.primaryFg,
                                    )
                                }
                            }
                            if (route.steps.isNotEmpty()) {
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    if (showSteps) "hide steps" else "show steps",
                                    fontFamily = ScBody,
                                    fontSize = 11.sp,
                                    color = theme.accent,
                                    modifier = Modifier.clickable { onToggleSteps() },
                                )
                            }
                        }
                    }
                }
                if (showSteps && !navigating && route.steps.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    Column(
                        Modifier
                            .heightIn(max = 180.dp)
                            .verticalScroll(rememberScrollState()),
                    ) {
                        route.steps.forEachIndexed { i, step ->
                            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                                Text(
                                    "${i + 1}",
                                    fontFamily = ScBody,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = theme.accent,
                                    modifier = Modifier.width(20.dp),
                                )
                                Text(
                                    step.instruction,
                                    fontFamily = ScBody,
                                    fontSize = 12.sp,
                                    color = theme.foreground,
                                    modifier = Modifier.weight(1f),
                                )
                                if (step.distanceM > 0) {
                                    Text(
                                        formatDistance(step.distanceM),
                                        fontFamily = ScBody,
                                        fontSize = 10.sp,
                                        color = theme.mutedFg,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/* ── layers dialog ─────────────────────────────────────────────────────── */

@Composable
private fun LayersDialog(
    mapType: String,
    pitch3d: Boolean,
    buildings: Boolean,
    transit: Boolean,
    biking: Boolean,
    street: Boolean,
    onMapType: (String) -> Unit,
    onPitch: (Boolean) -> Unit,
    onBuildings: (Boolean) -> Unit,
    onLayer: (String, Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    val theme = scColors()
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(theme.card)
                .padding(20.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Map layers",
                    fontFamily = ScDisplay,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = theme.foreground,
                )
                Spacer(Modifier.weight(1f))
                Box(Modifier.size(24.dp).clickable { onDismiss() }, contentAlignment = Alignment.Center) {
                    ScCloseIcon(Modifier.size(18.dp), theme.mutedFg)
                }
            }
            Spacer(Modifier.height(14.dp))

            Text(
                "MAP TYPE",
                fontFamily = ScBody, fontSize = 10.sp, letterSpacing = 1.sp, color = theme.mutedFg,
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MAP_TYPES.forEach { (id, label) ->
                    val active = mapType == id
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (active) theme.accent.copy(alpha = 0.15f) else theme.background)
                            .border(
                                0.5.dp,
                                (if (active) theme.accent else theme.border).copy(alpha = if (active) 0.7f else 0.4f),
                                RoundedCornerShape(10.dp),
                            )
                            .clickable { onMapType(id) }
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                    ) {
                        Text(
                            label,
                            fontFamily = ScBody,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (active) theme.accent else theme.mutedFg,
                        )
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
            Text(
                "DETAIL",
                fontFamily = ScBody, fontSize = 10.sp, letterSpacing = 1.sp, color = theme.mutedFg,
            )
            Spacer(Modifier.height(6.dp))
            LayerToggleRow("3D view (tilt + perspective)", pitch3d) { onPitch(it) }
            LayerToggleRow("Raised buildings", buildings) { onBuildings(it) }

            Spacer(Modifier.height(12.dp))
            Text(
                "OVERLAYS",
                fontFamily = ScBody, fontSize = 10.sp, letterSpacing = 1.sp, color = theme.mutedFg,
            )
            Spacer(Modifier.height(6.dp))
            LayerToggleRow("Transit — railways", transit) { onLayer("transit", it) }
            LayerToggleRow("Biking — CyclOSM", biking) { onLayer("biking", it) }
            LayerToggleRow("Street names overlay", street) { onLayer("street", it) }
        }
    }
}

@Composable
private fun LayerToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    val theme = scColors()
    Row(
        Modifier
            .fillMaxWidth()
            .clickable { onChange(!checked) }
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label,
            fontFamily = ScBody,
            fontSize = 13.sp,
            color = theme.foreground,
            modifier = Modifier.weight(1f),
        )
        Box(
            Modifier
                .size(width = 40.dp, height = 22.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(if (checked) theme.accent else theme.border.copy(alpha = 0.5f))
                .padding(2.dp),
        ) {
            Box(
                Modifier
                    .size(18.dp)
                    .align(if (checked) Alignment.CenterEnd else Alignment.CenterStart)
                    .clip(CircleShape)
                    .background(Color.White),
            )
        }
    }
}

/* ── region manager (offline downloads) — restyled, same behavior ──────── */

@Composable
internal fun ScPrimaryButton(label: String, onClick: () -> Unit) {
    val theme = scColors()
    Box(
        Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(theme.primary)
            .clickable { onClick() }
            .padding(horizontal = 20.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            fontFamily = ScBody,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 1.5.sp,
            color = theme.primaryFg,
        )
    }
}

@Composable
private fun RegionManagerDialog(
    controller: MapsController,
    selectedId: String?,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val theme = scColors()
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(theme.card)
                .padding(20.dp)
                .height(420.dp)
                .verticalScroll(rememberScrollState()),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Map regions",
                    fontFamily = ScDisplay,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = theme.foreground,
                )
                Spacer(Modifier.weight(1f))
                Box(Modifier.size(24.dp).clickable { onDismiss() }, contentAlignment = Alignment.Center) {
                    ScCloseIcon(Modifier.size(18.dp), theme.mutedFg)
                }
            }
            Text(
                "The live map streams from the internet. Download a region to keep it working fully offline.",
                fontFamily = ScBody,
                fontSize = 11.sp,
                color = theme.mutedFg,
                modifier = Modifier.padding(top = 4.dp),
            )
            controller.catalogNote?.let {
                Text(
                    it,
                    fontFamily = ScBody,
                    fontSize = 11.sp,
                    color = theme.mutedFg,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
            Spacer(Modifier.height(12.dp))

            if (controller.loadingCatalog && controller.entries.isEmpty()) {
                Text(
                    "Loading regions…",
                    fontFamily = ScBody,
                    fontSize = 13.sp,
                    color = theme.mutedFg,
                )
            }

            controller.entries.forEach { entry ->
                RegionRow(controller, entry, selectedId, onSelect)
                Spacer(Modifier.height(10.dp))
            }
        }
    }
}

@Composable
private fun RegionRow(
    controller: MapsController,
    entry: MapRegionEntry,
    selectedId: String?,
    onSelect: (String) -> Unit,
) {
    val theme = scColors()
    val state = controller.downloads[entry.id]
    val installedArtifacts = controller.installed[entry.id] ?: emptySet()
    val mapReady = installedArtifacts.contains("map")
    val isSelected = entry.id == selectedId

    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(if (isSelected) theme.accent.copy(alpha = 0.08f) else theme.background)
            .border(
                0.5.dp,
                (if (isSelected) theme.accent else theme.border).copy(alpha = 0.4f),
                RoundedCornerShape(14.dp),
            )
            .clickable(enabled = mapReady) { onSelect(entry.id) }
            .padding(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    entry.name,
                    fontFamily = ScDisplay,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = theme.foreground,
                )
                Text(
                    buildString {
                        append(entry.country)
                        if (entry.sizeMb > 0) append("  ·  ~${entry.sizeMb} MB")
                        if (entry.bundled) append("  ·  bundled")
                    },
                    fontFamily = ScBody,
                    fontSize = 11.sp,
                    color = theme.mutedFg,
                )
            }
            when {
                mapReady -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clip(RoundedCornerShape(9.dp))
                            .background(theme.accent.copy(alpha = 0.12f))
                            .clickable { onSelect(entry.id) }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                    ) {
                        ScCheckIcon(Modifier.size(13.dp), theme.accent)
                        Spacer(Modifier.width(5.dp))
                        Text(
                            if (isSelected) "Open" else "Installed",
                            fontFamily = ScBody,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = theme.accent,
                        )
                    }
                }
                state != null && state.phase == MapsController.Phase.DOWNLOADING -> {
                    Text(
                        "Downloading ${state.message}",
                        fontFamily = ScBody,
                        fontSize = 11.sp,
                        color = theme.mutedFg,
                    )
                }
                state != null && state.phase == MapsController.Phase.VERIFYING -> {
                    Text(
                        state.message,
                        fontFamily = ScBody,
                        fontSize = 11.sp,
                        color = theme.mutedFg,
                    )
                }
                else -> {
                    ScPrimaryButton(
                        if (state?.phase == MapsController.Phase.FAILED) "RETRY" else "DOWNLOAD",
                    ) { controller.download(entry) }
                }
            }
        }

        if (state != null && state.phase == MapsController.Phase.DOWNLOADING) {
            Spacer(Modifier.height(10.dp))
            DownloadProgress(state.progress)
        }
        if (state != null && state.phase == MapsController.Phase.FAILED) {
            Spacer(Modifier.height(8.dp))
            Text(
                state.message,
                fontFamily = ScBody,
                fontSize = 11.sp,
                color = Color(0xFFEF4444),
            )
        }
        if (mapReady) {
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    installedArtifacts.sorted().joinToString(" · "),
                    fontFamily = ScBody,
                    fontSize = 10.sp,
                    color = theme.mutedFg,
                )
                Spacer(Modifier.weight(1f))
                Text(
                    "Delete",
                    fontFamily = ScBody,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFFEF4444),
                    modifier = Modifier.clickable { controller.delete(entry.id) },
                )
            }
        }
    }
}

@Composable
private fun DownloadProgress(progress: Float) {
    val theme = scColors()
    val clamped = progress.coerceIn(0f, 1f)
    Box(
        Modifier
            .fillMaxWidth()
            .height(4.dp)
            .clip(RoundedCornerShape(2.dp))
            .background(theme.border.copy(alpha = 0.4f)),
    ) {
        Box(
            Modifier
                .fillMaxWidth(clamped)
                .height(4.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(theme.accent),
        )
    }
}
