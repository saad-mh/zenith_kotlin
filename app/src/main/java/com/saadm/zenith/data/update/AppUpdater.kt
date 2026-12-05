package com.saadm.zenith.data.update

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import com.saadm.zenith.domain.update.AppUpdate
import com.saadm.zenith.domain.update.MANIFEST_URL
import com.saadm.zenith.domain.update.Updater
import com.saadm.zenith.domain.update.parseManifest
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import javax.inject.Inject
import kotlin.coroutines.coroutineContext

private const val MANIFEST_LIMIT = 64L * 1024
private const val APK_LIMIT = 200L * 1024 * 1024
private const val TIMEOUT = 15_000

/** The only thing in the app that touches the network. */
interface UpdateSource {
    fun open(url: String): InputStream
}

class HttpUpdateSource @Inject constructor() : UpdateSource {
    // GitHub redirects downloads to another https host; HttpURLConnection never follows one down to http.
    override fun open(url: String): InputStream {
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.connectTimeout = TIMEOUT
        connection.readTimeout = TIMEOUT
        if (connection.responseCode != HttpURLConnection.HTTP_OK) {
            connection.disconnect()
            error("The server answered ${connection.responseCode}")
        }
        return connection.inputStream
    }
}

class AppUpdater @Inject constructor(
    @ApplicationContext private val context: Context,
    private val source: UpdateSource
) : Updater {

    override val installedVersion: Long
        get() = context.packageManager.getPackageInfo(context.packageName, 0).longVersionCode

    override suspend fun latest(): AppUpdate = withContext(Dispatchers.IO) {
        val bytes = ByteArrayOutputStream()
        source.open(MANIFEST_URL).use { copy(it, bytes, MANIFEST_LIMIT) }
        parseManifest(bytes.toString(Charsets.UTF_8.name()))
    }

    override suspend fun download(update: AppUpdate): File = withContext(Dispatchers.IO) {
        // Leftovers of a download that was cancelled or cut off by the app closing.
        context.cacheDir.listFiles { _, name -> name.startsWith("update") && name.endsWith(".apk") }?.forEach { it.delete() }
        // Its own file, so a cancelled download that is still winding down cannot delete the next one's.
        val file = File.createTempFile("update", ".apk", context.cacheDir)
        var good = false
        try {
            val digest = MessageDigest.getInstance("SHA-256")
            source.open(update.apkUrl).use { input -> file.outputStream().use { copy(input, it, APK_LIMIT, digest) } }
            check(digest.digest().joinToString("") { "%02x".format(it) } == update.sha256) { "The download is damaged" }
            good = true
            file
        } finally {
            if (!good) file.delete()
        }
    }

    override fun canInstall(): Boolean = context.packageManager.canRequestPackageInstalls()

    override suspend fun install(apk: File) = withContext(Dispatchers.IO) {
        InstallEvents.clear()
        val installer = context.packageManager.packageInstaller
        // A session left half written, or never answered, by an earlier try.
        installer.mySessions.forEach { runCatching { installer.abandonSession(it.sessionId) } }
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            // Refuses an APK that is some other app.
            setAppPackageName(context.packageName)
            // An app updating itself may be let through without a prompt; Android asks when it will not.
            setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
        }
        val id = installer.createSession(params)
        try {
            installer.openSession(id).use { session ->
                session.openWrite("zenith.apk", 0, apk.length()).use { out ->
                    apk.inputStream().use { it.copyTo(out) }
                    session.fsync(out)
                }
                // Mutable, because Android adds the outcome to it.
                val outcome = PendingIntent.getBroadcast(
                    context, id, Intent(context, InstallReceiver::class.java),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
                )
                session.commit(outcome.intentSender)
            }
        } catch (e: Exception) {
            runCatching { installer.abandonSession(id) }
            throw e
        }
    }

    private suspend fun copy(input: InputStream, out: OutputStream, limit: Long, digest: MessageDigest? = null) {
        val buffer = ByteArray(32 * 1024)
        var total = 0L
        while (true) {
            coroutineContext.ensureActive()
            val read = input.read(buffer)
            if (read < 0) return
            total += read
            check(total <= limit) { "The download is larger than expected" }
            digest?.update(buffer, 0, read)
            out.write(buffer, 0, read)
        }
    }
}
