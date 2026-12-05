package com.saadm.zenith.ui.update

import com.saadm.zenith.data.update.AppUpdater
import android.content.Intent
import android.content.pm.PackageInstaller
import com.saadm.zenith.data.update.InstallEvents
import com.saadm.zenith.data.update.InstallReceiver
import com.saadm.zenith.data.update.explain
import com.saadm.zenith.data.update.UpdateSource
import com.saadm.zenith.domain.update.AppUpdate
import com.saadm.zenith.domain.update.RELEASES_URL
import com.saadm.zenith.domain.update.Updater
import com.saadm.zenith.domain.update.checkIsDue
import com.saadm.zenith.domain.update.parseManifest
import com.saadm.zenith.testing.TestGraph
import com.saadm.zenith.testing.awaitUntil
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import java.security.MessageDigest

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class UpdateTest {

    private val graph = TestGraph()
    private val address = RELEASES_URL + "download/v9.0/zenith-9.0.1.apk"
    private val apk = "not really an app".toByteArray()
    private val checksum = MessageDigest.getInstance("SHA-256").digest(apk).joinToString("") { "%02x".format(it) }

    @After
    fun tearDown() {
        InstallEvents.clear()
        graph.close()
    }

    private fun manifest(url: String = address, sha: String = checksum) =
        """{"versionCode": 9001, "versionName": "9.0.1", "apk": "$url", "sha256": "$sha", "notes": "New"}"""

    private fun updater() = AppUpdater(
        RuntimeEnvironment.getApplication(),
        object : UpdateSource {
            override fun open(url: String) = (if (url == address) apk else manifest().toByteArray()).inputStream()
        }
    )

    @Test
    fun aManifestMayOnlyPointAtThisProjectsReleases() {
        assertEquals(AppUpdate(9001, "9.0.1", address, checksum, "New"), parseManifest(manifest()))
        val bad = listOf(
            manifest(url = "https://example.com/zenith.apk"),
            manifest(url = RELEASES_URL + "download/../../../other/app/releases/download/v1/a.apk"),
            manifest(sha = "abc"),
            "<html>Not found</html>"
        )
        bad.forEach { assertTrue(it, runCatching { parseManifest(it) }.isFailure) }
    }

    @Test
    fun aDownloadIsKeptOnlyIfItsChecksumMatches() = runBlocking {
        val good = updater().latest()
        assertEquals(apk.toList(), updater().download(good).readBytes().toList())
        assertTrue(runCatching { updater().download(good.copy(sha256 = "0".repeat(64))) }.isFailure)
        assertTrue(leftovers().isEmpty())
    }

    private fun leftovers() = RuntimeEnvironment.getApplication().cacheDir.listFiles().orEmpty()
        .filter { it.name.startsWith("update") }

    @Test
    fun aNewDownloadClearsWhatAnEarlierOneLeft() = runBlocking {
        File(RuntimeEnvironment.getApplication().cacheDir, "update123.apk").writeText("half")
        val file = updater().download(updater().latest())
        assertEquals(listOf(file.name), leftovers().map { it.name })
    }

    @Test
    fun androidsAnswerIsPutPlainly() {
        assertEquals("The update was cancelled.", explain(PackageInstaller.STATUS_FAILURE_ABORTED, "INSTALL_FAILED_ABORTED: User rejected"))
        assertTrue(explain(PackageInstaller.STATUS_FAILURE_ABORTED, "INSTALL_FAILED_VERIFICATION_FAILURE").startsWith("Play Protect"))
        assertTrue(explain(PackageInstaller.STATUS_FAILURE_INVALID, "INSTALL_FAILED_VERSION_DOWNGRADE: older").contains("older"))
    }

    @Test
    fun androidsQuestionWaitsForAScreen() {
        val question = Intent("confirm")
        InstallReceiver().onReceive(
            RuntimeEnvironment.getApplication(),
            Intent().putExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_PENDING_USER_ACTION)
                .putExtra(Intent.EXTRA_INTENT, question)
        )
        assertEquals("confirm", InstallEvents.confirm.value?.action)
    }

    @Test
    fun cancellingADownloadSaysNothingAndAFailedInstallSaysSo() {
        val gate = CompletableDeferred<Unit>()
        val fake = object : Updater by Fake(installedVersion = 1) {
            override suspend fun download(update: AppUpdate): File {
                gate.await()
                return File("update.apk")
            }

            override suspend fun install(apk: File): Unit = error("no session")
        }
        val model = UpdateViewModel(fake, graph.preferences)
        val update = AppUpdate(9001, "9.0.1", "", "", "")
        model.install(update)
        assertEquals(UpdateState.Downloading, model.state.value)
        model.dismiss()
        assertNull(model.state.value)

        gate.complete(Unit)
        model.install(update)
        awaitUntil { model.state.value == UpdateState.Failed("The update could not be installed.") }
    }

    @Test
    fun aWeeklyCheckIsDueAfterAWeek() {
        val week = 7L * 24 * 60 * 60 * 1000
        assertTrue(checkIsDue(0, week))
        assertTrue(!checkIsDue(10, week))
        assertTrue(checkIsDue(week * 2, week))
    }

    private class Fake(override val installedVersion: Long, var allowed: Boolean = true) : Updater {
        var checks = 0
        var installed = false
        override suspend fun latest() = AppUpdate(9001, "9.0.1", "", "", "").also { checks++ }
        override suspend fun download(update: AppUpdate) = File("update.apk")
        override fun canInstall() = allowed
        override suspend fun install(apk: File) {
            installed = true
        }
    }

    @Test
    fun nothingGoesOnlineByItselfUntilWeeklyChecksAreOn() {
        val fake = Fake(installedVersion = 1)
        val model = UpdateViewModel(fake, graph.preferences)
        model.checkIfDue()
        Thread.sleep(300)
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
        assertEquals(0, fake.checks)

        runBlocking { graph.preferences.updateAutoUpdateCheck(true) }
        model.checkIfDue()
        awaitUntil { model.state.value is UpdateState.Available }
        assertTrue(runBlocking { graph.preferences.preferencesFlow.first().lastUpdateCheck } > 0)
        // Looked at today, so not again.
        model.dismiss()
        model.checkIfDue()
        awaitUntil { fake.checks == 1 && model.state.value == null }
    }

    @Test
    fun anUpdateIsInstalledOnlyWithPermissionAndAFailureIsSaid() {
        val fake = Fake(installedVersion = 1, allowed = false)
        val model = UpdateViewModel(fake, graph.preferences)
        model.check()
        awaitUntil { model.state.value is UpdateState.Available }
        val update = (model.state.value as UpdateState.Available).update
        model.install(update)
        assertEquals(UpdateState.NeedsPermission(update), model.state.value)
        assertTrue(!fake.installed)

        fake.allowed = true
        model.install(update)
        awaitUntil { fake.installed }
        InstallEvents.failure.value = "The update was cancelled."
        awaitUntil { model.state.value == UpdateState.Failed("The update was cancelled.") }
    }

    @Test
    fun theSameVersionIsUpToDate() {
        val model = UpdateViewModel(Fake(installedVersion = 9001), graph.preferences)
        assertNull(model.state.value)
        model.check()
        awaitUntil { model.state.value == UpdateState.UpToDate }
    }
}
