package com.example.ui

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionConfig
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.customcontrols.ControlLayoutManager
import com.example.ui.theme.BgDarkGrey
import com.example.ui.theme.BorderGrey
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.MutedGrey
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SoftWhite
import com.example.ui.theme.SubtleGrey
import com.example.ui.theme.SurfaceElevatedGrey
import com.example.ui.theme.SurfaceGrey
import com.example.vision.AiVisionTerminalBus
import com.example.vision.ScreenAssistService
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

private fun createCaptureIntent(context: Context): Intent {
    val mpm = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
        mpm.createScreenCaptureIntent(MediaProjectionConfig.createConfigForDefaultDisplay())
    } else {
        mpm.createScreenCaptureIntent()
    }
}

@Composable
fun AiAimAssistCard(
    onSyncOverlay: () -> Unit
) {
    val context = LocalContext.current

    var aimEnabled by remember { mutableStateOf(ControlLayoutManager.isAiAimEnabled(context)) }
    var strength by remember { mutableFloatStateOf(ControlLayoutManager.getAiAimStrength(context)) }
    var teamFilterEnabled by remember { mutableStateOf(ControlLayoutManager.isAiTeamFilterEnabled(context)) }
    var fovRadiusPx by remember { mutableFloatStateOf(ControlLayoutManager.getAiFovRadiusPx(context)) }
    var fovCircleVisible by remember { mutableStateOf(ControlLayoutManager.isAiFovCircleVisible(context)) }
    var fovOpacity by remember { mutableFloatStateOf(ControlLayoutManager.getAiFovOpacity(context)) }
    var maxDistanceM by remember { mutableStateOf(ControlLayoutManager.getAiMaxTargetDistance(context)) }
    var smoothingFactor by remember { mutableFloatStateOf(ControlLayoutManager.getAiSmoothingFactor(context)) }
    var isCalibrated by remember { mutableStateOf(ControlLayoutManager.isScreenCalibrated(context)) }

    val isScreenVisionActive by AiVisionTerminalBus.isScreenVisionActive.collectAsStateWithLifecycle()
    val aiStatusText by AiVisionTerminalBus.aiStatusText.collectAsStateWithLifecycle()
    val isTracking by AiVisionTerminalBus.isTracking.collectAsStateWithLifecycle()
    val statusHeadline by AiVisionTerminalBus.statusHeadline.collectAsStateWithLifecycle()
    val activeTarget by AiVisionTerminalBus.activeTarget.collectAsStateWithLifecycle()
    val terminalLogs by AiVisionTerminalBus.terminalLogs.collectAsStateWithLifecycle()

    val projectionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK && result.data != null) {
            val serviceIntent = Intent(context, ScreenAssistService::class.java).apply {
                action = ScreenAssistService.ACTION_START_CAPTURE
                putExtra(ScreenAssistService.EXTRA_RESULT_CODE, result.resultCode)
                putExtra(ScreenAssistService.EXTRA_RESULT_DATA, result.data)
            }
            ContextCompat.startForegroundService(context, serviceIntent)
            onSyncOverlay()
        } else {
            AiVisionTerminalBus.appendLog("SYSTEM: Screen Projection grant declined. AI Status remains OFFLINE.")
            Toast.makeText(
                context,
                "Projection Service grant is required for AI Aim Assist",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {
        projectionLauncher.launch(createCaptureIntent(context))
    }

    fun startOrStopVision() {
        if (isScreenVisionActive) {
            context.startService(
                Intent(context, ScreenAssistService::class.java).apply {
                    action = ScreenAssistService.ACTION_STOP_CAPTURE
                }
            )
            onSyncOverlay()
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                return
            }
        }
        projectionLauncher.launch(createCaptureIntent(context))
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = SurfaceGrey),
        border = BorderStroke(1.dp, BorderGrey),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header + AI STATUS ONLINE/OFFLINE badge
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Filled.CenterFocusStrong,
                        contentDescription = "FOV Circle AI Aim Assist",
                        tint = PureWhite,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "AI FOV Aim Assist",
                        style = MaterialTheme.typography.titleMedium,
                        color = PureWhite,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = if (isScreenVisionActive) Color(0xFF1B3B2B) else SurfaceElevatedGrey,
                        border = BorderStroke(
                            1.dp,
                            if (isScreenVisionActive) Color(0xFF69F0AE) else BorderGrey
                        ),
                        modifier = Modifier.testTag("ai_status_badge")
                    ) {
                        Text(
                            text = "AI: $aiStatusText",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (isScreenVisionActive) Color(0xFF69F0AE) else MutedGrey,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }

                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = when {
                            isScreenVisionActive && aimEnabled && isTracking -> PureWhite
                            isScreenVisionActive && aimEnabled -> SurfaceElevatedGrey
                            else -> BgDarkGrey
                        },
                        border = BorderStroke(1.dp, if (isTracking) PureWhite else BorderGrey)
                    ) {
                        Text(
                            text = when {
                                !isScreenVisionActive -> "LOCKED"
                                !aimEnabled -> "OFF"
                                isTracking -> "TRACKING"
                                else -> "SCANNING"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (isScreenVisionActive && aimEnabled && isTracking) BgDarkGrey else SoftWhite,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            Text(
                text = "Real-time AI person detection locked strictly inside your FOV circle. When a player enters the circle, the crosshair assists toward them.",
                style = MaterialTheme.typography.bodyMedium,
                color = MutedGrey
            )

            // Projection Service Grant Button
            Button(
                onClick = { startOrStopVision() },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("ai_projection_grant_button"),
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isScreenVisionActive) SurfaceElevatedGrey else PureWhite,
                    contentColor = if (isScreenVisionActive) PureWhite else BgDarkGrey
                ),
                border = if (isScreenVisionActive) BorderStroke(1.dp, Color(0xFF69F0AE)) else null
            ) {
                Icon(
                    imageVector = if (isScreenVisionActive) Icons.Filled.Stop else Icons.Filled.PlayArrow,
                    contentDescription = if (isScreenVisionActive) "Stop Projection Service" else "Grant Projection Service"
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (isScreenVisionActive) "Stop Screen Projection Service" else "Grant & Start Screen Projection",
                    fontWeight = FontWeight.Bold
                )
            }

            // Projection Gate Warning Banner when OFFLINE
            if (!isScreenVisionActive) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = Color(0xFF231F16),
                    border = BorderStroke(1.dp, Color(0x66FFD180))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.WarningAmber,
                            contentDescription = "Projection grant required",
                            tint = Color(0xFFFFD180),
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Projection Service grant is required for Aim Assist, Strength Levels, and Ignore Teammates to work.",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color(0xFFFFE0A3)
                        )
                    }
                }
            }

            // GATED SECTION: Aim Assist ON/OFF + Levels + Ignore Teammates
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .alpha(if (isScreenVisionActive) 1f else 0.45f),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Aim Assist ON/OFF Button Toggle
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize(),
                    shape = RoundedCornerShape(10.dp),
                    color = SurfaceElevatedGrey,
                    border = BorderStroke(1.dp, if (isScreenVisionActive && aimEnabled) PureWhite else BorderGrey)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Aim Assist",
                                style = MaterialTheme.typography.titleMedium,
                                color = PureWhite
                            )
                            Text(
                                text = if (!isScreenVisionActive) {
                                    "Blocked until Screen Projection is granted"
                                } else if (aimEnabled) {
                                    "ON — Tracking persons inside FOV circle"
                                } else {
                                    "OFF — Standing by"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = MutedGrey
                            )
                        }
                        Switch(
                            checked = aimEnabled,
                            enabled = isScreenVisionActive,
                            onCheckedChange = { checked ->
                                aimEnabled = checked
                                ControlLayoutManager.setAiAimEnabled(context, checked)
                                onSyncOverlay()
                                AiVisionTerminalBus.appendLog(
                                    "AIM ASSIST: ${if (checked) "ENABLED" else "DISABLED"} (Strength=${String.format(Locale.US, "%.1f", strength)})"
                                )
                            },
                            modifier = Modifier.testTag("ai_aim_enabled_switch"),
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = BgDarkGrey,
                                checkedTrackColor = PureWhite,
                                uncheckedThumbColor = MutedGrey,
                                uncheckedTrackColor = BgDarkGrey
                            )
                        )
                    }
                }

                // Strength Levels: Low (0.5), Med (1.0), High (5.0)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Assist Strength Level",
                        style = MaterialTheme.typography.titleMedium,
                        color = PureWhite
                    )
                    Text(
                        text = String.format(Locale.US, "%.1f / 5.0", strength),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = PureWhite
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val levels = listOf(
                        "Low (0.5)" to 0.5f,
                        "Med (1.0)" to 1.0f,
                        "High (5.0)" to 5.0f
                    )
                    levels.forEach { (label, valFloat) ->
                        val selected = abs(strength - valFloat) < 0.08f
                        Button(
                            onClick = {
                                strength = valFloat
                                ControlLayoutManager.setAiAimStrength(context, valFloat)
                                onSyncOverlay()
                                AiVisionTerminalBus.appendLog(
                                    "LEVEL: Aim Assist strength set to $label"
                                )
                            },
                            enabled = isScreenVisionActive,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("ai_level_${label.lowercase(Locale.US).substringBefore(" ")}"),
                            shape = RoundedCornerShape(8.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (selected) PureWhite else SurfaceElevatedGrey,
                                contentColor = if (selected) BgDarkGrey else PureWhite,
                                disabledContainerColor = SurfaceElevatedGrey,
                                disabledContentColor = MutedGrey
                            ),
                            border = BorderStroke(1.dp, if (selected) PureWhite else BorderGrey)
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center,
                                maxLines = 1
                            )
                        }
                    }
                }

                // Fine Strength Slider (0.5 to 5.0 Max)
                Slider(
                    value = strength.coerceIn(0.5f, 5.0f),
                    enabled = isScreenVisionActive,
                    onValueChange = { next ->
                        val rounded = (next * 10f).roundToInt() / 10f
                        strength = rounded.coerceIn(0.5f, 5.0f)
                        ControlLayoutManager.setAiAimStrength(context, strength)
                        onSyncOverlay()
                    },
                    valueRange = 0.5f..5.0f,
                    steps = 44,
                    modifier = Modifier.testTag("ai_strength_slider"),
                    colors = SliderDefaults.colors(
                        thumbColor = PureWhite,
                        activeTrackColor = PureWhite,
                        inactiveTrackColor = BorderGrey
                    )
                )

                // Ignore Teammates ON/OFF
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Ignore Teammates",
                            style = MaterialTheme.typography.titleMedium,
                            color = PureWhite
                        )
                        Text(
                            text = "Skips allied squad markers (blue/cyan/green/purple/yellow) inside FOV",
                            style = MaterialTheme.typography.labelMedium,
                            color = MutedGrey
                        )
                    }
                    Switch(
                        checked = teamFilterEnabled,
                        enabled = isScreenVisionActive,
                        onCheckedChange = { checked ->
                            teamFilterEnabled = checked
                            ControlLayoutManager.setAiTeamFilterEnabled(context, checked)
                            AiVisionTerminalBus.appendLog(
                                "FILTER: Ignore Teammates ${if (checked) "ON" else "OFF"}"
                            )
                        },
                        modifier = Modifier.testTag("ai_team_filter_switch"),
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = BgDarkGrey,
                            checkedTrackColor = PureWhite,
                            uncheckedThumbColor = MutedGrey,
                            uncheckedTrackColor = BgDarkGrey
                        )
                    )
                }

                // Maximum Target Distance Slider (10m–150m)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Max Target Distance",
                        style = MaterialTheme.typography.titleMedium,
                        color = PureWhite
                    )
                    Text(
                        text = "$maxDistanceM m (10–150m)",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = PureWhite
                    )
                }
                Slider(
                    value = maxDistanceM.toFloat(),
                    enabled = isScreenVisionActive,
                    onValueChange = { next ->
                        val rounded = (next / 5f).roundToInt() * 5
                        maxDistanceM = rounded.coerceIn(10, 150)
                        ControlLayoutManager.setAiMaxTargetDistance(context, maxDistanceM)
                        onSyncOverlay()
                    },
                    valueRange = 10f..150f,
                    steps = 27,
                    modifier = Modifier.testTag("ai_max_distance_slider"),
                    colors = SliderDefaults.colors(
                        thumbColor = PureWhite,
                        activeTrackColor = PureWhite,
                        inactiveTrackColor = BorderGrey
                    )
                )
                Text(
                    text = "Prevents snapping to distant enemies or objects occluded behind cover based on ML Kit depth metrics",
                    style = MaterialTheme.typography.labelMedium,
                    color = MutedGrey
                )

                // Aim Smoothing Factor (Interpolation Speed: 1.0 Snap .. 10.0 Anti-Jitter)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Aim Smoothing Factor",
                        style = MaterialTheme.typography.titleMedium,
                        color = PureWhite
                    )
                    val smoothLabel = when {
                        smoothingFactor <= 1.5f -> String.format(Locale.US, "%.1f (Instant Snap)", smoothingFactor)
                        smoothingFactor >= 8.5f -> String.format(Locale.US, "%.1f (Anti-Jitter)", smoothingFactor)
                        else -> String.format(Locale.US, "%.1f (Balanced)", smoothingFactor)
                    }
                    Text(
                        text = smoothLabel,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = PureWhite
                    )
                }
                Slider(
                    value = smoothingFactor,
                    enabled = isScreenVisionActive,
                    onValueChange = { next ->
                        val rounded = ((next * 2f).roundToInt() / 2f).coerceIn(1.0f, 10.0f)
                        smoothingFactor = rounded
                        ControlLayoutManager.setAiSmoothingFactor(context, rounded)
                        com.example.input.InputBridge.setSmoothingFactor(rounded)
                        onSyncOverlay()
                    },
                    valueRange = 1.0f..10.0f,
                    steps = 17,
                    modifier = Modifier.testTag("ai_smoothing_slider"),
                    colors = SliderDefaults.colors(
                        thumbColor = PureWhite,
                        activeTrackColor = PureWhite,
                        inactiveTrackColor = BorderGrey
                    )
                )
                Text(
                    text = "Configures interpolation speed in Shizuku & Vision logic (1.0 = instant snap, 10.0 = high jitter reduction)",
                    style = MaterialTheme.typography.labelMedium,
                    color = MutedGrey
                )
            }

            HorizontalDivider(color = BorderGrey)

            // PERSONALIZATION SECTION (FOV Circle + Opacity)
            Text(
                text = "PERSONALIZATION",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = SoftWhite,
                letterSpacing = 0.8.sp
            )

            // Show / Hide FOV Circle Switch
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = if (fovCircleVisible) Icons.Filled.Visibility else Icons.Filled.VisibilityOff,
                        contentDescription = "FOV Circle Visibility",
                        tint = PureWhite,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = "Show FOV Circle",
                            style = MaterialTheme.typography.titleMedium,
                            color = PureWhite
                        )
                        Text(
                            text = "Toggle the 1–250px detection circle on screen",
                            style = MaterialTheme.typography.labelMedium,
                            color = MutedGrey
                        )
                    }
                }
                Switch(
                    checked = fovCircleVisible,
                    onCheckedChange = { checked ->
                        fovCircleVisible = checked
                        ControlLayoutManager.setAiFovCircleVisible(context, checked)
                        onSyncOverlay()
                    },
                    modifier = Modifier.testTag("ai_fov_visible_switch"),
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = BgDarkGrey,
                        checkedTrackColor = PureWhite,
                        uncheckedThumbColor = MutedGrey,
                        uncheckedTrackColor = BgDarkGrey
                    )
                )
            }

            // FOV Circle Radius Slider (1 to 250 px)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "FOV Circle Radius",
                    style = MaterialTheme.typography.titleMedium,
                    color = PureWhite
                )
                Text(
                    text = "${fovRadiusPx.roundToInt()} px (1–250)",
                    style = MaterialTheme.typography.labelMedium,
                    color = PureWhite
                )
            }
            Slider(
                value = fovRadiusPx,
                onValueChange = { next ->
                    fovRadiusPx = next.roundToInt().toFloat().coerceIn(1f, 250f)
                    ControlLayoutManager.setAiFovRadiusPx(context, fovRadiusPx)
                    onSyncOverlay()
                },
                valueRange = 1f..250f,
                steps = 248,
                modifier = Modifier.testTag("ai_fov_slider"),
                colors = SliderDefaults.colors(
                    thumbColor = PureWhite,
                    activeTrackColor = PureWhite,
                    inactiveTrackColor = BorderGrey
                )
            )

            // FOV Opacity Slider (0 = No Opacity / Visible, 1 = Invisible)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "FOV Opacity",
                    style = MaterialTheme.typography.titleMedium,
                    color = PureWhite
                )
                val opacityLabel = when {
                    fovOpacity <= 0.02f -> "0.00 (Visible)"
                    fovOpacity >= 0.98f -> "1.00 (Invisible)"
                    else -> String.format(Locale.US, "%.2f", fovOpacity)
                }
                Text(
                    text = opacityLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = PureWhite
                )
            }
            Slider(
                value = fovOpacity,
                onValueChange = { next ->
                    val quantized = ((next * 20f).roundToInt() / 20f).coerceIn(0f, 1f)
                    fovOpacity = quantized
                    ControlLayoutManager.setAiFovOpacity(context, quantized)
                    onSyncOverlay()
                },
                valueRange = 0f..1f,
                steps = 19,
                modifier = Modifier.testTag("ai_fov_opacity_slider"),
                colors = SliderDefaults.colors(
                    thumbColor = PureWhite,
                    activeTrackColor = PureWhite,
                    inactiveTrackColor = BorderGrey
                )
            )
            Text(
                text = "0 = full visible circle (no opacity reduction) • 1 = invisible FOV circle",
                style = MaterialTheme.typography.labelMedium,
                color = MutedGrey
            )

            // Screen Calibration Wizard Button
            Button(
                onClick = {
                    if (!android.provider.Settings.canDrawOverlays(context)) {
                        Toast.makeText(
                            context,
                            "Please grant Display over other apps permission first",
                            Toast.LENGTH_SHORT
                        ).show()
                        val intent = Intent(
                            android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                            android.net.Uri.parse("package:${context.packageName}")
                        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        context.startActivity(intent)
                        return@Button
                    }
                    val wm = context.getSystemService(Context.WINDOW_SERVICE) as android.view.WindowManager
                    val wizard = com.example.overlay.ScreenCalibrationWizardView(context, wm) { saved ->
                        if (saved) {
                            isCalibrated = ControlLayoutManager.isScreenCalibrated(context)
                            onSyncOverlay()
                        }
                    }
                    wizard.show()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("ai_screen_calibration_button"),
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isCalibrated) Color(0xFF1B3B2B) else SurfaceElevatedGrey,
                    contentColor = if (isCalibrated) Color(0xFF69F0AE) else PureWhite
                ),
                border = BorderStroke(1.dp, if (isCalibrated) Color(0xFF69F0AE) else BorderGrey)
            ) {
                Icon(
                    imageVector = Icons.Filled.CenterFocusStrong,
                    contentDescription = "Screen Calibration Wizard",
                    tint = if (isCalibrated) Color(0xFF69F0AE) else PureWhite,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (isCalibrated) {
                        "Screen Calibrated (${String.format(Locale.US, "%.2fx, %.2fx", ControlLayoutManager.getCalibrationScaleX(context), ControlLayoutManager.getCalibrationScaleY(context))}) • Recalibrate"
                    } else {
                        "3-Step Screen Calibration Wizard"
                    },
                    fontWeight = FontWeight.Bold
                )
            }

            // LIVE AI TRACKING TERMINAL
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("ai_vision_terminal"),
                color = Color(0xFF121212),
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, BorderGrey)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(
                                        when {
                                            isTracking -> Color(0xFF69F0AE)
                                            isScreenVisionActive -> Color(0xFFFFD180)
                                            else -> SubtleGrey
                                        }
                                    )
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Icon(
                                imageVector = Icons.Filled.Terminal,
                                contentDescription = "AI Tracking Terminal",
                                tint = SoftWhite,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "AI TRACKING TERMINAL • $aiStatusText",
                                fontFamily = JetBrainsMonoFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp,
                                color = PureWhite,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(
                            onClick = { AiVisionTerminalBus.clearLogs() },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("ai_terminal_clear_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.DeleteSweep,
                                contentDescription = "Clear AI Terminal Logs",
                                tint = MutedGrey,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    // Live Tracking Status Line
                    Text(
                        text = statusHeadline,
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = when {
                            isTracking -> Color(0xFF69F0AE)
                            isScreenVisionActive -> PureWhite
                            else -> MutedGrey
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    val tgt = activeTarget
                    Text(
                        text = if (tgt != null) {
                            val distTag = if (tgt.estimatedDistanceM > 0) " | DIST: ~${tgt.estimatedDistanceM}m" else ""
                            "STATE: ${if (tgt.isTracking) "TRACKING" else "NOT TRACKING"} | METHOD: ${tgt.detectionMethod}$distTag | OFF: (${tgt.dxPx}, ${tgt.dyPx})px | TEAM SKIPPED: ${tgt.teammatesSkipped}"
                        } else {
                            "STATE: NOT TRACKING | METHOD: NONE | OFF: (0, 0)px | TEAM SKIPPED: 0"
                        },
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 10.sp,
                        color = MutedGrey,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )

                    HorizontalDivider(color = BorderGrey.copy(alpha = 0.6f))

                    val logScrollState = rememberScrollState()
                    LaunchedEffect(terminalLogs.size) {
                        logScrollState.animateScrollTo(logScrollState.maxValue)
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 90.dp, max = 160.dp)
                            .verticalScroll(logScrollState),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        terminalLogs.forEach { entry ->
                            Text(
                                text = entry,
                                fontFamily = JetBrainsMonoFamily,
                                fontSize = 10.sp,
                                lineHeight = 14.sp,
                                color = when {
                                    entry.contains("TRACKING [") -> Color(0xFF69F0AE)
                                    entry.contains("IGNORE TEAMMATE:") -> Color(0xFF80D8FF)
                                    entry.contains("ERROR:") -> Color(0xFFFF8A80)
                                    else -> SoftWhite
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}
