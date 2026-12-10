package com.example.ui.viewmodel

import android.app.Application
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.CastTargetKind
import com.example.core.DiscoveredCastDevice
import com.example.core.HttpServerStatus
import com.example.core.NetworkUtils
import com.example.core.QrGenerator
import com.example.core.ScreenCastService
import com.example.core.ScreenMirrorState
import com.example.core.SharedFileItem
import com.example.core.ToolCutsContainer
import com.example.core.TvCastPayload
import com.example.core.queryUriMetadata
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

enum class CastContentMode(val label: String) {
    SCREEN("Screen Mirror"),
    MEDIA("Media & Files"),
    URL_OR_TEXT("Web URL / Text")
}

data class CastUiState(
    val contentMode: CastContentMode = CastContentMode.SCREEN,
    val selectedMedia: SharedFileItem? = null,
    val directMediaUrl: String? = null,
    val tvQrBitmap: Bitmap? = null,
    val externalUrlInput: String = "",
    val boardTitleInput: String = "",
    val boardBodyInput: String = "",
    val manualIpInput: String = "",
    val castFeedback: String? = null,
    val isPushingToTv: Boolean = false,
    val isWifiConnected: Boolean = true,
    val localIp: String = "127.0.0.1"
)

class CastViewModel(application: Application) : AndroidViewModel(application) {
    private val container = ToolCutsContainer.get(application)
    private val castDiscovery = container.castDiscoveryManager
    private val httpServer = container.wifiHttpServer
    private val repository = container.repository

    val devices: StateFlow<List<DiscoveredCastDevice>> = castDiscovery.devices
    val isScanning: StateFlow<Boolean> = castDiscovery.isScanning
    val serverStatus: StateFlow<HttpServerStatus> = httpServer.status
    val tvCastPayload: StateFlow<TvCastPayload> = httpServer.tvCastPayload
    val screenMirrorState: StateFlow<ScreenMirrorState> = ScreenCastService.state

    private val _uiState = MutableStateFlow(CastUiState())
    val uiState: StateFlow<CastUiState> = _uiState.asStateFlow()

    init {
        refreshConnectivity()
        scanAllCastDevices()
        ensureUniversalReceiverStarted()
    }

    fun setContentMode(mode: CastContentMode) {
        _uiState.value = _uiState.value.copy(contentMode = mode)
    }

    fun refreshConnectivity() {
        val snap = NetworkUtils.getNetworkSnapshot(getApplication())
        _uiState.value = _uiState.value.copy(
            isWifiConnected = snap.isConnected,
            localIp = snap.localIp
        )
    }

    fun ensureUniversalReceiverStarted() {
        refreshConnectivity()
        if (!httpServer.status.value.isRunning) {
            httpServer.start(8787)
        }
        val tvUrl = httpServer.status.value.tvReceiverUrl
        if (tvUrl.isNotBlank()) {
            viewModelScope.launch {
                val qr = QrGenerator.generateQrBitmap(tvUrl, sizePx = 560)
                _uiState.value = _uiState.value.copy(tvQrBitmap = qr)
            }
        }
    }

    fun scanAllCastDevices() {
        refreshConnectivity()
        castDiscovery.startDiscovery()
        viewModelScope.launch {
            castDiscovery.scanSsdpAllDevices()
        }
    }

    fun startScreenMirror(resultCode: Int, data: Intent) {
        ensureUniversalReceiverStarted()
        ScreenCastService.start(getApplication(), resultCode, data)
        _uiState.value = _uiState.value.copy(
            castFeedback = "Live screen mirror started — open ${httpServer.status.value.tvReceiverUrl} on any TV or browser."
        )
    }

    fun stopScreenMirror() {
        ScreenCastService.stop(getApplication())
        _uiState.value = _uiState.value.copy(castFeedback = "Screen mirroring stopped.")
    }

