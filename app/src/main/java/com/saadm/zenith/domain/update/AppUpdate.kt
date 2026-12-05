package com.saadm.zenith.domain.update

import org.json.JSONObject

const val RELEASES_URL = "https://github.com/saad-mh/zenith_kotlin/releases/"

/** Written by scripts/release.sh and attached to every release. */
const val MANIFEST_URL = RELEASES_URL + "latest/download/latest.json"

private const val WEEK = 7L * 24 * 60 * 60 * 1000

data class AppUpdate(
    val versionCode: Long,
    val versionName: String,
    val apkUrl: String,
    val notes: String
)

/** Throws on anything that is not a manifest, or that would send the user somewhere else for the app. */
fun parseManifest(text: String): AppUpdate {
    val json = JSONObject(text)
    val update = AppUpdate(
        versionCode = json.getLong("versionCode"),
        versionName = json.getString("versionName"),
        apkUrl = json.getString("apk"),
        notes = json.optString("notes")
    )
    require(update.apkUrl.startsWith(RELEASES_URL + "download/") && ".." !in update.apkUrl) { "Unexpected download address" }
    return update
}

/** A weekly check is due. A time in the future means the clock moved, so look again. */
fun checkIsDue(last: Long, now: Long): Boolean = now - last >= WEEK || last > now

/** Only looks. Downloading is the browser's job and installing is Android's: Zenith may do neither. */
interface Updater {
    val installedVersion: Long

    suspend fun latest(): AppUpdate
}
