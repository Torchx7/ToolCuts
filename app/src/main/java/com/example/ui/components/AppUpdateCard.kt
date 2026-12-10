package com.example.ui.components

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.NewReleases
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Shop
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.AppUpdateManager
import com.example.core.UpdateCheckState
import com.example.core.UpdateSourceType
import com.example.core.formatBytes
import com.example.ui.theme.EmberOrange
import com.example.ui.theme.SignalGreen
import com.example.ui.viewmodel.AppUpdateUiState
import java.util.Locale

@Composable
fun UpdateAvailableBanner(
    checkState: UpdateCheckState,
    onTriggerPlayUpdate: () -> Unit,
    onCompletePlayUpdate: () -> Unit
) {
    val context = LocalContext.current

    val title: String
    val subtitle: String
    val ctaLabel: String
    val onAction: () -> Unit

    when (checkState) {
        is UpdateCheckState.PlayUpdateAvailable -> {
            title = "App Update Available (Build ${checkState.availableVersionCode})"
            subtitle = "Ready to download & install directly inside ToolCuts Raft"
            ctaLabel = "Update Now"
            onAction = onTriggerPlayUpdate
        }
        UpdateCheckState.PlayDownloadedReadyToInstall -> {
            title = "Update Downloaded"
            subtitle = "Restart ToolCuts Raft to finish installing the new version"
            ctaLabel = "Restart"
            onAction = onCompletePlayUpdate
        }
        is UpdateCheckState.UpdateAvailable -> {
            val info = checkState.info
            title = "Update v${info.latestVersionName} Available"
            subtitle = "Installed: v${info.currentVersionName} • Tap to get latest APK"
            ctaLabel = "Update"
            onAction = { openExternalUrl(context, info.apkDownloadUrl ?: info.releasePageUrl) }
        }
        else -> return
    }

    Surface(
        shape = MaterialTheme.shapes.medium,
        color = SignalGreen.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, SignalGreen.copy(alpha = 0.55f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("hub_update_banner")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = Icons.Filled.NewReleases,
                    contentDescription = "Update available",
                    tint = SignalGreen
                )
                Column {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = SignalGreen
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
            Button(
                onClick = onAction,
                modifier = Modifier.testTag("hub_banner_download_apk")
            ) {
                Icon(
                    imageVector = if (checkState is UpdateCheckState.PlayDownloadedReadyToInstall) {
                        Icons.Filled.RestartAlt
                    } else {
                        Icons.Filled.Download
                    },
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(ctaLabel)
            }
        }
    }
}

@Composable
fun AppUpdateCenterCard(
    updateState: AppUpdateUiState,
    onSelectSourceType: (UpdateSourceType) -> Unit,
    onSourceInputChange: (String) -> Unit,
    onAutoCheckToggle: (Boolean) -> Unit,
    onCheckNow: () -> Unit,
    onStartPlayUpdate: (androidx.activity.result.ActivityResultLauncher<androidx.activity.result.IntentSenderRequest>) -> Unit,
    onCompletePlayUpdate: () -> Unit
) {
    val context = LocalContext.current
    val checkState = updateState.checkState
    val isChecking = checkState is UpdateCheckState.Checking

    val updateFlowLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (result.resultCode != Activity.RESULT_OK) {
            Toast.makeText(context, "In-app update dismissed", Toast.LENGTH_SHORT).show()
        }
    }

    PrecisionCard(
        accentBorder = checkState is UpdateCheckState.UpdateAvailable ||
            checkState is UpdateCheckState.PlayUpdateAvailable ||
            checkState is UpdateCheckState.PlayDownloadedReadyToInstall
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Filled.SystemUpdate,
                        contentDescription = "In-App Updater",
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Column {
                        Text(text = "In-App Update Center", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = "Installed: v${updateState.currentVersionName} (Build ${updateState.currentVersionCode})",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                StatusPill(
                    label = when (checkState) {
                        UpdateCheckState.Checking -> "Checking"
                        is UpdateCheckState.PlayUpdateAvailable -> "Build ${checkState.availableVersionCode}"
                        is UpdateCheckState.PlayDownloading -> "Downloading"
                        UpdateCheckState.PlayDownloadedReadyToInstall -> "Restart Ready"
                        is UpdateCheckState.UpdateAvailable -> "v${checkState.info.latestVersionName} Ready"
                        is UpdateCheckState.UpToDate -> "Up to Date"
                        is UpdateCheckState.LocalSideloadedBuild -> "Local APK"
                        is UpdateCheckState.Error -> "Check Info"
                        UpdateCheckState.Idle -> "Ready"
                    },
                    isActive = checkState is UpdateCheckState.UpdateAvailable ||
                        checkState is UpdateCheckState.PlayUpdateAvailable ||
                        checkState is UpdateCheckState.PlayDownloadedReadyToInstall ||
                        checkState is UpdateCheckState.UpToDate
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                UpdateSourceType.entries.forEach { src ->
                    FilterChip(
                        selected = updateState.sourceType == src,
                        onClick = { onSelectSourceType(src) },
                        label = { Text(src.label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                        ),
                        modifier = Modifier.testTag("update_source_${src.name.lowercase()}")
                    )
                }
            }

            if (updateState.sourceType != UpdateSourceType.GOOGLE_PLAY) {
                OutlinedTextField(
                    value = updateState.sourceInput,
                    onValueChange = onSourceInputChange,
                    label = {
                        Text(
                            if (updateState.sourceType == UpdateSourceType.GITHUB_REPO) {
                                "Optional GitHub Repo (owner/repo or URL)"
                            } else {
                                "Release JSON Feed URL"
                            }
                        )
                    },
                    placeholder = {
                        Text(
                            if (updateState.sourceType == UpdateSourceType.GITHUB_REPO) {
                                "e.g. yourname/ToolCuts-Raft"
                            } else {
                                "https://example.com/toolcuts-release.json"
                            }
                        )
                    },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("update_source_input")
                )
            } else {
                Text(
                    text = "No setup or repository needed — checks automatically for newer builds.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Auto-check on launch",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        text = "Automatically checks for updates when opening ToolCuts Raft",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = updateState.autoCheckOnLaunch,
                    onCheckedChange = onAutoCheckToggle,
                    modifier = Modifier.testTag("update_auto_check_switch")
                )
            }

            Button(
                onClick = onCheckNow,
                enabled = !isChecking,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("hub_check_updates")
            ) {
                if (isChecking) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Checking for Updates...")
                } else {
                    Icon(Icons.Filled.SystemUpdate, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Check for App Updates")
                }
            }

            when (checkState) {
                is UpdateCheckState.PlayUpdateAvailable -> {
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = SignalGreen.copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, SignalGreen.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "New In-App Update Ready (Build ${checkState.availableVersionCode})",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = SignalGreen
                            )
                            Text(
                                text = "Download and apply the update without leaving ToolCuts Raft.",
                                style = MaterialTheme.typography.bodySmall
                            )
                            Button(
                                onClick = { onStartPlayUpdate(updateFlowLauncher) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("update_play_start_btn")
                            ) {
                                Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Install Update In-App")
                            }
                        }
                    }
                }

                is UpdateCheckState.PlayDownloading -> {
                    val progress = if (checkState.totalBytes > 0L) {
                        (checkState.bytesDownloaded.toFloat() / checkState.totalBytes.toFloat()).coerceIn(0f, 1f)
                    } else 0f
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                        Text(
                            text = "Downloading update: ${formatBytes(checkState.bytesDownloaded)} / ${formatBytes(checkState.totalBytes)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                UpdateCheckState.PlayDownloadedReadyToInstall -> {
                    Button(
                        onClick = onCompletePlayUpdate,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("update_play_restart_btn")
                    ) {
                        Icon(Icons.Filled.RestartAlt, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Restart to Finish Installing Update")
                    }
                }

                is UpdateCheckState.LocalSideloadedBuild -> {
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = SignalGreen)
                                Text(
                                    text = "Local APK v${checkState.versionName} (${checkState.installerLabel})",
                                    style = MaterialTheme.typography.titleSmall
                                )
                            }
                            Text(
                                text = checkState.detail,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            OutlinedButton(
                                onClick = { openStoreListing(context) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("update_open_store_btn")
                            ) {
                                Icon(Icons.Filled.Shop, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Open Google Play Store Page")
                            }
                        }
                    }
                }

                is UpdateCheckState.UpdateAvailable -> {
                    val info = checkState.info
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = SignalGreen.copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, SignalGreen.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "${info.releaseTitle} (v${info.latestVersionName})",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = SignalGreen
                            )
                            val metaParts = buildList {
                                info.publishedAt?.let { add("Published $it") }
                                info.apkFileName?.let { add(it) }
                                info.apkSizeBytes?.let { bytes ->
                                    add(String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0)))
                                }
                            }
                            if (metaParts.isNotEmpty()) {
                                Text(
                                    text = metaParts.joinToString(" • "),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = info.releaseNotes.take(360),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            info.sha256Hint?.let { sha ->
                                Text(
                                    text = "SHA-256: $sha",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = { openExternalUrl(context, info.apkDownloadUrl ?: info.releasePageUrl) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("update_download_apk_btn")
                                ) {
                                    Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(if (info.apkDownloadUrl != null) "Download APK" else "Open Release")
                                }
                                if (info.apkDownloadUrl != null) {
                                    OutlinedButton(
                                        onClick = { openExternalUrl(context, info.releasePageUrl) },
                                        modifier = Modifier.testTag("update_release_page_btn")
                                    ) {
                                        Icon(Icons.Filled.OpenInBrowser, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Notes")
                                    }
                                }
                            }
                        }
                    }
                }

                is UpdateCheckState.UpToDate -> {
                    val info = checkState.info
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = SignalGreen)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "You're on the latest version (v${info.currentVersionName})",
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium)
                                )
                                Text(
                                    text = info.releaseNotes,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                is UpdateCheckState.Error -> {
                    Text(
                        text = checkState.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = EmberOrange
                    )
                }

                else -> Unit
            }
        }
    }
}

private fun openStoreListing(context: Context) {
    val marketIntent = Intent(Intent.ACTION_VIEW, Uri.parse(AppUpdateManager.getPlayStoreMarketUrl())).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching {
        context.startActivity(marketIntent)
    }.onFailure {
        openExternalUrl(context, AppUpdateManager.getPlayStoreWebUrl())
    }
}

private fun openExternalUrl(context: Context, url: String) {
    runCatching {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }.onFailure {
        Toast.makeText(context, "No browser available to open $url", Toast.LENGTH_SHORT).show()
    }
}
