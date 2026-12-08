package com.scriptura.metropulse.maps

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/* ── OfflineRouter — turn-by-turn routing computed ON THE PHONE ─────────
 * The Vela-style offline fallback: when no network route provider answers,
 * the installed region's PMTiles road network (OpenMapTiles 'transportation'
 * layer) is decoded into a graph and routed with Dijkstra — no internet
 * needed for routes, distances, ETAs, turn steps or voice guidance.
 *
 * Road graph: nodes = quantized lng/lat, edges = consecutive geometry
 * points with a profile cost. Profile classes:
 *   DRIVE → motorway/trunk/primary/secondary/tertiary (+minor service)
 *   WALK  → everything incl. path/track/pedestrian
 *   BIKE  → everything except motorway/trunk
 * Steps: turn detection via bearing change at junctions + road-name change. */

object OfflineRouter {

    /** Optional debug sink — tests and diagnostics; null in production. */
    var debugSink: ((String) -> Unit)? = null
    private fun dlog(m: String) { debugSink?.invoke(m) }

    private const val NODE_QUANTUM = 5e-5 // ≈ 5 m — merges vector-tile border endpoints (sub-metre quantization gaps) while keeping real intersections separate

    data class RoadEdge(
        val a: Long,
        val b: Long,
        val distM: Double,
        val cost: Double,
        val name: String,
        val cls: String,
    )

    class Graph(
        val coords: HashMap<Long, DoubleArray>,
        val adj: HashMap<Long, MutableList<Pair<Long, Int>>>,
        val edges: ArrayList<RoadEdge>,
    )

    /* ── public API ─────────────────────────────────────────────────────── */

    /** Routes offline from the installed region archive. null when the
     *  network can't serve the trip (endpoints outside the region). */
    fun route(profile: RouteProfile, regionPath: String, fromLat: Double, fromLng: Double, toLat: Double, toLng: Double): MapRoute? {
        return try {
            val graph = buildGraph(profile, regionPath, fromLat, fromLng, toLat, toLng) ?: run {
                dlog("offline router: no graph"); return null
            }
            val start = snap(graph, fromLat, fromLng) ?: run { dlog("offline router: start unsnapped"); return null }
            val goal = snap(graph, toLat, toLng) ?: run { dlog("offline router: goal unsnapped"); return null }
            dlog("offline router: start=${graph.coords[start]?.joinToString()} goal=${graph.coords[goal]?.joinToString()}")
            val path = dijkstra(graph, start, goal) ?: run { dlog("offline router: dijkstra found no path"); return null }
            buildRoute(profile, graph, path) ?: run { dlog("offline router: route build failed"); null }
        } catch (t: Throwable) {
            dlog("offline router: exception " + t.message)
            null
        }
    }

    /* ── graph build ────────────────────────────────────────────────────── */

    private fun driveClass(cls: String): Boolean = when (cls) {
        "motorway", "trunk", "primary", "secondary", "tertiary", "minor", "service" -> true
        else -> false
    }

    private fun bikeClass(cls: String): Boolean = when (cls) {
        "motorway", "trunk" -> false
        else -> true
    }

    private fun classCost(profile: RouteProfile, cls: String): Double = when (profile) {
        RouteProfile.DRIVE -> when (cls) {
            "motorway", "trunk" -> 0.8
            "primary" -> 1.0
            "secondary", "tertiary" -> 1.15
            "minor" -> 1.6
            "service" -> 2.2
            else -> 6.0
        }
        RouteProfile.WALK -> when (cls) {
            "path", "track", "pedestrian", "footway" -> 0.9
            else -> 1.0
        }
        RouteProfile.BIKE -> when (cls) {
            "path", "track" -> 0.95
            else -> 1.0
        }
    }

