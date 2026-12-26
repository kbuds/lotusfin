package com.dn0ne.player.app.data.remote.jellyfin

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.ResolvingDataSource

/** Handles jellyfin:// addresses, and everything the default data source does. */
@OptIn(UnstableApi::class)
fun jellyfinDataSourceFactory(
    context: Context,
    repository: JellyfinRepository
): DataSource.Factory = ResolvingDataSource.Factory(
    DefaultDataSource.Factory(context),
    ResolvingDataSource.Resolver { dataSpec ->
        val trackId = dataSpec.uri.jellyfinTrackId
        val imageUrl = repository.resolveImage(dataSpec.uri)
        when {
            trackId != null -> {
                val request = repository.resolveTrack(trackId)
                dataSpec.buildUpon()
                    .setUri(Uri.parse(request.url))
                    .setHttpRequestHeaders(dataSpec.httpRequestHeaders + request.headers)
                    .build()
            }

            imageUrl != null -> dataSpec.withUri(Uri.parse(imageUrl))
            else -> dataSpec
        }
    }
)

/** Tells the server what is playing, which drives play counts and "recently played". */
class JellyfinPlaybackReporter(
    private val player: Player,
    private val repository: JellyfinRepository
) : Player.Listener {
    private val handler = Handler(Looper.getMainLooper())
    private var itemId: String? = null
    private var isStarted = false
    private var lastPosition = 0L

    private val progress = object : Runnable {
        override fun run() {
            report(PlaybackReport.Progress, player.currentPosition)
            handler.postDelayed(this, PROGRESS_INTERVAL_MS)
        }
    }

    override fun onPositionDiscontinuity(
        oldPosition: Player.PositionInfo,
        newPosition: Player.PositionInfo,
        reason: Int
    ) {
        // Comes right before onMediaItemTransition, when the player is already at the new track.
        lastPosition = oldPosition.positionMs
    }

    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
        stop(lastPosition)
        itemId = mediaItem?.localConfiguration?.uri?.jellyfinTrackId
        if (player.isPlaying) start()
    }

    override fun onIsPlayingChanged(isPlaying: Boolean) {
        if (isPlaying) {
            if (isStarted) report(PlaybackReport.Progress, player.currentPosition) else start()
        } else {
            handler.removeCallbacks(progress)
            if (isStarted) {
                report(PlaybackReport.Progress, player.currentPosition, isPaused = !player.playWhenReady)
            }
        }
        if (isPlaying && isStarted) scheduleProgress()
    }

    override fun onPlaybackStateChanged(playbackState: Int) {
        if (playbackState == Player.STATE_ENDED || playbackState == Player.STATE_IDLE) {
            stop(player.currentPosition)
        }
    }

    fun release() {
        stop(player.currentPosition)
        player.removeListener(this)
    }

    private fun start() {
        if (itemId == null) return
        isStarted = true
        report(PlaybackReport.Started, player.currentPosition)
        scheduleProgress()
    }

    private fun stop(position: Long) {
        handler.removeCallbacks(progress)
        if (!isStarted) return
        report(PlaybackReport.Stopped, position)
        isStarted = false
    }

    private fun scheduleProgress() {
        handler.removeCallbacks(progress)
        handler.postDelayed(progress, PROGRESS_INTERVAL_MS)
    }

    private fun report(report: PlaybackReport, position: Long, isPaused: Boolean = false) {
        repository.reportPlayback(report, itemId ?: return, position, isPaused)
    }

    private companion object {
        const val PROGRESS_INTERVAL_MS = 10_000L
    }
}
