import { useState } from "react";
import { Play, BookOpen, Headphones, Star, ChevronRight } from "lucide-react";
import { cn } from "@/lib/utils";

const STORIES = [
  {
    id: 1,
    title: "Noah's Ark",
    titleNe: "नोहाको जहाज",
    ref: "Genesis 6-9",
    refNe: "उत्पत्ति ६-९",
    image: "https://images.unsplash.com/photo-1518020382113-a7e8fc38eac9?w=400&h=250&fit=crop",
    color: "from-blue-400 to-cyan-300",
    emoji: "🚢",
    youtubeEn: "https://www.youtube.com/embed/E6l8T4qzLko",
    youtubeNe: null,
    description: "God asked Noah to build a great ark and fill it with animals to survive the flood.",
    descriptionNe: "परमेश्वरले नोहालाई एउटा ठूलो जहाज बनाउन भन्नुभयो र बाढीबाट बच्न जनावरहरू भर्न भन्नुभयो।",
  },
  {
    id: 2,
    title: "David & Goliath",
    titleNe: "दाऊद र गोलियत",
    ref: "1 Samuel 17",
    refNe: "१ शमूएल १७",
    image: "https://images.unsplash.com/photo-1547347298-4074fc3086f0?w=400&h=250&fit=crop",
    color: "from-amber-400 to-orange-300",
    emoji: "🪨",
    youtubeEn: "https://www.youtube.com/embed/3yGGmRCRaHQ",
    youtubeNe: null,
    description: "Young David defeated the giant Goliath with faith in God and a small stone.",
    descriptionNe: "साना दाऊदले परमेश्वरमाथि भरोसा राखेर एउटा सानो ढुंगाले विशाल गोलियतलाई हराए।",
  },
  {
    id: 3,
    title: "Jonah & the Whale",
    titleNe: "योना र माछा",
    ref: "Jonah 1-4",
    refNe: "योना १-४",
    image: "https://images.unsplash.com/photo-1559827260-dc66d52bef19?w=400&h=250&fit=crop",
    color: "from-teal-400 to-emerald-300",
    emoji: "🐳",
    youtubeEn: "https://www.youtube.com/embed/aRHN-8MXqzE",
    youtubeNe: null,
    description: "Jonah was swallowed by a great fish when he tried to run away from God's call.",
    descriptionNe: "योनाले परमेश्वरको बोलावटबाट भाग्ने प्रयास गर्दा एउटा ठूलो माछाले निल्यो।",
  },
  {
    id: 4,
    title: "Daniel in the Lion's Den",
    titleNe: "सिंहको खाडलमा दानिएल",
    ref: "Daniel 6",
    refNe: "दानिएल ६",
    image: "https://images.unsplash.com/photo-1546182208-c03d38da3280?w=400&h=250&fit=crop",
    color: "from-yellow-400 to-amber-300",
    emoji: "🦁",
    youtubeEn: "https://www.youtube.com/embed/RzBaFxdIRis",
    youtubeNe: null,
    description: "Daniel prayed to God every day. God protected him when he was thrown to the lions.",
    descriptionNe: "दानिएल प्रतिदिन परमेश्वरलाई प्रार्थना गर्थे। जब उनलाई सिंहको खाडलमा फालियो, परमेश्वरले जोगाउनुभयो।",
  },
  {
    id: 5,
    title: "The Good Samaritan",
    titleNe: "असल सामरी",
    ref: "Luke 10:25-37",
    refNe: "लूका १०:२५-३७",
    image: "https://images.unsplash.com/photo-1609220136736-443140cffec6?w=400&h=250&fit=crop",
    color: "from-green-400 to-lime-300",
    emoji: "🤝",
    youtubeEn: "https://www.youtube.com/embed/tZrJGr6vhzk",
    youtubeNe: null,
    description: "Jesus told a story of a Samaritan who helped a stranger in need, showing true love.",
    descriptionNe: "येशूले एक सामरीको कथा सुनाउनुभयो जसले एक अपरिचित घाइतेलाई मद्दत गरे।",
  },
  {
    id: 6,
    title: "Jesus Feeds 5000",
    titleNe: "पाँच हजारलाई खाना",
    ref: "John 6:1-14",
    refNe: "यूहन्ना ६:१-१४",
    image: "https://images.unsplash.com/photo-1509440159596-0249088772ff?w=400&h=250&fit=crop",
    color: "from-purple-400 to-violet-300",
    emoji: "🍞",
    youtubeEn: "https://www.youtube.com/embed/0QNiZfSsPnU",
    youtubeNe: null,
    description: "Jesus miraculously fed five thousand people with only five loaves of bread and two fish.",
    descriptionNe: "येशूले चमत्कारिक रूपमा पाँच रोटी र दुई माछाले पाँच हजार मानिसलाई खुवाउनुभयो।",
  },
  {
    id: 7,
    title: "The Birth of Jesus",
    titleNe: "येशूको जन्म",
    ref: "Luke 2:1-20",
    refNe: "लूका २:१-२०",
    image: "https://images.unsplash.com/photo-1513836279014-a89f7a76ae86?w=400&h=250&fit=crop",
    color: "from-rose-400 to-pink-300",
    emoji: "⭐",
    youtubeEn: "https://www.youtube.com/embed/9LX5z1t2Y8E",
    youtubeNe: null,
    description: "Jesus was born in a stable in Bethlehem. Angels announced His birth to shepherds.",
    descriptionNe: "येशू बेथलेहेमको गोठमा जन्मनुभयो। स्वर्गदूतहरूले गोठालाहरूलाई यो खुशीको खबर सुनाए।",
  },
  {
    id: 8,
    title: "Moses & the Red Sea",
    titleNe: "मोशा र रातो समुद्र",
    ref: "Exodus 14",
    refNe: "प्रस्थान १४",
    image: "https://images.unsplash.com/photo-1505118380757-91f5f5632de0?w=400&h=250&fit=crop",
    color: "from-blue-500 to-indigo-400",
    emoji: "🌊",
    youtubeEn: "https://www.youtube.com/embed/T_R2Vu_ZpXQ",
    youtubeNe: null,
    description: "God parted the Red Sea for Moses and the Israelites to escape from Egypt.",
    descriptionNe: "परमेश्वरले मोशा र इस्राएलीहरूलाई मिसरबाट बचाउन रातो समुद्र छुट्याउनुभयो।",
  },
];