    fun selectMediaForCast(uri: Uri) {
        viewModelScope.launch {
            val item = queryUriMetadata(getApplication(), uri)
            httpServer.updateFiles(listOf(item))
            ensureUniversalReceiverStarted()
            val url = httpServer.mediaUrlForIndex(0)
            if (url != null) {
                httpServer.setTvCastMode(TvCastPayload.Media(url, item.name, item.mimeType))
            }
            _uiState.value = _uiState.value.copy(
                selectedMedia = item,
                directMediaUrl = url,
                castFeedback = "Now casting ${item.name} to TV Receiver & DLNA/Roku targets."
            )
            repository.logTransfer(
                fileName = item.name,
                fileSizeBytes = item.sizeBytes,
                direction = "CAST",
                channel = "Universal Cast"
            )
        }
    }

    fun updateUrlInput(url: String) {
        _uiState.value = _uiState.value.copy(externalUrlInput = url)
    }

    fun updateBoardInputs(title: String, body: String) {
        _uiState.value = _uiState.value.copy(boardTitleInput = title, boardBodyInput = body)
    }

    fun updateManualIpInput(ip: String) {
        _uiState.value = _uiState.value.copy(manualIpInput = ip)
    }

    fun castExternalUrl() {
        val raw = _uiState.value.externalUrlInput.trim()
        if (raw.isBlank()) {
            _uiState.value = _uiState.value.copy(castFeedback = "Paste a video, stream, or website URL first.")
            return
        }
        val normalized = if (raw.startsWith("http://", true) || raw.startsWith("https://", true)) {
            raw
        } else {
            "https://$raw"
        }
        ensureUniversalReceiverStarted()
        httpServer.setTvCastMode(TvCastPayload.ExternalUrl(normalized, "Web / Stream Cast"))
        _uiState.value = _uiState.value.copy(
            directMediaUrl = normalized,
            castFeedback = "Casting URL to TV Receiver & compatible Smart TVs."
        )
    }

    fun castBoardText() {
        val title = _uiState.value.boardTitleInput.trim().ifBlank { "ToolCuts Cast Board" }
        val body = _uiState.value.boardBodyInput.trim()
        if (body.isBlank()) {
            _uiState.value = _uiState.value.copy(castFeedback = "Enter text or notes to display on the TV.")
            return
        }
        ensureUniversalReceiverStarted()
        httpServer.setTvCastMode(TvCastPayload.BoardText(title, body))
        _uiState.value = _uiState.value.copy(
            castFeedback = "Displayed note on TV Receiver (${httpServer.status.value.tvReceiverUrl})."
        )
    }

    fun stopUniversalServer() {
        ScreenCastService.stop(getApplication())
        httpServer.stop()
        _uiState.value = _uiState.value.copy(
            directMediaUrl = null,
            tvQrBitmap = null,
            castFeedback = "Cast receiver stopped."
        )
    }

