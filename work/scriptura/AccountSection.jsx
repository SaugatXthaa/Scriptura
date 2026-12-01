const db = globalThis.__B44_DB__ || { auth:{ isAuthenticated: async()=>false, me: async()=>null }, entities:new Proxy({}, { get:()=>({ filter:async()=>[], get:async()=>null, create:async()=>({}), update:async()=>({}), delete:async()=>({}) }) }), integrations:{ Core:{ UploadFile:async()=>({ file_url:'' }) } } };

import { useState, useEffect } from "react";

import { LogIn, LogOut, User, CheckCircle2, Loader2 } from "lucide-react";
import { Button } from "@/components/ui/button";
import { cn } from "@/lib/utils";

function GoogleIcon() {
  return (
    <svg viewBox="0 0 24 24" className="w-4 h-4" fill="none">
      <path d="M22.56 12.25c0-.78-.07-1.53-.2-2.25H12v4.26h5.92c-.26 1.37-1.04 2.53-2.21 3.31v2.77h3.57c2.08-1.92 3.28-4.74 3.28-8.09z" fill="#4285F4"/>
      <path d="M12 23c2.97 0 5.46-.98 7.28-2.66l-3.57-2.77c-.98.66-2.23 1.06-3.71 1.06-2.86 0-5.29-1.93-6.16-4.53H2.18v2.84C3.99 20.53 7.7 23 12 23z" fill="#34A853"/>
      <path d="M5.84 14.09c-.22-.66-.35-1.36-.35-2.09s.13-1.43.35-2.09V7.07H2.18C1.43 8.55 1 10.22 1 12s.43 3.45 1.18 4.93l3.66-2.84z" fill="#FBBC05"/>
      <path d="M12 5.38c1.62 0 3.06.56 4.21 1.64l3.15-3.15C17.45 2.09 14.97 1 12 1 7.7 1 3.99 3.47 2.18 7.07l3.66 2.84c.87-2.6 3.3-4.53 6.16-4.53z" fill="#EA4335"/>
    </svg>
  );
}

function FacebookIcon() {
  return (
    <svg viewBox="0 0 24 24" className="w-4 h-4" fill="#1877F2">
      <path d="M24 12.073c0-6.627-5.373-12-12-12s-12 5.373-12 12c0 5.99 4.388 10.954 10.125 11.854v-8.385H7.078v-3.47h3.047V9.43c0-3.007 1.792-4.669 4.533-4.669 1.312 0 2.686.235 2.686.235v2.953H15.83c-1.491 0-1.956.925-1.956 1.874v2.25h3.328l-.532 3.47h-2.796v8.385C19.612 23.027 24 18.062 24 12.073z"/>
    </svg>
  );
}

function AppleIcon() {
  return (
    <svg viewBox="0 0 24 24" className="w-4 h-4" fill="currentColor">
      <path d="M18.71 19.5c-.83 1.24-1.71 2.45-3.05 2.47-1.34.03-1.77-.79-3.29-.79-1.53 0-2 .77-3.27.82-1.31.05-2.3-1.32-3.14-2.53C4.25 17 2.94 12.45 4.7 9.39c.87-1.52 2.43-2.48 4.12-2.51 1.28-.02 2.5.87 3.29.87.78 0 2.26-1.07 3.8-.91.65.03 2.47.26 3.64 1.98-.09.06-2.17 1.28-2.15 3.81.03 3.02 2.65 4.03 2.68 4.04-.03.07-.42 1.44-1.38 2.83M13 3.5c.73-.83 1.94-1.46 2.94-1.5.13 1.17-.34 2.35-1.04 3.19-.69.85-1.83 1.51-2.95 1.42-.15-1.15.41-2.35 1.05-3.11z"/>
    </svg>
  );
}

