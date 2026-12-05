package com.saadm.zenith.data.update

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import androidx.core.content.IntentCompat
import kotlinx.coroutines.flow.MutableStateFlow

/** Why the last install did not happen, for whoever is on screen. */
object InstallEvents {
    val failure = MutableStateFlow<String?>(null)
}

/** Hears from Android how an install went. Not exported: only the installer's PendingIntent reaches it. */
class InstallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_SUCCESS -> Unit
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val confirm = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_INTENT, Intent::class.java) ?: return
                context.startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
            PackageInstaller.STATUS_FAILURE_ABORTED -> InstallEvents.failure.value = "The update was cancelled."
            PackageInstaller.STATUS_FAILURE_STORAGE -> InstallEvents.failure.value = "There is not enough space for the update."
            else -> InstallEvents.failure.value = "Android did not accept the update."
        }
    }
}
