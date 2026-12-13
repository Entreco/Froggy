package nl.entreco.xmas

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.awt.SwingPanel
import javafx.application.Platform
import javafx.embed.swing.JFXPanel
import javafx.scene.Scene
import javafx.scene.layout.StackPane
import javafx.scene.media.Media
import javafx.scene.media.MediaPlayer
import javafx.scene.media.MediaView
import javafx.util.Duration
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import nl.entreco.xmas.core.ContentException
import nl.entreco.xmas.core.FailureReason
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.attribute.PosixFilePermissions
import java.util.concurrent.atomic.AtomicBoolean
import javax.swing.SwingUtilities

private fun onEdt(action: () -> Unit) {
    if (SwingUtilities.isEventDispatchThread()) action() else SwingUtilities.invokeLater(action)
}

private suspend fun initializeFx() {
    val initialized = CompletableDeferred<Unit>()
    onEdt {
        try {
            JFXPanel()
            Platform.runLater {
                try {
                    Platform.setImplicitExit(false)
                    initialized.complete(Unit)
                } catch (error: Throwable) {
                    initialized.completeExceptionally(error)
                }
            }
        } catch (error: Throwable) {
            initialized.completeExceptionally(error)
        }
    }
    initialized.await()
}

private class DesktopFinalePlayer(
    private val file: Path,
    private val mediaPlayer: MediaPlayer,
    private val deleteFile: Boolean = false,
) : FinalePlayer {
    private val released = AtomicBoolean(false)
    private val prepared = CompletableDeferred<Unit>()

    override var ready by mutableStateOf(false)
        private set
    override var playing by mutableStateOf(false)
        private set
    override var ended by mutableStateOf(false)
        private set
    override var error by mutableStateOf<Throwable?>(null)
        private set
    override var positionMs by mutableStateOf(0L)
        private set

    private fun update(action: () -> Unit) = onEdt {
        if (!released.get()) action()
    }

    private fun fail(cause: Throwable) {
        if (cause is CancellationException) throw cause
        val failure = cause as? ContentException
            ?: ContentException(FailureReason.VIDEO_PLAYBACK, cause = cause)
        onEdt {
            if (!released.get()) {
                error = failure
                playing = false
                ready = false
                prepared.completeExceptionally(failure)
            }
        }
    }

    private fun runFx(action: () -> Unit) {
        if (released.get()) return
        try {
            Platform.runLater {
                if (!released.get()) {
                    try {
                        action()
                    } catch (cause: Throwable) {
                        fail(cause)
                    }
                }
            }
        } catch (cause: Throwable) {
            fail(cause)
        }
    }

    // Called on the JavaFX application thread.
    fun listen() {
        mediaPlayer.setOnReady {
            update {
                ready = true
                prepared.complete(Unit)
            }
        }
        mediaPlayer.setOnPlaying { update { playing = true; ended = false } }
        mediaPlayer.setOnPaused { update { playing = false } }
        mediaPlayer.setOnStopped { update { playing = false } }
        mediaPlayer.setOnEndOfMedia { update { playing = false; ended = true } }
        mediaPlayer.setOnError { fail(mediaPlayer.error ?: ContentException(FailureReason.VIDEO_PLAYBACK)) }
        mediaPlayer.media.setOnError {
            fail(mediaPlayer.media.error ?: ContentException(FailureReason.VIDEO_PLAYBACK))
        }
        mediaPlayer.currentTimeProperty().addListener { _, _, time ->
            if (time != null && !time.isUnknown && !time.isIndefinite) {
                update { positionMs = time.toMillis().toLong().coerceAtLeast(0) }
            }
        }
        mediaPlayer.error?.let(::fail)
        mediaPlayer.media.error?.let(::fail)
        if (mediaPlayer.status == MediaPlayer.Status.READY) {
            update {
                ready = true
                prepared.complete(Unit)
            }
        }
    }

    suspend fun awaitReady() = prepared.await()

    override fun play() = runFx {
        if (mediaPlayer.status == MediaPlayer.Status.DISPOSED) return@runFx
        if (mediaPlayer.currentTime >= mediaPlayer.totalDuration &&
            !mediaPlayer.totalDuration.isUnknown && !mediaPlayer.totalDuration.isIndefinite
        ) {
            mediaPlayer.seek(Duration.ZERO)
        }
        mediaPlayer.play()
    }

    override fun pause() = runFx { mediaPlayer.pause() }

    override fun seekTo(positionMs: Long) = runFx {
        val requested = positionMs.coerceAtLeast(0).toDouble()
        val duration = mediaPlayer.totalDuration
        val target = if (duration.isUnknown || duration.isIndefinite) requested
        else requested.coerceAtMost(duration.toMillis())
        mediaPlayer.seek(Duration.millis(target))
        update { ended = false }
    }

    fun attach(panel: JFXPanel) = runFx {
        val view = MediaView(mediaPlayer).apply {
            isPreserveRatio = true
            isMouseTransparent = true
        }
        val root = StackPane(view).apply {
            style = "-fx-background-color: black;"
            isMouseTransparent = true
        }
        val scene = Scene(root)
        view.fitWidthProperty().bind(scene.widthProperty())
        view.fitHeightProperty().bind(scene.heightProperty())
        panel.scene = scene
    }

    fun detach(panel: JFXPanel) {
        try {
            Platform.runLater { panel.scene = null }
        } catch (cause: Throwable) {
            fail(cause)
        }
    }

    override fun release() {
        if (!released.compareAndSet(false, true)) return
        onEdt {
            ready = false
            playing = false
        }
        try {
            Platform.runLater {
                var failure: Throwable? = null
                try {
                    mediaPlayer.dispose()
                } catch (cause: Throwable) {
                    failure = cause
                }
                try {
                    if (deleteFile) Files.deleteIfExists(file)
                } catch (cause: Throwable) {
                    if (failure == null) failure = cause else failure.addSuppressed(cause)
                }
                failure?.let { cause ->
                    if (cause is CancellationException) throw cause
                    onEdt { error = ContentException(FailureReason.VIDEO_PLAYBACK, cause = cause) }
                }
            }
        } catch (cause: Throwable) {
            try {
                if (deleteFile) Files.deleteIfExists(file)
            } catch (cleanup: Throwable) {
                cause.addSuppressed(cleanup)
            }
            if (cause is CancellationException) throw cause
            onEdt { error = ContentException(FailureReason.VIDEO_PLAYBACK, cause = cause) }
        }
    }
}

