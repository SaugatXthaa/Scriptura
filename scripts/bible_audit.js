#!/usr/bin/env node
/* Audit every translation × probe chapters through the same code paths the app
   uses (helloao chaptered API, bible-api.com ranges, godlytalias NNRV JSON).
   Probes: Genesis 1 (OT start), Obadiah 1 (1-chapter minor prophet),
   Psalm 23, Malachi 4 (OT end), Matthew 1 (NT start), 3 John 1 (1-chapter NT),
   Revelation 22 (NT end). Writes JSON results. */
const https = require("https");

const HELLOAO = "https://bible.helloao.org/api";
const BIBLE_API = "https://bible-api.com";
const NNRV_URL = "https://raw.githubusercontent.com/godlytalias/Bible-Database/master/Nepali/bible.json";

const TRANSLATIONS = {
  ASV:{kind:"bibleapi",slug:"asv"}, BBE:{kind:"helloao",id:"eng_bbe"},
  BSB:{kind:"helloao",id:"BSB"}, DBY:{kind:"bibleapi",slug:"darby"},
  DRA:{kind:"helloao",id:"eng_dra"}, GNV:{kind:"helloao",id:"eng_gnv"},
  KJV:{kind:"bibleapi",slug:"kjv"}, LEB:{kind:"helloao",id:"eng_leb"},
  LSV:{kind:"helloao",id:"eng_lsv"}, NET:{kind:"helloao",id:"eng_net"},
  RV:{kind:"helloao",id:"eng_rv5"}, WEB:{kind:"helloao",id:"ENGWEBP"},
  YLT:{kind:"bibleapi",slug:"ylt"},
  NNRV:{kind:"nnrv"}, NPNCB:{kind:"helloao",id:"npi_ncb"}, NPIULB:{kind:"helloao",id:"npi_ulb"},
};
const BOOKS = [
  ["gen",1,"Genesis 1"],["oba",1,"Obadiah 1"],["psa",23,"Psalm 23"],
  ["mal",4,"Malachi 4"],["mat",1,"Matthew 1"],["3jn",1,"3 John 1"],["rev",22,"Revelation 22"],
];
const NAME = {gen:"genesis",oba:"obadiah",psa:"psalms",mal:"malachi",mat:"matthew","3jn":"3+john",rev:"revelation"};
const UPPER = {gen:"GEN",oba:"OBA",psa:"PSA",mal:"MAL",mat:"MAT","3jn":"3JN",rev:"REV"};

function get(url){ return new Promise((res,rej)=>{
  https.get(url,{headers:{"User-Agent":"scriptura-audit"}},r=>{
    let d=""; r.on("data",c=>d+=c); r.on("end",()=>res({code:r.statusCode, body:d}));
  }).on("error",rej);
});}

let nnrv=null;
async function countNNRV(bid,ch){
  if(!nnrv){
    const r=await get(NNRV_URL);
    nnrv = r.code===200 ? JSON.parse(r.body) : null;
    if(nnrv) process.stderr.write("NNRV json loaded: books="+nnrv.Book.length+"\n");
  }
  if(!nnrv||!nnrv.Book) return -1;
  const idx=["gen","exo","lev","num","deu","jos","jdg","rut","1sa","2sa","1ki","2ki","1ch","2ch","ezr","neh","est","job","psa","pro","ecc","sng","isa","jer","lam","ezk","dan","hos","jol","amo","oba","jon","mic","nam","hab","zep","hag","zec","mal","mat","mrk","luk","jhn","act","rom","1co","2co","gal","eph","php","col","1th","2th","1ti","2ti","tit","phm","heb","jas","1pe","2pe","1jn","2jn","3jn","jud","rev"].indexOf(bid);
  const book=nnrv.Book[idx];
  if(!book||!book.Chapter||!book.Chapter[ch-1]||!book.Chapter[ch-1].Verse) return 0;
  return book.Chapter[ch-1].Verse.length;
}

async function probe(transId, bid, ch){
  const t=TRANSLATIONS[transId];
  try{
    if(t.kind==="helloao"){
      const r=await get(`${HELLOAO}/${t.id}/${UPPER[bid]}/${ch}.json`);
      if(r.code!==200) return {ok:false, err:"HTTP "+r.code};
      const d=JSON.parse(r.body);
      const content=d?.chapter?.content||[];
      let n=0; for(const it of content) if(it?.type==="verse") n++;
      return {ok:n>0, verses:n};
    }
    if(t.kind==="bibleapi"){
      const r=await get(`${BIBLE_API}/${NAME[bid]}+${ch}:1-40?translation=${t.slug}`);
      if(r.code!==200) return {ok:false, err:"HTTP "+r.code};
      const d=JSON.parse(r.body);
      const vs=(d.verses||[]).filter(v=>Number(v.chapter)===ch);
      return {ok:vs.length>0, verses:vs.length};
    }
    if(t.kind==="nnrv"){
      const n=await countNNRV(bid,ch);
      return {ok:n>0, verses:n};
    }
  }catch(e){ return {ok:false, err:e.message.slice(0,60)}; }
  return {ok:false, err:"unknown kind"};
}

(async()=>{
  const out={generatedAt:new Date().toISOString(), translations:{}};
  const ids=Object.keys(TRANSLATIONS);
  for(const id of ids){
    out.translations[id]={};
    for(const [bid,ch,label] of BOOKS){
      out.translations[id][label]=await probe(id,bid,ch);
      process.stderr.write(`${id} ${label}: ${JSON.stringify(out.translations[id][label])}\n`);
    }
  }
  require("fs").writeFileSync("/home/z/my-project/scripts/bible_audit_result.json", JSON.stringify(out,null,2));
  // summary
  for(const id of ids){
    const ok=BOOKS.filter(([b,c,l])=>out.translations[id][l].ok).length;
    const missing=BOOKS.filter(([b,c,l])=>!out.translations[id][l].ok).map(([b,c,l])=>l).join(", ")||"none";
    console.log(`${id}: ${ok}/7 ok — missing: ${missing}`);
  }
})();
