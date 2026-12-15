package nl.entreco.xmas.playback

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import nl.entreco.xmas.FinalePlayer
import kotlin.time.Duration.Companion.milliseconds

@Serializable
internal data class PlaybackState(
    val visible: Boolean = false,
    val positionMs: Long = 0,
    val playWhenReady: Boolean = true,
    val playing: Boolean = false,
)

internal class FinaleController(
    private val scope: CoroutineScope,
    private val tick: suspend () -> Unit = { delay(200.milliseconds) },
    private val onCompleted: () -> Unit,
) {
    private val mutable = MutableStateFlow(PlaybackState())
    val state = mutable.asStateFlow()
    var player: FinalePlayer? = null
        private set
    private var foreground = true
    private var polling: Job? = null

    fun attach(value: FinalePlayer?, restored: PlaybackState = PlaybackState()) {
        release()
        player = value
        mutable.value = restored.copy(visible = restored.visible && value != null, playing = false)
        if (mutable.value.visible) {
            value?.seekTo(restored.positionMs)
            synchronize()
        }
        polling = scope.launch {
            while (true) {
                tick()
                val active = player ?: continue
                if (mutable.value.visible) {
                    mutable.value =
                        mutable.value.copy(positionMs = active.positionMs, playing = active.playing)
                    if (active.ended) {
                        hide()
                        onCompleted()
                    }
                }
            }
        }
    }

    fun replay() {
        val active = player ?: return
        active.seekTo(0)
        mutable.value = PlaybackState(visible = true)
        synchronize()
    }

    fun toggle() {
        mutable.value = mutable.value.copy(playWhenReady = !mutable.value.playWhenReady)
        synchronize()
    }

    fun foreground(value: Boolean) {
        foreground = value
        synchronize()
    }

    fun hide() {
        player?.pause()
        mutable.value = mutable.value.copy(
            visible = false,
            playing = false,
            positionMs = player?.positionMs ?: 0
        )
    }

    private fun synchronize() {
        val active = player ?: return
        val current = mutable.value
        if (foreground && current.visible && current.playWhenReady) active.play() else active.pause()
        mutable.value = current.copy(playing = active.playing, positionMs = active.positionMs)
    }

    fun release() {
        polling?.cancel()
        polling = null
        val previous = player
        player = null
        previous?.release()
    }
}
