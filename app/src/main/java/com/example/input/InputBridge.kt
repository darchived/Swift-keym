package com.example.input;

import android.content.ComponentName;
import android.content.Context;
import android.content.ServiceConnection;
import android.content.pm.PackageManager;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.util.Log;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.widget.Toast;

import com.example.BuildConfig;

import kotlinx.coroutines.flow.MutableStateFlow;
import kotlinx.coroutines.flow.StateFlow;
import kotlinx.coroutines.flow.asStateFlow;
import rikka.shizuku.Shizuku;

/**
 * Singleton bridge connecting Swift KeyM custom controls to the privileged
 * ShizukuInputService UserService, hardened against DeadObjectException and
 * IllegalStateException on Shizuku disconnects.
 */
public object InputBridge {
    private const val TAG = "InputBridge"

    private val _isShizukuAlive = MutableStateFlow(false)
    val isShizukuAlive: StateFlow<Boolean> = _isShizukuAlive.asStateFlow()

    private val _hasShizukuPermission = MutableStateFlow(false)
    val hasShizukuPermission: StateFlow<Boolean> = _hasShizukuPermission.asStateFlow()

    private val _isServiceConnected = MutableStateFlow(false)
    val isServiceConnected: StateFlow<Boolean> = _isServiceConnected.asStateFlow()

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var inputService: IInputService? = null

    @Volatile
    private var userServiceArgs: Shizuku.UserServiceArgs? = null

    @Volatile
    private var listenersRegistered = false

    @Volatile
    private var specialActionListener: ((Int, Boolean) -> Unit)? = null

    @Volatile
    private var menuKeyListener: ((Int) -> Unit)? = null

    @Volatile
    private var weaponSlotListener: ((Int) -> Unit)? = null

    @Volatile
    private var inputObserver: ((Int, Boolean, Boolean) -> Unit)? = null

    @Volatile
    var isPrimaryMouseDown: Boolean = false
        private set

    @Volatile
    var isSecondaryMouseDown: Boolean = false
        private set

    @Volatile
    var isVirtualMouseActive: Boolean = false
        private set

    @Volatile
    var isPointerCaptureActive: Boolean = false
        private set

    @Volatile
    var isPointerCaptureAcknowledged: Boolean = false
        private set

    private val _pointerCaptureStatus = MutableStateFlow("IDLE")
    val pointerCaptureStatus: StateFlow<String> = _pointerCaptureStatus.asStateFlow()

    @Volatile
    private var lastLoggedCaptureSummary: String = ""

    @Volatile
    private var lastCaptureProbeAttemptMs: Long = 0L

    private val heldGlfwKeys = java.util.concurrent.ConcurrentHashMap.newKeySet<Int>()
    private val mainHandler = Handler(Looper.getMainLooper())

    private val binderReceivedListener = Shizuku.OnBinderReceivedListener {
        refreshShizukuState()
    }

    private val binderDeadListener = Shizuku.OnBinderDeadListener {
        inputService = null
        isPrimaryMouseDown = false
        isSecondaryMouseDown = false
        isPointerCaptureActive = false
        isPointerCaptureAcknowledged = false
        _pointerCaptureStatus.value = "DISCONNECTED"
        heldGlfwKeys.clear()
        _isServiceConnected.value = false
        _isShizukuAlive.value = false
        _hasShizukuPermission.value = false

        val ctx = appContext
        if (ctx != null) {
            mainHandler.post {
                try {
                    Toast.makeText(
                        ctx,
                        "Shizuku disconnected — overlay input paused",
                        Toast.LENGTH_SHORT
                    ).show()
                } catch (_: Throwable) {
                }
            }
        }
    }

