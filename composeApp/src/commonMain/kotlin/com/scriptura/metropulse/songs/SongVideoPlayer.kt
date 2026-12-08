package com.scriptura.metropulse.songs

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/* In-app YouTube playback for song videos — the exact embed the web app
 * uses (SongInlineMedia): a youtube-nocookie iframe with autoplay, rel=0
 * and playsinline, so videos play INSIDE the app like on the website,
 * never in an external browser. Android → WebView, iOS → WKWebView. */

@Composable
expect fun SongVideoPlayer(videoId: String, modifier: Modifier)

/** The embed page both platforms load — the same youtube-nocookie iframe the
 *  website uses (autoplay, rel=0, playsinline). */
internal fun embedHtml(videoId: String): String = """<!DOCTYPE html><html><head>
<meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no">
<style>html,body{margin:0;padding:0;background:#000;height:100%;overflow:hidden}
.wrap{position:fixed;inset:0}
iframe{position:absolute;inset:0;width:100%;height:100%;border:0}</style>
</head><body><div class="wrap">
<iframe src="https://www.youtube-nocookie.com/embed/$videoId?autoplay=1&rel=0&playsinline=1"
 allow="autoplay; encrypted-media; picture-in-picture" allowfullscreen></iframe>
</div></body></html>"""
