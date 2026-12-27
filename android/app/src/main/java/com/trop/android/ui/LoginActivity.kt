package com.trop.android.ui

import android.annotation.SuppressLint
import android.os.Bundle
import android.webkit.CookieManager
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.ImageButton
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.trop.android.R
import com.trop.android.TropApp
import com.trop.android.data.SettingsStore

class LoginActivity : AppCompatActivity() {

    private lateinit var webView: WebView

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        if (TropApp.instance.settings.themeMode == SettingsStore.THEME_LIGHT) {
            setTheme(R.style.Theme_Trop_Light)
        }
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_login)

        findViewById<ImageButton>(R.id.btnBack).setOnClickListener { finish() }
        findViewById<Button>(R.id.btnDone).setOnClickListener { captureAndFinish() }

        webView = findViewById(R.id.loginWebView)
        CookieManager.getInstance().setAcceptCookie(true)
        CookieManager.getInstance().setAcceptThirdPartyCookies(webView, true)

        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            useWideViewPort = true
            loadWithOverviewMode = true
        }
        webView.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView?, url: String?) {
                super.onPageFinished(view, url)
                val cookies = CookieManager.getInstance().getCookie("https://music.youtube.com")
                if (!cookies.isNullOrBlank()) {
                    TropApp.instance.authStore.cookieHeader = cookies
                }
            }
        }
        webView.loadUrl(LOGIN_URL)
    }

    private fun captureAndFinish() {
        val cookies = CookieManager.getInstance().getCookie("https://music.youtube.com")
        if (!cookies.isNullOrBlank()) {
            TropApp.instance.authStore.cookieHeader = cookies
        }
        CookieManager.getInstance().flush()
        Toast.makeText(
            this,
            if (TropApp.instance.authStore.isSignedIn) R.string.signed_in else R.string.not_signed_in,
            Toast.LENGTH_SHORT
        ).show()
        finish()
    }

    companion object {
        private const val LOGIN_URL =
            "https://accounts.google.com/ServiceLogin?continue=https%3A%2F%2Fmusic.youtube.com%2F"
    }
}
