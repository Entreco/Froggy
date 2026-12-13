package nl.entreco.xmas

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

interface FinalePlayer {
    val ready: Boolean
    val playing: Boolean
    val ended: Boolean
    val error: Throwable?
    val positionMs: Long
    fun play()
    fun pause()
    fun seekTo(positionMs: Long)
    fun release()
}

expect suspend fun prepareFinalePath(path: String): FinalePlayer

interface MovieCache {
    suspend fun find(key: String): String?
    suspend fun store(key: String, bytes: ByteArray): String
}

@Composable
expect fun rememberMovieCache(): MovieCache

@Composable
expect fun FinaleSurface(player: FinalePlayer, modifier: Modifier)
