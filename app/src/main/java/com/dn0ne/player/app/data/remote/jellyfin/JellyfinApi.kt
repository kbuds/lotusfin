package com.dn0ne.player.app.data.remote.jellyfin

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** Everything needed to talk to a server as a signed-in user. The password is never kept. */
@Serializable
data class JellyfinSession(
    val serverUrl: String,
    val userId: String,
    val userName: String,
    val accessToken: String
)

@Serializable
data class JellyfinItem(
    @SerialName("Id") val id: String,
    @SerialName("Name") val name: String? = null,
    @SerialName("Album") val album: String? = null,
    @SerialName("AlbumId") val albumId: String? = null,
    @SerialName("AlbumArtist") val albumArtist: String? = null,
    @SerialName("AlbumPrimaryImageTag") val albumImageTag: String? = null,
    @SerialName("Artists") val artists: List<String>? = null,
    @SerialName("Genres") val genres: List<String>? = null,
    @SerialName("ImageTags") val imageTags: Map<String, String>? = null,
    @SerialName("ProductionYear") val year: Int? = null,
    @SerialName("IndexNumber") val trackNumber: Int? = null,
    @SerialName("ParentIndexNumber") val discNumber: Int? = null,
    @SerialName("RunTimeTicks") val runTimeTicks: Long? = null,
    @SerialName("Container") val container: String? = null,
    @SerialName("DateCreated") val dateCreated: String? = null
)

@Serializable
data class JellyfinLyricLine(
    @SerialName("Text") val text: String = "",
    @SerialName("Start") val startTicks: Long? = null
)

enum class JellyfinError {
    InvalidAddress,
    Unreachable,
    InsecureConnection,
    NotJellyfin,
    WrongCredentials,
    SessionExpired,
    Server
}

class JellyfinException(
    val error: JellyfinError,
    cause: Throwable? = null
) : IOException(error.name, cause)

enum class StreamQuality(val bitrate: Int?) {
    Original(null),
    High(320_000),
    Medium(192_000),
    Low(128_000)
}

enum class PlaybackReport(val path: String) {
    Started("/Sessions/Playing"),
    Progress("/Sessions/Playing/Progress"),
    Stopped("/Sessions/Playing/Stopped")
}

/**
 * Minimal blocking Jellyfin client. Call it off the main thread.
 *
 * It uses [HttpURLConnection] on purpose: that is the same network stack ExoPlayer streams through,
 * so a server that accepts the sign-in is also one that can be streamed from.
 */
