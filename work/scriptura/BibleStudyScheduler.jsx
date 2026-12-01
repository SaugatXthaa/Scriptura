const db = globalThis.__B44_DB__ || { auth:{ isAuthenticated: async()=>false, me: async()=>null }, entities:new Proxy({}, { get:()=>({ filter:async()=>[], get:async()=>null, create:async()=>({}), update:async()=>({}), delete:async()=>({}) }) }), integrations:{ Core:{ UploadFile:async()=>({ file_url:'' }) } } };

import { useState, useEffect } from "react";

import { Calendar, Clock, Plus, Video, Trash2, X, Users, Bell } from "lucide-react";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Textarea } from "@/components/ui/textarea";
import { cn } from "@/lib/utils";

function generateRoomName() {
  const words = ["faith", "hope", "grace", "light", "truth", "glory", "peace", "joy"];
  const num = Math.floor(Math.random() * 10000);
  return `bible-study-${words[Math.floor(Math.random() * words.length)]}-${num}`;
}

function toCalendarDate(date, time) {
  const dt = new Date(`${date}T${time}:00`);
  return dt.toISOString().replace(/[-:]/g, "").split(".")[0] + "Z";
}

function getCalendarUrl(session) {
  const start = toCalendarDate(session.date, session.time);
  const endDt = new Date(`${session.date}T${session.time}:00`);
  endDt.setMinutes(endDt.getMinutes() + (session.duration || 60));
  const end = endDt.toISOString().replace(/[-:]/g, "").split(".")[0] + "Z";
  const params = new URLSearchParams({
    action: "TEMPLATE",
    text: session.title || "Bible Study",
    dates: `${start}/${end}`,
    details: `${session.description || ""}\n\nJoin the call: ${session.call_url || ""}`,
    location: session.call_url || "Online",
  });
  return `https://calendar.google.com/calendar/render?${params.toString()}`;
}

