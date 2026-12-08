package com.scriptura.metropulse.songs

import android.annotation.SuppressLint
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView

/* Android in-app YouTube embed. Media plays inline (no external app):
 * javascript enabled, autoplay allowed, DOM storage for the YT player.
 * Base URL is the youtube-nocookie origin so the iframe is same-site. */

@SuppressLint("SetJavaScriptEnabled")
@Composable
actual fun SongVideoPlayer(videoId: String, modifier: Modifier) {
    AndroidView(
        modifier = modifier,
        factory = { context ->
            WebView(context).apply {
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.mediaPlaybackRequiresUserGesture = false
                settings.loadsImagesAutomatically = true
                webViewClient = WebViewClient()
                webChromeClient = WebChromeClient()
                loadDataWithBaseURL(
                    "https://www.youtube-nocookie.com/",
                    embedHtml(videoId),
                    "text/html",
                    "utf-8",
                    null,
                )
            }
        },
        update = { web ->
            val current = web.tag as? String
            if (current != videoId) {
                web.tag = videoId
                web.loadDataWithBaseURL(
                    "https://www.youtube-nocookie.com/",
                    embedHtml(videoId),
                    "text/html",
                    "utf-8",
                    null,
                )
            }
        },
    )
}

internal fun embedHtml(videoId: String): String = """<!DOCTYPE html><html><head>
<meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no">
<style>html,body{margin:0;padding:0;background:#000;height:100%;overflow:hidden}
.wrap{position:fixed;inset:0}
iframe{position:absolute;inset:0;width:100%;height:100%;border:0}</style>
</head><body><div class="wrap">
<iframe src="https://www.youtube-nocookie.com/embed/$videoId?autoplay=1&rel=0&playsinline=1"
 allow="autoplay; encrypted-media; picture-in-picture" allowfullscreen></iframe>
</div></body></html>"""
