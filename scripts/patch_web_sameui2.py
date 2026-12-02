#!/usr/bin/env python3
"""
Same-to-same UI patch (part 2): view rewrites for the reference design.

- Home (renderDaily): Reading Progress + Verse of the Day (EN + NE reference
  card) + Quick Access (Prayer/Bookmarks/Notes/Side by Side) + Prayer
  Reminders + Weekly Reading Plan — same-to-same with the reference app.
- Songs: reference card header (green tile + "Songs" + 3-dots chooser with
  Artist-wise / Other Songs / Categories / Reload), only 3 category pills,
  "N songs" count line. List + lyrics rendering untouched.
- Bible: reference pill row (Book ⌄ · ☰ · BSB ⌄ with translation dropdown +
  Parallel toggle), "Select a book to begin" breadcrumb, Holy Bible hero +
  Verse-of-the-Day card above the book grid.
- Community tab split into reference Friends / Chats / Group Call tabs.
"""
import re, subprocess, sys

PATH = "/home/z/my-project/download/scriptura-web/index.html"
html = open(PATH, encoding="utf-8").read()


def sub(old, new, label):
    global html
    n = html.count(old)
    if n == 0 and new in html:
        print("skip (already applied):", label)
        return
    assert n == 1, f"PATCH FAILED [{label}]: anchor found {n}x (expected 1)"
    html = html.replace(old, new)
    print("ok:", label)


# ── 1. renderDaily → reference home ───────────────────────────────────────────
OLD_DAILY = """function renderDaily(){
  curTab="daily"; syncTabbar();
  document.getElementById("subnav").innerHTML="";
  view.innerHTML="";
  scrollWrap().scrollTop=0;
  const days=Math.floor(Date.now()/864e5);
  const ref=DAILY_REFS[days % DAILY_REFS.length];
  const bk=getBookById(ref.book);
  const last=loadLastRead();
  const lastBk=last?getBookById(last.book):null;
  const bms=getBookmarks();
  const hero=el("div", "dv-hero");
  hero.innerHTML=`<h2>${L("Namaste 🙏","नमस्ते 🙏")}</h2>
    <p>${new Date().toLocaleDateString(S.appLang==="ne"?"ne-NP":"en-US",{weekday:"long", year:"numeric", month:"long", day:"numeric"})}</p>`;
  view.appendChild(hero);
  const card=el("div", "card dv-card");
  card.innerHTML=`<span class="badge">${L("Verse of the day","आजको वचन")}</span>
    <blockquote id="dvtext">…</blockquote>
    <div class="ref" id="dvref"></div>
    <div class="acts">
      <button class="minib" id="dvopen">${L("Open chapter","अध्याय खोल्नुहोस्")}</button>
      <button class="minib" id="dvcopy">${L("Copy","कॉपी")}</button>
      <button class="minib" id="dvagain">${L("Another","अर्को")}</button>
    </div>`;
  view.appendChild(card);
  card.querySelector("#dvopen").onclick=()=>{ B.page="read"; B.book=bk; B.chapter=ref.ch; goTab("bible", true); };
  card.querySelector("#dvcopy").onclick=()=>{ const t=card.__txt||""; navigator.clipboard?.writeText(`${t} — ${bk?.name} ${ref.ch}:${ref.v}`); toast(L("Verse copied","वचन कॉपी भयो")); };
  let vi=(days*7+3)%DAILY_REFS.length;
  const loadRef=(r)=>{
    getSingleVerse(r.book, r.ch, r.v, S.trans).then(v=>{
      const b2=getBookById(r.book);
      card.__txt=v?v.text:"";
      card.querySelector("#dvtext").textContent=card.__txt||L("Could not load — check connection","लोड गर्न सकिएन — इन्टरनेट जाँच गर्नुहोस्");
      card.querySelector("#dvref").textContent=v?`${b2.name} ${r.ch}:${r.v} · ${S.trans}`:"";
    });
  };
  loadRef(ref);
  card.querySelector("#dvagain").onclick=()=>{ vi=(vi+1)%DAILY_REFS.length; loadRef(DAILY_REFS[vi]); };
  /* stats + continue + quick actions */
  const stats=el("div", "statrow");
  stats.innerHTML=`<div class="stat"><b>${bms.length}</b><span>${L("Bookmarks","बुकमार्क")}</span></div>
    <div class="stat"><b>${SONG_DB.count||"…"}</b><span>${L("Songs","गीतहरू")}</span></div>
    <div class="stat"><b>${TRANSLATIONS.length}</b><span>${L("Bibles","बाइबलहरू")}</span></div>`;
  view.appendChild(stats);
  if(lastBk && last.chapter){
    const cont=el("button", "quick");
    cont.style.width="100%";
    cont.innerHTML=`<span class="qi">📖</span><span style="flex:1;text-align:left">${L("Continue reading","पढ्न जारी राख्नुहोस्")}<br><small style="color:var(--mut)">${S.appLang==="ne"?lastBk.nepali:lastBk.name} ${last.chapter} · ${last.trans}</small></span><span style="color:var(--grn2)">›</span>`;
    cont.onclick=()=>{ B.page="read"; B.book=lastBk; B.chapter=last.chapter; if(last.trans) S.trans=last.trans, applySettings(); goTab("bible", true); };
    view.appendChild(cont);
  }
  const grid=el("div", "quickgrid");
  const quick=[
    {label:L("Songs","गीतहरू"), sub:`${SONG_DB.count? SONG_DB.count+" songs" : "1,987 songs"}`, icon:"🎵", tab:"songs"},
    {label:L("Tuner","ट्यूनर"), sub:L("11 instruments","११ वाद्ययन्त्र"), icon:"🎛️", tab:"guitar"},
    {label:L("Chords","कॉर्डहरू"), sub:L("Library + progressions","लाइब्रेरी"), icon:"🎼", tab:"guitar"},
    {label:L("Metronome","मेट्रोनोम"), sub:"30–240 BPM", icon:"⏱️", tab:"guitar"},
  ];
  quick.forEach(q=>{
    const b=el("button", "quick");
    b.innerHTML=`<span class="qi">${q.icon}</span><span style="flex:1;text-align:left">${q.label}<br><small style="color:var(--mut)">${q.sub}</small></span>`;
    b.onclick=()=>{ if(q.tab==="guitar"){ GT.tab=q.label==="Metronome"?"metro":q.label==="Chords"?"chords":"tune"; } goTab(q.tab); };
    grid.appendChild(b);
  });
  view.appendChild(grid);
  view.appendChild(el("p","note",L("Your 5 bhajans, 11-instrument tuner, chord library and metronome live here — plus 16 Bible translations online.","")));
}"""

