import { useState, useRef, useEffect } from "react";
import { Play, Pause, Volume2 } from "lucide-react";
import { getAudioUrl } from "@/lib/bibleApi";
import { TRANSLATIONS } from "@/lib/bibleData";
import { cn } from "@/lib/utils";

const SPEED_OPTIONS = [0.75, 1, 1.25, 1.5, 2];

export default function AudioPlayer({ bookId, chapter, translation }) {
  const [audioUrl, setAudioUrl] = useState(null);
  const [isPlaying, setIsPlaying] = useState(false);
  const [progress, setProgress] = useState(0);
  const [duration, setDuration] = useState(0);
  const [loading, setLoading] = useState(false);
  const [speed, setSpeed] = useState(1);
  const audioRef = useRef(null);

  const translationInfo = TRANSLATIONS.find((t) => t.id === translation);
  const hasAudio = translationInfo?.hasAudio;

  useEffect(() => {
    if (!hasAudio || !bookId || !chapter) {
      setAudioUrl(null);
      setIsPlaying(false);
      return;
    }
    setLoading(true);
    setAudioUrl(null);
    setIsPlaying(false);
    setProgress(0);
    setDuration(0);
    getAudioUrl(bookId, chapter, translation).then((url) => {
      setAudioUrl(url || null);
      setLoading(false);
    });
  }, [bookId, chapter, translation, hasAudio]);

  // Apply speed change to audio element
  useEffect(() => {
    if (audioRef.current) {
      audioRef.current.playbackRate = speed;
    }
  }, [speed]);

  const togglePlay = async () => {
    if (!audioRef.current) return;
    if (isPlaying) {
      audioRef.current.pause();
    } else {
      try {
        await audioRef.current.play();
      } catch (err) {
        console.warn("Audio playback failed:", err);
        setAudioUrl(null);
      }
    }
  };

  const handleSeek = (e) => {
    if (!audioRef.current || !duration) return;
    const rect = e.currentTarget.getBoundingClientRect();
    const x = e.clientX - rect.left;
    audioRef.current.currentTime = (x / rect.width) * duration;
  };

  const fmt = (s) => {
    if (!s || isNaN(s)) return "0:00";
    const m = Math.floor(s / 60);
    const sec = Math.floor(s % 60).toString().padStart(2, "0");
    return `${m}:${sec}`;
  };

  if (!hasAudio || (!audioUrl && !loading)) return null;

  return (
    <div className="mx-4 sm:mx-6 mb-4 rounded-xl border border-border/40 bg-muted/30 px-4 py-3">
      {/* Header */}
      <div className="flex items-center gap-2 mb-2">
        <Volume2 className="w-4 h-4 text-accent shrink-0" />
        <span className="text-xs font-body font-medium text-foreground flex-1">
          Audio Bible — {translationInfo?.name}
        </span>
        {loading && (
          <span className="text-xs text-muted-foreground font-body">Loading...</span>
        )}
      </div>

      {audioUrl && (
        <>
          <audio
            ref={audioRef}
            src={audioUrl}
            onPlay={() => setIsPlaying(true)}
            onPause={() => setIsPlaying(false)}
            onEnded={() => { setIsPlaying(false); setProgress(0); }}
            onTimeUpdate={() => audioRef.current && setProgress(audioRef.current.currentTime)}
            onLoadedMetadata={() => {
              if (audioRef.current) {
                setDuration(audioRef.current.duration);
                audioRef.current.playbackRate = speed;
              }
            }}
          />

          <div className="flex items-center gap-2">
            {/* Play/Pause */}
            <button
              onClick={togglePlay}
              className="w-8 h-8 rounded-full bg-primary text-primary-foreground flex items-center justify-center shrink-0 hover:bg-primary/90 transition-colors"
            >
              {isPlaying
                ? <Pause className="w-3.5 h-3.5 fill-current" />
                : <Play className="w-3.5 h-3.5 fill-current ml-0.5" />}
            </button>

            {/* Progress bar */}
            <span className="text-[10px] font-body text-muted-foreground w-8 text-right shrink-0">
              {fmt(progress)}
            </span>
            <div
              className="flex-1 h-1.5 bg-border rounded-full cursor-pointer relative"
              onClick={handleSeek}
            >
              <div
                className="h-full bg-accent rounded-full transition-all"
                style={{ width: duration ? `${(progress / duration) * 100}%` : "0%" }}
              />
            </div>
            <span className="text-[10px] font-body text-muted-foreground w-8 shrink-0">
              {fmt(duration)}
            </span>

            {/* Speed controls */}
            <div className="flex items-center gap-0.5 ml-1">
              {SPEED_OPTIONS.map((s) => (
                <button
                  key={s}
                  onClick={() => setSpeed(s)}
                  className={cn(
                    "px-1.5 py-0.5 rounded text-[10px] font-body font-medium transition-colors",
                    speed === s
                      ? "bg-primary text-primary-foreground"
                      : "bg-muted text-muted-foreground hover:bg-muted/80"
                  )}
                >
                  {s}x
                </button>
              ))}
            </div>
          </div>
        </>
      )}
    </div>
  );
}