export default function BibleStudyScheduler() {
  const [sessions, setSessions] = useState([]);
  const [isLoading, setIsLoading] = useState(true);
  const [showForm, setShowForm] = useState(false);

  const [title, setTitle] = useState("");
  const [description, setDescription] = useState("");
  const [date, setDate] = useState("");
  const [time, setTime] = useState("19:00");
  const [duration, setDuration] = useState(60);

  useEffect(() => { loadSessions(); }, []);

  const loadSessions = async () => {
    setIsLoading(true);
    try {
      const data = await db.entities.BibleStudySession.list("-created_date", 50);
      setSessions(data);
    } catch {}
    setIsLoading(false);
  };

  const handleCreate = async () => {
    if (!title.trim() || !date || !time) return;
    const roomName = generateRoomName();
    const callUrl = `https://meet.jit.si/${roomName}`;
    try {
      const created = await db.entities.BibleStudySession.create({
        title: title.trim(),
        description: description.trim(),
        date,
        time,
        duration: Number(duration),
        call_url: callUrl,
        room_name: roomName,
        status: "scheduled",
      });
      setSessions(prev => [created, ...prev]);
      setTitle(""); setDescription(""); setDate(""); setTime("19:00"); setDuration(60);
      setShowForm(false);
    } catch {}
  };

  const deleteSession = async (id) => {
    try {
      await db.entities.BibleStudySession.delete(id);
      setSessions(prev => prev.filter(s => s.id !== id));
    } catch {}
  };

  const now = new Date();
  const upcoming = sessions.filter(s => new Date(`${s.date}T${s.time}:00`) >= now);
  const past = sessions.filter(s => new Date(`${s.date}T${s.time}:00`) < now);

  return (
    <div className="max-w-2xl mx-auto px-4 py-6 space-y-6 pb-24">
      <div className="flex items-center justify-between">
        <div className="flex items-center gap-2">
          <Calendar className="w-5 h-5 text-accent" />
          <h1 className="font-display text-2xl font-bold">Bible Study Sessions</h1>
        </div>
        <Button size="sm" onClick={() => setShowForm(!showForm)} className="gap-1.5">
          {showForm ? <X className="w-3.5 h-3.5" /> : <Plus className="w-3.5 h-3.5" />}
          {showForm ? "Close" : "Schedule"}
        </Button>
      </div>

      {showForm && (
        <div className="rounded-2xl border border-border/50 bg-card p-4 space-y-3 shadow-sm">
          <Input placeholder="Session title (e.g. Gospel of John Study)" value={title} onChange={e => setTitle(e.target.value)} className="font-body" />
          <Textarea placeholder="Description / study topic..." value={description} onChange={e => setDescription(e.target.value)} className="min-h-[70px] font-body resize-none" />
          <div className="grid grid-cols-2 gap-3">
            <div>
              <label className="text-[11px] font-body text-muted-foreground uppercase tracking-wide font-medium mb-1 block">Date</label>
              <Input type="date" value={date} onChange={e => setDate(e.target.value)} className="font-body text-sm" />
            </div>
            <div>
              <label className="text-[11px] font-body text-muted-foreground uppercase tracking-wide font-medium mb-1 block">Time</label>
              <Input type="time" value={time} onChange={e => setTime(e.target.value)} className="font-body text-sm" />
            </div>
          </div>
          <div>
            <label className="text-[11px] font-body text-muted-foreground uppercase tracking-wide font-medium mb-1 block">Duration</label>
            <div className="flex gap-2">
              {[30, 60, 90, 120].map(d => (
                <button key={d} onClick={() => setDuration(d)} className={cn("px-3 py-1.5 rounded-lg text-xs font-body border transition-colors", duration === d ? "bg-primary text-primary-foreground border-primary" : "border-border hover:bg-muted text-muted-foreground")}>
                  {d}m
                </button>
              ))}
            </div>
          </div>
          <Button onClick={handleCreate} disabled={!title.trim() || !date} className="w-full">Schedule Session</Button>
        </div>
      )}

      <section>
        <h2 className="font-display text-lg font-semibold mb-3 flex items-center gap-2">
          <Bell className="w-4 h-4 text-accent" />
          Upcoming Sessions
        </h2>
        {isLoading ? (
          <div className="space-y-2">
            {[1, 2].map(i => <div key={i} className="h-20 bg-muted rounded-xl animate-pulse" />)}
          </div>
        ) : upcoming.length === 0 ? (
          <div className="text-center py-8 text-muted-foreground">
            <Calendar className="w-10 h-10 mx-auto mb-2 opacity-20" />
            <p className="text-sm font-body">No upcoming sessions. Schedule one to get started!</p>
          </div>
        ) : (
          <div className="space-y-3">
            {upcoming.map(s => {
              const calUrl = getCalendarUrl(s);
              const sessionDate = new Date(`${s.date}T${s.time}:00`);
              return (
                <div key={s.id} className="rounded-2xl border border-border/50 bg-card p-4 shadow-sm">
                  <div className="flex items-start justify-between gap-3 mb-2">
                    <div className="flex-1 min-w-0">
                      <h3 className="font-body font-semibold text-sm">{s.title}</h3>
                      {s.description && <p className="text-xs text-muted-foreground mt-1 line-clamp-2">{s.description}</p>}
                    </div>
                    <button onClick={() => deleteSession(s.id)} className="p-1.5 rounded-lg text-muted-foreground hover:text-destructive transition-colors shrink-0">
                      <Trash2 className="w-3.5 h-3.5" />
                    </button>
                  </div>
                  <div className="flex items-center gap-3 text-xs font-body text-muted-foreground mb-3">
                    <span className="flex items-center gap-1">
                      <Calendar className="w-3 h-3" />
                      {sessionDate.toLocaleDateString()}
                    </span>
                    <span className="flex items-center gap-1">
                      <Clock className="w-3 h-3" />
                      {sessionDate.toLocaleTimeString([], { hour: "2-digit", minute: "2-digit" })}
                    </span>
                    <span className="flex items-center gap-1">
                      <Users className="w-3 h-3" />
                      {s.duration}m
                    </span>
                  </div>
                  <div className="flex gap-2">
                    <a href={calUrl} target="_blank" rel="noopener noreferrer" className="flex-1 flex items-center justify-center gap-1.5 px-3 py-2 rounded-xl bg-blue-500 hover:bg-blue-600 text-white text-xs font-semibold transition-colors">
                      <Calendar className="w-3.5 h-3.5" />
                      Add to Calendar
                    </a>
                    <a href={s.call_url} target="_blank" rel="noopener noreferrer" className="flex-1 flex items-center justify-center gap-1.5 px-3 py-2 rounded-xl bg-green-500 hover:bg-green-600 text-white text-xs font-semibold transition-colors">
                      <Video className="w-3.5 h-3.5" />
                      Join Call
                    </a>
                  </div>
                </div>
              );
            })}
          </div>
        )}
      </section>

      {past.length > 0 && (
        <section>
          <h2 className="font-body text-sm font-medium text-muted-foreground uppercase tracking-wide mb-3">Past Sessions</h2>
          <div className="space-y-2">
            {past.slice(0, 5).map(s => (
              <div key={s.id} className="flex items-center gap-3 px-4 py-2.5 rounded-xl border border-border/30 bg-muted/30 opacity-60">
                <Calendar className="w-3.5 h-3.5 text-muted-foreground" />
                <span className="text-xs font-body flex-1 truncate">{s.title}</span>
                <span className="text-[10px] text-muted-foreground">{new Date(`${s.date}T${s.time}:00`).toLocaleDateString()}</span>
              </div>
            ))}
          </div>
        </section>
      )}
    </div>
  );
}