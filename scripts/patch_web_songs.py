#!/usr/bin/env python3
"""
Patch download/scriptura-web/index.html:
1. Replace the inline 5-song SONGS array with a runtime loader for the full
   1,987-song library (songs/index.json + per-book lyric rows).
2. Replace renderSongs with a full library browser (books, artists, search).
3. Replace renderLyricsScreen/updateLyrics with rows-format rendering where a
   chord rides above the exact grapheme cluster at its offset (flutter_chord
   model), reusing the page's existing .ach/.c/.tails CSS.
"""
import re
import sys

PATH = "/home/z/my-project/download/scriptura-web/index.html"

html = open(PATH, encoding="utf-8").read()
orig_len = len(html)


def replace_span(html, start_marker, end_marker, replacement, include_start=True, include_end=False):
    i = html.find(start_marker)
    assert i != -1, f"start marker not found: {start_marker[:60]!r}"
    j = html.find(end_marker, i + len(start_marker))
    assert j != -1, f"end marker not found: {end_marker[:60]!r}"
    a = i if include_start else i + len(start_marker)
    b = j if include_end else j
    return html[:a] + replacement + html[b:]


# ── 1. SONGS array → library loader ──────────────────────────────────────────
m = re.search(r"const SONGS\s*=\s*\[", html)
assert m, "SONGS array not found"
i = m.start()
depth = 0
j = m.end() - 1
while True:
    c = html[j]
    if c == "[":
        depth += 1
    elif c == "]":
        depth -= 1
        if depth == 0:
            break
    j += 1
# include trailing ";"
if html[j + 1] == ";":
    j += 1

LIB_LOADER = r"""/* ══════════ SONGS — full songbook (1,987 songs) ══════════
   The whole library ships as static JSON beside this page:
     songs/index.json           slim index of every song
                                {id,t,n,b,a[],k,c[],bt,v?,au?,ne?,ro?}
     songs/lyrics-<book>.json   render-ready rows per book:
                                { [id]: { ne: [[text, [[utf16Offset, chord],...]], ...],
                                          ro: [...] } }
   A chord sits above the character at its offset — the flutter_chord
   positioning model. Relative paths keep any mount point working (local
   server, Render, preview). */
const BOOKS_META = [
  { id:"bhajan", label:"Bhajan" },
  { id:"chorus", label:"Chorus" },
  { id:"kids",   label:"Baal Chorus" },
  { id:"songs",  label:"Others" }
];
const SONG_DB = { index: [], byBook: {}, promise: null, count: 0, failed: false };
function loadSongLibrary(){
  if(SONG_DB.promise) return SONG_DB.promise;
  SONG_DB.promise = Promise.all([
    fetchJSON("songs/index.json"),
    ...BOOKS_META.map(b=> fetchJSON("songs/lyrics-"+b.id+".json").then(rows=>[b.id,rows]).catch(()=>[b.id,{}]))
  ]).then(([index, ...bookRows])=>{
    SONG_DB.index = Array.isArray(index) ? index : [];
    bookRows.forEach(([b,rows])=> SONG_DB.byBook[b]=rows||{});
    SONG_DB.count = SONG_DB.index.length;
    return SONG_DB;
  }).catch(err=>{
    SONG_DB.failed = true;
    SONG_DB.promise = null;   // allow retry on the next tab visit
    throw err;
  });
  return SONG_DB.promise;
}
function songRowsFor(entry){ const br = SONG_DB.byBook[entry.b]; return (br && br[entry.id]) || null; }
function songScale(e){ return e.k || (e.c && e.c[0]) || ""; }
function songTitle(e){ return e.t || (e.n ? "Song "+e.n : "Untitled"); }"""

html = html[:i] + LIB_LOADER + html[j + 1:]

