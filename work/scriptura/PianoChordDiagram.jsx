import { normalizeNote, PIANO_WHITE_KEYS, PIANO_BLACK_AFTER } from "@/lib/chordData";

// Renders a 2-octave piano keyboard (C3–B4) with chord notes highlighted.
// chord.notes: array of note names using sharp notation, e.g. ["C","E","G"]
export default function PianoChordDiagram({ chord }) {
  if (!chord || !chord.notes) return null;

  // Normalize all chord notes to sharp notation
  const chordNotes = new Set(chord.notes.map(normalizeNote));

  const keyW = 16;
  const whiteKeyH = 72;
  const blackKeyH = 45;
  const octaves = 2;
  const totalWhite = PIANO_WHITE_KEYS.length * octaves;
  const w = totalWhite * keyW;
  const h = whiteKeyH + 16;

  // Build white keys
  const whiteKeys = [];
  for (let oct = 3; oct <= 4; oct++) {
    PIANO_WHITE_KEYS.forEach((note, i) => {
      const idx = (oct - 3) * PIANO_WHITE_KEYS.length + i;
      const x = idx * keyW;
      const noteName = note; // white keys are always natural
      const isChord = chordNotes.has(noteName);
      whiteKeys.push(
        <g key={`w-${note}${oct}`}>
          <rect
            x={x} y={8} width={keyW - 1} height={whiteKeyH}
            fill={isChord ? "#22c55e" : "white"}
            stroke="#cbd5e1" strokeWidth="0.5"
            rx={2}
          />
          {isChord && (
            <text x={x + keyW / 2 - 0.5} y={whiteKeyH - 4} fontSize="7" fontWeight="bold" fill="white" textAnchor="middle" className="pointer-events-none">
              {note}
            </text>
          )}
          {!isChord && i === 0 && (
            <text x={x + keyW / 2 - 0.5} y={whiteKeyH + 5} fontSize="5" fill="#94a3b8" textAnchor="middle" className="pointer-events-none">C{oct === 3 ? "" : ""}</text>
          )}
        </g>
      );
    });
  }

  // Build black keys
  const blackKeys = [];
  for (let oct = 3; oct <= 4; oct++) {
    PIANO_WHITE_KEYS.forEach((note, i) => {
      const blackNote = PIANO_BLACK_AFTER[note];
      if (!blackNote) return;
      const idx = (oct - 3) * PIANO_WHITE_KEYS.length + i;
      const x = idx * keyW + keyW * 0.65;
      const isChord = chordNotes.has(blackNote);
      blackKeys.push(
        <g key={`b-${blackNote}${oct}`}>
          <rect
            x={x} y={8} width={keyW * 0.7} height={blackKeyH}
            fill={isChord ? "#22c55e" : "#1e293b"}
            stroke="#0f172a" strokeWidth="0.3"
            rx={1.5}
          />
          {isChord && (
            <text x={x + keyW * 0.35} y={blackKeyH - 2} fontSize="5.5" fontWeight="bold" fill="white" textAnchor="middle" className="pointer-events-none">
              {blackNote}
            </text>
          )}
        </g>
      );
    });
  }

  // Show chord notes label
  const notesLabel = chord.notes.join(" · ");

  return (
    <div className="flex flex-col items-center w-full">
      <svg viewBox={`0 0 ${w} ${h}`} className="w-full h-auto max-w-[240px]">
        {whiteKeys}
        {blackKeys}
      </svg>
      <p className="text-[10px] font-body text-muted-foreground mt-1.5 text-center">{notesLabel}</p>
    </div>
  );
}