internal suspend fun prepareFinale(bytes: ByteArray): FinalePlayer {
    var file: Path? = null
    try {
        // Keep ownership even if the caller is cancelled during file creation.
        withContext(NonCancellable + Dispatchers.IO) {
            file = Files.createTempFile(
                "xmas-finale-", ".mp4",
                PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rw-------")),
            )
            file!!.toFile().deleteOnExit()
            Files.write(file, bytes)
        }
        currentCoroutineContext().ensureActive()
        return prepareDesktopFinale(requireNotNull(file), deleteFile = true)
    } catch (cause: Throwable) {
        try {
            file?.let { Files.deleteIfExists(it) }
        } catch (cleanup: Throwable) {
            cause.addSuppressed(cleanup)
        }
        if (cause is CancellationException) throw cause
        throw cause as? ContentException ?: ContentException(FailureReason.VIDEO_PREPARATION, cause = cause)
    }
}

actual suspend fun prepareFinalePath(path: String): FinalePlayer = try {
    prepareDesktopFinale(Path.of(path), deleteFile = false)
} catch (cause: CancellationException) {
    throw cause
} catch (cause: Throwable) {
    throw cause as? ContentException ?: ContentException(FailureReason.VIDEO_PREPARATION, cause = cause)
}

private suspend fun prepareDesktopFinale(file: Path, deleteFile: Boolean): FinalePlayer {
    var player: DesktopFinalePlayer? = null
    val creationLock = Any()
    var cancelled = false
    try {
        return withTimeout(30_000) {
            initializeFx()
            val created = CompletableDeferred<DesktopFinalePlayer>()
            Platform.runLater {
                synchronized(creationLock) {
                    if (cancelled) return@runLater
                    try {
                        val mediaPlayer = MediaPlayer(Media(file.toAbsolutePath().toUri().toString()))
                        val desktopPlayer = DesktopFinalePlayer(file, mediaPlayer, deleteFile)
                        try {
                            desktopPlayer.listen()
                            player = desktopPlayer
                            created.complete(desktopPlayer)
                        } catch (cause: Throwable) {
                            try {
                                mediaPlayer.dispose()
                            } catch (cleanup: Throwable) {
                                cause.addSuppressed(cleanup)
                            }
                            if (cause is CancellationException) throw cause
                            throw cause as? ContentException ?: ContentException(FailureReason.VIDEO_PREPARATION, cause = cause)
                        }
                    } catch (cause: Throwable) {
                        created.completeExceptionally(cause)
                    }
                }
            }
            val result = created.await()
            result.awaitReady()
            result
        }
    } catch (cause: Throwable) {
        val created = synchronized(creationLock) {
            cancelled = true
            player
        }
        if (created != null) {
            created.release()
        } else {
            try {
                if (deleteFile) Files.deleteIfExists(file)
            } catch (cleanup: Throwable) {
                cause.addSuppressed(cleanup)
            }
        }
        throw cause
    }
}

@Composable
actual fun FinaleSurface(player: FinalePlayer, modifier: Modifier) {
    val desktopPlayer = player as DesktopFinalePlayer
    val panel = androidx.compose.runtime.remember(desktopPlayer) {
        JFXPanel().apply {
            isFocusable = false
            focusTraversalKeysEnabled = false
        }
    }
    DisposableEffect(desktopPlayer, panel) {
        desktopPlayer.attach(panel)
        onDispose { desktopPlayer.detach(panel) }
    }
    SwingPanel(factory = { panel }, modifier = modifier)
}
