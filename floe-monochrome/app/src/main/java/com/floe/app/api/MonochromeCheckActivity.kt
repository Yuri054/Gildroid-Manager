package com.floe.app.api

import android.app.Activity
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.webkit.JavascriptInterface
import android.webkit.WebView

/**
 * The transparent screen that runs Monochrome's Cloudflare Turnstile check. It only
 * shows Cloudflare's widget when Cloudflare wants a tap; an automatic pass draws nothing
 * and the activity finishes at once. [MonochromeChallenge] waits for the token.
 */
class MonochromeCheckActivity : Activity() {
    private var webView: WebView? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        val view = WebView(this)
        webView = view
        view.setBackgroundColor(Color.TRANSPARENT)
        view.settings.javaScriptEnabled = true
        view.settings.domStorageEnabled = true
        view.settings.javaScriptCanOpenWindowsAutomatically = true
        view.settings.userAgentString = Monochrome.BROWSER_UA
        view.addJavascriptInterface(object {
            @JavascriptInterface
            fun onToken(token: String) {
                MonochromeChallenge.deliver(token)
                finishQuietly()
            }

            @JavascriptInterface
            fun onError(message: String) {
                MonochromeChallenge.deliver(null)
                finishQuietly()
            }
        }, "Android")
        setContentView(view)
        view.loadDataWithBaseURL(Monochrome.WEB_ORIGIN, MonochromeChallenge.html(), "text/html", "UTF-8", null)
    }

    private fun finishQuietly() {
        runOnUiThread {
            if (!isFinishing) {
                finish()
                @Suppress("DEPRECATION")
                overridePendingTransition(0, 0)
            }
        }
    }

    override fun onDestroy() {
        // Back pressed, or the phone took the activity away: let the waiter fail.
        MonochromeChallenge.deliver(null)
        webView?.destroy()
        webView = null
        super.onDestroy()
    }
}
