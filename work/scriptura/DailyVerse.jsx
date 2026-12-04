import { useMemo } from "react";
import { Heart, BookOpen } from "lucide-react";
import { Button } from "@/components/ui/button";
import { cn } from "@/lib/utils";

// Single source of truth for the "Verse of the Day" rotation — shared by the
// DailyVerse hero card and the DailyVerseTab home screen.
export const DAILY_VERSES = [
  {
    bookId: "jhn", bookName: "John", chapter: 3, verse: 16,
    ref: "John 3:16", refNe: "यूहन्ना ३:१६",
    text: "For God so loved the world, that he gave his only begotten Son, that whosoever believeth in him should not perish, but have everlasting life.",
    textNe: "किनभने परमेश्वरले संसारलाई यस्तो प्रेम गर्नुभयो कि उहाँले आफ्ना एकमात्र पुत्र दिनुभयो, ताकि उहाँमा विश्वास गर्ने कोही पनि नाश नहोस्, तर अनन्त जीवन पाओस्।",
  },
  {
    bookId: "psa", bookName: "Psalms", chapter: 23, verse: 1,
    ref: "Psalm 23:1", refNe: "भजनसंग्रह २३:१",
    text: "The LORD is my shepherd; I shall not want.",
    textNe: "परमप्रभु मेरा गोठाला हुनुहुन्छ, मलाई कुनै कुराको कमी हुनेछैन।",
  },
  {
    bookId: "php", bookName: "Philippians", chapter: 4, verse: 13,
    ref: "Philippians 4:13", refNe: "फिलिप्पी ४:१३",
    text: "I can do all things through Christ which strengtheneth me.",
    textNe: "मलाई बल दिनुहुने ख्रीष्टद्वारा म सबै कुरा गर्न सक्छु।",
  },
  {
    bookId: "psa", bookName: "Psalms", chapter: 23, verse: 4,
    ref: "Psalm 23:4", refNe: "भजनसंग्रह २३:४",
    text: "Yea, though I walk through the valley of the shadow of death, I will fear no evil: for thou art with me; thy rod and thy staff they comfort me.",
    textNe: "म मृत्युको छायाँको बेसीमा हिँडे तापनि, म कुनै खराबीसँग डराउनेछैन, किनभने तपाईं मसँग हुनुहुन्छ; तपाईंको लट्ठी र लाठीले मलाई सान्त्वना दिन्छ।",
  },
  {
    bookId: "mat", bookName: "Matthew", chapter: 5, verse: 3,
    ref: "Matthew 5:3", refNe: "मत्ती ५:३",
    text: "Blessed are the poor in spirit: for theirs is the kingdom of heaven.",
    textNe: "आत्मामा गरिब हुनेहरू धन्य छन्, किनभने स्वर्गको राज्य तिनीहरूकै हो।",
  },
  {
    bookId: "gen", bookName: "Genesis", chapter: 1, verse: 1,
    ref: "Genesis 1:1", refNe: "उत्पत्ति १:१",
    text: "In the beginning God created the heaven and the earth.",
    textNe: "शुरूमा परमेश्वरले आकाश र पृथ्वीको सृष्टि गर्नुभयो।",
  },
  {
    bookId: "jhn", bookName: "John", chapter: 1, verse: 1,
    ref: "John 1:1", refNe: "यूहन्ना १:१",
    text: "In the beginning was the Word, and the Word was with God, and the Word was God.",
    textNe: "शुरूमा वचन हुनुहुन्थ्यो, वचन परमेश्वरसँग हुनुहुन्थ्यो, र वचन परमेश्वर हुनुहुन्थ्यो।",
  },
];

export default function DailyVerse({ language, onNavigateTo, isBookmarked, onToggleBookmark }) {
  // Pick a verse based on day of year for daily rotation
  const verse = useMemo(() => {
    const dayOfYear = Math.floor((Date.now() - new Date(new Date().getFullYear(), 0, 0)) / 86400000);
    return DAILY_VERSES[dayOfYear % DAILY_VERSES.length];
  }, []);

  const faved = isBookmarked?.(verse.bookId, verse.chapter, verse.verse) ?? false;

  const handleFavorite = () => {
    onToggleBookmark?.({
      bookId: verse.bookId,
      bookName: verse.bookName,
      chapter: verse.chapter,
      verse: verse.verse,
      text: verse.text,
      translation: "BSB",
    });
  };

  return (
    <div className="flex flex-col items-center justify-center min-h-[60vh] px-4 sm:px-6 py-10">
      <div className="w-full max-w-xl space-y-8">
        {/* Title */}
        <div className="text-center space-y-2">
          <h2 className="font-display text-3xl sm:text-4xl font-semibold tracking-tight">
            {language === "ne" ? "पवित्र बाइबल" : "Holy Bible"}
          </h2>
          <p className="font-body text-sm text-muted-foreground">
            {language === "ne"
              ? "नेपाली र अंग्रेजी अनुवादमा बाइबल पढ्नुहोस्"
              : "Read the Bible in Nepali & English translations"}
          </p>
        </div>

        {/* Daily verse card */}
        <div className="bg-card rounded-2xl border border-border/50 shadow-sm overflow-hidden">
          <div className="px-6 pt-5 pb-2">
            <p className="text-[10px] font-body font-semibold uppercase tracking-[0.2em] text-accent mb-4">
              {language === "ne" ? "आजको वचन" : "Verse of the Day"}
            </p>

            {/* English */}
            <blockquote className="font-display text-base sm:text-lg leading-relaxed italic text-foreground/90 mb-3">
              "{verse.text}"
            </blockquote>
            <p className="font-body text-xs text-muted-foreground font-medium mb-5">
              — {verse.ref} (KJV)
            </p>

            {/* Separator */}
            <div className="flex items-center gap-3 mb-5">
              <div className="h-px flex-1 bg-border/50" />
              <span className="text-xs font-body text-muted-foreground">नेपाली</span>
              <div className="h-px flex-1 bg-border/50" />
            </div>

            {/* Nepali */}
            <blockquote className="font-body text-base leading-relaxed text-foreground/85 mb-3">
              "{verse.textNe}"
            </blockquote>
            <p className="font-body text-xs text-muted-foreground font-medium">
              — {verse.refNe}
            </p>
          </div>

          {/* Card footer actions */}
          <div className="flex items-center justify-between px-5 py-3 border-t border-border/30 bg-muted/20 mt-4">
            <Button
              variant="ghost"
              size="sm"
              className="gap-1.5 text-xs font-body h-8"
              onClick={() => onNavigateTo?.(verse.bookId, verse.chapter)}
            >
              <BookOpen className="w-3.5 h-3.5" />
              Read Chapter
            </Button>
            <button
              onClick={handleFavorite}
              className={cn(
                "flex items-center gap-1.5 px-3 py-1.5 rounded-lg text-xs font-body transition-colors",
                faved
                  ? "bg-red-100 text-red-600 dark:bg-red-950 dark:text-red-400"
                  : "hover:bg-muted text-muted-foreground"
              )}
            >
              <Heart className={cn("w-3.5 h-3.5", faved && "fill-current")} />
              {faved ? "Saved" : "Save Verse"}
            </button>
          </div>
        </div>

        <p className="text-center text-xs text-muted-foreground font-body">
          ← {language === "ne" ? "सुरु गर्न बायाँबाट एउटा पुस्तक छान्नुहोस्" : "Select a book from the sidebar to begin reading"}
        </p>
      </div>
    </div>
  );
}