#!/usr/bin/env python3
"""Website version, part 2: Bible books + verse counts (copied verbatim from
the app source) + API layer with the whole-chapter-first fix + settings."""
import re
PATH = "/home/z/my-project/download/scriptura-web/index.html"
src = open(PATH).read()

bdata = open("/tmp/app5/scriptura/bibleData.js").read()
bapi = open("/tmp/app5/scriptura/bibleApi.js").read()

m = re.search(r"export const BIBLE_BOOKS = \{.*?\n\};", bdata, re.S)
books_block = m.group(0).replace("export const", "const")
m = re.search(r"const VERSE_COUNTS = \{.*?\n\};", bapi, re.S)
counts_block = m.group(0)

JS = r'''
/* ══════════ BIBLE — books, translations, API layer ══════════ */
''' + books_block + r'''
''' + counts_block + r'''
const ALL_BOOKS = [...BIBLE_BOOKS.old_testament, ...BIBLE_BOOKS.new_testament];
function getBookById(id){ return ALL_BOOKS.find(b=>b.id===id); }
function getChapterVerseCount(bookId, chapter){
  const c = VERSE_COUNTS[bookId]; return c ? (c[chapter-1]||0) : 0;
}
const TRANSLATIONS = [
  { id:"ASV",  name:"ASV", fullName:"American Standard Version (1901)", language:"en", hasAudio:false },
  { id:"BBE",  name:"BBE", fullName:"Bible in Basic English",           language:"en", hasAudio:false },
  { id:"BSB",  name:"BSB", fullName:"Berean Standard Bible",            language:"en", hasAudio:true  },
  { id:"DBY",  name:"DBY", fullName:"Darby Translation (1890)",         language:"en", hasAudio:false },
  { id:"DRA",  name:"DRA", fullName:"Douay-Rheims Bible (1899)",        language:"en", hasAudio:false },
  { id:"GNV",  name:"GNV", fullName:"Geneva Bible (1599)",              language:"en", hasAudio:false },
  { id:"KJV",  name:"KJV", fullName:"King James Version",               language:"en", hasAudio:true  },
  { id:"LEB",  name:"LEB", fullName:"Lexham English Bible",             language:"en", hasAudio:false },
  { id:"LSV",  name:"LSV", fullName:"Literal Standard Version",         language:"en", hasAudio:false },
  { id:"NET",  name:"NET", fullName:"NET Bible",                        language:"en", hasAudio:false },
  { id:"RV",   name:"RV",  fullName:"Revised Version (1881-1885)",      language:"en", hasAudio:false },
  { id:"WEB",  name:"WEB", fullName:"World English Bible",              language:"en", hasAudio:false },
  { id:"YLT",  name:"YLT", fullName:"Young's Literal Translation",      language:"en", hasAudio:false },
  { id:"NNRV",   name:"NNRV", fullName:"नेपाली नयाँ संशोधित संस्करण", language:"ne", hasAudio:false },
  { id:"NPNCB",  name:"NCB",  fullName:"नेपाली समकालीन सर्वसुलभ संस्करण", language:"ne", hasAudio:false },
  { id:"NPIULB", name:"NPB",  fullName:"पवित्र बाइबल (Nepali ULB)",     language:"ne", hasAudio:false },
];
const HELLOAO_BASE = "https://bible.helloao.org/api";
const HELLOAO_AUDIO_BASE = "https://audio.bible.helloao.org/api";
const BIBLE_API_BASE = "https://bible-api.com";
const NNRV_URL = "https://raw.githubusercontent.com/godlytalias/Bible-Database/master/Nepali/bible.json";
const HELLOAO_TRANSLATIONS = { BSB:"BSB", WEB:"ENGWEBP", NPIULB:"npi_ulb", NPNCB:"npi_ncb",
  BBE:"eng_bbe", NET:"eng_net", DRA:"eng_dra", GNV:"eng_gnv", LEB:"eng_leb", LSV:"eng_lsv", RV:"eng_rv5", YLT:"eng_ylt" };
const BIBLE_API_TRANSLATIONS = { KJV:"kjv", ASV:"asv", DBY:"darby" };
const BOOK_ID_MAP = { gen:"GEN", exo:"EXO", lev:"LEV", num:"NUM", deu:"DEU", jos:"JOS", jdg:"JDG", rut:"RUT",
  "1sa":"1SA","2sa":"2SA","1ki":"1KI","2ki":"2KI","1ch":"1CH","2ch":"2CH", ezr:"EZR", neh:"NEH", est:"EST",
  job:"JOB", psa:"PSA", pro:"PRO", ecc:"ECC", sng:"SNG", isa:"ISA", jer:"JER", lam:"LAM", ezk:"EZK", dan:"DAN",
  hos:"HOS", jol:"JOL", amo:"AMO", oba:"OBA", jon:"JON", mic:"MIC", nam:"NAM", hab:"HAB", zep:"ZEP", hag:"HAG",
  zec:"ZEC", mal:"MAL", mat:"MAT", mrk:"MRK", luk:"LUK", jhn:"JHN", act:"ACT", rom:"ROM", "1co":"1CO","2co":"2CO",
  gal:"GAL", eph:"EPH", php:"PHP", col:"COL", "1th":"1TH","2th":"2TH", "1ti":"1TI","2ti":"2TI", tit:"TIT",
  phm:"PHM", heb:"HEB", jas:"JAS", "1pe":"1PE","2pe":"2PE", "1jn":"1JN","2jn":"2JN","3jn":"3JN", jud:"JUD", rev:"REV" };
const BIBLE_API_BOOK_NAMES = { gen:"genesis", exo:"exodus", lev:"leviticus", num:"numbers", deu:"deuteronomy",
  jos:"joshua", jdg:"judges", rut:"ruth", "1sa":"1+samuel","2sa":"2+samuel","1ki":"1+kings","2ki":"2+kings",
  "1ch":"1+chronicles","2ch":"2+chronicles", ezr:"ezra", neh:"nehemiah", est:"esther", job:"job", psa:"psalms",
  pro:"proverbs", ecc:"ecclesiastes", sng:"song+of+solomon", isa:"isaiah", jer:"jeremiah", lam:"lamentations",
  ezk:"ezekiel", dan:"daniel", hos:"hosea", jol:"joel", amo:"amos", oba:"obadiah", jon:"jonah", mic:"micah",
  nam:"nahum", hab:"habakkuk", zep:"zephaniah", hag:"haggai", zec:"zechariah", mal:"malachi", mat:"matthew",
  mrk:"mark", luk:"luke", jhn:"john", act:"acts", rom:"romans", "1co":"1+corinthians","2co":"2+corinthians",
  gal:"galatians", eph:"ephesians", php:"philippians", col:"colossians", "1th":"1+thessalonians",
  "2th":"2+thessalonians", "1ti":"1+timothy","2ti":"2+timothy", tit:"titus", phm:"philemon", heb:"hebrews",
  jas:"james", "1pe":"1+peter","2pe":"2+peter", "1jn":"1+john","2jn":"2+john","3jn":"3+john", jud:"jude", rev:"revelation" };
const chapterCache = new Map();

function openIDB(){
  return new Promise((resolve)=>{
    const req = indexedDB.open("bible_offline_web", 1);
    req.onupgradeneeded = (e)=>{ const db=e.target.result;
      if(!db.objectStoreNames.contains("chapters")) db.createObjectStore("chapters");
      if(!db.objectStoreNames.contains("audio")) db.createObjectStore("audio"); };
    req.onsuccess = ()=>resolve(req.result);
    req.onerror = ()=>resolve(null);
  }).catch(()=>null);
}
async function idbGet(store, key){
  const db = await openIDB(); if(!db) return null;
  return new Promise((resolve)=>{ const tx=db.transaction(store,"readonly");
    const r=tx.objectStore(store).get(key); r.onsuccess=()=>resolve(r.result??null); r.onerror=()=>resolve(null); });
}
async function idbSet(store, key, value){
  const db = await openIDB(); if(!db) return;
  return new Promise((resolve)=>{ const tx=db.transaction(store,"readwrite");
    tx.objectStore(store).put(value,key); tx.oncomplete=resolve; tx.onerror=resolve; }).catch(()=>{});
}
async function idbClear(){
  const db = await openIDB(); if(!db) return;
  for(const s of ["chapters","audio"]) await new Promise((resolve)=>{ const tx=db.transaction(s,"readwrite");
    tx.objectStore(s).clear(); tx.oncomplete=resolve; tx.onerror=resolve; });
  chapterCache.clear();
}
/* fetch with retry: bible-api.com rate-limits (429) and its range endpoint
   can fail — back off before each retry */
async function fetchJSON(url, tries=3){
  let err=null;
  for(let i=0;i<tries;i++){
    if(i) await new Promise(r=>setTimeout(r, i===1?600:1500));
    try{
      const res = await fetch(url);
      if(res.status===429) { err=new Error("rate limited"); continue; }
      if(!res.ok){ err=new Error("HTTP "+res.status); continue; }
      return await res.json();
    }catch(e){ err=e; }
  }
  throw err||new Error("fetch failed");
}
function parseHelloaoContent(content){
  const verses=[];
  if(!Array.isArray(content)) return verses;
  for(const item of content){
    if(item?.type==="verse"){
      const text=(item.content||[]).filter(c=>typeof c==="string").join(" ").trim();
      if(text) verses.push({verse:item.number, text});
    }
  }
  return verses;
}
async function fetchHelloao(bookId, chapter, translationId){
  const apiTrans=HELLOAO_TRANSLATIONS[translationId]; if(!apiTrans) return [];
  const apiBook=BOOK_ID_MAP[bookId]; if(!apiBook) return [];
  try{
    const data=await fetchJSON(`${HELLOAO_BASE}/${apiTrans}/${apiBook}/${chapter}.json`);
    return parseHelloaoContent(data?.chapter?.content ?? []);
  }catch{ return []; }
}
async function fetchBibleApi(bookId, chapter, translationId){
  const slug=BIBLE_API_TRANSLATIONS[translationId]; if(!slug) return [];
  const bookName=BIBLE_API_BOOK_NAMES[bookId]; if(!bookName) return [];
  const clean=(data)=> (data?.verses||[])
    .filter(v=>Number(v.chapter)===chapter)
    .map(v=>({verse:Number(v.verse), text:(v.text||"").replace(/\s+/g," ").trim()}))
    .filter(v=>v.text.length>0);
  /* whole-chapter form first — the range endpoint has become unreliable */
  try{
    const data=await fetchJSON(`${BIBLE_API_BASE}/${bookName}+${chapter}?translation=${slug}`);
    const verses=clean(data);
    if(verses.length) return verses;
  }catch{ /* fall through to range */ }
  try{
    const total=getChapterVerseCount(bookId, chapter);
    if(!total) return [];
    const data=await fetchJSON(`${BIBLE_API_BASE}/${bookName}+${chapter}:1-${total}?translation=${slug}`);
    return clean(data);
  }catch{ return []; }
}
let nnrvFullData=null, nnrvLoadPromise=null;
async function loadNNRVFullData(){
  if(nnrvFullData) return nnrvFullData;
  if(nnrvLoadPromise) return nnrvLoadPromise;
  const cached=await idbGet("chapters","NNRV_FULL_DATA");
  if(cached && cached.Book){ nnrvFullData=cached; return nnrvFullData; }
  nnrvLoadPromise=(async()=>{
    try{
      const data=await fetchJSON(NNRV_URL, 2);
      if(data?.Book?.length===66){ nnrvFullData=data; idbSet("chapters","NNRV_FULL_DATA",data); }
      return data;
    } finally { nnrvLoadPromise=null; }
  })();
  return nnrvLoadPromise;
}
async function fetchNNRV(bookId, chapter){
  try{
    const data=await loadNNRVFullData(); if(!data?.Book) return [];
    const idx=ALL_BOOKS.findIndex(b=>b.id===bookId); if(idx<0) return [];
    const cd=data.Book[idx]?.Chapter?.[chapter-1]; if(!cd?.Verse) return [];
    return cd.Verse.map((v,i)=>({verse:i+1, text:(v.Verse||"").trim()})).filter(v=>v.text.length>0);
  }catch{ return []; }
}
async function getChapterVerses(bookId, chapter, translationId){
  const cacheKey=`${translationId}:${bookId}:${chapter}`;
  if(chapterCache.has(cacheKey)) return chapterCache.get(cacheKey);
  const offline=await idbGet("chapters", cacheKey);
  if(offline && offline.length>0){ chapterCache.set(cacheKey, offline); return offline; }
  let verses=[];
  for(let attempt=0; attempt<2 && verses.length===0; attempt++){
    if(translationId==="NNRV") verses=await fetchNNRV(bookId, chapter);
    else if(HELLOAO_TRANSLATIONS[translationId]) verses=await fetchHelloao(bookId, chapter, translationId);
    else if(BIBLE_API_TRANSLATIONS[translationId]) verses=await fetchBibleApi(bookId, chapter, translationId);
    if(verses.length===0 && attempt===0) await new Promise(r=>setTimeout(r,300));
  }
  if(verses.length>0){ chapterCache.set(cacheKey, verses); idbSet("chapters", cacheKey, verses); }
  return verses;
}
async function getSingleVerse(bookId, chapter, verse, translationId){
  const verses=await getChapterVerses(bookId, chapter, translationId);
  return verses.find(v=>v.verse===verse)||null;
}
function createSearchToken(){ return {cancelled:false}; }
async function searchTranslation(translationId, query, bookList, maxResults=60, opts={}){
  const q=query.toLowerCase().trim(); if(!q) return [];
  const {token=null, onResults=null}=opts;
  const results=[];
  const chapters=[];
  for(const book of bookList) for(let ch=1; ch<=book.chapters; ch++) chapters.push({book, ch});
  const BATCH=6;
  for(let i=0;i<chapters.length;i+=BATCH){
    if(token?.cancelled || results.length>=maxResults) break;
    const batch=chapters.slice(i,i+BATCH);
    const fetched=await Promise.all(batch.map(({book,ch})=>getChapterVerses(book.id,ch,translationId)));
    for(let b=0;b<batch.length;b++){
      const {book,ch}=batch[b];
      for(const v of (fetched[b]||[])){
        if(v.text.toLowerCase().includes(q)){
          results.push({bookId:book.id, bookName:book.name, bookNepali:book.nepali, chapter:ch, verse:v.verse, text:v.text});
          if(results.length>=maxResults) break;
        }
      }
      if(results.length>=maxResults) break;
    }
    if(onResults) onResults([...results]);
  }
  return results;
}
async function getAudioUrl(bookId, chapter, translationId){
  const srcs={ BSB:{apiId:"BSB", prefer:"david"}, KJV:{apiId:"eng_kjv", prefer:"wordproject"} };
  const src=srcs[translationId]; if(!src) return null;
  const apiBook=BOOK_ID_MAP[bookId]; if(!apiBook) return null;
  try{
    const data=await fetchJSON(`${HELLOAO_BASE}/${src.apiId}/${apiBook}/${chapter}.json`, 2);
    const links=data?.thisChapterAudioLinks;
    if(links) return links[src.prefer]||Object.values(links)[0]||null;
  }catch{ /* ignore */ }
  if(translationId==="BSB") return `${HELLOAO_AUDIO_BASE}/BSB/${apiBook}/${chapter}/audio/david.mp3`;
  return null;
}
/* ══════════ SETTINGS (persisted) ══════════ */
const S_KEY="scriptura_settings";
const S = Object.assign(
  { theme:"dark", appLang:"en", trans:"BSB", para:"NNRV", paraOn:false, font:17, lyrFont:19, keepAwake:false },
  JSON.parse(localStorage.getItem(S_KEY)||"{}")
);
let wakeLock=null;
async function applySettings(){
  document.documentElement.dataset.theme = S.theme==="system"
    ? (matchMedia("(prefers-color-scheme: light)").matches ? "light" : "dark")
    : S.theme;
  localStorage.setItem(S_KEY, JSON.stringify(S));
  try{
    if(S.keepAwake && "wakeLock" in navigator && !wakeLock){
      wakeLock = await navigator.wakeLock.request("screen");
      wakeLock.addEventListener("release", ()=>{ wakeLock=null; });
    } else if(!S.keepAwake && wakeLock){ await wakeLock.release(); wakeLock=null; }
  }catch{ /* wakeLock unsupported */ }
}
const T = (en, ne)=> S.appLang==="ne" ? ne : en;
const DAILY_REFS = [
  {book:"jhn",ch:3,v:16},{book:"psa",ch:23,v:1},{book:"php",ch:4,v:13},{book:"isa",ch:40,v:31},
  {book:"rom",ch:8,v:28},{book:"jer",ch:29,v:11},{book:"mat",ch:11,v:28},{book:"pro",ch:3,v:5},
  {book:"psa",ch:46,v:1},{book:"2co",ch:5,v:17},{book:"eph",ch:2,v:8},{book:"heb",ch:11,v:1},
  {book:"jos",ch:1,v:9},{book:"psa",ch:119,v:105},{book:"1co",ch:13,v:4},{book:"rom",ch:12,v:2},
  {book:"1pe",ch:5,v:7},{book:"jas",ch:1,v:5},{book:"mat",ch:6,v:33},{book:"isa",ch:41,v:10},
];
'''

anchor = "/* ══════════ NAV ══════════ */"
assert anchor in src
src = src.replace(anchor, JS + "\n" + anchor, 1)
open(PATH, "w").write(src)
print("bible layer added,", len(src))