    /** Corridor tiles that cover the trip (plus margin) at TWO zoom levels —
     *  the detailed zoom for local streets plus the coarser zoom whose road
     *  set connects them (the archive's z13 transportation can be sparse in
     *  places; z11/z12 carry the through-roads). */
    private fun corridorTiles(fromLat: Double, fromLng: Double, toLat: Double, toLng: Double): List<Triple<Int, Int, Int>> {
        val spanDeg = maxOf(abs(fromLat - toLat), abs(fromLng - toLng))
        val zooms = when {
            spanDeg < 0.10 -> intArrayOf(13, 12)
            spanDeg < 0.45 -> intArrayOf(12, 11)
            else -> intArrayOf(11, 10)
        }
        val tiles = mutableListOf<Triple<Int, Int, Int>>()
        for (z in zooms) {
            val margin = when (z) {
                13 -> 0.02
                12 -> 0.05
                else -> 0.12
            }
            val w = minOf(fromLng, toLng) - margin
            val e = maxOf(fromLng, toLng) + margin
            val s = minOf(fromLat, toLat) - margin
            val n = maxOf(fromLat, toLat) + margin
            val x0 = lngToTileX(z, w); val x1 = lngToTileX(z, e)
            val y0 = latToTileY(z, n); val y1 = latToTileY(z, s)
            for (x in x0..x1) for (y in y0..y1) tiles.add(Triple(z, x, y))
        }
        return tiles
    }

    private fun nodeKey(lng: Double, lat: Double): Long {
        // round() (not floor): two points a floating-point hair apart — the
        // same vector-tile border vertex decoded from two tiles — must map
        // to the SAME cell or the road graph fragments at tile boundaries
        val xl = kotlin.math.round(lng / NODE_QUANTUM).toLong()
        val yl = kotlin.math.round(lat / NODE_QUANTUM).toLong()
        return (xl shl 32) or (yl and 0xFFFFFFFFL)
    }

    private fun buildGraph(
        profile: RouteProfile,
        regionPath: String,
        fromLat: Double, fromLng: Double,
        toLat: Double, toLng: Double,
    ): Graph? {
        val coords = HashMap<Long, DoubleArray>(4096)
        val adj = HashMap<Long, MutableList<Pair<Long, Int>>>()
        val edges = ArrayList<RoadEdge>(8192)
        var built = 0

        val regionFile = regionPath
        PmtilesArchive.open(regionFile).use { archive ->
            val maxZ = archive.maxZoom.coerceIn(0, 14)
            for ((z, x, y) in corridorTiles(fromLat, fromLng, toLat, toLng)) {
                if (z > maxZ) continue
                val tile = runCatching { archive.tileBytes(z, x, y) }.getOrNull() ?: continue
                val layers = runCatching { Mvt.decode(tile, z, x, y) }.getOrNull() ?: continue
                for (layer in layers) {
                    if (layer.name != "transportation") continue
                    for (f in layer.features) {
                        if (f.type != 2) continue
                        val cls = f.tag("class") ?: continue
                        val allowed = when (profile) {
                            RouteProfile.DRIVE -> driveClass(cls)
                            RouteProfile.WALK -> true
                            RouteProfile.BIKE -> bikeClass(cls)
                        }
                        if (!allowed) continue
                        val name = f.tag("name") ?: f.tag("name:latin") ?: ""
                        for (line in f.lines) {
                            if (line.size < 2) continue
                            var prevKey = 0L
                            var prevPt: DoubleArray? = null
                            for (pt in line) {
                                val key = nodeKey(pt[0], pt[1])
                                if (!coords.containsKey(key)) coords[key] = pt
                                val prev = prevPt
                                if (prev != null && key != prevKey) {
                                    val dist = haversineM(prev[1], prev[0], pt[1], pt[0])
                                    if (dist > 0.5) {
                                        val cost = dist * classCost(profile, cls)
                                        val edgeIdx = edges.size
                                        edges.add(RoadEdge(prevKey, key, dist, cost, name, cls))
                                        adj.getOrPut(prevKey) { mutableListOf() }.add(key to edgeIdx)
                                        adj.getOrPut(key) { mutableListOf() }.add(prevKey to edgeIdx)
                                        built++
                                    }
                                }
                                prevKey = key
                                prevPt = pt
                            }
                        }
                    }
                }
            }
        }
        dlog("offline router: ${edges.size} edges, ${coords.size} nodes from corridor tiles")
        if (built == 0) return null
        val graph = Graph(coords, adj, edges)
        linkJunctions(graph)
        if (debugSink != null) {
            dlog("offline router: ${componentCount(graph)} connected components after junction linking")
        }
        return graph
    }

