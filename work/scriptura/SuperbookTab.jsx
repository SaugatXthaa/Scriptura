import { useState } from "react";
import { Play, Film } from "lucide-react";
import { cn } from "@/lib/utils";

const SUPERBOOK_EPISODES = [
  {
    id: 1,
    title: "In the Beginning",
    titleNe: "सुरुवातमा",
    season: 1, episode: 1,
    description: "Chris, Joy, and Gizmo travel back to the creation of the world.",
    descriptionNe: "क्रिस, जोय र गिजमो संसारको सृष्टिको समयमा पुग्छन्।",
    thumbnail: "https://images.unsplash.com/photo-1464983953574-0892a716854b?w=400&h=225&fit=crop",
    youtubeEn: "https://www.youtube.com/embed/gIlq3E8LRCA",
    youtubeNe: "https://www.youtube.com/embed/gIlq3E8LRCA",
  },
  {
    id: 2,
    title: "A Giant Adventure",
    titleNe: "दाऊद र गोलियत",
    season: 1, episode: 2,
    description: "The children visit young David as he faces the giant Goliath.",
    descriptionNe: "बच्चाहरू युवा दाऊदसँग भेट गर्छन् जब ऊ गोलियतसँग सामना गर्छ।",
    thumbnail: "https://images.unsplash.com/photo-1547347298-4074fc3086f0?w=400&h=225&fit=crop",
    youtubeEn: "https://www.youtube.com/embed/Q6Bjp8bFfEY",
    youtubeNe: "https://www.youtube.com/embed/Q6Bjp8bFfEY",
  },
  {
    id: 3,
    title: "Roar!",
    titleNe: "सिंहको गर्जन!",
    season: 1, episode: 3,
    description: "Daniel is thrown into the lion's den for praying to God.",
    descriptionNe: "दानिएललाई परमेश्वरलाई प्रार्थना गरेकोमा सिंहको खाडलमा फालिन्छ।",
    thumbnail: "https://images.unsplash.com/photo-1546182208-c03d38da3280?w=400&h=225&fit=crop",
    youtubeEn: "https://www.youtube.com/embed/X3z1qeVUYzE",
    youtubeNe: "https://www.youtube.com/embed/X3z1qeVUYzE",
  },
  {
    id: 4,
    title: "Let My People Go!",
    titleNe: "मेरो जनतालाई जान दे!",
    season: 1, episode: 4,
    description: "Moses leads the Israelites out of Egypt and crosses the Red Sea.",
    descriptionNe: "मोशाले इस्राएलीहरूलाई मिसरबाट निकालेर रातो समुद्र पार गर्छन्।",
    thumbnail: "https://images.unsplash.com/photo-1505118380757-91f5f5632de0?w=400&h=225&fit=crop",
    youtubeEn: "https://www.youtube.com/embed/aSPxb3dHFH0",
    youtubeNe: "https://www.youtube.com/embed/aSPxb3dHFH0",
  },
  {
    id: 5,
    title: "The Fiery Furnace",
    titleNe: "अग्निकुण्ड",
    season: 1, episode: 5,
    description: "Shadrach, Meshach, and Abednego are thrown into the fiery furnace.",
    descriptionNe: "शद्रक, मेशक र अबेदनगोलाई अग्निकुण्डमा हालिन्छ।",
    thumbnail: "https://images.unsplash.com/photo-1518020382113-a7e8fc38eac9?w=400&h=225&fit=crop",
    youtubeEn: "https://www.youtube.com/embed/K0B9mCmsmUs",
    youtubeNe: "https://www.youtube.com/embed/K0B9mCmsmUs",
  },
  {
    id: 6,
    title: "A Great Flood",
    titleNe: "ठूलो बाढी",
    season: 2, episode: 1,
    description: "Noah and his family build the ark and survive the great flood.",
    descriptionNe: "नोह र उनको परिवारले जहाज बनाएर ठूलो बाढीबाट बाँच्छन्।",
    thumbnail: "https://images.unsplash.com/photo-1559827260-dc66d52bef19?w=400&h=225&fit=crop",
    youtubeEn: "https://www.youtube.com/embed/E6l8T4qzLko",
    youtubeNe: "https://www.youtube.com/embed/E6l8T4qzLko",
  },
  {
    id: 7,
    title: "Jesus Feeds 5000",
    titleNe: "पाँच हजारलाई खाना",
    season: 2, episode: 5,
    description: "Jesus performs the miracle of feeding five thousand people.",
    descriptionNe: "येशूले पाँच हजार मानिसलाई खाना दिने चमत्कार गर्नुभयो।",
    thumbnail: "https://images.unsplash.com/photo-1509440159596-0249088772ff?w=400&h=225&fit=crop",
    youtubeEn: "https://www.youtube.com/embed/0QNiZfSsPnU",
    youtubeNe: "https://www.youtube.com/embed/0QNiZfSsPnU",
  },
  {
    id: 8,
    title: "The Road to Damascus",
    titleNe: "दमास्कसको बाटो",
    season: 3, episode: 2,
    description: "Saul encounters Jesus on the road to Damascus and becomes Paul.",
    descriptionNe: "शाऊलले दमास्कसको बाटोमा येशूलाई भेट्छ र पावल बन्छ।",
    thumbnail: "https://images.unsplash.com/photo-1509822929063-6b6cfc9b42f2?w=400&h=225&fit=crop",
    youtubeEn: "https://www.youtube.com/embed/NhMxhxNZP7o",
    youtubeNe: "https://www.youtube.com/embed/NhMxhxNZP7o",
  },
];

