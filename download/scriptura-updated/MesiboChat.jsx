import { useState, useRef, useEffect } from "react";
import { ArrowLeft, Send, Paperclip, Phone, Video, Image as ImageIcon, X, FileText, MessageCircle } from "lucide-react";
import { cn } from "@/lib/utils";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";

export default function MesiboChat({ contact, messages, onBack, onSend, onSendFile, onCall, connectionStatus, api }) {
  const [input, setInput] = useState("");
  const [showAttach, setShowAttach] = useState(false);
  const [showCallOverlay, setShowCallOverlay] = useState(false);
  const [callType, setCallType] = useState(null); // "audio" | "video"
  const messagesEndRef = useRef(null);
  const fileInputRef = useRef(null);
  const imageInputRef = useRef(null);
  const videoInputRef = useRef(null);

  // Auto-scroll to bottom on new messages
  useEffect(() => {
    messagesEndRef.current?.scrollIntoView({ behavior: "smooth" });
  }, [messages.length]);

  const handleSend = () => {
    if (!input.trim()) return;
    onSend(input);
    setInput("");
  };

  const handleKeyDown = (e) => {
    if (e.key === "Enter" && !e.shiftKey) {
      e.preventDefault();
      handleSend();
    }
  };

  const handleFileSelect = (e, type) => {
    const file = e.target.files?.[0];
    if (file) {
      onSendFile(file);
    }
    e.target.value = "";
    setShowAttach(false);
  };

  const handleCall = (video) => {
    setCallType(video ? "video" : "audio");
    setShowCallOverlay(true);
    onCall(video);
  };

  const handleEndCall = () => {
    try {
      if (api) api.hangup();
    } catch (_) {}
    setShowCallOverlay(false);
    setCallType(null);
  };

  const formatTime = (ts) => {
    if (!ts) return "";
    return new Date(ts).toLocaleTimeString([], { hour: "2-digit", minute: "2-digit" });
  };

  const renderMessageContent = (msg) => {
    // File/image/video message
    if (msg.fileUrl || msg.fileType) {
      const type = msg.fileType || "file";
      if (type === "image" || (msg.fileUrl && msg.fileName && msg.fileName.match(/\.(jpg|jpeg|png|gif|webp)$/i))) {
        return (
          <img src={msg.fileUrl} alt={msg.fileName || "image"} className="max-w-[200px] max-h-[200px] rounded-lg" />
        );
      }
      if (type === "video" || (msg.fileUrl && msg.fileName && msg.fileName.match(/\.(mp4|webm|mov)$/i))) {
        return <video src={msg.fileUrl} controls className="max-w-[200px] max-h-[200px] rounded-lg" />;
      }
      if (type === "audio" || (msg.fileUrl && msg.fileName && msg.fileName.match(/\.(mp3|wav|ogg|m4a)$/i))) {
        return <audio src={msg.fileUrl} controls className="w-[200px]" />;
      }
      return (
        <div className="flex items-center gap-2 bg-muted/60 rounded-lg p-2 max-w-[200px]">
          <FileText className="w-8 h-8 text-primary shrink-0" />
          <div className="min-w-0">
            <p className="text-xs font-body font-medium truncate">{msg.fileName || "File"}</p>
            <a href={msg.fileUrl} download={msg.fileName} className="text-[10px] text-primary underline">Download</a>
          </div>
        </div>
      );
    }
    // Text message
    return <p className="text-sm font-body leading-relaxed break-words whitespace-pre-wrap">{msg.message}</p>;
  };

  return (
    <div className="flex flex-col h-screen bg-background">
      {/* Hidden call media elements */}
      <video id="mesibo-local-video" className="hidden" playsInline autoPlay muted />
      <video id="mesibo-remote-video" className="hidden" playsInline autoPlay />
      <audio id="mesibo-audio-player" className="hidden" autoPlay />

      {/* Call overlay */}
      {showCallOverlay && (
        <div className="fixed inset-0 z-[90] bg-black flex flex-col items-center justify-between p-6">
          <div className="text-center mt-8">
            <div className="w-20 h-20 rounded-full bg-primary/20 flex items-center justify-center text-2xl font-body font-bold text-primary mx-auto mb-3">
              {(contact.full_name || contact.email || "?").charAt(0).toUpperCase()}
            </div>
            <p className="text-white text-lg font-body font-semibold">{contact.full_name || contact.email}</p>
            <p className="text-white/60 text-sm font-body mt-1">
              {callType === "video" ? "Video call" : "Voice call"} · Connecting...
            </p>
          </div>

          {callType === "video" && (
            <div className="w-full max-w-md aspect-video rounded-2xl overflow-hidden bg-white/5 relative">
              <video id="mesibo-remote-video-full" playsInline autoPlay className="w-full h-full object-cover" />
              <video id="mesibo-local-video-full" playsInline autoPlay muted className="absolute bottom-2 right-2 w-20 h-28 rounded-lg object-cover border-2 border-white/20" />
            </div>
          )}

          <div className="flex items-center gap-4 mb-8">
            <button
              onClick={handleEndCall}
              className="w-14 h-14 rounded-full bg-red-500 flex items-center justify-center text-white hover:bg-red-600 transition-colors"
            >
              <Phone className="w-6 h-6 rotate-[135deg]" />
            </button>
          </div>
        </div>
      )}

      {/* Chat header */}
      <div className="flex items-center gap-3 px-3 py-2.5 border-b border-border/50 bg-card/80 backdrop-blur-sm shrink-0">
        <button onClick={onBack} className="p-1 -ml-1 text-muted-foreground hover:text-foreground transition-colors">
          <ArrowLeft className="w-5 h-5" />
        </button>
        <div className="w-9 h-9 rounded-full bg-primary/10 flex items-center justify-center shrink-0 text-primary font-body font-semibold text-sm">
          {(contact.full_name || contact.email || "?").charAt(0).toUpperCase()}
        </div>
        <div className="flex-1 min-w-0">
          <p className="text-sm font-body font-semibold text-foreground truncate">{contact.full_name || contact.email}</p>
          <p className="text-[10px] text-muted-foreground font-body">
            {connectionStatus === "connected" ? "Online" : "Connecting..."}
          </p>
        </div>
        <button onClick={() => handleCall(false)} className="p-2 text-muted-foreground hover:text-primary transition-colors">
          <Phone className="w-5 h-5" />
        </button>
        <button onClick={() => handleCall(true)} className="p-2 text-muted-foreground hover:text-primary transition-colors">
          <Video className="w-5 h-5" />
        </button>
      </div>

      {/* Messages */}
      <div className="flex-1 overflow-y-auto px-3 py-3 space-y-2">
        {messages.length === 0 ? (
          <div className="flex flex-col items-center justify-center h-full text-muted-foreground gap-2">
            <MessageCircle className="w-10 h-10 opacity-20" />
            <p className="text-sm font-body">No messages yet. Say hello!</p>
          </div>
        ) : (
          messages.map((msg, idx) => {
            const isOutgoing = !msg.incoming;
            return (
              <div key={msg.id || idx} className={cn("flex", isOutgoing ? "justify-end" : "justify-start")}>
                <div className={cn(
                  "max-w-[75%] rounded-2xl px-3 py-2",
                  isOutgoing
                    ? "bg-primary text-primary-foreground rounded-br-sm"
                    : "bg-muted text-foreground rounded-bl-sm"
                )}>
                  {renderMessageContent(msg)}
                  <div className={cn("flex items-center gap-1 mt-0.5", isOutgoing ? "justify-end" : "justify-start")}>
                    <span className={cn("text-[9px]", isOutgoing ? "text-primary-foreground/60" : "text-muted-foreground")}>
                      {formatTime(msg.timestamp)}
                    </span>
                    {isOutgoing && msg.status !== undefined && (
                      <span className={cn("text-[9px]", msg.status >= 2 ? "text-primary-foreground/60" : "text-primary-foreground/40")}>
                        {msg.status >= 3 ? "✓✓" : msg.status >= 1 ? "✓" : "⏱"}
                      </span>
                    )}
                  </div>
                </div>
              </div>
            );
          })
        )}
        <div ref={messagesEndRef} />
      </div>

      {/* Attachment options */}
      {showAttach && (
        <div className="px-3 py-2 border-t border-border/50 bg-card flex items-center gap-3">
          <button onClick={() => imageInputRef.current?.click()} className="flex flex-col items-center gap-1 p-2 rounded-lg hover:bg-muted transition-colors">
            <div className="w-10 h-10 rounded-full bg-purple-500/10 flex items-center justify-center">
              <ImageIcon className="w-5 h-5 text-purple-500" />
            </div>
            <span className="text-[10px] font-body text-muted-foreground">Photo</span>
          </button>
          <button onClick={() => videoInputRef.current?.click()} className="flex flex-col items-center gap-1 p-2 rounded-lg hover:bg-muted transition-colors">
            <div className="w-10 h-10 rounded-full bg-blue-500/10 flex items-center justify-center">
              <Video className="w-5 h-5 text-blue-500" />
            </div>
            <span className="text-[10px] font-body text-muted-foreground">Video</span>
          </button>
          <button onClick={() => fileInputRef.current?.click()} className="flex flex-col items-center gap-1 p-2 rounded-lg hover:bg-muted transition-colors">
            <div className="w-10 h-10 rounded-full bg-orange-500/10 flex items-center justify-center">
              <FileText className="w-5 h-5 text-orange-500" />
            </div>
            <span className="text-[10px] font-body text-muted-foreground">File</span>
          </button>
          <button onClick={() => setShowAttach(false)} className="ml-auto p-2 text-muted-foreground hover:text-foreground">
            <X className="w-5 h-5" />
          </button>
          <input ref={imageInputRef} type="file" accept="image/*" className="hidden" onChange={(e) => handleFileSelect(e, "image")} />
          <input ref={videoInputRef} type="file" accept="video/*" className="hidden" onChange={(e) => handleFileSelect(e, "video")} />
          <input ref={fileInputRef} type="file" className="hidden" onChange={(e) => handleFileSelect(e, "file")} />
        </div>
      )}

      {/* Input bar */}
      <div className="px-3 py-2.5 border-t border-border/50 bg-card flex items-center gap-2 shrink-0">
        <button
          onClick={() => setShowAttach(!showAttach)}
          className="p-2 text-muted-foreground hover:text-primary transition-colors shrink-0"
        >
          <Paperclip className="w-5 h-5" />
        </button>
        <Input
          value={input}
          onChange={(e) => setInput(e.target.value)}
          onKeyDown={handleKeyDown}
          placeholder="Type a message..."
          className="flex-1 bg-muted/50 border-border/40 font-body text-sm rounded-full"
        />
        <button
          onClick={handleSend}
          disabled={!input.trim()}
          className="w-9 h-9 rounded-full bg-primary text-primary-foreground flex items-center justify-center shrink-0 disabled:opacity-40 hover:bg-primary/90 transition-colors"
        >
          <Send className="w-4 h-4" />
        </button>
      </div>
    </div>
  );
}