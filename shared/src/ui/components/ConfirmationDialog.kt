package nl.entreco.xmas

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import kotlinx.coroutines.delay
import nl.entreco.xmas.resources.*
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun ConfirmationDialog(confirmation: Confirmation, television: Boolean, confirm: () -> Unit, dismiss: () -> Unit) {
    val cancel = remember { FocusRequester() }
    LaunchedEffect(confirmation) { delay(80); cancel.requestFocus() }
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text(stringResource(if (confirmation == Confirmation.Restart) Res.string.restart_title else Res.string.leave_title)) },
        text = { Text(stringResource(if (confirmation == Confirmation.Restart) Res.string.restart_message else Res.string.leave_message)) },
        confirmButton = { ActionButton(stringResource(Res.string.confirm), confirm, television = television) },
        dismissButton = { ActionButton(stringResource(Res.string.cancel), dismiss, modifier = Modifier.focusRequester(cancel), television = television) },
    )
}
