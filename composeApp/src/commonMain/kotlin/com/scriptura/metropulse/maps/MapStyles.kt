package com.scriptura.metropulse.maps

/* ── Map style builders — EXACT port of the proven v1.9.x web canvas
 * styles (app.js) to JSON strings for MapLibre Native. The offline style
 * renders the installed region's PMTiles archive with the app's own color
 * language; satellite = Esri World Imagery + OMT place labels; terrain =
 * OpenFreeMap + AWS terrarium hillshade. Fonts/glyphs come from the app
 * bundle (Android asset:///glyphs). Used by the Android native canvas;
 * iOS uses Apple MapKit's own styling. ── */

object MapStyles {

    const val OFM_BASE = "https://tiles.openfreemap.org"
    const val OFM_FONTS = "$OFM_BASE/fonts/{fontstack}/{range}.pbf"
    const val FONT_STACK = "Noto Sans"
    const val ACCENT = "#F5B301"

    private fun bodyColor(t: String) = if (t == "dark") "#0B1020" else "#F7F3EC"
    private fun waterColor(t: String) = if (t == "dark") "#0E2136" else "#B7D7E8"
    private fun roadColor(t: String, cls: String): String = when {
        t == "dark" -> when (cls) {
            "motorway", "trunk" -> "#C9A227"
            "primary" -> "#4A5B7C"
            "secondary" -> "#3D4C6C"
            "tertiary" -> "#33415F"
            else -> "#2A3550"
        }
        cls == "motorway" || cls == "trunk" -> "#E7B93E"
        cls == "primary" -> "#F6C86A"
        else -> "#FFFFFF"
    }
    private fun casingColor(t: String) = if (t == "dark") "#131B30" else "#E4D9C6"
    private fun buildingColor(t: String) = if (t == "dark") "#141C2F" else "#E6DCCB"
    private fun building3DColor(t: String) = if (t == "dark") "#1B2540" else "#D8CBB4"
    private fun labelColor(t: String) = if (t == "dark") "#C9D4E5" else "#334155"
    private fun haloColor(t: String) = if (t == "dark") "#0B1020" else "#FFFFFF"
    private fun boundaryColor(t: String) = if (t == "dark") "#3D4C6E" else "#C9B99A"
    private fun greenColor(t: String) = if (t == "dark") "#0D1F1A" else "#CFE8CC"
    private fun landuseColor(t: String) = if (t == "dark") "#121A2C" else "#EFE9DC"

