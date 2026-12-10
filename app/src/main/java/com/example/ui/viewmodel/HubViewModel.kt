package com.example.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.NetworkSnapshot
import com.example.core.NetworkUtils
import com.example.core.ToolCutsContainer
import com.example.ui.theme.ThemePreference
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class HubStats(
    val qrCount: Int = 0,
    val translationCount: Int = 0,
    val transferCount: Int = 0
)

class HubViewModel(application: Application) : AndroidViewModel(application) {
    private val container = ToolCutsContainer.get(application)
    private val preferences = container.preferences
    private val repository = container.repository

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

    val serverStatus = container.wifiHttpServer.status

    fun refreshNetwork() {
        _networkSnapshot.value = NetworkUtils.getNetworkSnapshot(getApplication())
    }

    fun setThemePreference(preference: ThemePreference) {
        viewModelScope.launch {
            preferences.setThemePreference(preference)
        }
    }
}
