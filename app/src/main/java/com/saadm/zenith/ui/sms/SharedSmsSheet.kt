package com.saadm.zenith.ui.sms

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import com.saadm.zenith.ui.components.ActionSheet
import com.saadm.zenith.ui.components.SecondaryButton

/** The sheet for a shared message. [onAdd] opens the add screen once there is nothing left to ask. */
@Composable
fun SharedSmsSheet(question: SmsQuestion?, viewModel: SharedSmsViewModel, onAdd: () -> Unit) {
    when (question) {
        is SmsQuestion.Nothing -> ActionSheet(
            title = "Nothing to add",
            message = question.why,
            dismissLabel = "Close",
            onDismiss = viewModel::close
        )
        is SmsQuestion.Seen -> ActionSheet(
            title = "Already dealt with",
            message = "This message was added or linked before.",
            confirmLabel = "Add anyway",
            onConfirm = { viewModel.add(question.message) },
            dismissLabel = "Close",
            onDismiss = viewModel::close
        )
        is SmsQuestion.Matches -> ActionSheet(
            title = if (question.sure) "Already in your ledger" else "Is this the same payment?",
            message = question.entryLine,
            confirmLabel = if (question.sure) "Add anyway" else "Different, add it",
            onConfirm = { viewModel.add(question.message) },
            dismissLabel = if (question.sure) "Close" else "Cancel",
            onDismiss = viewModel::close
        ) {
            if (!question.sure) SecondaryButton("Same payment", { viewModel.link(question) }, Modifier.fillMaxWidth())
        }
        SmsQuestion.Add -> LaunchedEffect(Unit) {
            viewModel.close()
            onAdd()
        }
        null -> Unit
    }
}
