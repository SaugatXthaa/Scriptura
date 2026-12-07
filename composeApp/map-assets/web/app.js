/* MetroPulse Maps — offline MapLibre GL JS + PMTiles viewer.
 * Loads 100% from the app's bundled assets and local region files; no network.
 * Params: ?region=<id>&style=dark|light&bounds=w,s,e,n */
(function () {
  'use strict';

  var params = new URLSearchParams(location.search);
  var region = params.get('region') || 'demo';
  var theme = params.get('style') === 'light' ? 'light' : 'dark';
  var boundsParam = (params.get('bounds') || '').split(',').map(Number);

  var FONT = 'Noto Sans ';

  /* PMTiles protocol (pmtiles.js resolves relative URLs against this page,
   * so the tiles are served by the app's own interceptor — fully offline).
   * Planetiler writes gzip-compressed MVT; decode in the protocol when the
   * client doesn't handle it, so tiles always render. */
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
    window.__argTypes = window.__argTypes || [];
    window.__argTypes.push([typeof abortController, abortController && abortController.constructor && abortController.constructor.name, params && params.type, params && params.url]);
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

  function placeLayer(cls, size, weight, dx) {
    return {
      id: 'place-' + cls,
      type: 'symbol',
      source: 'v',
      'source-layer': 'place',
      minzoom: dx || 0,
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

  function buildStyle(t) {
    var labelC = labelColor(t);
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
        placeLayer('country', 12, 'bold', 2),
        placeLayer('state', 11, 'regular', 4),
        placeLayer('city', 13, 'bold', 5),
        placeLayer('town', 11, 'regular', 7),
        placeLayer('village', 10, 'regular', 9),
        placeLayer('suburb', 10, 'regular', 10),
        { id: 'mountain-peak', type: 'symbol', source: 'v', 'source-layer': 'mountain_peak', minzoom: 9,
          layout: { 'text-field': ['coalesce', ['get', 'name:latin'], ['get', 'name']],
            'text-font': [FONT + 'Regular'], 'text-size': 10, 'text-offset': [0, 0.8], 'text-anchor': 'top' },
          paint: { 'text-color': labelC, 'text-halo-color': haloColor(t), 'text-halo-width': 1.2 } },
      ],
    };
  }

  var status = document.getElementById('status');
  function showStatus(msg, sticky) {
    status.textContent = msg;
    status.style.display = 'block';
    if (!sticky) setTimeout(function () { status.style.display = 'none'; }, 3500);
  }

  var map = new maplibregl.Map({
    container: 'map',
    style: buildStyle(theme),
    attributionControl: false,
    fadeDuration: 120,
  });
  map.addControl(new maplibregl.NavigationControl({ showCompass: true, visualizePitch: true }), 'top-left');
  map.addControl(new maplibregl.ScaleControl({ unit: 'metric' }), 'bottom-left');
  map.addControl(new maplibregl.AttributionControl({ compact: true, customAttribution: '© OpenStreetMap contributors' }), 'bottom-right');

  if (boundsParam.length === 4 && boundsParam.every(isFinite)) {
    map.fitBounds([[boundsParam[0], boundsParam[1]], [boundsParam[2], boundsParam[3]]],
      { padding: 40, duration: 0, maxZoom: 13 });
  }

  map.on('error', function (e) {
    var msg = (e && e.error && (e.error.message || e.error.status)) || '';
    if (String(msg).indexOf('pmtiles') !== -1 || String(msg).indexOf('404') !== -1) {
      showStatus('Region data not found. Open the region manager to download it.', true);
    }
  });
  map.on('load', function () { status.style.display = 'none'; });

  /* ── toolbar ─────────────────────────────────────────────── */
  var btn3d = document.getElementById('btn-3d');
  var btnTheme = document.getElementById('btn-theme');

  btnTheme.addEventListener('click', function () {
    theme = theme === 'dark' ? 'light' : 'dark';
    map.setStyle(buildStyle(theme), { diff: false });
    if (pitchedOn()) map.setStyleLayerVisibility('building-3d', 'visible');
  });

  var pitchedOn = function () { return map.getPitch() > 5; };

  btn3d.addEventListener('click', function () {
    var vis = map.getLayoutProperty('building-3d', 'visibility');
    var enable = vis !== 'visible';
    map.setStyleLayerVisibility('building-3d', enable ? 'visible' : 'none');
    btn3d.classList.toggle('active', enable);
    map.easeTo({ pitch: enable ? 45 : 0, duration: 350 });
  });


  /* debug probe: parse one tile's MVT layer names */
  window.__probeTile = function () {
    var p2 = new pmtiles.Protocol();
    return new Promise(function (resolve) {
      p2.tile({ url: 'pmtiles://data/liechtenstein/map/10/539/359' }, function (err, data) {
        if (err) { resolve('ERR ' + String(err)); return; }
        var u8 = data instanceof Uint8Array ? data : new Uint8Array(data);
        var wasGzip = u8[0] === 0x1f && u8[1] === 0x8b;
        var finish = function (bytes) {
          function rv(b, i) { var r = 0, s = 0; for (;;) { var c = b[i++]; r |= (c & 0x7f) << s; if (!(c & 0x80)) return r; s += 7; } }
          var names = []; var i = 0;
          try {
            while (i < bytes.length) {
              var tag = rv(bytes, i); var f = tag >> 3, wt = tag & 7;
              if (wt === 0) { rv(bytes, i); }
              else if (wt === 2) { var l = rv(bytes, i);
                if (f === 3) { var layer = bytes.subarray(i, i + l); var j = 0;
                  while (j < layer.length) { var t2 = rv(layer, j); var f2 = t2 >> 3, w2 = t2 & 7;
                    if (w2 === 0) { rv(layer, j); }
                    else if (w2 === 2) { var l2 = rv(layer, j); if (f2 === 1) names.push(new TextDecoder().decode(layer.subarray(j, j + l2))); j += l2; } }
                }
                i += l; }
            }
          } catch (e) { return resolve('PARSE_ERR ' + String(e)); }
          resolve(JSON.stringify({ len: bytes.length, wasGzip: wasGzip, layers: names }));
        };
        if (wasGzip && typeof DecompressionStream !== 'undefined') {
          new Response(new Blob([u8]).stream().pipeThrough(new DecompressionStream('gzip'))).arrayBuffer()
            .then(function (ab) { finish(new Uint8Array(ab)); }, function (e) { resolve('GZIP_ERR ' + String(e)); });
        } else finish(u8);
      });
    });
  };

  window.__map = map;
  /* probe runs on demand (eval __probeTile()) — never auto-run: a second
     * full archive fetch at load wedges low-power webviews */

  /* notify the native host that the map is interactive */
  if (window.mapReadyHooks) window.mapReadyHooks.forEach(function (fn) { fn(); });
  window.__mapReady = true;
})();
