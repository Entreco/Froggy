package nl.entreco.xmas

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import nl.entreco.xmas.core.ContentStore
import platform.Foundation.NSUserDefaults

private class IosStore : ContentStore {
    private val defaults = NSUserDefaults.standardUserDefaults
    override suspend fun readSnapshot() = defaults.stringForKey("xmas.snapshot")
    override suspend fun writeSnapshot(value: String) = defaults.setObject(value, forKey = "xmas.snapshot")
    override suspend fun readSession() = defaults.stringForKey("xmas.session")
    override suspend fun writeSession(value: String) = defaults.setObject(value, forKey = "xmas.session")
}

@Composable
actual fun rememberContentStore(): ContentStore = remember { IosStore() }

@Composable
actual fun GameBackHandler(enabled: Boolean, onBack: () -> Unit) = Unit
