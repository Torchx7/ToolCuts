package com.example.ui.screens

import android.content.Intent
import android.graphics.Bitmap
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CastConnected
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.core.CastTargetKind
import com.example.core.DiscoveredCastDevice
import com.example.core.HttpServerStatus
import com.example.core.TvCastPayload
import com.example.ui.components.PrecisionCard
import com.example.ui.components.QrCodePreviewBox
import com.example.ui.components.StatusPill

@Composable
fun UniversalTvReceiverCard(
    serverStatus: HttpServerStatus,
    tvCastPayload: TvCastPayload,
    tvQrBitmap: Bitmap?,
    onStartReceiver: () -> Unit,
    onStopReceiver: () -> Unit
) {
    val context = LocalContext.current
    val modeLabel = when (tvCastPayload) {
        is TvCastPayload.Standby -> "Standby — Ready for Any Content"
        is TvCastPayload.ScreenMirror -> "Live Screen Mirroring Active"
        is TvCastPayload.Media -> "Casting ${tvCastPayload.title}"
        is TvCastPayload.ExternalUrl -> "Casting Web / Stream URL"
        is TvCastPayload.BoardText -> "Displaying Cast Board"
    }

    PrecisionCard(accentBorder = serverStatus.isRunning) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Any TV / Any Browser Receiver",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = "Open this URL on any Smart TV, Fire TV, Apple/PC, tablet, or console browser — zero app needed.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                StatusPill(
                    label = if (serverStatus.isRunning) "LIVE" else "OFF",
                    isActive = serverStatus.isRunning
                )
            }

            if (serverStatus.isRunning) {
                Text(
                    text = modeLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )

                QrCodePreviewBox(
                    bitmap = tvQrBitmap,
                    contentDescription = "Universal TV Cast Receiver QR Code",
                    size = 178.dp
                )

                Text(
                    text = serverStatus.tvReceiverUrl,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { copyToClipboard(context, "TV Receiver URL", serverStatus.tvReceiverUrl) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("cast_copy_tv_url")
                    ) {
                        Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Copy URL")
                    }
                    OutlinedButton(
                        onClick = {
                            val share = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, "Watch on ToolCuts Cast: ${serverStatus.tvReceiverUrl}")
                            }
                            context.startActivity(Intent.createChooser(share, "Send Cast Link"))
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("cast_share_tv_url")
                    ) {
                        Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Share")
                    }
                    OutlinedButton(
                        onClick = onStopReceiver,
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = MaterialTheme.colorScheme.error
                        ),
                        modifier = Modifier.testTag("cast_stop_receiver")
                    ) {
                        Icon(Icons.Filled.PowerSettingsNew, contentDescription = "Stop cast server", modifier = Modifier.size(18.dp))
                    }
                }
            } else {
                FilledTonalButton(
                    onClick = onStartReceiver,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("cast_start_receiver")
                ) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Start Universal TV Receiver")
                }
            }
        }
    }
}

@Composable
fun DiscoveredCastDeviceRow(
    device: DiscoveredCastDevice,
    isBusy: Boolean,
    onActionClick: () -> Unit
) {
    val actionLabel = when (device.kind) {
        CastTargetKind.DLNA_UPNP, CastTargetKind.ROKU_ECP -> "Cast"
        CastTargetKind.MEDIA_ROUTER -> if (device.isSelectedRoute) "Active" else "Route"
        CastTargetKind.GOOGLE_CAST, CastTargetKind.FIRE_TV, CastTargetKind.DIAL_TV -> "Mirror"
        CastTargetKind.AIRPLAY, CastTargetKind.MANUAL_HOST -> "Link"
    }

    PrecisionCard {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    imageVector = if (device.isSelectedRoute) Icons.Filled.CastConnected else Icons.Filled.Tv,
                    contentDescription = device.name,
                    tint = MaterialTheme.colorScheme.primary
                )
                Column {
                    Text(text = device.name, style = MaterialTheme.typography.titleSmall)
                    Text(
                        text = "${device.protocol} • ${device.hostOrDetail}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            FilledTonalButton(
                onClick = onActionClick,
                enabled = !isBusy
            ) {
                Text(actionLabel)
            }
        }
    }
}
