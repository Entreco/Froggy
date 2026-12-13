package nl.entreco.xmas

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import nl.entreco.xmas.core.ContentStore
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption

private val storeMutex = Mutex()

private class DesktopStore : ContentStore {
    private val directory = Path.of(System.getProperty("user.home"), ".xmas")

    private suspend fun read(name: String): String? = storeMutex.withLock { withContext(Dispatchers.IO) {
        val file = directory.resolve(name)
        if (Files.exists(file)) Files.readString(file) else null
    } }

    private suspend fun write(name: String, value: String) = storeMutex.withLock { withContext(Dispatchers.IO) {
        Files.createDirectories(directory)
        val temp = directory.resolve("$name.tmp")
        Files.writeString(temp, value)
        Files.move(temp, directory.resolve(name), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
        Unit
    } }

    override suspend fun readSnapshot() = read("snapshot.json")
    override suspend fun writeSnapshot(value: String) = write("snapshot.json", value)
    override suspend fun readSession() = read("session.json")
    override suspend fun writeSession(value: String) = write("session.json", value)
}

@Composable
actual fun rememberContentStore(): ContentStore = remember { DesktopStore() }

@Composable
actual fun GameBackHandler(enabled: Boolean, onBack: () -> Unit) = Unit