export default function ChildrensBibleTab({ language }) {
  const [selected, setSelected] = useState(null);
  const [videoLang, setVideoLang] = useState("en");
  const isNe = language === "ne";

  if (selected) {
    const story = STORIES.find(s => s.id === selected);
    const videoUrl = videoLang === "ne" && story.youtubeNe ? story.youtubeNe : story.youtubeEn;

    return (
      <div className="max-w-2xl mx-auto px-4 py-4 pb-24">
        <button
          onClick={() => setSelected(null)}
          className="flex items-center gap-1.5 text-sm font-body text-muted-foreground hover:text-foreground mb-4 transition-colors"
        >
          ← {isNe ? "फिर्ता" : "Back to Stories"}
        </button>

        <div className={cn("rounded-2xl p-5 mb-5 text-white bg-gradient-to-br", story.color)}>
          <div className="text-4xl mb-2">{story.emoji}</div>
          <h2 className="font-display text-2xl font-bold mb-1">
            {isNe ? story.titleNe : story.title}
          </h2>
          <p className="text-sm opacity-90 font-body">{isNe ? story.refNe : story.ref}</p>
        </div>

        <p className="text-sm font-body text-foreground/80 mb-5 leading-relaxed">
          {isNe ? story.descriptionNe : story.description}
        </p>

        {/* Video */}
        {(story.youtubeEn || story.youtubeNe) && (
          <div className="mb-5">
            <div className="flex items-center justify-between mb-2">
              <h3 className="font-body font-semibold text-sm flex items-center gap-1.5">
                <Play className="w-4 h-4 text-accent" />
                {isNe ? "भिडियो" : "Watch Video"}
              </h3>
              {story.youtubeNe && (
                <div className="flex gap-1">
                  {["en", "ne"].map(l => (
                    <button
                      key={l}
                      onClick={() => setVideoLang(l)}
                      className={cn(
                        "px-2 py-0.5 rounded text-[10px] font-body font-medium transition-colors",
                        videoLang === l ? "bg-primary text-primary-foreground" : "bg-muted text-muted-foreground"
                      )}
                    >
                      {l === "en" ? "English" : "नेपाली"}
                    </button>
                  ))}
                </div>
              )}
            </div>
            {videoUrl ? (
              <div className="aspect-video rounded-xl overflow-hidden bg-black">
                <iframe
                  src={`${videoUrl}?rel=0`}
                  className="w-full h-full"
                  allow="accelerometer; autoplay; clipboard-write; encrypted-media; gyroscope; picture-in-picture"
                  allowFullScreen
                  title={story.title}
                />
              </div>
            ) : (
              <div className="aspect-video rounded-xl bg-muted flex items-center justify-center text-sm text-muted-foreground font-body">
                {isNe ? "नेपाली भिडियो उपलब्ध छैन" : "Video not available in this language"}
              </div>
            )}
          </div>
        )}

        {/* Image */}
        <img
          src={story.image}
          alt={story.title}
          className="w-full rounded-2xl object-cover h-48 mb-4"
          onError={(e) => { e.target.style.display = 'none'; }}
        />
      </div>
    );
  }

  return (
    <div className="max-w-2xl mx-auto px-4 py-4 pb-24">
      <div className="flex items-center gap-2 mb-2">
        <Star className="w-5 h-5 text-accent" />
        <h2 className="font-display text-xl font-semibold">
          {isNe ? "बालबालिकाको बाइबल" : "Children's Bible"}
        </h2>
      </div>
      <p className="text-sm font-body text-muted-foreground mb-5">
        {isNe ? "बच्चाहरूको लागि बाइबलका कथाहरू, भिडियो र चित्रसहित।" : "Bible stories for children with videos and images."}
      </p>

      <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
        {STORIES.map((story) => (
          <button
            key={story.id}
            onClick={() => setSelected(story.id)}
            className="text-left rounded-2xl overflow-hidden border border-border/50 bg-card hover:shadow-md transition-all group"
          >
            <div className="relative h-32 overflow-hidden">
              <img
                src={story.image}
                alt={story.title}
                className="w-full h-full object-cover group-hover:scale-105 transition-transform duration-300"
                onError={(e) => { e.target.parentElement.classList.add(`bg-gradient-to-br`, ...story.color.split(' ')); e.target.style.display='none'; }}
              />
              <div className="absolute inset-0 bg-gradient-to-t from-black/60 to-transparent" />
              <div className="absolute bottom-2 left-3 text-white">
                <div className="text-xl mb-0.5">{story.emoji}</div>
              </div>
              {story.youtubeEn && (
                <div className="absolute top-2 right-2 bg-black/60 rounded-full p-1">
                  <Play className="w-3 h-3 text-white fill-current" />
                </div>
              )}
            </div>
            <div className="p-3">
              <h3 className="font-body font-semibold text-sm text-foreground mb-0.5">
                {isNe ? story.titleNe : story.title}
              </h3>
              <p className="text-[11px] text-muted-foreground font-body flex items-center gap-1">
                <BookOpen className="w-3 h-3" />
                {isNe ? story.refNe : story.ref}
              </p>
              <div className="flex items-center gap-1 mt-2">
                {story.youtubeEn && (
                  <span className="text-[10px] bg-red-100 text-red-600 dark:bg-red-950 dark:text-red-400 px-1.5 py-0.5 rounded font-body">
                    📹 Video
                  </span>
                )}
              </div>
            </div>
          </button>
        ))}
      </div>
    </div>
  );
}