    /** Offline style over an installed region PMTiles archive.
     *  @param pmtilesUrl "pmtiles://<abs path>" — native PMTiles scheme. */
    fun offline(pmtilesUrl: String, t: String, glyphsUrl: String): String {
        fun place(cls: String, size: Int, weight: String, minzoom: Int): String = """
            {"id":"place-$cls","type":"symbol","source":"v","source-layer":"place","minzoom":$minzoom,
             "filter":["==",["get","class"],"$cls"],
             "layout":{"text-field":["coalesce",["get","name:latin"],["get","name"]],
               "text-font":["$FONT_STACK ${if (weight == "bold") "Bold" else "Regular"}"],
               "text-size":["step",["zoom"],$size,6,${size * 1.25},9,${size * 1.6},12,${size * 2.0}],
               "text-letter-spacing":0.08,
               "text-transform":${if (cls == "country") "\"uppercase\"" else "\"none\""},
               "text-max-width":7},
             "paint":{"text-color":"${labelColor(t)}","text-halo-color":"${haloColor(t)}","text-halo-width":1.4,"text-halo-blur":0.5}}
        """.trimIndent().replace("\n", "")
        val building3d = """
            {"id":"building-3d","type":"fill-extrusion","source":"v","source-layer":"building","minzoom":13.5,
             "layout":{"visibility":"none"},
             "paint":{"fill-extrusion-color":"${building3DColor(t)}",
               "fill-extrusion-height":["coalesce",["get","render_height"],8],
               "fill-extrusion-base":["coalesce",["get","render_min_height"],0],
               "fill-extrusion-opacity":0.85}}
        """.trimIndent().replace("\n", "")
        return """
        {"version":8,"glyphs":"$glyphsUrl",
         "sources":{"v":{"type":"vector","url":"$pmtilesUrl","attribution":"© OpenStreetMap contributors"}},
         "layers":[
           {"id":"bg","type":"background","paint":{"background-color":"${bodyColor(t)}"}},
           {"id":"landuse-residential","type":"fill","source":"v","source-layer":"landuse",
             "filter":["==",["get","class"],"residential"],"paint":{"fill-color":"${landuseColor(t)}","fill-opacity":0.55}},
           {"id":"landcover-green","type":"fill","source":"v","source-layer":"landcover",
             "filter":["in",["get","class"],["literal",["grass","forest","wood"]]],
             "paint":{"fill-color":"${greenColor(t)}","fill-opacity":0.6}},
           {"id":"landcover-ice","type":"fill","source":"v","source-layer":"landcover",
             "filter":["==",["get","class"],"ice"],"paint":{"fill-color":"${if (t == "dark") "#1A2740" else "#F2F7F8"}","fill-opacity":0.75}},
           {"id":"park","type":"fill","source":"v","source-layer":"park","paint":{"fill-color":"${greenColor(t)}","fill-opacity":0.45}},
           {"id":"water","type":"fill","source":"v","source-layer":"water","paint":{"fill-color":"${waterColor(t)}"}},
           {"id":"waterway","type":"line","source":"v","source-layer":"waterway","minzoom":8,
             "paint":{"line-color":"${waterColor(t)}","line-width":["interpolate",["linear"],["zoom"],8,0.6,14,2.4]}},
           {"id":"building","type":"fill","source":"v","source-layer":"building","minzoom":13,
             "paint":{"fill-color":"${buildingColor(t)}","fill-outline-color":"${casingColor(t)}"}},
           $building3d,
           {"id":"road-casing","type":"line","source":"v","source-layer":"transportation","minzoom":6,
             "filter":["!=",["get","brunnel"],"tunnel"],
             "paint":{"line-color":"${casingColor(t)}","line-width":["interpolate",["linear"],["zoom"],6,1.6,10,3.2,14,8]}},
           {"id":"road-minor","type":"line","source":"v","source-layer":"transportation","minzoom":9,
             "filter":["in",["get","class"],["literal",["minor","service","track"]]],
             "paint":{"line-color":"${roadColor(t, "minor")}","line-width":["interpolate",["linear"],["zoom"],9,0.5,14,3]}},
           {"id":"road-secondary","type":"line","source":"v","source-layer":"transportation","minzoom":5,
             "filter":["in",["get","class"],["literal",["secondary","tertiary"]]],
             "paint":{"line-color":"${roadColor(t, "secondary")}","line-width":["interpolate",["linear"],["zoom"],5,0.6,14,5]}},
           {"id":"road-primary","type":"line","source":"v","source-layer":"transportation","minzoom":4,
             "filter":["==",["get","class"],"primary"],
             "paint":{"line-color":"${roadColor(t, "primary")}","line-width":["interpolate",["linear"],["zoom"],4,0.7,14,7]}},
           {"id":"road-motorway","type":"line","source":"v","source-layer":"transportation","minzoom":3,
             "filter":["in",["get","class"],["literal",["motorway","trunk"]]],
             "paint":{"line-color":"${roadColor(t, "motorway")}","line-width":["interpolate",["linear"],["zoom"],3,0.8,14,10]}},
           {"id":"road-path","type":"line","source":"v","source-layer":"transportation","minzoom":13,
             "filter":["==",["get","class"],"path"],"paint":{"line-color":"${casingColor(t)}","line-width":1,"line-dasharray":[2,2]}},
           {"id":"boundary-country","type":"line","source":"v","source-layer":"boundary",
             "filter":["<=",["get","admin_level"],2],"paint":{"line-color":"${boundaryColor(t)}","line-width":1.4}},
           {"id":"boundary-state","type":"line","source":"v","source-layer":"boundary","minzoom":4,
             "filter":["in",["get","admin_level"],["literal",[4,6]]],
             "paint":{"line-color":"${boundaryColor(t)}","line-width":0.8,"line-dasharray":[3,2]}},
           ${place("country", 12, "bold", 3)},
           ${place("state", 11, "regular", 4)},
           ${place("city", 13, "bold", 5)},
           ${place("town", 11, "regular", 7)},
           ${place("village", 10, "regular", 9)},
           ${place("suburb", 10, "regular", 10)},
           {"id":"mountain-peak","type":"symbol","source":"v","source-layer":"mountain_peak","minzoom":9,
             "layout":{"text-field":["coalesce",["get","name:latin"],["get","name"]],
               "text-font":["$FONT_STACK Regular"],"text-size":10,"text-offset":[0,0.8],"text-anchor":"top"},
             "paint":{"text-color":"${labelColor(t)}","text-halo-color":"${haloColor(t)}","text-halo-width":1.2}}
         ],
         "sourcesBridge":true}
        """.trimIndent()
    }

