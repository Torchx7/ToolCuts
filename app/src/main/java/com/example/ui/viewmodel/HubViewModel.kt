package com.example.ui.viewmodel

import android.app.Application
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.IntentSenderRequest
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.BuildConfig
import com.example.core.AppUpdateManager
import com.example.core.NetworkSnapshot
import com.example.core.NetworkUtils
import com.example.core.ToolCutsContainer
import com.example.core.UpdateCheckState
import com.example.core.UpdateSourceType
import com.example.ui.theme.ThemePreference
import com.google.android.play.core.appupdate.AppUpdateManagerFactory
import com.google.android.play.core.appupdate.AppUpdateOptions
import com.google.android.play.core.install.InstallStateUpdatedListener
import com.google.android.play.core.install.model.AppUpdateType
import com.google.android.play.core.install.model.InstallStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class HubStats(
    val qrCount: Int = 0,
    val translationCount: Int = 0,
    val transferCount: Int = 0
)

data class AppUpdateUiState(
    val currentVersionName: String = BuildConfig.VERSION_NAME,
    val currentVersionCode: Int = BuildConfig.VERSION_CODE,
    val sourceType: UpdateSourceType = UpdateSourceType.GOOGLE_PLAY,
    val sourceInput: String = "",
    val autoCheckOnLaunch: Boolean = true,
    val checkState: UpdateCheckState = UpdateCheckState.Idle
)

class HubViewModel(application: Application) : AndroidViewModel(application) {
    private val container = ToolCutsContainer.get(application)
    private val preferences = container.preferences
    private val repository = container.repository
    private val playUpdateManager = AppUpdateManagerFactory.create(application.applicationContext)

    val themePreference: StateFlow<ThemePreference> = preferences.themePreference
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ThemePreference.DARK_CRIMSON)

    val stats: StateFlow<HubStats> = combine(
        repository.qrHistory,
        repository.translationHistory,
        repository.transferLogs
    ) { qrs, translations, transfers ->
        HubStats(
            qrCount = qrs.size,
            translationCount = translations.size,
            transferCount = transfers.size
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), HubStats())

    private val _networkSnapshot = MutableStateFlow(NetworkUtils.getNetworkSnapshot(application))
    val networkSnapshot: StateFlow<NetworkSnapshot> = _networkSnapshot.asStateFlow()

    private val _updateUiState = MutableStateFlow(AppUpdateUiState())
    val updateUiState: StateFlow<AppUpdateUiState> = _updateUiState.asStateFlow()

    val serverStatus = container.wifiHttpServer.status

    private val playInstallListener = InstallStateUpdatedListener { state ->
        when (state.installStatus()) {
            InstallStatus.DOWNLOADING -> {
                _updateUiState.value = _updateUiState.value.copy(
                    checkState = UpdateCheckState.PlayDownloading(
                        bytesDownloaded = state.bytesDownloaded(),
                        totalBytes = state.totalBytesToDownload()
                    )
                )
            }
            InstallStatus.DOWNLOADED -> {
                _updateUiState.value = _updateUiState.value.copy(
                    checkState = UpdateCheckState.PlayDownloadedReadyToInstall
                )
            }
            InstallStatus.INSTALLED -> {
                checkForUpdatesNow()
            }
            InstallStatus.FAILED, InstallStatus.CANCELED -> {
                _updateUiState.value = _updateUiState.value.copy(
                    checkState = UpdateCheckState.Error("In-app update canceled or failed. Tap to try again.")
                )
            }
            else -> Unit
        }
    }

    init {
        runCatching { playUpdateManager.registerListener(playInstallListener) }
        viewModelScope.launch {
            val type = preferences.updateSourceType.first()
            val value = preferences.updateSourceValue.first()
            val auto = preferences.autoCheckUpdates.first()
            _updateUiState.value = _updateUiState.value.copy(
                sourceType = type,
                sourceInput = value,
                autoCheckOnLaunch = auto
            )
            if (auto && (type == UpdateSourceType.GOOGLE_PLAY || value.isNotBlank())) {
                checkForUpdatesNow()
            }
        }
    }

    fun refreshNetwork() {
        _networkSnapshot.value = NetworkUtils.getNetworkSnapshot(getApplication())
    }

    fun setThemePreference(preference: ThemePreference) {
        viewModelScope.launch {
            preferences.setThemePreference(preference)
        }
    }

    fun setUpdateSourceType(type: UpdateSourceType) {
        _updateUiState.value = _updateUiState.value.copy(
            sourceType = type,
            checkState = UpdateCheckState.Idle
        )
        viewModelScope.launch {
            val st = _updateUiState.value
            preferences.setUpdateConfig(type, st.sourceInput, st.autoCheckOnLaunch)
        }
    }

    fun setUpdateSourceInput(input: String) {
        _updateUiState.value = _updateUiState.value.copy(sourceInput = input)
    }

    fun setAutoCheckOnLaunch(enabled: Boolean) {
        _updateUiState.value = _updateUiState.value.copy(autoCheckOnLaunch = enabled)
        viewModelScope.launch {
            val st = _updateUiState.value
            preferences.setUpdateConfig(st.sourceType, st.sourceInput, enabled)
        }
    }

    fun checkForUpdatesNow() {
        val st = _updateUiState.value
        viewModelScope.launch {
            preferences.setUpdateConfig(st.sourceType, st.sourceInput, st.autoCheckOnLaunch)
            _updateUiState.value = _updateUiState.value.copy(checkState = UpdateCheckState.Checking)
            val result = AppUpdateManager.checkForUpdates(
                context = getApplication(),
                sourceType = st.sourceType,
                sourceInput = st.sourceInput
            )
            _updateUiState.value = _updateUiState.value.copy(checkState = result)
        }
    }

    fun startPlayInAppUpdate(launcher: ActivityResultLauncher<IntentSenderRequest>) {
        val state = _updateUiState.value.checkState as? UpdateCheckState.PlayUpdateAvailable ?: return
        val updateType = if (state.isFlexibleAllowed) AppUpdateType.FLEXIBLE else AppUpdateType.IMMEDIATE
        runCatching {
            playUpdateManager.startUpdateFlowForResult(
                state.appUpdateInfo,
                launcher,
                AppUpdateOptions.newBuilder(updateType).build()
            )
        }.onFailure { err ->
            _updateUiState.value = _updateUiState.value.copy(
                checkState = UpdateCheckState.Error(err.localizedMessage ?: "Unable to launch in-app update dialog.")
            )
        }
    }

    fun completePlayInAppUpdate() {
        runCatching { playUpdateManager.completeUpdate() }
    }

    override fun onCleared() {
        super.onCleared()
        runCatching { playUpdateManager.unregisterListener(playInstallListener) }
    }
}
