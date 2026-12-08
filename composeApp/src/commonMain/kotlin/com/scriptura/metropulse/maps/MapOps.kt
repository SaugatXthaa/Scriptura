package com.scriptura.metropulse.maps

import com.scriptura.metropulse.core.JsonNode
import com.scriptura.metropulse.core.asArrItems
import com.scriptura.metropulse.core.asObjMap
import com.scriptura.metropulse.core.parseJson
import com.scriptura.metropulse.core.str

/* ── Bridge op model — the typed contract between MapBridge and the two
 * native map canvases. The bridge emits one JSON object per command; both
 * platform engines parse them with [MapOps.parse]. ── */

sealed class MapOp {
    data class SetStyle(val type: String, val theme: String) : MapOp()
    data class SetOfflineRegion(val region: String, val bounds: List<Double>) : MapOp()
    data class FitBounds(
        val w: Double, val s: Double, val e: Double, val n: Double,
        val padding: Int, val maxZoom: Double,
    ) : MapOp()
    data class FlyTo(val lng: Double, val lat: Double, val zoom: Double, val duration: Int) : MapOp()
    data class FlyToCam(
        val lng: Double, val lat: Double, val zoom: Double,
        val bearing: Double, val pitch: Double, val duration: Int,
    ) : MapOp()
    data class JumpTo(val lng: Double, val lat: Double, val zoom: Double) : MapOp()
    data class ZoomBy(val delta: Int) : MapOp()
    object ResetNorth : MapOp()
    data class SetPitch(val enabled: Boolean) : MapOp()
    data class Buildings3d(val visible: Boolean) : MapOp()
    data class Layer(val id: String, val visible: Boolean) : MapOp()
    data class Marker(val lng: Double, val lat: Double, val label: String) : MapOp()
    object MarkersClear : MapOp()
    data class Route(val geojson: String, val bounds: List<Double>) : MapOp()
    object RouteClear : MapOp()
    data class MyLocation(val lng: Double, val lat: Double, val follow: Boolean) : MapOp()
    object MyLocationHide : MapOp()
    data class QueryRegionPlaces(val query: String) : MapOp()
    data class Unknown(val op: String) : MapOp()
}

object MapOps {

    fun parse(json: String): MapOp {
        val root = runCatching { parseJson(json) }.getOrNull() ?: return MapOp.Unknown("")
        val op = root.str("op") ?: return MapOp.Unknown("")
        val m = root.asObjMap()
        fun num(key: String, def: Double = 0.0): Double {
            val v = m?.get(key) as? JsonNode.Num ?: return def
            return v.value
        }
        fun bool(key: String): Boolean = (m?.get(key) as? JsonNode.Bool)?.value ?: false
        fun strv(key: String): String = root.str(key) ?: ""
        fun bounds(key: String): List<Double> =
            (m?.get(key) as? JsonNode.Arr)?.items
                ?.mapNotNull { (it as? JsonNode.Num)?.value }
                ?.takeIf { it.size == 4 && it.all { d -> d.isFinite() } }
                ?: emptyList()
        return when (op) {
            "setStyle" -> MapOp.SetStyle(strv("type"), strv("theme"))
            "setOfflineRegion" -> MapOp.SetOfflineRegion(strv("region"), bounds("bounds"))
            "fitBounds" -> MapOp.FitBounds(num("w"), num("s"), num("e"), num("n"), num("padding", 64.0).toInt(), num("maxZoom", 16.0))
            "flyTo" -> MapOp.FlyTo(num("lng"), num("lat"), num("zoom", 15.0), num("duration", 900.0).toInt())
            "flyToCam" -> MapOp.FlyToCam(num("lng"), num("lat"), num("zoom", 16.0), num("bearing"), num("pitch"), num("duration", 800.0).toInt())
            "jumpTo" -> MapOp.JumpTo(num("lng"), num("lat"), num("zoom", 15.0))
            "zoomBy" -> MapOp.ZoomBy(num("delta", 0.0).toInt())
            "resetNorth" -> MapOp.ResetNorth
            "setPitch" -> MapOp.SetPitch(bool("enabled"))
            "buildings3d" -> MapOp.Buildings3d(bool("visible"))
            "layer" -> MapOp.Layer(strv("id"), bool("visible"))
            "marker" -> MapOp.Marker(num("lng"), num("lat"), strv("label"))
            "markersClear" -> MapOp.MarkersClear
            "route" -> MapOp.Route(strv("geojson"), bounds("bounds"))
            "routeClear" -> MapOp.RouteClear
            "myLocation" -> MapOp.MyLocation(num("lng"), num("lat"), bool("follow"))
            "myLocationHide" -> MapOp.MyLocationHide
            "queryRegionPlaces" -> MapOp.QueryRegionPlaces(strv("query"))
            else -> MapOp.Unknown(op)
        }
    }
}
