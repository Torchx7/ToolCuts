package com.example.ui.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Cast
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.Cast
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.ui.graphics.vector.ImageVector
import kotlinx.serialization.Serializable

@Serializable
sealed interface AppRoute {
    @Serializable data object Hub : AppRoute
    @Serializable data object Cast : AppRoute
    @Serializable data object Qr : AppRoute
    @Serializable data class Translate(val initialText: String = "") : AppRoute
    @Serializable data object Share : AppRoute
    @Serializable data object Tools : AppRoute
}

enum class TopDestination(
    val label: String,
    val shortLabel: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
) {
    HUB("Hub", "Hub", Icons.Filled.GridView, Icons.Outlined.GridView, "nav_hub"),
    CAST("Cast", "Cast", Icons.Filled.Cast, Icons.Outlined.Cast, "nav_cast"),
    QR("QR", "QR", Icons.Filled.QrCodeScanner, Icons.Outlined.QrCodeScanner, "nav_qr"),
    TRANSLATE("Translate", "Lang", Icons.Filled.Translate, Icons.Outlined.Translate, "nav_translate"),
    SHARE("Share", "Share", Icons.Filled.Share, Icons.Outlined.Share, "nav_share"),
    TOOLS("Tools", "Tools", Icons.Filled.Build, Icons.Outlined.Build, "nav_tools")
}