NEW_DAILY = """function renderDaily(){
  curTab="daily"; syncTabbar();
  document.getElementById("subnav").innerHTML="";
  view.innerHTML="";
  scrollWrap().scrollTop=0;
  const isNe=S.appLang==="ne";
  view.appendChild(secRow("sun", L("Home","गृह")));

  /* Reading Progress — same-to-same with the reference home */
  const totalCh=totalChapters();
  const readCount=getReadSet().size;
  const pct=totalCh?Math.round(readCount/totalCh*100):0;
  const nu=nextUnread();
  const rp=el("section"); rp.style.margin="8px 0 28px";
  rp.innerHTML=`<div class="dvh2">${ICONS.trending}<h2>${L("Reading Progress","पठन प्रगति")}</h2><span class="pct">${pct}%</span></div>
    <div class="rpbar"><i style="width:${pct}%"></i></div>
    <p class="rpsub">${isNe?`${readCount} / ${totalCh} अध्याय पढिएको`:`${readCount} of ${totalCh} chapters read`}</p>`;
  if(nu){
    const nb=el("button","nextch");
    nb.innerHTML=`<span style="flex:1;min-width:0"><span class="nc-kicker">${L("Next Chapter","अर्को अध्याय")}</span><span class="nc-title">${isNe?nu.b.nepali:nu.b.name} ${isNe?`अध्याय ${npDigits(nu.c)}`:`Chapter ${nu.c}`}</span></span>${ICONS.chevR}`;
    nb.onclick=()=>{ B.page="read"; B.book=nu.b; B.chapter=nu.c; goTab("bible", true); };
    rp.appendChild(nb);
  }
  if(readCount===0){
    rp.appendChild(el("p","rphint",L("Start reading the Bible — your progress will appear here.","बाइबल पढ्न सुरु गर्नुहोस् — प्रगति यहाँ देखिनेछ।")));
  }
  view.appendChild(rp);

  /* Verse of the Day — reference card (English + divider + Nepali) */
  const votd=el("section"); votd.style.margin="0 0 28px";
  votd.innerHTML=`<div class="dvh2">${ICONS.bookopen}<h2>${L("Verse of the Day","आजको वचन")}</h2></div>`;
  votd.appendChild(buildVotdCard({clickOpen:true}));
  view.appendChild(votd);

  /* Quick Access */
  const qa=el("section"); qa.style.margin="0 0 28px";
  qa.innerHTML=`<div class="dvh2">${ICONS.clocki}<h2>${L("Quick Access","छिटो पहुँच")}</h2></div>`;
  const grid=el("div","qa-grid");
  const bms=getBookmarks();
  const tiles=[
    {ic:"handi", col:"#3b82f6", bg:"rgba(59,130,246,.1)", label:L("Prayer","प्रार्थना"), go:()=>goTab("prayer", true)},
    {ic:"bookmarki", col:"#ef4444", bg:"rgba(239,68,68,.1)", label:L("Bookmarks","बुकमार्क"), badge:bms.length, go:()=>goTab("fav", true)},
    {ic:"sticky", col:"#eab308", bg:"rgba(234,179,8,.14)", label:L("Notes","नोटहरू"), go:()=>toast(L("Tap a Bible verse to add notes","बाइबलको वचन थिचेर नोट थप्नुहोस्"))},
    {ic:"columns", col:"#22c55e", bg:"var(--grnsoft)", label:L("Side by Side","साइड बाइ साइड"), go:()=>{ S.paraOn=true; applySettings(); B.page=B.book?"read":"books"; goTab("bible", true); }},
  ];
  tiles.forEach(t=>{
    const b=el("button","qa");
    b.innerHTML=`<span class="qi" style="background:${t.bg};color:${t.col}">${ICONS[t.ic]}</span><span style="flex:1;min-width:0"><b>${t.label}</b>${t.badge?`<small>${t.badge} ${L("items","वटा")}</small>`:""}</span>`;
    b.onclick=t.go;
    grid.appendChild(b);
  });
  qa.appendChild(grid);
  view.appendChild(qa);

  /* Prayer Reminders */
  view.appendChild(buildReminders());

  /* Weekly Reading Plan */
  const wp=el("section"); wp.style.margin="28px 0 8px";
  wp.innerHTML=`<div class="dvh2">${ICONS.handi}<h2>${L("Weekly Reading Plan","साप्ताहिक पठन योजना")}</h2></div>`;
  const days=["Sun","Mon","Tue","Wed","Thu","Fri","Sat"];
  const today=new Date().getDay();
  days.forEach((d,i)=>{
    const ref=DAILY_REFS[i%DAILY_REFS.length];
    const bk=getBookById(ref.book);
    const row=el("div","weekrow"+(i===today?" today":""));
    row.innerHTML=`<b>${d}</b><p>…</p><span>${bk.name} ${ref.ch}:${ref.v}</span>`;
    getSingleVerse(ref.book, ref.ch, ref.v, S.trans).then(v=>{
      if(v && v.text) row.querySelector("p").textContent=`"${v.text.slice(0,60)}…"`;
    }).catch(()=>{});
    wp.appendChild(row);
  });
  view.appendChild(wp);
}

/* ── Verse of the Day card (home + bible books page) ── */
function buildVotdCard(opts){
  const o=opts||{};
  const days=Math.floor(Date.now()/864e5);
  const ref=DAILY_REFS[days % DAILY_REFS.length];
  const bk=getBookById(ref.book);
  const card=el("div","votdcard");
  card.innerHTML=`${o.label?`<p class="votd-lab">${L("Verse of the Day","आजको वचन")}</p>`:""}
    <blockquote id="dvtext">…</blockquote>
    <p class="vref" id="dvref"></p>
    <div class="vdiv"><span>${L("नेपाली","Nepali")}</span></div>
    <blockquote class="vne" id="dvne">…</blockquote>
    <p class="vref" id="dvnef" style="margin:0"></p>
    ${o.button?`<button class="minib" id="dvopen" style="background:var(--primary);color:#fff">${L("Read Chapter","अध्याय पढ्नुहोस्")}</button>`:""}`;
  const loadRef=(r)=>{
    Promise.all([
      getSingleVerse(r.book, r.ch, r.v, S.trans),
      getSingleVerse(r.book, r.ch, r.v, "NNRV").catch(()=>null),
    ]).then(([en,ne])=>{
      const b2=getBookById(r.book);
      card.querySelector("#dvtext").textContent=en?`"${en.text}"`:L("Could not load — check connection","लोड गर्न सकिएन — इन्टरनेट जाँच गर्नुहोस्");
      card.querySelector("#dvref").textContent=en?`— ${b2.name} ${r.ch}:${r.v}`:"";
      card.querySelector("#dvne").textContent=ne?`"${ne.text}"`:"";
      card.querySelector("#dvnef").textContent=ne?`— ${b2.nepali} ${npDigits(r.ch)}:${npDigits(r.v)}`:"";
    });
  };
  loadRef(ref);
  const open=()=>{ B.page="read"; B.book=bk; B.chapter=ref.ch; goTab("bible", true); };
  if(o.clickOpen){ card.style.cursor="pointer"; card.onclick=open; }
  const ob=card.querySelector("#dvopen"); if(ob) ob.onclick=(e)=>{ e.stopPropagation(); open(); };
  return card;
}

/* ── Prayer reminders (home section + Prayer view) ── */
function buildReminders(){
  const sec=el("section"); sec.style.margin="0 0 8px";
  const notifGranted = typeof Notification!=="undefined" && Notification.permission==="granted";
  const head=el("div","dvh2");
  head.innerHTML=`${ICONS.bell}<h2>${L("Prayer Reminders","प्रार्थना सम्झनी")}</h2>`;
  sec.appendChild(head);
  if(!notifGranted){
    const nb=el("button","minib",L("Enable Notifications","नोटिफिकेसन खोल्नुहोस्"));
    nb.style.marginLeft="auto";
    nb.onclick=async()=>{ if(typeof Notification!=="undefined"){ try{ await Notification.requestPermission(); }catch{} } };
    head.appendChild(nb);
  }
  const add=el("div","prayadd");
  add.innerHTML=`<input class="pt" type="time" value="07:00" id="prT"><input class="pl" placeholder="${L("Label (e.g. Morning Prayer)","लेबल (जस्तै बिहान प्रार्थना)")}" id="prL"><button id="prAdd">+</button>`;
  sec.appendChild(add);
  const chips=el("div"); chips.style.cssText="display:flex;gap:6px;flex-wrap:wrap;margin-bottom:14px";
  PRAYER_TIMES.forEach(t=>{
    const c=el("button","timechip",t);
    c.onclick=()=>{ add.querySelector("#prT").value=t; [...chips.children].forEach(x=>x.classList.toggle("on", x===c)); };
    chips.appendChild(c);
  });
  sec.appendChild(chips);
  const list=el("div");
  const renderList=()=>{
    list.innerHTML="";
    const rs=getReminders();
    if(!rs.length){
      list.innerHTML=`<div class="fempty" style="padding:26px 0">${ICONS.bellbig}<p>${L("No reminders set yet","कुनै सम्झनी छैन")}</p></div>`;
      return;
    }
    rs.forEach(r=>{
      const row=el("div","prayrow");
      row.innerHTML=`<time>${r.time}</time><span>${r.label}</span>`;
      const tb=el("button","minib"+(r.enabled?" on":""), r.enabled?L("On","खुल्ला"):L("Off","बन्द"));
      tb.onclick=()=>{ setReminders(getReminders().map(x=>x.id===r.id?{...x,enabled:!x.enabled}:x)); renderList(); };
      const db=el("button","minib",ICONS.trash);
      db.onclick=()=>{ setReminders(getReminders().filter(x=>x.id!==r.id)); renderList(); };
      row.append(tb,db);
      list.appendChild(row);
    });
  };
  add.querySelector("#prAdd").onclick=()=>{
    const t=add.querySelector("#prT").value, l=add.querySelector("#prL").value.trim()||L("Prayer Time","प्रार्थना समय");
    const rs=[...getReminders(), {id:Date.now(), time:t||"07:00", label:l, enabled:true}].sort((a,b)=>a.time.localeCompare(b.time));
    setReminders(rs); add.querySelector("#prL").value=""; renderList();
  };
  renderList();
  sec.appendChild(list);
  return sec;
}

function renderPrayer(){
  curTab="prayer"; syncTabbar();
  document.getElementById("subnav").innerHTML="";
  view.innerHTML="";
  scrollWrap().scrollTop=0;
  const head=el("div","pghead");
  head.innerHTML=`<button id="pgback">${ICONS.back}</button><b>${L("Prayer Requests","प्रार्थना सूची")}</b><span class="sp"></span>`;
  head.querySelector("#pgback").onclick=()=>goTab("daily", true);
  view.appendChild(head);
  view.appendChild(buildReminders());
}

function renderFav(){
  curTab="fav"; syncTabbar();
  document.getElementById("subnav").innerHTML="";
  view.innerHTML="";
  scrollWrap().scrollTop=0;
  const head=el("div","pghead");
  head.innerHTML=`<button id="pgback">${ICONS.back}</button><b>${L("Saved Verses","सेभ भर्सहरू")}</b><span class="sp"></span>`;
  head.querySelector("#pgback").onclick=()=>goTab("daily", true);
  view.appendChild(head);
  const list=getBookmarks();
  if(!list.length){
    view.appendChild(el("div","fempty",`${ICONS.bookmarki}<p>${L("No saved verses yet — tap a verse in the Bible to save it.","कुनै सेभ भर्स छैन — बाइबलमा वचन थिचेर सेभ गर्नुहोस्।")}</p>`));
    return;
  }
  list.forEach(b=>{
    const bk=getBookById(b.book||b.bookId);
    const row=el("div","prayrow");
    row.innerHTML=`<div style="flex:1;min-width:0"><b style="font-size:13px;color:var(--primary)">${(bk?bk.name:b.book||"")} ${b.chapter}:${b.verse}</b><p style="margin:4px 0 0;font-size:12.5px;color:var(--mut);display:-webkit-box;-webkit-line-clamp:2;-webkit-box-orient:vertical;overflow:hidden">${b.text||""}</p></div>`;
    const db=el("button","minib",ICONS.trash);
    db.onclick=(e)=>{ e.stopPropagation(); toggleBookmark(b); renderFav(); };
    row.appendChild(db);
    row.style.cursor="pointer";
    row.onclick=()=>{ if(bk){ B.page="read"; B.book=bk; B.chapter=b.chapter; goTab("bible", true); } };
    view.appendChild(row);
  });
}"""

