package com.saadm.zenith.domain.update

import org.json.JSONObject
import java.io.File

const val RELEASES_URL = "https://github.com/saad-mh/zenith_kotlin/releases/"

/** Written by scripts/release.sh and attached to every release. */
const val MANIFEST_URL = RELEASES_URL + "latest/download/latest.json"

private const val WEEK = 7L * 24 * 60 * 60 * 1000

data class AppUpdate(
    val versionCode: Long,
    val versionName: String,
    val apkUrl: String,
    val sha256: String,
    val notes: String
)

/** Throws on anything that is not a manifest, or that would fetch the app from somewhere else. */
fun parseManifest(text: String): AppUpdate {
    val json = JSONObject(text)
    val update = AppUpdate(
        versionCode = json.getLong("versionCode"),
        versionName = json.getString("versionName"),
        apkUrl = json.getString("apk"),
        sha256 = json.getString("sha256").lowercase(),
        notes = json.optString("notes")
    )
    require(update.apkUrl.startsWith(RELEASES_URL + "download/") && ".." !in update.apkUrl) { "Unexpected download address" }
    require(Regex("[0-9a-f]{64}").matches(update.sha256)) { "Unreadable checksum" }
    return update
}

/** A weekly check is due. A time in the future means the clock moved, so look again. */
fun checkIsDue(last: Long, now: Long): Boolean = now - last >= WEEK || last > now

interface Updater {
    val installedVersion: Long

    suspend fun latest(): AppUpdate

    /** The APK, only if its checksum is the one the manifest gave. */
    suspend fun download(update: AppUpdate): File

    /** Whether the user has allowed this app to install apps. */
    fun canInstall(): Boolean

    /** Hands the APK to Android, which checks its signature and replaces the app. */
    suspend fun install(apk: File)
}
