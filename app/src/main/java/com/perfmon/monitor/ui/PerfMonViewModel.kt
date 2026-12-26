package com.perfmon.monitor.ui

import android.app.Application
import android.os.SystemClock
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.perfmon.monitor.data.AppLanguage
import com.perfmon.monitor.data.ResourceHistory
import com.perfmon.monitor.data.RootAccessState
import com.perfmon.monitor.data.RootMode
import com.perfmon.monitor.data.RootProcessSnapshot
import com.perfmon.monitor.data.RootStatus
import com.perfmon.monitor.data.SettingsStore
import com.perfmon.monitor.data.Snapshot
import com.perfmon.monitor.data.SystemSampler
import com.perfmon.monitor.data.ThemeMode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class MonitorUiState(
    val snapshot: Snapshot? = null,
    val history: ResourceHistory = ResourceHistory(),
    /** True while the periodic sampler is active. */
    val sampling: Boolean = false,
    /** True only when the user explicitly pressed pause. */
    val userPaused: Boolean = false,
    val intervalMs: Long = SettingsStore.DEFAULT_INTERVAL_MS,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val language: AppLanguage = AppLanguage.SYSTEM,
    val rootMode: RootMode = RootMode.AUTOMATIC,
    val rootStatus: RootStatus = RootStatus(),
    val rootProcesses: RootProcessSnapshot? = null,
    /** Non-null after a sampling error; an empty string means no OS detail. */
    val errorMessage: String? = null,
)

class PerfMonViewModel(application: Application) : AndroidViewModel(application) {
    private val settings = SettingsStore(application)
    private val sampler = SystemSampler(application)
    private val initialRootMode = settings.rootMode
    private val _uiState = MutableStateFlow(
        MonitorUiState(
            intervalMs = settings.intervalMs,
            themeMode = settings.themeMode,
            language = settings.language,
            rootMode = initialRootMode,
            rootStatus = RootStatus(
                state = if (initialRootMode == RootMode.DISABLED) {
                    RootAccessState.DISABLED
                } else {
                    RootAccessState.UNKNOWN
                },
            ),
        ),
    )
    val uiState: StateFlow<MonitorUiState> = _uiState.asStateFlow()

    private var samplingJob: Job? = null
    private var rootProbeJob: Job? = null
    private var inForeground = false

    /** Called from Activity.onStart/onStop so sampling never runs while hidden. */
    fun setForeground(foreground: Boolean) {
        if (inForeground == foreground) return
        inForeground = foreground
        restartSampling()
        if (foreground) maybeProbeRoot(force = false)
    }

    fun togglePause() {
        _uiState.update { it.copy(userPaused = !it.userPaused) }
        restartSampling()
    }

    fun setInterval(intervalMs: Long) {
        if (intervalMs !in SettingsStore.SUPPORTED_INTERVALS) return
        settings.intervalMs = intervalMs
        _uiState.update { it.copy(intervalMs = intervalMs) }
        restartSampling()
    }

    fun setThemeMode(mode: ThemeMode) {
        settings.themeMode = mode
        _uiState.update { it.copy(themeMode = mode) }
    }

    fun setLanguage(language: AppLanguage) {
        settings.language = language
        _uiState.update { it.copy(language = language) }
    }

    fun setRootMode(mode: RootMode) {
        if (_uiState.value.rootMode == mode) return
        settings.rootMode = mode
        if (mode == RootMode.DISABLED) {
            rootProbeJob?.cancel()
            rootProbeJob = null
            sampler.setRootEnhancementEnabled(false)
            _uiState.update { state ->
                state.copy(
                    rootMode = mode,
                    rootStatus = RootStatus(
                        state = RootAccessState.DISABLED,
                        suBinaryPresent = state.rootStatus.suBinaryPresent,
                    ),
                    rootProcesses = null,
                )
            }
            restartSampling()
            return
        }

        if (sampler.isRootGranted()) {
            enableRootEnhancement()
            return
        }
        _uiState.update { state ->
            state.copy(
                rootMode = RootMode.AUTOMATIC,
                rootStatus = RootStatus(
                    state = RootAccessState.UNKNOWN,
                    suBinaryPresent = state.rootStatus.suBinaryPresent,
                ),
                rootProcesses = null,
            )
        }
        maybeProbeRoot(force = true)
    }

    /** Retry button in settings/device page; re-requests su authorization if needed. */
    fun requestRootAccess() {
        if (_uiState.value.rootMode == RootMode.DISABLED) {
            settings.rootMode = RootMode.AUTOMATIC
            _uiState.update {
                it.copy(
                    rootMode = RootMode.AUTOMATIC,
                    rootStatus = RootStatus(
                        state = RootAccessState.UNKNOWN,
                        suBinaryPresent = it.rootStatus.suBinaryPresent,
                    ),
                    rootProcesses = null,
                )
            }
        }
        if (sampler.isRootGranted()) {
            enableRootEnhancement()
        } else {
            maybeProbeRoot(force = true)
        }
    }

    fun retrySampling() {
        _uiState.update { it.copy(errorMessage = null, userPaused = false) }
        restartSampling()
    }