    /** Live default style URL (OpenFreeMap liberty / dark). */
    fun defaultUrl(t: String): String = "$OFM_BASE/styles/${if (t == "dark") "dark" else "liberty"}"

    /** Satellite style JSON (Esri World Imagery + OMT labels). */
    fun satellite(t: String, glyphsUrl: String): String {
        fun place(cls: String, size: Int, weight: String, minzoom: Int): String = """
            {"id":"place-$cls","type":"symbol","source":"omt","source-layer":"place","minzoom":$minzoom,
             "filter":["==",["get","class"],"$cls"],
             "layout":{"text-field":["coalesce",["get","name:latin"],["get","name"]],
               "text-font":["$FONT_STACK ${if (weight == "bold") "Bold" else "Regular"}"],
               "text-size":["step",["zoom"],$size,6,${size * 1.25},9,${size * 1.6},12,${size * 2.0}],
               "text-letter-spacing":0.08,
               "text-transform":${if (cls == "country") "\"uppercase\"" else "\"none\""},
               "text-max-width":7},
             "paint":{"text-color":"${if (t == "dark") "#F2F6FF" else "#FFFFFF"}",
               "text-halo-color":"${if (t == "dark") "#0B1020" else "#1E293B"}",
               "text-halo-width":1.6}}
        """.trimIndent().replace("\n", "")
        return """
        {"version":8,"glyphs":"$glyphsUrl",
         "sources":{
           "esri":{"type":"raster",
             "tiles":["https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/{z}/{y}/{x}"],
             "tileSize":256,"maxzoom":19,"attribution":"Imagery © Esri, Maxar, Earthstar Geographics"},
           "omt":{"type":"vector","url":"$OFM_BASE/planet","attribution":"© OpenStreetMap contributors"}},
         "layers":[
           {"id":"bg","type":"background","paint":{"background-color":"${if (t == "dark") "#0B1020" else "#20242C"}"}},
           {"id":"imagery","type":"raster","source":"esri","paint":{"raster-fade-duration":200}},
           ${place("country", 12, "bold", 3)},
           ${place("state", 11, "regular", 5)},
           ${place("city", 13, "bold", 6)},
           ${place("town", 11, "regular", 8)},
           ${place("village", 10, "regular", 10)}
         ]}
        """.trimIndent()
    }

    /* ── bridge layers appended to EVERY style (markers / route / me) ── */

    const val MARKER_SOURCE = "mp-markers"
    const val ROUTE_SOURCE = "mp-route"
    const val ME_SOURCE = "mp-me"

    fun emptyFeatureCollection() = """{"type":"FeatureCollection","features":[]}"""

