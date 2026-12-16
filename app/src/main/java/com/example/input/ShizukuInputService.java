package com.example.input;

import android.os.SystemClock;
import android.util.Log;
import android.view.KeyEvent;
import android.view.MotionEvent;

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
    private volatile float smoothingFactor = 2.0f;

    private final Object mouseLock = new Object();
    private final Object kbdLock = new Object();
    private final Object gamepadLock = new Object();
    private final Set<Integer> activeGamepadButtons = Collections.synchronizedSet(new HashSet<>());
    private volatile int rawGpLx = 0;
    private volatile int rawGpLy = 0;
    private volatile int rawGpRx = 0;
    private volatile int rawGpRy = 0;
    private volatile int recoilOffsetRx = 0;
    private volatile int recoilOffsetRy = 0;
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

    private int ensureMouseFdLocked() {
        if (uinputMouseFd < 0) {
            int fd = UinputBridge.openMouseDevice();
            if (fd >= 0) {
                uinputMouseFd = fd;
                Log.i(TAG, "Lazy-opened Virtual Mouse /dev/uinput (fd=" + fd + ")");
            }
        }
        return uinputMouseFd;
    }

    private int reopenMouseFdLocked() {
        if (uinputMouseFd >= 0) {
            UinputBridge.closeDevice(uinputMouseFd);
            uinputMouseFd = -1;
        }
        int fd = UinputBridge.openMouseDevice();
        if (fd >= 0) {
            uinputMouseFd = fd;
            Log.i(TAG, "Reopened Virtual Mouse /dev/uinput (fd=" + fd + ")");
        } else {
            uinputMouseFd = -1;
        }
        return uinputMouseFd;
    }

    private int ensureKbdFdLocked() {
        if (uinputKbdFd < 0) {
            int fd = UinputBridge.openKeyboardDevice();
            if (fd >= 0) {
                uinputKbdFd = fd;
                Log.i(TAG, "Lazy-opened Virtual Keyboard /dev/uinput (fd=" + fd + ")");
            }
        }
        return uinputKbdFd;
    }

    private int reopenKbdFdLocked() {
        if (uinputKbdFd >= 0) {
            UinputBridge.closeDevice(uinputKbdFd);
            uinputKbdFd = -1;
        }
        int fd = UinputBridge.openKeyboardDevice();
        if (fd >= 0) {
            uinputKbdFd = fd;
            Log.i(TAG, "Reopened Virtual Keyboard /dev/uinput (fd=" + fd + ")");
        } else {
            uinputKbdFd = -1;
        }
        return uinputKbdFd;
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
        if (UinputBridge.toLinuxKeyCode(keyCode) > 0) {
            synchronized (kbdLock) {
                int fd = ensureKbdFdLocked();
                if (fd >= 0) {
                    if (UinputBridge.injectKey(fd, keyCode, down)) {
                        return;
                    }
                    fd = reopenKbdFdLocked();
                    if (fd >= 0 && UinputBridge.injectKey(fd, keyCode, down)) {
                        return;
                    }
                }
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
        if (button == 0) return;
        synchronized (mouseLock) {
            int prevState = mouseButtonState;
            if (down && (prevState & button) != 0) {
                return;
            }
            if (!down && (prevState & button) == 0) {
                return;
            }

            int fd = ensureMouseFdLocked();
            if (fd < 0) {
                if (!down) {
                    mouseButtonState = prevState & ~button;
                }
                return;
            }

            boolean ok = UinputBridge.injectMouseButton(fd, button, down);
            if (!ok) {
                fd = reopenMouseFdLocked();
                if (fd >= 0) {
                    ok = UinputBridge.injectMouseButton(fd, button, down);
                }
            }

            if (down) {
                if (ok) {
                    mouseButtonState = prevState | button;
                    lastMouseActivityMs = SystemClock.uptimeMillis();
                }
            } else {
                mouseButtonState = prevState & ~button;
                if (ok) {
                    lastMouseActivityMs = SystemClock.uptimeMillis();
                }
            }
        }
    }

    public int getMouseButtonState() {
        return mouseButtonState;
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
            int fd = ensureMouseFdLocked();
            if (!pointerCaptureActive) {
                injectPointerCaptureLocked(true);
                fd = uinputMouseFd;
            }
            if (fd >= 0) {
                float[] step = computeNanoTimeVelocityStep(dx, dy, System.nanoTime());
                uinputRelAccX += step[0];
                uinputRelAccY += step[1];
                int ix = (int) uinputRelAccX;
                int iy = (int) uinputRelAccY;
                uinputRelAccX -= ix;
                uinputRelAccY -= iy;
                if (ix == 0 && iy == 0) return;
                boolean ok = UinputBridge.injectMouseMove(fd, ix, iy);
                if (!ok) {
                    fd = reopenMouseFdLocked();
                    if (fd >= 0) {
                        ok = UinputBridge.injectMouseMove(fd, ix, iy);
                    }
                }
                if (ok) {
                    lastMouseActivityMs = SystemClock.uptimeMillis();
                }
            }
        }
    }

    @Override
    public void injectMouseScroll(float vScroll, float hScroll) {
        synchronized (mouseLock) {
            int fd = ensureMouseFdLocked();
            if (fd >= 0) {
                int iv = Math.round(vScroll);
                int ih = Math.round(hScroll);
                if (iv != 0 || ih != 0) {
                    boolean ok = UinputBridge.injectMouseScroll(fd, iv, ih);
                    if (!ok) {
                        fd = reopenMouseFdLocked();
                        if (fd >= 0) {
                            ok = UinputBridge.injectMouseScroll(fd, iv, ih);
                        }
                    }
                    if (ok) {
                        lastMouseActivityMs = SystemClock.uptimeMillis();
                    }
                }
            }
        }
    }

    private static int clampStick(int v) {
        return Math.max(-32768, Math.min(32767, v));
    }

    private void applyGamepadSticksLocked(int fd) {
        int effectiveRecoilY = recoilOffsetRy;
        // Smart thumb override: if user is manually pulling down, subtract manual drag so recoil doesn't double-dip
        if (rawGpRy > 2000 && effectiveRecoilY > 0) {
            effectiveRecoilY = Math.max(0, effectiveRecoilY - rawGpRy);
        }
        curGpLx = rawGpLx;
        curGpLy = rawGpLy;
        curGpRx = clampStick(rawGpRx + recoilOffsetRx);
        curGpRy = clampStick(rawGpRy + effectiveRecoilY);
        if (fd >= 0) {
            UinputBridge.injectGamepadSticks(fd, curGpLx, curGpLy, curGpRx, curGpRy);
        }
    }

    @Override
    public void injectGamepadButton(int linuxBtnCode, boolean down) {
        if (linuxBtnCode <= 0) return;
        synchronized (gamepadLock) {
            int fd = ensureGamepadFdLocked();
            if (fd < 0) return;
            if (down) {
                activeGamepadButtons.add(linuxBtnCode);
            } else {
                activeGamepadButtons.remove(linuxBtnCode);
            }
            UinputBridge.injectGamepadButton(fd, linuxBtnCode, down);
        }
    }

    @Override
    public void injectGamepadAxis(int axisCode, int value) {
        synchronized (gamepadLock) {
            int fd = ensureGamepadFdLocked();
            if (fd < 0) return;
            if (axisCode == UinputBridge.ABS_Z) curGpLt = value;
            else if (axisCode == UinputBridge.ABS_RZ) curGpRt = value;
            else if (axisCode == UinputBridge.ABS_X) {
                rawGpLx = clampStick(value);
                curGpLx = rawGpLx;
            } else if (axisCode == UinputBridge.ABS_Y) {
                rawGpLy = clampStick(value);
                curGpLy = rawGpLy;
            } else if (axisCode == UinputBridge.ABS_RX) {
                rawGpRx = clampStick(value);
                curGpRx = clampStick(rawGpRx + recoilOffsetRx);
            } else if (axisCode == UinputBridge.ABS_RY) {
                rawGpRy = clampStick(value);
                int effectiveRecoilY = (rawGpRy > 2000 && recoilOffsetRy > 0)
                        ? Math.max(0, recoilOffsetRy - rawGpRy)
                        : recoilOffsetRy;
                curGpRy = clampStick(rawGpRy + effectiveRecoilY);
            }
            UinputBridge.injectGamepadAxis(fd, axisCode, value);
        }
    }

    @Override
    public void injectGamepadSticks(int lx, int ly, int rx, int ry) {
        synchronized (gamepadLock) {
            int fd = ensureGamepadFdLocked();
            if (lx != Integer.MIN_VALUE) rawGpLx = clampStick(lx);
            if (ly != Integer.MIN_VALUE) rawGpLy = clampStick(ly);
            if (rx != Integer.MIN_VALUE) rawGpRx = clampStick(rx);
            if (ry != Integer.MIN_VALUE) rawGpRy = clampStick(ry);
            applyGamepadSticksLocked(fd);
        }
    }

    @Override
    public void setGamepadRecoilOffset(int rxOffset, int ryOffset) {
        int clampedRx = Math.max(-24000, Math.min(24000, rxOffset));
        int clampedRy = Math.max(-24000, Math.min(24000, ryOffset));
        synchronized (gamepadLock) {
            boolean wasZero = (recoilOffsetRx == 0 && recoilOffsetRy == 0);
            boolean isZero = (clampedRx == 0 && clampedRy == 0);
            if (wasZero && isZero) {
                return;
            }
            boolean changed = (clampedRx != recoilOffsetRx) || (clampedRy != recoilOffsetRy);
            recoilOffsetRx = clampedRx;
            recoilOffsetRy = clampedRy;
            if (!isZero || changed) {
                int fd = !isZero ? ensureGamepadFdLocked() : uinputGamepadFd;
                applyGamepadSticksLocked(fd);
            }
        }
    }

    public int getCurGpRx() { return curGpRx; }
    public int getCurGpRy() { return curGpRy; }
    public int getRawGpRx() { return rawGpRx; }
    public int getRawGpRy() { return rawGpRy; }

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
            rawGpLx = 0;
            rawGpLy = 0;
            rawGpRx = 0;
            rawGpRy = 0;
            recoilOffsetRx = 0;
            recoilOffsetRy = 0;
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
        if (capture) {
            int fd = ensureMouseFdLocked();
            if (fd >= 0) {
                boolean ok = UinputBridge.injectMouseKeepAlive(fd);
                if (!ok) {
                    fd = reopenMouseFdLocked();
                    if (fd >= 0) {
                        UinputBridge.injectMouseKeepAlive(fd);
                    }
                }
                lastMouseActivityMs = SystemClock.uptimeMillis();
            }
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
            int fd = ensureMouseFdLocked();
            if (fd >= 0) {
                boolean ok = UinputBridge.injectMouseKeepAlive(fd);
                if (!ok) {
                    fd = reopenMouseFdLocked();
                    if (fd >= 0) {
                        ok = UinputBridge.injectMouseKeepAlive(fd);
                    }
                }
                if (ok) {
                    lastMouseActivityMs = SystemClock.uptimeMillis();
                }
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
