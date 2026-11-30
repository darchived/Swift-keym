package com.example.input;

import android.content.Context;
import android.os.Build;
import android.os.SystemClock;
import android.os.Vibrator;
import android.util.Log;
import android.view.KeyEvent;
import android.view.MotionEvent;

import com.example.SwiftKeyMApp;
import com.example.customcontrols.ControlLayoutManager;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class ShizukuInputService extends IInputService.Stub {
    private static final String TAG = "ShizukuInputService";

    // Separate kernel virtual USB mouse, keyboard & gamepad (/dev/uinput) file descriptors
    private volatile int uinputMouseFd = -1;
    private volatile int uinputKbdFd = -1;
    private volatile int uinputGamepadFd = -1;
    private float uinputRelAccX = 0f;
    private float uinputRelAccY = 0f;
    private long lastMoveNanoTime = 0L;
    private float smoothedVelX = 0f;
    private float smoothedVelY = 0f;
    private volatile boolean virtualMouseActive = false;
    private volatile boolean pointerCaptureActive = false;
    private volatile boolean pointerCaptureAcknowledged = false;
    private volatile String lastPointerCaptureFocus = "unknown";
    private volatile long lastMouseActivityMs = 0L;
    private volatile long lastCaptureProbeMs = 0L;
    private volatile float smoothingFactor = 5.0f;

    private final Object mouseLock = new Object();
    private final Object gamepadLock = new Object();
    private final Set<Integer> activeGamepadButtons = Collections.synchronizedSet(new HashSet<>());
    private volatile int curGpLx = 0;
    private volatile int curGpLy = 0;
    private volatile int curGpRx = 0;
    private volatile int curGpRy = 0;
    private volatile int curGpLt = 0;
    private volatile int curGpRt = 0;
    private volatile int curGpHatX = 0;
    private volatile int curGpHatY = 0;

    private final ConcurrentHashMap<Integer, Long> keyDownTimes = new ConcurrentHashMap<>();
    private final ExecutorService shellExecutor = Executors.newSingleThreadExecutor();
    private volatile int activeMetaState = 0;
    private volatile int mouseButtonState = 0;

    public ShizukuInputService() {
        try {
            android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_URGENT_DISPLAY);
        } catch (Throwable ignored) {
        }
        setHardKeyboardImeSetting(true);
        initUinput();
    }

    private void setHardKeyboardImeSetting(boolean allowSoftImeWithHardKeyboard) {
        try {
            String val = allowSoftImeWithHardKeyboard ? "1" : "0";
            runProcess(Arrays.asList("settings", "put", "secure", "show_ime_with_hard_keyboard", val));
            Log.i(TAG, "Successfully set show_ime_with_hard_keyboard = " + val);
        } catch (Throwable t) {
            Log.w(TAG, "Failed to update show_ime_with_hard_keyboard setting", t);
        }
    }

    private void initUinput() {
        // Clean up any leftover uinput devices first
        try {
            UinputBridge.destroyUinput();
        } catch (Throwable ignored) {}

        int mouseFd = UinputBridge.openMouseDevice();
        if (mouseFd >= 0) {
            uinputMouseFd = mouseFd;
            Log.i(TAG, "Registered kernel /dev/uinput virtual Mouse (fd=" + mouseFd + ")");
        } else {
            uinputMouseFd = -1;
            Log.w(TAG, "Virtual Mouse /dev/uinput unavailable (code=" + mouseFd + ")");
        }

        int kbdFd = UinputBridge.openKeyboardDevice();
        if (kbdFd >= 0) {
            uinputKbdFd = kbdFd;
            Log.i(TAG, "Registered kernel /dev/uinput virtual Keyboard (fd=" + kbdFd + ")");
        } else {
            uinputKbdFd = -1;
            Log.w(TAG, "Virtual Keyboard /dev/uinput unavailable (code=" + kbdFd + ")");
        }

        int gamepadFd = UinputBridge.openGamepadDevice();
        if (gamepadFd >= 0) {
            uinputGamepadFd = gamepadFd;
            Log.i(TAG, "Registered kernel /dev/uinput virtual Gamepad (fd=" + gamepadFd + ")");
        } else {
            uinputGamepadFd = -1;
            Log.w(TAG, "Virtual Gamepad /dev/uinput unavailable (code=" + gamepadFd + ")");
        }
    }

    private int ensureGamepadFdLocked() {
        if (uinputGamepadFd < 0) {
            int fd = UinputBridge.openGamepadDevice();
            if (fd >= 0) {
                uinputGamepadFd = fd;
                Log.i(TAG, "Lazy-opened Virtual Gamepad /dev/uinput (fd=" + fd + ")");
            }
        }
        return uinputGamepadFd;
    }

    @Override
    public synchronized void injectKey(int keyCode, int action, int metaState) {
        if (keyCode <= 0) return;
        boolean down = action == KeyEvent.ACTION_DOWN;
        long now = SystemClock.uptimeMillis();
        updateModifierState(keyCode, down);

        if (down) {
            Long existing = keyDownTimes.get(keyCode);
            keyDownTimes.put(keyCode, existing != null ? existing : now);
        } else {
            keyDownTimes.remove(keyCode);
        }

        // Primary backend: Linux /dev/uinput dedicated Virtual Keyboard device
        if (uinputKbdFd >= 0 && UinputBridge.toLinuxKeyCode(keyCode) > 0) {
            if (UinputBridge.injectKey(uinputKbdFd, keyCode, down)) {
                return;
            }
        }

        // Reflection-free fallback when /dev/uinput is unavailable
        if (down) {
            final int code = keyCode;
            shellExecutor.execute(() -> runProcess(Arrays.asList("input", "keyevent", String.valueOf(code))));
        }
    }

    private void updateModifierState(int keyCode, boolean down) {
        int mask = 0;
        switch (keyCode) {
            case KeyEvent.KEYCODE_SHIFT_LEFT:
                mask = KeyEvent.META_SHIFT_ON | KeyEvent.META_SHIFT_LEFT_ON;
                break;
            case KeyEvent.KEYCODE_SHIFT_RIGHT:
                mask = KeyEvent.META_SHIFT_ON | KeyEvent.META_SHIFT_RIGHT_ON;
                break;
            case KeyEvent.KEYCODE_CTRL_LEFT:
                mask = KeyEvent.META_CTRL_ON | KeyEvent.META_CTRL_LEFT_ON;
                break;
            case KeyEvent.KEYCODE_CTRL_RIGHT:
                mask = KeyEvent.META_CTRL_ON | KeyEvent.META_CTRL_RIGHT_ON;
                break;
            case KeyEvent.KEYCODE_ALT_LEFT:
                mask = KeyEvent.META_ALT_ON | KeyEvent.META_ALT_LEFT_ON;
                break;
            case KeyEvent.KEYCODE_ALT_RIGHT:
                mask = KeyEvent.META_ALT_ON | KeyEvent.META_ALT_RIGHT_ON;
                break;
        }
        if (mask != 0) {
            if (down) {
                activeMetaState |= mask;
            } else {
                activeMetaState &= ~mask;
            }
        }
    }

    @Override
    public void injectMouseButton(int button, boolean down) {
        synchronized (mouseLock) {
            int prevState = mouseButtonState;
            if (down) {
                if ((prevState & button) != 0) return;
                mouseButtonState = prevState | button;
            } else {
                if ((prevState & button) == 0) return;
                mouseButtonState = prevState & ~button;
            }

            if (uinputMouseFd >= 0) {
                UinputBridge.injectMouseButton(uinputMouseFd, button, down);
                lastMouseActivityMs = SystemClock.uptimeMillis();
            }
        }
    }

    @Override
    public void setSmoothingFactor(float factor) {
        float clamped = Math.max(1.0f, Math.min(10.0f, factor));
        this.smoothingFactor = clamped;
        Log.i(TAG, "Aim-assist smoothing factor set to: " + clamped);
    }

    /**
     * Computes dt-adaptive velocity & filtered displacement using System.nanoTime()
     * and configurable smoothing factor (1.0 = instant snap, 10.0 = anti-jitter).
     */
    public float[] computeNanoTimeVelocityStep(float dx, float dy, long nowNs) {
        long elapsedNs = (lastMoveNanoTime > 0L) ? (nowNs - lastMoveNanoTime) : 0L;
        lastMoveNanoTime = nowNs;

        if (elapsedNs <= 0L || elapsedNs > 80_000_000L) {
            double seedDt = 0.008;
            smoothedVelX = (float) (dx / seedDt);
            smoothedVelY = (float) (dy / seedDt);
            return new float[]{dx, dy, smoothedVelX, smoothedVelY};
        }

        double dtSec = Math.min(0.050, Math.max(0.001, elapsedNs / 1_000_000_000.0));
        double instVx = dx / dtSec;
        double instVy = dy / dtSec;
        double tau = 0.004 + (smoothingFactor / 10.0) * 0.020;
        double alpha = 1.0 - Math.exp(-dtSec / tau);
        smoothedVelX = (float) (smoothedVelX + alpha * (instVx - smoothedVelX));
        smoothedVelY = (float) (smoothedVelY + alpha * (instVy - smoothedVelY));

        float velStepX = (float) (smoothedVelX * dtSec);
        float velStepY = (float) (smoothedVelY * dtSec);
        float snapWeight = 0.95f - (smoothingFactor / 10.0f) * 0.40f;
        float smoothWeight = 1.0f - snapWeight;
        float outDx = dx * snapWeight + velStepX * smoothWeight;
        float outDy = dy * snapWeight + velStepY * smoothWeight;
        return new float[]{outDx, outDy, smoothedVelX, smoothedVelY};
    }

    @Override
    public void injectMouseMove(float dx, float dy) {
        if (dx == 0f && dy == 0f) return;
        try {
            android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_URGENT_DISPLAY);
        } catch (Throwable ignored) {
        }

        synchronized (mouseLock) {
            if (!pointerCaptureActive) {
                injectPointerCaptureLocked(true);
            }
            if (uinputMouseFd >= 0) {
                float[] step = computeNanoTimeVelocityStep(dx, dy, System.nanoTime());
                uinputRelAccX += step[0];
                uinputRelAccY += step[1];
                int ix = (int) uinputRelAccX;
                int iy = (int) uinputRelAccY;
                uinputRelAccX -= ix;
                uinputRelAccY -= iy;
                if (ix == 0 && iy == 0) return;
                UinputBridge.injectMouseMove(uinputMouseFd, ix, iy);
                lastMouseActivityMs = SystemClock.uptimeMillis();
            }
        }
    }

    @Override
    public void injectMouseScroll(float vScroll, float hScroll) {
        synchronized (mouseLock) {
            if (uinputMouseFd >= 0) {
                int iv = Math.round(vScroll);
                int ih = Math.round(hScroll);
                if (iv != 0 || ih != 0) {
                    UinputBridge.injectMouseScroll(uinputMouseFd, iv, ih);
                    lastMouseActivityMs = SystemClock.uptimeMillis();
                }
            }
        }
    }

    private int remapGamepadButton(int linuxBtnCode) {
        Context ctx = null;
        try {
            ctx = SwiftKeyMApp.getInstance();
        } catch (Throwable ignored) {}
        int layout = ctx != null ? ControlLayoutManager.INSTANCE.getGpButtonLayout(ctx) : 0;
        if (layout == 1) {
            // Tactical: swaps B (BTN_EAST) and Right Stick Click (BTN_THUMBR)
            if (linuxBtnCode == UinputBridge.BTN_EAST) return UinputBridge.BTN_THUMBR;
            if (linuxBtnCode == UinputBridge.BTN_THUMBR) return UinputBridge.BTN_EAST;
        } else if (layout == 2) {
            // Bumper Jumper: swaps LB (BTN_TL) and A (BTN_SOUTH)
            if (linuxBtnCode == UinputBridge.BTN_TL) return UinputBridge.BTN_SOUTH;
            if (linuxBtnCode == UinputBridge.BTN_SOUTH) return UinputBridge.BTN_TL;
        }
        return linuxBtnCode;
    }

    private int processTriggerAxis(int axisCode, int value) {
        Context ctx = null;
        try {
            ctx = SwiftKeyMApp.getInstance();
        } catch (Throwable ignored) {}
        boolean hairTrigger = ctx != null && ControlLayoutManager.INSTANCE.isGpHairTriggerEnabled(ctx);
        if (hairTrigger && (axisCode == UinputBridge.ABS_Z || axisCode == UinputBridge.ABS_RZ)) {
            if (value > 25) return 255;
        }
        return value;
    }

    private long firingStartTimeMs = 0L;
    private boolean isFiringActive = false;
    private long lastMicroStrafeMs = 0L;
    private int microStrafeOffset = 0;

    private int[] processGamepadSticksAndRecoil(int lx, int ly, int rx, int ry) {
        Context ctx = null;
        try {
            ctx = SwiftKeyMApp.getInstance();
        } catch (Throwable ignored) {}

        float antiDz = ctx != null ? ControlLayoutManager.INSTANCE.getGpAntiDeadzone(ctx) : 0.05f;
        int responseCurve = ctx != null ? ControlLayoutManager.INSTANCE.getGpResponseCurve(ctx) : 0;
        boolean dualStageWalk = ctx != null && ControlLayoutManager.INSTANCE.isGpDualStageWalkEnabled(ctx);

        int processedLx = applyStickCurve(lx, antiDz, responseCurve, dualStageWalk);
        int processedLy = applyStickCurve(ly, antiDz, responseCurve, false);

        if (dualStageWalk) {
            double mag = Math.hypot(lx, ly) / 32768.0;
            if (mag >= 0.85) {
                synchronized (gamepadLock) {
                    if (uinputGamepadFd >= 0) {
                        UinputBridge.injectGamepadButton(uinputGamepadFd, UinputBridge.BTN_THUMBL, true);
                    }
                }
            }
        }

        if (ctx != null && ControlLayoutManager.INSTANCE.isGpAdsMicroStrafeEnabled(ctx)) {
            boolean isAds = curGpLt > 100;
            boolean lStickIdle = Math.hypot(lx, ly) < 3000;
            if (isAds && lStickIdle) {
                long now = SystemClock.uptimeMillis();
                if (now - lastMicroStrafeMs >= 220L) {
                    lastMicroStrafeMs = now;
                    microStrafeOffset = (microStrafeOffset == 0) ? 4900 : (microStrafeOffset == 4900 ? -4900 : 0);
                }
                processedLx += microStrafeOffset;
            } else {
                microStrafeOffset = 0;
            }
        }

        int processedRx = applyStickCurve(rx, antiDz, responseCurve, false);
        int processedRy = applyStickCurve(ry, antiDz, responseCurve, false);

        boolean isRtHeld = curGpRt > 100 || activeGamepadButtons.contains(UinputBridge.BTN_TR2);
        boolean isMb1Held = (mouseButtonState & MotionEvent.BUTTON_PRIMARY) != 0;
        boolean firing = isRtHeld || isMb1Held;

        if (ctx != null) {
            boolean adsOnly = ControlLayoutManager.INSTANCE.isRecoilAdsOnly(ctx);
            boolean isAds = curGpLt > 100;
            boolean recoilActive = firing && (!adsOnly || isAds);

            if (recoilActive) {
                if (!isFiringActive) {
                    isFiringActive = true;
                    firingStartTimeMs = SystemClock.uptimeMillis();
                }
                long elapsed = SystemClock.uptimeMillis() - firingStartTimeMs;
                int activeSlot = ControlLayoutManager.INSTANCE.getActiveRecoilSlot(ctx);
                float earlyY = ControlLayoutManager.INSTANCE.getRecoilEarlyY(ctx, activeSlot);
                float midY = ControlLayoutManager.INSTANCE.getRecoilMidY(ctx, activeSlot);
                float lateY = ControlLayoutManager.INSTANCE.getRecoilLateY(ctx, activeSlot);
                float driftX = ControlLayoutManager.INSTANCE.getRecoilDriftX(ctx, activeSlot);
                float mult = ControlLayoutManager.INSTANCE.getGpRecoilMult(ctx);
                float kickBoost = ControlLayoutManager.INSTANCE.getAimInitialKickBoost(ctx);

                float currentYFactor = elapsed < 350L ? earlyY * (1.0f + kickBoost) : (elapsed < 1200L ? midY : lateY);
                int recoilStickY = Math.round(currentYFactor * 4500f * mult);
                int recoilStickX = Math.round(driftX * 4500f * mult);

                if (ry > 2000) {
                    recoilStickY = Math.max(0, recoilStickY - ry);
                }

                processedRx = Math.max(-32768, Math.min(32767, processedRx + recoilStickX));
                processedRy = Math.max(-32768, Math.min(32767, processedRy + recoilStickY));
            } else {
                isFiringActive = false;
                firingStartTimeMs = 0L;
                if (rx == 0 && ry == 0) {
                    processedRx = 0;
                    processedRy = 0;
                }
            }
        }

        return new int[]{processedLx, processedLy, processedRx, processedRy};
    }

    private int applyStickCurve(int rawVal, float deadzone, int curveType, boolean dualStageWalk) {
        if (rawVal == 0) return 0;
        double sign = rawVal < 0 ? -1.0 : 1.0;
        double mag = Math.abs(rawVal) / 32768.0;

        if (mag < deadzone) {
            return 0;
        }

        double rescaled = (mag - deadzone) / (1.0 - deadzone);
        rescaled = Math.max(0.0, Math.min(1.0, rescaled));

        double curved = rescaled;
        if (curveType == 0) {
            curved = rescaled * (0.30 + 0.70 * rescaled * rescaled);
        } else if (curveType == 1) {
            curved = rescaled;
        } else if (curveType == 2) {
            curved = Math.pow(rescaled, 1.5);
        }

        if (dualStageWalk) {
            if (curved <= 0.60) {
                curved = curved * 0.833;
            }
        }

        return (int) Math.round(sign * curved * 32767.0);
    }

    private void triggerRumbleHaptic() {
        Context ctx = null;
        try {
            ctx = SwiftKeyMApp.getInstance();
        } catch (Throwable ignored) {}
        boolean rumbleEnabled = ctx == null || ControlLayoutManager.INSTANCE.isGpRumbleFeedbackEnabled(ctx);
        if (!rumbleEnabled || ctx == null) return;
        try {
            Vibrator vib = (Vibrator) ctx.getSystemService(Context.VIBRATOR_SERVICE);
            if (vib != null && vib.hasVibrator()) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    vib.vibrate(android.os.VibrationEffect.createOneShot(45, android.os.VibrationEffect.DEFAULT_AMPLITUDE));
                } else {
                    @SuppressWarnings("deprecation")
                    long legacyDur = 45L;
                    vib.vibrate(legacyDur);
                }
            }
        } catch (Throwable ignored) {}
    }

    @Override
    public void injectGamepadButton(int linuxBtnCode, boolean down) {
        if (linuxBtnCode <= 0) return;
        int mappedBtn = remapGamepadButton(linuxBtnCode);
        synchronized (gamepadLock) {
            int fd = ensureGamepadFdLocked();
            if (fd < 0) return;
            if (down) {
                activeGamepadButtons.add(mappedBtn);
            } else {
                activeGamepadButtons.remove(mappedBtn);
            }
            UinputBridge.injectGamepadButton(fd, mappedBtn, down);
        }
    }

    @Override
    public void injectGamepadAxis(int axisCode, int value) {
        int processedVal = processTriggerAxis(axisCode, value);
        synchronized (gamepadLock) {
            int fd = ensureGamepadFdLocked();
            if (fd < 0) return;
            if (axisCode == UinputBridge.ABS_Z) curGpLt = processedVal;
            else if (axisCode == UinputBridge.ABS_RZ) curGpRt = processedVal;
            else if (axisCode == UinputBridge.ABS_X) curGpLx = processedVal;
            else if (axisCode == UinputBridge.ABS_Y) curGpLy = processedVal;
            else if (axisCode == UinputBridge.ABS_RX) curGpRx = processedVal;
            else if (axisCode == UinputBridge.ABS_RY) curGpRy = processedVal;
            UinputBridge.injectGamepadAxis(fd, axisCode, processedVal);
        }
    }

    @Override
    public void injectGamepadSticks(int lx, int ly, int rx, int ry) {
        synchronized (gamepadLock) {
            int fd = ensureGamepadFdLocked();
            if (fd < 0) return;
            int rawLx = lx != Integer.MIN_VALUE ? Math.max(-32768, Math.min(32767, lx)) : curGpLx;
            int rawLy = ly != Integer.MIN_VALUE ? Math.max(-32768, Math.min(32767, ly)) : curGpLy;
            int rawRx = rx != Integer.MIN_VALUE ? Math.max(-32768, Math.min(32767, rx)) : curGpRx;
            int rawRy = ry != Integer.MIN_VALUE ? Math.max(-32768, Math.min(32767, ry)) : curGpRy;

            int[] processed = processGamepadSticksAndRecoil(rawLx, rawLy, rawRx, rawRy);
            curGpLx = processed[0];
            curGpLy = processed[1];
            curGpRx = processed[2];
            curGpRy = processed[3];

            UinputBridge.injectGamepadSticks(fd, curGpLx, curGpLy, curGpRx, curGpRy);
        }
    }

    @Override
    public void injectGamepadHat(int hatX, int hatY) {
        synchronized (gamepadLock) {
            int fd = ensureGamepadFdLocked();
            if (fd < 0) return;
            curGpHatX = Math.max(-1, Math.min(1, hatX));
            curGpHatY = Math.max(-1, Math.min(1, hatY));
            UinputBridge.injectGamepadHat(fd, curGpHatX, curGpHatY);
        }
    }

    @Override
    public void resetGamepad() {
        synchronized (gamepadLock) {
            int fd = uinputGamepadFd;
            List<Integer> pressed = new ArrayList<>(activeGamepadButtons);
            activeGamepadButtons.clear();
            curGpLx = 0;
            curGpLy = 0;
            curGpRx = 0;
            curGpRy = 0;
            curGpLt = 0;
            curGpRt = 0;
            curGpHatX = 0;
            curGpHatY = 0;
            if (fd >= 0) {
                for (Integer code : pressed) {
                    UinputBridge.injectGamepadButton(fd, code, false);
                }
                UinputBridge.injectGamepadSticks(fd, 0, 0, 0, 0);
                UinputBridge.injectGamepadAxis(fd, UinputBridge.ABS_Z, 0);
                UinputBridge.injectGamepadAxis(fd, UinputBridge.ABS_RZ, 0);
                UinputBridge.injectGamepadHat(fd, 0, 0);
            }
        }
    }

    @Override
    public void setVirtualMouseActive(boolean active) {
        injectPointerCapture(active);
    }

    @Override
    public boolean injectPointerCapture(boolean capture) {
        synchronized (mouseLock) {
            return injectPointerCaptureLocked(capture);
        }
    }

    private boolean injectPointerCaptureLocked(boolean capture) {
        boolean prev = pointerCaptureActive;
        virtualMouseActive = capture;
        pointerCaptureActive = capture;
        if (capture && uinputMouseFd < 0) {
            int mouseFd = UinputBridge.openMouseDevice();
            if (mouseFd >= 0) {
                uinputMouseFd = mouseFd;
                Log.i(TAG, "PointerCapture opened virtual mouse fd=" + mouseFd);
            }
        }
        if (capture && uinputMouseFd >= 0) {
            UinputBridge.injectMouseKeepAlive(uinputMouseFd);
            lastMouseActivityMs = SystemClock.uptimeMillis();
        }
        if (!capture) {
            pointerCaptureAcknowledged = false;
            lastMoveNanoTime = 0L;
            smoothedVelX = 0f;
            smoothedVelY = 0f;
        }
        if (prev != capture) {
            Log.i(TAG, "PointerCapture status changed: active=" + capture + " mouseFd=" + uinputMouseFd);
        }
        long nowMs = SystemClock.uptimeMillis();
        if (capture && (prev != capture || nowMs - lastCaptureProbeMs >= 1500L)) {
            lastCaptureProbeMs = nowMs;
            probePointerCaptureAckAsync();
        }
        return capture && uinputMouseFd >= 0;
    }

    private void probePointerCaptureAckAsync() {
        shellExecutor.execute(() -> {
            try {
                String inputDump = runProcess(Arrays.asList("dumpsys", "input"));
                boolean hasCaptureFlag = inputDump.contains("hasPointerCapture=true")
                        || inputDump.contains("PointerCapture: true")
                        || inputDump.contains("PointerCapture=true")
                        || inputDump.contains("REQUEST_POINTER_CAPTURE");
                boolean gfnFocused = inputDump.contains("com.nvidia.geforcenow");
                String winDump = runProcess(Arrays.asList("dumpsys", "window", "windows"));
                if (!gfnFocused) {
                    gfnFocused = winDump.contains("com.nvidia.geforcenow");
                }
                String focusLabel = gfnFocused ? "com.nvidia.geforcenow" : "foreground_app";
                boolean ackNow = hasCaptureFlag || (gfnFocused && uinputMouseFd >= 0 && pointerCaptureActive);
                boolean changed = (ackNow != pointerCaptureAcknowledged)
                        || !focusLabel.equals(lastPointerCaptureFocus);
                pointerCaptureAcknowledged = ackNow;
                lastPointerCaptureFocus = focusLabel;
                if (changed) {
                    Log.i(
                            TAG,
                            "PointerCapture Ack updated: ack=" + ackNow
                                    + " hasCaptureFlag=" + hasCaptureFlag
                                    + " focus=" + focusLabel
                    );
                }
            } catch (Throwable t) {
                Log.w(TAG, "PointerCapture ack probe failed: " + t.getMessage());
            }
        });
    }

    @Override
    public String getPointerCaptureDebugStatus() {
        return pointerCaptureActive + "|" + pointerCaptureAcknowledged + "|" + uinputMouseFd + "|" + lastPointerCaptureFocus;
    }

    @Override
    public void sendMouseKeepAlive() {
        synchronized (mouseLock) {
            if (uinputMouseFd >= 0) {
                UinputBridge.injectMouseKeepAlive(uinputMouseFd);
                lastMouseActivityMs = SystemClock.uptimeMillis();
            }
        }
    }

    @Override
    public synchronized void resetAllInputs() {
        synchronized (mouseLock) {
            uinputRelAccX = 0f;
            uinputRelAccY = 0f;
            lastMoveNanoTime = 0L;
            smoothedVelX = 0f;
            smoothedVelY = 0f;
        }

        List<Integer> heldKeys = new ArrayList<>(keyDownTimes.keySet());
        for (Integer keyCode : heldKeys) {
            injectKey(keyCode, KeyEvent.ACTION_UP, 0);
        }
        activeMetaState = 0;

        int state = mouseButtonState;
        if ((state & MotionEvent.BUTTON_PRIMARY) != 0) {
            injectMouseButton(MotionEvent.BUTTON_PRIMARY, false);
        }
        if ((state & MotionEvent.BUTTON_SECONDARY) != 0) {
            injectMouseButton(MotionEvent.BUTTON_SECONDARY, false);
        }
        if ((state & MotionEvent.BUTTON_TERTIARY) != 0) {
            injectMouseButton(MotionEvent.BUTTON_TERTIARY, false);
        }
        if ((state & MotionEvent.BUTTON_FORWARD) != 0) {
            injectMouseButton(MotionEvent.BUTTON_FORWARD, false);
        }
        if ((state & MotionEvent.BUTTON_BACK) != 0) {
            injectMouseButton(MotionEvent.BUTTON_BACK, false);
        }
        mouseButtonState = 0;

        resetGamepad();
    }

    @Override
    public String execShell(String command) {
        if (command == null || command.trim().isEmpty()) {
            return "1\n";
        }
        List<String> args = tokenizeCommand(command);
        if (args.isEmpty()) {
            return "1\n";
        }
        return runProcess(args);
    }

    @Override
    public boolean allowOverlayAppOps(String packageName) {
        if (packageName == null || !packageName.matches("[a-zA-Z0-9._]+")) {
            return false;
        }
        boolean restrictedCleared = runAppOpsAllow(packageName, "ACCESS_RESTRICTED_SETTINGS");
        boolean overlayAllowed = runAppOpsAllow(packageName, "SYSTEM_ALERT_WINDOW");
        return restrictedCleared || overlayAllowed;
    }

    @Override
    public synchronized void destroyUinput() {
        virtualMouseActive = false;
        try {
            resetAllInputs();
        } catch (Throwable ignored) {
        }
        synchronized (mouseLock) {
            synchronized (gamepadLock) {
                try {
                    UinputBridge.destroyUinput();
                } catch (Throwable ignored) {
                }
                uinputMouseFd = -1;
                uinputKbdFd = -1;
                uinputGamepadFd = -1;
            }
        }
        setHardKeyboardImeSetting(true);
        try {
            runProcess(Arrays.asList("input", "keyevent", "0"));
        } catch (Throwable ignored) {
        }
    }

    private boolean runAppOpsAllow(String packageName, String op) {
        String res = runProcess(Arrays.asList("cmd", "appops", "set", packageName, op, "allow"));
        if (res.startsWith("0\n")) {
            return true;
        }
        String fallback = runProcess(Arrays.asList("appops", "set", packageName, op, "allow"));
        return fallback.startsWith("0\n");
    }

    private String runProcess(List<String> args) {
        Process process = null;
        try {
            process = new ProcessBuilder(args)
                    .redirectErrorStream(true)
                    .start();
            java.io.BufferedReader reader = new java.io.BufferedReader(
                    new java.io.InputStreamReader(process.getInputStream())
            );
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) {
                if (sb.length() > 0) sb.append('\n');
                sb.append(line);
            }
            int exitCode = process.waitFor();
            return exitCode + "\n" + sb;
        } catch (Throwable t) {
            return "-1\n" + (t.getMessage() != null ? t.getMessage() : "Execution error");
        } finally {
            if (process != null) {
                process.destroy();
            }
        }
    }

    private static List<String> tokenizeCommand(String cmd) {
        List<String> tokens = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean inSingle = false;
        boolean inDouble = false;
        for (int i = 0; i < cmd.length(); i++) {
            char c = cmd.charAt(i);
            if (c == '\'' && !inDouble) {
                inSingle = !inSingle;
            } else if (c == '"' && !inSingle) {
                inDouble = !inDouble;
            } else if (Character.isWhitespace(c) && !inSingle && !inDouble) {
                if (current.length() > 0) {
                    tokens.add(current.toString());
                    current.setLength(0);
                }
            } else {
                current.append(c);
            }
        }
        if (current.length() > 0) {
            tokens.add(current.toString());
        }
        return tokens;
    }

    @Override
    public void destroy() {
        destroyUinput();
        shellExecutor.shutdownNow();
        System.exit(0);
    }
}
