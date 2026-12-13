@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package nl.entreco.xmas

import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.interop.UIKitViewController
import kotlinx.cinterop.*
import kotlinx.coroutines.*
import platform.AVFoundation.*
import platform.AVKit.AVPlayerViewController
import platform.CoreMedia.*
import platform.Foundation.*

private class IosFinale(val player: AVPlayer, private val path: String, private val deleteFile: Boolean) : FinalePlayer {
    override var ready by mutableStateOf(false)
    override var playing by mutableStateOf(false)
    override var ended by mutableStateOf(false)
    override var error by mutableStateOf<String?>(null)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    override val positionMs: Long get() = (CMTimeGetSeconds(player.currentTime()).takeIf { it.isFinite() }?.times(1000))?.toLong() ?: 0L
    fun observe() {
        scope.launch {
            while (isActive) {
                val item = player.currentItem
                if (item?.status == AVPlayerItemStatusFailed) error = item.error?.localizedDescription ?: "Finalefilm afspelen mislukt."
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
            check(NSFileManager.defaultManager.removeItemAtPath(path, null)) { "Tijdelijke finalefilm verwijderen mislukt." }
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
            check(item.status == AVPlayerItemStatusReadyToPlay) { item.error?.localizedDescription ?: "Finalefilm voorbereiden mislukt." }
        }
        player.ready = true
        player.observe()
        return player
    } catch (error: Exception) {
        player.release()
        throw error
    }
}

@Composable
actual fun rememberMovieCache(): MovieCache = remember { IosMovieCache() }

private class IosMovieCache : MovieCache {
    private val directory = NSHomeDirectory() + "/Library/Application Support/XmasVideos/"
    override suspend fun find(key: String): String? {
        val path = NSUserDefaults.standardUserDefaults.stringForKey("xmas.video.$key") ?: return null
        require(path.startsWith(directory)) { "Ongeldige filmopslag." }
        return path.takeIf { NSFileManager.defaultManager.fileExistsAtPath(it) }
    }
    override suspend fun store(key: String, bytes: ByteArray): String {
        require(bytes.size <= nl.entreco.xmas.core.VIDEO_LIMIT && nl.entreco.xmas.core.isMp4(bytes))
        val manager = NSFileManager.defaultManager
        if (!manager.fileExistsAtPath(directory)) check(manager.createDirectoryAtPath(directory, true, null, null)) { "Filmopslag maken mislukt." }
        val path = directory + NSUUID().UUIDString + ".mp4"
        val data = bytes.usePinned { NSData.create(bytes = it.addressOf(0), length = bytes.size.toULong()) }
        check(data.writeToFile(path, true)) { "Finalefilm opslaan mislukt." }
        NSUserDefaults.standardUserDefaults.setObject(path, forKey = "xmas.video.$key")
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
