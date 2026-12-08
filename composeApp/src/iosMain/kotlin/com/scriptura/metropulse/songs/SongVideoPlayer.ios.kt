package com.scriptura.metropulse.songs

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.UIKitView
import kotlinx.cinterop.ExperimentalForeignApi
import platform.CoreGraphics.CGRectMake
import platform.Foundation.NSString
import platform.Foundation.NSURL
import platform.Foundation.create
import platform.Foundation.NSUTF8StringEncoding
import platform.WebKit.WKWebView
import platform.WebKit.WKWebViewConfiguration
import platform.WebKit.WKUserContentController
import platform.WebKit.WKAudiovisualMediaTypes

/* iOS in-app YouTube embed — WKWebView with inline autoplay enabled
 * (allowsInlineMediaPlayback + no user-gesture requirement), the same
 * youtube-nocookie iframe the web version embeds. */

@OptIn(ExperimentalForeignApi::class)
@Composable
actual fun SongVideoPlayer(videoId: String, modifier: Modifier) {
    UIKitView(
        modifier = modifier,
        factory = {
            val config = WKWebViewConfiguration().apply {
                allowsInlineMediaPlayback = true
                mediaTypesRequiringUserActionForPlayback = WKAudiovisualMediaTypes.WKAudiovisualMediaTypeNone
                userContentController = WKUserContentController()
            }
            val web = WKWebView(CGRectMake(0.0, 0.0, 300.0, 300.0), configuration = config)
            web.accessibilityIdentifier = videoId
            loadEmbed(web, videoId)
            web
        },
        update = { web ->
            if ((web.accessibilityIdentifier ?: "") != videoId) {
                web.accessibilityIdentifier = videoId
                loadEmbed(web, videoId)
            }
        },
    )
}

@OptIn(ExperimentalForeignApi::class)
private fun loadEmbed(web: WKWebView, videoId: String) {
    val html = NSString.create(string = embedHtml(videoId))
    web.loadHTMLString(html, baseURL = NSURL.URLWithString("https://www.youtube-nocookie.com/"))
}