sub(OLD_DAILY, NEW_DAILY, "reference home (renderDaily + VOTD/reminders/prayer/fav)")

# ── 2. renderSongs → reference card header + 3-dots + 3 pills ─────────────────
OLD_SONGS = """function renderSongs(){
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
}"""

NEW_SONGS = """function renderSongs(){
  stopScroll();
  view.innerHTML = "";
  scrollWrap().scrollTop = 0;
  view.appendChild(secRow("musici", L("Songs","गीतहरू")));

  /* Reference card header: green tile + title + 3-dots chooser */
  const head = el("div","songcardhead");
  head.innerHTML = `<div class="stile">${ICONS.musici}</div><h1>${L("Songs","गीतहरू")}</h1>
    <button class="iconb" id="songdots" aria-label="More">${ICONS.dots}</button>
    <div class="ddwrap"><div class="ddmenu" id="songdd" style="display:none">
      <button data-a="artists">${L("Artist-wise Songs","कलाकार अनुसार गीतहरू")}</button>
      <button data-a="other">${L("Other Songs","अन्य गीतहरू")}</button>
      <button data-a="books">${L("Categories","वर्गहरू")}</button>
      <button data-a="reload">${L("Reload library","लाइब्रेरी रिलोड")}</button>
    </div></div>`;
  view.appendChild(head);
  const dd = head.querySelector("#songdd");
  head.querySelector("#songdots").onclick = (e)=>{
    e.stopPropagation();
    dd.style.display = dd.style.display==="none" ? "block" : "none";
  };
  dd.onclick = (e)=>{
    e.stopPropagation();
    const a = e.target.closest("button")?.dataset.a; if(!a) return;
    dd.style.display = "none";
    if(a==="artists"){ songsUI.tab="artists"; songsUI.artist=null; renderSongs(); }
    else if(a==="other"){ songsUI.tab="other"; renderSongs(); }
    else if(a==="books"){ songsUI.tab="books"; renderSongs(); }
    else { SONG_DB.promise=null; SONG_DB.failed=false; SONG_DB.index=[]; SONG_DB.count=0; renderSongs(); }
  };
  document.addEventListener("click", (e)=>{ if(!head.contains(e.target)) dd.style.display="none"; });

  const inp = el("input");
  inp.type = "text"; inp.id = "songq"; inp.value = songsUI.q;
  inp.placeholder = L("Search songs...","गीत खोज्नुहोस्…");
  inp.style.cssText = "width:100%;background:var(--panel);border:1px solid var(--line);border-radius:12px;padding:11px 14px;color:var(--ink);font-size:14px;outline:none;margin-bottom:12px;font-family:inherit";
  view.appendChild(inp);

  /* Category pills — the 3 reference categories (Others lives in the menu) */
  if(songsUI.tab==="books" && !songsUI.artist){
    const pills = el("div","bookpills");
    BOOKS3.forEach(b=>{
      const p = el("button", songsUI.book===b.id?"on":"");
      p.textContent = b.label;
      p.onclick = ()=>{ songsUI.tab="books"; songsUI.book=b.id; songsUI.artist=null; renderSongs(); };
      pills.appendChild(p);
    });
    view.appendChild(pills);
  }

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
}"""

