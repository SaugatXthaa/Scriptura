import { TRANSLATIONS } from "@/lib/bibleData";
import { cn } from "@/lib/utils";
import { Languages } from "lucide-react";
import {
  DropdownMenu,
  DropdownMenuContent,
  DropdownMenuItem,
  DropdownMenuLabel,
  DropdownMenuSeparator,
  DropdownMenuTrigger,
} from "@/components/ui/dropdown-menu";
import { Button } from "@/components/ui/button";

export default function TranslationSelector({ selectedTranslation, onSelectTranslation }) {
  const selected = TRANSLATIONS.find((t) => t.id === selectedTranslation);

  // Split into English and Nepali, already sorted alphabetically in bibleData.js
  const english = TRANSLATIONS.filter((t) => t.language === "en");
  const nepali = TRANSLATIONS.filter((t) => t.language === "ne");

  return (
    <DropdownMenu>
      <DropdownMenuTrigger asChild>
        <Button variant="outline" size="sm" className="gap-1.5 font-body text-xs h-8 px-2.5 min-w-[56px]">
          <Languages className="w-3.5 h-3.5 text-muted-foreground" />
          {selected?.name || "BSB"}
        </Button>
      </DropdownMenuTrigger>
      <DropdownMenuContent align="end" className="w-64">
        {/* English */}
        <DropdownMenuLabel className="text-xs text-muted-foreground">
          English
        </DropdownMenuLabel>
        {english.map((t) => (
          <DropdownMenuItem
            key={t.id}
            onClick={() => onSelectTranslation(t.id)}
            className={cn(selectedTranslation === t.id && "bg-accent/60")}
          >
            <div className="flex items-center gap-2 w-full">
              <div className="flex-1">
                <div className="flex items-center gap-1.5">
                  <span className="font-medium text-sm">{t.name}</span>
                  {t.hasAudio && (
                    <span className="text-[10px] px-1.5 py-0.5 rounded-full bg-green-100 text-green-700 dark:bg-green-950 dark:text-green-300">
                      🔊
                    </span>
                  )}
                </div>
                <p className="text-xs text-muted-foreground">{t.fullName}</p>
              </div>
              {selectedTranslation === t.id && (
                <span className="text-[10px] text-primary font-bold">✓</span>
              )}
            </div>
          </DropdownMenuItem>
        ))}

        <DropdownMenuSeparator />

        {/* Nepali */}
        <DropdownMenuLabel className="text-xs text-muted-foreground">
          नेपाली (Nepali)
        </DropdownMenuLabel>
        {nepali.map((t) => (
          <DropdownMenuItem
            key={t.id}
            onClick={() => onSelectTranslation(t.id)}
            className={cn(selectedTranslation === t.id && "bg-accent/60")}
          >
            <div className="flex items-center gap-2 w-full">
              <div className="flex-1">
                <div className="flex items-center gap-1.5">
                  <span className="font-medium text-sm">{t.name}</span>
                  {t.hasAudio && (
                    <span className="text-[10px] px-1.5 py-0.5 rounded-full bg-green-100 text-green-700 dark:bg-green-950 dark:text-green-300">
                      🔊
                    </span>
                  )}
                </div>
                <p className="text-xs text-muted-foreground">{t.fullName}</p>
              </div>
              {selectedTranslation === t.id && (
                <span className="text-[10px] text-primary font-bold">✓</span>
              )}
            </div>
          </DropdownMenuItem>
        ))}
      </DropdownMenuContent>
    </DropdownMenu>
  );
}