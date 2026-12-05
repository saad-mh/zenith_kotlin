package com.saadm.zenith.ui.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import com.saadm.zenith.ui.common.clipboardText
import com.saadm.zenith.ui.components.ActionSheet
import com.saadm.zenith.ui.components.Lu
import com.saadm.zenith.ui.components.ZenithCard
import com.saadm.zenith.ui.components.ZenithTextField
import com.saadm.zenith.ui.theme.ZenithType
import com.saadm.zenith.ui.theme.zenithColors

private const val MIN_PASSPHRASE = 8

/** Everything that brings entries in. */
@Composable
internal fun ImportChoices(viewModel: SettingsViewModel, onImportSms: () -> Unit, onPasteMessage: (String) -> Unit) {
    val context = LocalContext.current
    // Held in memory only, like the passphrase typed for it.
    var restoreFile by remember { mutableStateOf<android.net.Uri?>(null) }
    val restorePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { restoreFile = it }

    ZenithCard {
        SettingsRow(Lu.lucide_ic_message_square_text, Tile.Teal, "Import from SMS", onClick = onImportSms)
        SettingsRow(Lu.lucide_ic_clipboard_paste, Tile.Orange, "Paste a bank message", onClick = { onPasteMessage(context.clipboardText()) })
        SettingsRow(Lu.lucide_ic_archive_restore, Tile.Gold, "Restore from a backup", onClick = { restorePicker.launch(arrayOf("*/*")) })
    }

    restoreFile?.let { file ->
        PassphraseSheet(
            title = "Replace everything?",
            body = "All entries, people, accounts, categories and budgets on this device are replaced by " +
                "the backup. Back up first if you want to keep them.",
            confirm = "Replace everything",
            minLength = 1,
            destructive = true,
            onDismiss = { restoreFile = null }
        ) { typed ->
            viewModel.restore(file, typed)
            restoreFile = null
        }
    }
    Outcome(viewModel)
}

/** Everything that takes a copy out. */
@Composable
internal fun ExportChoices(viewModel: SettingsViewModel) {
    // Held in memory only, so a passphrase is never written into saved state.
    var passphrase by remember { mutableStateOf("") }
    var askPassphrase by rememberSaveable { mutableStateOf(false) }
    val csvPicker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        uri?.let(viewModel::exportCsv)
    }
    val jsonPicker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        uri?.let(viewModel::exportJson)
    }
    val backupPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        if (uri != null && passphrase.length >= MIN_PASSPHRASE) viewModel.backUp(uri, passphrase)
        passphrase = ""
    }

    ZenithCard {
        SettingsRow(Lu.lucide_ic_file_text, Tile.Teal, "Export transactions", value = "CSV", onClick = { csvPicker.launch("zenith-transactions.csv") })
        SettingsRow(Lu.lucide_ic_download, Tile.Plum, "Export everything", value = "JSON", onClick = { jsonPicker.launch("zenith-export.json") })
        SettingsRow(Lu.lucide_ic_upload, Tile.Blue, "Back up to a file", onClick = { askPassphrase = true })
    }

    if (askPassphrase) PassphraseSheet(
        title = "Back up",
        body = "The backup is encrypted. Keep the passphrase: it cannot be recovered.",
        confirm = "Choose file",
        minLength = MIN_PASSPHRASE,
        onDismiss = { askPassphrase = false }
    ) {
        passphrase = it
        askPassphrase = false
        backupPicker.launch("zenith.zbackup")
    }
    Outcome(viewModel)
}

@Composable
private fun Outcome(viewModel: SettingsViewModel) {
    val message by viewModel.message.collectAsState()
    message?.let { ActionSheet(title = "Zenith", message = it, dismissLabel = "Close", onDismiss = viewModel::dismissMessage) }
}

@Composable
private fun PassphraseSheet(
    title: String,
    body: String,
    confirm: String,
    minLength: Int,
    destructive: Boolean = false,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var passphrase by remember { mutableStateOf("") }
    ActionSheet(
        title = title,
        message = body,
        confirmLabel = confirm,
        enabled = passphrase.length >= minLength,
        destructive = destructive,
        onConfirm = { onConfirm(passphrase) },
        onDismiss = onDismiss
    ) {
        ZenithTextField(
            passphrase,
            { passphrase = it },
            "Passphrase",
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            visualTransformation = PasswordVisualTransformation()
        )
        if (minLength > 1) {
            Text("At least $minLength characters", style = ZenithType.caption, color = zenithColors().inkMuted)
        }
    }
}
