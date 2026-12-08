/* MetroPulse Maps — MapLibre GL JS rendering engine, CHROME-LESS.
 *
 * v1.9.9: this canvas renders the map ONLY. Every visible control (search
 * bar, buttons, place card, route panel, scale, compass) is a NATIVE Compose
 * overlay driven through the two-way bridge:
 *
 *   Native → JS   window.MpMapCmd('{"op":...}')       (commands, queued pre-init)
 *   JS → Native   MpHost.onEvent(json)                (Android JavascriptInterface)
 *                 window.webkit.messageHandlers.mp    (iOS WKScriptMessageHandler)
 *
 * Params: ?region=<id|none>&style=dark|light&type=default|satellite|terrain
 *         &bounds=w,s,e,n
 *
 * type=default    → LIVE OpenFreeMap vector map (liberty / dark); falls back
 *                   to the offline PMTiles region style when unreachable.
 * type=satellite  → Esri World Imagery raster + OMT place labels (live).
 * type=terrain    → OpenFreeMap + AWS terrarium hillshade + 3D terrain (live).
 *
 * The page, app.js and glyphs ALWAYS come from the app's own interceptor
 * (custom scheme / asset loader) — never from the web.
 */
(function () {
  'use strict';

  var params = new URLSearchParams(location.search);
  var region = params.get('region') || 'none';
  var theme = params.get('style') === 'light' ? 'light' : 'dark';
  var type = params.get('type') === 'satellite' ? 'satellite'
    : params.get('type') === 'terrain' ? 'terrain' : 'default';
  var boundsParam = (params.get('bounds') || '').split(',').map(Number);

  var FONT = 'Noto Sans ';
  var ACCENT = '#F5B301';

  /* ── bridge: JS → Native ─────────────────────────────────────────── */

  var sendQueue = [];
  function sendEvent(obj) {
    var s = JSON.stringify(obj);
    try {
      if (window.MpHost && typeof window.MpHost.onEvent === 'function') {
        window.MpHost.onEvent(s);
        return true;
      }
    } catch (e) { /* fall through */ }
    try {
      if (window.webkit && window.webkit.messageHandlers &&
          window.webkit.messageHandlers.mp) {
        window.webkit.messageHandlers.mp.postMessage(s);
        return true;
      }
    } catch (e) { /* fall through */ }
    /* bridge not attached yet — retry a bounded number of times */
    if ((obj.__tries || 0) < 25) {
      var retry = Object.assign({}, obj);
      retry.__tries = (obj.__tries || 0) + 1;
      setTimeout(function () { sendEvent(retry); }, 120);
    }
    return false;
  }

  /* ── offline PMTiles plumbing (proven v1.9.7/8 behavior) ─────────── */

  var protocol = new pmtiles.Protocol();
  function gunzipMaybe(u8) {
    if (u8 && u8.length > 2 && u8[0] === 0x1f && u8[1] === 0x8b &&
        typeof DecompressionStream !== 'undefined') {
      var ds = new DecompressionStream('gzip');
      var stream = new Blob([u8]).stream().pipeThrough(ds);
      return new Response(stream).arrayBuffer().then(function (ab) { return new Uint8Array(ab); });
    }
    return Promise.resolve(u8);
  }
  maplibregl.addProtocol('pmtiles', function (p, abortController) {
    return Promise.resolve(protocol.tile(p, abortController)).then(function (resp) {
      var data = resp && resp.data;
      if (data && (data instanceof ArrayBuffer || ArrayBuffer.isView(data))) {
        var u8 = data instanceof Uint8Array ? data : new Uint8Array(data);
        return gunzipMaybe(u8).then(function (dec) {
          var out = Object.assign({}, resp);
          out.data = dec;
          return out;
        });
      }
      return resp;
    });
  });

  /* ── offline style builder (dark/light over the region PMTiles) ──── */

  function bodyColor(t) { return t === 'dark' ? '#0B1020' : '#F7F3EC'; }
  function waterColor(t) { return t === 'dark' ? '#0E2136' : '#B7D7E8'; }
  function roadColor(t, cls) {
    if (t === 'dark') {
      if (cls === 'motorway' || cls === 'trunk') return '#C9A227';
      if (cls === 'primary') return '#4A5B7C';
      if (cls === 'secondary') return '#3D4C6C';
      if (cls === 'tertiary') return '#33415F';
      return '#2A3550';
    }
    if (cls === 'motorway' || cls === 'trunk') return '#E7B93E';
    if (cls === 'primary') return '#F6C86A';
    return '#FFFFFF';
  }
  function casingColor(t) { return t === 'dark' ? '#131B30' : '#E4D9C6'; }
  function buildingColor(t) { return t === 'dark' ? '#141C2F' : '#E6DCCB'; }
  function building3DColor(t) { return t === 'dark' ? '#1B2540' : '#D8CBB4'; }
  function labelColor(t) { return t === 'dark' ? '#C9D4E5' : '#334155'; }
  function haloColor(t) { return t === 'dark' ? '#0B1020' : '#FFFFFF'; }
  function boundaryColor(t) { return t === 'dark' ? '#3D4C6E' : '#C9B99A'; }
  function greenColor(t) { return t === 'dark' ? '#0D1F1A' : '#CFE8CC'; }
  function landuseColor(t) { return t === 'dark' ? '#121A2C' : '#EFE9DC'; }

  function offlinePlaceLayer(source, cls, size, weight, minzoom) {
    return {
      id: 'place-' + cls,
      type: 'symbol',
      source: source,
      'source-layer': 'place',
      minzoom: minzoom || 0,
      filter: ['==', ['get', 'class'], cls],
      layout: {
        'text-field': ['coalesce', ['get', 'name:latin'], ['get', 'name']],
        'text-font': [FONT + (weight === 'bold' ? 'Bold' : 'Regular')],
        'text-size': ['step', ['zoom'],
          size, 6, size * 1.25, 9, size * 1.6, 12, size * 2.0],
        'text-letter-spacing': 0.08,
        'text-transform': cls === 'country' ? 'uppercase' : 'none',
        'text-max-width': 7,
      },
      paint: {
        'text-color': labelColor(theme),
        'text-halo-color': haloColor(theme),
        'text-halo-width': 1.4,
        'text-halo-blur': 0.5,
      },
    };
  }

  function buildOfflineStyle(t) {
    if (region === 'none') {
      return {
        version: 8,
        glyphs: 'glyphs/{fontstack}/{range}.pbf',
        sources: {},
        layers: [
          { id: 'bg', type: 'background', paint: { 'background-color': bodyColor(t) } },
        ],
      };
    }
    return {
      version: 8,
      glyphs: 'glyphs/{fontstack}/{range}.pbf',
      sources: {
        v: {
          type: 'vector',
          url: 'pmtiles://data/' + region + '/map',
          attribution: '© OpenStreetMap contributors',
        },
      },
      layers: [
        { id: 'bg', type: 'background', paint: { 'background-color': bodyColor(t) } },
        { id: 'landuse-residential', type: 'fill', source: 'v', 'source-layer': 'landuse',
          filter: ['==', ['get', 'class'], 'residential'], paint: { 'fill-color': landuseColor(t), 'fill-opacity': 0.55 } },
        { id: 'landcover-green', type: 'fill', source: 'v', 'source-layer': 'landcover',
          filter: ['in', ['get', 'class'], ['literal', ['grass', 'forest', 'wood']]],
          paint: { 'fill-color': greenColor(t), 'fill-opacity': 0.6 } },
        { id: 'landcover-ice', type: 'fill', source: 'v', 'source-layer': 'landcover',
          filter: ['==', ['get', 'class'], 'ice'], paint: { 'fill-color': t === 'dark' ? '#1A2740' : '#F2F7F8', 'fill-opacity': 0.75 } },
        { id: 'park', type: 'fill', source: 'v', 'source-layer': 'park',
          paint: { 'fill-color': greenColor(t), 'fill-opacity': 0.45 } },
        { id: 'water', type: 'fill', source: 'v', 'source-layer': 'water',
          paint: { 'fill-color': waterColor(t) } },
        { id: 'waterway', type: 'line', source: 'v', 'source-layer': 'waterway', minzoom: 8,
          paint: { 'line-color': waterColor(t), 'line-width': ['interpolate', ['linear'], ['zoom'], 8, 0.6, 14, 2.4] } },
        { id: 'building', type: 'fill', source: 'v', 'source-layer': 'building', minzoom: 13,
          paint: { 'fill-color': buildingColor(t), 'fill-outline-color': casingColor(t) } },
        { id: 'building-3d', type: 'fill-extrusion', source: 'v', 'source-layer': 'building', minzoom: 13.5,
          layout: { visibility: 'none' },
          paint: {
            'fill-extrusion-color': building3DColor(t),
            'fill-extrusion-height': ['coalesce', ['get', 'render_height'], 8],
            'fill-extrusion-base': ['coalesce', ['get', 'render_min_height'], 0],
            'fill-extrusion-opacity': 0.85,
          } },
        { id: 'road-casing', type: 'line', source: 'v', 'source-layer': 'transportation', minzoom: 6,
          filter: ['!=', ['get', 'brunnel'], 'tunnel'],
          paint: { 'line-color': casingColor(t),
            'line-width': ['interpolate', ['linear'], ['zoom'], 6, 1.6, 10, 3.2, 14, 8] } },
        { id: 'road-minor', type: 'line', source: 'v', 'source-layer': 'transportation', minzoom: 9,
          filter: ['in', ['get', 'class'], ['literal', ['minor', 'service', 'track']]],
          paint: { 'line-color': roadColor(t, 'minor'),
            'line-width': ['interpolate', ['linear'], ['zoom'], 9, 0.5, 14, 3] } },
        { id: 'road-secondary', type: 'line', source: 'v', 'source-layer': 'transportation', minzoom: 5,
          filter: ['in', ['get', 'class'], ['literal', ['secondary', 'tertiary']]],
          paint: { 'line-color': roadColor(t, 'secondary'),
            'line-width': ['interpolate', ['linear'], ['zoom'], 5, 0.6, 14, 5] } },
        { id: 'road-primary', type: 'line', source: 'v', 'source-layer': 'transportation', minzoom: 4,
          filter: ['==', ['get', 'class'], 'primary'],
          paint: { 'line-color': roadColor(t, 'primary'),
            'line-width': ['interpolate', ['linear'], ['zoom'], 4, 0.7, 14, 7] } },
        { id: 'road-motorway', type: 'line', source: 'v', 'source-layer': 'transportation', minzoom: 3,
          filter: ['in', ['get', 'class'], ['literal', ['motorway', 'trunk']]],
          paint: { 'line-color': roadColor(t, 'motorway'),
            'line-width': ['interpolate', ['linear'], ['zoom'], 3, 0.8, 14, 10] } },
        { id: 'road-path', type: 'line', source: 'v', 'source-layer': 'transportation', minzoom: 13,
          filter: ['==', ['get', 'class'], 'path'], paint: { 'line-color': casingColor(t), 'line-width': 1, 'line-dasharray': [2, 2] } },
        { id: 'boundary-country', type: 'line', source: 'v', 'source-layer': 'boundary',
          filter: ['<=', ['get', 'admin_level'], 2], paint: { 'line-color': boundaryColor(t), 'line-width': 1.4 } },
        { id: 'boundary-state', type: 'line', source: 'v', 'source-layer': 'boundary', minzoom: 4,
          filter: ['in', ['get', 'admin_level'], ['literal', [4, 6]]],
          paint: { 'line-color': boundaryColor(t), 'line-width': 0.8, 'line-dasharray': [3, 2] } },
        offlinePlaceLayer('v', 'country', 12, 'bold', 2),
        offlinePlaceLayer('v', 'state', 11, 'regular', 4),
        offlinePlaceLayer('v', 'city', 13, 'bold', 5),
        offlinePlaceLayer('v', 'town', 11, 'regular', 7),
        offlinePlaceLayer('v', 'village', 10, 'regular', 9),
        offlinePlaceLayer('v', 'suburb', 10, 'regular', 10),
        { id: 'mountain-peak', type: 'symbol', source: 'v', 'source-layer': 'mountain_peak', minzoom: 9,
          layout: { 'text-field': ['coalesce', ['get', 'name:latin'], ['get', 'name']],
            'text-font': [FONT + 'Regular'], 'text-size': 10, 'text-offset': [0, 0.8], 'text-anchor': 'top' },
          paint: { 'text-color': labelColor(t), 'text-halo-color': haloColor(t), 'text-halo-width': 1.2 } },
      ],
    };
  }

  /* ── live (streaming) styles ─────────────────────────────────────── */

  var OFM_BASE = 'https://tiles.openfreemap.org';
  var OFM_FONTS = OFM_BASE + '/fonts/{fontstack}/{range}.pbf';
  var OFM_VECTOR = OFM_BASE + '/planet';

  function fetchJson(url, timeoutMs) {
    return new Promise(function (resolve, reject) {
      var done = false;
      var timer = setTimeout(function () {
        if (!done) { done = true; reject(new Error('timeout')); }
      }, timeoutMs || 6000);
      fetch(url, { mode: 'cors' }).then(function (r) {
        if (!r.ok) throw new Error('HTTP ' + r.status);
        return r.json();
      }).then(function (json) {
        if (!done) { done = true; clearTimeout(timer); resolve(json); }
      }, function (e) {
        if (!done) { done = true; clearTimeout(timer); reject(e); }
      });
    });
  }

  function buildSatelliteStyle(t) {
    var label = t === 'dark' ? '#F2F6FF' : '#FFFFFF';
    var halo = t === 'dark' ? '#0B1020' : '#1E293B';
    function place(cls, size, weight, minzoom) {
      var layer = offlinePlaceLayer('omt', cls, size, weight, minzoom);
      layer.paint['text-color'] = label;
      layer.paint['text-halo-color'] = halo;
      layer.paint['text-halo-width'] = 1.6;
      return layer;
    }
    return {
      version: 8,
      glyphs: 'glyphs/{fontstack}/{range}.pbf',
      sources: {
        esri: {
          type: 'raster',
          tiles: ['https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/{z}/{y}/{x}'],
          tileSize: 256,
          maxzoom: 19,
          attribution: 'Imagery © Esri, Maxar, Earthstar Geographics',
        },
        omt: {
          type: 'vector',
          url: OFM_VECTOR,
          attribution: '© OpenStreetMap contributors',
        },
      },
      layers: [
        { id: 'bg', type: 'background', paint: { 'background-color': t === 'dark' ? '#0B1020' : '#20242C' } },
        { id: 'imagery', type: 'raster', source: 'esri', paint: { 'raster-fade-duration': 200 } },
        place('country', 12, 'bold', 3),
        place('state', 11, 'regular', 5),
        place('city', 13, 'bold', 6),
        place('town', 11, 'regular', 8),
        place('village', 10, 'regular', 10),
      ],
    };
  }

  function resolveTerrainStyle(t) {
    var url = OFM_BASE + '/styles/' + (t === 'dark' ? 'dark' : 'liberty');
    return fetchJson(url, 7000).then(function (base) {
      base.glyphs = base.glyphs || OFM_FONTS;
      base.sources.dem = {
        type: 'raster-dem',
        encoding: 'terrarium',
        tiles: ['https://s3.amazonaws.com/elevation-tiles-prod/terrarium/{z}/{x}/{y}.png'],
        tileSize: 256,
        maxzoom: 15,
        attribution: 'Terrain © Mapzen, AWS Open Data',
      };
      var firstSymbolIdx = -1;
      for (var i = 0; i < base.layers.length; i++) {
        if (base.layers[i].type === 'symbol') { firstSymbolIdx = i; break; }
      }
      var hillshade = {
        id: 'mp-hillshade',
        type: 'hillshade',
        source: 'dem',
        paint: { 'hillshade-exaggeration': 0.4 },
      };
      if (firstSymbolIdx >= 0) base.layers.splice(firstSymbolIdx, 0, hillshade);
      else base.layers.push(hillshade);
      return base;
    });
  }

  function resolveInitial() {
    if (type === 'satellite') {
      return fetchJson(OFM_VECTOR, 6000).then(
        function () { return { style: buildSatelliteStyle(theme), mode: 'live' }; },
        function () { return { style: null, mode: 'offline-fallback' }; }
      );
    }
    if (type === 'terrain') {
      return resolveTerrainStyle(theme).then(
        function (style) { return { style: style, mode: 'live' }; },
        function () { return { style: null, mode: 'offline-fallback' }; }
      );
    }
    var url = OFM_BASE + '/styles/' + (theme === 'dark' ? 'dark' : 'liberty');
    return fetchJson(url, 6000).then(
      function () { return { style: url, mode: 'live' }; },
      function () { return { style: null, mode: 'offline-fallback' }; }
    );
  }

  /* ── bridge layers (added on EVERY style) ────────────────────────── */

  function firstVectorSourceKey(map) {
    var sources = (map.getStyle() || {}).sources || {};
    var keys = Object.keys(sources);
    for (var i = 0; i < keys.length; i++) {
      if (sources[keys[i]].type === 'vector') return keys[i];
    }
    return null;
  }

  function hasLayer(map, id) { try { return !!map.getLayer(id); } catch (e) { return false; } }

  function addBridgeLayers(map) {
    try {
      /* my location — halo + blue dot (visible after the first fix) */
      if (!map.getSource('mp-me')) {
        map.addSource('mp-me', { type: 'geojson', data: { type: 'FeatureCollection', features: [] } });
        map.addLayer({
          id: 'mp-me-halo', type: 'circle', source: 'mp-me', layout: { visibility: 'none' },
          paint: { 'circle-radius': 18, 'circle-color': '#1A73E8', 'circle-opacity': 0.18,
                   'circle-pitch-alignment': 'map' },
        });
        map.addLayer({
          id: 'mp-me-dot', type: 'circle', source: 'mp-me', layout: { visibility: 'none' },
          paint: { 'circle-radius': 9, 'circle-color': '#1A73E8', 'circle-opacity': 1,
                   'circle-stroke-width': 2.5, 'circle-stroke-color': '#FFFFFF',
                   'circle-pitch-alignment': 'map' },
        });
      }

      /* search result marker */
      if (!map.getSource('mp-markers')) {
        map.addSource('mp-markers', { type: 'geojson', data: { type: 'FeatureCollection', features: [] } });
        map.addLayer({
          id: 'mp-marker-dot', type: 'circle', source: 'mp-markers',
          paint: { 'circle-radius': 8, 'circle-color': ACCENT, 'circle-opacity': 1,
                   'circle-stroke-width': 2.5, 'circle-stroke-color': '#FFFFFF',
                   'circle-pitch-alignment': 'map' },
        });
        map.addLayer({
          id: 'mp-marker-label', type: 'symbol', source: 'mp-markers', minzoom: 3,
          layout: {
            'text-field': ['coalesce', ['get', 'label'], ''],
            'text-font': [FONT + 'Bold'],
            'text-size': 12,
            'text-offset': [0, 1.6],
            'text-anchor': 'top',
            'text-max-width': 9,
          },
          paint: { 'text-color': labelColor(theme), 'text-halo-color': haloColor(theme),
                   'text-halo-width': 1.6 },
        });
      }

      /* route line */
      if (!map.getSource('mp-route')) {
        map.addSource('mp-route', { type: 'geojson', data: { type: 'FeatureCollection', features: [] } });
        map.addLayer({
          id: 'mp-route-casing', type: 'line', source: 'mp-route', layout: { visibility: 'none' },
          paint: { 'line-color': '#0B3FA0', 'line-width': 10, 'line-opacity': 0.9, 'line-cap': 'round', 'line-join': 'round' },
        });
        map.addLayer({
          id: 'mp-route-main', type: 'line', source: 'mp-route', layout: { visibility: 'none' },
          paint: { 'line-color': '#1A73E8', 'line-width': 6, 'line-opacity': 1, 'line-cap': 'round', 'line-join': 'round' },
        });
      }

      /* overlay raster sources (hidden until toggled) */
      if (!map.getSource('mp-transit')) {
        map.addSource('mp-transit', {
          type: 'raster',
          tiles: ['https://a.tiles.openrailwaymap.org/standard/{z}/{x}/{y}.png',
                  'https://b.tiles.openrailwaymap.org/standard/{z}/{x}/{y}.png',
                  'https://c.tiles.openrailwaymap.org/standard/{z}/{x}/{y}.png'],
          tileSize: 256, maxzoom: 19,
          attribution: '© OpenRailwayMap (CC-BY-SA)',
        });
        map.addLayer({ id: 'mp-layer-transit', type: 'raster', source: 'mp-transit',
                       layout: { visibility: 'none' }, paint: { 'raster-opacity': 0.85 } });
      }
      if (!map.getSource('mp-biking')) {
        map.addSource('mp-biking', {
          type: 'raster',
          tiles: ['https://a.tile-cyclosm.openstreetmap.fr/cyclosm/{z}/{x}/{y}.png',
                  'https://b.tile-cyclosm.openstreetmap.fr/cyclosm/{z}/{x}/{y}.png'],
          tileSize: 256, maxzoom: 20,
          attribution: '© CyclOSM | © OpenStreetMap contributors',
        });
        map.addLayer({ id: 'mp-layer-biking', type: 'raster', source: 'mp-biking',
                       layout: { visibility: 'none' }, paint: { 'raster-opacity': 0.8 } });
      }

      /* street-name overlay (reveals street labels on satellite/offline) */
      var vec = firstVectorSourceKey(map);
      if (vec && !hasLayer(map, 'mp-layer-street')) {
        map.addLayer({
          id: 'mp-layer-street', type: 'symbol', source: vec,
          'source-layer': 'transportation_name', minzoom: 12, layout: { visibility: 'none' },
          paint: { 'text-color': labelColor(theme), 'text-halo-color': haloColor(theme),
                   'text-halo-width': 1.4 },
        });
        try { map.setLayoutProperty('mp-layer-street', 'text-field', ['coalesce', ['get', 'name:latin'], ['get', 'name']]);
              map.setLayoutProperty('mp-layer-street', 'text-font', [FONT + 'Regular']);
              map.setLayoutProperty('mp-layer-street', 'text-size', 11);
        } catch (e) { /* expression unsupported on some style versions */ }
      }

      /* 3D buildings over live styles (offline style carries its own) */
      if (vec && !hasLayer(map, 'building-3d')) {
        map.addLayer({
          id: 'building-3d', type: 'fill-extrusion', source: vec,
          'source-layer': 'building', minzoom: 13.5, layout: { visibility: 'none' },
          paint: {
            'fill-extrusion-color': building3DColor(theme),
            'fill-extrusion-height': ['coalesce', ['get', 'render_height'], 8],
            'fill-extrusion-base': ['coalesce', ['get', 'render_min_height'], 0],
            'fill-extrusion-opacity': 0.85,
          },
        });
      }

      /* terrain for non-terrain types when 3D is on (best effort) */
      if (map.getSource('dem') && typeof map.setTerrain === 'function') {
        try { map.setTerrain({ source: 'dem', exaggeration: 1.35 }); } catch (e) { }
      }
    } catch (e) { /* cosmetic additions must never kill the map */ }
  }

  /* ── camera reporting (throttled) ────────────────────────────────── */

  var lastCamSent = 0;
  function sendCamera(map, force) {
    var now = Date.now();
    if (!force && now - lastCamSent < 180) return;
    lastCamSent = now;
    var c = map.getCenter();
    var meters = 156543.03392 * Math.cos(c.lat * Math.PI / 180) / Math.pow(2, map.getZoom());
    sendEvent({
      ev: 'camera',
      lng: +c.lng.toFixed(6), lat: +c.lat.toFixed(6),
      zoom: +map.getZoom().toFixed(2),
      bearing: +map.getBearing().toFixed(1),
      pitch: +map.getPitch().toFixed(1),
      metersPerPx: +meters.toFixed(1),
    });
  }

  /* ── named-feature lookup at a click point ───────────────────────── */

  var NAMED_SOURCE_LAYERS = ['place', 'poi', 'mountain_peak', 'transportation_name', 'water'];
  function topNamedFeature(map, pt) {
    try {
      var feats = map.queryRenderedFeatures(pt, {});
      for (var i = 0; i < feats.length; i++) {
        var f = feats[i];
        var name = f.properties && (f.properties['name:latin'] || f.properties.name);
        if (name && f.layer && f.layer.sourceLayer &&
            NAMED_SOURCE_LAYERS.indexOf(f.layer.sourceLayer) >= 0) {
          return { name: name, kind: f.layer.sourceLayer };
        }
      }
      var any = feats[0];
      if (any && any.properties && (any.properties['name:latin'] || any.properties.name)) {
        return { name: any.properties['name:latin'] || any.properties.name,
                 kind: (any.layer && any.layer.sourceLayer) || 'map' };
      }
    } catch (e) { /* fine */ }
    return null;
  }

  /* ── map bootstrap ───────────────────────────────────────────────── */

  var fellBackToOffline = false;
  var pendingCmds = [];
  var overlayState = { transit: false, biking: false, street: false };
  var buildingsOn = false;
  var pitchOn = false;

  function applyOverlay(map, id, visible) {
    try {
      if (hasLayer(map, 'mp-layer-' + id)) {
        map.setLayoutProperty('mp-layer-' + id, 'visibility', visible ? 'visible' : 'none');
      }
    } catch (e) { }
  }

  resolveInitial().then(function (res) {
    var offline = res.mode !== 'live' || res.style === null;
    var style = res.style || buildOfflineStyle(theme);

    var map = new maplibregl.Map({
      container: 'map',
      style: style,
      attributionControl: false,
      fadeDuration: 120,
      attributionControlOptions: { compact: true },
    });
    window.__map = map;
    window.__mapReady = false;
    window.__mapErrors = [];

    map.addControl(new maplibregl.AttributionControl({
      compact: true,
      customAttribution: '© OpenStreetMap contributors',
    }), 'bottom-right');

    if (boundsParam.length === 4 && boundsParam.every(isFinite)) {
      map.fitBounds([[boundsParam[0], boundsParam[1]], [boundsParam[2], boundsParam[3]]],
        { padding: 48, duration: 0, maxZoom: 13 });
    } else {
      map.jumpTo({ center: [20, 15], zoom: 1.6 });
    }

    function styleReady() {
      addBridgeLayers(map);
      applyOverlay(map, 'transit', overlayState.transit);
      applyOverlay(map, 'biking', overlayState.biking);
      applyOverlay(map, 'street', overlayState.street);
      if (hasLayer(map, 'building-3d')) {
        map.setLayoutProperty('building-3d', 'visibility', buildingsOn ? 'visible' : 'none');
      }
      if (hasLayer(map, 'mp-route-main') && routeVisible) {
        map.setLayoutProperty('mp-route-main', 'visibility', 'visible');
        map.setLayoutProperty('mp-route-casing', 'visibility', 'visible');
      }
    }

    map.on('style.load', styleReady);

    map.on('load', function () {
      window.__mapReady = true;
      sendEvent({ ev: 'map-ready', live: !offline, region: region, type: type });
      sendCamera(map, true);
    });

    map.on('move', function () { sendCamera(map, false); });
    map.on('moveend', function () { sendCamera(map, true); });

    map.on('click', function (e) {
      var named = topNamedFeature(map, e.point);
      sendEvent({
        ev: 'click',
        lng: +e.lngLat.lng.toFixed(6),
        lat: +e.lngLat.lat.toFixed(6),
        name: named ? named.name : null,
        kind: named ? named.kind : null,
      });
    });

    map.on('error', function (e) {
      var msg = (e && e.error && (e.error.message || e.error.status)) || '';
      window.__mapErrors.push(String(msg));
      sendEvent({ ev: 'map-error', msg: String(msg).slice(0, 200) });
      if (String(msg).indexOf('pmtiles') !== -1 || String(msg).indexOf('404') !== -1) {
        if (region !== 'none') {
          sendEvent({ ev: 'notice', kind: 'region-missing' });
        }
      } else if (!offline && String(msg).match(/fetch|network|Failed|load/i)) {
        if (region !== 'none' && !fellBackToOffline) {
          fellBackToOffline = true;
          sendEvent({ ev: 'notice', kind: 'fell-back-offline' });
          try { map.setStyle(buildOfflineStyle(theme), { diff: false }); } catch (err) { }
        } else {
          sendEvent({ ev: 'notice', kind: 'live-unreachable' });
        }
      }
    });

    /* ── command handling ────────────────────────────────────────────── */

    var routeVisible = false;

    function handleCmd(raw) {
      var cmd;
      try { cmd = JSON.parse(raw); } catch (e) { return; }
      if (!cmd || !cmd.op) return;
      try {
        switch (cmd.op) {
          case 'setStyle': {
            theme = cmd.theme === 'light' ? 'light' : 'dark';
            if (cmd.type) type = cmd.type;
            var cam = map.getCenter() ? {
              center: map.getCenter(), zoom: map.getZoom(),
              bearing: map.getBearing(), pitch: map.getPitch(),
            } : null;
            var next;
            if (type === 'satellite') next = buildSatelliteStyle(theme);
            else if (type === 'terrain') { resolveTerrainStyle(theme).then(applyNext); return; }
            else next = OFM_BASE + '/styles/' + (theme === 'dark' ? 'dark' : 'liberty');
            function applyNext(s) {
              map.setStyle(s, { diff: false });
              map.once('style.load', function () {
                if (cam) map.jumpTo(cam);
                if (map.getSource('dem') && typeof map.setTerrain === 'function') {
                  try { map.setTerrain({ source: 'dem', exaggeration: 1.35 }); } catch (e) { }
                }
              });
            }
            map.setStyle(next, { diff: false });
            map.once('style.load', function () { if (cam) map.jumpTo(cam); });
            offline = false;
            fellBackToOffline = false;
            break;
          }
          case 'setOfflineRegion': {
            region = cmd.region || 'none';
            var cam2 = { center: map.getCenter(), zoom: map.getZoom(),
                         bearing: map.getBearing(), pitch: map.getPitch() };
            map.setStyle(buildOfflineStyle(theme), { diff: false });
            map.once('style.load', function () {
              map.jumpTo(cam2);
              if (cmd.bounds && cmd.bounds.length === 4) {
                map.fitBounds([[cmd.bounds[0], cmd.bounds[1]], [cmd.bounds[2], cmd.bounds[3]]],
                  { padding: 48, duration: 400, maxZoom: 13 });
              }
            });
            offline = true;
            fellBackToOffline = false;
            break;
          }
          case 'fitBounds': {
            if (cmd.w !== undefined) {
              map.fitBounds([[cmd.w, cmd.s], [cmd.e, cmd.n]],
                { padding: cmd.padding || 64, duration: cmd.duration || 600, maxZoom: cmd.maxZoom || 16 });
            }
            break;
          }
          case 'flyTo': {
            map.flyTo({
              center: [cmd.lng, cmd.lat],
              zoom: cmd.zoom || 15,
              duration: cmd.duration || 900,
              essential: true,
            });
            break;
          }
          case 'flyToCam': {
            map.flyTo({
              center: [cmd.lng, cmd.lat],
              zoom: cmd.zoom || 16,
              bearing: cmd.bearing || 0,
              pitch: cmd.pitch || 0,
              duration: cmd.duration || 800,
              essential: true,
            });
            break;
          }
          case 'jumpTo': {
            map.jumpTo({ center: [cmd.lng, cmd.lat], zoom: cmd.zoom || 15,
                         bearing: cmd.bearing || 0, pitch: cmd.pitch || 0 });
            break;
          }
          case 'zoomBy': {
            map.easeTo({ zoom: map.getZoom() + (cmd.delta || 1), duration: 260 });
            break;
          }
          case 'resetNorth': {
            map.easeTo({ bearing: 0, duration: 350 });
            break;
          }
          case 'setPitch': {
            pitchOn = !!cmd.enabled;
            map.easeTo({ pitch: pitchOn ? 55 : 0, duration: 400 });
            if (hasLayer(map, 'building-3d')) {
              map.setLayoutProperty('building-3d', 'visibility', (pitchOn || buildingsOn) ? 'visible' : 'none');
            }
            break;
          }
          case 'buildings3d': {
            buildingsOn = !!cmd.visible;
            if (hasLayer(map, 'building-3d')) {
              map.setLayoutProperty('building-3d', 'visibility', buildingsOn ? 'visible' : 'none');
              if (buildingsOn) map.easeTo({ pitch: Math.max(map.getPitch(), 45), duration: 450 });
            }
            break;
          }
          case 'layer': {
            if (cmd.id === 'transit' || cmd.id === 'biking' || cmd.id === 'street') {
              overlayState[cmd.id] = !!cmd.visible;
              applyOverlay(map, cmd.id, overlayState[cmd.id]);
            }
            break;
          }
          case 'marker': {
            if (map.getSource('mp-markers')) {
              map.getSource('mp-markers').setData({
                type: 'FeatureCollection',
                features: [{
                  type: 'Feature',
                  geometry: { type: 'Point', coordinates: [cmd.lng, cmd.lat] },
                  properties: { label: cmd.label || '' },
                }],
              });
            }
            break;
          }
          case 'markersClear': {
            if (map.getSource('mp-markers')) {
              map.getSource('mp-markers').setData({ type: 'FeatureCollection', features: [] });
            }
            break;
          }
          case 'route': {
            if (map.getSource('mp-route') && cmd.geojson) {
              map.getSource('mp-route').setData(cmd.geojson);
              routeVisible = true;
              if (hasLayer(map, 'mp-route-main')) {
                map.setLayoutProperty('mp-route-main', 'visibility', 'visible');
                map.setLayoutProperty('mp-route-casing', 'visibility', 'visible');
              }
              if (cmd.bounds && cmd.bounds.length === 4) {
                map.fitBounds([[cmd.bounds[0], cmd.bounds[1]], [cmd.bounds[2], cmd.bounds[3]]],
                  { padding: { top: 130, bottom: 300, left: 40, right: 40 }, duration: 700, maxZoom: 16 });
              }
            }
            break;
          }
          case 'routeClear': {
            routeVisible = false;
            if (map.getSource('mp-route')) {
              map.getSource('mp-route').setData({ type: 'FeatureCollection', features: [] });
            }
            if (hasLayer(map, 'mp-route-main')) {
              map.setLayoutProperty('mp-route-main', 'visibility', 'none');
              map.setLayoutProperty('mp-route-casing', 'visibility', 'none');
            }
            break;
          }
          case 'myLocation': {
            if (map.getSource('mp-me')) {
              map.getSource('mp-me').setData({
                type: 'FeatureCollection',
                features: [{
                  type: 'Feature',
                  geometry: { type: 'Point', coordinates: [cmd.lng, cmd.lat] },
                  properties: {},
                }],
              });
              ['mp-me-dot', 'mp-me-halo'].forEach(function (id) {
                if (hasLayer(map, id)) map.setLayoutProperty(id, 'visibility', 'visible');
              });
            }
            if (cmd.follow) {
              map.easeTo({ center: [cmd.lng, cmd.lat], duration: 600 });
            }
            break;
          }
          case 'myLocationHide': {
            ['mp-me-dot', 'mp-me-halo'].forEach(function (id) {
              if (hasLayer(map, id)) map.setLayoutProperty(id, 'visibility', 'none');
            });
            break;
          }
          case 'queryRegionPlaces': {
            var q = (cmd.query || '').toLowerCase();
            var out = [];
            var seen = {};
            try {
              var vecSrc = firstVectorSourceKey(map);
              if (vecSrc && q.length >= 2) {
                ['place', 'mountain_peak'].forEach(function (sl) {
                  var feats = map.querySourceFeatures(vecSrc, { sourceLayer: sl });
                  for (var i = 0; i < feats.length && out.length < 12; i++) {
                    var p = feats[i].properties || {};
                    var n = p['name:latin'] || p.name;
                    if (!n) continue;
                    var key = n.toLowerCase();
                    if (seen[key]) continue;
                    if (key.indexOf(q) !== 0 && key.indexOf(q) === -1) continue;
                    seen[key] = true;
                    var geom = feats[i].geometry;
                    if (geom && geom.type === 'Point') {
                      out.push({ name: n, kind: sl,
                                 lng: +geom.coordinates[0].toFixed(6),
                                 lat: +geom.coordinates[1].toFixed(6) });
                    }
                  }
                });
              }
            } catch (e) { /* offline search best-effort */ }
            sendEvent({ ev: 'places', query: cmd.query || '', results: out });
            break;
          }
          case 'getCamera': {
            sendCamera(map, true);
            break;
          }
        }
      } catch (e) {
        window.__mapErrors.push('cmd ' + cmd.op + ': ' + String(e));
      }
    }

    /* Native may send commands before the page finishes booting — queue. */
    window.MpMapCmd = function (raw) {
      if (!window.__map || !window.__mapReady) { pendingCmds.push(raw); return; }
      handleCmd(raw);
    };
    /* drain anything that arrived during boot */
    function drain() {
      var cmds = pendingCmds.splice(0, pendingCmds.length);
      cmds.forEach(handleCmd);
    }
    setTimeout(drain, 0);
    map.once('load', drain);
    setTimeout(drain, 400);
    setTimeout(drain, 1200);
  });
})();
