package nl.entreco.xmas

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import nl.entreco.xmas.resources.*
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun Notices(notice: Notice?, error: Throwable?, maxHeight: Dp) {
    if (notice == null && error == null) return
    val scroll = rememberScrollState()
    val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxWidth().heightIn(max = maxHeight).verticalScroll(scroll)) {
        notice?.let {
            val label = when (it.kind) {
                NoticeKind.Restored -> stringResource(Res.string.restored_notice)
                NoticeKind.Offline -> stringResource(Res.string.offline_notice, it.revision)
                NoticeKind.SnapshotSave -> stringResource(Res.string.snapshot_save_notice, failureMessage(it.failure))
                NoticeKind.ProgressSave -> stringResource(Res.string.progress_save_notice, failureMessage(it.failure))
            }
            Text(label, color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.scrollKeys(scroll, scope).readingFocus().background(Color(0xDD101925)).padding(4.dp))
        }
        error?.let {
            Text(failureMessage(it), color = MaterialTheme.colorScheme.error,
                modifier = Modifier.scrollKeys(scroll, scope).readingFocus().background(Color(0xDD101925)).padding(4.dp))
        }
    }
}