    private fun componentCount(graph: Graph): Int {
        val seen = HashSet<Long>()
        var comps = 0
        var largest = 0
        for (key in graph.coords.keys) {
            if (!seen.add(key)) continue
            comps++
            var size = 0
            val stack = ArrayDeque<Long>()
            stack.addLast(key)
            while (stack.isNotEmpty()) {
                val cur = stack.removeLast()
                size++
                val outs = graph.adj[cur] ?: continue
                for ((nxt, _) in outs) if (seen.add(nxt)) stack.addLast(nxt)
            }
            if (size > largest) largest = size
        }
        dlog("offline router: largest component $largest nodes")
        return comps
    }

    /** Vector-tile road networks do NOT share intersection vertices between
     *  features (every way is digitized separately), so crossings stay
     *  geometrically distinct. This links nodes closer than ~11 m through a
     *  uniform grid (3×3 neighbour cells), turning real junctions into graph
     *  connections. The small cost penalty keeps through-traffic on real
     *  roads. Without this the road graph is a pile of disconnected
     *  segments and nothing routes. */
    private fun linkJunctions(graph: Graph) {
        val cellQ = 1e-4 // ≈ 11 m cells
        val grid = HashMap<Long, MutableList<Long>>()
        for ((key, c) in graph.coords) {
            val cx = kotlin.math.round(c[0] / cellQ).toLong()
            val cy = kotlin.math.round(c[1] / cellQ).toLong()
            grid.getOrPut((cx shl 32) or (cy and 0xFFFFFFFFL)) { mutableListOf() }.add(key)
        }
        val linked = HashSet<Long>()
        var links = 0
        for ((key, c) in graph.coords) {
            val cx = kotlin.math.round(c[0] / cellQ).toLong()
            val cy = kotlin.math.round(c[1] / cellQ).toLong()
            for (dx in -1..1) for (dy in -1..1) {
                val bucket = grid[(cx + dx) shl 32 or ((cy + dy) and 0xFFFFFFFFL)] ?: continue
                for (other in bucket) {
                    if (other == key) continue
                    val pairKey = if (key < other) (key shl 1) xor other else (other shl 1) xor key
                    if (!linked.add(pairKey)) continue
                    val oc = graph.coords[other] ?: continue
                    val d = haversineM(c[1], c[0], oc[1], oc[0])
                    if (d > 0.0 && d <= 11.0) {
                        val idx = graph.edges.size
                        graph.edges.add(RoadEdge(key, other, d, d * 4.0, "", "link"))
                        graph.adj.getOrPut(key) { mutableListOf() }.add(other to idx)
                        graph.adj.getOrPut(other) { mutableListOf() }.add(key to idx)
                        links++
                    }
                }
            }
        }
        dlog("offline router: $links junction links added")
    }

    private fun snap(graph: Graph, lat: Double, lng: Double): Long? {
        // expanding-radius nearest node search
        for (radiusDeg in listOf(0.002, 0.006, 0.02)) {
            var best: Long? = null
            var bestD = Double.MAX_VALUE
            val step = NODE_QUANTUM
            var x = lng - radiusDeg
            while (x <= lng + radiusDeg) {
                var y = lat - radiusDeg
                while (y <= lat + radiusDeg) {
                    val key = nodeKey(x, y)
                    val node = graph.coords[key]
                    if (node != null) {
                        val d = haversineM(lat, lng, node[1], node[0])
                        if (d < bestD) { bestD = d; best = key }
                    }
                    y += step
                }
                x += step
            }
            if (best != null && bestD < 800.0) return best
        }
        // last resort: scan every node (bounded graphs are small)
        var best: Long? = null
        var bestD = Double.MAX_VALUE
        for ((key, node) in graph.coords) {
            val d = haversineM(lat, lng, node[1], node[0])
            if (d < bestD) { bestD = d; best = key }
        }
        return if (bestD < 3000.0) best else null
    }

