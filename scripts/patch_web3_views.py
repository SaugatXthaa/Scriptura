#!/usr/bin/env python3
"""Website version, part 3: Daily/Bible/Community/Settings/Guitar views,
bookmarks, search, and the new 6-tab navigation."""
PATH = "/home/z/my-project/download/scriptura-web/index.html"
src = open(PATH).read()

# ── tabbar markup: 6 tabs ─────────────────────────────────────────────────────
OLD_TABS = '''  <nav class="tabbar" id="tabbar">
    <button data-tab="songs" class="on">
      <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.7" stroke-linecap="round" stroke-linejoin="round"><path d="M9 18V5l12-2v13"/><circle cx="6" cy="18" r="3"/><circle cx="18" cy="16" r="3"/></svg>
      <span>Songs</span>
    </button>
    <button data-tab="tune">
      <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.7" stroke-linecap="round" stroke-linejoin="round"><circle cx="12" cy="9" r="6"/><circle cx="12" cy="9" r="1.6" fill="currentColor" stroke="none"/><path d="M12 15v3M10 21h4M12 18v3"/></svg>
      <span>Tune</span>
    </button>
    <button data-tab="chords">
      <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.7" stroke-linecap="round" stroke-linejoin="round"><rect x="3" y="4" width="18" height="16" rx="3"/><path d="M7 4v16M11 4v16M15 4v16M19 4v16M3 10h18M3 15h18"/></svg>
      <span>Chords</span>
    </button>
    <button data-tab="metro">
      <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.7" stroke-linecap="round" stroke-linejoin="round"><path d="M9.5 3h5l4.5 18h-14z"/><path d="M12 12 16.5 6"/><circle cx="12" cy="12" r="1.4" fill="currentColor" stroke="none"/></svg>
      <span>Metronome</span>
    </button>
  </nav>'''
assert OLD_TABS in src
NEW_TABS = '''  <div class="appbar" id="appbar">
    <div class="logo">S</div>
    <b>Scriptura<em>Tuna</em></b>
    <span class="grow"></span>
    <button id="themebtn" title="Theme"></button>
  </div>
  <div id="subnav"></div>
  <nav class="tabbar" id="tabbar">
    <button data-tab="daily" class="on">
      <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.7" stroke-linecap="round" stroke-linejoin="round"><circle cx="12" cy="12" r="4"/><path d="M12 2v2M12 20v2M4.9 4.9l1.4 1.4M17.7 17.7l1.4 1.4M2 12h2M20 12h2M4.9 19.1l1.4-1.4M17.7 6.3l1.4-1.4"/></svg>
      <span data-t="Daily|दैनिक">Daily</span>
    </button>
    <button data-tab="bible">
      <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.7" stroke-linecap="round" stroke-linejoin="round"><path d="M4 19.5A2.5 2.5 0 0 1 6.5 17H20"/><path d="M6.5 2H20v20H6.5A2.5 2.5 0 0 1 4 19.5v-15A2.5 2.5 0 0 1 6.5 2z"/></svg>
      <span data-t="Bible|बाइबल">Bible</span>
    </button>
    <button data-tab="songs">
      <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.7" stroke-linecap="round" stroke-linejoin="round"><path d="M9 18V5l12-2v13"/><circle cx="6" cy="18" r="3"/><circle cx="18" cy="16" r="3"/></svg>
      <span data-t="Songs|गीतहरू">Songs</span>
    </button>
    <button data-tab="guitar">
      <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.7" stroke-linecap="round" stroke-linejoin="round"><path d="M11.5 9.5 15 6l3-1 1-2 2 1-1 2-2 1-1 3-3.5 3.5"/><circle cx="9" cy="15" r="5.5"/><circle cx="9" cy="15" r="2"/></svg>
      <span data-t="Guitar|गिटार">Guitar</span>
    </button>
    <button data-tab="community">
      <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.7" stroke-linecap="round" stroke-linejoin="round"><path d="M17 21v-2a4 4 0 0 0-4-4H5a4 4 0 0 0-4 4v2"/><circle cx="9" cy="7" r="4"/><path d="M23 21v-2a4 4 0 0 0-3-3.87M16 3.13a4 4 0 0 1 0 7.75"/></svg>
      <span data-t="Community|समुदाय">Community</span>
    </button>
    <button data-tab="settings">
      <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.7" stroke-linecap="round" stroke-linejoin="round"><circle cx="12" cy="12" r="3"/><path d="M19.4 15a1.65 1.65 0 0 0 .33 1.82l.06.06a2 2 0 1 1-2.83 2.83l-.06-.06a1.65 1.65 0 0 0-1.82-.33 1.65 1.65 0 0 0-1 1.51V21a2 2 0 1 1-4 0v-.09A1.65 1.65 0 0 0 9 19.4a1.65 1.65 0 0 0-1.82.33l-.06.06a2 2 0 1 1-2.83-2.83l.06-.06a1.65 1.65 0 0 0 .33-1.82 1.65 1.65 0 0 0-1.51-1H3a2 2 0 1 1 0-4h.09A1.65 1.65 0 0 0 4.6 9a1.65 1.65 0 0 0-.33-1.82l-.06-.06a2 2 0 1 1 2.83-2.83l.06.06a1.65 1.65 0 0 0 1.82.33H9a1.65 1.65 0 0 0 1-1.51V3a2 2 0 1 1 4 0v.09a1.65 1.65 0 0 0 1 1.51 1.65 1.65 0 0 0 1.82-.33l.06-.06a2 2 0 1 1 2.83 2.83l-.06.06a1.65 1.65 0 0 0-.33 1.82V9a1.65 1.65 0 0 0 1.51 1H21a2 2 0 1 1 0 4h-.09a1.65 1.65 0 0 0-1.51 1z"/></svg>
      <span data-t="Settings|सेटिङ्स">Settings</span>
    </button>
  </nav>'''
