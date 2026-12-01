import { cn } from "@/lib/utils";

// frets: string array (6 for guitar, 4 for ukulele), -1 = muted, 0 = open, 1+ = fret
// fingers: parallel array of finger numbers (0 = open/muted)
// numStrings: 6 (guitar, low E -> high E) or 4 (ukulele, G C E A)
export default function ChordDiagram({ chord, size = "md", numStrings = 6 }) {
  if (!chord) return null;

  const { frets, fingers, baseFret } = chord;
  const numFrets = 5;

  // Determine the highest fret to know where to start
  const maxFret = Math.max(...frets.filter((f) => f > 0), 1);
  const startFret = baseFret || 1;
  const showFretNumbers = maxFret > 4;

  // SVG dimensions
  const w = 140, h = 160;
  const leftPad = 26, rightPad = 14, topPad = showFretNumbers ? 28 : 18, botPad = 28;
  const gridW = w - leftPad - rightPad;
  const gridH = h - topPad - botPad;
  const stringGap = gridW / (numStrings - 1);
  const fretGap = gridH / numFrets;

  const dotColor = chord.type === "Minor" || chord.type === "m7" ? "fill-red-500" : "fill-primary";

  return (
    <svg viewBox={`0 0 ${w} ${h}`} className={cn("w-full h-auto max-w-[160px]", size === "sm" && "max-w-[120px]", size === "lg" && "max-w-[230px]")}>
      {/* Base fret number (if starting above 1) */}
      {showFretNumbers && (
        <text x={leftPad - 12} y={topPad - 8} fontSize="10" className="fill-muted-foreground" textAnchor="middle">{startFret}fr</text>
      )}

      {/* Nut (thick line at top if baseFret is 1) */}
      {startFret === 1 && (
        <rect x={leftPad - 1} y={topPad - 3} width={gridW + 2} height={3} className="fill-foreground" />
      )}

      {/* Fret lines */}
      {Array.from({ length: numFrets + 1 }).map((_, i) => (
        <line key={`fret-${i}`} x1={leftPad} y1={topPad + i * fretGap} x2={leftPad + gridW} y2={topPad + i * fretGap} stroke="currentColor" strokeWidth={i === 0 && startFret === 1 ? 0 : 1} className="text-border" />
      ))}

      {/* String lines */}
      {Array.from({ length: numStrings }).map((_, i) => (
        <line key={`str-${i}`} x1={leftPad + i * stringGap} y1={topPad} x2={leftPad + i * stringGap} y2={topPad + gridH} stroke="currentColor" strokeWidth={1} className="text-border" />
      ))}

      {/* Open/muted markers above the nut */}
      {frets.map((f, i) => {
        const x = leftPad + i * stringGap;
        if (f === -1) return <text key={`x-${i}`} x={x} y={topPad - 8} fontSize="12" fontWeight="bold" className="fill-muted-foreground" textAnchor="middle">✕</text>;
        if (f === 0) return <text key={`o-${i}`} x={x} y={topPad - 8} fontSize="12" className="fill-muted-foreground" textAnchor="middle">○</text>;
        return null;
      })}

      {/* Finger dots */}
      {frets.map((f, i) => {
        if (f <= 0) return null;
        const relFret = f - startFret + 1;
        if (relFret < 1 || relFret > numFrets) return null;
        const x = leftPad + i * stringGap;
        const y = topPad + (relFret - 0.5) * fretGap;
        const finger = fingers[i];
        return (
          <g key={`dot-${i}`}>
            <circle cx={x} cy={y} r={8} className={cn("stroke-foreground", dotColor)} strokeWidth={1} />
            {finger > 0 && (
              <text x={x} y={y + 3.5} fontSize="9" fontWeight="bold" fill="white" textAnchor="middle">{finger}</text>
            )}
          </g>
        );
      })}

      {/* String labels at bottom (6..1 for guitar, 4..1 for ukulele) */}
      {Array.from({ length: numStrings }).map((_, i) => (
        <text key={`label-${i}`} x={leftPad + i * stringGap} y={h - 6} fontSize="8" className="fill-muted-foreground" textAnchor="middle">{numStrings - i}</text>
      ))}
    </svg>
  );
}