package com.example.ui.screens

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AcUnit
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Cast
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SettingsBrightness
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.core.UpdateCheckState
import com.example.ui.components.AnimatedStaggerReveal
import com.example.ui.components.AppUpdateCenterCard
import com.example.ui.components.PrecisionCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.components.ToolCutsLogoMark
import com.example.ui.components.UpdateAvailableBanner
import com.example.ui.navigation.TopDestination
import com.example.ui.theme.ThemePreference
import com.example.ui.viewmodel.HubViewModel

@Composable
fun HubScreen(
    viewModel: HubViewModel,
    onNavigate: (TopDestination) -> Unit,
    modifier: Modifier = Modifier
) {
    val themePref by viewModel.themePreference.collectAsStateWithLifecycle()
    val net by viewModel.networkSnapshot.collectAsStateWithLifecycle()
    val stats by viewModel.stats.collectAsStateWithLifecycle()
    val serverStatus by viewModel.serverStatus.collectAsStateWithLifecycle()
    val updateUiState by viewModel.updateUiState.collectAsStateWithLifecycle()

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .widthIn(max = 820.dp),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(180.dp)
                    .clip(MaterialTheme.shapes.large)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_toolbox_hero_1796938533055),
                    contentDescription = "ToolCuts Raft dark carbon hero banner",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                val heroTopTint = when (themePref) {
                    ThemePreference.FIRE_TORCH -> MaterialTheme.colorScheme.primary.copy(alpha = 0.42f)
                    ThemePreference.ICE_CRYO -> MaterialTheme.colorScheme.primary.copy(alpha = 0.34f)
                    else -> Color.Black.copy(alpha = 0.25f)
                }
                val heroBottomTint = when (themePref) {
                    ThemePreference.FIRE_TORCH -> Color(0xFF1A0702).copy(alpha = 0.90f)
                    ThemePreference.ICE_CRYO -> Color(0xFF041322).copy(alpha = 0.90f)
                    else -> Color.Black.copy(alpha = 0.88f)
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(heroTopTint, heroBottomTint)
                            )
                        )
                        .padding(18.dp)
                ) {
                    Row(
                        modifier = Modifier.align(Alignment.TopStart),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        ToolCutsLogoMark(size = 48.dp)
                        Column {
                            Text(
                                text = "ToolCuts Raft",
                                style = MaterialTheme.typography.headlineMedium,
                                color = Color.White
                            )
                            Text(
                                text = "Cast • QR • Translate • Share • Diagnostics",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFFD4D4DC)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StatusPill(
                            label = if (net.isConnected) "${net.transportLabel} • ${net.localIp}" else "Offline",
                            isActive = net.isConnected,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (serverStatus.isRunning) {
                            StatusPill(
                                label = "Portal :${serverStatus.port}",
                                isActive = true
                            )
                        }
                    }
                }
            }
        }

        val showUpdateBanner = updateUiState.checkState is UpdateCheckState.UpdateAvailable ||
            updateUiState.checkState is UpdateCheckState.PlayUpdateAvailable ||
            updateUiState.checkState is UpdateCheckState.PlayDownloadedReadyToInstall
        if (showUpdateBanner) {
            item {
                val bannerLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
                    contract = androidx.activity.result.contract.ActivityResultContracts.StartIntentSenderForResult()
                ) {}
                UpdateAvailableBanner(
                    checkState = updateUiState.checkState,
                    onTriggerPlayUpdate = { viewModel.startPlayInAppUpdate(bannerLauncher) },
                    onCompletePlayUpdate = viewModel::completePlayInAppUpdate
                )
            }
        }

        item {
            PrecisionCard {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Wifi,
                            contentDescription = "Network status",
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Column {
                            Text(
                                text = "${net.transportLabel} Interface",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = buildString {
                                    append("IP ${net.localIp}")
                                    net.linkSpeedMbps?.let { append(" • ${it} Mbps") }
                                    net.frequencyMhz?.let { append(" • ${it} MHz") }
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    var refreshSpin by remember { mutableFloatStateOf(0f) }
                    val refreshAngle by animateFloatAsState(
                        targetValue = refreshSpin,
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioMediumBouncy,
                            stiffness = Spring.StiffnessLow
                        ),
                        label = "hub_refresh_spin"
                    )
                    IconButton(
                        onClick = {
                            refreshSpin += 360f
                            viewModel.refreshNetwork()
                        },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("hub_refresh_network")
                    ) {
                        Icon(
                            Icons.Filled.Refresh,
                            contentDescription = "Refresh network status",
                            modifier = Modifier.graphicsLayer { rotationZ = refreshAngle }
                        )
                    }
                }
            }
        }

        item {
            SectionHeader(
                title = "Core Utilities",
                subtitle = "Launch any precision module"
            )
        }

        item {
            AnimatedStaggerReveal(delayMillis = 70) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        HubToolTile(
                            title = "Screen & Media Cast",
                            description = "Mirror screen, stream video/photos to Smart TVs & browsers",
                            icon = Icons.Filled.Cast,
                            badge = "DLNA • Mirror",
                            testTag = "hub_tile_cast",
                            onClick = { onNavigate(TopDestination.CAST) },
                            modifier = Modifier.weight(1f)
                        )
                        HubToolTile(
                            title = "QR & Barcode",
                            description = "Live CameraX scanner, photo scan, Wi-Fi QR generator",
                            icon = Icons.Filled.QrCodeScanner,
                            badge = "${stats.qrCount} saved",
                            testTag = "hub_tile_qr",
                            onClick = { onNavigate(TopDestination.QR) },
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        HubToolTile(
                            title = "Google Translate",
                            description = "59+ languages, auto-detect, voice & offline models",
                            icon = Icons.Filled.Translate,
                            badge = "${stats.translationCount} saved",
                            testTag = "hub_tile_translate",
                            onClick = { onNavigate(TopDestination.TRANSLATE) },
                            modifier = Modifier.weight(1f)
                        )
                        HubToolTile(
                            title = "Fast File Share",
                            description = "Wi-Fi QR drop, two-way browser upload & Bluetooth",
                            icon = Icons.Filled.Share,
                            badge = "${stats.transferCount} logs",
                            testTag = "hub_tile_share",
                            onClick = { onNavigate(TopDestination.SHARE) },
                            modifier = Modifier.weight(1f)
                        )
                    }

                    HubToolTile(
                        title = "ToolCuts Utility Lab",
                        description = "Speed Test • Wi-Fi & SSL • Sensors & Ruler • Video & Audio • Morse, JWT, TOTP & HTTP • Cron, IDs, Chmod & Base • TCP Ports, Tuner, PDF Lab & Dice • Timezones, Diff, CSV↔JSON & Pomodoro",
                        icon = Icons.Filled.Build,
                        badge = "49 Built-In Tools",
                        testTag = "hub_tile_tools",
                        onClick = { onNavigate(TopDestination.TOOLS) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        item {
            SectionHeader(
                title = "Appearance",
                subtitle = themePref.description
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ThemePreference.entries.forEach { option ->
                    val icon = when (option) {
                        ThemePreference.DARK_CRIMSON -> Icons.Filled.DarkMode
                        ThemePreference.FIRE_TORCH -> Icons.Filled.LocalFireDepartment
                        ThemePreference.ICE_CRYO -> Icons.Filled.AcUnit
                        ThemePreference.LIGHT_CRIMSON -> Icons.Filled.LightMode
                        ThemePreference.SYSTEM -> Icons.Filled.SettingsBrightness
                    }
                    FilterChip(
                        selected = themePref == option,
                        onClick = { viewModel.setThemePreference(option) },
                        leadingIcon = {
                            Box(
                                modifier = Modifier
                                    .size(18.dp)
                                    .clip(CircleShape)
                                    .background(
                                        Brush.linearGradient(
                                            listOf(option.swatchPrimary, option.swatchSecondary)
                                        )
                                    )
                                    .border(
                                        width = 1.dp,
                                        color = Color.White.copy(alpha = 0.45f),
                                        shape = CircleShape
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(11.dp)
                                )
                            }
                        },
                        label = { Text(option.label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                        ),
                        modifier = Modifier.testTag("theme_chip_${option.name.lowercase()}")
                    )
                }
            }
        }

        item {
            SectionHeader(
                title = "App Updates",
                subtitle = "Check for updates in-app with one tap (no repo setup required)"
            )
            Spacer(modifier = Modifier.height(6.dp))
            AppUpdateCenterCard(
                updateState = updateUiState,
                onSelectSourceType = viewModel::setUpdateSourceType,
                onSourceInputChange = viewModel::setUpdateSourceInput,
                onAutoCheckToggle = viewModel::setAutoCheckOnLaunch,
                onCheckNow = viewModel::checkForUpdatesNow,
                onStartPlayUpdate = viewModel::startPlayInAppUpdate,
                onCompletePlayUpdate = viewModel::completePlayInAppUpdate
            )
        }
    }
}

@Composable
private fun HubToolTile(
    title: String,
    description: String,
    icon: ImageVector,
    badge: String,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    PrecisionCard(
        onClick = onClick,
        accentBorder = true,
        modifier = modifier.testTag(testTag)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = title,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .padding(8.dp)
                            .size(22.dp)
                    )
                }
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = "Open $title",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }

            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface
            )

            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Surface(
                shape = RoundedCornerShape(6.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh
            ) {
                Text(
                    text = badge,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }
    }
}
