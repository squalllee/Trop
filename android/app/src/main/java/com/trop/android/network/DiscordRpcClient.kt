package com.trop.android.network

import com.trop.android.TropApp
import com.trop.android.data.Song
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONObject

/**
 * Lightweight Discord Gateway v10 Rich Presence client using OkHttp WebSocket.
 * Mirrors the presence activity format of iOS Trop/Discord/DiscordRpcManager.swift.
 */
object DiscordRpcClient {

    private var webSocket: WebSocket? = null
    private var lastSeq: Int? = null
    private var pendingSong: Song? = null
    private var pendingIsPlaying: Boolean = false

    fun updatePresence(song: Song?, isPlaying: Boolean) {
        val settings = TropApp.instance.settings
        if (!settings.discordRpcEnabled || settings.discordToken.isBlank()) {
            disconnect()
            return
        }
        pendingSong = song
        pendingIsPlaying = isPlaying
        if (webSocket == null) {
            connect(settings.discordToken)
        } else {
            sendPresencePayload()
        }
    }

    fun disconnect() {
        try {
            webSocket?.close(1000, "Trop playback stopped")
        } catch (_: Exception) {
        }
        webSocket = null
        lastSeq = null
    }

    private fun connect(token: String) {
        val request = Request.Builder()
            .url("wss://gateway.discord.gg/?v=10&encoding=json")
            .build()

        webSocket = HttpClientProvider.client.newWebSocket(request, object : WebSocketListener() {
            override fun onMessage(webSocket: WebSocket, text: String) {
                try {
                    val json = JSONObject(text)
                    val op = json.optInt("op", -1)
                    if (!json.isNull("s")) lastSeq = json.optInt("s")
                    if (op == 10) {
                        val identify = JSONObject()
                            .put("op", 2)
                            .put(
                                "d",
                                JSONObject()
                                    .put("token", token)
                                    .put("intents", 0)
                                    .put(
                                        "properties",
                                        JSONObject()
                                            .put("os", "android")
                                            .put("browser", "Trop")
                                            .put("device", "Trop Android 5.1")
                                    )
                            )
                        webSocket.send(identify.toString())
                        sendPresencePayload()
                    }
                } catch (_: Exception) {
                }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                this@DiscordRpcClient.webSocket = null
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                this@DiscordRpcClient.webSocket = null
            }
        })
    }

    private fun sendPresencePayload() {
        val ws = webSocket ?: return
        val song = pendingSong
        val activities = JSONArray()
        if (song != null && pendingIsPlaying) {
            val appName = TropApp.instance.settings.discordTemplateName.ifBlank { "Trop" }
            activities.put(
                JSONObject()
                    .put("name", appName)
                    .put("type", 2) // Listening
                    .put("details", song.title)
                    .put("state", song.artist)
            )
        }
        val payload = JSONObject()
            .put("op", 3)
            .put(
                "d",
                JSONObject()
                    .put("since", if (pendingIsPlaying) System.currentTimeMillis() else JSONObject.NULL)
                    .put("activities", activities)
                    .put("status", "online")
                    .put("afk", false)
            )
        ws.send(payload.toString())
    }
}
