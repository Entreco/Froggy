package nl.entreco.xmas

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import nl.entreco.xmas.core.*

internal class SessionRepository(
    private val store: ContentStore,
    private val workDispatcher: CoroutineDispatcher = Dispatchers.Default,
) {
    private val writes = Mutex()

    suspend fun snapshot(): Snapshot? = store.readSnapshot()?.let { json ->
        withContext(workDispatcher) {
            ContentJson.decodeFromString<Snapshot>(json).validated(requireVideo = false)
        }
    }

    suspend fun session(): SavedSession? = store.readSession()?.let {
        ContentJson.decodeFromString<SavedSession>(it)
    }

    suspend fun save(snapshot: Snapshot) = writes.withLock {
        val json = withContext(workDispatcher) { ContentJson.encodeToString(snapshot) }
        store.writeSnapshot(json)
    }

    suspend fun save(session: SavedSession) = writes.withLock {
        store.writeSession(ContentJson.encodeToString(session))
    }
}

internal fun Snapshot.identity(): String = "$url|${content.contentId}|${content.revision}"
