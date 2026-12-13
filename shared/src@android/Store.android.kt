package nl.entreco.xmas

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.activity.compose.BackHandler
import android.content.Context
import android.util.AtomicFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import nl.entreco.xmas.core.ContentStore
import java.io.File

private val storeMutex = Mutex()

private class AndroidStore(context: Context) : ContentStore {
    private val directory = context.filesDir

    private suspend fun read(name: String): String? = storeMutex.withLock { withContext(Dispatchers.IO) {
        val file = AtomicFile(File(directory, name))
        if (file.baseFile.exists() || File(directory, "$name.bak").exists()) file.readFully().decodeToString() else null
    } }

    private suspend fun write(name: String, value: String) = storeMutex.withLock { withContext(Dispatchers.IO) {
        val file = AtomicFile(File(directory, name))
        val stream = file.startWrite()
        try {
            stream.write(value.encodeToByteArray())
            file.finishWrite(stream)
        } catch (error: Exception) {
            file.failWrite(stream)
            throw error
        } }
    }

    override suspend fun readSnapshot() = read("snapshot.json")
    override suspend fun writeSnapshot(value: String) = write("snapshot.json", value)
    override suspend fun readSession() = read("session.json")
    override suspend fun writeSession(value: String) = write("session.json", value)
}

@Composable
actual fun rememberContentStore(): ContentStore {
    val context = LocalContext.current.applicationContext
    return remember(context) { AndroidStore(context) }
}

@Composable
actual fun GameBackHandler(enabled: Boolean, onBack: () -> Unit) = BackHandler(enabled, onBack)
