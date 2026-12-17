package io.github.nevamindhaze.melodia

import android.app.Application
import android.content.ComponentName
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class PlayerViewModel(app: Application) : AndroidViewModel(app) {
    private var controller: MediaController? = null

    var current by mutableStateOf<MediaItem?>(null); private set
    var queue by mutableStateOf<List<MediaItem>>(emptyList()); private set
    var currentIndex by mutableIntStateOf(-1); private set
    var isPlaying by mutableStateOf(false); private set
    var hasNext by mutableStateOf(false); private set
    var shuffle by mutableStateOf(false); private set
    var repeatMode by mutableIntStateOf(Player.REPEAT_MODE_OFF); private set
    var position by mutableLongStateOf(0L); private set
    var duration by mutableLongStateOf(0L); private set
    var error by mutableStateOf<String?>(null)

    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) = sync(player)
        override fun onPlayerError(e: PlaybackException) {
            error = if (e.errorCode == PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS) {
                "YouTube refused the stream. Tap play to retry with a fresh link."
            } else {
                e.cause?.message ?: e.errorCodeName
            }
        }
    }

    private val future = MediaController.Builder(
        app, SessionToken(app, ComponentName(app, PlaybackService::class.java)),
    ).buildAsync()

    init {
        future.addListener({
            controller = future.get().also {
                it.addListener(listener)
                sync(it)
            }
        }, ContextCompat.getMainExecutor(app))
        viewModelScope.launch {
            while (true) {
                controller?.let {
                    position = it.currentPosition
                    duration = it.duration.coerceAtLeast(0L)
                }
                delay(500)
            }
        }
    }

    private fun sync(p: Player) {
        current = p.currentMediaItem
        queue = List(p.mediaItemCount) { p.getMediaItemAt(it) }
        currentIndex = p.currentMediaItemIndex
        isPlaying = p.isPlaying
        hasNext = p.hasNextMediaItem()
        shuffle = p.shuffleModeEnabled
        repeatMode = p.repeatMode
    }

    fun play(songs: List<Song>, index: Int) {
        controller?.run {
            setMediaItems(songs.map { it.toMediaItem() }, index, 0L)
            prepare()
            play()
        }
    }

    fun playNext(song: Song) {
        val c = controller ?: return
        if (c.mediaItemCount == 0) play(listOf(song), 0)
        else c.addMediaItem(c.currentMediaItemIndex + 1, song.toMediaItem())
    }

    fun addToQueue(song: Song) {
        val c = controller ?: return
        if (c.mediaItemCount == 0) play(listOf(song), 0) else c.addMediaItem(song.toMediaItem())
    }

    /** Returns the removed item so the caller can offer undo via [restore]. */
    fun removeAt(index: Int): MediaItem? {
        val c = controller ?: return null
        if (index !in 0 until c.mediaItemCount) return null
        return c.getMediaItemAt(index).also { c.removeMediaItem(index) }
    }

    fun restore(index: Int, item: MediaItem) {
        val c = controller ?: return
        c.addMediaItem(index.coerceAtMost(c.mediaItemCount), item)
        if (c.playbackState == Player.STATE_IDLE) c.prepare()
    }

    fun toggle() {
        val c = controller ?: return
        if (c.isPlaying) {
            c.pause()
        } else {
            if (c.playbackState == Player.STATE_IDLE) c.prepare()
            c.play()
        }
    }

    fun next() = controller?.seekToNextMediaItem()
    fun previous() = controller?.seekToPrevious()
    fun previousTrack() = controller?.run { if (hasPreviousMediaItem()) seekToPreviousMediaItem() }
    fun jumpTo(index: Int) = controller?.run { seekToDefaultPosition(index); play() }
    fun seekTo(ms: Long) = controller?.seekTo(ms)
    fun toggleShuffle() = controller?.run { shuffleModeEnabled = !shuffleModeEnabled }
    fun cycleRepeat() = controller?.run {
        repeatMode = when (repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
    }

    override fun onCleared() {
        controller?.removeListener(listener)
        MediaController.releaseFuture(future)
    }
}
