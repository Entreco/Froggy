@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package nl.entreco.xmas

import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.interop.UIKitViewController
import kotlinx.cinterop.*
import kotlinx.coroutines.*
import nl.entreco.xmas.core.ContentException
import nl.entreco.xmas.core.FailureReason
import nl.entreco.xmas.data.iosMovieCacheFilename
import platform.AVFoundation.*
import platform.AVKit.AVPlayerViewController
import platform.CoreMedia.*
import platform.Foundation.*

private class IosFinale(val player: AVPlayer, private val path: String, private val deleteFile: Boolean) : FinalePlayer {
    override var ready by mutableStateOf(false)
    override var playing by mutableStateOf(false)
    override var ended by mutableStateOf(false)
    override var error by mutableStateOf<Throwable?>(null)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    override val positionMs: Long get() = (CMTimeGetSeconds(player.currentTime()).takeIf { it.isFinite() }?.times(1000))?.toLong() ?: 0L
    fun observe() {
        scope.launch {
            while (isActive) {
                val item = player.currentItem
                if (item?.status == AVPlayerItemStatusFailed && error == null) {
                    error = ContentException(FailureReason.VIDEO_PLAYBACK, cause = item.error?.let { IllegalStateException(it.toString()) })
                }
                val duration = item?.let { CMTimeGetSeconds(it.duration) } ?: 0.0
                ended = duration > 0 && duration.isFinite() && positionMs >= (duration * 1000).toLong() - 50
                playing = player.rate > 0
                delay(200)
            }
        }
    }
    override fun play() { if (ended) seekTo(0); player.play(); playing = true }
    override fun pause() { player.pause(); playing = false }
    override fun seekTo(positionMs: Long) { player.seekToTime(CMTimeMake(positionMs, 1000)); ended = false }
    override fun release() {
        scope.cancel()
        player.pause()
        player.replaceCurrentItemWithPlayerItem(null)
        if (deleteFile && NSFileManager.defaultManager.fileExistsAtPath(path)) {
            if (!NSFileManager.defaultManager.removeItemAtPath(path, null)) throw ContentException(FailureReason.MOVIE_STORAGE)
        }
    }
}

actual suspend fun prepareFinalePath(path: String): FinalePlayer = prepareIos(path, false)

private suspend fun prepareIos(path: String, deleteFile: Boolean): FinalePlayer {
    val item = AVPlayerItem(uRL = NSURL.fileURLWithPath(path))
    val player = IosFinale(AVPlayer(playerItem = item), path, deleteFile)
    try {
        withTimeout(30_000) {
            while (item.status == AVPlayerItemStatusUnknown) delay(50)
            if (item.status != AVPlayerItemStatusReadyToPlay) {
                throw ContentException(FailureReason.VIDEO_PREPARATION, cause = item.error?.let { IllegalStateException(it.toString()) })
            }
        }
        player.ready = true
        player.observe()
        return player
    } catch (error: Exception) {
        try {
            player.release()
        } catch (cleanup: Exception) {
            error.addSuppressed(cleanup)
        }
        throw error
    }
}

@Composable
actual fun rememberMovieCache(): MovieCache = remember { IosMovieCache() }

internal class IosMovieCache(
    private val directory: String = NSHomeDirectory() + "/Library/Application Support/XmasVideos/",
    private val defaults: NSUserDefaults = NSUserDefaults.standardUserDefaults,
) : MovieCache {
    override suspend fun find(key: String): String? {
        val defaultsKey = "xmas.video.$key"
        val stored = defaults.stringForKey(defaultsKey) ?: return null
        val filename = iosMovieCacheFilename(stored)
        val path = directory + filename
        if (!NSFileManager.defaultManager.fileExistsAtPath(path)) return null
        if (stored != filename) defaults.setObject(filename, forKey = defaultsKey)
        return path
    }
    override suspend fun store(key: String, bytes: ByteArray): String {
        if (bytes.size > nl.entreco.xmas.core.VIDEO_LIMIT || !nl.entreco.xmas.core.isMp4(bytes)) throw ContentException(FailureReason.INVALID_VIDEO)
        val manager = NSFileManager.defaultManager
        if (!manager.fileExistsAtPath(directory) && !manager.createDirectoryAtPath(directory, true, null, null)) throw ContentException(FailureReason.MOVIE_STORAGE)
        val filename = NSUUID().UUIDString + ".mp4"
        val path = directory + filename
        val data = bytes.usePinned { NSData.create(bytes = it.addressOf(0), length = bytes.size.toULong()) }
        if (!data.writeToFile(path, true)) throw ContentException(FailureReason.MOVIE_STORAGE)
        defaults.setObject(filename, forKey = "xmas.video.$key")
        return path
    }
}

@Composable
actual fun FinaleSurface(player: FinalePlayer, modifier: Modifier) {
    val native = player as IosFinale
    UIKitViewController(
        factory = { AVPlayerViewController().also { it.player = native.player; it.showsPlaybackControls = false } },
        modifier = modifier,
    )
}