# ── 2. renderSongs → full library browser ────────────────────────────────────
RENDER_SONGS = r"""const songsUI = { tab:"books", book:"bhajan", artist:null, q:"" };

function songHomeRow(e){
  const langs = [e.ne && "Nepali", e.ro && "English"].filter(Boolean).join(" + ") || "Lyrics";
  const row = el("button","songrow");
  row.innerHTML = `<div class="badge">${e.n||"♪"}</div>
    <div style="flex:1;min-width:0">
      <div class="ti">${songTitle(e)}</div>
      <div class="meta">${(e.a&&e.a.length? e.a.join(", ") : e.b)}${e.bt? " · "+e.bt : ""} · ${langs}</div>
    </div><div style="color:var(--grn2);font-weight:800;flex:0 0 auto">${songScale(e)||"—"}</div><div style="color:#5f6862">›</div>`;
  row.onclick = ()=>{ lyricState.song = e; lyricState.lang = e.ne ? "ne" : "en"; lyricState.transpose = 0; renderLyricsScreen(); };
  return row;
}

function appendSongRows(wrap, list){
  list.forEach(e=> wrap.appendChild(songHomeRow(e)));
}

function songBookList(book){
  const list = SONG_DB.index.filter(e=> e.b===book);
  if(book==="songs") list.sort((x,y)=> (x.t||"").localeCompare(y.t||""));
  else list.sort((x,y)=> (x.n||0)-(y.n||0));
  return list;
}

function renderSongs(){
  stopScroll();
  view.innerHTML = "";
  scrollWrap().scrollTop = 0;
  view.appendChild(el("div","sechead","Songbook — Nepali Christian Lyrics & Chords"));

  const inp = el("input");
  inp.type = "text"; inp.id = "songq"; inp.value = songsUI.q;
  inp.placeholder = "Search songs, numbers, artists, chords…";
  inp.style.cssText = "width:100%;background:var(--panel);border:1px solid var(--line);border-radius:14px;padding:11px 14px;color:var(--ink);font-size:14px;outline:none;margin-bottom:10px;font-family:inherit";
  view.appendChild(inp);

  // Book pills + Artist-wise entry
  const pills = el("div","chiprow");
  BOOKS_META.forEach(b=>{
    const p = el("button","chip"+(songsUI.tab==="books"&&songsUI.book===b.id&&!songsUI.artist?" on":""));
    p.textContent = b.label;
    p.onclick = ()=>{ songsUI.tab="books"; songsUI.book=b.id; songsUI.artist=null; renderSongs(); };
    pills.appendChild(p);
  });
  const ap = el("button","chip"+(songsUI.tab==="artists"?" on":""));
  ap.textContent = "Artist-wise";
  ap.onclick = ()=>{ songsUI.tab="artists"; songsUI.artist=null; renderSongs(); };
  pills.appendChild(ap);
  view.appendChild(pills);

  const listWrap = el("div");
  view.appendChild(listWrap);

  let debounce = null;
  inp.oninput = ()=>{
    songsUI.q = inp.value;
    clearTimeout(debounce);
    debounce = setTimeout(()=> renderSongList(listWrap), 130);
  };

  listWrap.innerHTML = `<div class="note">Loading songbook…</div>`;
  loadSongLibrary()
    .then(()=>{ if(curTab==="songs") renderSongList(listWrap); })
    .catch(()=>{ listWrap.innerHTML = `<div class="note">Could not load the songbook (songs/*.json). Serve this page over HTTP and reload.</div>`; });
}

function renderSongList(wrap){
  wrap.innerHTML = "";
  if(!SONG_DB.count){
    wrap.innerHTML = `<div class="note">${SONG_DB.failed ? "Songbook could not be loaded — serve this page over HTTP." : "Loading songbook…"}</div>`;
    return;
  }
  const q = songsUI.q.trim().toLowerCase();

  // Global search across all books (title, number, artist, chord)
  if(q){
    const results = SONG_DB.index.filter(e=>
      (e.t||"").toLowerCase().includes(q) ||
      String(e.n||"").includes(q) ||
      (e.a||[]).some(a=>a.toLowerCase().includes(q)) ||
      (e.c||[]).some(c=>c.toLowerCase()===q));
    wrap.appendChild(el("div","sechead",`Search — ${results.length} song${results.length===1?"":"s"}`));
    if(!results.length) wrap.appendChild(el("p","note","No songs match."));
    else{
      appendSongRows(wrap, results.slice(0,200));
      if(results.length>200) wrap.appendChild(el("p","note","Showing the first 200 — refine the search to narrow it down."));
    }
    return;
  }

  if(songsUI.tab==="artists"){
    const others = SONG_DB.index.filter(e=> e.b==="songs");
    if(!songsUI.artist){
      const groups = new Map();
      others.forEach(e=>{
        const names = (e.a&&e.a.length)? e.a : ["No artist listed"];
        names.forEach(n=>{ if(!groups.has(n)) groups.set(n,[]); groups.get(n).push(e); });
      });
      const names = [...groups.keys()].sort((a,b)=> a.localeCompare(b));
      wrap.appendChild(el("div","sechead",`Artists — ${names.length}`));
      names.forEach(name=>{
        const count = groups.get(name).length;
        const row = el("button","songrow");
        row.innerHTML = `<div class="badge" style="background:rgba(34,197,94,.15);color:var(--grn2)">♪</div>
          <div style="flex:1;min-width:0">
            <div class="ti">${name}</div>
            <div class="meta">${count} song${count===1?"":"s"}</div>
          </div><div style="color:#5f6862">›</div>`;
        row.onclick = ()=>{ songsUI.artist=name; renderSongs(); };
        wrap.appendChild(row);
      });
      return;
    }
    // Songs of one artist
    const back = el("button","chip");
    back.textContent = "← All artists";
    back.onclick = ()=>{ songsUI.artist=null; renderSongs(); };
    wrap.appendChild(back);
    wrap.appendChild(el("div","sechead",songsUI.artist));
    const list = others
      .filter(e=> (e.a&&e.a.length)? e.a.includes(songsUI.artist) : songsUI.artist==="No artist listed")
      .sort((a,b)=> (a.t||"").localeCompare(b.t||""));
    appendSongRows(wrap, list);
    if(!list.length) wrap.appendChild(el("p","note","No songs."));
    return;
  }

  // Book browse
  const meta = BOOKS_META.find(b=> b.id===songsUI.book) || BOOKS_META[0];
  const list = songBookList(songsUI.book);
  wrap.appendChild(el("div","sechead",`${meta.label} — ${list.length} songs`));
  appendSongRows(wrap, list);
  if(!list.length) wrap.appendChild(el("p","note","No songs in this book."));
}

/* ── Rows-format chord renderer (flutter_chord model) ───────────────────────
   A chord sits above the EXACT character at its offset. Each chord's grapheme
   cluster is wrapped in an inline anchor; the label rides absolutely above it
   (existing .ach/.c CSS), so the lyric text flows and wraps exactly like
   plain text and chords can never drift or pile up at line ends. Grapheme
   segmentation keeps Devanagari matras/conjuncts from ever being split. */
function clusterStart(text, off){
  try{
    if(typeof Intl!=="undefined" && Intl.Segmenter){
      const seg = new Intl.Segmenter("ne",{granularity:"grapheme"});
      let start = 0;
      for(const s of seg.segment(text)){
        const end = start + s.segment.length;
        if(end > off) return start;
        start = end;
      }
      return start;
    }
  }catch(e){}
  return off;
}

function nextClusterEnd(text, off){
  try{
    if(typeof Intl!=="undefined" && Intl.Segmenter){
      const seg = new Intl.Segmenter("ne",{granularity:"grapheme"});
      let start = 0;
      for(const s of seg.segment(text)){
        const end = start + s.segment.length;
        if(end > off) return end;
        start = end;
      }
      return start;
    }
  }catch(e){}
  return off + 1 > text.length ? text.length : off + 1;
}

function buildPositionedChordLine(container, text, chords, opts){
  text = text || "";
  chords = (chords||[]).filter(c=> c && (Array.isArray(c)? c[1] : c));
  const hasChords = opts.showChords && chords.length>0;
  if(!text.trim() && !hasChords){ container.appendChild(el("div","cline brk")); return; }
  const lineEl = el("div","cline"+(hasChords?"":" plain"));
  if(!hasChords){ lineEl.textContent = text; container.appendChild(lineEl); return; }
  // Chords sharing one offset render together in one label row, in order.
  const groups = [];
  chords.forEach(pc=>{
    const name = Array.isArray(pc)? pc[1] : pc;
    const off = Math.min(Array.isArray(pc)? pc[0] : 0, text.length);
    const last = groups[groups.length-1];
    if(last && last.off===off) last.names.push(name);
    else groups.push({off, names:[name]});
  });
  let pos = 0;
  groups.forEach((g, gi)=>{
    const off = g.off >= text.length ? text.length : clusterStart(text, g.off);
    if(off > pos){
      lineEl.appendChild(document.createTextNode(text.slice(pos, off)));
      pos = off;
    }
    const c = el("span","c");
    g.names.forEach(n=>{
      const s = el("span","chd");
      s.textContent = transposeChord(n, opts.transpose);
      c.appendChild(s);
    });
    if(off >= text.length){
      // Trailing chord run — the .tails min-width keeps labels on the line.
      const a = el("span","ach tails"+(gi===0?" lead":""));
      a.appendChild(c);
      lineEl.appendChild(a);
      pos = text.length;
    } else {
      // Anchor exactly the grapheme cluster the chord points at.
      const clusterEnd = nextClusterEnd(text, off);
      const a = el("span","ach"+(gi===0?" lead":""));
      a.appendChild(c);
      a.appendChild(document.createTextNode(text.slice(off, clusterEnd)));
      lineEl.appendChild(a);
      pos = clusterEnd;
    }
  });
  if(pos < text.length) lineEl.appendChild(document.createTextNode(text.slice(pos)));
  container.appendChild(lineEl);
}
"""