    private val serviceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            try {
                if (service != null && service.pingBinder()) {
                    val svc = IInputService.Stub.asInterface(service)
                    inputService = svc
                    _isServiceConnected.value = true
                    if (isVirtualMouseActive || isPointerCaptureActive) {
                        try {
                            val ok = svc.injectPointerCapture(true)
                            isPointerCaptureActive = ok
                            Log.i(TAG, "PointerCapture re-applied on Shizuku connect: ok=$ok")
                        } catch (_: Throwable) {
                        }
                    }
                    Log.i(TAG, "Connected to ShizukuInputService")
                }
            } catch (t: Throwable) {
                Log.w(TAG, "onServiceConnected error", t)
            }
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            inputService = null
            _isServiceConnected.value = false
            Log.w(TAG, "Disconnected from ShizukuInputService")
        }
    }

    @JvmOverloads
    fun init(context: Context? = null) {
        if (context != null) {
            appContext = context.applicationContext
        }
        if (!listenersRegistered) {
            listenersRegistered = true
            try {
                Shizuku.addBinderReceivedListenerSticky(binderReceivedListener)
                Shizuku.addBinderDeadListener(binderDeadListener)
            } catch (t: Throwable) {
                listenersRegistered = false
                Log.w(TAG, "Failed to register Shizuku binder listeners", t)
            }
        }
        refreshShizukuState()
    }

    fun refreshShizukuState() {
        val alive = try {
            Shizuku.pingBinder()
        } catch (_: Throwable) {
            false
        }
        _isShizukuAlive.value = alive
        val granted = if (alive) {
            try {
                Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
            } catch (_: Throwable) {
                false
            }
        } else {
            false
        }
        _hasShizukuPermission.value = granted
    }

    fun bindService(context: Context) {
        appContext = context.applicationContext
        refreshShizukuState()
        if (!_isShizukuAlive.value || !_hasShizukuPermission.value) return
        if (inputService != null && _isServiceConnected.value) return

        val appCtx = context.applicationContext
        val args = Shizuku.UserServiceArgs(
            ComponentName(appCtx.packageName, ShizukuInputService::class.java.name)
        )
            .daemon(false)
            .processNameSuffix("input_service")
            .debuggable(BuildConfig.DEBUG)
            .version(1)

        userServiceArgs = args
        try {
            Shizuku.bindUserService(args, serviceConnection)
        } catch (t: Throwable) {
            Log.e(TAG, "Failed to bind ShizukuInputService", t)
        }
    }

    fun unbindService() {
        try {
            resetAll()
        } catch (_: Throwable) {
        }
        try {
            destroyUinput()
        } catch (_: Throwable) {
        }
        val args = userServiceArgs
        if (args != null) {
            try {
                Shizuku.unbindUserService(args, serviceConnection, true)
            } catch (_: Throwable) {
            }
        }
        inputService = null
        _isServiceConnected.value = false
    }

    @JvmStatic
    fun destroyUinput() {
        val svc = inputService ?: return
        try {
            svc.destroyUinput()
        } catch (_: Throwable) {
        }
    }

    fun setSpecialActionListener(listener: ((Int, Boolean) -> Unit)?) {
        specialActionListener = listener
    }

    fun setMenuKeyListener(listener: ((Int) -> Unit)?) {
        menuKeyListener = listener
    }

    fun setWeaponSlotListener(listener: ((Int) -> Unit)?) {
        weaponSlotListener = listener
    }

    fun setInputObserver(observer: ((code: Int, isMouse: Boolean, down: Boolean) -> Unit)?) {
        inputObserver = observer
    }

    @JvmStatic
    fun isKeyDown(glfwKeycode: Int): Boolean = heldGlfwKeys.contains(glfwKeycode)

    @JvmStatic
    fun sendKey(glfwKeycode: Int, down: Boolean) {
        if (glfwKeycode == LwjglGlfwKeycode.GLFW_KEY_UNKNOWN) return

        when (glfwKeycode) {
            LwjglGlfwKeycode.SPECIALBTN_MOUSEPRI -> {
                sendMouseButton(MotionEvent.BUTTON_PRIMARY, down)
                return
            }
            LwjglGlfwKeycode.SPECIALBTN_MOUSESEC -> {
                sendMouseButton(MotionEvent.BUTTON_SECONDARY, down)
                return
            }
            LwjglGlfwKeycode.SPECIALBTN_MOUSEMID -> {
                sendMouseButton(MotionEvent.BUTTON_TERTIARY, down)
                return
            }
            LwjglGlfwKeycode.SPECIALBTN_SCROLLUP -> {
                if (down) sendMouseScroll(1.0f, 0f)
                return
            }
            LwjglGlfwKeycode.SPECIALBTN_SCROLLDOWN -> {
                if (down) sendMouseScroll(-1.0f, 0f)
                return
            }
            LwjglGlfwKeycode.SPECIALBTN_TOGGLECTRL,
            LwjglGlfwKeycode.SPECIALBTN_KEYBOARD,
            LwjglGlfwKeycode.SPECIALBTN_MENU,
            LwjglGlfwKeycode.SPECIALBTN_TOGGLEGYRO -> {
                specialActionListener?.invoke(glfwKeycode, down)
                return
            }
        }

        if (down) {
            heldGlfwKeys.add(glfwKeycode)
            if (glfwKeycode == LwjglGlfwKeycode.GLFW_KEY_1) {
                weaponSlotListener?.invoke(1)
            } else if (glfwKeycode == LwjglGlfwKeycode.GLFW_KEY_2) {
                weaponSlotListener?.invoke(2)
            }
            if (glfwKeycode == LwjglGlfwKeycode.GLFW_KEY_ESCAPE
                || glfwKeycode == LwjglGlfwKeycode.GLFW_KEY_TAB
                || glfwKeycode == LwjglGlfwKeycode.GLFW_KEY_M
            ) {
                menuKeyListener?.invoke(glfwKeycode)
            }
            if (glfwKeycode == LwjglGlfwKeycode.GLFW_KEY_SPACE
                || glfwKeycode == LwjglGlfwKeycode.GLFW_KEY_LEFT_SHIFT
                || glfwKeycode == LwjglGlfwKeycode.GLFW_KEY_ESCAPE
            ) {
                MacroEngine.notifyInterruptKey(glfwKeycode)
            }
        } else {
            heldGlfwKeys.remove(glfwKeycode)
        }

        inputObserver?.invoke(glfwKeycode, false, down)
        MacroEngine.onObservedInput(glfwKeycode, isMouse = false, down = down)

        val androidKey = LwjglGlfwKeycode.toAndroidKeyCode(glfwKeycode)
        if (androidKey <= 0) return
        val action = if (down) KeyEvent.ACTION_DOWN else KeyEvent.ACTION_UP
        val svc = inputService ?: return
        try {
            svc.injectKey(androidKey, action, 0)
        } catch (_: Throwable) {
        }
    }

    @JvmStatic
    fun sendMouseButton(button: Int, down: Boolean) {
        if (button == MotionEvent.BUTTON_PRIMARY) {
            isPrimaryMouseDown = down
        } else if (button == MotionEvent.BUTTON_SECONDARY) {
            isSecondaryMouseDown = down
        }
        inputObserver?.invoke(button, true, down)
        MacroEngine.onObservedInput(button, isMouse = true, down = down)
        val svc = inputService ?: return
        try {
            svc.injectMouseButton(button, down)
        } catch (_: Throwable) {
        }
    }

    @JvmStatic
    fun sendMouseMove(dx: Float, dy: Float) {
        if (dx == 0f && dy == 0f) return
        val svc = inputService ?: return
        try {
            if (!isPointerCaptureActive) {
                injectPointerCapture(true)
            } else {
                pollPointerCaptureAckIfStale(svc)
            }
            svc.injectMouseMove(dx, dy)
        } catch (_: Throwable) {
        }
    }

    @JvmStatic
    fun sendMouseScroll(vScroll: Float, hScroll: Float) {
        val svc = inputService ?: return
        try {
            svc.injectMouseScroll(vScroll, hScroll)
        } catch (_: Throwable) {
        }
    }

    @JvmStatic
    fun injectPointerCapture(capture: Boolean): Boolean {
        val prevActive = isPointerCaptureActive
        isVirtualMouseActive = capture
        val svc = inputService
        if (svc == null) {
            isPointerCaptureActive = capture
            if (!capture) isPointerCaptureAcknowledged = false
            updatePointerCaptureLog(capture, false, -1, "unbound", force = prevActive != capture)
            return false
        }
        return try {
            val active = svc.injectPointerCapture(capture)
            isPointerCaptureActive = active
            if (!capture) {
                isPointerCaptureAcknowledged = false
            }
            val rawStatus = try {
                svc.getPointerCaptureDebugStatus()
            } catch (_: Throwable) {
                "$active|false|-1|unknown"
            }
            val parts = rawStatus.split("|")
            val ack = parts.getOrNull(1)?.toBooleanStrictOrNull() ?: false
            val fd = parts.getOrNull(2)?.toIntOrNull() ?: -1
            val focus = parts.getOrNull(3) ?: "unknown"
            isPointerCaptureAcknowledged = ack
            updatePointerCaptureLog(active, ack, fd, focus, force = prevActive != capture)
            active
        } catch (_: Throwable) {
            false
        }
    }

    private fun pollPointerCaptureAckIfStale(svc: IInputService) {
        val now = android.os.SystemClock.uptimeMillis()
        if (now - lastCaptureProbeAttemptMs < 1500L) return
        lastCaptureProbeAttemptMs = now
        try {
            val rawStatus = svc.getPointerCaptureDebugStatus() ?: return
            val parts = rawStatus.split("|")
            val active = parts.getOrNull(0)?.toBooleanStrictOrNull() ?: isPointerCaptureActive
            val ack = parts.getOrNull(1)?.toBooleanStrictOrNull() ?: false
            val fd = parts.getOrNull(2)?.toIntOrNull() ?: -1
            val focus = parts.getOrNull(3) ?: "unknown"
            isPointerCaptureActive = active
            isPointerCaptureAcknowledged = ack
            updatePointerCaptureLog(active, ack, fd, focus, force = false)
        } catch (_: Throwable) {
        }
    }

    private fun updatePointerCaptureLog(
        active: Boolean,
        ack: Boolean,
        fd: Int,
        focus: String,
        force: Boolean
    ) {
        val summary = "active=$active|ack=$ack|fd=$fd|focus=$focus"
        if (!force && summary == lastLoggedCaptureSummary) return
        lastLoggedCaptureSummary = summary
        _pointerCaptureStatus.value = when {
            !active -> "RELEASED"
            ack && focus == "com.nvidia.geforcenow" -> "GFN_ACKNOWLEDGED"
            ack -> "ACKNOWLEDGED ($focus)"
            else -> "ACTIVE_UINPUT ($focus)"
        }
        Log.i(TAG, "PointerCapture status changed: $summary -> ${_pointerCaptureStatus.value}")
        com.example.vision.AiVisionTerminalBus.appendLog(
            "POINTER-CAPTURE: ${_pointerCaptureStatus.value} ($summary)"
        )
    }

    @JvmStatic
    fun setVirtualMouseActive(active: Boolean) {
        injectPointerCapture(active)
    }

    @JvmStatic
    fun sendMouseKeepAlive() {
        val svc = inputService ?: return
        try {
            svc.sendMouseKeepAlive()
        } catch (_: Throwable) {
        }
    }

    @JvmStatic
    fun resetAll() {
        isPrimaryMouseDown = false
        isSecondaryMouseDown = false
        heldGlfwKeys.clear()
        MacroEngine.cancelAll()
        val svc = inputService ?: return
        try {
            svc.resetAllInputs()
        } catch (_: Throwable) {
        }
    }

    @JvmStatic
    fun execShell(command: String): Pair<Int, String> {
        val svc = inputService
            ?: return -1 to "Shizuku service is not bound."
        return try {
            val raw = svc.execShell(command) ?: "1\n"
            val nl = raw.indexOf('\n')
            if (nl < 0) {
                (raw.toIntOrNull() ?: 0) to ""
            } else {
                val code = raw.substring(0, nl).toIntOrNull() ?: -1
                val output = raw.substring(nl + 1)
                code to output
            }
        } catch (t: Throwable) {
            Log.e(TAG, "execShell failed", t)
            -1 to (t.message ?: "Binder failure")
        }
    }

    @JvmStatic
    fun getForegroundPackageViaShizuku(): String? {
        if (inputService == null) return null
        return try {
            val (code, out) = execShell("dumpsys window windows | grep mCurrentFocus")
            if (code == 0 && out.isNotBlank()) {
                val regex = Regex("u\\d+\\s+([a-zA-Z0-9._]+)/")
                val match = regex.find(out)
                if (match != null) return match.groupValues[1]
            }
            val (c2, out2) = execShell("dumpsys activity activities | grep topResumedActivity")
            if (c2 == 0 && out2.isNotBlank()) {
                val regex = Regex("u\\d+\\s+([a-zA-Z0-9._]+)/")
                val match = regex.find(out2)
                if (match != null) return match.groupValues[1]
            }
            null
        } catch (_: Throwable) {
            null
        }
    }

    @JvmStatic
    fun allowOverlayAppOps(packageName: String): Boolean {
        val svc = inputService ?: return false
        return try {
            svc.allowOverlayAppOps(packageName)
        } catch (_: Throwable) {
            false
        }
    }
}