    fun addManualIpDevice() {
        val ip = _uiState.value.manualIpInput.trim()
        if (ip.isBlank()) return
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isPushingToTv = true, castFeedback = "Probing $ip...")
            val dev = castDiscovery.probeManualHost(ip)
            _uiState.value = _uiState.value.copy(
                isPushingToTv = false,
                manualIpInput = "",
                castFeedback = "Added ${dev.name} (${dev.protocol})."
            )
        }
    }

    fun castToDevice(device: DiscoveredCastDevice, onOpenSystemMirror: () -> Unit) {
        when (device.kind) {
            CastTargetKind.MEDIA_ROUTER -> {
                val switched = castDiscovery.selectMediaRouterRoute(device.id)
                _uiState.value = _uiState.value.copy(
                    castFeedback = if (switched) "Switched audio/media output to ${device.name}" else "Opening Cast settings for ${device.name}"
                )
                if (!switched) onOpenSystemMirror()
            }

            CastTargetKind.DLNA_UPNP -> {
                val controlUrl = device.avTransportControlUrl
                val mediaUrl = resolveActiveStreamUrl()
                if (controlUrl == null || mediaUrl == null) {
                    _uiState.value = _uiState.value.copy(
                        castFeedback = "Pick media, paste a stream URL, or start Screen Mirror first to push to ${device.name}."
                    )
                    return
                }
                val (title, mime) = resolveActiveMediaMeta()
                viewModelScope.launch {
                    _uiState.value = _uiState.value.copy(isPushingToTv = true, castFeedback = "Casting to ${device.name}...")
                    castDiscovery.castUrlToDlnaDevice(controlUrl, mediaUrl, title, mime)
                        .onSuccess {
                            _uiState.value = _uiState.value.copy(
                                isPushingToTv = false,
                                castFeedback = "Now playing on ${device.name}"
                            )
                        }
                        .onFailure { err ->
                            _uiState.value = _uiState.value.copy(
                                isPushingToTv = false,
                                castFeedback = "DLNA push failed (${err.localizedMessage}). Open ${httpServer.status.value.tvReceiverUrl} in ${device.name}'s browser."
                            )
                        }
                }
            }

            CastTargetKind.ROKU_ECP -> {
                val hostIp = device.hostIp ?: return
                val mediaUrl = resolveActiveStreamUrl()
                if (mediaUrl == null) {
                    _uiState.value = _uiState.value.copy(
                        castFeedback = "Select a photo, video, audio, or stream URL first to cast to ${device.name}."
                    )
                    return
                }
                val (title, mime) = resolveActiveMediaMeta()
                viewModelScope.launch {
                    _uiState.value = _uiState.value.copy(isPushingToTv = true, castFeedback = "Launching on ${device.name}...")
                    castDiscovery.castUrlToRoku(hostIp, mediaUrl, title, mime)
                        .onSuccess {
                            _uiState.value = _uiState.value.copy(
                                isPushingToTv = false,
                                castFeedback = "Sent media to ${device.name} (Roku)."
                            )
                        }
                        .onFailure { err ->
                            _uiState.value = _uiState.value.copy(
                                isPushingToTv = false,
                                castFeedback = "Roku ECP note: ${err.localizedMessage}. You can also open ${httpServer.status.value.tvReceiverUrl} on TV."
                            )
                        }
                }
            }

            CastTargetKind.GOOGLE_CAST, CastTargetKind.FIRE_TV, CastTargetKind.DIAL_TV -> {
                ensureUniversalReceiverStarted()
                _uiState.value = _uiState.value.copy(
                    castFeedback = "For ${device.name}: use Wireless Display for full system screen cast, or open ${httpServer.status.value.tvReceiverUrl} in the TV browser."
                )
                onOpenSystemMirror()
            }

            CastTargetKind.AIRPLAY, CastTargetKind.MANUAL_HOST -> {
                ensureUniversalReceiverStarted()
                _uiState.value = _uiState.value.copy(
                    castFeedback = "Open ${httpServer.status.value.tvReceiverUrl} on ${device.name} (or scan the QR code) to mirror & cast."
                )
            }
        }
    }

    private fun resolveActiveStreamUrl(): String? {
        return when (val payload = httpServer.tvCastPayload.value) {
            is TvCastPayload.Media -> payload.url
            is TvCastPayload.ExternalUrl -> payload.url
            is TvCastPayload.ScreenMirror -> httpServer.status.value.screenMjpegUrl.takeIf { it.isNotBlank() }
            else -> _uiState.value.directMediaUrl
        }
    }

    private fun resolveActiveMediaMeta(): Pair<String, String> {
        return when (val payload = httpServer.tvCastPayload.value) {
            is TvCastPayload.Media -> payload.title to payload.mimeType
            is TvCastPayload.ExternalUrl -> payload.title to "video/mp4"
            is TvCastPayload.ScreenMirror -> "ToolCuts Live Screen" to "image/jpeg"
            else -> "ToolCuts Cast" to "video/mp4"
        }
    }

    override fun onCleared() {
        super.onCleared()
        castDiscovery.stopDiscovery()
    }
}
