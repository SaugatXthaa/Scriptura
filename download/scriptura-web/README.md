# ScripturaTuna — full website version

The complete app as one self-contained static page (no build step): Daily verse,
Bible (16 translations), Songs with word-anchored chords, the full Guitar suite
(tuner with your headstock images / chord library / metronome), Community demo
and a working Settings screen.

## Deploy on Render
1. Push this folder to a repo (contains render.yaml) -> New -> Blueprint -> Apply
2. Or: New -> Static Site, Build command: (empty), Publish directory: `.`

## Notes
- The Bible reads live from bible.helloao.org / bible-api.com / godlytalias
  (NNRV). Audit (Dec 2026): all 66 books verified available in all 16
  translations — see BIBLE_AUDIT.txt.
- Friends/Chats/Group Call need the Base44 account backend; the demo shows the
  same screens with local sample data.
- The tuner microphone needs https — Render provides it automatically.
