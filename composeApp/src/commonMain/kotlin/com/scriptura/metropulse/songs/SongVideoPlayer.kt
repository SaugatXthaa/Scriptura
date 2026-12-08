package com.scriptura.metropulse.songs

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/* In-app YouTube playback for song videos — the exact embed the web app
 * uses (SongInlineMedia): a youtube-nocookie iframe with autoplay, rel=0
 * and playsinline, so videos play INSIDE the app like on the website,
 * never in an external browser. Android → WebView, iOS → WKWebView. */

@Composable
expect fun SongVideoPlayer(videoId: String, modifier: Modifier)
