package com.saadm.zenith.ui.update

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.saadm.zenith.data.preferences.AppPreferencesStore
import com.saadm.zenith.domain.update.AppUpdate
import com.saadm.zenith.domain.update.Updater
import com.saadm.zenith.domain.update.checkIsDue
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface UpdateState {
    data object Checking : UpdateState
    data object UpToDate : UpdateState
    data class Available(val update: AppUpdate) : UpdateState
    data class Failed(val why: String) : UpdateState
}

@HiltViewModel
class UpdateViewModel @Inject constructor(
    private val updater: Updater,
    private val preferences: AppPreferencesStore
) : ViewModel() {

    private val _state = MutableStateFlow<UpdateState?>(null)

    /** Null when there is nothing to show. */
    val state: StateFlow<UpdateState?> = _state.asStateFlow()

    private var job: Job? = null

    /** The weekly look, if the user switched it on. It speaks up only when there is something newer. */
    fun checkIfDue(now: Long = System.currentTimeMillis()) {
        viewModelScope.launch {
            val stored = preferences.preferencesFlow.first()
            if (stored.autoUpdateCheck && checkIsDue(stored.lastUpdateCheck, now) && _state.value == null) look(quiet = true, now)
        }
    }

    fun check() = look(quiet = false, System.currentTimeMillis())

    private fun look(quiet: Boolean, now: Long) {
        job?.cancel()
        if (!quiet) _state.value = UpdateState.Checking
        job = viewModelScope.launch {
            try {
                val latest = updater.latest()
                preferences.updateLastUpdateCheck(now)
                _state.value = when {
                    latest.versionCode > updater.installedVersion -> UpdateState.Available(latest)
                    quiet -> null
                    else -> UpdateState.UpToDate
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // A call cut short by Cancel may fail rather than cancel; that is not news.
                ensureActive()
                if (!quiet) _state.value = UpdateState.Failed("Could not check for updates. Try again when you are online.")
            }
        }
    }

    /** No browser took the download. */
    fun cannotOpen() {
        _state.value = UpdateState.Failed("No app on this phone could open the download.")
    }

    fun dismiss() {
        job?.cancel()
        _state.value = null
    }
}
