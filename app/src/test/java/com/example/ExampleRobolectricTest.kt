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
        assertEquals("Swift KeyM 1.0.9-fixed • Created by St3rlight • Team StarDevs", context.getString(R.string.app_credits))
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
    fun `ai aim assist preferences clamp strength fov radius opacity and toggles`() {
        val context = ApplicationProvider.getApplicationContext<Context>()

        ControlLayoutManager.setAiAimEnabled(context, true)
        assertTrue(ControlLayoutManager.isAiAimEnabled(context))
        ControlLayoutManager.setAiAimEnabled(context, false)
        assertFalse(ControlLayoutManager.isAiAimEnabled(context))

        // Strength Levels: Low 0.5, Med 1.0, High 5.0 (clamped 0.5..5.0)
        ControlLayoutManager.setAiAimStrength(context, 0.2f)
        assertEquals(0.5f, ControlLayoutManager.getAiAimStrength(context), 0.01f)
        ControlLayoutManager.setAiAimStrength(context, 1.0f)
        assertEquals(1.0f, ControlLayoutManager.getAiAimStrength(context), 0.01f)
        ControlLayoutManager.setAiAimStrength(context, 9.5f)
        assertEquals(5.0f, ControlLayoutManager.getAiAimStrength(context), 0.01f)

        ControlLayoutManager.setAiTeamFilterEnabled(context, false)
        assertFalse(ControlLayoutManager.isAiTeamFilterEnabled(context))
        ControlLayoutManager.setAiTeamFilterEnabled(context, true)
        assertTrue(ControlLayoutManager.isAiTeamFilterEnabled(context))

        // FOV Circle 1 to 250 px clamping, visibility, and opacity (0=visible, 1=invisible)
        ControlLayoutManager.setAiFovRadiusPx(context, 200f)
        assertEquals(200f, ControlLayoutManager.getAiFovRadiusPx(context), 0.01f)
        ControlLayoutManager.setAiFovRadiusPx(context, 0.5f)
        assertEquals(1.0f, ControlLayoutManager.getAiFovRadiusPx(context), 0.01f)
        ControlLayoutManager.setAiFovRadiusPx(context, 350f)
        assertEquals(250.0f, ControlLayoutManager.getAiFovRadiusPx(context), 0.01f)
        ControlLayoutManager.setAiFovCircleVisible(context, false)
        assertFalse(ControlLayoutManager.isAiFovCircleVisible(context))
        ControlLayoutManager.setAiFovCircleVisible(context, true)
        assertTrue(ControlLayoutManager.isAiFovCircleVisible(context))

        ControlLayoutManager.setAiFovOpacity(context, -0.5f)
        assertEquals(0.0f, ControlLayoutManager.getAiFovOpacity(context), 0.01f)
        ControlLayoutManager.setAiFovOpacity(context, 1.5f)
        assertEquals(1.0f, ControlLayoutManager.getAiFovOpacity(context), 0.01f)
    }

    @Test
    fun `ai vision analyzer tracks person inside fov circle gates on projection and skips teammates`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        ControlLayoutManager.setAiAimEnabled(context, true)
        ControlLayoutManager.setAiAimStrength(context, 2.5f)
        ControlLayoutManager.setAiFovRadiusPx(context, 65f)
        ControlLayoutManager.setAiTeamFilterEnabled(context, true)
        com.example.vision.AiVisionTerminalBus.clearLogs()

        val w = 320
        val h = 180
        fun fillRect(bmp: android.graphics.Bitmap, l: Int, t: Int, r: Int, b: Int, color: Int) {
            for (py in t until b) {
                for (px in l until r) {
                    bmp.setPixel(px, py, color)
                }
            }
        }
        val personColor = android.graphics.Color.rgb(210, 210, 210)
        // 1. Person silhouette strictly INSIDE FOV circle right of center -> gated OFF until projection is active
        val personBmp = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888)
        personBmp.eraseColor(android.graphics.Color.BLACK)
        // Center is (160, 90). Draw vertical person silhouette at x=176..190, y=72..108
        fillRect(personBmp, 176, 72, 190, 108, personColor)

        var blockedSteer = 0
        val analyzerGated = com.example.vision.AiAimVisionAnalyzer(context) { _, _ -> blockedSteer++ }
        com.example.vision.AiVisionTerminalBus.setScreenVisionActive(false)
        org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofMillis(50))
        analyzerGated.processBitmap(personBmp)
        assertEquals("Should not steer when Projection is OFFLINE", 0, blockedSteer)

        // Now mark Projection ONLINE -> MUST track & steer right (+dx)
        var steeredDx = 0f
        var steerCount = 0
        val analyzerEnemy = com.example.vision.AiAimVisionAnalyzer(context) { dx, _ ->
            steeredDx += dx
            steerCount++
        }
        com.example.vision.AiVisionTerminalBus.setScreenVisionActive(true)
        org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofMillis(50))
        analyzerEnemy.processBitmap(personBmp)
        personBmp.recycle()

        assertTrue("Expected steering toward person silhouette inside FOV circle", steerCount == 1 && steeredDx > 0.2f)
        assertTrue(com.example.vision.AiVisionTerminalBus.activeTarget.value?.isTracking == true)

        // 2. Person surrounded by Cyan/Blue squad teammate guide -> MUST skip & NOT steer
        val teamBmp = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888)
        teamBmp.eraseColor(android.graphics.Color.BLACK)
        val cyanColor = android.graphics.Color.rgb(20, 195, 245)
        fillRect(teamBmp, 176, 72, 190, 108, personColor)
        fillRect(teamBmp, 168, 62, 196, 71, cyanColor)

        var teamSteerCount = 0
        val analyzerTeam = com.example.vision.AiAimVisionAnalyzer(context) { _, _ ->
            teamSteerCount++
        }
        org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofMillis(50))
        analyzerTeam.processBitmap(teamBmp)
        teamBmp.recycle()

        assertEquals(0, teamSteerCount)
        assertTrue((com.example.vision.AiVisionTerminalBus.activeTarget.value?.teammatesSkipped ?: 0) >= 1)

        // 3. Target far OUTSIDE FOV circle (x=30..50, y=20..50) -> MUST NOT steer
        val farBmp = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888)
        farBmp.eraseColor(android.graphics.Color.BLACK)
        fillRect(farBmp, 30, 20, 50, 50, personColor)

        var farSteerCount = 0
        val analyzerFar = com.example.vision.AiAimVisionAnalyzer(context) { _, _ ->
            farSteerCount++
        }
        org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofMillis(50))
        analyzerFar.processBitmap(farBmp)
        farBmp.recycle()

        assertEquals(0, farSteerCount)
        assertFalse(com.example.vision.AiVisionTerminalBus.activeTarget.value?.isTracking == true)
        com.example.vision.AiVisionTerminalBus.setScreenVisionActive(false)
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
    fun `ai vision tracks humanoid silhouette in multi-tone scene with bright wall dark gun and white reticle`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        ControlLayoutManager.setAiAimEnabled(context, true)
        ControlLayoutManager.setAiAimStrength(context, 5.0f)
        ControlLayoutManager.setAiFovRadiusPx(context, 120f)
        ControlLayoutManager.setAiTeamFilterEnabled(context, true)
        com.example.vision.AiVisionTerminalBus.clearLogs()
        com.example.vision.AiVisionTerminalBus.setScreenVisionActive(true)

        val w = 320
        val h = 180
        val scene = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888)
        for (y in 0 until h) {
            val rowColor = when {
                y < 65 -> android.graphics.Color.rgb(185, 185, 185) // Bright overhead wall
                y < 126 -> android.graphics.Color.rgb(118, 118, 118) // Mid corridor lane
                else -> android.graphics.Color.rgb(22, 22, 22) // Dark player gun/optic on bottom
            }
            for (x in 0 until w) {
                scene.setPixel(x, y, rowColor)
            }
        }
        // Draw centered pure-white reticle at (160, 90)
        for (d in -5..5) {
            scene.setPixel(160 + d, 90, android.graphics.Color.WHITE)
            scene.setPixel(160, 90 + d, android.graphics.Color.WHITE)
        }
        // Draw humanoid target dummy right of center inside FOV at x=182..196, y=68..112
        for (y in 68 until 112) {
            for (x in 182 until 196) {
                scene.setPixel(x, y, android.graphics.Color.rgb(42, 42, 42))
            }
        }

        var steeredDx = 0f
        var steerHits = 0
        val analyzer = com.example.vision.AiAimVisionAnalyzer(context) { dx, _ ->
            steeredDx += dx
            steerHits++
        }
        org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofMillis(50))
        analyzer.processBitmap(scene)
        scene.recycle()

        assertTrue("Expected real tracking in multi-tone scene (dx=$steeredDx)", steerHits == 1 && steeredDx > 1.0f)
        assertTrue(com.example.vision.AiVisionTerminalBus.activeTarget.value?.isTracking == true)
        com.example.vision.AiVisionTerminalBus.setScreenVisionActive(false)
    }

    @Test
    fun `ai vision tracks close wide player filling most of fov and picks closest target among multiple players`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        ControlLayoutManager.setAiAimEnabled(context, true)
        ControlLayoutManager.setAiAimStrength(context, 2.5f)
        ControlLayoutManager.setAiFovRadiusPx(context, 120f)
        ControlLayoutManager.setAiTeamFilterEnabled(context, true)
        com.example.vision.AiVisionTerminalBus.clearLogs()
        com.example.vision.AiVisionTerminalBus.setScreenVisionActive(true)

        val w = 320
        val h = 180
        // 1. Close/wide player spanning ~65% of FOV width inside centered corridor (center=(160,90))
        val closeBmp = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888)
        closeBmp.eraseColor(android.graphics.Color.rgb(165, 165, 165))
        // Wide dark armored soldier offset slightly right (+28px) covering x=130..246, y=35..145
        for (y in 35 until 145) {
            for (x in 130 until 246) {
                closeBmp.setPixel(x, y, android.graphics.Color.rgb(45, 52, 42))
            }
        }

        var closeDx = 0f
        var closeHits = 0
        val closeAnalyzer = com.example.vision.AiAimVisionAnalyzer(context) { dx, _ ->
            closeDx += dx
            closeHits++
        }
        org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofMillis(50))
        closeAnalyzer.processBitmap(closeBmp)
        closeBmp.recycle()

        assertTrue("Expected wide close player inside FOV to be tracked (hits=$closeHits, dx=$closeDx)", closeHits == 1 && closeDx > 0.5f)

        // 2. Two enemies inside 120px FOV: smaller enemy CLOSER on left (x=138..148 -> dx=-17), bigger enemy FARTHER on right (x=222..246 -> dx=+74)
        val dualBmp = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888)
        dualBmp.eraseColor(android.graphics.Color.rgb(30, 30, 30))
        // Closer enemy on LEFT
        for (y in 76 until 104) {
            for (x in 138 until 148) {
                dualBmp.setPixel(x, y, android.graphics.Color.rgb(215, 215, 215))
            }
        }
        // Farther larger enemy on RIGHT
        for (y in 52 until 128) {
            for (x in 222 until 246) {
                dualBmp.setPixel(x, y, android.graphics.Color.rgb(215, 215, 215))
            }
        }

        var chosenDx = 0f
        var dualHits = 0
        val dualAnalyzer = com.example.vision.AiAimVisionAnalyzer(context) { dx, _ ->
            chosenDx += dx
            dualHits++
        }
        org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofMillis(50))
        dualAnalyzer.processBitmap(dualBmp)
        dualBmp.recycle()

        assertTrue("Expected AI to pick CLOSER enemy on the left (hits=$dualHits, dx=$chosenDx)", dualHits == 1 && chosenDx < -0.5f)
        com.example.vision.AiVisionTerminalBus.setScreenVisionActive(false)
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

        // Check PointerCapture state + terminal log emission
        com.example.vision.AiVisionTerminalBus.clearLogs()
        com.example.input.InputBridge.injectPointerCapture(true)
        assertTrue(com.example.input.InputBridge.isPointerCaptureActive)
        assertTrue(
            "Expected POINTER-CAPTURE log entry on status change",
            com.example.vision.AiVisionTerminalBus.terminalLogs.value.any { it.contains("POINTER-CAPTURE") }
        )
        com.example.input.InputBridge.injectPointerCapture(false)
        assertFalse(com.example.input.InputBridge.isPointerCaptureActive)
    }

    @Test
    fun `mlkit object detection proximity selection picks closest object inside fov circle`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val analyzer = com.example.vision.AiAimVisionAnalyzer(context) { _, _ -> }

        val closerObj = com.google.mlkit.vision.objects.DetectedObject(
            android.graphics.Rect(136, 72, 152, 110),
            1,
            listOf(com.google.mlkit.vision.objects.DetectedObject.Label("Person", 0.91f, 0))
        )
        val fartherObj = com.google.mlkit.vision.objects.DetectedObject(
            android.graphics.Rect(210, 62, 236, 122),
            2,
            listOf(com.google.mlkit.vision.objects.DetectedObject.Label("Person", 0.95f, 0))
        )
        val outsideFovObj = com.google.mlkit.vision.objects.DetectedObject(
            android.graphics.Rect(10, 10, 32, 48),
            3,
            listOf(com.google.mlkit.vision.objects.DetectedObject.Label("Person", 0.99f, 0))
        )

        val selected = analyzer.selectClosestObjectsInFov(
            objects = listOf(outsideFovObj, fartherObj, closerObj),
            cropLeft = 0,
            cropTop = 0,
            cropW = 320,
            cropH = 180,
            mapScaleX = 1.0f,
            mapScaleY = 1.0f,
            centerX = 160f,
            centerY = 90f,
            fovRadiusScaled = 90f,
            sourceWidth = 320,
            sourceHeight = 180,
            teamFilterEnabled = false
        )

        assertEquals("Outside-FOV object must be excluded", 2, selected.size)
        assertEquals("Closest object inside FOV must be ranked first", 144f, selected.first().x, 1.0f)
        assertTrue(selected[0].distToCrosshair < selected[1].distToCrosshair)
    }

    @Test
    fun `max target distance filter excludes distant objects based on bounding height and depth`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val analyzer = com.example.vision.AiAimVisionAnalyzer(context) { _, _ -> }

        // Close object (large bounding box height = 40px) -> distance ~10m
        val closeObj = com.google.mlkit.vision.objects.DetectedObject(
            android.graphics.Rect(140, 70, 160, 110),
            1,
            listOf(com.google.mlkit.vision.objects.DetectedObject.Label("Person", 0.90f, 0))
        )
        // Far object (tiny bounding box height = 8px) -> distance > 80m
        val farObj = com.google.mlkit.vision.objects.DetectedObject(
            android.graphics.Rect(155, 86, 165, 94),
            2,
            listOf(com.google.mlkit.vision.objects.DetectedObject.Label("Person", 0.90f, 0))
        )

        val selectedStrict = analyzer.selectClosestObjectsInFov(
            objects = listOf(closeObj, farObj),
            cropLeft = 0,
            cropTop = 0,
            cropW = 320,
            cropH = 180,
            mapScaleX = 1.0f,
            mapScaleY = 1.0f,
            centerX = 160f,
            centerY = 90f,
            fovRadiusScaled = 80f,
            sourceWidth = 320,
            sourceHeight = 180,
            teamFilterEnabled = false,
            maxTargetDistanceMeters = 30 // Exclude farObj
        )

        assertEquals("Far object exceeding 30m distance threshold must be excluded", 1, selectedStrict.size)
        assertEquals(150f, selectedStrict.first().x, 1.0f)
    }

    @Test
    fun `screen calibration settings round trip scale and offset correctly`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertFalse(ControlLayoutManager.isScreenCalibrated(context))
        assertEquals(1.0f, ControlLayoutManager.getCalibrationScaleX(context), 0.01f)
        assertEquals(0.0f, ControlLayoutManager.getCalibrationOffsetX(context), 0.01f)

        ControlLayoutManager.saveScreenCalibration(
            context,
            scaleX = 1.25f,
            scaleY = 1.15f,
            offX = 14f,
            offY = -8f
        )
        assertTrue(ControlLayoutManager.isScreenCalibrated(context))
        assertEquals(1.25f, ControlLayoutManager.getCalibrationScaleX(context), 0.01f)
        assertEquals(1.15f, ControlLayoutManager.getCalibrationScaleY(context), 0.01f)
        assertEquals(14f, ControlLayoutManager.getCalibrationOffsetX(context), 0.01f)
        assertEquals(-8f, ControlLayoutManager.getCalibrationOffsetY(context), 0.01f)

        ControlLayoutManager.resetScreenCalibration(context)
        assertFalse(ControlLayoutManager.isScreenCalibrated(context))
        assertEquals(1.0f, ControlLayoutManager.getCalibrationScaleX(context), 0.01f)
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
    fun `screen assist service computeTargetCaptureSize switches cleanly between portrait and landscape`() {
        val portrait = com.example.vision.ScreenAssistService.computeTargetCaptureSize(1080, 2400)
        assertEquals(432, portrait.first)
        assertEquals(960, portrait.second)

        val landscape = com.example.vision.ScreenAssistService.computeTargetCaptureSize(2400, 1080)
        assertEquals(960, landscape.first)
        assertEquals(432, landscape.second)
        assertTrue(landscape.first > landscape.second)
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
    fun `ai vision produces zero phantom mouse steering on empty background hud lines green lock dot and non-human objects`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        ControlLayoutManager.setAiAimEnabled(context, true)
        ControlLayoutManager.setAiAimStrength(context, 5.0f)
        ControlLayoutManager.setAiFovRadiusPx(context, 120f)
        ControlLayoutManager.setAiTeamFilterEnabled(context, true)
        com.example.vision.AiVisionTerminalBus.clearLogs()
        com.example.vision.AiVisionTerminalBus.setScreenVisionActive(true)

        val w = 320
        val h = 180
        val emptyScene = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888)
        for (y in 0 until h) {
            for (x in 0 until w) {
                // Subtle natural sky/wall shading + thin 2px menu border
                val base = if (y < 90) 110 + (x % 8) else 98 + (x % 6)
                emptyScene.setPixel(x, y, android.graphics.Color.rgb(base, base, base))
            }
        }
        // Thin 2px HUD outline inside FOV + #69F0AE self-overlay lock dot (should both be ignored!)
        for (x in 135..185) {
            emptyScene.setPixel(x, 70, android.graphics.Color.rgb(185, 185, 185))
            emptyScene.setPixel(x, 110, android.graphics.Color.rgb(185, 185, 185))
        }
        for (dy in -4..4) {
            for (dx in -4..4) {
                emptyScene.setPixel(175 + dx, 84 + dy, android.graphics.Color.rgb(105, 240, 174))
            }
        }

        var phantomHits = 0
        val analyzer = com.example.vision.AiAimVisionAnalyzer(context) { _, _ ->
            phantomHits++
        }
        org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofMillis(50))
        analyzer.processBitmap(emptyScene)
        org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofMillis(50))
        analyzer.processBitmap(emptyScene)
        emptyScene.recycle()

        assertEquals("Empty scene with HUD outlines and green overlay must not steer cursor", 0, phantomHits)
        assertFalse(com.example.vision.AiVisionTerminalBus.isTracking.value)

        // Ensure non-human ML Kit categories like "Home good" and "Place" are rejected inside FOV
        val homeProp = com.google.mlkit.vision.objects.DetectedObject(
            android.graphics.Rect(145, 70, 175, 110),
            10,
            listOf(com.google.mlkit.vision.objects.DetectedObject.Label("Home good", 0.92f, 0))
        )
        val plantProp = com.google.mlkit.vision.objects.DetectedObject(
            android.graphics.Rect(140, 75, 165, 105),
            11,
            listOf(com.google.mlkit.vision.objects.DetectedObject.Label("Plant", 0.88f, 0))
        )
        val filtered = analyzer.selectClosestObjectsInFov(
            objects = listOf(homeProp, plantProp),
            cropLeft = 0,
            cropTop = 0,
            cropW = 320,
            cropH = 180,
            mapScaleX = 1.0f,
            mapScaleY = 1.0f,
            centerX = 160f,
            centerY = 90f,
            fovRadiusScaled = 90f,
            sourceWidth = 320,
            sourceHeight = 180,
            teamFilterEnabled = false
        )
        assertTrue("Non-human scenery categories must be ignored", filtered.isEmpty())
        com.example.vision.AiVisionTerminalBus.setScreenVisionActive(false)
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
    fun `pro controller and gamepad anti recoil preferences persist and clamp properly`() {
        val context = ApplicationProvider.getApplicationContext<Context>()

        ControlLayoutManager.setGpRecoilMult(context, 1.5f)
        assertEquals(1.5f, ControlLayoutManager.getGpRecoilMult(context), 0.01f)

        ControlLayoutManager.setGpAntiDeadzone(context, 0.12f)
        assertEquals(0.12f, ControlLayoutManager.getGpAntiDeadzone(context), 0.01f)

        ControlLayoutManager.setGpResponseCurve(context, 2)
        assertEquals(2, ControlLayoutManager.getGpResponseCurve(context))

        ControlLayoutManager.setGpHairTriggerEnabled(context, true)
        assertTrue(ControlLayoutManager.isGpHairTriggerEnabled(context))

        ControlLayoutManager.setGpTurboRtEnabled(context, true)
        assertTrue(ControlLayoutManager.isGpTurboRtEnabled(context))

        ControlLayoutManager.setGpTurboCps(context, 12)
        assertEquals(12, ControlLayoutManager.getGpTurboCps(context))

        ControlLayoutManager.setGpAdsMicroStrafeEnabled(context, true)
        assertTrue(ControlLayoutManager.isGpAdsMicroStrafeEnabled(context))

        ControlLayoutManager.setGpCombatFireMode(context, 1)
        assertEquals(1, ControlLayoutManager.getGpCombatFireMode(context))

        ControlLayoutManager.setGpDualStageWalkEnabled(context, true)
        assertTrue(ControlLayoutManager.isGpDualStageWalkEnabled(context))

        ControlLayoutManager.setGpButtonLayout(context, 1)
        assertEquals(1, ControlLayoutManager.getGpButtonLayout(context))

        ControlLayoutManager.setGpRumbleFeedbackEnabled(context, false)
        assertFalse(ControlLayoutManager.isGpRumbleFeedbackEnabled(context))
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
}



