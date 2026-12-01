#!/usr/bin/env python3
"""Replace headstockSVG() in the mobile app with a per-instrument dispatch
matching the reference headstock images (acoustic 6, electric 7, black 12,
jazz bass 4, modern bass 5, ukulele, violin/cello, mandolin, banjo)."""
import re

PATH = "/home/z/my-project/download/scriptura-mobile/index.html"
src = open(PATH).read()

NEW = r'''function headstockSVG(){
  const head = TUNER_INSTR[T.inst].head;
  const builders = {
    acoustic: hsAcoustic, electric7: hsElectric7, black12: hsBlack12,
    jbass: hsJbass, modern5: hsModern5, ukulele: hsUkulele,
    violin: hsViolin, mandolin: hsMandolin, banjo: hsBanjo
  };
  return (builders[head] || hsAcoustic)();
}
/* shared SVG defs: chrome + wood gradients */
function hsDefs(extra){
  return `<defs>
    <linearGradient id="woodG" x1="0" y1="0" x2="1" y2="0">
      <stop offset="0" stop-color="#552c13"/><stop offset=".16" stop-color="#8a4d26"/>
      <stop offset=".5" stop-color="#b2693a"/><stop offset=".84" stop-color="#8a4d26"/>
      <stop offset="1" stop-color="#552c13"/>
    </linearGradient>
    <linearGradient id="mapleG" x1="0" y1="0" x2="1" y2="0">
      <stop offset="0" stop-color="#d9a968"/><stop offset=".3" stop-color="#efcd9a"/>
      <stop offset=".55" stop-color="#f3d8a9"/><stop offset=".8" stop-color="#e2b87b"/>
      <stop offset="1" stop-color="#c99452"/>
    </linearGradient>
    <linearGradient id="mahoG" x1="0" y1="0" x2="1" y2="0">
      <stop offset="0" stop-color="#a86a32"/><stop offset=".3" stop-color="#c98a4b"/>
      <stop offset=".55" stop-color="#d99b57"/><stop offset=".8" stop-color="#c08140"/>
      <stop offset="1" stop-color="#95591f"/>
    </linearGradient>
    <linearGradient id="blackG" x1="0" y1="0" x2="1" y2="1">
      <stop offset="0" stop-color="#3a3f44"/><stop offset=".45" stop-color="#17191c"/>
      <stop offset="1" stop-color="#0c0d0f"/>
    </linearGradient>
    <linearGradient id="chromeG" x1="0" y1="0" x2="0" y2="1">
      <stop offset="0" stop-color="#f6f9fc"/><stop offset=".35" stop-color="#d5dde4"/>
      <stop offset=".55" stop-color="#9aa5ae"/><stop offset=".75" stop-color="#cfd7dd"/>
      <stop offset="1" stop-color="#7e8890"/>
    </linearGradient>
    <linearGradient id="chromeG2" x1="0" y1="0" x2="1" y2="0">
      <stop offset="0" stop-color="#eef2f6"/><stop offset=".5" stop-color="#b6bfc7"/>
      <stop offset="1" stop-color="#8f99a2"/>
    </linearGradient>
    <radialGradient id="postG" cx=".35" cy=".3" r="1">
      <stop offset="0" stop-color="#f2f6fa"/><stop offset=".5" stop-color="#aeb8c0"/>
      <stop offset="1" stop-color="#6f7880"/>
    </radialGradient>
    <linearGradient id="darkBtnG" x1="0" y1="0" x2="0" y2="1">
      <stop offset="0" stop-color="#5a5f64"/><stop offset=".45" stop-color="#26282b"/>
      <stop offset=".75" stop-color="#101112"/><stop offset="1" stop-color="#3c4043"/>
    </linearGradient>
    ${extra||""}
  </defs>`;
}
/* chrome oval machine head + face post; data-idx links the peg to a string */
function pegGroup(side, x, y, idx, kind){
  const btn = kind==="dome"
    ? `<ellipse cx="${x-side*14}" cy="${y}" rx="17" ry="14" fill="url(#chromeG)" stroke="#5f686f" stroke-width="1.2"/>`
    : kind==="dark"
    ? `<rect x="${x - (side>0? 0 : 50)}" y="${y-15}" width="50" height="30" rx="13" fill="url(#darkBtnG)" stroke="#43474b" stroke-width="1.2" transform="rotate(${side>0?8:-8} ${x} ${y})"/>`
    : kind==="clover"
    ? `<path d="M${x-side*46},${y} c0,-9 7,-14 14,-14 c6,0 10,3 12,7 l${-side*0},0 c${side*10},-1 ${side*16},4 ${side*16},7 c0,${side*7} -6,12 -14,12 c-5,0 -9,-2 -12,-6 l0,0 c-7,-1 -12,-6 -12,-14 z" fill="url(#chromeG)" stroke="#5f686f" stroke-width="1.2"/>`
    : `<rect x="${x - (side>0? 0 : 52)}" y="${y-15}" width="52" height="30" rx="14" fill="url(#chromeG)" stroke="#5f686f" stroke-width="1.4" transform="rotate(${side>0?7:-7} ${x} ${y})"/>
       <circle cx="${x - side*44}" cy="${y}" r="3.6" fill="#525b62"/>`;
  const post = kind==="hex"
    ? `<circle cx="${x}" cy="${y}" r="13" fill="#d8dde2" stroke="#8b949c" stroke-width="1.4"/>
       <polygon points="${hexPts(x,y,9)}" fill="url(#postG)" stroke="#4c545b" stroke-width="1.4"/>
       <circle cx="${x}" cy="${y}" r="4.4" fill="#22262a"/>`
    : kind==="ball"
    ? `<circle cx="${x}" cy="${y}" r="10" fill="url(#postG)" stroke="#4c545b" stroke-width="1.4"/>
       <rect x="${x-6}" y="${y-1.4}" width="12" height="2.8" rx="1.4" fill="#3a4147"/>`
    : `<circle cx="${x}" cy="${y}" r="7.4" fill="url(#postG)" stroke="#4c545b" stroke-width="1.3"/>
       <line x1="${x-4.4}" y1="${y-2.6}" x2="${x+4.4}" y2="${y-2.6}" stroke="#3a4147" stroke-width="1.5"/>`;
  return `<g data-idx="${idx}" style="cursor:pointer">${btn}${post}</g>`;
}
function hexPts(cx,cy,r){
  let p=[];
  for(let k=0;k<6;k++){ const a=Math.PI/6+k*Math.PI/3; p.push((cx+r*Math.cos(a)).toFixed(1)+","+(cy+r*Math.sin(a)).toFixed(1)); }
  return p.join(" ");
}
function fretboard(bl, br, nutY, H, dark, dots){
  let s = `<rect x="${bl}" y="${nutY}" width="${br-bl}" height="${H-nutY}" fill="${dark?"#2e1c10":"#33200f"}"/>`;
  const fy = H-nutY;
  for(let k=1;k<=3;k++){
    const y = nutY + fy*k/3.2;
    s += `<line x1="${bl}" y1="${y}" x2="${br}" y2="${y}" stroke="#c9ccd1" stroke-width="2.6" opacity=".85"/>`;
  }
  if(dots){
    const cxm = (bl+br)/2;
    for(const f of [0.45, 0.62]) s += `<circle cx="${cxm}" cy="${nutY+fy*f}" r="4" fill="#d8d4c8" opacity=".8"/>`;
  }
  return s;
}
function nut(bl, br, nutY){
  return `<rect x="${bl-3}" y="${nutY-8}" width="${br-bl+6}" height="8" rx="2.5" fill="#f2ead8" stroke="#c9bfa6" stroke-width=".8"/>`;
}
/* strings from a peg post to the nut (V fan), plus the fretboard section */
function stringsFan(n, posts, nutY, H, opts){
  const o = opts||{};
  const strGap = o.strGap || (n>6 ? 7 : n>4 ? 9 : 8.4);
  const cx = 160, bl = o.bl, br = o.br;
  let s = "";
  for(let i=0;i<n;i++){
    const nx = cx - ((n-1)*strGap)/2 + i*strGap;
    const p = posts[i];
    if(!p) continue;
    const wdt = o.wound && i < o.wound ? 1.9 - i*.1 : 1.5 - i*.14;
    const wound = o.wound && i < o.wound;
    s += `<path d="M${p.x},${p.y} Q${(p.x+nx)/2 + (nx-p.x)*.2},${(p.y+nutY)/2} ${nx},${nutY}" stroke="${wound?"#c9ced4":"#dde3e8"}" stroke-width="${Math.max(.7,wdt*.9).toFixed(2)}" fill="none" opacity=".95"${wound?` stroke-dasharray="2.2 1.1"`:""}/>`;
    s += `<line x1="${nx}" y1="${nutY}" x2="${nx}" y2="${H}" stroke="#dde3e8" stroke-width="${Math.max(.9,wdt).toFixed(2)}"${wound?` stroke-dasharray="2.6 1.3"`:""}/>`;
  }
  return s;
}
const WOUND = {acoustic:3, electric7:4, black12:0, jbass:4, modern5:5, ukulele:0, violin:0, mandolin:0, banjo:3};

/* ── acoustic 6-string (crown top, cream binding) ── */
function hsAcoustic(){
  const H=380, cx=160, botW=50, shW=96, nutY=H-58, topY=46;
  const bl=cx-botW/2, br=cx+botW/2, sl=cx-shW/2, sr=cx+shW/2;
  const pegYs=[100,172,244];
  let s = `<svg viewBox="0 0 320 ${H}" style="width:min(64vw,272px);display:block">` + hsDefs();
  s += fretboard(bl, br, nutY, H, false, true);
  s += `<path d="M${bl},${nutY} L${bl},${nutY-8}
      C${bl-2},${nutY-66} ${sl+10},${nutY-122} ${sl},${nutY-174}
      C${sl-3},${118} ${sl+4},${topY+12} ${cx-28},${topY+7}
      C${cx-13},${topY+4} ${cx-7},${topY+7} ${cx},${topY+8}
      C${cx+7},${topY+7} ${cx+13},${topY+4} ${cx+28},${topY+7}
      C${sr-4},${topY+12} ${sr+3},${118} ${sr},${nutY-174}
      C${sr-10},${nutY-122} ${br+2},${nutY-66} ${br},${nutY-8}
      L${br},${nutY} Z" fill="url(#woodG)" stroke="#efe3cd" stroke-width="2.6"/>`;
  for(const [dx1,dy1,dx2] of [[-18,64,-14],[-8,58,-10],[6,62,9],[16,66,13],[26,70,24]]){
    s += `<path d="M${cx+dx1},${topY+dy1} C${cx+dx1-4},${topY+dy1+70} ${cx+dx2+4},${nutY-110} ${cx+dx2},${nutY-20}" stroke="rgba(58,25,8,.28)" stroke-width="1.3" fill="none"/>`;
  }
  s += `<path d="M${cx},${nutY-118} C${cx+17},${nutY-98} ${cx+16},${nutY-42} ${cx},${nutY-22} C${cx-16},${nutY-42} ${cx-17},${nutY-98} ${cx},${nutY-118} Z" fill="#1b1108" stroke="rgba(255,255,255,.16)" stroke-width="1.2"/>`;
  s += `<circle cx="${cx}" cy="${nutY-102}" r="3.6" fill="#c8cfd6"/><circle cx="${cx}" cy="${nutY-36}" r="3.6" fill="#c8cfd6"/>`;
  s += nut(bl, br, nutY);
  const posts = [];
  const L = {pills:TUNER_INSTR.guitar6.pills.left}, R = {pills:TUNER_INSTR.guitar6.pills.right};
  L.pills.forEach((si,j)=>{ posts[si] = {x:cx-33, y:pegYs[j]}; });
  R.pills.forEach((si,j)=>{ posts[si] = {x:cx+33, y:pegYs[j]}; });
  L.pills.forEach((si,j)=>{ s += pegGroup(-1, cx-33, pegYs[j], si, "oval"); });
  R.pills.forEach((si,j)=>{ s += pegGroup(1, cx+33, pegYs[j], si, "oval"); });
  s += stringsFan(6, posts, nutY, H, {wound:3, strGap:8.4, bl, br});
  return s+"</svg>";
}
/* ── electric 7-string (black asymmetric, IMG_5852) ── */
function hsElectric7(){
  const H=390, cx=160, botW=54, nutY=H-62, topY=60;
  const bl=cx-botW/2, br=cx+botW/2;
  const pegYsL=[128,186,246,306], pegYsR=[142,204,266];
  let s = `<svg viewBox="0 0 320 ${H}" style="width:min(64vw,272px);display:block">` + hsDefs();
  s += fretboard(bl, br, nutY, H, true, false);
  s += `<path d="M${bl},${nutY} L${bl},${nutY-10}
      C${bl-3},${nutY-70} ${bl+2},${170} ${cx-52},${topY+38}
      L${cx-30},${topY+4} L${cx+16},${topY}
      C${cx+40},${topY+2} ${br-2},${120} ${br},${nutY-70}
      L${br},${nutY} Z" fill="url(#blackG)" stroke="#e8eaec" stroke-width="2"/>`;
  s += `<path d="M${cx-44},${topY+34} L${cx-26},${topY+12} L${cx+12},${topY+8}" stroke="rgba(255,255,255,.5)" stroke-width="1" fill="none"/>`;
  s += `<polygon points="${cx-8},${nutY-58} ${cx+26},${nutY-34} ${cx+10},${nutY-8} ${cx-20},${nutY-16}" fill="#0a0b0c" opacity=".8"/>`;
  s += nut(bl, br, nutY);
  const posts = {};
  TUNER_INSTR.guitar7.pills.left.forEach((si,j)=>{ posts[si]={x:cx-24, y:pegYsL[j]}; });
  TUNER_INSTR.guitar7.pills.right.forEach((si,j)=>{ posts[si]={x:cx+26, y:pegYsR[j]}; });
  TUNER_INSTR.guitar7.pills.left.forEach((si,j)=>{ s += pegGroup(-1, cx-24, pegYsL[j], si, "dark"); });
  TUNER_INSTR.guitar7.pills.right.forEach((si,j)=>{ s += pegGroup(1, cx+26, pegYsR[j], si, "dark"); });
  const postArr = []; for(let i=0;i<7;i++) postArr.push(posts[i]);
  s += stringsFan(7, postArr, nutY, H, {wound:4, strGap:7, bl, br});
  return s+"</svg>";
}
/* ── 12-string (black rounded 6+6, IMG_5853) ── */
function hsBlack12(){
  const H=400, cx=160, botW=56, shW=100, nutY=H-62, topY=54;
  const bl=cx-botW/2, br=cx+botW/2, sl=cx-shW/2, sr=cx+shW/2;
  const pegYsL=[120,158,196,234,272,310], pegYsR=pegYsL;
  let s = `<svg viewBox="0 0 320 ${H}" style="width:min(64vw,272px);display:block">` + hsDefs();
  s += fretboard(bl, br, nutY, H, true, false);
  s += `<path d="M${bl},${nutY} L${bl},${nutY-10}
      C${bl-2},${nutY-70} ${sl+8},${nutY-140} ${sl},${nutY-210}
      C${sl-2},${110} ${sl+6},${topY+10} ${cx-34},${topY+6}
      C${cx-14},${topY+3} ${cx+14},${topY+3} ${cx+34},${topY+6}
      C${sr-6},${topY+10} ${sr+2},${110} ${sr},${nutY-210}
      C${sr-8},${nutY-140} ${br+2},${nutY-70} ${br},${nutY-10}
      L${br},${nutY} Z" fill="url(#blackG)" stroke="#e8eaec" stroke-width="2"/>`;
  s += `<path d="M${cx-30},${nutY-96} C${cx+14},${nutY-76} ${cx+12},${nutY-30} ${cx},${nutY-16} C${cx-12},${nutY-30} ${cx-14},${nutY-76} ${cx-30},${nutY-96} Z" fill="#101112" opacity=".85"/>`;
  s += `<circle cx="${cx-8}" cy="${nutY-84}" r="3" fill="#c8cfd6"/><circle cx="${cx-8}" cy="${nutY-24}" r="3" fill="#c8cfd6"/>`;
  s += nut(bl, br, nutY);
  const posts = {};
  TUNER_INSTR.guitar12.pills.left.forEach((si,j)=>{ posts[si]={x:cx-24, y:pegYsL[j]}; });
  TUNER_INSTR.guitar12.pills.right.forEach((si,j)=>{ posts[si]={x:cx+24, y:pegYsR[j]}; });
  TUNER_INSTR.guitar12.pills.left.forEach((si,j)=>{ s += pegGroup(-1, cx-24, pegYsL[j], si, "dark"); });
  TUNER_INSTR.guitar12.pills.right.forEach((si,j)=>{ s += pegGroup(1, cx+24, pegYsR[j], si, "dark"); });
  const postArr = []; for(let i=0;i<12;i++) postArr.push(posts[i]);
  s += stringsFan(12, postArr, nutY, H, {wound:0, strGap:4.6, bl, br});
  return s+"</svg>";
}
/* ── jazz bass 4-string (all tuners left, IMG_5851) ── */
function hsJbass(){
  const H=380, cx=160, botW=52, nutY=H-64, topY=58;
  const bl=cx-botW/2, br=cx+botW/2;
  const pegYs=[96,160,224,288];
  let s = `<svg viewBox="0 0 320 ${H}" style="width:min(64vw,272px);display:block">` + hsDefs();
  s += fretboard(bl, br, nutY, H, true, true);
  s += `<path d="M${bl},${nutY} L${bl},${nutY-12}
      C${bl-4},${nutY-80} ${bl-2},${190} ${cx-40},${topY+66}
      C${cx-42},${topY+30} ${cx-34},${topY+8} ${cx-10},${topY+2}
      C${cx+16},${topY-4} ${cx+34},${topY+10} ${cx+38},${topY+40}
      C${cx+40},${topY+66} ${br-6},${130} ${br},${nutY-72}
      L${br},${nutY} Z" fill="url(#mapleG)" stroke="#8a6a3f" stroke-width="1.6"/>`;
  /* string guide bar */
  s += `<rect x="${cx-24}" y="${nutY-118}" width="52" height="13" rx="3" fill="#c3cad1" stroke="#6f7880" stroke-width="1.2"/>`;
  s += `<circle cx="${cx-14}" cy="${nutY-111.5}" r="3.2" fill="#525b62"/><circle cx="${cx+14}" cy="${nutY-111.5}" r="3.2" fill="#525b62"/>`;
  s += nut(bl, br, nutY);
  const posts = {};
  TUNER_INSTR.bass4.pills.left.forEach((si,j)=>{ posts[si]={x:cx-30, y:pegYs[j]}; });
  TUNER_INSTR.bass4.pills.left.forEach((si,j)=>{ s += pegGroup(-1, cx-30, pegYs[j], si, "clover"); });
  const postArr = []; for(let i=0;i<4;i++) postArr.push(posts[i]);
  s += stringsFan(4, postArr, nutY, H, {wound:4, strGap:10, bl, br});
  return s+"</svg>";
}
/* ── modern bass 5-string (3L+2R maple, IMG_5854) ── */
function hsModern5(){
  const H=390, cx=160, botW=56, nutY=H-64, topY=54;
  const bl=cx-botW/2, br=cx+botW/2;
  const pegYsL=[110,190,270], pegYsR=[150,230];
  let s = `<svg viewBox="0 0 320 ${H}" style="width:min(64vw,272px);display:block">` + hsDefs();
  s += fretboard(bl, br, nutY, H, true, false);
  s += `<path d="M${bl},${nutY} L${bl},${nutY-12}
      C${bl-3},${nutY-80} ${bl-1},${205} ${cx-36},${topY+74}
      C${cx-38},${topY+36} ${cx-26},${topY+10} ${cx-2},${topY+4}
      C${cx+22},${topY+8} ${cx+30},${topY+34} ${cx+28},${topY+70}
      C${cx+26},${topY+96} ${br-4},${150} ${br},${nutY-76}
      L${br},${nutY} Z" fill="url(#mapleG)" stroke="#8a6a3f" stroke-width="1.6"/>`;
  s += `<circle cx="${cx}" cy="${nutY-64}" r="17" fill="#1a1b1d" opacity=".9"/>`;
  s += `<circle cx="${cx-6}" cy="${nutY-70}" r="2.6" fill="#c8cfd6"/><circle cx="${cx+6}" cy="${nutY-58}" r="2.6" fill="#c8cfd6"/>`;
  s += nut(bl, br, nutY);
  const posts = {};
  TUNER_INSTR.bass5.pills.left.forEach((si,j)=>{ posts[si]={x:cx-30, y:pegYsL[j]}; });
  TUNER_INSTR.bass5.pills.right.forEach((si,j)=>{ posts[si]={x:cx+30, y:pegYsR[j]}; });
  TUNER_INSTR.bass5.pills.left.forEach((si,j)=>{ s += pegGroup(-1, cx-30, pegYsL[j], si, "dome"); });
  TUNER_INSTR.bass5.pills.right.forEach((si,j)=>{ s += pegGroup(1, cx+30, pegYsR[j], si, "dome"); });
  const postArr = []; for(let i=0;i<5;i++) postArr.push(posts[i]);
  s += stringsFan(5, postArr, nutY, H, {wound:5, strGap:9, bl, br});
  return s+"</svg>";
}
/* ── ukulele (mahogany 2+2, IMG_5850) ── */
function hsUkulele(){
  const H=340, cx=160, botW=44, shW=76, nutY=H-60, topY=48;
  const bl=cx-botW/2, br=cx+botW/2, sl=cx-shW/2, sr=cx+shW/2;
  const pegYs=[108,196];
  let s = `<svg viewBox="0 0 320 ${H}" style="width:min(64vw,272px);display:block">` + hsDefs();
  s += fretboard(bl, br, nutY, H, true, false);
  s += `<path d="M${bl},${nutY} L${bl},${nutY-8}
      C${bl-2},${nutY-64} ${sl+6},${nutY-128} ${sl},${nutY-180}
      C${sl-2},${104} ${sl+5},${topY+10} ${cx-26},${topY+6}
      C${cx-10},${topY+3} ${cx+10},${topY+3} ${cx+26},${topY+6}
      C${sr-5},${topY+10} ${sr+2},${104} ${sr},${nutY-180}
      C${sr-6},${nutY-128} ${br+2},${nutY-64} ${br},${nutY-8}
      L${br},${nutY} Z" fill="url(#mahoG)" stroke="#7d4f22" stroke-width="1.6"/>`;
  for(const [dx1,dx2] of [[-12,-9],[0,-3],[10,7]]){
    s += `<path d="M${cx+dx1},${topY+40} C${cx+dx1-2},${topY+110} ${cx+dx2+2},${nutY-90} ${cx+dx2},${nutY-24}" stroke="rgba(80,40,10,.3)" stroke-width="1.1" fill="none"/>`;
  }
  s += nut(bl, br, nutY);
  const posts = {};
  TUNER_INSTR.uke.pills.left.forEach((si,j)=>{ posts[si]={x:cx-22, y:pegYs[j]}; });
  TUNER_INSTR.uke.pills.right.forEach((si,j)=>{ posts[si]={x:cx+22, y:pegYs[j]}; });
  TUNER_INSTR.uke.pills.left.forEach((si,j)=>{ s += pegGroup(-1, cx-22, pegYs[j], si, "oval"); });
  TUNER_INSTR.uke.pills.right.forEach((si,j)=>{ s += pegGroup(1, cx+22, pegYs[j], si, "oval"); });
  const postArr = []; for(let i=0;i<4;i++) postArr.push(posts[i]);
  s += stringsFan(4, postArr, nutY, H, {wound:0, strGap:8.6, bl, br});
  return s+"</svg>";
}
/* ── violin / cello pegbox with scroll ── */
function hsViolin(){
  const H=330, cx=160, botW=34, nutY=H-56;
  const bl=cx-botW/2, br=cx+botW/2;
  const pegYsL=[96,168], pegYsR=[132,204];
  let s = `<svg viewBox="0 0 320 ${H}" style="width:min(58vw,240px);display:block">` + hsDefs();
  s += fretboard(bl, br, nutY, H, true, false);
  s += `<path d="M${bl},${nutY} L${bl},${nutY-10}
      C${bl-2},${nutY-70} ${bl-2},${120} ${cx-16},${topY+40}
      C${cx-14},${topY+18} ${cx-6},${topY+6} ${cx},${topY+6}
      C${cx+6},${topY+6} ${cx+14},${topY+18} ${cx+16},${topY+40}
      C${cx+2},${120} ${br+2},${nutY-70} ${br},${nutY-10}
      L${br},${nutY} Z" fill="#4a2c14" stroke="#2e1a0a" stroke-width="1.6"/>`;
  s += `<circle cx="${cx}" cy="${topY+10}" r="12" fill="#5a3a1e" stroke="#2e1a0a" stroke-width="1.4"/>`;
  TUNER_INSTR[T.inst].pills.left.forEach((si,j)=>{ s += pegGroup(-1, bl-14, pegYsL[j], si, "ball"); });
  TUNER_INSTR[T.inst].pills.right.forEach((si,j)=>{ s += pegGroup(1, br+14, pegYsR[j], si, "ball"); });
  const posts = {};
  TUNER_INSTR[T.inst].pills.left.forEach((si,j)=>{ posts[si]={x:cx-10, y:pegYsL[j]}; });
  TUNER_INSTR[T.inst].pills.right.forEach((si,j)=>{ posts[si]={x:cx+10, y:pegYsR[j]}; });
  s += nut(bl, br, nutY);
  const postArr = []; for(let i=0;i<4;i++) postArr.push(posts[i]);
  s += stringsFan(4, postArr, nutY, H, {wound:0, strGap:7.2, bl, br});
  return s+"</svg>";
}
/* ── mandolin (teardrop pegbox, 4 double courses) ── */
function hsMandolin(){
  const H=330, cx=160, botW=36, nutY=H-56;
  const bl=cx-botW/2, br=cx+botW/2;
  const pegYsL=[92,150], pegYsR=[92,150];
  let s = `<svg viewBox="0 0 320 ${H}" style="width:min(58vw,240px);display:block">` + hsDefs();
  s += fretboard(bl, br, nutY, H, true, false);
  s += `<path d="M${bl},${nutY} L${bl},${nutY-10}
      C${bl-3},${nutY-72} ${bl+2},${128} ${cx-18},${topY+34}
      C${cx-8},${topY+8} ${cx+8},${topY+8} ${cx+18},${topY+34}
      C${br-2},${128} ${br+3},${nutY-72} ${br},${nutY-10}
      L${br},${nutY} Z" fill="#1b1d1f" stroke="#3c4043" stroke-width="1.6"/>`;
  s += nut(bl, br, nutY);
  const posts = {};
  TUNER_INSTR.mandolin.pills.left.forEach((si,j)=>{ posts[si]={x:cx-9, y:pegYsL[j]}; });
  TUNER_INSTR.mandolin.pills.right.forEach((si,j)=>{ posts[si]={x:cx+9, y:pegYsR[j]}; });
  TUNER_INSTR.mandolin.pills.left.forEach((si,j)=>{ s += pegGroup(-1, bl-14, pegYsL[j], si, "ball"); });
  TUNER_INSTR.mandolin.pills.right.forEach((si,j)=>{ s += pegGroup(1, br+14, pegYsR[j], si, "ball"); });
  /* 4 courses drawn as doubled thin strings */
  let fan = "";
  for(let i=0;i<4;i++){
    const p = posts[i], nx = cx - 13.5 + i*9;
    if(!p) continue;
    for(const off of [-1.6, 1.6]){
      fan += `<path d="M${p.x},${p.y} Q${(p.x+nx)/2},${(p.y+nutY)/2} ${nx+off},${nutY}" stroke="#dde3e8" stroke-width="1" fill="none" opacity=".95"/>`;
      fan += `<line x1="${nx+off}" y1="${nutY}" x2="${nx+off}" y2="${H}" stroke="#dde3e8" stroke-width="1"/>`;
    }
  }
  s += fan;
  return s+"</svg>";
}
/* ── banjo pegbox (4 left + thumb, IMG-style) ── */
function hsBanjo(){
  const H=330, cx=160, botW=36, nutY=H-56;
  const bl=cx-botW/2, br=cx+botW/2;
  const pegYsL=[100,146,192,238], pegYsR=[88];
  let s = `<svg viewBox="0 0 320 ${H}" style="width:min(58vw,240px);display:block">` + hsDefs();
  s += fretboard(bl, br, nutY, H, true, false);
  s += `<path d="M${bl},${nutY} L${bl},${nutY-10}
      C${bl-3},${nutY-70} ${bl-1},${160} ${cx-14},${topY+40}
      C${cx-10},${topY+14} ${cx-2},${topY+6} ${cx+10},${topY+10}
      C${br-4},${topY+16} ${br+2},${150} ${br},${nutY-70}
      L${br},${nutY} Z" fill="url(#mapleG)" stroke="#8a6a3f" stroke-width="1.6"/>`;
  s += nut(bl, br, nutY);
  const posts = {};
  TUNER_INSTR.banjo.pills.left.forEach((si,j)=>{ posts[si]={x:cx-9, y:pegYsL[j]}; });
  TUNER_INSTR.banjo.pills.right.forEach((si,j)=>{ posts[si]={x:cx+9, y:pegYsR[j]}; });
  TUNER_INSTR.banjo.pills.left.forEach((si,j)=>{ s += pegGroup(-1, bl-14, pegYsL[j], si, "oval"); });
  TUNER_INSTR.banjo.pills.right.forEach((si,j)=>{ s += pegGroup(1, br+14, pegYsR[j], si, "ball"); });
  const postArr = []; for(let i=0;i<5;i++) postArr.push(posts[i]);
  s += stringsFan(5, postArr, nutY, H, {wound:3, strGap:7.6, bl, br});
  return s+"</svg>";
}'''

pat = re.compile(r"function headstockSVG\(\)\{.*?\n\}\nfunction pianoStripSVG", re.S)
assert pat.search(src), "headstockSVG block not found"
src = pat.sub(lambda m: NEW + "\nfunction pianoStripSVG", src, count=1)
open(PATH, "w").write(src)
print("headstockSVG replaced, new size:", len(src))