    /* ── Dijkstra with a lazy binary heap ───────────────────────────────── */

    private class HeapItem(val key: Long, val cost: Double)

    private class MinHeap {
        private val items = ArrayList<HeapItem>(256)
        fun push(it: HeapItem) {
            items.add(it)
            var i = items.size - 1
            while (i > 0) {
                val p = (i - 1) shr 1
                if (items[p].cost <= items[i].cost) break
                val t = items[p]; items[p] = items[i]; items[i] = t
                i = p
            }
        }
        fun pop(): HeapItem? {
            if (items.isEmpty()) return null
            val top = items[0]
            val last = items.removeAt(items.size - 1)
            if (items.isNotEmpty()) {
                items[0] = last
                var i = 0
                while (true) {
                    val l = 2 * i + 1
                    val r = 2 * i + 2
                    var m = i
                    if (l < items.size && items[l].cost < items[m].cost) m = l
                    if (r < items.size && items[r].cost < items[m].cost) m = r
                    if (m == i) break
                    val t = items[m]; items[m] = items[i]; items[i] = t
                    i = m
                }
            }
            return top
        }
    }

    private fun dijkstra(graph: Graph, start: Long, goal: Long): List<Long>? {
        val dist = HashMap<Long, Double>()
        val prev = HashMap<Long, Pair<Long, Int>>()
        val heap = MinHeap()
        dist[start] = 0.0
        heap.push(HeapItem(start, 0.0))
        var popped = 0
        while (true) {
            val item = heap.pop() ?: return null
            popped++
            if (popped > 2_000_000) return null
            if (item.key == goal) return reconstruct(prev, start, goal)
            val d = dist[item.key] ?: continue
            if (item.cost > d + 1e-9) continue // stale
            val outs = graph.adj[item.key] ?: continue
            for ((nxt, edgeIdx) in outs) {
                val e = graph.edges[edgeIdx]
                val nd = d + e.cost
                if (nd < (dist[nxt] ?: Double.MAX_VALUE)) {
                    dist[nxt] = nd
                    prev[nxt] = item.key to edgeIdx
                    heap.push(HeapItem(nxt, nd))
                }
            }
        }
    }

    private fun reconstruct(prev: HashMap<Long, Pair<Long, Int>>, start: Long, goal: Long): List<Long>? {
        val path = ArrayList<Long>()
        var cur: Long = goal
        var guard = 0
        while (true) {
            path.add(cur)
            if (cur == start) break
            val p = prev[cur] ?: return null
            cur = p.first
            if (++guard > 2_000_000) return null
        }
        path.reverse()
        return path
    }

    /* ── route assembly (GeoJSON + turn steps) ──────────────────────────── */