sub(OLD_SONGS, NEW_SONGS, "songs card header + 3-dots + 3 pills")

# ── 3. renderSongList: Other Songs branch + count line ────────────────────────
sub("""  // Book browse
  const meta = BOOKS_META.find(b=> b.id===songsUI.book) || BOOKS_META[0];
  const list = songBookList(songsUI.book);
  wrap.appendChild(el("div","sechead",`${meta.label} — ${list.length} songs`));
  appendSongRows(wrap, list);
  if(!list.length) wrap.appendChild(el("p","note","No songs in this book."));""",
"""  // Other Songs (from the 3-dots menu)
  if(songsUI.tab==="other"){
    const list = songBookList("songs");
    wrap.appendChild(el("p","cnt",`${list.length} ${L("songs","गीतहरू")}`));
    appendSongRows(wrap, list);
    if(!list.length) wrap.appendChild(el("p","note","No songs."));
    return;
  }

  // Book browse (3 reference categories)
  const meta = BOOKS_META.find(b=>b.id===songsUI.book) || BOOKS_META[0];
  const list = songBookList(songsUI.book);
  wrap.appendChild(el("p","cnt",`${list.length} ${L("songs","गीतहरू")}`));
  appendSongRows(wrap, list);
  if(!list.length) wrap.appendChild(el("p","note","No songs in this book."));""",
"song list Other branch + count")