    private fun enableRootEnhancement() {
        sampler.setRootEnhancementEnabled(true)
        _uiState.update { state ->
            state.copy(
                rootMode = RootMode.AUTOMATIC,
                rootStatus = RootStatus(state = RootAccessState.GRANTED, suBinaryPresent = true),
                rootProcesses = null,
            )
        }
        restartSampling()
    }

    private fun maybeProbeRoot(force: Boolean) {
        val state = _uiState.value
        if (state.rootMode != RootMode.AUTOMATIC) return
        if (sampler.isRootGranted()) {
            enableRootEnhancement()
            return
        }
        if (rootProbeJob?.isActive == true) return
        if (!force && state.rootStatus.state != RootAccessState.UNKNOWN) return

        rootProbeJob = viewModelScope.launch {
            try {
                val suPresent = withContext(Dispatchers.IO) { sampler.hasRootBinary() }
                if (!suPresent) {
                    _uiState.update {
                        it.copy(rootStatus = RootStatus(state = RootAccessState.NOT_ROOT, suBinaryPresent = false))
                    }
                    return@launch
                }
                _uiState.update {
                    it.copy(rootStatus = RootStatus(state = RootAccessState.CHECKING, suBinaryPresent = true))
                }
                val result = withContext(Dispatchers.IO) { sampler.requestRootAccess() }
                if (result.granted) {
                    enableRootEnhancement()
                } else {
                    _uiState.update {
                        it.copy(
                            rootStatus = RootStatus(
                                state = RootAccessState.DENIED,
                                suBinaryPresent = result.suBinaryPresent,
                                detail = result.detail,
                            ),
                        )
                    }
                }
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (_: Throwable) {
                _uiState.update { state ->
                    if (state.rootStatus.state == RootAccessState.CHECKING) {
                        state.copy(rootStatus = RootStatus(RootAccessState.DENIED, true, "probe_error"))
                    } else {
                        state
                    }
                }
            }
        }
    }

    private fun restartSampling() {
        samplingJob?.cancel()
        samplingJob = null
        val active = inForeground && !_uiState.value.userPaused
        _uiState.update { it.copy(sampling = active, errorMessage = null) }
        if (!active) return

        val interval = _uiState.value.intervalMs
        samplingJob = viewModelScope.launch {
            try {
                // Counters are baselined when sampling starts. The short settle
                // window makes the very first /proc and TrafficStats deltas useful
                // without carrying a stale background gap into the chart.
                withContext(Dispatchers.IO) { sampler.resetBaselines() }
                delay(STARTUP_SETTLE_MS)
                var cyclesCompleted = 0
                var nextProcessScanAtMs = -1L
                while (isActive) {
                    val cycleStartedMs = SystemClock.elapsedRealtime()
                    val sample = withContext(Dispatchers.IO) { sampler.sample() }
                    val rootStillGranted = sampler.isRootGranted()
                    _uiState.update { state ->
                        val updated = state.copy(
                            snapshot = sample,
                            history = state.history.append(sample),
                            errorMessage = null,
                        )
                        if (state.rootStatus.state == RootAccessState.GRANTED && !rootStillGranted) {
                            updated.copy(
                                rootStatus = RootStatus(
                                    state = RootAccessState.DENIED,
                                    suBinaryPresent = state.rootStatus.suBinaryPresent,
                                    detail = "session_lost",
                                ),
                                rootProcesses = null,
                            )
                        } else {
                            updated
                        }
                    }
                    cyclesCompleted++

                    val currentState = _uiState.value
                    val rootNowActive = currentState.rootMode == RootMode.AUTOMATIC &&
                        currentState.rootStatus.state == RootAccessState.GRANTED
                    if (rootNowActive) {
                        // Process scanning shares the persistent root shell with
                        // metric reads and runs sequentially in this same loop,
                        // so there are never concurrent su prompts/commands.
                        if (nextProcessScanAtMs < 0L && cyclesCompleted >= 2) {
                            nextProcessScanAtMs = 0L
                        }
                        if (nextProcessScanAtMs >= 0L && SystemClock.elapsedRealtime() >= nextProcessScanAtMs) {
                            val processes = withContext(Dispatchers.IO) { sampler.sampleRootProcesses() }
                            if (processes != null) {
                                _uiState.update { it.copy(rootProcesses = processes) }
                            }
                            nextProcessScanAtMs = SystemClock.elapsedRealtime() + ROOT_PROCESS_REFRESH_MS
                        }
                    } else {
                        nextProcessScanAtMs = -1L
                    }
                    val waitMs = interval - (SystemClock.elapsedRealtime() - cycleStartedMs)
                    if (waitMs > 0L) delay(waitMs)
                }
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (error: Throwable) {
                _uiState.update {
                    it.copy(
                        sampling = false,
                        errorMessage = error.message ?: "",
                    )
                }
            }
        }
    }

    override fun onCleared() {
        samplingJob?.cancel()
        rootProbeJob?.cancel()
        sampler.close()
        super.onCleared()
    }

    private companion object {
        const val STARTUP_SETTLE_MS = 320L
        const val ROOT_PROCESS_REFRESH_MS = 5_000L
    }
}
