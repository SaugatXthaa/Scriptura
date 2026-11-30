const db = globalThis.__B44_DB__ || { auth:{ isAuthenticated: async()=>false, me: async()=>null }, entities:new Proxy({}, { get:()=>({ filter:async()=>[], get:async()=>null, create:async()=>({}), update:async()=>({}), delete:async()=>({}) }) }), integrations:{ Core:{ UploadFile:async()=>({ file_url:'' }) } } };

import { Search } from "lucide-react";
import SettingsMenu from "./SettingsMenu.jsx";
import { cn } from "@/lib/utils";

const LOGO_URL = "https://media.db.com/images/public/6a2502b4df1ac281979f9c35/ef63a3fdc_generated_image.png";

export default function Header({ onOpenFullSearch, sidebarOpen, onNavigate, onLogoClick }) {
  return (
    <header className="sticky top-0 z-50 bg-card/80 backdrop-blur-xl border-b border-border/50">
      <div className="flex items-center justify-between px-4 py-2 max-w-7xl mx-auto gap-3">
        {/* Left: logo icon */}
        <button onClick={onLogoClick} className="flex items-center shrink-0 group">
          <div className={cn(
            "w-10 h-10 rounded-lg flex items-center justify-center shrink-0 transition-all overflow-hidden bg-white",
            sidebarOpen
              ? "ring-2 ring-primary/30 ring-offset-2 ring-offset-card"
              : "group-hover:opacity-90 group-active:scale-95"
          )}>
            <img src={LOGO_URL} alt="Holy Bible" className="w-full h-full object-contain p-0.5" />
          </div>
        </button>

        {/* Center: unified search bar */}
        <button
          onClick={onOpenFullSearch}
          className="flex-1 max-w-sm flex items-center gap-2 px-3 py-2 rounded-lg border border-border/60 bg-muted/40 hover:bg-muted transition-colors text-sm text-muted-foreground font-body"
        >
          <Search className="w-4 h-4 shrink-0" />
          <span>Search Bible...</span>
          <kbd className="ml-auto hidden sm:inline-flex px-1.5 py-0.5 text-[10px] border rounded bg-background text-muted-foreground">⌘K</kbd>
        </button>

        {/* Right: settings */}
        <div className="flex items-center gap-1 shrink-0">
          <SettingsMenu onNavigate={onNavigate} />
        </div>
      </div>
    </header>
  );
}