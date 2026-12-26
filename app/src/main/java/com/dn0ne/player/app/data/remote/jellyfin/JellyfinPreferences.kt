package com.dn0ne.player.app.data.remote.jellyfin

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID

/** Kept in its own file, which the backup rules exclude because it holds the access token. */
class JellyfinPreferences(context: Context) {
    private val sharedPreferences = context.getSharedPreferences("jellyfin", Context.MODE_PRIVATE)

    private val sessionKey = "session"
    private val qualityKey = "stream-quality"
    private val deviceIdKey = "device-id"

    val deviceId: String = sharedPreferences.getString(deviceIdKey, null)
        ?: UUID.randomUUID().toString().also {
            sharedPreferences.edit().putString(deviceIdKey, it).apply()
        }

    private val _session = MutableStateFlow(readSession())
    val session = _session.asStateFlow()
    fun updateSession(value: JellyfinSession?) {
        _session.update { value }
        sharedPreferences.edit()
            .putString(sessionKey, value?.let { Json.encodeToString(it) })
            .apply()
    }

    private val _quality = MutableStateFlow(
        StreamQuality.entries.firstOrNull {
            it.name == sharedPreferences.getString(qualityKey, null)
        } ?: StreamQuality.Original
    )
    val quality = _quality.asStateFlow()
    fun updateQuality(value: StreamQuality) {
        _quality.update { value }
        sharedPreferences.edit().putString(qualityKey, value.name).apply()
    }

    private fun readSession(): JellyfinSession? = try {
        sharedPreferences.getString(sessionKey, null)
            ?.let { Json.decodeFromString<JellyfinSession>(it) }
    } catch (_: IllegalArgumentException) {
        null
    }
}