export default function AccountSection() {
  const [user, setUser] = useState(null);
  const [loading, setLoading] = useState(true);
  const [connecting, setConnecting] = useState(null);

  useEffect(() => {
    db.auth.me()
      .then(setUser)
      .catch(() => setUser(null))
      .finally(() => setLoading(false));
  }, []);

  const handleLogin = (provider) => {
    setConnecting(provider);
    db.auth.loginWithProvider(provider, window.location.href);
  };

  const handleLogout = async () => {
    await db.auth.logout();
    setUser(null);
  };

  if (loading) {
    return (
      <div className="flex items-center justify-center py-4">
        <Loader2 className="w-4 h-4 animate-spin text-muted-foreground" />
      </div>
    );
  }

  if (user) {
    return (
      <div className="space-y-3">
        {/* User info */}
        <div className="flex items-center gap-3 px-2 py-2 rounded-xl bg-primary/5 border border-primary/20">
          <div className="w-9 h-9 rounded-full bg-primary/20 flex items-center justify-center shrink-0">
            <User className="w-4 h-4 text-primary" />
          </div>
          <div className="flex-1 min-w-0">
            <p className="text-sm font-body font-semibold truncate text-foreground">{user.full_name || "User"}</p>
            <p className="text-[11px] text-muted-foreground truncate">{user.email}</p>
          </div>
          <CheckCircle2 className="w-4 h-4 text-green-600 shrink-0" />
        </div>

        <p className="text-[11px] text-muted-foreground px-1 font-body">
          You're signed in. You can chat, send voice messages, and make audio/video calls with other members.
        </p>

        <Button
          variant="outline"
          size="sm"
          className="w-full gap-2 font-body text-xs text-muted-foreground"
          onClick={handleLogout}
        >
          <LogOut className="w-3.5 h-3.5" />
          Sign Out
        </Button>
      </div>
    );
  }

  return (
    <div className="space-y-3">
      <p className="text-[11px] text-muted-foreground px-1 font-body leading-relaxed">
        Sign in to send messages, voice notes, and make audio/video calls with other community members.
      </p>

      {/* Google */}
      <button
        onClick={() => handleLogin("google")}
        disabled={!!connecting}
        className={cn(
          "w-full flex items-center gap-3 px-3 py-2.5 rounded-xl border border-border bg-card hover:bg-muted/60 transition-all text-sm font-body font-medium",
          connecting === "google" && "opacity-70 cursor-not-allowed"
        )}
      >
        {connecting === "google" ? <Loader2 className="w-4 h-4 animate-spin" /> : <GoogleIcon />}
        <span className="flex-1 text-left">Continue with Google</span>
      </button>

      {/* Facebook */}
      <button
        onClick={() => handleLogin("facebook")}
        disabled={!!connecting}
        className={cn(
          "w-full flex items-center gap-3 px-3 py-2.5 rounded-xl border border-border bg-card hover:bg-muted/60 transition-all text-sm font-body font-medium",
          connecting === "facebook" && "opacity-70 cursor-not-allowed"
        )}
      >
        {connecting === "facebook" ? <Loader2 className="w-4 h-4 animate-spin" /> : <FacebookIcon />}
        <span className="flex-1 text-left">Continue with Facebook</span>
      </button>

      {/* Apple */}
      <button
        onClick={() => handleLogin("apple")}
        disabled={!!connecting}
        className={cn(
          "w-full flex items-center gap-3 px-3 py-2.5 rounded-xl border border-border bg-card hover:bg-muted/60 transition-all text-sm font-body font-medium",
          connecting === "apple" && "opacity-70 cursor-not-allowed"
        )}
      >
        {connecting === "apple" ? <Loader2 className="w-4 h-4 animate-spin" /> : <AppleIcon />}
        <span className="flex-1 text-left">Continue with Apple</span>
      </button>

      <div className="flex items-center gap-2 px-1">
        <div className="flex-1 h-px bg-border/50" />
        <span className="text-[10px] text-muted-foreground font-body">or</span>
        <div className="flex-1 h-px bg-border/50" />
      </div>

      <Button
        variant="outline"
        size="sm"
        className="w-full gap-2 font-body text-xs"
        onClick={() => { window.location.href = "/login"; }}
      >
        <LogIn className="w-3.5 h-3.5" />
        Sign in with Email
      </Button>
    </div>
  );
}