sub("""    wrap.appendChild(el("div","sechead",songsUI.artist));
    const list = others
      .filter(e=> (e.a&&e.a.length)? e.a.includes(songsUI.artist) : songsUI.artist==="No artist listed")
      .sort((a,b)=> (a.t||"").localeCompare(b.t||""));
    appendSongRows(wrap, list);""",
"""    wrap.appendChild(el("div","sechead",songsUI.artist));
    const list = others
      .filter(e=> (e.a&&e.a.length)? e.a.includes(songsUI.artist) : songsUI.artist==="No artist listed")
      .sort((a,b)=> (a.t||"").localeCompare(b.t||""));
    wrap.appendChild(el("p","cnt",`${list.length} ${L("songs","गीतहरू")}`));
    appendSongRows(wrap, list);""",
"artist songs count")

# ── 4. renderBible: reference pill row + translation dropdown ─────────────────
sub("""  /* header row: location + parallel + search */
  const head=el("div", "bhead");
  const locTxt=B.book ? `${bookLabel(B.book)}${B.chapter?` ${B.chapter}`:""}`
                      : L("Holy Bible","पवित्र बाइबल");
  head.innerHTML=`<button class="iconb" id="bback">${B.page!=="books"?ICONS.back:""}</button>
    <div class="loc">${locTxt}</div>
    <button class="minib" id="paraT" ${B.book&&B.chapter?"":"style='opacity:.45'"}>${S.paraOn?L("Parallel ✓","समानांतर ✓"):L("Parallel","समानांतर")}</button>
    <button class="minib" id="bsearch">${L("Search","खोज्नुहोस्")}</button>`;
  view.appendChild(head);
  head.querySelector("#bback").onclick=()=>{ B.page = B.page==="read" ? (B.book?"chapters":"books") : "books"; B.book=B.page==="books"?null:B.book; renderBible(); };
  head.querySelector("#bsearch").onclick=openSearch;
  head.querySelector("#paraT").onclick=()=>{ if(!B.book||!B.chapter) return; S.paraOn=!S.paraOn; applySettings(); loadChapter(); };
  /* translation chips */
  const trow=el("div", "transrow");
  TRANSLATIONS.forEach(t=>{
    const c=el("button","tchip"+(S.trans===t.id?" on":""));
    c.innerHTML=`${t.name}<small>${t.language==="ne"?"Nepali":t.hasAudio?"audio":"text"}</small>`;
    c.onclick=()=>{ S.trans=t.id; applySettings(); if(B.page==="read") loadChapter(); else renderBible(); };
    trow.appendChild(c);
  });
  view.appendChild(trow);""",
"""  /* reference pill row: Book ⌄ · ☰ · BSB ⌄ (translation dropdown + parallel) */
  const head=el("div", "bhead2");
  const locTxt=B.book ? `${bookLabel(B.book)}${B.chapter?` · ${B.chapter}`:""}` : L("Book","पुस्तक");
  head.innerHTML=`<button class="bpill" id="bookpill">${ICONS.bookopen}<span class="loc">${locTxt}</span>${ICONS.chevD}</button>
    <span class="sp"></span>
    <button class="iconb" id="chlist" style="background:var(--panel)" aria-label="Chapters">${ICONS.listi}</button>
    <div class="ddwrap" style="flex:0 0 auto">
      <button class="bpill" id="transpill">${ICONS.transl}<span>${S.trans}</span>${ICONS.chevD}</button>
      <div class="ddmenu scroll" id="transdd" style="display:none">
        <button data-a="para" class="${S.paraOn?"on":""}">${S.paraOn?L("Parallel: ON ✓","समानांतर: खुल्ला ✓"):L("Parallel: OFF","समानांतर: बन्द")}</button>
        <div class="ddhd">${L("Translations","अनुवादहरू")}</div>
        ${TRANSLATIONS.map(t=>`<button data-t="${t.id}" class="${S.trans===t.id?"on":""}">${t.name} <small style="color:var(--dim);font-weight:500"> · ${t.language==="ne"?"Nepali":t.hasAudio?"audio":"text"}</small></button>`).join("")}
      </div>
    </div>`;
  view.appendChild(head);
  head.querySelector("#bookpill").onclick=()=>{ B.page="books"; B.book=null; renderBible(); };
  head.querySelector("#chlist").onclick=()=>{ if(B.book){ B.page="chapters"; renderBible(); } else { B.page="books"; renderBible(); } };
  const tdd=head.querySelector("#transdd");
  head.querySelector("#transpill").onclick=(e)=>{ e.stopPropagation(); tdd.style.display=tdd.style.display==="none"?"block":"none"; };
  tdd.onclick=(e)=>{
    e.stopPropagation();
    const b=e.target.closest("button"); if(!b) return;
    tdd.style.display="none";
    if(b.dataset.a==="para"){ S.paraOn=!S.paraOn; applySettings(); if(B.page==="read") loadChapter(); else renderBible(); }
    else if(b.dataset.t){ S.trans=b.dataset.t; applySettings(); if(B.page==="read") loadChapter(); else renderBible(); }
  };
  document.addEventListener("click", (e)=>{ if(!head.contains(e.target)) tdd.style.display="none"; });
  if(B.page==="books") view.appendChild(el("div","bread",L("Select a book to begin","पुस्तक छानेर सुरु गर्नुहोस्")));""",
"bible reference pill row")

