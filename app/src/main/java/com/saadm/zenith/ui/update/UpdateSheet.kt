package com.saadm.zenith.ui.update

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import com.saadm.zenith.ui.components.ActionSheet

@Composable
fun UpdateSheet(state: UpdateState?, viewModel: UpdateViewModel) {
    val context = LocalContext.current
    when (state) {
        null -> Unit
        UpdateState.Checking -> ActionSheet(title = "Checking for updates…", onDismiss = viewModel::dismiss)
        UpdateState.UpToDate -> Notice("Zenith is up to date", null, viewModel)
        is UpdateState.Available -> ActionSheet(
            title = "Zenith ${state.update.versionName} is available",
            message = state.update.notes.ifBlank { null },
            confirmLabel = "Download and install",
            onConfirm = { viewModel.install(state.update) },
            onDismiss = viewModel::dismiss,
            dismissLabel = "Not now"
        )
        is UpdateState.NeedsPermission -> ActionSheet(
            title = "Allow installing updates",
            message = "Android needs your permission once before Zenith can install its own update. " +
                "Turn on Allow from this source, then come back.",
            confirmLabel = "Open settings",
            onConfirm = {
                context.startActivity(
                    Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.fromParts("package", context.packageName, null))
                )
                viewModel.offer(state.update)
            },
            onDismiss = viewModel::dismiss
        )
        UpdateState.Downloading -> ActionSheet(title = "Downloading…", onDismiss = viewModel::dismiss)
        UpdateState.Installing -> Notice("Installing…", "Zenith closes while it is replaced. Open it again afterwards.", viewModel)
        is UpdateState.Failed -> Notice("Update", state.why, viewModel)
    }
}

@Composable
private fun Notice(title: String, message: String?, viewModel: UpdateViewModel) =
    ActionSheet(title = title, message = message, dismissLabel = "Close", onDismiss = viewModel::dismiss)
