package nl.entreco.xmas

import android.media.MediaPlayer
import android.view.SurfaceHolder
import android.view.SurfaceView
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeout
import nl.entreco.xmas.core.ContentException
import nl.entreco.xmas.core.FailureReason
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

private class AndroidFinale(val media: MediaPlayer) : FinalePlayer {
    override var ready by mutableStateOf(false)
    override var playing by mutableStateOf(false)
    override var ended by mutableStateOf(false)
    override var error by mutableStateOf<Throwable?>(null)
    private var released = false
    override val positionMs: Long get() = if (ready && !released) media.currentPosition.toLong() else 0L
    override fun play() {
        if (!ready || released || error != null) return
        if (ended) seekTo(0)
        media.start()
        playing = true
    }
    override fun pause() {
        if (ready && !released && playing) media.pause()
        playing = false
    }
    override fun seekTo(positionMs: Long) {
        if (ready && !released) {
            media.seekTo(positionMs.coerceIn(0, media.duration.toLong()).toInt())
            ended = false
        }
    }
    override fun release() {
        if (released) return
        released = true
        ready = false
        playing = false
        media.release()
    }
}

actual suspend fun prepareFinalePath(path: String): FinalePlayer = withTimeout(30_000) {
    suspendCancellableCoroutine { continuation ->
        val player = AndroidFinale(MediaPlayer())
        continuation.invokeOnCancellation { player.release() }
        player.media.setOnPreparedListener {
            player.ready = true
            if (continuation.isActive) continuation.resume(player) else player.release()
        }
        player.media.setOnCompletionListener { player.playing = false; player.ended = true }
        player.media.setOnErrorListener { _, what, extra ->
            val failure = ContentException(FailureReason.VIDEO_PLAYBACK, cause = IllegalStateException("MediaPlayer error $what/$extra"))
            player.error = failure
            player.playing = false
            if (continuation.isActive) {
                player.release()
                continuation.resumeWithException(failure)
            }
            true
        }
        try {
            player.media.setDataSource(path)
            player.media.prepareAsync()
        } catch (error: Exception) {
            player.release()
            if (continuation.isActive) continuation.resumeWithException(ContentException(FailureReason.VIDEO_PREPARATION, cause = error))
        }
    }
}

@Composable
actual fun FinaleSurface(player: FinalePlayer, modifier: Modifier) {
    val native = player as AndroidFinale
    AndroidView(
        modifier = modifier,
        factory = { context ->
            SurfaceView(context).also { view ->
                view.isFocusable = false
                view.holder.addCallback(object : SurfaceHolder.Callback {
                    override fun surfaceCreated(holder: SurfaceHolder) { native.media.setDisplay(holder) }
                    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) = Unit
                    override fun surfaceDestroyed(holder: SurfaceHolder) { if (native.ready) native.media.setDisplay(null) }
                })
            }
        },
        onRelease = { if (native.ready) native.media.setDisplay(null) },
    )
}