# ── 5. renderBooks: Holy Bible hero + VOTD card ───────────────────────────────
sub("""function renderBooks(){
  const mk=(title, list)=>{""",
"""function renderBooks(){
  if(!B.book){
    const hero=el("div","bkhero");
    hero.innerHTML=`<h1>${L("Holy Bible","पवित्र बाइबल")}</h1><p>${L("Read the Bible in Nepali & English translations","नेपाली र अंग्रेजी अनुवादमा बाइबल पढ्नुहोस्")}</p>`;
    view.appendChild(hero);
    const vw=el("div"); vw.style.margin="12px 0 20px";
    vw.appendChild(buildVotdCard({label:true, button:true}));
    view.appendChild(vw);
  }
  const mk=(title, list)=>{""",
"bible hero + votd card")

# ── 6. Community → Friends / Chats / Group Call tabs ─────────────────────────
OLD_COMM_START = """function renderCommunity(){
  curTab="community"; syncTabbar();
  document.getElementById("subnav").innerHTML="";
  view.innerHTML="";
  scrollWrap().scrollTop=0;
  const note=el("div","note",L("Friends, chats and group calls need the account backend (Base44). This demo shows the same screens with local sample data so you can test the navigation.","साथी, च्याट र ग्रुप कल खाता ब्याकएन्ड चाहिन्छ — यो डेमोमा नमूना डाटा छ।"));
  view.appendChild(note);"""
