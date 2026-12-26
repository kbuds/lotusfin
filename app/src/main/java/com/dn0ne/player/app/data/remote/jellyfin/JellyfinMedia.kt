package com.dn0ne.player.app.data.remote.jellyfin

import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import com.dn0ne.player.app.domain.track.Track
import java.text.ParseException
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

/*
 * Jellyfin media is identified inside the app as jellyfin://track/<id> and
 * jellyfin://image/<id>?tag=<tag>. These are turned into real requests only when something is
 * loaded, so saved queues and playlists never contain the server address or the access token,
 * and keep working after signing in again or changing the stream quality.
 */
private const val SCHEME = "jellyfin"
private const val TRACK = "track"
private const val IMAGE = "image"

val Uri.isJellyfin: Boolean
    get() = scheme == SCHEME

val Uri.jellyfinTrackId: String?
    get() = lastPathSegment.takeIf { isJellyfin && host == TRACK }

val Uri.jellyfinImageId: String?
    get() = lastPathSegment.takeIf { isJellyfin && host == IMAGE }

val Track.isJellyfin: Boolean
    get() = uri.isJellyfin

/** Must give an equal result for equal input: queues are matched by comparing media items. */
fun buildTrackMediaItem(
    uri: Uri,
    coverArtUri: Uri,
    title: String?,
    artist: String?,
    album: String?,
    albumArtist: String?
): MediaItem {
    if (!uri.isJellyfin) return MediaItem.fromUri(uri)

    return MediaItem.Builder()
        .setMediaId(uri.toString())
        .setUri(uri)
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(title)
                .setArtist(artist)
                .setAlbumTitle(album)
                .setAlbumArtist(albumArtist)
                .setArtworkUri(coverArtUri.takeIf { it.jellyfinImageId != null })
                .build()
        )
        .build()
}

fun Track.matches(other: MediaItem?): Boolean =
    other != null && (mediaItem == other ||
            (mediaItem.mediaId.isNotEmpty() && mediaItem.mediaId == other.mediaId))

fun JellyfinItem.toTrack(): Track {
    val uri = Uri.Builder().scheme(SCHEME).authority(TRACK).appendPath(id).build()
    val ownImageTag = imageTags?.get("Primary")
    // Album art first: one cached image then serves the whole album.
    val coverArtUri = when {
        albumId != null && albumImageTag != null -> imageUri(albumId, albumImageTag)
        ownImageTag != null -> imageUri(id, ownImageTag)
        else -> Uri.parse("$SCHEME://none")
    }
    val artist = artists?.filter { it.isNotBlank() }?.joinToString(", ")?.ifBlank { null }
        ?: albumArtist
    val genre = genres?.joinToString(", ")?.ifBlank { null }

    return Track(
        uri = uri,
        mediaItem = buildTrackMediaItem(uri, coverArtUri, name, artist, album, albumArtist),
        coverArtUri = coverArtUri,
        duration = ((runTimeTicks ?: 0L) / JellyfinApi.TICKS_PER_MS)
            .coerceIn(0L, Int.MAX_VALUE.toLong()).toInt(),
        size = 0L,
        dateModified = parseDate(dateCreated),
        data = listOf(
            "Jellyfin",
            albumArtist ?: artist ?: "Unknown artist",
            album ?: "Unknown album",
            (name ?: id)
        ).joinToString("/") { it.replace('/', '_') } + "." + (container?.substringBefore(',') ?: "audio"),

        title = name,
        artist = artist,
        album = album,
        albumArtist = albumArtist,
        genre = genre,
        year = year?.toString(),
        // Same scheme as MediaStore, so that multi-disc albums sort correctly.
        trackNumber = trackNumber?.let {
            val disc = discNumber ?: 0
            if (disc > 1) disc * 1000 + it else it
        }?.toString()
    )
}

private fun imageUri(id: String, tag: String): Uri = Uri.Builder()
    .scheme(SCHEME)
    .authority(IMAGE)
    .appendPath(id)
    .appendQueryParameter("tag", tag)
    .build()

/** Seconds since the epoch. java.time needs API 26, and the app supports 24. */
private fun parseDate(date: String?): Long {
    if (date == null || date.length < 19) return 0L
    return try {
        SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US)
            .apply { timeZone = TimeZone.getTimeZone("UTC") }
            .parse(date.take(19))
            ?.time?.div(1000)?.coerceAtLeast(0L) ?: 0L
    } catch (_: ParseException) {
        0L
    }
}