src = src.replace(OLD_TABS, NEW_TABS)

# ── views + nav JS ────────────────────────────────────────────────────────────
JS = r'''
/* ══════════ BOOKMARKS & LAST-READ (localStorage) ══════════ */
const BM_KEY="scriptura_bookmarks", LAST_KEY="scriptura_lastread";
function getBookmarks(){ try{ return JSON.parse(localStorage.getItem(BM_KEY)||"[]"); }catch{ return []; } }
function isBookmarked(k){ return getBookmarks().some(b=>b.key===k); }
function toggleBookmark(b){
  let list=getBookmarks();
  if(list.some(x=>x.key===b.key)) list=list.filter(x=>x.key!==b.key);
  else { list.unshift(b); }
  localStorage.setItem(BM_KEY, JSON.stringify(list));
  return list.some(x=>x.key===b.key);
}
function saveLastRead(){ localStorage.setItem(LAST_KEY, JSON.stringify({book:B.book?.id, chapter:B.chapter, trans:S.trans})); }
function loadLastRead(){ try{ return JSON.parse(localStorage.getItem(LAST_KEY)||"null"); }catch{ return null; } }

/* ══════════ DAILY VIEW ══════════ */
function renderDaily(){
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
  const hero=document.createElement("div","dv-hero");
  hero.innerHTML=`<h2>${L("Namaste 🙏","नमस्ते 🙏")}</h2>
    <p>${new Date().toLocaleDateString(S.appLang==="ne"?"ne-NP":"en-US",{weekday:"long", year:"numeric", month:"long", day:"numeric"})}</p>`;
  view.appendChild(hero);
  const card=document.createElement("div","card dv-card");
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
  const stats=document.createElement("div","statrow");
  stats.innerHTML=`<div class="stat"><b>${bms.length}</b><span>${L("Bookmarks","बुकमार्क")}</span></div>
    <div class="stat"><b>${SONGS.length}</b><span>${L("Songs","गीतहरू")}</span></div>
    <div class="stat"><b>${TRANSLATIONS.length}</b><span>${L("Bibles","बाइबलहरू")}</span></div>`;
  view.appendChild(stats);
  if(lastBk && last.chapter){
    const cont=document.createElement("button","quick");
    cont.style.width="100%";
    cont.innerHTML=`<span class="qi">📖</span><span style="flex:1;text-align:left">${L("Continue reading","पढ्न जारी राख्नुहोस्")}<br><small style="color:var(--mut)">${S.appLang==="ne"?lastBk.nepali:lastBk.name} ${last.chapter} · ${last.trans}</small></span><span style="color:var(--grn2)">›</span>`;
    cont.onclick=()=>{ B.page="read"; B.book=lastBk; B.chapter=last.chapter; if(last.trans) S.trans=last.trans, applySettings(); goTab("bible", true); };
    view.appendChild(cont);
  }
  const grid=document.createElement("div","quickgrid");
  const quick=[
    {label:L("Songs","गीतहरू"), sub:`${SONGS.length} bhajans`, icon:"🎵", tab:"songs"},
    {label:L("Tuner","ट्यूनर"), sub:L("11 instruments","११ वाद्ययन्त्र"), icon:"🎛️", tab:"guitar"},
    {label:L("Chords","कॉर्डहरू"), sub:L("Library + progressions","लाइब्रेरी"), icon:"🎼", tab:"guitar"},
    {label:L("Metronome","मेट्रोनोम"), sub:"30–240 BPM", icon:"⏱️", tab:"guitar"},
  ];
  quick.forEach(q=>{
    const b=document.createElement("button","quick");
    b.innerHTML=`<span class="qi">${q.icon}</span><span style="flex:1;text-align:left">${q.label}<br><small style="color:var(--mut)">${q.sub}</small></span>`;
    b.onclick=()=>{ if(q.tab==="guitar"){ GT.tab=q.label==="Metronome"?"metro":q.label==="Chords"?"chords":"tune"; } goTab(q.tab); };
    grid.appendChild(b);
  });
  view.appendChild(grid);
  view.appendChild(el("p","note",L("Your 5 bhajans, 11-instrument tuner, chord library and metronome live here — plus 16 Bible translations online.","")));
}

/* ══════════ BIBLE VIEW ══════════ */
const B={page:"books", book:null, chapter:null, verses:[], pverses:[], loading:false, sel:null, searchToken:null};
function bookLabel(b){ return S.appLang==="ne" ? b.nepali : b.name; }
function renderBible(){
  curTab="bible"; syncTabbar();
  document.getElementById("subnav").innerHTML="";
  scrollWrap().scrollTop=0;
  view.innerHTML="";
  /* header row: location + parallel + search */
  const head=document.createElement("div","bhead");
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
  const trow=document.createElement("div","transrow");
  TRANSLATIONS.forEach(t=>{
    const c=document.createElement("button","tchip"+(S.trans===t.id?" on":""));
    c.innerHTML=`${t.name}<small>${t.language==="ne"?"Nepali":t.hasAudio?"audio":"text"}</small>`;
    c.onclick=()=>{ S.trans=t.id; applySettings(); if(B.page==="read") loadChapter(); else renderBible(); };
    trow.appendChild(c);
  });
  view.appendChild(trow);
  if(B.page==="books") renderBooks();
  else if(B.page==="chapters") renderChapters();
  else renderRead();
}
function renderBooks(){
  const mk=(title, list)=>{
    view.appendChild(el("div","bksec",title));
    const grid=document.createElement("div","bkgrid");
    list.forEach(b=>{
      const btn=document.createElement("button","bk");
      btn.innerHTML=`<b>${bookLabel(b)}</b><span>${b.chapters}</span>`;
      btn.onclick=()=>{ B.book=b; B.chapter=null; B.page="chapters"; renderBible(); };
      grid.appendChild(btn);
    });
    view.appendChild(grid);
  };
  mk(L("Old Testament · 39 books","पुरानो करार · ३९ पुस्तक"), BIBLE_BOOKS.old_testament);
  mk(L("New Testament · 27 books","नयाँ करार · २७ पुस्तक"), BIBLE_BOOKS.new_testament);
}
function renderChapters(){
  view.appendChild(el("div","bksec",`${bookLabel(B.book)} · ${B.book.chapters} ${L("chapters","अध्याय")}`));
  const grid=document.createElement("div","chgrid");
  for(let c=1;c<=B.book.chapters;c++){
    const b=document.createElement("button","ch");
    b.textContent=c;
    b.onclick=()=>{ B.chapter=c; B.page="read"; renderBible(); loadChapter(); };
    grid.appendChild(b);
  }
  view.appendChild(grid);
}
async function loadChapter(){
  if(!B.book||!B.chapter) return;
  saveLastRead();
  const readEl=document.getElementById("verselist");
  if(readEl){ readEl.innerHTML=`<div class="err">${L("Loading…","लोड हुँदै…")}</div>`; }
  const [main, para] = await Promise.all([
    getChapterVerses(B.book.id, B.chapter, S.trans),
    S.paraOn ? getChapterVerses(B.book.id, B.chapter, S.para) : Promise.resolve([]),
  ]);
  B.verses=main; B.pverses=para; B.sel=null;
  renderRead();
}
function renderRead(){
  view.querySelectorAll(".readwrap").forEach(n=>n.remove());
  const wrap=document.createElement("div","readwrap");
  wrap.style.setProperty("--bfs", S.font+"px");
  /* audio row if the translation has audio */
  const tinfo=TRANSLATIONS.find(t=>t.id===S.trans);
  if(tinfo?.hasAudio && B.verses.length){
    const ar=document.createElement("div","audiorow");
    ar.innerHTML=`<button class="minib" id="playch">▶ ${L("Listen to this chapter","यो अध्याय सुन्नुहोस्")}</button><audio id="chaudio" controls style="flex:1;height:34px;display:none"></audio>`;
    wrap.appendChild(ar);
    ar.querySelector("#playch").onclick=async(e)=>{
      const aud=ar.querySelector("#chaudio");
      if(!aud.src){
        e.currentTarget.textContent=L("Loading audio…","अडियो लोड हुँदै…");
        const url=await getAudioUrl(B.book.id, B.chapter, S.trans);
        if(url){ aud.src=url; aud.style.display="block"; e.currentTarget.style.display="none"; aud.play(); }
        else { e.currentTarget.textContent=L("No audio for this chapter","यो अध्यायको अडियो छैन"); }
      }
    };
  }
  const list=document.createElement("div");
  list.id="verselist";
  if(B.loading){ list.innerHTML=`<div class="err">${L("Loading…","लोड हुँदै…")}</div>`; }
  else if(!B.verses.length){
    list.innerHTML=`<div class="err">${L("Could not load this chapter — check your connection, or pick another translation.","अध्याय लोड गर्न सकिएन — इन्टरनेट जाँच गर्नुहोस्।")}</div>`;
  } else {
    B.verses.forEach(v=>{
      const key=`${S.trans}:${B.book.id}:${B.chapter}:${v.verse}`;
      const p=document.createElement("p","vs"+(isBookmarked(key)?" bmk":"")+(B.sel===v.verse?" sel":""));
      p.innerHTML=`<b class="vn">${v.verse}</b>${v.text}`;
      if(S.paraOn && B.pverses.length){
        const pv=B.pverses.find(x=>x.verse===v.verse);
        if(pv) p.innerHTML+=`<span class="vspara">${pv.text} <small>· ${S.para}</small></span>`;
      }
      p.onclick=()=>{
        B.sel=B.sel===v.verse?null:v.verse;
        renderRead();
        if(B.sel===v.verse){
          const act=document.createElement("div","vact");
          act.innerHTML=`<button class="minib" data-a="copy">${L("Copy","कॉपी")}</button>
            <button class="minib" data-a="bmk">${isBookmarked(key)?L("★ Bookmarked","★ बुकमार्क"):L("☆ Bookmark","☆ बुकमार्क")}</button>`;
          act.querySelector('[data-a="copy"]').onclick=(e)=>{ e.stopPropagation();
            navigator.clipboard?.writeText(`"${v.text}" — ${bookLabel(B.book)} ${B.chapter}:${v.verse} (${S.trans})`); toast(L("Verse copied","वचन कॉपी भयो")); };
          act.querySelector('[data-a="bmk"]').onclick=(e)=>{ e.stopPropagation();
            toggleBookmark({key, trans:S.trans, book:B.book.id, chapter:B.chapter, verse:v.verse, text:v.text});
            renderRead(); };
          list.appendChild(act);
        }
      };
      list.appendChild(p);
    });
  }
  wrap.appendChild(list);
  /* chapter nav */
  const nav=document.createElement("div","chapternav");
  const prev=document.createElement("button"), next=document.createElement("button");
  prev.textContent=`← ${L("Previous","अघिल्लो")}`;
  next.textContent=`${L("Next","अर्को")} →`;
  prev.onclick=()=>stepChapter(-1);
  next.onclick=()=>stepChapter(1);
  nav.append(prev,next);
  wrap.appendChild(nav);
  view.appendChild(wrap);
}
function stepChapter(d){
  let bIdx=ALL_BOOKS.findIndex(b=>b.id===B.book.id);
  let ch=B.chapter+d;
  if(ch<1){ bIdx--; if(bIdx<0) return; B.book=ALL_BOOKS[bIdx]; ch=B.book.chapters; }
  if(ch>B.book.chapters){ bIdx++; if(bIdx>=ALL_BOOKS.length) return; B.book=ALL_BOOKS[bIdx]; ch=1; }
  B.chapter=ch;
  renderBible(); loadChapter();
}
/* search dialog with progressive results */
function openSearch(){
  const ov=el("div","srch");
  ov.innerHTML=`<div class="srchbox">
    <div class="in">${ICONS.search}<input id="sq" placeholder="${L(`Search all 66 books in ${S.trans}…`,"बाइबलभर खोज्नुहोस्…")}"><button class="minib" id="srx">${L("Close","बन्द")}</button></div>
    <div class="srchres" id="sres"></div>
    <div class="srchfoot" id="sfoot">${L("Type to search the whole Bible","पूरा बाइबलमा खोज्नुहोस्")}</div>
  </div>`;
  document.body.appendChild(ov);
  ov.querySelector("#srx").onclick=()=>{ if(B.searchToken) B.searchToken.cancelled=true; ov.remove(); };
  ov.onclick=(e)=>{ if(e.target===ov){ if(B.searchToken) B.searchToken.cancelled=true; ov.remove(); } };
  const inp=ov.querySelector("#sq"), res=ov.querySelector("#sres"), foot=ov.querySelector("#sfoot");
  inp.focus();
  inp.onkeydown=async(e)=>{
    if(e.key!=="Enter" || !inp.value.trim()) return;
    if(B.searchToken) B.searchToken.cancelled=true;
    const token=createSearchToken(); B.searchToken=token;
    res.innerHTML=""; foot.textContent=L("Searching…","खोज्दै…");
    let done=0; const total=ALL_BOOKS.reduce((a,b)=>a+b.chapters,0);
    await searchTranslation(S.trans, inp.value, ALL_BOOKS, 60, {
      token,
      onResults:(rs)=>{
        done=Math.min(done+6,total);
        foot.textContent=`${L("Searching","खोज्दै")} ${S.trans}… ${done}/${total} ${L("chapters","अध्याय")}`;
        res.innerHTML=rs.map(r=>`<button class="r" data-b="${r.bookId}" data-c="${r.chapter}" data-v="${r.verse}">
          <b>${bookLabel(getBookById(r.bookId))} ${r.chapter}:${r.verse}</b><p>${r.text}</p></button>`).join("");
        res.querySelectorAll(".r").forEach((el,i)=>{ el.onclick=()=>{
          token.cancelled=true;
          const r=rs[i];
          B.page="read"; B.book=getBookById(r.bookId); B.chapter=r.chapter;
          ov.remove(); renderBible(); loadChapter();
        };});
      }
    });
    if(!token.cancelled) foot.textContent=`${L("Done","सकियो")} — ${res.children.length} ${L("results","नतिजा")}`;
  };
}

/* ══════════ COMMUNITY (demo data — live features need the account backend) ══════════ */
const GT={tab:"tune"};
const DEMO_FRIENDS=[
  {n:"Sita Karki", s:"online", m:[["them","Ramro sanga practice bhayo?"],["me","Ho, metronome le 90 BPM ma ✅"],["them","Great! Church rehearsal 4 baje 🎸"]]},
  {n:"Bikash Thapa", s:"2h ago", m:[["them","Tuner ma bass 5-string pani cha?"],["me","Cha! B0 E1 A1 D2 G2 standard 👌"]]},
  {n:"Anita Rai", s:"yesterday", m:[["me","Lyrics ma chords fix bhayo."],["them","Dherai ramro dekhincha 🙌"]]},
  {n:"Prakash Shrestha", s:"3d ago", m:[["them","KJV audio chapter play bhayena."],["me","Ma herchu, BSB audio cha."]]},
];
function renderCommunity(){
  curTab="community"; syncTabbar();
  document.getElementById("subnav").innerHTML="";
  view.innerHTML="";
  scrollWrap().scrollTop=0;
  const note=el("div","note",L("Friends, chats and group calls need the account backend (Base44). This demo shows the same screens with local sample data so you can test the navigation.","साथी, च्याट र ग्रुप कल खाता ब्याकएन्ड चाहिन्छ — यो डेमोमा नमूना डाटा छ।"));
  view.appendChild(note);
  const pills=document.createElement("div","subpill");
  [["friends",L("Friends","साथीहरू")],["chats",L("Chats","च्याटहरू")],["call",L("Group Call","ग्रुप कल")]].forEach(([id,label])=>{
    const b=document.createElement("button","",label);
    b.classList.toggle("on", COMM.tab===id);
    b.onclick=()=>{ COMM.tab=id; renderCommunity(); };
    pills.appendChild(b);
  });
  view.appendChild(pills);
  if(COMM.tab==="friends"){
    DEMO_FRIENDS.forEach(f=>{
      const row=el("div","frrow");
      row.innerHTML=`<div class="avatar">${f.n.split(" ").map(x=>x[0]).join("")}</div>
        <div class="fi"><b>${f.n}</b><span>${f.s}</span></div>
        <button class="minib">${L("Message","सन्देश")}</button>`;
      row.querySelector(".minib").onclick=()=>{ COMM.tab="chats"; COMM.friend=f.n; renderCommunity(); };
      view.appendChild(row);
    });
  } else if(COMM.tab==="chats"){
    const f=DEMO_FRIENDS.find(x=>x.n===COMM.friend)||DEMO_FRIENDS[0];
    COMM.friend=f.n;
    const head=el("div","frrow");
    head.innerHTML=`<div class="avatar">${f.n.split(" ").map(x=>x[0]).join("")}</div><div class="fi"><b>${f.n}</b><span>${f.s}</span></div>`;
    view.appendChild(head);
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
}
const COMM={tab:"friends", friend:null};

/* ══════════ GUITAR TAB (wraps the three music tools) ══════════ */
function renderGuitar(){
  curTab="guitar"; syncTabbar();
  scrollWrap().scrollTop=0;
  const sub=document.getElementById("subnav");
  sub.className="stagedark";
  sub.style.padding="8px 16px 0";
  sub.innerHTML="";
  const pills=document.createElement("div","subpill");
  [["tune",L("Tuner","ट्यूनर")],["chords",L("Chords","कॉर्डहरू")],["metro",L("Metronome","मेट्रोनोम")]].forEach(([id,label])=>{
    const b=document.createElement("button","",label);
    b.classList.toggle("on", GT.tab===id);
    b.onclick=()=>{ GT.tab=id; renderGuitar(); };
    pills.appendChild(b);
  });
  sub.appendChild(pills);
  if(GT.tab==="tune") renderTuner();
  else if(GT.tab==="chords") renderChords();
  else renderMetro();
}

/* ══════════ SETTINGS VIEW ══════════ */
function renderSettings(){
  curTab="settings"; syncTabbar();
  document.getElementById("subnav").innerHTML="";
  view.innerHTML="";
  scrollWrap().scrollTop=0;
  view.appendChild(el("p","note",L("All settings save automatically on this device.","सबै सेटिङ्हरू यस डिभाइसमा स्वतः सुरक्षित हुन्छन्।")));
  const sec=(title)=>{ const s=el("div","setsec"); s.appendChild(el("h3",title)); view.appendChild(s); return s; };
  const row=(icon,title,sub)=>{ const r=el("div","setrow");
    r.innerHTML=`<div class="si">${icon}</div><div class="st"><b>${title}</b><span>${sub||""}</span></div>`;
    return r; };
  /* appearance */
  const s1=sec(L("Appearance","देखिने रूप"));
  const r1=row("🌓",L("Theme","थिम"));
  const seg1=document.createElement("div","seg");
  [["dark","Dark"],["light","Light"],["system",L("System","सिस्टम")]].forEach(([id,label])=>{
    const b=document.createElement("button","",label);
    b.classList.toggle("on", S.theme===id);
    b.onclick=()=>{ S.theme=id; applySettings(); renderSettings(); };
    seg1.appendChild(b);
  });
  r1.appendChild(seg1); s1.appendChild(r1);
  const r2=row("🌐",L("App language","एप भाषा"));
  const seg2=document.createElement("div","seg");
  [["en","English"],["ne","नेपाली"]].forEach(([id,label])=>{
    const b=document.createElement("button","",label);
    b.classList.toggle("on", S.appLang===id);
    b.onclick=()=>{ S.appLang=id; applySettings(); renderSettings(); };
    seg2.appendChild(b);
  });
  r2.appendChild(seg2); s1.appendChild(r2);
  /* bible */
  const s2=sec(L("Bible","बाइबल"));
  const r3=row("📕",L("Main translation","मुख्य अनुवाद"));
  const sel1=document.createElement("select","ssel");
  TRANSLATIONS.forEach(t=>{ const o=document.createElement("option"); o.value=t.id; o.textContent=`${t.name} — ${t.fullName}`; sel1.appendChild(o); });
  sel1.value=S.trans;
  sel1.onchange=()=>{ S.trans=sel1.value; applySettings(); };
  r3.appendChild(sel1); s2.appendChild(r3);
  const r4=row("📗",L("Parallel translation","समानांतर अनुवाद"));
  const sel2=document.createElement("select","ssel");
  TRANSLATIONS.forEach(t=>{ const o=document.createElement("option"); o.value=t.id; o.textContent=`${t.name} — ${t.fullName}`; sel2.appendChild(o); });
  sel2.value=S.para;
  sel2.onchange=()=>{ S.para=sel2.value; applySettings(); };
  r4.appendChild(sel2); s2.appendChild(r4);
  const r5=row("🔍",L("Font size (Bible)","फन्ट साइज (बाइबल)"));
  const st1=document.createElement("div","stepb");
  st1.innerHTML=`<button>−</button><span>${S.font}</span><button>+</button>`;
  st1.querySelectorAll("button").forEach((b,i)=>{ b.onclick=()=>{ S.font=Math.max(13,Math.min(28,S.font+(i?2:-2))); applySettings(); renderSettings(); }; });
  r5.appendChild(st1); s2.appendChild(r5);
  const r5b=row("🎵",L("Font size (lyrics)","फन्ट साइज (गीत)"));
  const st2=document.createElement("div","stepb");
  st2.innerHTML=`<button>−</button><span>${S.lyrFont}</span><button>+</button>`;
  st2.querySelectorAll("button").forEach((b,i)=>{ b.onclick=()=>{ S.lyrFont=Math.max(14,Math.min(30,S.lyrFont+(i?2:-2))); lyricState.fontSize=S.lyrFont; applySettings(); renderSettings(); }; });
  r5b.appendChild(st2); s2.appendChild(r5b);
  /* device */
  const s3=sec(L("Device","डिभाइस"));
  const r6=row("☀️",L("Keep screen awake","स्क्रिन खुला राख्नुहोस्"),L("Useful while playing songs","गीत बजाउँदा उपयोगी"));
  const sw=document.createElement("button","minib"+(S.keepAwake?" on":""));
  sw.textContent=S.keepAwake?L("On","खुल्ला"):L("Off","बन्द");
  sw.onclick=()=>{ S.keepAwake=!S.keepAwake; applySettings(); renderSettings(); };
  r6.appendChild(sw); s3.appendChild(r6);
  const r7=row("🧹",L("Offline cache","अफलाइन क्यास"),L("Cached chapters and audio (IndexedDB)","क्यास गरिएका अध्याय"));
  const cb=document.createElement("button","minib");
  cb.textContent=L("Clear","खाली गर्नुहोस्");
  cb.onclick=async()=>{ await idbClear(); toast(L("Offline cache cleared","क्यास खाली भयो")); };
  r7.appendChild(cb); s3.appendChild(r7);
  /* about */
  const s4=sec(L("About","बारेमा"));
  const r8=row("ℹ️","ScripturaTuna web 6.0",
    L("Bible text: bible.helloao.org · bible-api.com · godlytalias (NNRV). Tuner/chords/metro identical to the mobile app.",""));
  s4.appendChild(r8);
  const r9=row("✅",L("Bible coverage check","बाइबल कभरेज जाँच"),
    L("Verified: all 66 books available in all 16 translations (Dec 2026 audit).","जाँचिएको: १६ अनुवादमा सबै ६६ पुस्तक उपलब्ध।"));
  s4.appendChild(r9);
}

/* ══════════ NAV ══════════ */
'''
old_nav = '''/* ══════════ NAV ══════════ */
let curTab = "songs";
document.querySelectorAll(".tabbar button").forEach(b=>{
  b.onclick = ()=>{
    if(b.dataset.tab === curTab) return;
    curTab = b.dataset.tab;
    document.querySelectorAll(".tabbar button").forEach(x=>x.classList.toggle("on", x===b));
    stopTuner(); stopMetro(); stopScroll();
    overlayEl.style.display = "none";
    if(curTab==="songs") renderSongs();
    else if(curTab==="tune") renderTuner();
    else if(curTab==="chords") renderChords();
    else renderMetro();
  };
});'''
assert old_nav in src
new_nav = '''/* ══════════ NAV ══════════ */
let curTab = "daily";
function syncTabbar(){
  document.querySelectorAll("#tabbar button").forEach(x=>x.classList.toggle("on", x.dataset.tab===curTab));
  document.querySelectorAll("#tabbar span[data-t]").forEach(sp=>{
    const [en,ne]=sp.dataset.t.split("|");
    sp.textContent = S.appLang==="ne" ? ne : en;
  });
}
function goTab(id, force){
  if(id===curTab && !force) return;
  const wasMusic = curTab==="guitar";
  curTab = id;
  stopTuner(); stopMetro(); stopScroll();
  overlayEl.style.display = "none";
  if(id!=="guitar"){ const sub=document.getElementById("subnav"); sub.innerHTML=""; sub.style.cssText=""; sub.className=""; }
  syncTabbar();
  ({daily:renderDaily, bible:renderBible, songs:renderSongs, guitar:renderGuitar, community:renderCommunity, settings:renderSettings})[id]();
}
document.querySelectorAll("#tabbar button").forEach(b=>{ b.onclick = ()=>goTab(b.dataset.tab); });
const themebtn=document.getElementById("themebtn");
function themeIcon(){ themebtn.textContent = document.documentElement.dataset.theme==="light" ? "🌙" : "☀️"; }
themebtn.onclick = ()=>{ S.theme = document.documentElement.dataset.theme==="light" ? "dark" : "light"; applySettings(); themeIcon(); if(curTab==="settings") renderSettings(); };
document.addEventListener("keydown", e=>{ if(e.key==="/" && curTab==="bible"){ openSearch(); } });'''
src = src.replace(old_nav, new_nav)

# boot: theme + default view + lyrics font from settings
old_boot = '''overlayEl.addEventListener("click", e=>{ if(e.target===overlayEl) overlayEl.style.display="none"; });
document.addEventListener("keydown", e=>{ if(e.key==="Escape") overlayEl.style.display="none"; });
renderSongs();'''
assert old_boot in src
new_boot = '''overlayEl.addEventListener("click", e=>{ if(e.target===overlayEl) overlayEl.style.display="none"; });
document.addEventListener("keydown", e=>{ if(e.key==="Escape"){ overlayEl.style.display="none"; const sr=document.querySelector(".srch"); if(sr) sr.remove(); } });
applySettings();
lyricState.fontSize = S.lyrFont;
themeIcon();
renderDaily();'''
src = src.replace(old_boot, new_boot)

# appbar needs to sit above the wrap — wrap is flex:1 already; appbar is before subnav
open(PATH, "w").write(src)
print("views+nav added,", len(src))