class JellyfinApi(
    deviceId: String,
    deviceName: String,
    appVersion: String
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val deviceId = deviceId.headerSafe()
    private val clientInfo = "MediaBrowser Client=\"Lotus Jellyfin\", " +
            "Device=\"${deviceName.headerSafe().ifBlank { "Android" }}\", " +
            "DeviceId=\"${this.deviceId}\", Version=\"${appVersion.headerSafe()}\""

    fun authorization(token: String? = null): String =
        if (token == null) clientInfo else "$clientInfo, Token=\"$token\""

    fun signIn(address: String, userName: String, password: String): JellyfinSession {
        val serverUrl = findServer(address)
        val body = json.encodeToString(Credentials(userName, password))
        val response = try {
            request("$serverUrl/Users/AuthenticateByName", body = body)
        } catch (e: JellyfinException) {
            throw if (e.error == JellyfinError.SessionExpired) {
                JellyfinException(JellyfinError.WrongCredentials, e)
            } else e
        }
        val result = parse<AuthenticationResult>(response)
        return JellyfinSession(
            serverUrl = serverUrl,
            userId = result.user.id,
            userName = result.user.name,
            accessToken = result.accessToken
        )
    }

    fun signOut(session: JellyfinSession) {
        request("${session.serverUrl}/Sessions/Logout", session.accessToken, body = "")
    }

    fun getTracks(session: JellyfinSession, pageSize: Int = 500): List<JellyfinItem> {
        val items = LinkedHashMap<String, JellyfinItem>()
        var startIndex = 0
        while (true) {
            val url = session.serverUrl + "/Items" + query(
                "userId" to session.userId,
                "includeItemTypes" to "Audio",
                "recursive" to "true",
                "fields" to "Genres,DateCreated",
                "enableImageTypes" to "Primary",
                "enableUserData" to "false",
                "sortBy" to "SortName",
                "sortOrder" to "Ascending",
                "startIndex" to startIndex.toString(),
                "limit" to pageSize.toString()
            )
            val page = parse<ItemsPage>(request(url, session.accessToken))
            page.items.forEach { items[it.id] = it }
            startIndex += page.items.size
            if (page.items.isEmpty() || startIndex >= page.total) break
        }
        return items.values.toList()
    }

    /** Returns null when the track has no lyrics, or the server is too old to serve them. */
    fun getLyrics(session: JellyfinSession, itemId: String): List<JellyfinLyricLine>? {
        val response = requestOrNull("${session.serverUrl}/Audio/$itemId/Lyrics", session.accessToken)
            ?: return null
        return parse<LyricsResponse>(response).lines.takeIf { it.isNotEmpty() }
    }

    fun reportPlayback(
        session: JellyfinSession,
        report: PlaybackReport,
        itemId: String,
        positionMs: Long,
        isPaused: Boolean
    ) {
        val body = json.encodeToString(
            PlaybackInfo(
                itemId = itemId,
                positionTicks = positionMs.coerceAtLeast(0) * TICKS_PER_MS,
                isPaused = isPaused
            )
        )
        request(session.serverUrl + report.path, session.accessToken, body = body)
    }

    /**
     * The server sends the file untouched when its format is listed and it fits the bitrate, and
     * converts it to MP3 otherwise (ALAC, WMA, APE and the like are not playable on most phones).
     */
    fun streamUrl(session: JellyfinSession, itemId: String, quality: StreamQuality): String =
        "${session.serverUrl}/Audio/$itemId/universal" + query(
            "userId" to session.userId,
            "deviceId" to deviceId,
            "container" to DIRECT_PLAY_CONTAINERS,
            "maxStreamingBitrate" to (quality.bitrate ?: UNLIMITED_BITRATE).toString(),
            "audioBitRate" to (quality.bitrate ?: 320_000).toString(),
            "audioCodec" to "mp3",
            "transcodingContainer" to "mp3",
            "transcodingProtocol" to "http"
        )

    fun imageUrl(session: JellyfinSession, itemId: String, tag: String?): String =
        "${session.serverUrl}/Items/$itemId/Images/Primary" + query(
            "maxWidth" to "800",
            "maxHeight" to "800",
            "quality" to "90",
            "tag" to tag
        )

    /** Turns what the user typed into a base URL that answers as a Jellyfin server. */
    private fun findServer(address: String): String {
        val candidates = serverCandidates(address)
        if (candidates.isEmpty()) throw JellyfinException(JellyfinError.InvalidAddress)

        var failure: JellyfinException? = null
        for (candidate in candidates) {
            try {
                return probe(candidate)
            } catch (e: JellyfinException) {
                failure = e
            }
        }
        // https did not work and plain http was not tried, because the host is on the internet.
        val triedHttp = candidates.any { it.startsWith("http://") }
        val typedScheme = "://" in address
        if (!triedHttp && !typedScheme && failure?.error == JellyfinError.Unreachable) {
            throw JellyfinException(JellyfinError.InsecureConnection, failure)
        }
        throw failure!!
    }

    private fun probe(baseUrl: String): String {
        var base = baseUrl
        repeat(4) {
            val connection = open(base + PROBE_PATH)
            connection.instanceFollowRedirects = false
            try {
                val code = connection.responseCode
                if (code in 300..399) {
                    val location = connection.getHeaderField("Location")
                        ?: throw JellyfinException(JellyfinError.NotJellyfin)
                    val target = URL(URL(base + PROBE_PATH), location)
                    // The password goes to this address next, so stay on the host the user typed.
                    if (!target.host.equals(URL(base).host, ignoreCase = true) ||
                        !target.path.endsWith(PROBE_PATH) ||
                        (base.startsWith("https://") && target.protocol != "https")
                    ) {
                        throw JellyfinException(JellyfinError.NotJellyfin)
                    }
                    base = target.toString().substringBefore('?').removeSuffix(PROBE_PATH)
                    return@repeat
                }
                if (code != 200) throw JellyfinException(JellyfinError.NotJellyfin)
                val info = parse<ServerInfo>(connection.inputStream.use { it.readUtf8() })
                if (info.id.isNullOrBlank()) throw JellyfinException(JellyfinError.NotJellyfin)
                return base
            } catch (e: JellyfinException) {
                throw e
            } catch (e: IOException) {
                throw JellyfinException(JellyfinError.Unreachable, e)
            } finally {
                connection.disconnect()
            }
        }
        throw JellyfinException(JellyfinError.NotJellyfin)
    }

    private fun request(url: String, token: String? = null, body: String? = null): String =
        requestOrNull(url, token, body) ?: throw JellyfinException(JellyfinError.Server)

    /** GET, or POST when [body] is given. Returns null for 404. */
    private fun requestOrNull(url: String, token: String? = null, body: String? = null): String? {
        val connection = open(url)
        try {
            connection.setRequestProperty("Authorization", authorization(token))
            if (body != null) {
                connection.requestMethod = "POST"
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json")
                val bytes = body.toByteArray(Charsets.UTF_8)
                connection.outputStream.use { it.write(bytes) }
            }
            return when (connection.responseCode) {
                in 200..299 -> connection.inputStream.use { it.readUtf8() }
                401, 403 -> throw JellyfinException(JellyfinError.SessionExpired)
                404 -> null
                else -> throw JellyfinException(JellyfinError.Server)
            }
        } catch (e: JellyfinException) {
            throw e
        } catch (e: IOException) {
            throw JellyfinException(JellyfinError.Unreachable, e)
        } finally {
            connection.disconnect()
        }
    }

    private fun open(url: String): HttpURLConnection {
        val connection = try {
            URL(url).openConnection() as HttpURLConnection
        } catch (e: IOException) {
            throw JellyfinException(JellyfinError.InvalidAddress, e)
        }
        return connection.apply {
            connectTimeout = 10_000
            readTimeout = 60_000
            setRequestProperty("Accept", "application/json")
        }
    }

    private inline fun <reified T> parse(text: String): T = try {
        json.decodeFromString<T>(text)
    } catch (e: SerializationException) {
        throw JellyfinException(JellyfinError.NotJellyfin, e)
    } catch (e: IllegalArgumentException) {
        throw JellyfinException(JellyfinError.NotJellyfin, e)
    }

    @Serializable
    private data class Credentials(
        @SerialName("Username") val userName: String,
        @SerialName("Pw") val password: String
    )

    @Serializable
    private data class AuthenticationResult(
        @SerialName("User") val user: User,
        @SerialName("AccessToken") val accessToken: String
    )

    @Serializable
    private data class User(
        @SerialName("Id") val id: String,
        @SerialName("Name") val name: String = ""
    )

    @Serializable
    private data class ServerInfo(@SerialName("Id") val id: String? = null)

    @Serializable
    private data class ItemsPage(
        @SerialName("Items") val items: List<JellyfinItem> = emptyList(),
        @SerialName("TotalRecordCount") val total: Int = 0
    )

    @Serializable
    private data class LyricsResponse(
        @SerialName("Lyrics") val lines: List<JellyfinLyricLine> = emptyList()
    )

    @Serializable
    private data class PlaybackInfo(
        @SerialName("ItemId") val itemId: String,
        @SerialName("PositionTicks") val positionTicks: Long,
        @SerialName("IsPaused") val isPaused: Boolean
    )

    companion object {
        const val TICKS_PER_MS = 10_000L
        private const val UNLIMITED_BITRATE = 140_000_000
        private const val PROBE_PATH = "/System/Info/Public"
        private const val DIRECT_PLAY_CONTAINERS =
            "mp3,flac,aac,opus,ogg,oga,wav,webma,webm|opus,webm|vorbis,m4a|aac,m4b|aac,mp4|aac"

        /**
         * Without a scheme, https is tried first. Plain http is only a fallback for hosts on a
         * private network, so a password is never silently sent in the clear over the internet.
         */
        fun serverCandidates(address: String): List<String> {
            val trimmed = address.trim().trimEnd('/').removeSuffix("/web/index.html").removeSuffix("/web")
            if (trimmed.isEmpty() || trimmed.any { it.isWhitespace() }) return emptyList()
            val candidates = when {
                trimmed.startsWith("http://", ignoreCase = true) ||
                        trimmed.startsWith("https://", ignoreCase = true) -> {
                    listOf(trimmed.substringBefore("://").lowercase() + "://" + trimmed.substringAfter("://"))
                }

                "://" in trimmed -> return emptyList()
                isPrivateHost(trimmed) -> listOf("https://$trimmed", "http://$trimmed")
                else -> listOf("https://$trimmed")
            }
            return candidates.filter {
                try {
                    URL(it).host.isNotEmpty()
                } catch (_: IOException) {
                    false
                }
            }
        }

        private fun isPrivateHost(address: String): Boolean {
            val authority = address.substringBefore('/')
            if (authority.startsWith("[")) {
                val ip = authority.drop(1).lowercase()
                return ip.startsWith("fc") || ip.startsWith("fd") || ip.startsWith("fe80") || ip.startsWith("::1]")
            }
            val host = authority.substringBefore(':').lowercase()
            val octets = host.split('.').map { it.toIntOrNull() }
            if (octets.size == 4 && octets.all { it != null && it in 0..255 }) {
                val (a, b) = octets.map { it!! }
                return a == 10 || a == 127 ||
                        (a == 192 && b == 168) ||
                        (a == 172 && b in 16..31) ||
                        (a == 169 && b == 254) ||
                        (a == 100 && b in 64..127)
            }
            return '.' !in host || listOf(".local", ".lan", ".home", ".internal", ".home.arpa")
                .any { host.endsWith(it) }
        }

        private fun query(vararg parameters: Pair<String, String?>): String = parameters
            .filter { it.second != null }
            .joinToString("&", prefix = "?") { (name, value) ->
                name + "=" + URLEncoder.encode(value, "UTF-8")
            }

        private fun String.headerSafe() =
            filter { it in 'a'..'z' || it in 'A'..'Z' || it in '0'..'9' || it in " -_." }.trim()

        private fun java.io.InputStream.readUtf8() = readBytes().toString(Charsets.UTF_8)
    }
}
