package com.example.ui.components

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.overlay.OverlayPermissionStatus
import com.example.overlay.OverlayPermissions
import com.example.overlay.OverlayState

@Composable
fun rememberOverlayPermissionStatus(): Pair<OverlayPermissionStatus, () -> Unit> {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var status by remember { mutableStateOf(OverlayPermissions.getStatus(context)) }
    val refresh = { status = OverlayPermissions.getStatus(context) }

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                status = OverlayPermissions.getStatus(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    return status to refresh
}

@Composable
fun FloatingBubbleCard(
    onBeforeStart: () -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false
) {
    val context = LocalContext.current
    val isRunning by OverlayState.isBubbleRunning.collectAsStateWithLifecycle()
    val (status, refreshStatus) = rememberOverlayPermissionStatus()
    var showSetupSheet by remember { mutableStateOf(false) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { refreshStatus() }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        refreshStatus()
        if (granted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !status.hasNotifications) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    val toggleBubble: (Boolean) -> Unit = { enable ->
        refreshStatus()
        if (!enable) {
            OverlayPermissions.stopFloatingService(context)
        } else {
            val latest = OverlayPermissions.getStatus(context)
            if (latest.canStartBubble) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !latest.hasNotifications) {
                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
                onBeforeStart()
                OverlayPermissions.startFloatingService(context)
                if (!latest.hasAutoPaste) {
                    showSetupSheet = true
                }
            } else {
                showSetupSheet = true
            }
        }
    }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = if (isRunning) {
            MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f)
        } else {
            MaterialTheme.colorScheme.surfaceContainer
        },
        border = BorderStroke(
            width = 1.dp,
            color = if (isRunning) {
                MaterialTheme.colorScheme.secondary.copy(alpha = 0.55f)
            } else {
                MaterialTheme.colorScheme.outlineVariant
            }
        ),
        modifier = modifier
            .fillMaxWidth()
            .clickable { showSetupSheet = true }
            .testTag("floating_bubble_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (isRunning) {
                            MaterialTheme.colorScheme.secondaryContainer
                        } else {
                            MaterialTheme.colorScheme.primaryContainer
                        },
                        modifier = Modifier.size(40.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.PictureInPictureAlt,
                                contentDescription = null,
                                tint = if (isRunning) {
                                    MaterialTheme.colorScheme.secondary
                                } else {
                                    MaterialTheme.colorScheme.primary
                                },
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(
                            text = stringResource(R.string.floater_title),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (isRunning) {
                                if (status.hasAutoPaste) {
                                    "Bubble active · Auto-paste ready"
                                } else {
                                    "Bubble active · Tap to enable auto-paste"
                                }
                            } else {
                                stringResource(R.string.floater_subtitle)
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (isRunning) {
                                MaterialTheme.colorScheme.secondary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                }
                Spacer(Modifier.width(8.dp))
                Switch(
                    checked = isRunning,
                    onCheckedChange = toggleBubble,
                    modifier = Modifier.testTag("floating_bubble_switch")
                )
            }

            if (!compact) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StatusChip(label = "Mic", ready = status.hasMicrophone)
                    StatusChip(label = "Overlay", ready = status.hasOverlay)
                    StatusChip(label = "Auto-Paste", ready = status.hasAutoPaste)
                }
            }
        }
    }

    if (showSetupSheet) {
        FloatingBubbleSetupSheet(
            status = status,
            isRunning = isRunning,
            onDismiss = { showSetupSheet = false },
            onRequestMic = { micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO) },
            onOpenOverlay = { OverlayPermissions.openOverlaySettings(context) },
            onOpenAccessibility = { OverlayPermissions.openAccessibilitySettings(context) },
            onToggleService = { enable ->
                if (enable) {
                    onBeforeStart()
                    OverlayPermissions.startFloatingService(context)
                } else {
                    OverlayPermissions.stopFloatingService(context)
                }
                showSetupSheet = false
            }
        )
    }
}

@Composable
private fun StatusChip(label: String, ready: Boolean) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (ready) {
            MaterialTheme.colorScheme.secondaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (ready) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(13.dp)
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                color = if (ready) {
                    MaterialTheme.colorScheme.onSecondaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FloatingBubbleSetupSheet(
    status: OverlayPermissionStatus,
    isRunning: Boolean,
    onDismiss: () -> Unit,
    onRequestMic: () -> Unit,
    onOpenOverlay: () -> Unit,
    onOpenAccessibility: () -> Unit,
    onToggleService: (Boolean) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = stringResource(R.string.floater_setup_title),
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = stringResource(R.string.floater_setup_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            PermissionStepRow(
                icon = Icons.Rounded.Mic,
                title = "Microphone access",
                subtitle = "Lets the floating bubble record your voice in any app.",
                granted = status.hasMicrophone,
                badge = "Required",
                onClick = onRequestMic,
                testTag = "setup_mic_permission"
            )

            PermissionStepRow(
                icon = Icons.Rounded.Layers,
                title = "Display over other apps",
                subtitle = "Keeps the draggable Divulge mic bubble floating on screen.",
                granted = status.hasOverlay,
                badge = "Required",
                onClick = onOpenOverlay,
                testTag = "setup_overlay_permission"
            )

            PermissionStepRow(
                icon = Icons.Rounded.AccessibilityNew,
                title = "Auto-paste into textboxes",
                subtitle = "Pastes formatted text right into the focused field in WhatsApp, Gmail, Slack, or Notes. Falls back to clipboard if off.",
                granted = status.hasAutoPaste,
                badge = stringResource(R.string.optional_badge),
                onClick = onOpenAccessibility,
                testTag = "setup_accessibility_permission"
            )

            Spacer(Modifier.height(4.dp))

            if (isRunning) {
                OutlinedButton(
                    onClick = { onToggleService(false) },
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("sheet_stop_bubble_button")
                ) {
                    Text(stringResource(R.string.stop_bubble_cta))
                }
            } else {
                Button(
                    onClick = { onToggleService(true) },
                    enabled = status.canStartBubble,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("sheet_start_bubble_button")
                ) {
                    Text(stringResource(R.string.start_bubble_cta))
                }
            }

            if (!status.canStartBubble) {
                Text(
                    text = "Grant Microphone and Display over other apps above to activate the bubble.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun PermissionStepRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    granted: Boolean,
    badge: String,
    onClick: () -> Unit,
    testTag: String
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(
            width = 1.dp,
            color = if (granted) {
                MaterialTheme.colorScheme.secondary.copy(alpha = 0.45f)
            } else {
                MaterialTheme.colorScheme.outlineVariant
            }
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (granted) {
                    MaterialTheme.colorScheme.secondaryContainer
                } else {
                    MaterialTheme.colorScheme.primaryContainer
                },
                modifier = Modifier.size(40.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (granted) Icons.Rounded.CheckCircle else icon,
                        contentDescription = null,
                        tint = if (granted) {
                            MaterialTheme.colorScheme.secondary
                        } else {
                            MaterialTheme.colorScheme.primary
                        },
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.width(8.dp))
            if (granted) {
                Text(
                    text = stringResource(R.string.ready_badge),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.secondary
                )
            } else {
                TextButton(
                    onClick = onClick,
                    modifier = Modifier.testTag(testTag)
                ) {
                    Text(stringResource(R.string.open_settings_cta))
                    Spacer(Modifier.width(2.dp))
                    Icon(
                        imageVector = Icons.Rounded.OpenInNew,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }
    }
}
