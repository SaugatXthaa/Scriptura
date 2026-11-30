const db = globalThis.__B44_DB__ || { auth:{ isAuthenticated: async()=>false, me: async()=>null }, entities:new Proxy({}, { get:()=>({ filter:async()=>[], get:async()=>null, create:async()=>({}), update:async()=>({}), delete:async()=>({}) }) }), integrations:{ Core:{ UploadFile:async()=>({ file_url:'' }) } } };

import { useState, useEffect } from "react";

import { Hand, Plus, Trash2, CheckCircle2, BookOpen, ChevronRight, X, Calendar } from "lucide-react";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Textarea } from "@/components/ui/textarea";
import { cn } from "@/lib/utils";
import { toast } from "sonner";
import { getBookById, ALL_BOOKS } from "@/lib/bibleData";

export default function PrayerListTab({ language, onNavigateTo }) {
  const [prayers, setPrayers] = useState([]);
  const [isLoading, setIsLoading] = useState(true);
  const [showForm, setShowForm] = useState(false);
  const isNe = language === "ne";

  const [title, setTitle] = useState("");
  const [description, setDescription] = useState("");
  const [prayerDay, setPrayerDay] = useState(new Date().toISOString().split("T")[0]);
  const [category, setCategory] = useState("petition");
  const [verseRef, setVerseRef] = useState("");
  const [bookId, setBookId] = useState("");
  const [chapter, setChapter] = useState("");
  const [verse, setVerse] = useState("");

  const CATEGORIES = [
    { id: "petition", label: isNe ? "याचना" : "Petition", color: "bg-blue-100 text-blue-700 dark:bg-blue-950 dark:text-blue-400" },
    { id: "intercession", label: isNe ? "मध्यस्थता" : "Intercession", color: "bg-purple-100 text-purple-700 dark:bg-purple-950 dark:text-purple-400" },
    { id: "thanksgiving", label: isNe ? "धन्यवाद" : "Thanksgiving", color: "bg-green-100 text-green-700 dark:bg-green-950 dark:text-green-400" },
    { id: "praise", label: isNe ? "स्तुति" : "Praise", color: "bg-yellow-100 text-yellow-700 dark:bg-yellow-950 dark:text-yellow-400" },
    { id: "confession", label: isNe ? "स्वीकारोक्ति" : "Confession", color: "bg-red-100 text-red-700 dark:bg-red-950 dark:text-red-400" },
  ];

  useEffect(() => { loadPrayers(); }, []);

  const loadPrayers = async () => {
    setIsLoading(true);
    try {
      const data = await db.entities.PrayerRequest.list("-created_date", 200);
      setPrayers(data);
    } catch {
      toast.error(isNe ? "प्रार्थना सूची लोड गर्न सकिएन" : "Could not load prayers");
    }
    setIsLoading(false);
  };

  const handleSubmit = async () => {
    if (!title.trim()) return;
    const newPrayer = {
      title: title.trim(),
      description: description.trim(),
      prayer_day: prayerDay,
      category,
      verse_ref: verseRef.trim(),
      book_id: bookId || undefined,
      chapter: chapter ? Number(chapter) : undefined,
      verse: verse ? Number(verse) : undefined,
      status: "active",
    };
    try {
      const created = await db.entities.PrayerRequest.create(newPrayer);
      setPrayers(prev => [created, ...prev]);
      setTitle(""); setDescription(""); setVerseRef(""); setBookId(""); setChapter(""); setVerse("");
      setCategory("petition");
      setShowForm(false);
    } catch {
      toast.error(isNe ? "प्रार्थना सेभ गर्न सकिएन" : "Could not save the prayer");
    }
  };

  const toggleStatus = async (prayer) => {
    const newStatus = prayer.status === "answered" ? "active" : "answered";
    try {
      await db.entities.PrayerRequest.update(prayer.id, { status: newStatus });
      setPrayers(prev => prev.map(p => p.id === prayer.id ? { ...p, status: newStatus } : p));
    } catch {
      toast.error(isNe ? "स्थिति अपडेट गर्न सकिएन" : "Could not update the prayer");
    }
  };

  const deletePrayer = async (id) => {
    try {
      await db.entities.PrayerRequest.delete(id);
      setPrayers(prev => prev.filter(p => p.id !== id));
    } catch {
      toast.error(isNe ? "प्रार्थना मेट्न सकिएन" : "Could not delete the prayer");
    }
  };

  const groupedByDay = prayers.reduce((acc, p) => {
    const day = p.prayer_day || "Undated";
    if (!acc[day]) acc[day] = [];
    acc[day].push(p);
    return acc;
  }, {});
  const sortedDays = Object.keys(groupedByDay).sort((a, b) => b.localeCompare(a));

  const activeCount = prayers.filter(p => p.status === "active").length;
  const answeredCount = prayers.filter(p => p.status === "answered").length;

  return (
    <div className="max-w-2xl mx-auto px-4 py-6 space-y-6 pb-24">
      <div className="flex items-center justify-between">
        <div className="flex items-center gap-2">
          <Hand className="w-5 h-5 text-accent" />
          <h1 className="font-display text-2xl font-bold">{isNe ? "प्रार्थना सूची" : "Prayer List"}</h1>
        </div>
        <Button size="sm" onClick={() => setShowForm(!showForm)} className="gap-1.5">
          {showForm ? <X className="w-3.5 h-3.5" /> : <Plus className="w-3.5 h-3.5" />}
          {showForm ? (isNe ? "बन्द" : "Close") : (isNe ? "थप्नुहोस्" : "Add")}
        </Button>
      </div>

      {/* Stats */}
      <div className="flex gap-3">
        <div className="flex-1 rounded-xl border border-border/40 bg-card p-3 text-center">
          <p className="text-2xl font-display font-bold text-accent">{activeCount}</p>
          <p className="text-[10px] font-body text-muted-foreground uppercase tracking-wide">{isNe ? "सक्रिय" : "Active"}</p>
        </div>
        <div className="flex-1 rounded-xl border border-border/40 bg-card p-3 text-center">
          <p className="text-2xl font-display font-bold text-green-600">{answeredCount}</p>
          <p className="text-[10px] font-body text-muted-foreground uppercase tracking-wide">{isNe ? "सुनुवाइ" : "Answered"}</p>
        </div>
      </div>

      {/* Add Form */}
      {showForm && (
        <div className="rounded-2xl border border-border/50 bg-card p-4 space-y-3 shadow-sm">
          <Input
            placeholder={isNe ? "प्रार्थनाको शीर्षक" : "Prayer title (e.g. Healing for my mother)"}
            value={title}
            onChange={(e) => setTitle(e.target.value)}
            className="font-body"
          />
          <Textarea
            placeholder={isNe ? "विस्तृत प्रार्थना..." : "Detailed prayer request..."}
            value={description}
            onChange={(e) => setDescription(e.target.value)}
            className="min-h-[80px] font-body resize-none"
          />
          <div className="flex flex-wrap gap-2">
            {CATEGORIES.map(cat => (
              <button
                key={cat.id}
                onClick={() => setCategory(cat.id)}
                className={cn(
                  "px-2.5 py-1 rounded-full text-xs font-body border transition-colors",
                  category === cat.id ? cn(cat.color, "border-transparent font-semibold") : "border-border text-muted-foreground hover:bg-muted"
                )}
              >
                {cat.label}
              </button>
            ))}
          </div>
          <div className="flex items-center gap-2">
            <Calendar className="w-4 h-4 text-muted-foreground" />
            <Input
              type="date"
              value={prayerDay}
              onChange={(e) => setPrayerDay(e.target.value)}
              className="flex-1 font-body text-sm"
            />
          </div>
          <div className="border-t border-border/30 pt-3 space-y-2">
            <p className="text-[11px] font-body text-muted-foreground uppercase tracking-wide font-medium">
              {isNe ? "सम्बन्धित वचन (वैकल्पिक)" : "Related Verse (optional)"}
            </p>
            <div className="flex gap-2">
              <select
                value={bookId}
                onChange={(e) => setBookId(e.target.value)}
                className="flex-1 px-3 py-2 rounded-lg bg-muted text-sm font-body outline-none"
              >
                <option value="">{isNe ? "पुस्तक छान्नुहोस्" : "Select book"}</option>
                {ALL_BOOKS.map(b => (
                  <option key={b.id} value={b.id}>{b.name}</option>
                ))}
              </select>
              <Input type="number" placeholder="Ch" value={chapter} onChange={(e) => setChapter(e.target.value)} className="w-16 font-body text-sm text-center" min="1" />
              <Input type="number" placeholder="Vs" value={verse} onChange={(e) => setVerse(e.target.value)} className="w-16 font-body text-sm text-center" min="1" />
            </div>
            <Input
              placeholder={isNe ? "वा वचन सन्दर्भ टाइप गर्नुहोस्" : "Or type verse ref (e.g. John 3:16)"}
              value={verseRef}
              onChange={(e) => setVerseRef(e.target.value)}
              className="font-body text-sm"
            />
          </div>
          <Button onClick={handleSubmit} disabled={!title.trim()} className="w-full">
            {isNe ? "प्रार्थना सुरक्षित गर्नुहोस्" : "Save Prayer"}
          </Button>
        </div>
      )}

      {/* Prayer List */}
      {isLoading ? (
        <div className="space-y-3">
          {[1, 2, 3].map(i => <div key={i} className="h-24 bg-muted rounded-2xl animate-pulse" />)}
        </div>
      ) : prayers.length === 0 ? (
        <div className="text-center py-12 text-muted-foreground">
          <Hand className="w-12 h-12 mx-auto mb-3 opacity-20" />
          <p className="font-body text-sm">
            {isNe ? "कुनै प्रार्थना छैन। थप्नुहोस् बटन थिच्नुहोस्।" : "No prayers yet. Tap Add to create your first prayer request."}
          </p>
        </div>
      ) : (
        <div className="space-y-6">
          {sortedDays.map(day => (
            <div key={day}>
              <p className="text-[11px] font-body text-muted-foreground uppercase tracking-wide font-medium mb-2">
                {day === new Date().toISOString().split("T")[0]
                  ? (isNe ? "आज" : "Today")
                  : day === new Date(Date.now() - 86400000).toISOString().split("T")[0]
                  ? (isNe ? "हिजो" : "Yesterday")
                  : day}
              </p>
              <div className="space-y-2">
                {groupedByDay[day].map(prayer => {
                  const cat = CATEGORIES.find(c => c.id === prayer.category);
                  const isAnswered = prayer.status === "answered";
                  const book = prayer.book_id ? getBookById(prayer.book_id) : null;
                  return (
                    <div
                      key={prayer.id}
                      className={cn(
                        "rounded-xl border p-4 transition-all",
                        isAnswered ? "border-green-200 bg-green-50/50 dark:border-green-800 dark:bg-green-950/20" : "border-border/40 bg-card"
                      )}
                    >
                      <div className="flex items-start gap-3">
                        <button
                          onClick={() => toggleStatus(prayer)}
                          className={cn(
                            "shrink-0 mt-0.5 w-5 h-5 rounded-full border-2 flex items-center justify-center transition-colors",
                            isAnswered ? "bg-green-500 border-green-500 text-white" : "border-border hover:border-green-500"
                          )}
                        >
                          {isAnswered && <CheckCircle2 className="w-3 h-3" />}
                        </button>
                        <div className="flex-1 min-w-0">
                          <div className="flex items-center gap-2 mb-1 flex-wrap">
                            <p className={cn("text-sm font-body font-semibold", isAnswered && "line-through text-muted-foreground")}>
                              {prayer.title}
                            </p>
                            {cat && (
                              <span className={cn("px-1.5 py-0.5 text-[9px] rounded-full font-body font-medium", cat.color)}>
                                {cat.label}
                              </span>
                            )}
                          </div>
                          {prayer.description && (
                            <p className="text-xs font-body text-foreground/70 mb-2 leading-relaxed">{prayer.description}</p>
                          )}
                          {(prayer.verse_ref || book) && (
                            <button
                              onClick={() => prayer.book_id && prayer.chapter && onNavigateTo(prayer.book_id, prayer.chapter)}
                              className="flex items-center gap-1.5 px-2 py-1 rounded-lg bg-accent/10 text-accent text-[11px] font-body font-medium hover:bg-accent/20 transition-colors"
                            >
                              <BookOpen className="w-3 h-3" />
                              {prayer.verse_ref || (book ? `${book.name} ${prayer.chapter || ""}:${prayer.verse || ""}` : "")}
                              {prayer.book_id && prayer.chapter && <ChevronRight className="w-3 h-3" />}
                            </button>
                          )}
                        </div>
                        <button
                          onClick={() => deletePrayer(prayer.id)}
                          className="shrink-0 p-1.5 rounded-lg text-muted-foreground hover:text-destructive transition-colors"
                        >
                          <Trash2 className="w-3.5 h-3.5" />
                        </button>
                      </div>
                    </div>
                  );
                })}
              </div>
            </div>
          ))}
        </div>
      )}
    </div>
  );
}