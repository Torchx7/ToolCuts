package com.example.core

import android.content.Context
import com.example.data.local.PreferencesRepository
import com.example.data.local.ToolCutsDatabase
import com.example.data.local.ToolCutsRepository

class ToolCutsContainer(context: Context) {
    private val appContext = context.applicationContext

    val database: ToolCutsDatabase by lazy { ToolCutsDatabase.getInstance(appContext) }
    val repository: ToolCutsRepository by lazy { ToolCutsRepository(database.toolCutsDao()) }
    val preferences: PreferencesRepository by lazy { PreferencesRepository(appContext) }
    val wifiHttpServer: WifiHttpServer by lazy {
        WifiHttpServer(appContext).also { server ->
            server.onFileTransferEvent = null
        }
    }
    val castDiscoveryManager: CastDiscoveryManager by lazy { CastDiscoveryManager(appContext) }
    val nsdPeerManager: NsdPeerManager by lazy { NsdPeerManager(appContext) }
    val translatorManager: MlKitTranslatorManager by lazy { MlKitTranslatorManager() }

    companion object {
        @Volatile
        private var INSTANCE: ToolCutsContainer? = null

        fun get(context: Context): ToolCutsContainer {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: ToolCutsContainer(context).also { INSTANCE = it }
            }
        }
    }
}
