package com.example.core

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Build
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class NearbyNsdPeer(
    val serviceName: String,
    val hostAddress: String,
    val port: Int
) {
    val dropUrl: String get() = "http://$hostAddress:$port"
}

class NsdPeerManager(context: Context) {

    private val nsdManager = context.getSystemService(Context.NSD_SERVICE) as? NsdManager
    private val serviceType = "_toolcuts._tcp."
    private val localServiceName = "ToolCuts-${Build.MODEL.take(16).replace(" ", "")}"

    private val _peers = MutableStateFlow<List<NearbyNsdPeer>>(emptyList())
    val peers: StateFlow<List<NearbyNsdPeer>> = _peers.asStateFlow()

    private var regListener: NsdManager.RegistrationListener? = null
    private var discoveryListener: NsdManager.DiscoveryListener? = null
    private val peerMap = LinkedHashMap<String, NearbyNsdPeer>()

    fun registerAndDiscover(port: Int) {
        val manager = nsdManager ?: return
        unregister()

        val info = NsdServiceInfo().apply {
            serviceName = localServiceName
            this.serviceType = this@NsdPeerManager.serviceType
            this.port = port
        }

        val registration = object : NsdManager.RegistrationListener {
            override fun onServiceRegistered(nsdServiceInfo: NsdServiceInfo) {}
            override fun onRegistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {}
            override fun onServiceUnregistered(arg0: NsdServiceInfo) {}
            override fun onUnregistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {}
        }
        regListener = registration
        runCatching {
            manager.registerService(info, NsdManager.PROTOCOL_DNS_SD, registration)
        }

        val discovery = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(regType: String) {}
            override fun onServiceFound(serviceInfo: NsdServiceInfo) {
                if (serviceInfo.serviceName.startsWith(localServiceName)) return
                @Suppress("DEPRECATION")
                manager.resolveService(serviceInfo, object : NsdManager.ResolveListener {
                    override fun onResolveFailed(info: NsdServiceInfo, errorCode: Int) {}
                    override fun onServiceResolved(resolved: NsdServiceInfo) {
                        @Suppress("DEPRECATION")
                        val host = resolved.host?.hostAddress ?: return
                        synchronized(peerMap) {
                            peerMap[resolved.serviceName] = NearbyNsdPeer(
                                serviceName = resolved.serviceName,
                                hostAddress = host,
                                port = resolved.port
                            )
                            _peers.value = peerMap.values.toList()
                        }
                    }
                })
            }

            override fun onServiceLost(serviceInfo: NsdServiceInfo) {
                synchronized(peerMap) {
                    peerMap.remove(serviceInfo.serviceName)
                    _peers.value = peerMap.values.toList()
                }
            }

            override fun onDiscoveryStopped(serviceType: String) {}
            override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                runCatching { manager.stopServiceDiscovery(this) }
            }

            override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {
                runCatching { manager.stopServiceDiscovery(this) }
            }
        }
        discoveryListener = discovery
        runCatching {
            manager.discoverServices(serviceType, NsdManager.PROTOCOL_DNS_SD, discovery)
        }
    }

    fun unregister() {
        regListener?.let { listener ->
            runCatching { nsdManager?.unregisterService(listener) }
        }
        regListener = null
        discoveryListener?.let { listener ->
            runCatching { nsdManager?.stopServiceDiscovery(listener) }
        }
        discoveryListener = null
        synchronized(peerMap) {
            peerMap.clear()
            _peers.value = emptyList()
        }
    }
}
