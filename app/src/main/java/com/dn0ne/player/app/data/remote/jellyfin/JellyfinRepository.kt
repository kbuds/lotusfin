package com.dn0ne.player.app.data.remote.jellyfin

import android.content.Context
import android.net.Uri
import android.util.Log
import com.dn0ne.player.app.domain.lyrics.Lyrics
import com.dn0ne.player.app.domain.track.Track
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.io.IOException

data class JellyfinSyncState(
    val isSyncing: Boolean = false,
    val error: JellyfinError? = null
)

/** A real request for a jellyfin:// address. */
class JellyfinRequest(val url: String, val headers: Map<String, String>)

class JellyfinRepository(
    context: Context,
    private val preferences: JellyfinPreferences,
    private val api: JellyfinApi
) {
    private val logTag = "Jellyfin"
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    // One at a time, so the server sees started, progress and stopped in the right order.
    @OptIn(ExperimentalCoroutinesApi::class)
    private val reportDispatcher = Dispatchers.IO.limitedParallelism(1)

    private val cacheFile = File(context.filesDir, "jellyfin-library.json")
    private val libraryLock = Any()

    val session = preferences.session
    val quality = preferences.quality

    private val _tracks = MutableStateFlow(emptyList<Track>())
    val tracks = _tracks.asStateFlow()

    private val _syncState = MutableStateFlow(JellyfinSyncState())
    val syncState = _syncState.asStateFlow()

    init {
        scope.launch {
            loadCache()
            syncNow()
        }
    }

    fun updateQuality(quality: StreamQuality) = preferences.updateQuality(quality)

    /** Returns null on success. */
    suspend fun signIn(address: String, userName: String, password: String): JellyfinError? =
        withContext(Dispatchers.IO) {
            try {
                val session = api.signIn(address, userName, password)
                synchronized(libraryLock) {
                    preferences.updateSession(session)
                    _tracks.value = emptyList()
                    _syncState.value = JellyfinSyncState()
                }
                sync()
                null
            } catch (e: JellyfinException) {
                Log.w(logTag, "Sign-in failed: ${e.error}", e.cause)
                e.error
            }
        }

    fun signOut() {
        val session = session.value ?: return
        synchronized(libraryLock) {
            preferences.updateSession(null)
            _tracks.value = emptyList()
            _syncState.value = JellyfinSyncState()
            cacheFile.delete()
        }
        scope.launch {
            try {
                api.signOut(session)
            } catch (e: JellyfinException) {
                Log.w(logTag, "Could not revoke the token on the server: ${e.error}")
            }
        }
    }

    fun sync() {
        scope.launch { syncNow() }
    }

    private fun syncNow() {
        val session = synchronized(libraryLock) {
            val session = session.value ?: return
            if (_syncState.value.isSyncing) return
            _syncState.value = JellyfinSyncState(isSyncing = true)
            session
        }

        var error: JellyfinError? = null
        var items: List<JellyfinItem>? = null
        var tracks: List<Track> = emptyList()
        try {
            items = api.getTracks(session)
            tracks = items.map { it.toTrack() }
        } catch (e: JellyfinException) {
            Log.w(logTag, "Sync failed: ${e.error}", e.cause)
            error = e.error
        }

        synchronized(libraryLock) {
            // The user signed out or switched servers in the meantime.
            if (this.session.value != session) return
            if (items != null) {
                if (tracks != _tracks.value) _tracks.value = tracks
                saveCache(LibraryCache(session.serverUrl, session.userId, items))
            }
            _syncState.value = JellyfinSyncState(error = error)
        }
    }

    /** @throws IOException when signed out. */
    fun resolveTrack(itemId: String): JellyfinRequest {
        val session = session.value ?: throw IOException("Not signed in to Jellyfin")
        return JellyfinRequest(
            url = api.streamUrl(session, itemId, quality.value),
            headers = mapOf("Authorization" to api.authorization(session.accessToken))
        )
    }

    /** Jellyfin serves images without a token. */
    fun resolveImage(uri: Uri): String? {
        val session = session.value ?: return null
        val itemId = uri.jellyfinImageId ?: return null
        return api.imageUrl(session, itemId, uri.getQueryParameter("tag"))
    }

    suspend fun getLyrics(track: Track): Lyrics? = withContext(Dispatchers.IO) {
        val session = session.value ?: return@withContext null
        val itemId = track.uri.jellyfinTrackId ?: return@withContext null
        val lines = try {
            api.getLyrics(session, itemId)
        } catch (e: JellyfinException) {
            Log.w(logTag, "Could not load lyrics: ${e.error}")
            null
        } ?: return@withContext null

        Lyrics(
            uri = track.uri.toString(),
            areFromRemote = false,
            plain = lines.map { it.text },
            synced = lines
                .takeIf { all -> all.all { it.startTicks != null } }
                ?.map { (it.startTicks!! / JellyfinApi.TICKS_PER_MS).toInt() to it.text }
        )
    }

    fun reportPlayback(
        report: PlaybackReport,
        itemId: String,
        positionMs: Long,
        isPaused: Boolean = false
    ) {
        val session = session.value ?: return
        scope.launch(reportDispatcher) {
            try {
                api.reportPlayback(session, report, itemId, positionMs, isPaused)
            } catch (e: JellyfinException) {
                Log.d(logTag, "Playback report failed: ${e.error}")
            }
        }
    }

    private fun loadCache() {
        val session = session.value ?: return
        val cache = try {
            if (!cacheFile.exists()) return
            Json.decodeFromString<LibraryCache>(cacheFile.readText())
        } catch (e: IOException) {
            return
        } catch (e: IllegalArgumentException) {
            return
        }
        if (cache.serverUrl != session.serverUrl || cache.userId != session.userId) return

        val tracks = cache.items.map { it.toTrack() }
        synchronized(libraryLock) {
            if (this.session.value == session && _tracks.value.isEmpty()) _tracks.value = tracks
        }
    }

    private fun saveCache(cache: LibraryCache) {
        try {
            val temp = File(cacheFile.path + ".tmp")
            temp.writeText(Json.encodeToString(cache))
            if (!temp.renameTo(cacheFile)) temp.delete()
        } catch (e: IOException) {
            Log.w(logTag, "Could not save the library", e)
        }
    }

    @Serializable
    private data class LibraryCache(
        val serverUrl: String,
        val userId: String,
        val items: List<JellyfinItem>
    )
}