html = replace_span(
    html,
    "function renderSongs(){",
    "function splitChordNodes(",
    RENDER_SONGS,
    include_start=True,
    include_end=True,
)

# ── 3. renderLyricsScreen + updateLyrics → rows-based ────────────────────────
RENDER_LYRICS = r"""function renderLyricsScreen(){
  stopScroll();
  const e = lyricState.song;
  const rows = songRowsFor(e) || {};
  view.innerHTML = "";
  scrollWrap().scrollTop = 0;

  const head = el("div","lyrhead");
  head.innerHTML = `
    <div class="lh-top">
      <button class="iconb" id="lyrback">${ICONS.back}</button>
      <div class="songtitle">${songTitle(e)}</div>
      <button class="iconb" id="lyrmenu">${ICONS.dots}</button>
    </div>
    <div class="lh-mid">
      <div class="keybox"><b>${transposeChord(songScale(e), lyricState.transpose)||"—"}</b><span>Scale</span></div>
      ${(rows.ne && rows.ro) ? `<div class="langt">
        <button data-l="ne" class="${lyricState.lang!=="en"?"on":""}">नेपाली</button>
        <button data-l="en" class="${lyricState.lang==="en"?"on":""}">English</button>
      </div>` : `<div class="langt"><button class="on">${rows.ne?"नेपाली":"English"}</button></div>`}
      <div class="keybox"><b>${e.bt||""}</b><span>Beat</span></div>
    </div>`;
  view.appendChild(head);

  const tb = el("div","toolbar");
  const mkTb = (html)=>{ const b=el("div","tb"); b.innerHTML=html; return b; };
  const tDown = mkTb(`<span>Key</span><button>−</button>`); tDown.querySelector("button").onclick = ()=>{ lyricState.transpose = Math.max(-11, lyricState.transpose-1); updateLyrics(); };
  const tVal = mkTb(`<span class="val" id="tval">${lyricState.transpose>0?"+"+lyricState.transpose:lyricState.transpose}</span>`);
  const tUp = mkTb(`<button>+</button>`); tUp.querySelector("button").onclick = ()=>{ lyricState.transpose = Math.min(11, lyricState.transpose+1); updateLyrics(); };
  const fDown = mkTb(`<button style="font-size:11px">A−</button>`); fDown.querySelector("button").onclick = ()=>{ lyricState.fontSize = Math.max(14, lyricState.fontSize-2); updateLyrics(); };
  const fUp = mkTb(`<button style="font-size:15px">A+</button>`); fUp.querySelector("button").onclick = ()=>{ lyricState.fontSize = Math.min(30, lyricState.fontSize+2); updateLyrics(); };
  const chTb = mkTb(`Chords`); chTb.classList.toggle("on", lyricState.showChords);
  chTb.onclick = ()=>{ lyricState.showChords = !lyricState.showChords; chTb.classList.toggle("on", lyricState.showChords); updateLyrics(); };
  const scTb = mkTb(`${ICONS.play} Scroll`); scTb.classList.toggle("on", lyricState.scrollOn);
  scTb.onclick = ()=>{
    lyricState.scrollOn = !lyricState.scrollOn;
    scTb.classList.toggle("on", lyricState.scrollOn);
    if(lyricState.scrollOn){
      lyricState.timer = setInterval(()=> scrollWrap().scrollBy({top: lyricState.scrollSpeed*4, behavior:"auto"}), 50);
    } else stopScroll();
  };
  const scSlower = mkTb(`<button>−</button>`), scFaster = mkTb(`<button>+</button>`);
  scSlower.querySelector("button").onclick = ()=>{ lyricState.scrollSpeed = Math.max(1, lyricState.scrollSpeed-1); };
  scFaster.querySelector("button").onclick = ()=>{ lyricState.scrollSpeed = Math.min(10, lyricState.scrollSpeed+1); };
  tb.append(tDown, tVal, tUp, fDown, fUp, chTb, scTb, scSlower, scFaster);
  view.appendChild(tb);

  const body = el("div","lyrbody");
  body.style.setProperty("--lfs", lyricState.fontSize+"px");
  view.appendChild(body);

  function updateLyrics(){
    const isEn = lyricState.lang==="en";
    document.getElementById("tval").textContent = lyricState.transpose>0 ? "+"+lyricState.transpose : String(lyricState.transpose);
    head.querySelector(".keybox b").textContent = transposeChord(songScale(e), lyricState.transpose)||"—";
    body.style.setProperty("--lfs", lyricState.fontSize+"px");
    body.classList.toggle("en", isEn);
    body.innerHTML = "";
    const rs = (isEn ? (rows.ro||rows.ne) : (rows.ne||rows.ro)) || [];
    rs.forEach(r=> buildPositionedChordLine(body, r[0], r[1]||[], {transpose:lyricState.transpose, showChords:lyricState.showChords}));
  }
  updateLyrics();
  document.getElementById("lyrback").onclick = ()=>{ stopScroll(); renderSongs(); };
  head.querySelectorAll(".langt button[data-l]").forEach(b=>{
    b.onclick = ()=>{ lyricState.lang = b.dataset.l; renderLyricsScreen(); };
  });
}
"""

html = replace_span(
    html,
    "function renderLyricsScreen(){",
    "/* ══════════ TUNER (GuitarTuna style) ══════════ */",
    RENDER_LYRICS,
    include_start=True,
    include_end=True,
)

open(PATH, "w", encoding="utf-8").write(html)
print(f"Patched: {orig_len:,} -> {len(html):,} chars")

# sanity: no stale references to the old SONGS array fields
stale = re.findall(r"SONGS\b", html)
print("Remaining 'SONGS' references:", len(stale))
for m in re.finditer(r".{60}SONGS.{40}", html):
    print("   ", m.group(0).replace("\n", " ")[:120])
