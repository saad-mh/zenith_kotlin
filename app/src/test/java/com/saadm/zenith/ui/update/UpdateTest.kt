package com.saadm.zenith.ui.update

import com.saadm.zenith.data.update.AppUpdater
import com.saadm.zenith.data.update.UpdateSource
import com.saadm.zenith.domain.update.AppUpdate
import com.saadm.zenith.domain.update.RELEASES_URL
import com.saadm.zenith.domain.update.Updater
import com.saadm.zenith.domain.update.checkIsDue
import com.saadm.zenith.domain.update.parseManifest
import com.saadm.zenith.testing.TestGraph
import com.saadm.zenith.testing.awaitUntil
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class UpdateTest {

    private val graph = TestGraph()
    private val address = RELEASES_URL + "download/v9.0/zenith-9.0.1.apk"

    @After
    fun tearDown() = graph.close()

    private fun manifest(url: String = address) =
        """{"versionCode": 9001, "versionName": "9.0.1", "apk": "$url", "sha256": "unused here", "notes": "New"}"""

    private fun updater(answer: String) = AppUpdater(
        RuntimeEnvironment.getApplication(),
        object : UpdateSource {
            override fun open(url: String) = answer.toByteArray().inputStream()
        }
    )

    @Test
    fun aManifestMayOnlyPointAtThisProjectsReleases() {
        assertEquals(AppUpdate(9001, "9.0.1", address, "New"), parseManifest(manifest()))
        val bad = listOf(
            manifest(url = "https://example.com/zenith.apk"),
            manifest(url = RELEASES_URL + "download/../../../other/app/releases/download/v1/a.apk"),
            "<html>Not found</html>"
        )
        bad.forEach { assertTrue(it, runCatching { parseManifest(it) }.isFailure) }
    }

    @Test
    fun theManifestIsReadFromTheServerUpToASize() = runBlocking {
        assertEquals(9001, updater(manifest()).latest().versionCode)
        assertTrue(runCatching { updater(manifest() + " ".repeat(70_000)).latest() }.isFailure)
    }

    @Test
    fun aWeeklyCheckIsDueAfterAWeek() {
        val week = 7L * 24 * 60 * 60 * 1000
        assertTrue(checkIsDue(0, week))
        assertTrue(!checkIsDue(10, week))
        assertTrue(checkIsDue(week * 2, week))
    }

    private class Fake(override val installedVersion: Long, val online: Boolean = true) : Updater {
        var checks = 0
        override suspend fun latest(): AppUpdate {
            checks++
            check(online)
            return AppUpdate(9001, "9.0.1", "", "")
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
    fun aCheckThatFailsSaysSoOnlyWhenAsked() {
        val model = UpdateViewModel(Fake(installedVersion = 1, online = false), graph.preferences)
        model.check()
        awaitUntil { model.state.value is UpdateState.Failed }
    }

    @Test
    fun theSameVersionIsUpToDate() {
        val model = UpdateViewModel(Fake(installedVersion = 9001), graph.preferences)
        assertNull(model.state.value)
        model.check()
        awaitUntil { model.state.value == UpdateState.UpToDate }
    }
}
