package nl.entreco.xmas

import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import java.awt.GraphicsEnvironment
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.attribute.PosixFilePermissions
import javax.swing.SwingUtilities
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.jupiter.api.Assumptions.assumeFalse
import org.junit.jupiter.api.Assumptions.assumeTrue

class FinaleTest {
    @Test
    fun `desktop finale prepares plays pauses seeks and releases`() = runBlocking<Unit> {
        assumeFalse(GraphicsEnvironment.isHeadless(), "JavaFX playback needs a graphical desktop")
        val root = generateSequence(Path.of("").toAbsolutePath()) { it.parent }
            .firstOrNull { Files.isRegularFile(it.resolve("content/videos/finale.mp4")) }
        assumeTrue(root != null, "Local finale movie is not present")
        val directory = Path.of(System.getProperty("java.io.tmpdir"))
        val existing = Files.list(directory).use { paths ->
            paths.filter { it.fileName.toString().startsWith("xmas-finale-") }.toList().toSet()
        }
        var player: FinalePlayer? = null
        try {
            player = prepareFinale(Files.readAllBytes(root!!.resolve("content/videos/finale.mp4")))
            assertTrue(player.ready)
            assertNull(player.error)
            val files = Files.list(directory).use { paths ->
                paths.filter { it.fileName.toString().startsWith("xmas-finale-") && it !in existing }.toList()
            }
            assertEquals(1, files.size)
            assertEquals(
                PosixFilePermissions.fromString("rw-------"),
                Files.getPosixFilePermissions(files.single()),
            )
            player.play()
            await { player.playing && player.positionMs > 250 }
            player.pause()
            await { !player.playing }
            delay(300)
            val pausedAt = player.positionMs
            delay(300)
            assertEquals(pausedAt, player.positionMs)
            player.seekTo(8_000)
            player.play()
            await { player.playing && player.positionMs in 7_500..10_500 }
            val soughtAt = player.positionMs
            await { player.positionMs > soughtAt + 250 }
            player.pause()
            await { !player.playing }
            assertNull(player.error)
            println("Finale smoke: ready, pause stable at ${pausedAt}ms, seek(8000) reached ${soughtAt}ms and advanced")
        } finally {
            player?.release()
            player?.release()
            await {
                var ready = true
                SwingUtilities.invokeAndWait { ready = player?.ready ?: false }
                !ready && Files.list(directory).use { paths ->
                    paths.noneMatch { it.fileName.toString().startsWith("xmas-finale-") && it !in existing }
                }
            }
            assertFalse(player?.playing ?: false)
            assertNull(player?.error)
        }
    }

    @Test
    fun `persistent preloaded file survives player release and reopens without downloading`() = runBlocking<Unit> {
        assumeFalse(GraphicsEnvironment.isHeadless(), "JavaFX playback needs a graphical desktop")
        val root = generateSequence(Path.of("").toAbsolutePath()) { it.parent }
            .first { Files.isRegularFile(it.resolve("content/videos/finale.mp4")) }
        val file = Files.createTempFile("xmas-persistent-test-", ".mp4")
        try {
            Files.copy(root.resolve("content/videos/finale.mp4"), file, java.nio.file.StandardCopyOption.REPLACE_EXISTING)
            repeat(2) {
                val player = prepareFinalePath(file.toString())
                try {
                    assertTrue(player.ready)
                    player.play()
                    await { player.positionMs > 100 }
                } finally {
                    player.release()
                }
                assertTrue(Files.exists(file))
            }
        } finally {
            Files.deleteIfExists(file)
        }
    }

    private suspend fun await(predicate: () -> Boolean) = withTimeout(15_000) {
        while (!predicate()) delay(50)
    }
}
