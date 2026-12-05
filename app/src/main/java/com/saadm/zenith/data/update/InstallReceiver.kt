package com.saadm.zenith.data.update

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import androidx.core.content.IntentCompat
import kotlinx.coroutines.flow.MutableStateFlow

/** What Android said about an install, for whoever is on screen. */
object InstallEvents {
    /** Why it did not happen. */
    val failure = MutableStateFlow<String?>(null)

    /** Android's own question, waiting for a screen to ask it from. */
    val confirm = MutableStateFlow<Intent?>(null)

    fun clear() {
        failure.value = null
        confirm.value = null
    }
}

/** Hears from Android how an install went. Not exported: only the installer's PendingIntent reaches it. */
class InstallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        val detail = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE).orEmpty()
        when (status) {
            PackageInstaller.STATUS_SUCCESS -> InstallEvents.clear()
            // Not started from here: Android blocks that when the app is behind another, and the question
            // would be lost.
            PackageInstaller.STATUS_PENDING_USER_ACTION ->
                InstallEvents.confirm.value = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_INTENT, Intent::class.java)
            else -> {
                InstallEvents.confirm.value = null
                InstallEvents.failure.value = explain(status, detail)
            }
        }
    }
}

internal fun explain(status: Int, detail: String): String = when {
    // Android reports this as an invalid file.
    "VERSION_DOWNGRADE" in detail -> "This update is older than the installed app."
    "VERIFICATION" in detail -> "Play Protect or Android's verifier stopped the update."
    status == PackageInstaller.STATUS_FAILURE_ABORTED -> "The update was cancelled."
    status == PackageInstaller.STATUS_FAILURE_STORAGE -> "There is not enough space for the update."
    status == PackageInstaller.STATUS_FAILURE_BLOCKED -> "Something on this phone blocked the update."
    status == PackageInstaller.STATUS_FAILURE_CONFLICT -> "This update cannot replace the installed app."
    status == PackageInstaller.STATUS_FAILURE_INVALID -> "The update file is not a valid app."
    else -> "Android did not accept the update."
}
