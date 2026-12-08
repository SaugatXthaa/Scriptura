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