i = html.find(OLD_COMM_START)
assert i >= 0, "community start anchor missing"
j = html.find('const COMM={tab:"friends", friend:null};', i)
assert j > i, "COMM anchor missing"
j_end = j + len('const COMM={tab:"friends", friend:null};')
old_comm = html[i:j_end]

NEW_COMM = """function friendPills(){
  const pills=el("div","fpillrow");
  [["friends",`${L("Friends","साथीहरू")} (${DEMO_FRIENDS.length})`],["requests",`${L("Requests","अनुरोधहरू")} (0)`],["add",L("Add Friend","साथी थप्नुहोस्")]].forEach(([id,label])=>{
    const b=el("button","",label);
    b.classList.toggle("on", COMM.tab===id);
    b.onclick=()=>{ COMM.tab=id; renderFriends(); };
    pills.appendChild(b);
  });
  return pills;
}
function renderFriends(){
  curTab="friends"; syncTabbar();
  document.getElementById("subnav").innerHTML="";
  view.innerHTML="";
  scrollWrap().scrollTop=0;
  view.appendChild(secRow("users", L("Friends","साथीहरू")));
  view.appendChild(friendPills());
  const hd=el("div");
  hd.style.cssText="font-family:'Crimson Pro',Georgia,serif;font-weight:700;font-size:20px;margin:0 0 10px";
  hd.textContent = COMM.tab==="requests" ? L("Requests (0)","अनुरोधहरू (0)") : COMM.tab==="add" ? L("Add Friend","साथी थप्नुहोस्") : `${L("Friends","साथीहरू")} (${DEMO_FRIENDS.length})`;
  view.appendChild(hd);
  if(COMM.tab==="friends"){
    DEMO_FRIENDS.forEach(f=>{
      const row=el("div","frrow");
      row.innerHTML=`<div class="avatar">${f.n.split(" ").map(x=>x[0]).join("")}</div>
        <div class="fi"><b>${f.n}</b><span>${f.s}</span></div>
        <button class="minib">${L("Message","सन्देश")}</button>`;
      row.querySelector(".minib").onclick=(e)=>{ e.stopPropagation(); COMM.friend=f.n; COMM.open=true; goTab("chats", true); };
      view.appendChild(row);
    });
  } else if(COMM.tab==="requests"){
    const emp=el("div","fempty");
    emp.innerHTML=`${ICONS.userplus}<p>${L("No requests yet","कुनै अनुरोध छैन")}</p>`;
    const ab=el("button","minib",L("Add Friends","साथीहरू थप्नुहोस्"));
    ab.onclick=()=>{ COMM.tab="add"; renderFriends(); };
    emp.appendChild(ab);
    view.appendChild(emp);
  } else {
    const box=el("div","noteglass");
    box.innerHTML=`<p style="margin:0 0 10px">${L("Friend requests need the account backend — this demo accepts a name locally.","साथी अनुरोध खाता ब्याकएन्डमा जान्छ — डेमोमा स्थानीय रूपमा थपिन्छ।")}</p>`;
    const row=el("div","prayadd");
    row.innerHTML=`<input class="pl" placeholder="${L("Friend's name / code","साथीको नाम / कोड")}" id="afN"><button id="afB">+</button>`;
    row.querySelector("#afB").onclick=()=>toast(L("Friend requests need the account backend","साथी अनुरोध खाता ब्याकएन्ड चाहिन्छ"));
    box.appendChild(row);
    view.appendChild(box);
  }
}
function renderChats(){
  curTab="chats"; syncTabbar();
  document.getElementById("subnav").innerHTML="";
  view.innerHTML="";
  scrollWrap().scrollTop=0;
  view.appendChild(secRow("msgcir", L("Chats","च्याटहरू")));
  if(COMM.open){
    const f=DEMO_FRIENDS.find(x=>x.n===COMM.friend)||DEMO_FRIENDS[0];
    COMM.friend=f.n;
    const back=el("button","chip"); back.textContent="← "+L("All chats","सबै च्याट");
    back.onclick=()=>{ COMM.open=false; renderChats(); };
    view.appendChild(back);
    const hd=el("div","frrow");
    hd.innerHTML=`<div class="avatar">${f.n.split(" ").map(x=>x[0]).join("")}</div><div class="fi"><b>${f.n}</b><span>${f.s}</span></div>`;
    view.appendChild(hd);
    const wrap=el("div","chatwrap");
    f.m.forEach(([who,text],i)=>{
      const b=el("div","bub "+who);
      const t=new Date(Date.now()-(f.m.length-i)*36e5).toLocaleTimeString([], {hour:"2-digit",minute:"2-digit"});
      b.innerHTML=`${text}<time>${t}</time>`;
      wrap.appendChild(b);
    });
    view.appendChild(wrap);
    const row=el("div","setrow");
    row.style.cssText="background:var(--panel);border:1px solid var(--line);border-radius:14px;margin-top:10px";
    row.innerHTML=`<input placeholder="${L("Message (disabled in demo)…","सन्देश (डेमोमा बन्द)…")}" style="flex:1;background:none;border:none;outline:none;color:var(--ink);font-size:14px;font-family:inherit">
      <button class="minib" style="background:var(--grn);color:#fff">➤</button>`;
    row.querySelector("button").onclick=()=>toast(L("Messaging needs the account backend","सन्देश पठाउन खाता ब्याकएन्ड चाहिन्छ"));
    view.appendChild(row);
  } else {
    DEMO_FRIENDS.forEach(f=>{
      const row=el("div","frrow");
      row.style.cursor="pointer";
      row.innerHTML=`<div class="avatar">${f.n.split(" ").map(x=>x[0]).join("")}</div>
        <div class="fi"><b>${f.n}</b><span>${(f.m[f.m.length-1]||["",""])[1]}</span></div>
        <span style="color:var(--dim)">›</span>`;
      row.onclick=()=>{ COMM.friend=f.n; COMM.open=true; renderChats(); };
      view.appendChild(row);
    });
  }
}
function renderVideo(){
  curTab="video"; syncTabbar();
  document.getElementById("subnav").innerHTML="";
  view.innerHTML="";
  scrollWrap().scrollTop=0;
  view.appendChild(secRow("videoi", L("Group Call","ग्रुप कल")));
  const card=el("div","card callcard");
  card.innerHTML=`<div class="ca">📹</div><b style="font-size:17px">${L("Group Call","ग्रुप कल")}</b>
    <p style="color:var(--mut);font-size:13px;margin:8px 0 14px">${L("Start or join a call with your worship group.","पूजा समूहसँग कल सुरु वा जोडिनुहोस्।")}</p>
    <div style="display:flex;gap:10px;justify-content:center">
      <button class="minib" id="startcall" style="background:var(--grn);color:#fff">${L("Start call","कल सुरु")}</button>
      <button class="minib" id="joincall">${L("Join with code","कोडले जोडिनुहोस्")}</button>
    </div>`;
  card.querySelector("#startcall").onclick=()=>toast(L("Calls need the account backend","कलका लागि खाता ब्याकएन्ड चाहिन्छ"));
  card.querySelector("#joincall").onclick=()=>toast(L("Calls need the account backend","कलका लागि खाता ब्याकएन्ड चाहिन्छ"));
  view.appendChild(card);
}
const COMM={tab:"friends", friend:null, open:false};"""

html = html.replace(old_comm, NEW_COMM, 1)
print("ok: community split into Friends/Chats/GroupCall")

# ── 7. Guitar sub-header: Music Tools title ───────────────────────────────────
sub("""  const sub=document.getElementById("subnav");
  sub.className="stagedark";
  sub.style.padding="8px 16px 0";
  sub.innerHTML="";
  const pills=el("div", "subpill");""",
"""  const sub=document.getElementById("subnav");
  sub.className="stagedark";
  sub.style.padding="8px 16px 0";
  sub.innerHTML="";
  sub.appendChild(el("div","gtitle",L("Music Tools","संगीत उपकरण")));
  const pills=el("div", "subpill");""",
"guitar Music Tools title")

open(PATH, "w", encoding="utf-8").write(html)
print(f"Part 2 patched: {len(html):,} chars")

s = re.findall(r"<script>(.*?)</script>", html, re.S)[0]
open("/tmp/chk_web2.js", "w", encoding="utf-8").write(s)
r = subprocess.run(["node", "--check", "/tmp/chk_web2.js"], capture_output=True, text=True)
print("JS syntax:", "OK" if r.returncode == 0 else r.stderr[:600])
if r.returncode:
    sys.exit(1)