    private fun buildRoute(profile: RouteProfile, graph: Graph, path: List<Long>): MapRoute? {
        if (path.size < 2) return null
        val coords = ArrayList<DoubleArray>(path.size)
        for (key in path) {
            val c = graph.coords[key] ?: return null
            coords.add(c) // lng,lat
        }
        var distM = 0.0
        var durationS = 0.0
        for (i in 1 until path.size) {
            val edge = edgeBetween(graph, path[i - 1], path[i]) ?: continue
            distM += edge.distM
            durationS += travelSeconds(profile, edge.cls, edge.distM)
        }
        dlog("offline router: path=${path.size} nodes, distM=$distM")
        if (distM < 1.0) return null

        val bounds = doubleArrayOf(coords[0][0], coords[0][1], coords[0][0], coords[0][1])
        for (c in coords) {
            bounds[0] = minOf(bounds[0], c[0]); bounds[2] = maxOf(bounds[2], c[0])
            bounds[1] = minOf(bounds[1], c[1]); bounds[3] = maxOf(bounds[3], c[1])
        }

        // GeoJSON Feature (LineString) — the canvas draws this directly
        val geojson = buildString {
            append("{\"type\":\"Feature\",\"properties\":{\"provider\":\"offline\"},\"geometry\":{\"type\":\"LineString\",\"coordinates\":[")
            coords.forEachIndexed { i, c ->
                if (i > 0) append(",")
                append("[").append(num6(c[0])).append(",").append(num6(c[1])).append("]")
            }
            append("]}}")
        }

        val steps = buildSteps(profile, graph, path, coords)
        return MapRoute(
            profile = profile,
            offline = true,
            distanceM = distM,
            durationS = durationS,
            geojson = geojson,
            bounds = bounds.toList(),
            steps = steps,
        )
    }

    private fun edgeBetween(graph: Graph, a: Long, b: Long): RoadEdge? {
        val outs = graph.adj[a] ?: return null
        for ((nxt, idx) in outs) if (nxt == b) return graph.edges[idx]
        return null
    }

    private fun travelSeconds(profile: RouteProfile, cls: String, distM: Double): Double {
        val kmh = when (profile) {
            RouteProfile.DRIVE -> when (cls) {
                "motorway" -> 100.0
                "trunk" -> 85.0
                "primary" -> 60.0
                "secondary", "tertiary" -> 45.0
                "minor" -> 30.0
                else -> 20.0
            }
            RouteProfile.WALK -> 4.5
            RouteProfile.BIKE -> 15.0
        }
        return distM / (kmh * 1000.0 / 3600.0)
    }

    /** Turn-by-turn steps from the path geometry: bearing-change turns at
     *  junctions, road-name changes, depart + arrive. */
    private fun buildSteps(profile: RouteProfile, graph: Graph, path: List<Long>, coords: List<DoubleArray>): List<RouteStep> {
        val steps = mutableListOf<RouteStep>()
        if (coords.size < 2) return steps

        fun roadNameAt(i: Int): String {
            val e = if (i > 0) edgeBetween(graph, path[i - 1], path[i]) else edgeBetween(graph, path[i], path[i + 1])
            return e?.name?.takeUnless { it.isBlank() } ?: e?.cls?.let { classLabel(it) } ?: "the road"
        }

        steps.add(
            RouteStep(
                instruction = "Head out onto ${roadNameAt(0)}",
                distanceM = 0.0, durationS = 0.0,
                lng = coords[0][0], lat = coords[0][1],
            ),
        )

        var stepDist = 0.0
        var stepDur = 0.0
        var lastBearing = initialBearing(coords[0], coords[1])

        fun flush(i: Int, instruction: String) {
            val c = coords[i]
            steps.add(RouteStep(instruction, stepDist, stepDur, c[0], c[1]))
            stepDist = 0.0
            stepDur = 0.0
        }

        for (i in 1 until coords.size) {
            val edge = edgeBetween(graph, path[i - 1], path[i])
            stepDist += edge?.distM ?: haversineM(coords[i - 1][1], coords[i - 1][0], coords[i][1], coords[i][0])
            if (edge != null) stepDur += travelSeconds(profile, edge.cls, edge.distM)

            // junction-link hops are not real turns — no instruction, no
            // bearing reset; they only carry distance
            val isLink = edge?.cls == "link"
            val name = edge?.name ?: ""
            if (!isLink && i + 1 < coords.size) {
                val nextBearing = initialBearing(coords[i], coords[i + 1])
                var delta = angleDiff(nextBearing, lastBearing)
                val turned = abs(delta) > 35.0
                val nameChanged = i > 1 && edge != null && name.isNotBlank() &&
                    name != (edgeBetween(graph, path[i - 2], path[i - 1])?.name ?: "")
                if (turned || nameChanged) {
                    val onto = if (name.isNotBlank()) " onto $name" else ""
                    val instruction = if (turned && abs(delta) > 60.0) {
                        (if (delta > 0) "Turn right" else "Turn left") + onto
                    } else if (turned) {
                        (if (delta > 0) "Bear right" else "Bear left") + onto
                    } else {
                        "Continue onto $name".takeIf { name.isNotBlank() } ?: "Continue"
                    }
                    flush(i, instruction)
                    lastBearing = nextBearing
                }
            }
        }
        steps.add(
            RouteStep(
                instruction = "Arrive at your destination",
                distanceM = stepDist, durationS = stepDur,
                lng = coords.last()[0], lat = coords.last()[1],
            ),
        )
        return coalesceMicroSteps(steps)
    }

