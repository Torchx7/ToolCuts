package com.example.ui.viewmodel

import android.annotation.SuppressLint
import android.app.Application
import android.bluetooth.BluetoothManager
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.HttpServerStatus
import com.example.core.NearbyNsdPeer
import com.example.core.NetworkSnapshot
import com.example.core.NetworkUtils
import com.example.core.QrGenerator
import com.example.core.ReceivedFileEntry
import com.example.core.SharedFileItem
import com.example.core.ToolCutsContainer
import com.example.core.queryUriMetadata
import com.example.data.local.TransferLogEntity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class BluetoothPeerInfo(
    val name: String,
    val address: String
)

data class ShareUiState(
    val queuedFiles: List<SharedFileItem> = emptyList(),
    val portalQrBitmap: Bitmap? = null,
    val networkSnapshot: NetworkSnapshot = NetworkSnapshot(),
    val bluetoothEnabled: Boolean = false,
    val pairedBluetoothDevices: List<BluetoothPeerInfo> = emptyList(),
    val bluetoothPermissionGranted: Boolean = false,
    val statusNotice: String? = null
)

class ShareViewModel(application: Application) : AndroidViewModel(application) {
    private val container = ToolCutsContainer.get(application)
    private val httpServer = container.wifiHttpServer
    private val nsdPeerManager = container.nsdPeerManager
    private val repository = container.repository

    val serverStatus: StateFlow<HttpServerStatus> = httpServer.status
    val receivedFiles: StateFlow<List<ReceivedFileEntry>> = httpServer.receivedFiles
    val nearbyPeers: StateFlow<List<NearbyNsdPeer>> = nsdPeerManager.peers
    val transferLogs: StateFlow<List<TransferLogEntity>> = repository.transferLogs
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _uiState = MutableStateFlow(ShareUiState())
    val uiState: StateFlow<ShareUiState> = _uiState.asStateFlow()

    init {
        httpServer.onFileTransferEvent = { name, size, direction ->
            viewModelScope.launch {
                repository.logTransfer(
                    fileName = name,
                    fileSizeBytes = size,
                    direction = direction,
                    channel = "Wi-Fi HTTP"
                )
            }
        }
        refreshNetwork()
        refreshBluetoothAdapterOnly()
    }

    fun refreshNetwork() {
        _uiState.value = _uiState.value.copy(
            networkSnapshot = NetworkUtils.getNetworkSnapshot(getApplication())
        )
    }

    fun addFiles(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val newItems = uris.map { queryUriMetadata(getApplication(), it) }
            val merged = (_uiState.value.queuedFiles + newItems).distinctBy { it.uri }
            _uiState.value = _uiState.value.copy(queuedFiles = merged)
            httpServer.updateFiles(merged)
            if (!httpServer.status.value.isRunning) {
                startWifiDropServer()
            }
        }
    }

    fun removeFile(uri: Uri) {
        val updated = _uiState.value.queuedFiles.filterNot { it.uri == uri }
        _uiState.value = _uiState.value.copy(queuedFiles = updated)
        httpServer.updateFiles(updated)
    }

    fun clearQueuedFiles() {
        _uiState.value = _uiState.value.copy(queuedFiles = emptyList())
        httpServer.updateFiles(emptyList())
    }

    fun startWifiDropServer() {
        refreshNetwork()
        httpServer.updateFiles(_uiState.value.queuedFiles)
        val port = httpServer.start(8787)
        nsdPeerManager.registerAndDiscover(port)
        val url = httpServer.status.value.baseUrl
        viewModelScope.launch {
            val qr = QrGenerator.generateQrBitmap(url, sizePx = 560)
            _uiState.value = _uiState.value.copy(
                portalQrBitmap = qr,
                statusNotice = "Drop portal active at $url"
            )
        }
    }

    fun stopWifiDropServer() {
        nsdPeerManager.unregister()
        httpServer.stop()
        _uiState.value = _uiState.value.copy(
            portalQrBitmap = null,
            statusNotice = "Wi-Fi Drop server stopped"
        )
    }

    fun logSystemShare(channel: String) {
        val files = _uiState.value.queuedFiles
        if (files.isEmpty()) return
        viewModelScope.launch {
            files.forEach { file ->
                repository.logTransfer(
                    fileName = file.name,
                    fileSizeBytes = file.sizeBytes,
                    direction = "SENT",
                    channel = channel
                )
            }
        }
    }

    fun refreshBluetoothAdapterOnly() {
        val btManager = getApplication<Application>().getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        val adapter = btManager?.adapter
        _uiState.value = _uiState.value.copy(
            bluetoothEnabled = adapter?.isEnabled == true
        )
    }

    @SuppressLint("MissingPermission")
    fun loadPairedBluetoothDevices(permissionGranted: Boolean) {
        val btManager = getApplication<Application>().getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        val adapter = btManager?.adapter
        if (!permissionGranted || adapter == null) {
            _uiState.value = _uiState.value.copy(
                bluetoothPermissionGranted = permissionGranted,
                bluetoothEnabled = adapter?.isEnabled == true
            )
            return
        }
        val bonded = runCatching {
            adapter.bondedDevices.orEmpty().map { dev ->
                BluetoothPeerInfo(
                    name = dev.name ?: "Bluetooth Device",
                    address = dev.address ?: ""
                )
            }
        }.getOrDefault(emptyList())

        _uiState.value = _uiState.value.copy(
            bluetoothPermissionGranted = true,
            bluetoothEnabled = adapter.isEnabled,
            pairedBluetoothDevices = bonded
        )
    }

    fun deleteReceivedFile(entry: ReceivedFileEntry) {
        runCatching { entry.file.delete() }
        httpServer.refreshReceivedFiles()
    }

    fun clearLogs() {
        viewModelScope.launch { repository.clearTransferLogs() }
    }

    override fun onCleared() {
        super.onCleared()
        nsdPeerManager.unregister()
    }
}
