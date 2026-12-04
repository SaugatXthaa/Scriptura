import { db as base44Stub } from "@/lib/base44Client";

const db = globalThis.__B44_DB__ || base44Stub;

import { useState, useEffect, useCallback } from "react";

import Header from "@/components/bible/Header";
import Sidebar from "@/components/bible/Sidebar";
import VerseDisplay from "@/components/bible/VerseDisplay";
import TranslationSelector from "@/components/bible/TranslationSelector";
import FullSearchDialog from "@/components/bible/FullSearchDialog";
import FavoritesView from "@/components/bible/FavoritesView";
import DailyVerse from "@/components/bible/DailyVerse";
import DailyVerseTab from "@/components/bible/DailyVerseTab";
import VideoCallTab from "@/components/bible/VideoCallTab";
import MessengerTab from "@/components/messenger/MessengerTab";
import FriendsTab from "@/components/bible/FriendsTab";
import StudyDashboard from "@/components/bible/StudyDashboard";
import PrayerListTab from "@/components/bible/PrayerListTab";
import SongsTab from "@/components/bible/SongsTab";
import NotesPage from "@/components/bible/NotesPage";
import GuitarTunerTab from "@/components/guitar/GuitarTunerTab";
import SuperbookTab from "@/components/bible/SuperbookTab";
import ChildrensBibleTab from "@/components/bible/ChildrensBibleTab";
import CallCenter from "@/components/bible/CallCenter";
import { getChapterVerses } from "@/lib/bibleApi";
import { TRANSLATIONS, getBookById } from "@/lib/bibleData";
import { useAppContext } from "@/lib/AppContext";
import { cn } from "@/lib/utils";
import { BookOpen, Columns2, AlignJustify, Sun, Video, MessageCircle, Users, Hand, Music, Guitar, ArrowLeft } from "lucide-react";
import QuickNavigator from "@/components/bible/QuickNavigator";
import { Button } from "@/components/ui/button";
import { toast } from "sonner";
import { loadFriendRequests, getFriends, resolveFriendNames } from "@/lib/friends";

const BOTTOM_TABS = [
  { id: "daily", label: "Home", mLabel: "Home", icon: Sun },
  { id: "read", label: "Bible", mLabel: "Bible", icon: BookOpen },
  { id: "songs", label: "Songs", mLabel: "Songs", icon: Music },
  { id: "friends", label: "Friends", mLabel: "Friends", icon: Users },
  { id: "chats", label: "Chats", mLabel: "Chats", icon: MessageCircle },
  // short mobile label: "Group Call" wraps to two lines on ≤360px screens
  { id: "video", label: "Group Call", mLabel: "Call", icon: Video },
  { id: "guitar", label: "Guitar", mLabel: "Guitar", icon: Guitar },
];