    /** Merges sub-15 m steps into their successor so the guidance list reads
     *  like a real turn list instead of junction-link noise. */
    private fun coalesceMicroSteps(steps: List<RouteStep>): List<RouteStep> {
        if (steps.size <= 2) return steps
        val out = mutableListOf<RouteStep>()
        var carry = 0.0
        var carryDur = 0.0
        for (i in 0 until steps.size - 1) {
            val st = steps[i]
            val nxt = steps[i + 1]
            val tiny = st.distanceM < 15.0 && i > 0
            if (tiny) {
                carry += st.distanceM
                carryDur += st.durationS
            } else {
                out.add(
                    if (carry > 0.0) st.copy(distanceM = st.distanceM + carry, durationS = st.durationS + carryDur)
                    else st,
                )
                carry = 0.0
                carryDur = 0.0
            }
        }
        val last = steps.last()
        out.add(
            if (carry > 0.0) last.copy(distanceM = last.distanceM + carry, durationS = last.durationS + carryDur)
            else last,
        )
        return out
    }

    private fun classLabel(cls: String): String = when (cls) {
        "motorway" -> "the motorway"
        "trunk" -> "the trunk road"
        "primary" -> "the main road"
        "secondary", "tertiary" -> "the road"
        "path", "footway", "pedestrian" -> "the path"
        "track" -> "the track"
        else -> "the road"
    }

    private fun num6(v: Double): String {
        val scaled = (v * 1_000_000.0).toLong().toDouble() / 1_000_000.0
        return scaled.toString()
    }

    /** Initial bearing from a → b in degrees (0 = north, clockwise). */
    private fun initialBearing(a: DoubleArray, b: DoubleArray): Double {
        val lat1 = a[1] * kotlin.math.PI / 180.0
        val lat2 = b[1] * kotlin.math.PI / 180.0
        val dLng = (b[0] - a[0]) * kotlin.math.PI / 180.0
        val y = sin(dLng) * cos(lat2)
        val x = cos(lat1) * sin(lat2) - sin(lat1) * cos(lat2) * cos(dLng)
        return (kotlin.math.atan2(y, x) * 180.0 / kotlin.math.PI + 360.0) % 360.0
    }

    /** Signed shortest rotation a→b in degrees (-180..180, positive = right). */
    private fun angleDiff(target: Double, current: Double): Double {
        var d = (target - current + 540.0) % 360.0 - 180.0
        if (d > 180.0) d -= 360.0
        return d
    }

    private fun lngToTileX(z: Int, lng: Double): Int {
        val n = 1 shl z
        return ((lng + 180.0) / 360.0 * n).toInt().coerceIn(0, n - 1)
    }

    private fun latToTileY(z: Int, lat: Double): Int {
        val n = 1 shl z
        val rad = lat * kotlin.math.PI / 180.0
        val y = (1.0 - kotlin.math.ln(kotlin.math.tan(rad) + 1.0 / kotlin.math.cos(rad)) / kotlin.math.PI) / 2.0 * n
        return y.toInt().coerceIn(0, n - 1)
    }
}
