package com.example

import android.content.Context
import android.view.KeyEvent
import android.view.MotionEvent
import androidx.test.core.app.ApplicationProvider
import com.example.customcontrols.ControlData
import com.example.customcontrols.ControlLayout
import com.example.customcontrols.ControlLayoutManager
import com.example.customcontrols.CustomControls
import com.example.input.LwjglGlfwKeycode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ExampleRobolectricTest {

    @Test
    fun `read app name and credits from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("Swift KeyM", context.getString(R.string.app_name))
        assertEquals("Swift KeyM 1.1.0-fixing03 • Created by St3rlight • Team StarDevs", context.getString(R.string.app_credits))
    }

    @Test
    fun `glfw keycodes map accurately to android key events`() {
        assertEquals(KeyEvent.KEYCODE_W, LwjglGlfwKeycode.toAndroidKeyCode(LwjglGlfwKeycode.GLFW_KEY_W))
        assertEquals(KeyEvent.KEYCODE_A, LwjglGlfwKeycode.toAndroidKeyCode(LwjglGlfwKeycode.GLFW_KEY_A))
        assertEquals(KeyEvent.KEYCODE_S, LwjglGlfwKeycode.toAndroidKeyCode(LwjglGlfwKeycode.GLFW_KEY_S))
        assertEquals(KeyEvent.KEYCODE_D, LwjglGlfwKeycode.toAndroidKeyCode(LwjglGlfwKeycode.GLFW_KEY_D))
        assertEquals(KeyEvent.KEYCODE_SPACE, LwjglGlfwKeycode.toAndroidKeyCode(LwjglGlfwKeycode.GLFW_KEY_SPACE))
        assertEquals(KeyEvent.KEYCODE_SHIFT_LEFT, LwjglGlfwKeycode.toAndroidKeyCode(LwjglGlfwKeycode.GLFW_KEY_LEFT_SHIFT))
        assertEquals(KeyEvent.KEYCODE_CTRL_LEFT, LwjglGlfwKeycode.toAndroidKeyCode(LwjglGlfwKeycode.GLFW_KEY_LEFT_CONTROL))
        assertEquals(KeyEvent.KEYCODE_TAB, LwjglGlfwKeycode.toAndroidKeyCode(LwjglGlfwKeycode.GLFW_KEY_TAB))
        assertEquals(KeyEvent.KEYCODE_ESCAPE, LwjglGlfwKeycode.toAndroidKeyCode(LwjglGlfwKeycode.GLFW_KEY_ESCAPE))
        assertEquals(KeyEvent.KEYCODE_F, LwjglGlfwKeycode.toAndroidKeyCode(LwjglGlfwKeycode.GLFW_KEY_F))
        assertEquals(KeyEvent.KEYCODE_G, LwjglGlfwKeycode.toAndroidKeyCode(LwjglGlfwKeycode.GLFW_KEY_G))
        assertEquals(KeyEvent.KEYCODE_M, LwjglGlfwKeycode.toAndroidKeyCode(LwjglGlfwKeycode.GLFW_KEY_M))
        assertEquals(KeyEvent.KEYCODE_R, LwjglGlfwKeycode.toAndroidKeyCode(LwjglGlfwKeycode.GLFW_KEY_R))
        assertEquals(KeyEvent.KEYCODE_1, LwjglGlfwKeycode.toAndroidKeyCode(LwjglGlfwKeycode.GLFW_KEY_1))
        assertEquals(KeyEvent.KEYCODE_4, LwjglGlfwKeycode.toAndroidKeyCode(LwjglGlfwKeycode.GLFW_KEY_4))
    }

    @Test
    fun `json layout round trip preserves controls drawers and joysticks`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val original = ControlLayoutManager.createDefaultFpsPreset()
        val json = original.toJson()
        val importedName = ControlLayoutManager.importLayoutJson(context, "custom_warzone.json", json)
        val reloaded = CustomControls.fromJson(ControlLayoutManager.exportLayoutJson(context, importedName))

        assertEquals(original.mControlDataList.size, reloaded.mControlDataList.size)
        assertEquals(original.mDrawerDataList.size, reloaded.mDrawerDataList.size)
        assertEquals(original.mJoystickDataList.size, reloaded.mJoystickDataList.size)
        assertEquals("Shoot", reloaded.mControlDataList.first().name)
    }

    @Test
    fun `undo redo and unsaved changes track layout mutations accurately`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val layout = ControlLayout(context)
        layout.layout(0, 0, 1920, 1080)
        layout.loadLayout(ControlLayoutManager.createDefaultFpsPreset())
        layout.isModifiable = true

        val initialCount = layout.layout.mControlDataList.size
        assertFalse(layout.hasUnsavedChanges())
        assertFalse(layout.canUndo())
        assertFalse(layout.canRedo())

        // Add a button -> dirty + undoable
        val extra = ControlData("Extra", intArrayOf(LwjglGlfwKeycode.GLFW_KEY_E, 0, 0, 0), "0.5 * \${screen_width}", "0.5 * \${screen_height}", 56f, 56f)
        layout.addControlButton(extra)
        layout.notifyLayoutModified()

        assertEquals(initialCount + 1, layout.layout.mControlDataList.size)
        assertTrue(layout.hasUnsavedChanges())
        assertTrue(layout.canUndo())
        assertFalse(layout.canRedo())

        // Undo -> restored to clean state
        assertTrue(layout.undo())
        assertEquals(initialCount, layout.layout.mControlDataList.size)
        assertFalse(layout.hasUnsavedChanges())
        assertFalse(layout.canUndo())
        assertTrue(layout.canRedo())

        // Redo -> button restored & dirty again
        assertTrue(layout.redo())
        assertEquals(initialCount + 1, layout.layout.mControlDataList.size)
        assertTrue(layout.hasUnsavedChanges())

        // Mark saved -> clean again
        layout.markSaved()
        assertFalse(layout.hasUnsavedChanges())
    }

    @Test
    fun `control layout loads preset switches modes and handles play touch without crash`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val layout = ControlLayout(context)
        layout.layout(0, 0, 1920, 1080)
        layout.loadLayout(ControlLayoutManager.createDefaultFpsPreset())

        assertFalse(layout.isModifiable)
        layout.isModifiable = true
        assertTrue(layout.isModifiable)
        layout.isModifiable = false

        val down = MotionEvent.obtain(100L, 100L, MotionEvent.ACTION_DOWN, 960f, 540f, 0)
        val move = MotionEvent.obtain(100L, 116L, MotionEvent.ACTION_MOVE, 1000f, 560f, 0)
        val up = MotionEvent.obtain(100L, 132L, MotionEvent.ACTION_UP, 1000f, 560f, 0)
        assertTrue(layout.dispatchTouchEvent(down))
        assertTrue(layout.dispatchTouchEvent(move))
        assertTrue(layout.dispatchTouchEvent(up))
        down.recycle()
        move.recycle()
        up.recycle()
    }

    @Test
    fun `detached window overlay host attaches individual control windows without adding children to root`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val attached = LinkedHashMap<android.view.View, IntArray>()
        val host = object : ControlLayout.WindowOverlayHost {
            override fun getOverlayScreenWidth(): Int = 1920
            override fun getOverlayScreenHeight(): Int = 1080
            override fun attachControlWindow(
                view: android.view.View,
                x: Int,
                y: Int,
                width: Int,
                height: Int,
                visible: Boolean
            ) {
                attached[view] = intArrayOf(x, y, width, height, if (visible) 1 else 0)
            }

            override fun updateControlWindow(
                view: android.view.View,
                x: Int,
                y: Int,
                width: Int,
                height: Int,
                visible: Boolean
            ) {
                val cur = attached[view] ?: intArrayOf(0, 0, 0, 0, 0)
                if (x != Int.MIN_VALUE) cur[0] = x
                if (y != Int.MIN_VALUE) cur[1] = y
                if (width > 0) cur[2] = width
                if (height > 0) cur[3] = height
                cur[4] = if (visible) 1 else 0
                attached[view] = cur
            }

            override fun detachControlWindow(view: android.view.View) {
                attached.remove(view)
            }

            override fun getControlWindowX(view: android.view.View): Int = attached[view]?.get(0) ?: 0
            override fun getControlWindowY(view: android.view.View): Int = attached[view]?.get(1) ?: 0
        }

        val layout = ControlLayout(context)
        layout.setWindowOverlayHost(host)
        val preset = ControlLayoutManager.createDefaultFpsPreset()
        layout.loadLayout(preset)

        // ControlLayout itself should only contain the 2 editor chrome views (resize handle + quick bar), not buttons
        assertEquals(2, layout.childCount)
        assertTrue(layout.isDetachedWindowMode)
        val expectedControls = preset.mControlDataList.size +
            preset.mDrawerDataList.size +
            preset.mDrawerDataList.sumOf { it.buttonProperties.size } +
            preset.mJoystickDataList.size
        assertEquals(expectedControls, attached.size)
        // Each individual window is strictly sized to its control bounds, never full-screen
        assertTrue(attached.values.all { it[2] < 1920 && it[3] < 1080 })
    }

    @Test
    fun `shizuku helper handles unrunning shizuku daemon safely`() {
        com.example.input.ShizukuHelper.init()
        assertFalse(com.example.input.ShizukuHelper.isShizukuAvailable())
        assertFalse(com.example.input.ShizukuHelper.hasPermission())
        val result = com.example.input.ShizukuHelper.executeShellCommand("echo hello")
        assertFalse(result.isSuccess)
        assertTrue(result.output.isNotBlank())
    }

    @Test
    fun `global opacity scales controls and touch ripple dispatches feedback`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        var rippleHits = 0
        val attached = LinkedHashMap<android.view.View, IntArray>()
        val host = object : ControlLayout.WindowOverlayHost {
            override fun getOverlayScreenWidth(): Int = 1920
            override fun getOverlayScreenHeight(): Int = 1080
            override fun attachControlWindow(view: android.view.View, x: Int, y: Int, width: Int, height: Int, visible: Boolean) {
                attached[view] = intArrayOf(x, y, width, height)
            }
            override fun updateControlWindow(view: android.view.View, x: Int, y: Int, width: Int, height: Int, visible: Boolean) {}
            override fun detachControlWindow(view: android.view.View) {
                attached.remove(view)
            }
            override fun getControlWindowX(view: android.view.View): Int = 0
            override fun getControlWindowY(view: android.view.View): Int = 0
            override fun onTouchFeedback(rawX: Float, rawY: Float) {
                rippleHits++
            }
        }

        val layout = ControlLayout(context)
        layout.setWindowOverlayHost(host)
        layout.loadLayout(ControlLayoutManager.createDefaultFpsPreset())

        layout.globalOpacity = 0.5f
        ControlLayoutManager.setGlobalOpacity(context, 0.5f)
        assertEquals(0.5f, ControlLayoutManager.getGlobalOpacity(context), 0.01f)
        assertTrue(attached.keys.all { it.alpha <= 0.51f })

        layout.isTouchRippleEnabled = true
        layout.notifyTouchFeedback(500f, 300f)
        assertEquals(1, rippleHits)

        layout.isTouchRippleEnabled = false
        layout.notifyTouchFeedback(500f, 300f)
        assertEquals(1, rippleHits)
    }

    @Test
    fun `preset manager creates duplicates renames and deletes game layouts in local storage`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val created = ControlLayoutManager.createNewPreset(
            context,
            "apex_mobile",
            "Apex Legends",
            ControlLayoutManager.createArenaShooterPreset()
        )
        assertTrue(ControlLayoutManager.listLayouts(context).any { it.fileName == created && it.gameName == "Apex Legends" })

        val duplicated = ControlLayoutManager.duplicatePreset(context, created, "apex_custom")
        assertTrue(ControlLayoutManager.listLayouts(context).any { it.fileName == duplicated })

        val renamed = ControlLayoutManager.renamePreset(context, duplicated, "apex_ranked")
        assertTrue(ControlLayoutManager.listLayouts(context).any { it.fileName == renamed })
        assertFalse(ControlLayoutManager.listLayouts(context).any { it.fileName == duplicated })

        assertTrue(ControlLayoutManager.deletePreset(context, renamed))
        assertTrue(ControlLayoutManager.deletePreset(context, created))
    }

    @Test
    fun `gyroscope crosshair haptics and changelog preferences persist and clamp properly`() {
        val context = ApplicationProvider.getApplicationContext<Context>()

        ControlLayoutManager.setGyroEnabled(context, true)
        ControlLayoutManager.setGyroMode(context, 99)
        ControlLayoutManager.setGyroSensX(context, 12.5f)
        ControlLayoutManager.setGyroSensY(context, 0.05f)
        ControlLayoutManager.setGyroInvertX(context, true)
        ControlLayoutManager.setGyroInvertY(context, false)
        ControlLayoutManager.setGyroSmoothing(context, 1.8f)

        assertTrue(ControlLayoutManager.isGyroEnabled(context))
        assertEquals(2, ControlLayoutManager.getGyroMode(context))
        assertEquals(8.0f, ControlLayoutManager.getGyroSensX(context), 0.01f)
        assertEquals(0.2f, ControlLayoutManager.getGyroSensY(context), 0.01f)
        assertTrue(ControlLayoutManager.isGyroInvertX(context))
        assertFalse(ControlLayoutManager.isGyroInvertY(context))
        assertEquals(1.0f, ControlLayoutManager.getGyroSmoothing(context), 0.01f)

        ControlLayoutManager.setCrosshairEnabled(context, true)
        ControlLayoutManager.setCrosshairStyle(context, 3)
        assertTrue(ControlLayoutManager.isCrosshairEnabled(context))
        assertEquals(3, ControlLayoutManager.getCrosshairStyle(context))

        ControlLayoutManager.setHapticEnabled(context, false)
        assertFalse(ControlLayoutManager.isHapticEnabled(context))

        ControlLayoutManager.setAutoPauseAimOnMenu(context, false)
        assertFalse(ControlLayoutManager.isAutoPauseAimOnMenu(context))

        ControlLayoutManager.setPositionsLocked(context, true)
        assertTrue(ControlLayoutManager.isPositionsLocked(context))

        ControlLayoutManager.setLastSeenChangelogVersionCode(context, BuildConfig.VERSION_CODE)
        assertEquals(BuildConfig.VERSION_CODE, ControlLayoutManager.getLastSeenChangelogVersionCode(context))
    }

    @Test
    fun `minecraft java and blank canvas presets plus sequential macro serialize accurately`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val layouts = ControlLayoutManager.listLayouts(context)
        assertTrue(layouts.any { it.fileName == ControlLayoutManager.DEFAULT_MINECRAFT_FILE && it.gameName == "Minecraft Java" })
        assertTrue(layouts.any { it.fileName == ControlLayoutManager.DEFAULT_BLANK_FILE && it.gameName == "Blank Canvas" && it.buttonCount == 0 })

        val custom = ControlLayoutManager.createBlankCanvasPreset()
        custom.mControlDataList.add(
            ControlData(
                "Combo",
                intArrayOf(LwjglGlfwKeycode.GLFW_KEY_E, LwjglGlfwKeycode.GLFW_KEY_F, LwjglGlfwKeycode.GLFW_KEY_R, 0),
                "0.5 * \${screen_width}",
                "0.5 * \${screen_height}",
                60f,
                50f
            ).apply {
                macroSequential = true
            }
        )
        val roundTripped = CustomControls.fromJson(custom.toJson())
        assertEquals(1, roundTripped.mControlDataList.size)
        assertTrue(roundTripped.mControlDataList.first().macroSequential)
    }

    @Test
    fun `input bridge dispatches toggle gyro special action and menu key auto-pause triggers`() {
        var gyroToggleHits = 0
        var menuKeyHits = 0
        com.example.input.InputBridge.setSpecialActionListener { code, isDown ->
            if (code == LwjglGlfwKeycode.SPECIALBTN_TOGGLEGYRO && isDown) {
                gyroToggleHits++
            }
        }
        com.example.input.InputBridge.setMenuKeyListener { code ->
            if (code == LwjglGlfwKeycode.GLFW_KEY_ESCAPE || code == LwjglGlfwKeycode.GLFW_KEY_TAB || code == LwjglGlfwKeycode.GLFW_KEY_M) {
                menuKeyHits++
            }
        }

        com.example.input.InputBridge.sendKey(LwjglGlfwKeycode.SPECIALBTN_TOGGLEGYRO, true)
        com.example.input.InputBridge.sendKey(LwjglGlfwKeycode.GLFW_KEY_ESCAPE, true)
        com.example.input.InputBridge.sendKey(LwjglGlfwKeycode.GLFW_KEY_TAB, true)
        com.example.input.InputBridge.sendKey(LwjglGlfwKeycode.GLFW_KEY_M, true)

        assertEquals(1, gyroToggleHits)
        assertEquals(3, menuKeyHits)

        com.example.input.InputBridge.setSpecialActionListener(null)
        com.example.input.InputBridge.setMenuKeyListener(null)
    }

    @Test
    fun `uinput bridge maps mouse buttons and keyboard events to linux input codes`() {
        assertEquals(0x110, com.example.input.UinputBridge.toLinuxMouseButton(MotionEvent.BUTTON_PRIMARY))
        assertEquals(0x111, com.example.input.UinputBridge.toLinuxMouseButton(MotionEvent.BUTTON_SECONDARY))
        assertEquals(0x112, com.example.input.UinputBridge.toLinuxMouseButton(MotionEvent.BUTTON_TERTIARY))
        assertEquals(0, com.example.input.UinputBridge.toLinuxMouseButton(0))

        assertEquals(17, com.example.input.UinputBridge.toLinuxKeyCode(KeyEvent.KEYCODE_W))
        assertEquals(30, com.example.input.UinputBridge.toLinuxKeyCode(KeyEvent.KEYCODE_A))
        assertEquals(31, com.example.input.UinputBridge.toLinuxKeyCode(KeyEvent.KEYCODE_S))
        assertEquals(32, com.example.input.UinputBridge.toLinuxKeyCode(KeyEvent.KEYCODE_D))
        assertEquals(57, com.example.input.UinputBridge.toLinuxKeyCode(KeyEvent.KEYCODE_SPACE))
        assertEquals(1, com.example.input.UinputBridge.toLinuxKeyCode(KeyEvent.KEYCODE_ESCAPE))
        assertEquals(42, com.example.input.UinputBridge.toLinuxKeyCode(KeyEvent.KEYCODE_SHIFT_LEFT))
        assertEquals(29, com.example.input.UinputBridge.toLinuxKeyCode(KeyEvent.KEYCODE_CTRL_LEFT))
    }

    @Test
    fun `control button multi-pointer touch holds primary press until owning pointer releases`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val layout = ControlLayout(context)
        layout.layout(0, 0, 1920, 1080)
        val shootData = ControlData(
            "Shoot",
            intArrayOf(LwjglGlfwKeycode.SPECIALBTN_MOUSEPRI, 0, 0, 0),
            "0.8 * \${screen_width}",
            "0.5 * \${screen_height}",
            80f,
            80f
        )
        val btn = com.example.customcontrols.ControlButton(context, layout, shootData)
        com.example.input.InputBridge.resetAll()
        assertFalse(com.example.input.InputBridge.isPrimaryMouseDown)

        // Pointer 0 presses button
        val p0Props = MotionEvent.PointerProperties().apply { id = 0 }
        val p0Coords = MotionEvent.PointerCoords().apply { x = 40f; y = 40f }
        val down0 = MotionEvent.obtain(
            100L, 100L, MotionEvent.ACTION_DOWN, 1,
            arrayOf(p0Props), arrayOf(p0Coords), 0, 0, 1f, 1f, 0, 0, 0, 0
        )
        btn.onTouchEvent(down0)
        down0.recycle()
        assertTrue(com.example.input.InputBridge.isPrimaryMouseDown)

        // Pointer 1 also touches and then lifts via ACTION_POINTER_UP -> Shoot must stay pressed!
        val p1Props = MotionEvent.PointerProperties().apply { id = 1 }
        val p1Coords = MotionEvent.PointerCoords().apply { x = 50f; y = 50f }
        val down1 = MotionEvent.obtain(
            100L, 110L,
            MotionEvent.ACTION_POINTER_DOWN or (1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT),
            2, arrayOf(p0Props, p1Props), arrayOf(p0Coords, p1Coords), 0, 0, 1f, 1f, 0, 0, 0, 0
        )
        btn.onTouchEvent(down1)
        down1.recycle()
        assertTrue(com.example.input.InputBridge.isPrimaryMouseDown)

        val up1 = MotionEvent.obtain(
            100L, 120L,
            MotionEvent.ACTION_POINTER_UP or (1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT),
            2, arrayOf(p0Props, p1Props), arrayOf(p0Coords, p1Coords), 0, 0, 1f, 1f, 0, 0, 0, 0
        )
        btn.onTouchEvent(up1)
        up1.recycle()
        assertTrue(com.example.input.InputBridge.isPrimaryMouseDown)

        // Pointer 0 lifts via ACTION_UP -> now Shoot releases cleanly
        val up0 = MotionEvent.obtain(
            100L, 130L, MotionEvent.ACTION_UP, 1,
            arrayOf(p0Props), arrayOf(p0Coords), 0, 0, 1f, 1f, 0, 0, 0, 0
        )
        btn.onTouchEvent(up0)
        up0.recycle()
        assertFalse(com.example.input.InputBridge.isPrimaryMouseDown)
    }

    @Test
    fun `virtual mouse state and pass through aim delta coalescing hook work cleanly`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        com.example.input.InputBridge.setVirtualMouseActive(true)
        assertTrue(com.example.input.InputBridge.isVirtualMouseActive)
        com.example.input.InputBridge.sendMouseKeepAlive()

        var coalescedDx = 0f
        var coalescedDy = 0f
        var touchActivityPulses = 0
        val host = object : ControlLayout.WindowOverlayHost {
            override fun getOverlayScreenWidth(): Int = 1920
            override fun getOverlayScreenHeight(): Int = 1080
            override fun attachControlWindow(view: android.view.View, x: Int, y: Int, width: Int, height: Int, visible: Boolean) {}
            override fun updateControlWindow(view: android.view.View, x: Int, y: Int, width: Int, height: Int, visible: Boolean) {}
            override fun detachControlWindow(view: android.view.View) {}
            override fun getControlWindowX(view: android.view.View): Int = 0
            override fun getControlWindowY(view: android.view.View): Int = 0
            override fun onPassThruAimDelta(dx: Float, dy: Float) {
                coalescedDx += dx
                coalescedDy += dy
            }
            override fun onVirtualMouseTouchActivity() {
                touchActivityPulses++
            }
        }
        val layout = ControlLayout(context)
        layout.setWindowOverlayHost(host)
        layout.notifyPassThruAimDelta(4.5f, -2.25f)
        layout.notifyVirtualMouseTouchActivity()

        assertEquals(4.5f, coalescedDx, 0.01f)
        assertEquals(-2.25f, coalescedDy, 0.01f)
        assertEquals(1, touchActivityPulses)

        com.example.input.InputBridge.setVirtualMouseActive(false)
        assertFalse(com.example.input.InputBridge.isVirtualMouseActive)
    }

    @Test
    fun `virtual trackpad saved coordinates and tap-to-click preference persist cleanly`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        ControlLayoutManager.setVirtualMousePadPos(context, 420, 310)
        assertEquals(420, ControlLayoutManager.getVirtualMousePadPosX(context, 0))
        assertEquals(310, ControlLayoutManager.getVirtualMousePadPosY(context, 0))

        ControlLayoutManager.setVirtualMousePadTapClickEnabled(context, false)
        assertFalse(ControlLayoutManager.isVirtualMousePadTapClickEnabled(context))
        ControlLayoutManager.setVirtualMousePadTapClickEnabled(context, true)
        assertTrue(ControlLayoutManager.isVirtualMousePadTapClickEnabled(context))
    }

    @Test
    fun `shizuku input service velocity uses nanotime intervals and pointer capture logs changes`() {
        val svc = com.example.input.ShizukuInputService()
        val t0 = 1_000_000_000L
        val first = svc.computeNanoTimeVelocityStep(12f, -4f, t0)
        assertEquals(12f, first[0], 0.01f)
        assertEquals(-4f, first[1], 0.01f)

        // 16ms later (60Hz frame): velocity reflects 16ms dt cleanly instead of fixed 8ms
        val second = svc.computeNanoTimeVelocityStep(16f, 0f, t0 + 16_000_000L)
        assertTrue("Expected positive filtered dx on 16ms delta", second[0] > 10f && second[0] < 24f)
        assertTrue("Expected computed velocity in counts/sec", second[2] > 500f)

        // Check PointerCapture state toggles cleanly
        com.example.input.InputBridge.injectPointerCapture(true)
        assertTrue(com.example.input.InputBridge.isPointerCaptureActive)
        com.example.input.InputBridge.injectPointerCapture(false)
        assertFalse(com.example.input.InputBridge.isPointerCaptureActive)
    }

    @Test
    fun `shizuku input service smoothing factor tunes exponential velocity filter`() {
        val service = com.example.input.ShizukuInputService()
        // Fast snap: factor 1.0
        service.setSmoothingFactor(1.0f)
        val snapStep = service.computeNanoTimeVelocityStep(10f, 0f, 1_000_000_000L)
        assertEquals(10f, snapStep[0], 0.01f)

        // Steady anti-jitter: factor 10.0
        service.setSmoothingFactor(10.0f)
        val smoothStep = service.computeNanoTimeVelocityStep(10f, 0f, 1_000_000_000L)
        assertEquals(10f, smoothStep[0], 0.01f)
    }

    @Test
    fun `uinput bridge maps mouse side buttons mb4 mb5 and virtual gamepad buttons accurately`() {
        assertEquals(0x113, com.example.input.UinputBridge.toLinuxMouseButton(MotionEvent.BUTTON_FORWARD))
        assertEquals(0x114, com.example.input.UinputBridge.toLinuxMouseButton(MotionEvent.BUTTON_BACK))

        assertEquals(0x130, com.example.input.UinputBridge.toLinuxGamepadButton(LwjglGlfwKeycode.GAMEPAD_A))
        assertEquals(0x131, com.example.input.UinputBridge.toLinuxGamepadButton(LwjglGlfwKeycode.GAMEPAD_B))
        assertEquals(0x133, com.example.input.UinputBridge.toLinuxGamepadButton(LwjglGlfwKeycode.GAMEPAD_X))
        assertEquals(0x134, com.example.input.UinputBridge.toLinuxGamepadButton(LwjglGlfwKeycode.GAMEPAD_Y))
        assertEquals(0x136, com.example.input.UinputBridge.toLinuxGamepadButton(LwjglGlfwKeycode.GAMEPAD_LB))
        assertEquals(0x137, com.example.input.UinputBridge.toLinuxGamepadButton(LwjglGlfwKeycode.GAMEPAD_RB))
        assertEquals(0x138, com.example.input.UinputBridge.toLinuxGamepadButton(LwjglGlfwKeycode.GAMEPAD_LT))
        assertEquals(0x139, com.example.input.UinputBridge.toLinuxGamepadButton(LwjglGlfwKeycode.GAMEPAD_RT))
        assertEquals(0x13d, com.example.input.UinputBridge.toLinuxGamepadButton(LwjglGlfwKeycode.GAMEPAD_L3))
        assertEquals(0x13e, com.example.input.UinputBridge.toLinuxGamepadButton(LwjglGlfwKeycode.GAMEPAD_R3))
        assertEquals(0x13a, com.example.input.UinputBridge.toLinuxGamepadButton(LwjglGlfwKeycode.GAMEPAD_SELECT))
        assertEquals(0x13c, com.example.input.UinputBridge.toLinuxGamepadButton(LwjglGlfwKeycode.GAMEPAD_HOME))
        assertEquals(0x13b, com.example.input.UinputBridge.toLinuxGamepadButton(LwjglGlfwKeycode.GAMEPAD_MENU))
        assertEquals(0x14a, com.example.input.UinputBridge.toLinuxGamepadButton(LwjglGlfwKeycode.GAMEPAD_TOUCHPAD))
        assertEquals(167, com.example.input.UinputBridge.toLinuxGamepadButton(LwjglGlfwKeycode.GAMEPAD_SHARE))
        assertEquals(248, com.example.input.UinputBridge.toLinuxGamepadButton(LwjglGlfwKeycode.GAMEPAD_MIC_MUTE))

        assertTrue(LwjglGlfwKeycode.isGamepadCode(LwjglGlfwKeycode.GAMEPAD_A))
        assertTrue(LwjglGlfwKeycode.isGamepadCode(LwjglGlfwKeycode.GAMEPAD_MIC_MUTE))
        assertTrue(LwjglGlfwKeycode.isWidgetSpawnCode(LwjglGlfwKeycode.SPECIALBTN_RPAD))
        assertTrue(LwjglGlfwKeycode.isWidgetSpawnCode(LwjglGlfwKeycode.SPECIALBTN_GAMEPAD_AIM_LOOK))
        assertTrue(LwjglGlfwKeycode.isWidgetSpawnCode(LwjglGlfwKeycode.SPECIALBTN_VIRTUAL_MOUSE_PAD))
    }

    @Test
    fun `rpad geometry config persists in json preset and maps delta to 16 bit right stick`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        ControlLayoutManager.setRPadEnabled(context, true)
        ControlLayoutManager.setRPadSensitivity(context, 1.5f)
        ControlLayoutManager.setRPadGeometry(context, 0.55f, 0.42f, 260f, 210f)

        val preset = ControlLayoutManager.createDefaultFpsPreset()
        ControlLayoutManager.syncRPadToControls(context, preset)
        val roundTripped = CustomControls.fromJson(preset.toJson())

        assertTrue(roundTripped.rPad != null && roundTripped.rPad.enabled)
        assertEquals(1.5f, roundTripped.rPad.sensitivity, 0.01f)
        assertEquals(0.55f, roundTripped.rPad.xPct, 0.01f)
        assertEquals(260f, roundTripped.rPad.wDp, 0.01f)
        assertEquals(210f, roundTripped.rPad.hDp, 0.01f)

        val mapped = com.example.overlay.RPadView.mapDeltaToRightStick16(5f, -4f, 1.5f)
        assertEquals(13500, mapped.first)
        assertEquals(-10800, mapped.second)
        val clamped = com.example.overlay.RPadView.mapDeltaToRightStick16(500f, -500f, 3.0f)
        assertEquals(32767, clamped.first)
        assertEquals(-32768, clamped.second)
    }

    @Test
    fun `visual bind picker 3 tabs and gaming mouse diagram zones work accurately`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val picker = com.example.customcontrols.VisualBindPickerDialog(context, false) { _, _ -> }
        assertEquals(0, picker.currentTabIndex)
        picker.selectTab(1)
        assertEquals(1, picker.currentTabIndex)
        picker.selectTab(2)
        assertEquals(2, picker.currentTabIndex)

        assertEquals(
            LwjglGlfwKeycode.SPECIALBTN_MOUSEFWD,
            com.example.customcontrols.VisualBindPickerDialog.GamingMouseDiagramView.hitTestNormalizedZone(0.18f, 0.40f)
        )
        assertEquals(
            LwjglGlfwKeycode.SPECIALBTN_MOUSEBACK,
            com.example.customcontrols.VisualBindPickerDialog.GamingMouseDiagramView.hitTestNormalizedZone(0.18f, 0.58f)
        )
        assertEquals(
            LwjglGlfwKeycode.SPECIALBTN_SCROLLUP,
            com.example.customcontrols.VisualBindPickerDialog.GamingMouseDiagramView.hitTestNormalizedZone(0.50f, 0.14f)
        )
        assertEquals(
            LwjglGlfwKeycode.SPECIALBTN_MOUSEMID,
            com.example.customcontrols.VisualBindPickerDialog.GamingMouseDiagramView.hitTestNormalizedZone(0.50f, 0.28f)
        )
        assertEquals(
            LwjglGlfwKeycode.SPECIALBTN_SCROLLDOWN,
            com.example.customcontrols.VisualBindPickerDialog.GamingMouseDiagramView.hitTestNormalizedZone(0.50f, 0.42f)
        )
        assertEquals(
            LwjglGlfwKeycode.SPECIALBTN_MOUSEPRI,
            com.example.customcontrols.VisualBindPickerDialog.GamingMouseDiagramView.hitTestNormalizedZone(0.35f, 0.28f)
        )
        assertEquals(
            LwjglGlfwKeycode.SPECIALBTN_MOUSESEC,
            com.example.customcontrols.VisualBindPickerDialog.GamingMouseDiagramView.hitTestNormalizedZone(0.66f, 0.28f)
        )
    }

    @Test
    fun `control layout spawns integrated dpad and gamepad analog sticks cleanly`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val layout = ControlLayout(context)
        layout.layout(0, 0, 1920, 1080)
        layout.loadLayout(ControlLayoutManager.createBlankCanvasPreset())

        assertTrue(layout.spawnSpecialWidget(LwjglGlfwKeycode.GAMEPAD_DPAD_INTEGRATED))
        assertTrue(layout.spawnSpecialWidget(LwjglGlfwKeycode.GAMEPAD_LSTICK))
        assertTrue(layout.spawnSpecialWidget(LwjglGlfwKeycode.GAMEPAD_RSTICK))

        assertEquals(1, layout.layout.mControlDataList.size)
        assertTrue(layout.layout.mControlDataList.first().isIntegratedDpad)
        assertEquals(2, layout.layout.mJoystickDataList.size)
        assertEquals(
            com.example.customcontrols.ControlJoystickData.MODE_GAMEPAD_LEFT_STICK,
            layout.layout.mJoystickDataList[0].stickMode
        )
        assertEquals(
            com.example.customcontrols.ControlJoystickData.MODE_GAMEPAD_RIGHT_STICK,
            layout.layout.mJoystickDataList[1].stickMode
        )
    }

    @Test
    fun `rpad view streams right stick deltas on play mode swipe without toggle and resets on lift`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        ControlLayoutManager.setRPadSensitivity(context, 1.0f)
        val wm = context.getSystemService(Context.WINDOW_SERVICE) as android.view.WindowManager
        val params = android.view.WindowManager.LayoutParams(400, 300)
        val pad = com.example.overlay.RPadView(context, wm, params)
        pad.layout(0, 0, 400, 300)
        pad.isEditMode = false

        val events = mutableListOf<Pair<Int, Int>>()
        pad.onRightStickDelta = { rx, ry -> events.add(rx to ry) }

        val down = MotionEvent.obtain(0L, 10L, MotionEvent.ACTION_DOWN, 100f, 100f, 0)
        pad.dispatchTouchEvent(down)
        down.recycle()

        // Move past 3px slop to initialize anchor, then slide +6px X, -4px Y
        val moveSlop = MotionEvent.obtain(0L, 16L, MotionEvent.ACTION_MOVE, 104f, 100f, 0)
        pad.dispatchTouchEvent(moveSlop)
        moveSlop.recycle()

        val moveSlide = MotionEvent.obtain(0L, 24L, MotionEvent.ACTION_MOVE, 110f, 96f, 0)
        pad.dispatchTouchEvent(moveSlide)
        moveSlide.recycle()

        assertTrue("Expected continuous right stick motion delta", events.isNotEmpty())
        assertTrue(events.last().first > 0 && events.last().second < 0)

        val up = MotionEvent.obtain(0L, 32L, MotionEvent.ACTION_UP, 110f, 96f, 0)
        pad.dispatchTouchEvent(up)
        up.recycle()

        assertEquals(0 to 0, events.last())
        assertFalse(pad.isClickable)
    }

    @Test
    fun `control layout strips legacy rpad toggle button from saved preset while enabling rpad surface`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val layout = ControlLayout(context)
        layout.layout(0, 0, 1920, 1080)

        val legacyPreset = ControlLayoutManager.createBlankCanvasPreset()
        legacyPreset.mControlDataList.add(
            com.example.customcontrols.ControlData(
                "R-Pad",
                intArrayOf(LwjglGlfwKeycode.SPECIALBTN_RPAD, 0, 0, 0),
                "0.60 * \${screen_width}",
                "0.40 * \${screen_height}",
                120f,
                120f
            )
        )
        layout.loadLayout(legacyPreset)

        assertTrue("Legacy R-Pad ControlButton must be stripped", layout.layout.mControlDataList.isEmpty())
        assertTrue("R-Pad swipe surface config must be enabled instead", layout.layout.rPad.enabled)
    }

    @Test
    fun `anti recoil mode toggles and gamepad multiplier persist and clamp properly`() {
        val context = ApplicationProvider.getApplicationContext<Context>()

        ControlLayoutManager.setRecoilEnabled(context, true)
        assertTrue(ControlLayoutManager.isRecoilEnabled(context))
        ControlLayoutManager.setRecoilEnabled(context, false)
        assertFalse(ControlLayoutManager.isRecoilEnabled(context))

        ControlLayoutManager.setRecoilMouseEnabled(context, false)
        assertFalse(ControlLayoutManager.isRecoilMouseEnabled(context))
        ControlLayoutManager.setRecoilMouseEnabled(context, true)
        assertTrue(ControlLayoutManager.isRecoilMouseEnabled(context))

        ControlLayoutManager.setRecoilGamepadEnabled(context, false)
        assertFalse(ControlLayoutManager.isRecoilGamepadEnabled(context))
        ControlLayoutManager.setRecoilGamepadEnabled(context, true)
        assertTrue(ControlLayoutManager.isRecoilGamepadEnabled(context))

        ControlLayoutManager.setGpRecoilMult(context, 0.05f)
        assertEquals(0.2f, ControlLayoutManager.getGpRecoilMult(context), 0.01f)
        ControlLayoutManager.setGpRecoilMult(context, 1.5f)
        assertEquals(1.5f, ControlLayoutManager.getGpRecoilMult(context), 0.01f)
        ControlLayoutManager.setGpRecoilMult(context, 5.0f)
        assertEquals(2.0f, ControlLayoutManager.getGpRecoilMult(context), 0.01f)
    }

    @Test
    fun `shizuku input service gamepad anti recoil applies without stick movement avoids accumulation and honors thumb override`() {
        val svc = com.example.input.ShizukuInputService()

        // 1. Applies cleanly even when right stick is completely idle (rawGpRx == 0, rawGpRy == 0)
        svc.setGamepadRecoilOffset(200, 4500)
        assertEquals(0, svc.rawGpRx)
        assertEquals(0, svc.rawGpRy)
        assertEquals(200, svc.curGpRx)
        assertEquals(4500, svc.curGpRy)

        // 2. Updating Left Stick while Right Stick uses Int.MIN_VALUE must NOT snowball curGpRy
        svc.injectGamepadSticks(16000, -16000, Int.MIN_VALUE, Int.MIN_VALUE)
        assertEquals(200, svc.curGpRx)
        assertEquals(4500, svc.curGpRy)

        // 3. Smart Thumb Override: pulling Right Stick downward (> 2000) reduces recoil instead of double-dipping
        svc.injectGamepadSticks(0, 0, 0, 3000)
        assertEquals(3000, svc.rawGpRy)
        assertEquals(4500, svc.curGpRy) // raw 3000 + effectiveRecoil (4500 - 3000) = 4500

        // 4. Zeroing recoil restores stick output cleanly to raw thumb position
        svc.setGamepadRecoilOffset(0, 0)
        assertEquals(0, svc.curGpRx)
        assertEquals(3000, svc.curGpRy)
    }

    @Test
    fun `rpad swipe surface uses compositor color in play mode and transparent in edit mode`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val wm = context.getSystemService(Context.WINDOW_SERVICE) as android.view.WindowManager
        val params = android.view.WindowManager.LayoutParams()
        val rpad = com.example.overlay.RPadView(context, wm, params)

        assertFalse(rpad.isEditMode)
        val playBg = rpad.background as? android.graphics.drawable.ColorDrawable
        org.junit.Assert.assertNotNull(playBg)
        assertEquals(android.graphics.Color.argb(1, 0, 0, 0), playBg!!.color)

        rpad.isEditMode = true
        assertTrue(rpad.isEditMode)
        val editBg = rpad.background as? android.graphics.drawable.ColorDrawable
        org.junit.Assert.assertNotNull(editBg)
        assertEquals(android.graphics.Color.TRANSPARENT, editBg!!.color)

        rpad.isEditMode = false
        val playBgRestored = rpad.background as? android.graphics.drawable.ColorDrawable
        org.junit.Assert.assertNotNull(playBgRestored)
        assertEquals(android.graphics.Color.argb(1, 0, 0, 0), playBgRestored!!.color)
    }

    @Test
    fun `unified swipe surface mode switching manages virtual mouse pad prefs without conflicting windows`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        ControlLayoutManager.setVirtualMousePadEnabled(context, true)
        assertTrue(ControlLayoutManager.isVirtualMousePadEnabled(context))

        ControlLayoutManager.setVirtualMousePadEnabled(context, false)
        assertFalse(ControlLayoutManager.isVirtualMousePadEnabled(context))
    }

    @Test
    fun `rpad deadzone floor boosts slow swipes past controller deadzones while preserving zero and clamping`() {
        assertEquals(0 to 0, com.example.overlay.RPadView.applyDeadzoneFloor(0, 0))

        // Slow 1px-level right-stick output (1350) would stall inside FPS deadzones (~4000);
        // applyDeadzoneFloor lifts it cleanly above floor while keeping direction & smooth scaling.
        val slow = com.example.overlay.RPadView.applyDeadzoneFloor(1350, 0)
        assertTrue("Slow turn should clear deadzone floor: ${slow.first}", slow.first >= 4600 && slow.first < 10000)
        assertEquals(0, slow.second)

        val maxed = com.example.overlay.RPadView.applyDeadzoneFloor(32767, -32768)
        assertTrue(maxed.first in 1..32767)
        assertTrue(maxed.second in -32768..-1)
    }

    @Test
    fun `rpad sustains continuous turning past 16ms frame gap and at screen edge without retouch`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        ControlLayoutManager.setRPadSensitivity(context, 1.0f)
        val wm = context.getSystemService(Context.WINDOW_SERVICE) as android.view.WindowManager
        val params = android.view.WindowManager.LayoutParams(400, 300)
        val pad = com.example.overlay.RPadView(context, wm, params)
        pad.layout(0, 0, 400, 300)
        pad.isEditMode = false

        val events = mutableListOf<Pair<Int, Int>>()
        pad.onRightStickDelta = { rx, ry -> events.add(rx to ry) }

        // Start in left-center and swipe all the way into the right border (simulating ~180 deg turn to bezel)
        val down = MotionEvent.obtain(0L, 10L, MotionEvent.ACTION_DOWN, 120f, 150f, 0)
        pad.dispatchTouchEvent(down)
        down.recycle()

        val slop = MotionEvent.obtain(0L, 18L, MotionEvent.ACTION_MOVE, 126f, 150f, 0)
        pad.dispatchTouchEvent(slop)
        slop.recycle()

        val swipeMid = MotionEvent.obtain(0L, 34L, MotionEvent.ACTION_MOVE, 240f, 150f, 0)
        pad.dispatchTouchEvent(swipeMid)
        swipeMid.recycle()

        // 20ms later (>16ms 60Hz interval) — must NOT have prematurely zeroed!
        org.robolectric.shadows.ShadowLooper.idleMainLooper(20, java.util.concurrent.TimeUnit.MILLISECONDS)
        assertTrue("Stick must stay active past 16ms frame interval", events.last().first > 0)

        // Slide into right border (385 >= 400 - hEdge) and stop moving finger while holding
        val swipeEdge = MotionEvent.obtain(0L, 54L, MotionEvent.ACTION_MOVE, 388f, 150f, 0)
        pad.dispatchTouchEvent(swipeEdge)
        swipeEdge.recycle()
        events.clear()

        // Advance 100ms while finger remains held at right edge without moving -> continuous right turn persists!
        org.robolectric.shadows.ShadowLooper.idleMainLooper(100, java.util.concurrent.TimeUnit.MILLISECONDS)
        assertTrue("Edge-hold must emit continuous turn ticks without lifting finger", events.size >= 3)
        assertTrue("All edge-hold ticks must keep turning right (> 0)", events.all { it.first >= 8000 })

        // Lift finger -> immediate clean zero reset
        val up = MotionEvent.obtain(0L, 160L, MotionEvent.ACTION_UP, 388f, 150f, 0)
        pad.dispatchTouchEvent(up)
        up.recycle()
        assertEquals(0 to 0, events.last())
    }

    @Test
    fun `rpad recovers pointer seamlessly on multi-touch pointer up instead of freezing`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        ControlLayoutManager.setRPadSensitivity(context, 1.0f)
        val wm = context.getSystemService(Context.WINDOW_SERVICE) as android.view.WindowManager
        val params = android.view.WindowManager.LayoutParams(400, 300)
        val pad = com.example.overlay.RPadView(context, wm, params)
        pad.layout(0, 0, 400, 300)
        pad.isEditMode = false

        val events = mutableListOf<Pair<Int, Int>>()
        pad.onRightStickDelta = { rx, ry -> events.add(rx to ry) }

        val p0Props = MotionEvent.PointerProperties().apply { id = 0 }
        val p0Coords = MotionEvent.PointerCoords().apply { x = 150f; y = 150f }
        val p1Props = MotionEvent.PointerProperties().apply { id = 1 }
        val p1Coords = MotionEvent.PointerCoords().apply { x = 200f; y = 150f }

        val down0 = MotionEvent.obtain(0L, 10L, MotionEvent.ACTION_DOWN, 1, arrayOf(p0Props), arrayOf(p0Coords), 0, 0, 1f, 1f, 0, 0, 0, 0)
        pad.dispatchTouchEvent(down0)
        down0.recycle()

        val down1 = MotionEvent.obtain(0L, 15L, MotionEvent.ACTION_POINTER_DOWN or (1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT), 2, arrayOf(p0Props, p1Props), arrayOf(p0Coords, p1Coords), 0, 0, 1f, 1f, 0, 0, 0, 0)
        pad.dispatchTouchEvent(down1)
        down1.recycle()

        // Lift pointer 0 while pointer 1 stays down
        val up0 = MotionEvent.obtain(0L, 20L, MotionEvent.ACTION_POINTER_UP or (0 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT), 2, arrayOf(p0Props, p1Props), arrayOf(p0Coords, p1Coords), 0, 0, 1f, 1f, 0, 0, 0, 0)
        pad.dispatchTouchEvent(up0)
        up0.recycle()

        events.clear()
        // Remaining pointer 1 moves past 3px slop and then swipes right -> must keep turning!
        val p1Move1 = MotionEvent.PointerCoords().apply { x = 205f; y = 150f }
        val m1 = MotionEvent.obtain(0L, 30L, MotionEvent.ACTION_MOVE, 1, arrayOf(p1Props), arrayOf(p1Move1), 0, 0, 1f, 1f, 0, 0, 0, 0)
        pad.dispatchTouchEvent(m1)
        m1.recycle()

        val p1Move2 = MotionEvent.PointerCoords().apply { x = 225f; y = 150f }
        val m2 = MotionEvent.obtain(0L, 46L, MotionEvent.ACTION_MOVE, 1, arrayOf(p1Props), arrayOf(p1Move2), 0, 0, 1f, 1f, 0, 0, 0, 0)
        pad.dispatchTouchEvent(m2)
        m2.recycle()

        assertTrue("Remaining pointer must continue turning after pointer handoff", events.any { it.first > 0 })
    }

    @Test
    fun `horizontal left to right swipe suppresses vertical wobble and upper band edgeRy jump`() {
        val (cleanX1, cleanY1) = com.example.overlay.RPadView.suppressHorizontalSwipeWobble(8.0f, -1.0f, true)
        assertEquals(8.0f, cleanX1, 0.001f)
        assertEquals(0f, cleanY1, 0.001f)

        val (cleanX2, cleanY2) = com.example.overlay.RPadView.suppressHorizontalSwipeWobble(-6.5f, 0.9f, true)
        assertEquals(-6.5f, cleanX2, 0.001f)
        assertEquals(0f, cleanY2, 0.001f)

        // Sub-threshold noise must not explode to 4600; dominant X ignores tiny cross-axis Y
        assertEquals(0 to 0, com.example.overlay.RPadView.applyDeadzoneFloor(100, -250))
        val boostedHoriz = com.example.overlay.RPadView.applyDeadzoneFloor(14000, -800)
        assertTrue(boostedHoriz.first >= 4600)
        assertEquals(0, boostedHoriz.second)

        // Swiping strictly left-to-right near the top of RPadView must NOT snap vertical edgeRy UP/DOWN
        val context = ApplicationProvider.getApplicationContext<Context>()
        ControlLayoutManager.setRPadSensitivity(context, 1.0f)
        val wm = context.getSystemService(Context.WINDOW_SERVICE) as android.view.WindowManager
        val params = android.view.WindowManager.LayoutParams(400, 300)
        val pad = com.example.overlay.RPadView(context, wm, params)
        pad.layout(0, 0, 400, 300)
        pad.isEditMode = false

        val events = mutableListOf<Pair<Int, Int>>()
        pad.onRightStickDelta = { rx, ry -> events.add(rx to ry) }

        val down = MotionEvent.obtain(0L, 10L, MotionEvent.ACTION_DOWN, 120f, 12f, 0)
        pad.dispatchTouchEvent(down)
        down.recycle()

        val slop = MotionEvent.obtain(0L, 18L, MotionEvent.ACTION_MOVE, 130f, 11.4f, 0)
        pad.dispatchTouchEvent(slop)
        slop.recycle()

        val swipeHoriz = MotionEvent.obtain(0L, 34L, MotionEvent.ACTION_MOVE, 240f, 12.2f, 0)
        pad.dispatchTouchEvent(swipeHoriz)
        swipeHoriz.recycle()

        assertTrue("Expected horizontal stick events", events.any { it.first > 0 })
        assertTrue("Horizontal swipe near top edge must keep RY == 0 instead of jerking up/down", events.all { it.second == 0 })
    }

    @Test
    fun `controller anti recoil tab persists and low med high presets clear deadzone cleanly`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        ControlLayoutManager.setRecoilControllerTab(context, true)
        assertTrue(ControlLayoutManager.isRecoilControllerTab(context))
        ControlLayoutManager.setRecoilControllerTab(context, false)
        assertFalse(ControlLayoutManager.isRecoilControllerTab(context))

        val (offX, offY) = ControlLayoutManager.computeGamepadRecoilStick(0.0f, 0.0f, 1.0f)
        assertEquals(0, offX)
        assertEquals(0, offY)

        val (_, lowY) = ControlLayoutManager.computeGamepadRecoilStick(0.15f, 0f, 1.0f)
        val (_, medY) = ControlLayoutManager.computeGamepadRecoilStick(0.35f, 0f, 1.0f)
        val (_, highY) = ControlLayoutManager.computeGamepadRecoilStick(0.65f, 0f, 1.0f)
        assertTrue("Low preset ($lowY) must clear typical inner controller deadzones", lowY in 4500..6500)
        assertTrue("Med preset ($medY) must scale above Low ($lowY)", medY > lowY)
        assertTrue("High preset ($highY) must scale above Med ($medY)", highY > medY)
    }

    @Test
    fun `controller mode recoil suppresses mouse EV_REL while keeping gamepad recoil active`() {
        // Switching to Controller (Gamepad Aim Look ON) with BOTH recoil switches active must NEVER emit Mouse EV_REL
        val gpAimDecision = com.example.overlay.OverlayService.resolveRecoilChannels(
            canRun = true,
            recoilMaster = true,
            mouseToggleOn = true,
            gamepadToggleOn = true,
            isShooting = true,
            adsSatisfied = true,
            isMouseAimActive = false,
            isGamepadAimActive = true,
            isRPadActive = false,
            isGamepadRtDown = false,
            isGamepadLtDown = false,
            hasGamepadRightStickControl = false,
            preferControllerTab = false
        )
        assertFalse("Mouse anti-recoil must be blocked in Gamepad Aim Look mode", gpAimDecision.allowMouseRecoil)
        assertTrue("Gamepad anti-recoil must run in Gamepad Aim Look mode", gpAimDecision.allowGamepadRecoil)

        // Switching to Controller via R-Pad ON or RT down also blocks Mouse EV_REL
        val rPadDecision = com.example.overlay.OverlayService.resolveRecoilChannels(
            canRun = true,
            recoilMaster = true,
            mouseToggleOn = true,
            gamepadToggleOn = true,
            isShooting = true,
            adsSatisfied = true,
            isMouseAimActive = false,
            isGamepadAimActive = false,
            isRPadActive = true,
            isGamepadRtDown = true,
            isGamepadLtDown = false,
            hasGamepadRightStickControl = false,
            preferControllerTab = false
        )
        assertFalse("Mouse anti-recoil must be blocked in R-Pad controller mode", rPadDecision.allowMouseRecoil)
        assertTrue("Gamepad anti-recoil must run in R-Pad controller mode", rPadDecision.allowGamepadRecoil)

        // Pure KBM / Virtual Mouse Aim Look runs Mouse recoil and suppresses Gamepad recoil
        val mouseDecision = com.example.overlay.OverlayService.resolveRecoilChannels(
            canRun = true,
            recoilMaster = true,
            mouseToggleOn = true,
            gamepadToggleOn = true,
            isShooting = true,
            adsSatisfied = true,
            isMouseAimActive = true,
            isGamepadAimActive = false,
            isRPadActive = false,
            isGamepadRtDown = false,
            isGamepadLtDown = false,
            hasGamepadRightStickControl = false,
            preferControllerTab = false
        )
        assertTrue("Mouse anti-recoil runs in Virtual Mouse Aim Look mode", mouseDecision.allowMouseRecoil)
        assertFalse("Gamepad anti-recoil stays idle in Mouse mode", mouseDecision.allowGamepadRecoil)
    }

    @Test
    fun `shoot pass thru routes to gamepad right stick in controller modes and notifies release`() {
        assertTrue(
            com.example.overlay.OverlayService.shouldRoutePassThruToGamepad(
                isMouseAimActive = false,
                isGamepadAimActive = true,
                isRPadActive = false,
                isGamepadRtDown = false,
                isGamepadLtDown = false,
                hasGamepadRightStickControl = false
            )
        )
        assertTrue(
            com.example.overlay.OverlayService.shouldRoutePassThruToGamepad(
                isMouseAimActive = false,
                isGamepadAimActive = false,
                isRPadActive = true,
                isGamepadRtDown = false,
                isGamepadLtDown = false,
                hasGamepadRightStickControl = false
            )
        )
        assertTrue(
            com.example.overlay.OverlayService.shouldRoutePassThruToGamepad(
                isMouseAimActive = false,
                isGamepadAimActive = false,
                isRPadActive = false,
                isGamepadRtDown = true,
                isGamepadLtDown = false,
                hasGamepadRightStickControl = false
            )
        )
        assertFalse(
            com.example.overlay.OverlayService.shouldRoutePassThruToGamepad(
                isMouseAimActive = true,
                isGamepadAimActive = false,
                isRPadActive = false,
                isGamepadRtDown = false,
                isGamepadLtDown = false,
                hasGamepadRightStickControl = false
            )
        )

        val context = ApplicationProvider.getApplicationContext<Context>()
        val layout = ControlLayout(context)
        layout.setOverlayWindowMode(true)
        var deltaCount = 0
        var lastDx = 0f
        var endCount = 0
        layout.setWindowOverlayHost(object : ControlLayout.WindowOverlayHost {
            override fun getOverlayScreenWidth(): Int = 1920
            override fun getOverlayScreenHeight(): Int = 1080
            override fun attachControlWindow(view: android.view.View, x: Int, y: Int, width: Int, height: Int, visible: Boolean) {}
            override fun updateControlWindow(view: android.view.View, x: Int, y: Int, width: Int, height: Int, visible: Boolean) {}
            override fun detachControlWindow(view: android.view.View) {}
            override fun getControlWindowX(view: android.view.View): Int = 0
            override fun getControlWindowY(view: android.view.View): Int = 0
            override fun onPassThruAimDelta(dx: Float, dy: Float) {
                deltaCount++
                lastDx = dx
            }
            override fun onPassThruAimEnd() {
                endCount++
            }
        })

        val shootData = ControlData(
            "Shoot",
            intArrayOf(LwjglGlfwKeycode.GAMEPAD_RT, 0, 0, 0),
            "0.84 * \${screen_width}",
            "0.68 * \${screen_height}",
            88f,
            88f
        ).apply {
            passThruEnabled = true
        }
        val shootBtn = com.example.customcontrols.ControlButton(context, layout, shootData)
        shootBtn.layout(0, 0, 120, 120)

        val down = MotionEvent.obtain(0L, 10L, MotionEvent.ACTION_DOWN, 60f, 60f, 0)
        shootBtn.onTouchEvent(down)
        down.recycle()
        assertTrue("Pressing RT Shoot button must set isGamepadRtDown", com.example.input.InputBridge.isGamepadRtDown)

        // Move past 3px slop then drag right while still holding Shoot
        val slopMove = MotionEvent.obtain(0L, 18L, MotionEvent.ACTION_MOVE, 66f, 60f, 0)
        shootBtn.onTouchEvent(slopMove)
        slopMove.recycle()

        val aimMove = MotionEvent.obtain(0L, 32L, MotionEvent.ACTION_MOVE, 86f, 60f, 0)
        shootBtn.onTouchEvent(aimMove)
        aimMove.recycle()

        assertTrue("Holding Shoot and dragging must emit pass-thru aim deltas", deltaCount > 0 && lastDx > 0f)
        assertTrue("RT must remain held while dragging aim", com.example.input.InputBridge.isGamepadRtDown)

        // Two-finger / concurrent R-Pad aim while RT is held + recoil active merges cleanly without freezing camera
        val svc = com.example.input.ShizukuInputService()
        svc.setGamepadRecoilOffset(0, 4200)
        svc.injectGamepadSticks(0, 0, 16000, 0)
        assertEquals("Camera horizontal turn must remain responsive while shooting with recoil", 16000, svc.curGpRx)

        val up = MotionEvent.obtain(0L, 48L, MotionEvent.ACTION_UP, 86f, 60f, 0)
        shootBtn.onTouchEvent(up)
        up.recycle()

        assertFalse("Releasing Shoot must clear isGamepadRtDown", com.example.input.InputBridge.isGamepadRtDown)
        assertEquals("Releasing pass-thru drag must notify onPassThruAimEnd", 1, endCount)
    }

    @Test
    fun `mouse bind labels use Mouse Click MB1 and Right Click MB2 consistently`() {
        assertEquals("Mouse Click (MB1)", LwjglGlfwKeycode.getKeyName(LwjglGlfwKeycode.SPECIALBTN_MOUSEPRI))
        assertEquals("Right Click (MB2)", LwjglGlfwKeycode.getKeyName(LwjglGlfwKeycode.SPECIALBTN_MOUSESEC))
        assertEquals(
            "Mouse Click (MB1)",
            com.example.customcontrols.VisualBindPickerDialog.GamingMouseDiagramView.labelForMouseZone(
                LwjglGlfwKeycode.SPECIALBTN_MOUSEPRI
            )
        )
        assertEquals(
            "Right Click (MB2)",
            com.example.customcontrols.VisualBindPickerDialog.GamingMouseDiagramView.labelForMouseZone(
                LwjglGlfwKeycode.SPECIALBTN_MOUSESEC
            )
        )
    }

    @Test
    fun `switching from controller layout to kbm preset disables rpad and detects gamepad controls accurately`() {
        val context = ApplicationProvider.getApplicationContext<Context>()

        val controllerLayout = CustomControls().apply {
            rPad = CustomControls.RPadConfig().apply {
                enabled = true
                sensitivity = 1.1f
            }
            mControlDataList.add(
                ControlData("Fire", intArrayOf(LwjglGlfwKeycode.GAMEPAD_RT, 0, 0, 0), "0.8 * \${screen_width}", "0.6 * \${screen_height}", 64f, 64f)
            )
        }
        ControlLayoutManager.applyRPadFromControls(context, controllerLayout)
        assertTrue("Controller layout with R-Pad must enable R-Pad", ControlLayoutManager.isRPadEnabled(context))
        assertTrue(ControlLayoutManager.hasAnyGamepadControls(controllerLayout))

        val kbmPreset = ControlLayoutManager.createDefaultFpsPreset()
        ControlLayoutManager.applyRPadFromControls(context, kbmPreset)
        assertFalse("Switching to a KBM preset without R-Pad must disable R-Pad", ControlLayoutManager.isRPadEnabled(context))
        assertFalse("KBM preset must not be detected as a gamepad layout", ControlLayoutManager.hasAnyGamepadControls(kbmPreset))
    }

    @Test
    fun `mouse click and right click control buttons toggle InputBridge state and never wedge ShizukuInputService`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val layout = ControlLayout(context)
        layout.setOverlayWindowMode(true)
        layout.setWindowOverlayHost(object : ControlLayout.WindowOverlayHost {
            override fun getOverlayScreenWidth(): Int = 1920
            override fun getOverlayScreenHeight(): Int = 1080
            override fun attachControlWindow(view: android.view.View, x: Int, y: Int, width: Int, height: Int, visible: Boolean) {}
            override fun updateControlWindow(view: android.view.View, x: Int, y: Int, width: Int, height: Int, visible: Boolean) {}
            override fun detachControlWindow(view: android.view.View) {}
            override fun getControlWindowX(view: android.view.View): Int = 0
            override fun getControlWindowY(view: android.view.View): Int = 0
        })

        val lmbBtn = com.example.customcontrols.ControlButton(
            context,
            layout,
            ControlData("Mouse Click (MB1)", intArrayOf(LwjglGlfwKeycode.SPECIALBTN_MOUSEPRI, 0, 0, 0), "0.8 * \${screen_width}", "0.6 * \${screen_height}", 70f, 70f)
        )
        lmbBtn.layout(0, 0, 80, 80)

        val rmbBtn = com.example.customcontrols.ControlButton(
            context,
            layout,
            ControlData("Right Click (MB2)", intArrayOf(LwjglGlfwKeycode.SPECIALBTN_MOUSESEC, 0, 0, 0), "0.9 * \${screen_width}", "0.4 * \${screen_height}", 70f, 70f)
        )
        rmbBtn.layout(0, 0, 80, 80)

        val lDown = MotionEvent.obtain(0L, 10L, MotionEvent.ACTION_DOWN, 40f, 40f, 0)
        lmbBtn.onTouchEvent(lDown)
        lDown.recycle()
        assertTrue(com.example.input.InputBridge.isPrimaryMouseDown)

        val rDown = MotionEvent.obtain(0L, 12L, MotionEvent.ACTION_DOWN, 40f, 40f, 0)
        rmbBtn.onTouchEvent(rDown)
        rDown.recycle()
        assertTrue(com.example.input.InputBridge.isSecondaryMouseDown)

        val lUp = MotionEvent.obtain(0L, 30L, MotionEvent.ACTION_UP, 40f, 40f, 0)
        lmbBtn.onTouchEvent(lUp)
        lUp.recycle()
        val rUp = MotionEvent.obtain(0L, 32L, MotionEvent.ACTION_UP, 40f, 40f, 0)
        rmbBtn.onTouchEvent(rUp)
        rUp.recycle()
        assertFalse(com.example.input.InputBridge.isPrimaryMouseDown)
        assertFalse(com.example.input.InputBridge.isSecondaryMouseDown)

        val svc = com.example.input.ShizukuInputService()
        svc.injectMouseButton(MotionEvent.BUTTON_PRIMARY, true)
        assertEquals("Unavailable uinput must not wedge mouseButtonState bitmask", 0, svc.mouseButtonState)
    }
}