export default function Home() {
  const [activeTab, setActiveTab] = useState("daily");
  const [selectedBook, setSelectedBook] = useState(null);
  const [selectedChapter, setSelectedChapter] = useState(null);
  const [translation, setTranslation] = useState("BSB");
  const [parallelTranslation, setParallelTranslation] = useState("NNRV");
  const [sideBySide, setSideBySide] = useState(false);
  const [verses, setVerses] = useState([]);
  const [parallelVerses, setParallelVerses] = useState([]);
  const [isLoading, setIsLoading] = useState(false);
  const [sidebarOpen, setSidebarOpen] = useState(false);
  const [sidebarOpenToChapters, setSidebarOpenToChapters] = useState(false);
  const [fullSearchOpen, setFullSearchOpen] = useState(false);
  const [bookmarks, setBookmarks] = useState([]);
  const [currentUser, setCurrentUser] = useState(null);
  const [selectedVerse, setSelectedVerse] = useState(null);
  const [chatTarget, setChatTarget] = useState(null); // friend to open in Messenger
  const [callRequest, setCallRequest] = useState(null); // { friend, video, ts }
  const [guitarView, setGuitarView] = useState("tuner"); // tuner | chords | metronome
  const [friendsForInvite, setFriendsForInvite] = useState([]); // for group-call invites

  // Clear a pending chat hand-off when the user leaves the Chats tab so the
  // conversation doesn't auto-reopen on every visit.
  useEffect(() => {
    if (activeTab !== "chats" && chatTarget) setChatTarget(null);
  }, [activeTab, chatTarget]);

  // Load friends when entering the Group Call tab (used for invite shortcuts).
  useEffect(() => {
    if (activeTab !== "video" || !currentUser) return;
    (async () => {
      const rows = await loadFriendRequests();
      setFriendsForInvite(await resolveFriendNames(getFriends(rows, currentUser)));
    })();
  }, [activeTab, currentUser]);

  const { appLanguage } = useAppContext();
  const translationInfo = TRANSLATIONS.find((t) => t.id === translation);
  const language = appLanguage || translationInfo?.language || "en";
  const bookDisplayName = selectedBook
    ? language === "ne" ? selectedBook.nepali : selectedBook.name
    : "";
  const showHeader = activeTab === "daily" || activeTab === "read";

  // Load current user & bookmarks
  useEffect(() => {
    db.auth.me().then(setCurrentUser).catch(() => {});
    loadBookmarks();
  }, []);

  const loadBookmarks = async () => {
    try {
      const data = await db.entities.Bookmark.list("-created_date", 200);
      setBookmarks(data);
    } catch {
      // Signed-out or offline — bookmarks simply stay empty.
    }
  };

  const loadVerses = useCallback(async () => {
    if (!selectedBook || !selectedChapter) return;
    setIsLoading(true);
    try {
      const [main, parallel] = await Promise.all([
        getChapterVerses(selectedBook.id, selectedChapter, translation),
        sideBySide
          ? getChapterVerses(selectedBook.id, selectedChapter, parallelTranslation)
          : Promise.resolve([]),
      ]);
      setVerses(main);
      setParallelVerses(parallel);
      if (main.length === 0) {
        toast.error(
          language === "ne"
            ? "अध्याय लोड गर्न सकिएन — इन्टरनेट जाँच गर्नुहोस्"
            : "Could not load this chapter — check your connection"
        );
      }
    } catch {
      setVerses([]);
      setParallelVerses([]);
      toast.error(
        language === "ne"
          ? "अध्याय लोड गर्न सकिएन — इन्टरनेट जाँच गर्नुहोस्"
          : "Could not load this chapter — check your connection"
      );
    } finally {
      setIsLoading(false);
    }
  }, [selectedBook, selectedChapter, translation, parallelTranslation, sideBySide, language]);

  useEffect(() => { loadVerses(); }, [loadVerses]);

  const handleSelectBook = (book) => {
    setSelectedBook(book);
    setSelectedChapter(null);
    setVerses([]);
    setParallelVerses([]);
  };

  const handleSelectChapter = (ch) => {
    setSelectedChapter(ch);
    setActiveTab("read");
    window.scrollTo({ top: 0, behavior: "smooth" });
  };

  const handleChangeChapter = (ch) => {
    setSelectedChapter(ch);
    setSelectedVerse(null);
    window.scrollTo({ top: 0, behavior: "smooth" });
  };

  const handleSelectVerse = (verseNum) => {
    setSelectedVerse(verseNum);
    setTimeout(() => {
      const el = document.getElementById(`verse-${verseNum}`);
      if (el) {
        el.scrollIntoView({ behavior: "smooth", block: "center" });
      }
    }, 300);
  };

  const handleSearchSelectBook = (book) => {
    setSelectedBook(book);
    setSelectedChapter(null);
    setVerses([]);
    setSidebarOpen(true);
  };

  const handleNavigateTo = (bookId, chapter) => {
    const book = getBookById(bookId);
    if (book) {
      setSelectedBook(book);
      setSelectedChapter(chapter);
      setActiveTab("read");
    }
  };

  // Friend → chat: switch to the Chats tab and open that friend's conversation.
  const handleStartChat = (friend) => {
    setChatTarget(friend);
    setActiveTab("chats");
  };

  // Friend → 1:1 audio/video call via the global CallCenter.
  const handleStartCall = (friend, { video = false } = {}) => {
    setCallRequest({ friend, video, ts: Date.now() });
  };

  // Messenger / friends fire app-wide events: calls from a chat thread and
  // "create your profile" hand-offs from the Friends tab.
  useEffect(() => {
    const onCall = (e) => {
      const d = e.detail || {};
      if (d.friend) handleStartCall(d.friend, { video: !!d.video });
    };
    const onChats = () => setActiveTab("chats");
    window.addEventListener("sc-call", onCall);
    window.addEventListener("sc-goto-chats", onChats);
    return () => {
      window.removeEventListener("sc-call", onCall);
      window.removeEventListener("sc-goto-chats", onChats);
    };
  }, []);

  // Bookmark helpers
  const isBookmarked = (bookId, chapter, verse) =>
    bookmarks.some(
      (b) => b.book_id === bookId && b.chapter === chapter && b.verse === verse
    );

  const toggleBookmark = async (verseData) => {
    try {
      const existing = bookmarks.find(
        (b) =>
          b.book_id === verseData.bookId &&
          b.chapter === verseData.chapter &&
          b.verse === verseData.verse
      );
      if (existing) {
        await db.entities.Bookmark.delete(existing.id);
        setBookmarks((prev) => prev.filter((b) => b.id !== existing.id));
      } else {
        const created = await db.entities.Bookmark.create({
          book_id: verseData.bookId,
          book_name: verseData.bookName,
          chapter: verseData.chapter,
          verse: verseData.verse,
          verse_text: verseData.text,
          translation: verseData.translation,
          note: "",
        });
        setBookmarks((prev) => [created, ...prev]);
      }
    } catch {
      toast.error(
        language === "ne"
          ? "बुकमार्क सेभ गर्न सकिएन — साइन इन गर्नुहोस्"
          : "Could not save the bookmark — please sign in"
      );
    }
  };

  const updateBookmarkNote = async (bookId, chapter, verse, note) => {
    const existing = bookmarks.find(
      (b) => b.book_id === bookId && b.chapter === chapter && b.verse === verse
    );
    if (!existing) return;
    try {
      await db.entities.Bookmark.update(existing.id, { note });
      setBookmarks((prev) =>
        prev.map((b) => (b.id === existing.id ? { ...b, note } : b))
      );
    } catch {
      toast.error(
        language === "ne"
          ? "नोट सेभ गर्न सकिएन"
          : "Could not save the note"
      );
    }
  };

  const getBookmarkNote = (bookId, chapter, verse) => {
    return (
      bookmarks.find(
        (b) => b.book_id === bookId && b.chapter === chapter && b.verse === verse
      )?.note ?? ""
    );
  };

  return (
    <div className="min-h-screen bg-background">
      {showHeader && (
        <Header
          onOpenFullSearch={() => setFullSearchOpen(true)}
          sidebarOpen={sidebarOpen}
          onNavigate={setActiveTab}
          onLogoClick={() => { setSidebarOpenToChapters(false); setSidebarOpen(!sidebarOpen); }}
        />
      )}

      <div className="flex">
        {showHeader && (
          <Sidebar
            selectedBook={selectedBook}
            selectedChapter={selectedChapter}
            onSelectBook={handleSelectBook}
            onSelectChapter={handleSelectChapter}
            language={language}
            open={sidebarOpen}
            onClose={() => setSidebarOpen(false)}
            openToChapters={sidebarOpenToChapters}
            onSelectVerse={handleSelectVerse}
          />
        )}

        <main className={cn("flex-1 flex flex-col min-w-0", showHeader ? "min-h-[calc(100vh-57px)]" : "min-h-screen")}>
          {/* Tab bar + controls — hidden entirely on the MetroPulse metronome
              view: the metronome is its own full-screen design and must show
              no "🎸 Guitar" text above it (fits top-to-bottom, no scrolling). */}
          {!(activeTab === "guitar" && guitarView === "metronome") && (
          <div className={cn("sticky z-30 bg-background/90 backdrop-blur-sm border-b border-border/30", showHeader ? "top-[57px]" : "top-0")}>
            <div className="flex items-center justify-between px-4 gap-2">
              {/* Left: tabs + QuickNavigator */}
              <div className="flex items-center gap-2 min-w-0">
                {/* Desktop tabs */}
                <div className="hidden sm:flex overflow-x-auto scrollbar-hide">
                  {BOTTOM_TABS.map(({ id, label, icon: Icon }) => (
                    <button
                      key={id}
                      onClick={() => setActiveTab(id)}
                      className={cn(
                        "flex items-center gap-1.5 px-3 py-3 text-sm font-body font-medium border-b-2 transition-colors whitespace-nowrap",
                        activeTab === id
                          ? "border-primary text-primary"
                          : "border-transparent text-muted-foreground hover:text-foreground"
                      )}
                    >
                      <Icon className="w-4 h-4" />
                      {label}
                      {id === "favorites" && bookmarks.length > 0 && (
                        <span className="ml-1 px-1.5 py-0.5 text-[10px] bg-primary/10 text-primary rounded-full font-body">
                          {bookmarks.length}
                        </span>
                      )}
                    </button>
                  ))}
                </div>
                {/* QuickNavigator on read tab, tab label otherwise */}
                {activeTab === "read" ? (
                  <QuickNavigator
                    selectedBook={selectedBook}
                    selectedChapter={selectedChapter}
                    language={language}
                    onSelectBook={handleSelectBook}
                    onSelectChapter={handleSelectChapter}
                    selectedVerse={selectedVerse}
                    onSelectVerse={handleSelectVerse}
                  />
                ) : (
                  <div className="sm:hidden flex items-center gap-2 py-3">
                    {(() => { const t = BOTTOM_TABS.find(t => t.id === activeTab); return t ? <><t.icon className="w-4 h-4 text-primary" /><span className="text-sm font-medium font-body text-primary">{t.label}</span></> : null; })()}
                  </div>
                )}
              </div>

              {/* Right controls (read tab only) */}
              {activeTab === "read" && (
                <div className="flex items-center gap-2 flex-wrap justify-end shrink-0">
                  <Button
                    variant={sideBySide ? "secondary" : "ghost"}
                    size="sm"
                    className="gap-1.5 text-xs font-body h-8"
                    onClick={() => setSideBySide(!sideBySide)}
                    title="Toggle side-by-side translations"
                  >
                    {sideBySide
                      ? <Columns2 className="w-3.5 h-3.5" />
                      : <AlignJustify className="w-3.5 h-3.5" />}
                    <span className="hidden sm:inline">
                      {sideBySide ? "Side by Side" : "Single"}
                    </span>
                  </Button>
                  <TranslationSelector
                    selectedTranslation={translation}
                    onSelectTranslation={setTranslation}
                  />
                  {sideBySide && (
                    <TranslationSelector
                      selectedTranslation={parallelTranslation}
                      onSelectTranslation={setParallelTranslation}
                    />
                  )}
                </div>
              )}
            </div>

            {/* Breadcrumb */}
            {activeTab === "read" && (
              <div className="px-4 pb-2 text-xs font-body text-muted-foreground">
                {selectedBook && selectedChapter ? (
                  <span>
                    <span className="font-medium text-foreground">{bookDisplayName}</span>
                    {" · "}
                    {language === "ne"
                      ? `अध्याय ${selectedChapter}`
                      : `Chapter ${selectedChapter}`}
                    {" · "}
                    <span className="text-accent font-medium">{translation}</span>
                  </span>
                ) : (
                  <span>
                    {language === "ne" ? "पुस्तक चयन गर्नुहोस्" : "Select a book to begin"}
                  </span>
                )}
              </div>
            )}
          </div>
          )}

          {/* Content — Guitar, Chats and Songs render fixed-fit, measured
              containers (no wrapper padding, or the page would scroll a few px) */}
          <div className={cn(
            "flex-1",
            ["guitar", "chats", "songs"].includes(activeTab)
              ? ""
              : "pb-[calc(4rem+env(safe-area-inset-bottom))] sm:pb-0"
          )}>
            {/* Back button for non-tab views (prayer, favorites, videos) */}
            {["prayer", "favorites", "superbook", "childrens"].includes(activeTab) && (
              <div className="flex items-center gap-3 px-4 py-2.5 border-b border-border/30 bg-background/90 backdrop-blur-sm">
                <button
                  onClick={() => setActiveTab("daily")}
                  className="flex items-center gap-1.5 text-muted-foreground hover:text-foreground transition-colors"
                >
                  <ArrowLeft className="w-5 h-5" />
                  <span className="text-sm font-body font-medium">
                    {language === "ne" ? "होम" : "Home"}
                  </span>
                </button>
                <h1 className="font-heading text-base font-semibold text-foreground ml-auto pr-2">
                  {activeTab === "prayer"
                    ? (language === "ne" ? "प्रार्थना सूची" : "Prayer Requests")
                    : activeTab === "superbook"
                      ? (language === "ne" ? "सुपरबुक भिडियोहरू" : "Superbook Videos")
                      : activeTab === "childrens"
                        ? (language === "ne" ? "बालबालकाको बाइबल" : "Children's Bible")
                        : (language === "ne" ? "सेभ भर्सहरू" : "Saved Verses")}
                </h1>
              </div>
            )}
            {activeTab === "study" ? (
              <StudyDashboard bookmarks={bookmarks} onNavigateTo={handleNavigateTo} language={language} />
            ) : activeTab === "prayer" ? (
              <PrayerListTab language={language} onNavigateTo={handleNavigateTo} />
            ) : activeTab === "songs" ? (
              <SongsTab language={language} />
            ) : activeTab === "notes" ? (
              <NotesPage onBack={() => setActiveTab("daily")} language={language} />
            ) : activeTab === "daily" ? (
              <DailyVerseTab
                language={language}
                onNavigateTo={handleNavigateTo}
                onNavigateTab={setActiveTab}
                onGuitarTool={(v) => { setGuitarView(v); setActiveTab("guitar"); }}
                bookmarksCount={bookmarks.length}
              />
            ) : activeTab === "friends" ? (
              <FriendsTab
                currentUser={currentUser}
                language={language}
                onStartChat={handleStartChat}
                onStartCall={handleStartCall}
              />
            ) : activeTab === "video" ? (
              <VideoCallTab currentUser={currentUser} friends={friendsForInvite} language={language} />
            ) : activeTab === "chats" ? (
              <MessengerTab
                currentUser={currentUser}
                language={language}
                initialChat={chatTarget}
                onGoToFriends={() => setActiveTab("friends")}
                onStartCall={handleStartCall}
              />
            ) : activeTab === "superbook" ? (
              <SuperbookTab language={language} />
            ) : activeTab === "childrens" ? (
              <ChildrensBibleTab language={language} onNavigateTo={handleNavigateTo} />
            ) : activeTab === "guitar" ? (
              <GuitarTunerTab view={guitarView} onBack={() => setActiveTab("daily")} isNe={language === "ne"} />
            ) : activeTab === "favorites" ? (
              <FavoritesView
                bookmarks={bookmarks}
                onNavigateTo={handleNavigateTo}
                onDelete={async (id) => {
                  await db.entities.Bookmark.delete(id);
                  setBookmarks((prev) => prev.filter((b) => b.id !== id));
                }}
                onUpdateNote={updateBookmarkNote}
              />
            ) : !selectedBook ? (
              <DailyVerse
                language={language}
                onNavigateTo={handleNavigateTo}
                isBookmarked={isBookmarked}
                onToggleBookmark={toggleBookmark}
              />
            ) : (
              <VerseDisplay
                verses={verses}
                parallelVerses={parallelVerses}
                bookName={bookDisplayName}
                bookId={selectedBook?.id}
                chapter={selectedChapter}
                translation={translation}
                parallelTranslation={parallelTranslation}
                isLoading={isLoading}
                sideBySide={sideBySide}
                isBookmarked={isBookmarked}
                onToggleBookmark={toggleBookmark}
                getBookmarkNote={getBookmarkNote}
                onUpdateNote={updateBookmarkNote}
                onNavigateTo={handleNavigateTo}
              />
            )}
          </div>

          {/* Chapter nav — the floating bottom "book names" bar was removed
              (user request); book/chapter/verse selection lives in the
              QuickNavigator at the top of the Read tab. */}

          {/* Bottom Tab Bar (mobile) */}
          <nav className="sm:hidden fixed bottom-0 left-0 right-0 z-50 bg-card/95 backdrop-blur-xl border-t border-border/50 flex pb-[env(safe-area-inset-bottom)]">
            {BOTTOM_TABS.map(({ id, mLabel, icon: Icon }) => (
              <button
                key={id}
                onClick={() => { if (id === "guitar") setGuitarView("tuner"); setActiveTab(id); }}
                className={cn(
                  "flex-1 flex flex-col items-center justify-center py-2.5 gap-1 text-[10px] font-body font-medium transition-colors",
                  activeTab === id ? "text-primary" : "text-muted-foreground"
                )}
              >
                <Icon className="w-5 h-5" />
                <span className="whitespace-nowrap">{mLabel}</span>
                {id === "favorites" && bookmarks.length > 0 && (
                  <span className="w-1.5 h-1.5 rounded-full bg-primary" />
                )}
              </button>
            ))}
          </nav>

          {/* Desktop tab extras: Daily & Video in top bar */}
          <div className="hidden" id="desktop-extra-tabs" />
        </main>
      </div>

      <FullSearchDialog
        open={fullSearchOpen}
        onClose={() => setFullSearchOpen(false)}
        onNavigateTo={handleNavigateTo}
        language={language}
      />

      {/* Global 1:1 audio/video calling (PeerJS/WebRTC) */}
      <CallCenter
        currentUser={currentUser}
        callRequest={callRequest}
        onCallHandled={() => setCallRequest(null)}
        language={language}
      />
    </div>
  );
}