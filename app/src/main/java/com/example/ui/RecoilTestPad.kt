package com.example.ui

import android.os.SystemClock
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.example.customcontrols.ControlLayoutManager
import com.example.ui.theme.BgDarkGrey
import com.example.ui.theme.BorderGrey
import com.example.ui.theme.MutedGrey
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SoftWhite
import kotlinx.coroutines.delay
import java.util.Locale

/**
 * Interactive Hold-to-Test Anti-Recoil canvas for MainActivity supporting BOTH
 * Mouse (REL_X/REL_Y) and Controller (Right Stick ABS_RX/ABS_RY) simulation.
 */
@Composable
fun RecoilTestPad(
    slot: Int,
    controllerMode: Boolean,
    recoilMasterEnabled: Boolean,
    modeRecoilEnabled: Boolean,
    earlyY: Float,
    midY: Float,
    lateY: Float,
    driftX: Float,
    kickBoost: Float,
    gpRecoilMult: Float,
    modifier: Modifier = Modifier
) {
    var boxSize by remember { mutableStateOf(IntSize.Zero) }
    var isFiring by remember { mutableStateOf(false) }
    var startTimeMs by remember { mutableLongStateOf(0L) }
    var elapsedMs by remember { mutableLongStateOf(0L) }
    var dotX by remember { mutableFloatStateOf(0f) }
    var dotY by remember { mutableFloatStateOf(0f) }
    var simStickRx by remember { mutableIntStateOf(0) }
    var simStickRy by remember { mutableIntStateOf(0) }
    val trailPoints = remember { mutableStateListOf<Offset>() }

    LaunchedEffect(
        isFiring,
        slot,
        controllerMode,
        recoilMasterEnabled,
        modeRecoilEnabled,
        earlyY,
        midY,
        lateY,
        driftX,
        kickBoost,
        gpRecoilMult
    ) {
        if (!isFiring) {
            simStickRx = 0
            simStickRy = 0
            return@LaunchedEffect
        }
        val activeComp = recoilMasterEnabled && modeRecoilEnabled
        while (isFiring) {
            val w = boxSize.width.toFloat().coerceAtLeast(100f)
            val h = boxSize.height.toFloat().coerceAtLeast(80f)
            val now = SystemClock.uptimeMillis()
            elapsedMs = now - startTimeMs

            val stageBaseY = when {
                elapsedMs <= 350L -> earlyY * (1f + kickBoost)
                elapsedMs <= 1200L -> midY
                else -> lateY
            }

            if (controllerMode) {
                if (activeComp) {
                    val (rx, ry) = ControlLayoutManager.computeGamepadRecoilStick(stageBaseY, driftX, gpRecoilMult)
                    simStickRx = rx
                    simStickRy = ry
                    // Effective pull proportional to controller output vs simulated kick
                    val effY = (ry / 14000f).coerceAtLeast(0f)
                    val effX = rx / 12000f
                    val netClimb = 0.45f - effY
                    dotY = (dotY - netClimb * 2.2f).coerceIn(14f, h - 14f)
                    dotX = (dotX + effX * 1.8f).coerceIn(14f, w - 14f)
                } else {
                    simStickRx = 0
                    simStickRy = 0
                    dotY = (dotY - 0.45f * 2.2f).coerceIn(14f, h - 14f)
                }
            } else {
                simStickRx = 0
                simStickRy = 0
                val compY = if (activeComp) stageBaseY else 0f
                val compX = if (activeComp) driftX else 0f
                val netClimb = 0.45f - compY
                dotY = (dotY - netClimb * 2.2f).coerceIn(14f, h - 14f)
                dotX = (dotX + compX * 1.8f).coerceIn(14f, w - 14f)
            }
            trailPoints.add(Offset(dotX, dotY))
            if (trailPoints.size > 140) {
                trailPoints.removeAt(0)
            }
            delay(16L)
        }
    }

    val activeComp = recoilMasterEnabled && modeRecoilEnabled
    val statusText = when {
        !isFiring && controllerMode -> "TESTING (CONTROLLER) • HOLD TO TEST R-STICK G$slot"
        !isFiring -> "TESTING (MOUSE) • HOLD TO TEST MOUSE G$slot"
        !activeComp -> if (controllerMode) "CTRL RECOIL OFF — RAW KICK" else "MOUSE RECOIL OFF — RAW KICK"
        controllerMode -> {
            val stage = when {
                elapsedMs <= 350L -> "S1 EARLY"
                elapsedMs <= 1200L -> "S2 MID"
                else -> "S3 LATE"
            }
            String.format(Locale.US, "CTRL G%d • %s • RX:%+d RY:%+d (%.1fx)", slot, stage, simStickRx, simStickRy, gpRecoilMult)
        }
        else -> {
            val stage = when {
                elapsedMs <= 350L -> "S1 EARLY"
                elapsedMs <= 1200L -> "S2 MID"
                else -> "S3 LATE"
            }
            val curY = when {
                elapsedMs <= 350L -> earlyY * (1f + kickBoost)
                elapsedMs <= 1200L -> midY
                else -> lateY
            }
            String.format(Locale.US, "MOUSE G%d • %s • MY:+%.2f", slot, stage, curY)
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(128.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(BgDarkGrey)
            .border(1.dp, if (isFiring) PureWhite else BorderGrey, RoundedCornerShape(10.dp))
            .onSizeChanged { boxSize = it }
            .testTag(if (controllerMode) "recoil_test_pad_controller" else "recoil_test_pad_mouse")
            .pointerInput(boxSize) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    val w = size.width.toFloat().coerceAtLeast(100f)
                    val h = size.height.toFloat().coerceAtLeast(80f)
                    dotX = if (controllerMode) w * 0.42f else w * 0.5f
                    dotY = h * 0.72f
                    trailPoints.clear()
                    trailPoints.add(Offset(dotX, dotY))
                    startTimeMs = SystemClock.uptimeMillis()
                    elapsedMs = 0L
                    isFiring = true
                    waitForUpOrCancellation()
                    isFiring = false
                }
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cx = if (controllerMode) size.width * 0.42f else size.width * 0.5f
            val cy = size.height * 0.72f
            drawLine(
                color = Color(0x33FFFFFF),
                start = Offset(cx - 24f, cy),
                end = Offset(cx + 24f, cy),
                strokeWidth = 2f
            )
            drawLine(
                color = Color(0x33FFFFFF),
                start = Offset(cx, cy - 24f),
                end = Offset(cx, cy + 24f),
                strokeWidth = 2f
            )

            if (isFiring && trailPoints.size >= 2) {
                val path = Path().apply {
                    moveTo(trailPoints.first().x, trailPoints.first().y)
                    for (i in 1 until trailPoints.size) {
                        lineTo(trailPoints[i].x, trailPoints[i].y)
                    }
                }
                drawPath(
                    path = path,
                    color = SoftWhite.copy(alpha = 0.7f),
                    style = Stroke(width = 3f, cap = StrokeCap.Round)
                )
            }
            if (isFiring) {
                drawCircle(
                    color = PureWhite,
                    radius = 7f,
                    center = Offset(dotX, dotY)
                )
            } else {
                drawCircle(
                    color = Color(0x55FFFFFF),
                    radius = 6f,
                    center = Offset(cx, cy)
                )
            }

            if (controllerMode) {
                // Right-Stick telemetry gauge showing virtual ABS_RX / ABS_RY pull vector
                val gaugeR = (size.height * 0.28f).coerceIn(24f, 44f)
                val gx = size.width - gaugeR - 22f
                val gy = size.height * 0.54f
                drawCircle(
                    color = Color(0xFF232323),
                    radius = gaugeR,
                    center = Offset(gx, gy)
                )
                drawCircle(
                    color = Color(0x55FFFFFF),
                    radius = gaugeR,
                    center = Offset(gx, gy),
                    style = Stroke(width = 2f)
                )
                drawLine(
                    color = Color(0x28FFFFFF),
                    start = Offset(gx - gaugeR, gy),
                    end = Offset(gx + gaugeR, gy),
                    strokeWidth = 1.5f
                )
                drawLine(
                    color = Color(0x28FFFFFF),
                    start = Offset(gx, gy - gaugeR),
                    end = Offset(gx, gy + gaugeR),
                    strokeWidth = 1.5f
                )
                val normX = (simStickRx / 24000f).coerceIn(-1f, 1f)
                val normY = (simStickRy / 24000f).coerceIn(-1f, 1f)
                val px = gx + normX * (gaugeR * 0.82f)
                val py = gy + normY * (gaugeR * 0.82f)
                drawLine(
                    color = PureWhite.copy(alpha = 0.7f),
                    start = Offset(gx, gy),
                    end = Offset(px, py),
                    strokeWidth = 2.5f
                )
                drawCircle(
                    color = if (isFiring && simStickRy > 0) PureWhite else MutedGrey,
                    radius = 6f,
                    center = Offset(px, py)
                )
            }
        }

        Text(
            text = statusText,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = if (isFiring) PureWhite else MutedGrey,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(horizontal = 10.dp, vertical = 8.dp)
        )
        if (controllerMode) {
            Text(
                text = "R-STICK",
                style = MaterialTheme.typography.labelSmall,
                color = MutedGrey,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            )
        }
    }
}
