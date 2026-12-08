/* MetroPulse Maps — MapLibre GL JS viewer with LIVE global map styles plus
 * the offline PMTiles region renderer.
 *
 * Params: ?region=<id|none>&style=dark|light&type=default|satellite|terrain&bounds=w,s,e,n
 *
 * type=default    → LIVE OpenFreeMap vector map (liberty in light theme,
 *                   dark in dark theme) whenever the network is reachable;
 *                   falls back to the offline PMTiles region style otherwise.
 * type=satellite  → Esri World Imagery raster + place labels (streams live).
 * type=terrain    → OpenFreeMap + AWS terrarium elevation hillshade + 3D
 *                   terrain + sky (streams live).
 *
 * Any type falls back to the offline PMTiles style when the network style
 * cannot be fetched; the page itself, app.js and the glyphs ALWAYS come from
 * the app's own interceptor (custom scheme / asset loader), never the web. */
(function () {
  'use strict';

  var params = new URLSearchParams(location.search);
  var region = params.get('region') || 'none';
  var theme = params.get('style') === 'light' ? 'light' : 'dark';
  var type = params.get('type') === 'satellite' ? 'satellite'
    : params.get('type') === 'terrain' ? 'terrain' : 'default';
  var boundsParam = (params.get('bounds') || '').split(',').map(Number);

  /* ── offline PMTiles plumbing (unchanged behavior) ─────────────── */

  var FONT = 'Noto Sans ';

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
  window.__tileCalls = 0;
  window.__mapErrors = [];
  maplibregl.addProtocol('pmtiles', function (params, abortController) {
    window.__tileCalls++;
    return Promise.resolve(protocol.tile(params, abortController)).then(function (resp) {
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
    }, function (e) {
      window.__mapErrors.push(String(e));
      throw e;
    });
  });

  /* ── offline style builder (dark/light over the region PMTiles) ── */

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
    /* No region installed → a clean background-only style. Building the full
     * style here would point at "pmtiles://data/none/map", 404, and slap the
     * misleading "Region data not found" bubble on a fresh install (the
     * v1.9.7 empty-map report). The real fallback style is only built when a
     * region actually exists. */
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

  /* ── live (streaming) styles ───────────────────────────────────── */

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

  /* Satellite: Esri World Imagery + OMT place labels with local glyphs. */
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

  /* Terrain: OpenFreeMap vector base + terrarium DEM hillshade + sky.
   * Resolved asynchronously (the base style JSON is fetched first). */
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

  /* Resolve what style object/URL the map should open with, plus a note
   * explaining the chosen mode. Always resolves (never rejects). */
  function resolveInitial() {
    if (type === 'satellite') {
      // preflight the vector source (label data) — if the network is dead
      // the imagery would never load either, so fall back to the region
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
    // default: live OpenFreeMap, offline region fallback
    var url = OFM_BASE + '/styles/' + (theme === 'dark' ? 'dark' : 'liberty');
    return fetchJson(url, 6000).then(
      function () { return { style: url, mode: 'live' }; },
      function () { return { style: null, mode: 'offline-fallback' }; }
    );
  }

  /* ── status chip ───────────────────────────────────────────────── */

  var status = document.getElementById('status');
  function showStatus(msg, sticky) {
    status.textContent = msg;
    status.style.display = 'block';
    if (!sticky) setTimeout(function () { status.style.display = 'none'; }, 3500);
  }

  /* ── map bootstrap ───────────────────────────────────────────────── */

  var fellBackToOffline = false;

  resolveInitial().then(function (res) {
    var offline = res.mode !== 'live' || res.style === null;
    var style = res.style || buildOfflineStyle(theme);

    var map = new maplibregl.Map({
      container: 'map',
      style: style,
      attributionControl: false,
      fadeDuration: 120,
    });
    window.__map = map;
    window.__mapReady = false;

    map.addControl(new maplibregl.NavigationControl({ showCompass: true, visualizePitch: true }), 'top-left');
    map.addControl(new maplibregl.ScaleControl({ unit: 'metric' }), 'bottom-left');
    map.addControl(new maplibregl.AttributionControl({
      compact: true,
      customAttribution: '© OpenStreetMap contributors',
    }), 'bottom-right');

    if (boundsParam.length === 4 && boundsParam.every(isFinite)) {
      map.fitBounds([[boundsParam[0], boundsParam[1]], [boundsParam[2], boundsParam[3]]],
        { padding: 40, duration: 0, maxZoom: 13 });
    } else {
      // world view — the live map is real everywhere, start wide
      map.jumpTo({ center: [20, 15], zoom: 1.6 });
    }

    function firstVectorSourceKey() {
      var keys = Object.keys(map.getStyle().sources || {});
      for (var i = 0; i < keys.length; i++) {
        if (map.getStyle().sources[keys[i]].type === 'vector') return keys[i];
      }
      return null;
    }

    /* 3D buildings — works over the offline region AND every live style
     * (the OMT tiles always carry render_height). Added hidden; the ⌂
     * toolbar button reveals it. */
    map.on('load', function () {
      try {
        var src = firstVectorSourceKey();
        if (src && !map.getLayer('building-3d')) {
          map.addLayer({
            id: 'building-3d',
            type: 'fill-extrusion',
            source: src,
            'source-layer': 'building',
            minzoom: 13.5,
            layout: { visibility: 'none' },
            paint: {
              'fill-extrusion-color': building3DColor(theme),
              'fill-extrusion-height': ['coalesce', ['get', 'render_height'], 8],
              'fill-extrusion-base': ['coalesce', ['get', 'render_min_height'], 0],
              'fill-extrusion-opacity': 0.85,
            },
          });
        }
        if (type === 'terrain' && map.getSource('dem')) {
          map.setTerrain({ source: 'dem', exaggeration: 1.35 });
        }
        if (typeof map.setSky === 'function' && (type === 'terrain' || theme === 'dark')) {
          map.setSky({
            'sky-color': theme === 'dark' ? '#0B1020' : '#8FBFE8',
            'horizon-color': theme === 'dark' ? '#16213E' : '#D8E9F8',
            'fog-color': theme === 'dark' ? '#0B1020' : '#EAF2FA',
            'sky-horizon-blend': 0.5,
            'horizon-fog-blend': 0.5,
            'fog-ground-blend': 0.5,
          });
        }
      } catch (e) { /* never let a cosmetic addition kill the map */ }

      if (offline) {
        if (region !== 'none') {
          showStatus('Offline — showing the downloaded region. Switch map type or check your connection for the live map.', true);
        } else {
          showStatus('No internet — open the map chip and download a region to use maps offline.', true);
        }
      } else if (type === 'satellite') {
        showStatus('Live satellite imagery (Esri). Download a region for offline use.', false);
      } else if (type === 'terrain') {
        showStatus('Live terrain with 3D elevation.', false);
      }
      /* showStatus already auto-hides transient (non-sticky) messages after
       * 3.5 s; the unconditional hide here used to erase the sticky offline
       * notice the instant it appeared. Sticky messages must persist. */
      window.__mapReady = true;
      if (window.mapReadyHooks) window.mapReadyHooks.forEach(function (fn) { fn(); });
    });

    map.on('error', function (e) {
      var msg = (e && e.error && (e.error.message || e.error.status)) || '';
      window.__mapErrors.push(String(msg));
      if (String(msg).indexOf('pmtiles') !== -1 || String(msg).indexOf('404') !== -1) {
        if (region !== 'none') {
          showStatus('Region data not found. Open the region manager (map chip) to download it.', true);
        }
      } else if (!offline && String(msg).match(/fetch|network|Failed|load/i)) {
        /* The live stream died mid-session. When a region is installed,
         * switch to it automatically (one-shot) instead of leaving a blank
         * map with a warning; otherwise just say what to do next. */
        if (region !== 'none' && !fellBackToOffline) {
          fellBackToOffline = true;
          showStatus('Live map unreachable — showing the downloaded region until the connection returns.', true);
          try {
            map.setStyle(buildOfflineStyle(theme), { diff: false });
          } catch (err) { /* stay on the live style; the message explains it */ }
        } else {
          showStatus('Live map unreachable — check your connection. Download a region for offline use.', true);
        }
      }
    });

    /* ── toolbar ───────────────────────────────────────────────────── */

    var btn3d = document.getElementById('btn-3d');
    var btnTheme = document.getElementById('btn-theme');

    function currentCamera() {
      return {
        center: map.getCenter(),
        zoom: map.getZoom(),
        bearing: map.getBearing(),
        pitch: map.getPitch(),
      };
    }

    btnTheme.addEventListener('click', function () {
      theme = theme === 'dark' ? 'light' : 'dark';
      var cam = currentCamera();
      var pitched = map.getPitch() > 5;
      var next;
      if (type === 'satellite') next = buildSatelliteStyle(theme);
      else if (offline) next = buildOfflineStyle(theme);
      else next = OFM_BASE + '/styles/' + (theme === 'dark' ? 'dark' : 'liberty');
      map.setStyle(next, { diff: false });
      map.once('style.load', function () {
        map.jumpTo(cam);
        try {
          var src = firstVectorSourceKey();
          if (src && !map.getLayer('building-3d')) {
            map.addLayer({
              id: 'building-3d',
              type: 'fill-extrusion',
              source: src,
              'source-layer': 'building',
              minzoom: 13.5,
              layout: { visibility: pitched ? 'visible' : 'none' },
              paint: {
                'fill-extrusion-color': building3DColor(theme),
                'fill-extrusion-height': ['coalesce', ['get', 'render_height'], 8],
                'fill-extrusion-base': ['coalesce', ['get', 'render_min_height'], 0],
                'fill-extrusion-opacity': 0.85,
              },
            });
          } else if (map.getLayer('building-3d')) {
            map.setLayoutProperty('building-3d', 'visibility', pitched ? 'visible' : 'none');
          }
          if (typeof map.setSky === 'function') {
            map.setSky({
              'sky-color': theme === 'dark' ? '#0B1020' : '#8FBFE8',
              'horizon-color': theme === 'dark' ? '#16213E' : '#D8E9F8',
              'fog-color': theme === 'dark' ? '#0B1020' : '#EAF2FA',
              'sky-horizon-blend': 0.5,
              'horizon-fog-blend': 0.5,
              'fog-ground-blend': 0.5,
            });
          }
        } catch (e) { /* cosmetic */ }
        btn3d.classList.toggle('active', pitched);
      });
    });

    btn3d.addEventListener('click', function () {
      if (!map.getLayer('building-3d')) return;
      var vis = map.getLayoutProperty('building-3d', 'visibility');
      var enable = vis !== 'visible';
      map.setLayoutProperty('building-3d', 'visibility', enable ? 'visible' : 'none');
      btn3d.classList.toggle('active', enable);
      map.easeTo({ pitch: enable ? 45 : 0, duration: 350 });
    });
  });
})();