export default function SuperbookTab({ language }) {
  const [selected, setSelected] = useState(null);
  const [videoLang, setVideoLang] = useState(language === "ne" ? "ne" : "en");
  const isNe = language === "ne";

  const seasons = [...new Set(SUPERBOOK_EPISODES.map(e => e.season))];

  if (selected) {
    const ep = SUPERBOOK_EPISODES.find(e => e.id === selected);
    // Only offer the Nepali option when a genuinely different Nepali video
    // exists — the dataset currently links the same video for both languages,
    // so a toggle that swaps between identical URLs would be misleading.
    const hasNepaliVideo = ep.youtubeNe && ep.youtubeNe !== ep.youtubeEn;
    const videoUrl = hasNepaliVideo && videoLang === "ne" ? ep.youtubeNe : ep.youtubeEn;

    return (
      <div className="max-w-2xl mx-auto px-4 py-4 pb-24">
        <button
          onClick={() => setSelected(null)}
          className="flex items-center gap-1.5 text-sm font-body text-muted-foreground hover:text-foreground mb-4 transition-colors"
        >
          ← {isNe ? "फिर्ता" : "Back to Episodes"}
        </button>

        <h2 className="font-display text-xl font-bold mb-1">
          {isNe ? ep.titleNe : ep.title}
        </h2>
        <p className="text-xs text-muted-foreground font-body mb-3">
          Season {ep.season} · Episode {ep.episode}
        </p>

        {/* Language toggle — shown only when both languages actually differ */}
        {hasNepaliVideo && (
          <div className="flex items-center gap-2 mb-3">
            <span className="text-xs font-body text-muted-foreground">{isNe ? "भाषा:" : "Language:"}</span>
            {["en", "ne"].map(l => (
              <button
                key={l}
                onClick={() => setVideoLang(l)}
                className={cn(
                  "px-3 py-1 rounded-full text-xs font-body font-medium border transition-colors",
                  videoLang === l
                    ? "bg-primary text-primary-foreground border-primary"
                    : "border-border hover:bg-muted text-muted-foreground"
                )}
              >
                {l === "en" ? "🇬🇧 English" : "🇳🇵 नेपाली"}
              </button>
            ))}
          </div>
        )}

        <div className="aspect-video rounded-2xl overflow-hidden bg-black mb-4">
          <iframe
            src={`${videoUrl}?rel=0&autoplay=0`}
            className="w-full h-full"
            allow="accelerometer; autoplay; clipboard-write; encrypted-media; gyroscope; picture-in-picture"
            allowFullScreen
            title={ep.title}
          />
        </div>

        <p className="text-sm font-body text-foreground/80 leading-relaxed">
          {isNe ? ep.descriptionNe : ep.description}
        </p>
      </div>
    );
  }

  return (
    <div className="max-w-2xl mx-auto px-4 py-4 pb-24">
      <div className="flex items-center gap-2 mb-1">
        <Film className="w-5 h-5 text-accent" />
        <h2 className="font-display text-xl font-semibold">Superbook</h2>
      </div>
      <p className="text-sm font-body text-muted-foreground mb-5">
        {isNe ? "सुपरबुक एनिमेटेड बाइबल श्रृंखला — नेपाली र अंग्रेजीमा।" : "Superbook animated Bible series — available in English and Nepali."}
      </p>

      {/* Global language toggle */}
      <div className="flex gap-2 mb-5">
        {["en", "ne"].map(l => (
          <button
            key={l}
            onClick={() => setVideoLang(l)}
            className={cn(
              "px-4 py-1.5 rounded-full text-sm font-body font-medium border transition-colors",
              videoLang === l
                ? "bg-primary text-primary-foreground border-primary"
                : "border-border hover:bg-muted text-muted-foreground"
            )}
          >
            {l === "en" ? "🇬🇧 English" : "🇳🇵 नेपाली"}
          </button>
        ))}
      </div>

      {seasons.map(season => (
        <div key={season} className="mb-6">
          <h3 className="font-body font-semibold text-sm text-muted-foreground uppercase tracking-wide mb-3">
            {isNe ? `सिजन ${season}` : `Season ${season}`}
          </h3>
          <div className="space-y-3">
            {SUPERBOOK_EPISODES.filter(e => e.season === season).map(ep => (
              <button
                key={ep.id}
                onClick={() => setSelected(ep.id)}
                className="w-full flex gap-3 items-center rounded-xl border border-border/50 bg-card hover:shadow-md transition-all group overflow-hidden text-left"
              >
                <div className="relative w-28 h-20 shrink-0 overflow-hidden">
                  <img
                    src={ep.thumbnail}
                    alt={ep.title}
                    className="w-full h-full object-cover group-hover:scale-105 transition-transform duration-300"
                  />
                  <div className="absolute inset-0 flex items-center justify-center bg-black/30 opacity-0 group-hover:opacity-100 transition-opacity">
                    <Play className="w-6 h-6 text-white fill-current" />
                  </div>
                </div>
                <div className="flex-1 py-2 pr-3 min-w-0">
                  <p className="text-[10px] text-muted-foreground font-body mb-0.5">
                    Ep {ep.episode}
                  </p>
                  <h4 className="font-body font-semibold text-sm text-foreground truncate">
                    {isNe ? ep.titleNe : ep.title}
                  </h4>
                  <p className="text-xs text-muted-foreground font-body line-clamp-2 mt-0.5 leading-snug">
                    {isNe ? ep.descriptionNe : ep.description}
                  </p>
                  <div className="flex gap-1 mt-1.5">
                    <span className="text-[10px] bg-red-100 text-red-600 dark:bg-red-950 dark:text-red-400 px-1.5 py-0.5 rounded font-body">
                      🇬🇧 EN
                    </span>
                    <span className="text-[10px] bg-blue-100 text-blue-600 dark:bg-blue-950 dark:text-blue-400 px-1.5 py-0.5 rounded font-body">
                      🇳🇵 NE
                    </span>
                  </div>
                </div>
              </button>
            ))}
          </div>
        </div>
      ))}
    </div>
  );
}