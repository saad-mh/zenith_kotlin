package com.saadm.zenith.ui.update

import android.content.Intent
import android.net.Uri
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
            message = listOf(
                "Your browser downloads it. Open the file when it has finished, then choose Install.",
                state.update.notes
            ).filter { it.isNotBlank() }.joinToString("\n\n"),
            confirmLabel = "Download",
            onConfirm = {
                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(state.update.apkUrl))) }
                    .onSuccess { viewModel.dismiss() }
                    .onFailure { viewModel.cannotOpen() }
            },
            onDismiss = viewModel::dismiss,
            dismissLabel = "Not now"
        )
        is UpdateState.Failed -> Notice("Update", state.why, viewModel)
    }
}

@Composable
private fun Notice(title: String, message: String?, viewModel: UpdateViewModel) =
    ActionSheet(title = title, message = message, dismissLabel = "Close", onDismiss = viewModel::dismiss)
