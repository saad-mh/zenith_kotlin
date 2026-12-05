package com.saadm.zenith.data.update

import android.content.Context
import com.saadm.zenith.domain.update.AppUpdate
import com.saadm.zenith.domain.update.MANIFEST_URL
import com.saadm.zenith.domain.update.Updater
import com.saadm.zenith.domain.update.parseManifest
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import javax.inject.Inject

private const val MANIFEST_LIMIT = 64 * 1024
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
        source.open(MANIFEST_URL).use { input ->
            val buffer = ByteArray(MANIFEST_LIMIT + 1)
            var size = 0
            while (size < buffer.size) {
                val read = input.read(buffer, size, buffer.size - size)
                if (read < 0) break
                size += read
            }
            check(size <= MANIFEST_LIMIT) { "The manifest is larger than expected" }
            parseManifest(String(buffer, 0, size, Charsets.UTF_8))
        }
    }
}
