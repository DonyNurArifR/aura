package com.aura.desktop

import com.aura.app.data.Settings
import com.aura.core.UpdateFeed
import com.aura.core.UpdateInfo
import com.aura.core.UpdateResult
import com.aura.core.UpdateSchedule
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What the update rows show. Every step that touches the network or the computer is a state the user can see. */
sealed interface UpdateUi {
    data object Idle : UpdateUi
    data object Checking : UpdateUi
    data class UpToDate(val version: String) : UpdateUi
    data object NoRelease : UpdateUi

    /** [installNote] says why "Download and install" is not offered, or is null when it is. */
    data class Available(val info: UpdateInfo, val installNote: String?) : UpdateUi
    data class Failed(val message: String) : UpdateUi
    data class Downloading(val info: UpdateInfo, val done: Long, val total: Long) : UpdateUi

    /** Verified, waiting for the user's yes. Nothing has run. */
    data class AskToInstall(val prepared: Prepared) : UpdateUi
    data class Installing(val info: UpdateInfo) : UpdateUi
}

/**
 * The update flow for the settings screen. It checks only when the switch is on (at launch, at most once a day) or when the user
 * presses "Check now", and it starts an installer only from [approveInstall], which the screen calls after the user's click.
 */
class UpdateController(
    private val engine: UpdateEngine,
    private val settings: () -> Settings,
    private val changeSettings: ((Settings) -> Settings) -> Unit,
    private val scope: CoroutineScope,
    private val io: CoroutineDispatcher,
    private val now: () -> Long = System::currentTimeMillis,
    private val openInBrowser: (String) -> Unit,
) {
    private val _state = MutableStateFlow<UpdateUi>(UpdateUi.Idle)
    val state: StateFlow<UpdateUi> = _state

    /** Called once when the app starts. Does nothing, and asks nothing, unless the switch is on and a day has passed. */
    fun checkAtLaunch() {
        val s = settings()
        if (UpdateSchedule.dueAtLaunch(s.checkUpdates, s.lastUpdateCheck, now())) checkNow()
    }

    /** The user pressed the button. */
    fun checkNow() {
        if (_state.value is UpdateUi.Checking || _state.value is UpdateUi.Downloading || _state.value is UpdateUi.Installing) return
        _state.value = UpdateUi.Checking
        scope.launch {
            val result = withContext(io) { engine.check() }
            changeSettings { it.copy(lastUpdateCheck = now()) }
            _state.value = when (result) {
                is UpdateResult.UpToDate -> UpdateUi.UpToDate(result.current.toString())
                is UpdateResult.Available -> UpdateUi.Available(result.info, engine.installGate())
                UpdateResult.NoRelease -> UpdateUi.NoRelease
                is UpdateResult.Failed -> UpdateUi.Failed(result.reason)
            }
        }
    }

    /** Opens the release page in the default browser. The address was checked when the release was read. */
    fun openReleasePage() {
        val info = (_state.value as? UpdateUi.Available)?.info ?: (_state.value as? UpdateUi.Downloading)?.info ?: return
        if (UpdateFeed.isReleasePage(info.pageUrl)) openInBrowser(info.pageUrl)
    }

    /** The user pressed "Download and install". This fetches and verifies; it does not install. */
    fun downloadAndVerify() {
        val available = _state.value as? UpdateUi.Available ?: return
        if (available.installNote != null) return
        val info = available.info
        _state.value = UpdateUi.Downloading(info, 0, 0)
        scope.launch {
            val outcome = withContext(io) {
                try {
                    engine.prepare(info) { done, total -> _state.value = UpdateUi.Downloading(info, done, total) }
                } catch (e: UpdateRefused) {
                    e
                }
            }
            _state.value = when (outcome) {
                is Prepared -> UpdateUi.AskToInstall(outcome)
                is UpdateRefused -> UpdateUi.Failed("Not installed: ${outcome.message} The download was deleted.")
                else -> UpdateUi.Failed("Not installed.")
            }
        }
    }

    /** The user said no. The file is deleted. */
    fun cancelInstall() {
        val ask = _state.value as? UpdateUi.AskToInstall ?: return
        ask.prepared.discard()
        _state.value = UpdateUi.Available(ask.prepared.info, engine.installGate())
    }

    /**
     * The user said yes, in the dialog that named the version, file, size and source. Starts the system's installer, and only when it
     * has started calls [quit], so AURA is closed while the installer runs.
     */
    fun approveInstall(quit: () -> Unit) {
        val ask = _state.value as? UpdateUi.AskToInstall ?: return
        _state.value = UpdateUi.Installing(ask.prepared.info)
        scope.launch {
            val started = withContext(io) { engine.install(ask.prepared) }
            if (started) {
                quit()
            } else {
                ask.prepared.discard()
                _state.value = UpdateUi.Failed("The installer did not start. Nothing was changed. Use the release page instead.")
            }
        }
    }
}
