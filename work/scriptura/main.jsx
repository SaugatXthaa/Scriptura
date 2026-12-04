import React from 'react'
import ReactDOM from 'react-dom/client'
import App from '@/App.jsx'
import '@/index.css'

ReactDOM.createRoot(document.getElementById('root')).render(
  <App />
)

// Service worker registration — self-hosted notifications (prayer reminders,
// call rings) and PWA install support. HTTPS (or localhost) only; failures are
// non-fatal and notifications fall back to the in-page Notification API.
if ('serviceWorker' in navigator && window.isSecureContext) {
  window.addEventListener('load', () => {
    navigator.serviceWorker.register('/sw.js').catch(() => {
      /* SW unavailable (e.g. wrapped WebView without support) — in-page
         notifications still work while the app is open. */
    });
  });
}
