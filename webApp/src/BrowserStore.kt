package nl.entreco.xmas.web

import kotlinx.browser.window
import nl.entreco.xmas.core.ContentStore
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.coroutines.suspendCoroutine

class BrowserStore : ContentStore {
    private suspend fun database(): dynamic = suspendCoroutine { continuation ->
        val request = window.asDynamic().indexedDB.open("xmas", 1)
        var completed = false
        request.onupgradeneeded = { _: dynamic -> request.result.createObjectStore("content"); Unit }
        request.onsuccess = { _: dynamic ->
            if (completed) request.result.close() else { completed = true; continuation.resume(request.result) }
        }
        request.onerror = { _: dynamic ->
            if (!completed) { completed = true; continuation.resumeWithException(IllegalStateException("Browseropslag openen mislukt: ${request.error}")) }
        }
        request.onblocked = { _: dynamic ->
            if (!completed) { completed = true; continuation.resumeWithException(IllegalStateException("Sluit andere tabs om browseropslag te openen.")) }
        }
    }

    override suspend fun readSnapshot(): String? {
        val db = database()
        return try {
            suspendCoroutine { continuation ->
                val request = db.transaction("content", "readonly").objectStore("content").get("snapshot")
                request.onsuccess = { _: dynamic -> continuation.resume(request.result as String?) }
                request.onerror = { _: dynamic -> continuation.resumeWithException(IllegalStateException("Offline inhoud lezen mislukt: ${request.error}")) }
            }
        } finally {
            db.close()
        }
    }

    override suspend fun writeSnapshot(value: String) {
        val db = database()
        try {
            suspendCoroutine<Unit> { continuation ->
                val transaction = db.transaction("content", "readwrite")
                transaction.objectStore("content").put(value, "snapshot")
                transaction.oncomplete = { _: dynamic -> continuation.resume(Unit) }
                transaction.onabort = { _: dynamic -> continuation.resumeWithException(IllegalStateException("Offline inhoud opslaan mislukt: ${transaction.error}")) }
            }
        } finally {
            db.close()
        }
    }

    override suspend fun readSession(): String? = window.localStorage.getItem("xmas.session")
    override suspend fun writeSession(value: String) = window.localStorage.setItem("xmas.session", value)
}