    /** The GeoJSON bridge layers JSON block (sources + layers) added into
     *  every style before parsing — matching addBridgeLayers() in app.js:
     *  my-location halo + dot, marker dot + label, route casing + main,
     *  plus the hidden transit/biking raster overlays and the street-name
     *  symbol layer and 3D buildings over live styles. */
    fun bridgeLayersJson(t: String): String = """
        {"mp-me":{"type":"geojson","data":${emptyFeatureCollection()}},
         "mp-markers":{"type":"geojson","data":${emptyFeatureCollection()}},
         "mp-route":{"type":"geojson","data":${emptyFeatureCollection()}},
         "mp-transit":{"type":"raster",
           "tiles":["https://a.tiles.openrailwaymap.org/standard/{z}/{x}/{y}.png",
                    "https://b.tiles.openrailwaymap.org/standard/{z}/{x}/{y}.png",
                    "https://c.tiles.openrailwaymap.org/standard/{z}/{x}/{y}.png"],
           "tileSize":256,"maxzoom":19,"attribution":"© OpenRailwayMap (CC-BY-SA)"},
         "mp-biking":{"type":"raster",
           "tiles":["https://a.tile-cyclosm.openstreetmap.fr/cyclosm/{z}/{x}/{y}.png",
                    "https://b.tile-cyclosm.openstreetmap.fr/cyclosm/{z}/{x}/{y}.png"],
           "tileSize":256,"maxzoom":20,"attribution":"© CyclOSM | © OpenStreetMap contributors"}}
    """.trimIndent()

    /** Layer definitions for the bridge (appended at the end of a style's
     *  layers array; visibility none until toggled). */
    fun bridgeStyleLayersJson(t: String): String = """
        [{"id":"mp-me-halo","type":"circle","source":"mp-me","layout":{"visibility":"none"},
          "paint":{"circle-radius":18,"circle-color":"#1A73E8","circle-opacity":0.18,"circle-pitch-alignment":"map"}},
         {"id":"mp-me-dot","type":"circle","source":"mp-me","layout":{"visibility":"none"},
          "paint":{"circle-radius":9,"circle-color":"#1A73E8","circle-opacity":1,
            "circle-stroke-width":2.5,"circle-stroke-color":"#FFFFFF","circle-pitch-alignment":"map"}},
         {"id":"mp-marker-dot","type":"circle","source":"mp-markers",
          "paint":{"circle-radius":8,"circle-color":"$ACCENT","circle-opacity":1,
            "circle-stroke-width":2.5,"circle-stroke-color":"#FFFFFF","circle-pitch-alignment":"map"}},
         {"id":"mp-marker-label","type":"symbol","source":"mp-markers","minzoom":3,
          "layout":{"text-field":["coalesce",["get","label"],""],
            "text-font":["$FONT_STACK Bold"],"text-size":12,"text-offset":[0,1.6],
            "text-anchor":"top","text-max-width":9},
          "paint":{"text-color":"${labelColor(t)}","text-halo-color":"${haloColor(t)}","text-halo-width":1.6}},
         {"id":"mp-route-casing","type":"line","source":"mp-route","layout":{"visibility":"none"},
          "paint":{"line-color":"#0B3FA0","line-width":10,"line-opacity":0.9,"line-cap":"round","line-join":"round"}},
         {"id":"mp-route-main","type":"line","source":"mp-route","layout":{"visibility":"none"},
          "paint":{"line-color":"#1A73E8","line-width":6,"line-opacity":1,"line-cap":"round","line-join":"round"}},
         {"id":"mp-layer-transit","type":"raster","source":"mp-transit","layout":{"visibility":"none"},"paint":{"raster-opacity":0.85}},
         {"id":"mp-layer-biking","type":"raster","source":"mp-biking","layout":{"visibility":"none"},"paint":{"raster-opacity":0.8}}]
    """.trimIndent()
}
