package com.saadm.zenith.ui.update

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.compose.ui.platform.LocalContext
import com.saadm.zenith.ui.components.ActionSheet

@Composable
fun UpdateSheet(state: UpdateState?, viewModel: UpdateViewModel) {
    val context = LocalContext.current
    val confirm by viewModel.confirm.collectAsState()
    // Android's question is asked once the app is in front, also if it arrived while it was not.
    LifecycleResumeEffect(confirm) {
        confirm?.let {
            viewModel.confirmShown()
            runCatching { context.startActivity(it) }
        }
        onPauseOrDispose {}
    }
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
        UpdateState.Installing -> Notice(
            "Installing…",
            "Android may ask you to confirm. Zenith closes while it is replaced; open it again afterwards. " +
                "If nothing happens, close this and check again.",
            viewModel
        )
        is UpdateState.Failed -> Notice("Update", state.why, viewModel)
    }
}

@Composable
private fun Notice(title: String, message: String?, viewModel: UpdateViewModel) =
    ActionSheet(title = title, message = message, dismissLabel = "Close", onDismiss = viewModel::dismiss)
