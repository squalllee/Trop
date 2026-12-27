package com.trop.android.data

import android.content.Context
import android.content.SharedPreferences
import android.webkit.CookieManager
import java.security.MessageDigest

class AuthCookieStore(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences("trop_auth", Context.MODE_PRIVATE)

    var cookieHeader: String?
        get() = prefs.getString(KEY_COOKIES, null)
        set(value) = prefs.edit().putString(KEY_COOKIES, value).apply()

    val isSignedIn: Boolean
        get() = !extractSapisid().isNullOrBlank()

    fun extractSapisid(): String? {
        val raw = cookieHeader ?: return null
        val pairs = raw.split(";")
        for (pair in pairs) {
            val trimmed = pair.trim()
            if (trimmed.startsWith("SAPISID=")) {
                return trimmed.removePrefix("SAPISID=").trim()
            }
            if (trimmed.startsWith("__Secure-3PAPISID=")) {
                return trimmed.removePrefix("__Secure-3PAPISID=").trim()
            }
        }
        return null
    }

    /** Generates YouTube InnerTube SAPISIDHASH Authorization header when signed in. */
    fun buildAuthorizationHeader(origin: String = "https://music.youtube.com"): String? {
        val sapisid = extractSapisid() ?: return null
        val timestamp = (System.currentTimeMillis() / 1000L).toString()
        val input = "$timestamp $sapisid $origin"
        val digest = MessageDigest.getInstance("SHA-1").digest(input.toByteArray(Charsets.UTF_8))
        val hex = digest.joinToString("") { "%02x".format(it) }
        return "SAPISIDHASH ${timestamp}_$hex"
    }

    fun clear() {
        prefs.edit().remove(KEY_COOKIES).apply()
        try {
            val manager = CookieManager.getInstance()
            manager.removeAllCookies(null)
            manager.flush()
        } catch (_: Exception) {
        }
    }

    companion object {
        private const val KEY_COOKIES = "ytm_cookies"
    }
}
