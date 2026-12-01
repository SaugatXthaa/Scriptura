#!/usr/bin/env python3
"""SongLyricsView.jsx: replace the grid-based LyricLine with the word-anchor
renderer + chord-sheet merge (fixes chords bunching at line ends / wrong
positions, especially on wrapped romanized lines)."""
PATH = "/tmp/app5/scriptura/SongLyricsView.jsx"
src = open(PATH).read()

start = src.index("// Split a lyric line into an ordered sequence")
end = src.index("export default function SongLyricsView")
NEW = r'''// Split a lyric line into an ordered sequence of text pieces and [chord] markers.
function splitChordNodes(text) {
  const nodes = []; // { type: "text", text } | { type: "chord", chord }
  let buf = "";
  let i = 0;
  while (i < text.length) {
    if (text[i] === "[") {
      const end = text.indexOf("]", i);
      if (end !== -1) {
        if (buf) {
          nodes.push({ type: "text", text: buf });
          buf = "";
        }
        nodes.push({ type: "chord", chord: text.substring(i + 1, end) });
        i = end + 1;
        continue;
      }
    }
    buf += text[i];
    i++;
  }
  if (buf) nodes.push({ type: "text", text: buf });
  return nodes;
}

// Fold chord-only lines (the "chords above lyrics" two-line sheet format)
// into the text line that follows them, preserving their column offsets.
export function mergeChordSheetLines(lines) {
  const blocks = [];
  let pend = [];
  lines.forEach((raw) => {
    const nodes = splitChordNodes(raw);
    const txt = nodes.filter((n) => n.type === "text").map((n) => n.text).join("");
    if (!txt.trim()) {
      let idx = 0;
      nodes.forEach((n) => {
        if (n.type === "chord") {
          if (n.chord) { pend.push({ off: idx, ch: n.chord }); idx += n.chord.length + 2; }
        } else idx += n.text.length;
      });
      return;
    }
    blocks.push({ raw, pend: pend.slice() });
    pend = [];
  });
  if (pend.length) blocks.push({ raw: "", pend });
  return blocks;
}

// ─── Chord-aware lyric line — word-anchored chords ───────────────────────────
// Every [chord] marker snaps to the word at/after its character offset and the
// chord renders inside an inline anchor that rides absolutely above that word.
// The lyric text flows and wraps exactly like plain text, so chords are always
// above their own syllable — in Devanagari and romanized alike. A cluster of
// trailing chords (no word after them) spreads evenly across the line, like
// the reference app; a single trailing chord rides above the last word.
function LyricLine({ text, preChords = [], fontSize, isNepaliScript, transpose, showChords }) {
  const nodes = useMemo(() => splitChordNodes(text || ""), [text]);
  const built = useMemo(() => {
    // strip markers to plain text, keeping each chord's char offset
    let stripped = "";
    const marks = [];
    nodes.forEach((n) => {
      if (n.type === "chord") { if (n.chord) marks.push({ off: stripped.length, ch: n.chord }); }
      else stripped += n.text;
    });
    (preChords || []).forEach((pc) => marks.push({ off: pc.off, ch: pc.ch }));
    marks.sort((a, b) => a.off - b.off);

    const words = [];
    const re = /\S+/g;
    let m;
    while ((m = re.exec(stripped)) !== null) {
      words.push({ start: m.index, end: m.index + m[0].length, text: m[0], chords: [] });
    }
    const hasWords = words.length > 0;
    const trail = [];
    let lastCh = null;
    marks.forEach((ic) => {
      if (hasWords && ic.off > words[words.length - 1].end) { trail.push(ic.ch); return; }
      let w = hasWords
        ? words.find((x) => ic.off >= x.start && ic.off < x.end)
          || words.find((x) => x.start >= ic.off)
          || words[words.length - 1]
        : null;
      if (!w) { trail.push(ic.ch); return; }
      if (w.chords.includes(ic.ch)) return;
      if (ic.ch === lastCh) return; // avoid the same chord twice in a row
      w.chords.push(ic.ch);
      lastCh = ic.ch;
    });
    return { stripped, words, trail, hasWords };
  }, [nodes, preChords]);

  const chordFont = Math.max(11, fontSize - 4);
  const chordStyle = {
    position: "absolute",
    bottom: "calc(100% - 0.18em)",
    left: "-0.12em",
    display: "flex",
    gap: "0.45em",
    fontSize: `${chordFont}px`,
    lineHeight: 1.25,
    fontWeight: 600,
    whiteSpace: "nowrap",
    pointerEvents: "none",
  };
  const anchorStyle = { position: "relative" };
  const lineStyle = {
    position: "relative",
    marginBottom: 14,
    fontSize: `${fontSize}px`,
    lineHeight: `${(fontSize * 2.02).toFixed(1)}px`,
    whiteSpace: "pre-wrap",
    overflowWrap: "anywhere",
  };

  if (!showChords) {
    return <p style={lineStyle}>{text || "\u00A0"}</p>;
  }
  if (!built.hasWords) {
    // chord-only row (a trailing sheet line at the end of a song)
    return (
      <div style={{ ...lineStyle, display: "flex", alignItems: "flex-end", gap: "0.7em", height: `${chordFont * 1.7}px`, color: "var(--green-500, #22c55e)" }}>
        {built.trail.map((ch, i) => (
          <span key={i} style={{ fontSize: `${chordFont}px`, fontWeight: 600, lineHeight: 1.25 }}>
            {transposeChord(ch, transpose) || ch}
          </span>
        ))}
      </div>
    );
  }
  const children = [];
  let pos = 0;
  built.words.forEach((w, wi) => {
    const gap = built.stripped.slice(pos, w.start);
    if (gap) children.push(<span key={`g${wi}`}>{gap}</span>);
    pos = w.end;
    if (w.chords.length) {
      children.push(
        <span key={`w${wi}`} style={anchorStyle}>
          <span style={chordStyle} className="text-green-600 font-semibold">
            {w.chords.map((ch, j) => (
              <span key={j}>{transposeChord(ch, transpose) || ch}</span>
            ))}
          </span>
          {w.text}
        </span>
      );
    } else {
      children.push(<span key={`w${wi}`}>{w.text}</span>);
    }
  });
  const tailTxt = built.stripped.slice(pos);
  if (tailTxt) children.push(<span key="tail">{tailTxt}</span>);
  if (built.trail.length > 1) {
    children.push(
      <span key="trail" style={{ position: "absolute", top: "0.08em", left: "2.5%", right: "2.5%", display: "flex", justifyContent: "space-around", gap: "0.5em", pointerEvents: "none" }} className="text-green-600 font-semibold">
        {built.trail.map((ch, i) => (
          <span key={i} style={{ fontSize: `${chordFont}px`, lineHeight: 1.25 }}>{transposeChord(ch, transpose) || ch}</span>
        ))}
      </span>
    );
  } else if (built.trail.length === 1) {
    // a lone trailing chord rides above the last word
    const last = built.words[built.words.length - 1];
    const already = last.chords.includes(built.trail[0]);
    if (!already) {
      const lastIdx = children.length - 1 - (tailTxt ? 1 : 0);
      children.splice(lastIdx, 0,
        <span key="trail1" style={anchorStyle}>
          <span style={chordStyle} className="text-green-600 font-semibold">{transposeChord(built.trail[0], transpose) || built.trail[0]}</span>
          {last.text}
        </span>
      );
    }
  }
  return <div style={lineStyle}>{children}</div>;
}

'''
src = src[:start] + NEW + src[end:]

# update the line mapping: fold chord-only lines first, pass preChords
old_map = '''          {/* Lyrics lines */}
          {lyrics.split("\\n").map((line, idx) => (
            <div key={idx}>
              {renderLine(line, `l${idx}`)}
            </div>
          ))}'''
assert old_map in src, "line map not found"
new_map = '''          {/* Lyrics lines — chord-only sheet lines fold into the next text line */}
          {mergeChordSheetLines(lyrics.split("\\n")).map((block, idx) => (
            <LyricLine
              key={idx}
              text={block.raw}
              preChords={block.pend}
              fontSize={fontSize}
              isNepaliScript={isNepaliScript}
              transpose={transpose}
              showChords={showChords}
            />
          ))}'''
src = src.replace(old_map, new_map)

# renderLine helper no longer used
old_render = '''  const renderLine = (text, key) => (
    <LyricLine
      text={text}
      key={key}
      fontSize={fontSize}
      isNepaliScript={isNepaliScript}
      transpose={transpose}
      showChords={showChords}
    />
  );

'''
assert old_render in src
src = src.replace(old_render, "")

open(PATH, "w").write(src)
print("SongLyricsView.jsx rewritten,", len(src))
