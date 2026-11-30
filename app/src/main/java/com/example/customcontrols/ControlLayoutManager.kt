package com.example.customcontrols

import android.content.Context
import android.net.Uri
import com.example.input.LwjglGlfwKeycode
import java.io.File

data class LayoutProfileInfo(
    val fileName: String,
    val displayName: String,
    val gameName: String,
    val buttonCount: Int,
    val joystickCount: Int,
    val drawerCount: Int
)

/**
 * Manages Swift KeyM .json game presets inside .../files/controlmap/,
 * custom button PNG icons, built-in game presets, global opacity, touch ripple, and aim sensitivity.
 */
object ControlLayoutManager {

    private const val PREFS_NAME = "swift_keym_prefs"
    private const val KEY_ACTIVE_LAYOUT = "active_layout"
    private const val KEY_AIM_SENSITIVITY = "aim_sensitivity"
    private const val KEY_AIM_VERT_DAMPENING = "aim_vert_dampening"
    private const val KEY_AIM_SPEED_ACCEL_ENABLED = "aim_speed_accel_enabled"
    private const val KEY_AIM_SPEED_ACCEL_MULTIPLIER = "aim_speed_accel_multiplier"
    private const val KEY_AIM_ANTI_RECOIL = "aim_anti_recoil"
    private const val KEY_AIM_ANTI_RECOIL_Y = "aim_anti_recoil_y"
    private const val KEY_AIM_ANTI_RECOIL_X = "aim_anti_recoil_x"
    private const val KEY_AIM_INITIAL_KICK_BOOST = "aim_initial_kick_boost"
    private const val KEY_AIM_STICKY_SLOWDOWN = "aim_sticky_slowdown"
    private const val KEY_AIM_ADS_MULTIPLIER = "aim_ads_multiplier"
    private const val KEY_GLOBAL_OPACITY = "global_opacity"
    private const val KEY_TOUCH_RIPPLE = "touch_ripple_enabled"
    private const val KEY_GYRO_ENABLED = "gyro_enabled"
    private const val KEY_GYRO_MODE = "gyro_mode"
    private const val KEY_GYRO_SENS_X = "gyro_sens_x"
    private const val KEY_GYRO_SENS_Y = "gyro_sens_y"
    private const val KEY_GYRO_INVERT_X = "gyro_invert_x"
    private const val KEY_GYRO_INVERT_Y = "gyro_invert_y"
    private const val KEY_GYRO_SMOOTHING = "gyro_smoothing"
    private const val KEY_CROSSHAIR_ENABLED = "crosshair_enabled"
    private const val KEY_CROSSHAIR_STYLE = "crosshair_style"
    private const val KEY_HAPTIC_ENABLED = "haptic_enabled"
    private const val KEY_AUTO_PAUSE_AIM_ON_MENU = "auto_pause_aim_on_menu"
    private const val KEY_LOCK_POSITIONS = "lock_positions"
    private const val KEY_AUTO_LOAD_LAST = "auto_load_last_preset"
    private const val KEY_LAST_CHANGELOG_VERSION = "last_seen_changelog_version"
    private const val KEY_KEYBOARD_POS_X = "floating_keyboard_pos_x"
    private const val KEY_KEYBOARD_POS_Y = "floating_keyboard_pos_y"
    private const val KEY_AIM_SENS_X = "aim_sens_x"
    private const val KEY_AIM_SENS_Y = "aim_sens_y"
    private const val KEY_AIM_INERTIA = "aim_inertia"
    private const val KEY_AIM_ADS_RAMP_MS = "aim_ads_ramp_ms"
    private const val KEY_AIM_ZOOM_LEVEL = "aim_zoom_level"
    private const val KEY_AIM_EDGE_GUARD_DP = "aim_edge_guard_dp"
    private const val KEY_SNAP_TO_GRID = "snap_to_grid_enabled"
    private const val KEY_AUTO_HIDE_OUTSIDE_GAME = "auto_hide_outside_game"
    private const val KEY_LIVE_HUD_PILL = "live_hud_pill_enabled"
    private const val KEY_ACTIVE_RECOIL_SLOT = "active_recoil_slot"
    private const val KEY_RECOIL_ADS_ONLY = "recoil_ads_only"
    private const val KEY_SAVED_MACROS_JSON = "saved_macros_json"
    private const val KEY_GAME_LINKS_JSON = "game_links_json"
    private const val KEY_AI_AIM_ENABLED = "ai_aim_assist_enabled"
    private const val KEY_AI_AIM_STRENGTH = "ai_aim_assist_strength"
    private const val KEY_AI_TEAM_FILTER = "ai_aim_team_filter_enabled"
    private const val KEY_AI_FOV_RADIUS_PX = "ai_fov_radius_px"
    private const val KEY_AI_FOV_CIRCLE_VISIBLE = "ai_fov_circle_visible"
    private const val KEY_AI_FOV_OPACITY = "ai_fov_opacity"
    private const val KEY_AI_MAX_DISTANCE_M = "ai_max_target_distance_m"
    private const val KEY_AI_SMOOTHING_FACTOR = "ai_aim_smoothing_factor"
    private const val KEY_CALIBRATION_SCALE_X = "screen_calibration_scale_x"
    private const val KEY_CALIBRATION_SCALE_Y = "screen_calibration_scale_y"
    private const val KEY_CALIBRATION_OFFSET_X = "screen_calibration_offset_x"
    private const val KEY_CALIBRATION_OFFSET_Y = "screen_calibration_offset_y"
    private const val KEY_SCREEN_CALIBRATED = "screen_is_calibrated"
    private const val KEY_VIRTUAL_MOUSE_PAD_ENABLED = "virtual_mouse_pad_enabled"
    private const val KEY_VIRTUAL_MOUSE_PAD_SENS_X = "virtual_mouse_pad_sens_x"
    private const val KEY_VIRTUAL_MOUSE_PAD_SENS_Y = "virtual_mouse_pad_sens_y"
    private const val KEY_VIRTUAL_MOUSE_PAD_SMOOTHING = "virtual_mouse_pad_smoothing"
    private const val KEY_VIRTUAL_MOUSE_PAD_POS_X = "virtual_mouse_pad_pos_x"
    private const val KEY_VIRTUAL_MOUSE_PAD_POS_Y = "virtual_mouse_pad_pos_y"
    private const val KEY_VIRTUAL_MOUSE_PAD_TAP_CLICK = "virtual_mouse_pad_tap_click"
    private const val KEY_GAMEPAD_AIM_ENABLED = "gamepad_aim_look_enabled"
    private const val KEY_RPAD_ENABLED = "r_pad_enabled"
    private const val KEY_RPAD_SENSITIVITY = "r_pad_sensitivity"
    private const val KEY_RPAD_X_PCT = "r_pad_x_pct"
    private const val KEY_RPAD_Y_PCT = "r_pad_y_pct"
    private const val KEY_RPAD_W_DP = "r_pad_w_dp"
    private const val KEY_RPAD_H_DP = "r_pad_h_dp"
    private const val KEY_GP_RECOIL_MULT = "gp_recoil_multiplier"
    private const val KEY_GP_ANTI_DEADZONE = "gp_anti_deadzone"
    private const val KEY_GP_RESPONSE_CURVE = "gp_response_curve"
    private const val KEY_GP_HAIR_TRIGGER = "gp_hair_trigger_enabled"
    private const val KEY_GP_TURBO_RT = "gp_turbo_rt_enabled"
    private const val KEY_GP_TURBO_CPS = "gp_turbo_cps"
    private const val KEY_GP_ADS_MICRO_STRAFE = "gp_ads_micro_strafe_enabled"
    private const val KEY_GP_COMBAT_FIRE_MODE = "gp_combat_fire_mode"
    private const val KEY_GP_DUAL_STAGE_WALK = "gp_dual_stage_walk_enabled"
    private const val KEY_GP_BUTTON_LAYOUT = "gp_button_layout"
    private const val KEY_GP_RUMBLE_FEEDBACK = "gp_rumble_feedback_enabled"
    private const val DIR_CONTROLMAP = "controlmap"
    private const val DIR_ICONS = "control_icons"

    const val DEFAULT_FPS_FILE = "warzone_fps.json"
    const val DEFAULT_MINECRAFT_FILE = "minecraft_java.json"
    const val DEFAULT_ACTION_FILE = "tactical_action.json"
    const val DEFAULT_ARENA_FILE = "arena_shooter.json"
    const val DEFAULT_MOBA_FILE = "moba_arpg.json"
    const val DEFAULT_BLANK_FILE = "blank_canvas.json"

    fun getControlMapDir(context: Context): File {
        val extRoot = context.getExternalFilesDir(null)
        val dir = File(extRoot ?: context.filesDir, DIR_CONTROLMAP)
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun getIconsDir(context: Context): File {
        val dir = File(context.filesDir, DIR_ICONS)
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun copyPickedImageToIcons(context: Context, uri: Uri): String? {
        return try {
            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return null
            if (bytes.isEmpty()) return null

            val boundsOpts = android.graphics.BitmapFactory.Options().apply {
                inJustDecodeBounds = true
            }
            android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, boundsOpts)
            val srcW = boundsOpts.outWidth
            val srcH = boundsOpts.outHeight
            if (srcW <= 0 || srcH <= 0) return null

            val maxDim = 192
            var sampleSize = 1
            while ((srcW / sampleSize) > maxDim * 2 || (srcH / sampleSize) > maxDim * 2) {
                sampleSize *= 2
            }

            val decodeOpts = android.graphics.BitmapFactory.Options().apply {
                inSampleSize = sampleSize
            }
            var bmp = android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts) ?: return null
            if (bmp.width > maxDim || bmp.height > maxDim) {
                val scale = minOf(maxDim.toFloat() / bmp.width, maxDim.toFloat() / bmp.height)
                val targetW = (bmp.width * scale).toInt().coerceAtLeast(1)
                val targetH = (bmp.height * scale).toInt().coerceAtLeast(1)
                val scaled = android.graphics.Bitmap.createScaledBitmap(bmp, targetW, targetH, true)
                if (scaled !== bmp) {
                    bmp.recycle()
                    bmp = scaled
                }
            }

            val outFile = File(getIconsDir(context), "icon_${System.currentTimeMillis()}.png")
            outFile.outputStream().use { output ->
                bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 90, output)
            }
            bmp.recycle()
            if (outFile.exists() && outFile.length() > 0L) outFile.absolutePath else null
        } catch (_: Throwable) {
            null
        }
    }

    fun ensureDefaultLayouts(context: Context) {
        val dir = getControlMapDir(context)
        val defaultPresets = mapOf(
            DEFAULT_FPS_FILE to createDefaultFpsPreset(),
            DEFAULT_MINECRAFT_FILE to createMinecraftJavaPreset(),
            DEFAULT_ACTION_FILE to createDefaultActionPreset(),
            DEFAULT_ARENA_FILE to createArenaShooterPreset(),
            DEFAULT_MOBA_FILE to createMobaArpgPreset(),
            DEFAULT_BLANK_FILE to createBlankCanvasPreset(),
            "cmn_brub.json" to createDefaultFpsPreset().apply { gameName = "CMN BRUB" },
            "warzone_mobile.json" to createDefaultFpsPreset().apply { gameName = "Warzone Mobile" },
            "codm.json" to createDefaultFpsPreset().apply { gameName = "Call of Duty Mobile" },
            "pubg_mobile.json" to createDefaultFpsPreset().apply { gameName = "PUBG Mobile" },
            "free_fire.json" to createDefaultFpsPreset().apply { gameName = "Free Fire" },
            "apex_legends.json" to createDefaultFpsPreset().apply { gameName = "Apex Legends Mobile" },
            "fortnite.json" to createDefaultFpsPreset().apply { gameName = "Fortnite Mobile" },
            "standoff2.json" to createDefaultFpsPreset().apply { gameName = "Standoff 2" },
            "arena_breakout.json" to createDefaultFpsPreset().apply { gameName = "Arena Breakout" },
            "blood_strike.json" to createDefaultFpsPreset().apply { gameName = "Blood Strike" },
            "genshin_impact.json" to createMobaArpgPreset().apply { gameName = "Genshin Impact" },
            "roblox.json" to createDefaultActionPreset().apply { gameName = "Roblox" },
            "critical_ops.json" to createDefaultFpsPreset().apply { gameName = "Critical Ops" },
            "modern_combat.json" to createDefaultFpsPreset().apply { gameName = "Modern Combat 5" },
            "t3_arena.json" to createDefaultFpsPreset().apply { gameName = "T3 Arena" },
            "rainbow_six.json" to createDefaultFpsPreset().apply { gameName = "Rainbow Six Mobile" },
            "battlefield.json" to createDefaultFpsPreset().apply { gameName = "Battlefield Mobile" }
        )
        for ((fileName, preset) in defaultPresets) {
            val file = File(dir, fileName)
            if (!file.exists()) {
                preset.save(file)
            }
        }
    }

    fun listLayouts(context: Context): List<LayoutProfileInfo> {
        ensureDefaultLayouts(context)
        val files = getControlMapDir(context).listFiles { f -> f.isFile && f.name.endsWith(".json") }
            ?.sortedBy { it.name.lowercase() }
            ?: emptyList()

        return files.mapNotNull { file ->
            try {
                val parsed = CustomControls.load(file)
                val inferredGame = parsed.gameName.takeIf { it.isNotBlank() } ?: when (file.name) {
                    DEFAULT_FPS_FILE -> "Warzone / CODM (FPS)"
                    DEFAULT_MINECRAFT_FILE -> "Minecraft Java"
                    DEFAULT_ACTION_FILE -> "Action / RPG"
                    DEFAULT_ARENA_FILE -> "Tactical Arena Shooter"
                    DEFAULT_MOBA_FILE -> "MOBA / ARPG"
                    DEFAULT_BLANK_FILE -> "Blank Canvas"
                    "cmn_brub.json" -> "CMN BRUB"
                    "warzone_mobile.json" -> "Warzone Mobile"
                    "codm.json" -> "Call of Duty Mobile"
                    "pubg_mobile.json" -> "PUBG Mobile"
                    "free_fire.json" -> "Free Fire"
                    "apex_legends.json" -> "Apex Legends Mobile"
                    "fortnite.json" -> "Fortnite Mobile"
                    "standoff2.json" -> "Standoff 2"
                    "arena_breakout.json" -> "Arena Breakout"
                    "blood_strike.json" -> "Blood Strike"
                    "genshin_impact.json" -> "Genshin Impact"
                    "roblox.json" -> "Roblox"
                    "critical_ops.json" -> "Critical Ops"
                    "modern_combat.json" -> "Modern Combat 5"
                    "t3_arena.json" -> "T3 Arena"
                    "rainbow_six.json" -> "Rainbow Six Mobile"
                    "battlefield.json" -> "Battlefield Mobile"
                    else -> "Custom Game Preset"
                }
                LayoutProfileInfo(
                    fileName = file.name,
                    displayName = file.name.removeSuffix(".json")
                        .replace("_", " ")
                        .replaceFirstChar { it.uppercase() },
                    gameName = inferredGame,
                    buttonCount = parsed.mControlDataList.size,
                    joystickCount = parsed.mJoystickDataList.size,
                    drawerCount = parsed.mDrawerDataList.size
                )
            } catch (_: Throwable) {
                null
            }
        }
    }

    fun getActiveLayoutName(context: Context): String {
        ensureDefaultLayouts(context)
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val saved = prefs.getString(KEY_ACTIVE_LAYOUT, DEFAULT_FPS_FILE) ?: DEFAULT_FPS_FILE
        val target = File(getControlMapDir(context), saved)
        return if (target.exists()) saved else DEFAULT_FPS_FILE
    }

    fun setActiveLayoutName(context: Context, fileName: String) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_ACTIVE_LAYOUT, fileName)
            .apply()
    }

    fun loadActiveLayout(context: Context): CustomControls {
        ensureDefaultLayouts(context)
        val file = File(getControlMapDir(context), getActiveLayoutName(context))
        return try {
            CustomControls.load(file)
        } catch (_: Throwable) {
            createDefaultFpsPreset()
        }
    }

    fun loadLayoutByName(context: Context, fileName: String): CustomControls {
        val file = File(getControlMapDir(context), fileName)
        return CustomControls.load(file)
    }

    fun sanitizeFileName(rawFileName: String): String {
        return rawFileName
            .substringAfterLast('/')
            .replace(Regex("[^a-zA-Z0-9._ -]"), "_")
            .trim()
            .replace(" ", "_")
            .lowercase()
            .let { if (it.endsWith(".json")) it else "$it.json" }
            .let { if (it == ".json" || it.isBlank()) "preset_${System.currentTimeMillis()}.json" else it }
    }

    fun saveLayoutAs(context: Context, rawFileName: String, controls: CustomControls): String {
        val cleanName = sanitizeFileName(rawFileName)
        val file = File(getControlMapDir(context), cleanName)
        controls.save(file)
        setActiveLayoutName(context, cleanName)
        return cleanName
    }

    fun createNewPreset(context: Context, rawName: String, gameName: String, seedPreset: CustomControls = createDefaultFpsPreset()): String {
        seedPreset.gameName = gameName.trim().ifBlank { "Custom Game" }
        return saveLayoutAs(context, rawName, seedPreset)
    }

    fun duplicatePreset(context: Context, sourceFileName: String, newRawName: String): String {
        val loaded = loadLayoutByName(context, sourceFileName)
        if (loaded.gameName.isBlank()) {
            loaded.gameName = sourceFileName.removeSuffix(".json").replace("_", " ")
        }
        return saveLayoutAs(context, newRawName, loaded)
    }

    fun renamePreset(context: Context, oldFileName: String, newRawName: String): String {
        val dir = getControlMapDir(context)
        val oldFile = File(dir, oldFileName)
        val cleanNew = sanitizeFileName(newRawName)
        if (oldFileName == cleanNew || !oldFile.exists()) return oldFileName
        val newFile = File(dir, cleanNew)
        val loaded = CustomControls.load(oldFile)
        loaded.save(newFile)
        oldFile.delete()
        if (getActiveLayoutName(context) == oldFileName) {
            setActiveLayoutName(context, cleanNew)
        }
        return cleanNew
    }

    fun deletePreset(context: Context, fileName: String): Boolean {
        val all = listLayouts(context)
        if (all.size <= 1) return false
        val file = File(getControlMapDir(context), fileName)
        if (!file.exists()) return false
        val deleted = file.delete()
        if (deleted && getActiveLayoutName(context) == fileName) {
            val remaining = listLayouts(context).firstOrNull()?.fileName ?: DEFAULT_FPS_FILE
            setActiveLayoutName(context, remaining)
        }
        return deleted
    }

    fun saveActiveLayout(context: Context, controls: CustomControls) {
        val file = File(getControlMapDir(context), getActiveLayoutName(context))
        controls.save(file)
    }

    fun importLayoutJson(context: Context, rawFileName: String, jsonContent: String): String {
        val parsed = CustomControls.fromJson(jsonContent)
        return saveLayoutAs(context, rawFileName, parsed)
    }

    fun exportLayoutJson(context: Context, fileName: String): String {
        val file = File(getControlMapDir(context), fileName)
        return if (file.exists()) {
            CustomControls.load(file).toJson()
        } else {
            loadActiveLayout(context).toJson()
        }
    }

    fun getAimSensitivity(context: Context): Float {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getFloat(KEY_AIM_SENSITIVITY, 1.2f)
    }

    fun setAimSensitivity(context: Context, sensitivity: Float) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putFloat(KEY_AIM_SENSITIVITY, sensitivity.coerceIn(0.2f, 5.0f))
            .apply()
    }

    fun getAimVertDampening(context: Context): Float {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getFloat(KEY_AIM_VERT_DAMPENING, 0.0f)
            .coerceIn(0.0f, 0.8f)
    }

    fun setAimVertDampening(context: Context, dampening: Float) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putFloat(KEY_AIM_VERT_DAMPENING, dampening.coerceIn(0.0f, 0.8f))
            .apply()
    }

    fun isAimSpeedAccelEnabled(context: Context): Boolean {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_AIM_SPEED_ACCEL_ENABLED, false)
    }

    fun setAimSpeedAccelEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_AIM_SPEED_ACCEL_ENABLED, enabled)
            .apply()
    }

    fun getAimSpeedAccelMultiplier(context: Context): Float {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getFloat(KEY_AIM_SPEED_ACCEL_MULTIPLIER, 1.5f)
            .coerceIn(1.0f, 3.0f)
    }

    fun setAimSpeedAccelMultiplier(context: Context, multiplier: Float) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putFloat(KEY_AIM_SPEED_ACCEL_MULTIPLIER, multiplier.coerceIn(1.0f, 3.0f))
            .apply()
    }

    fun getAimAntiRecoilY(context: Context): Float {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return if (prefs.contains(KEY_AIM_ANTI_RECOIL_Y)) {
            prefs.getFloat(KEY_AIM_ANTI_RECOIL_Y, 0.00f).coerceIn(0.00f, 3.00f)
        } else {
            // Backward-compat: check legacy integer setting if present
            val legacy = prefs.getInt(KEY_AIM_ANTI_RECOIL, 0)
            if (legacy > 0) (legacy * 0.05f).coerceIn(0.00f, 3.00f) else 0.00f
        }
    }

    fun setAimAntiRecoilY(context: Context, recoilY: Float) {
        val clean = recoilY.coerceIn(0.00f, 3.00f)
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putFloat(KEY_AIM_ANTI_RECOIL_Y, clean)
            .putInt(KEY_AIM_ANTI_RECOIL, Math.round(clean * 20f))
            .apply()
    }

    fun getAimAntiRecoilX(context: Context): Float {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getFloat(KEY_AIM_ANTI_RECOIL_X, 0.00f)
            .coerceIn(-1.50f, 1.50f)
    }

    fun setAimAntiRecoilX(context: Context, recoilX: Float) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putFloat(KEY_AIM_ANTI_RECOIL_X, recoilX.coerceIn(-1.50f, 1.50f))
            .apply()
    }

    fun getAimInitialKickBoost(context: Context): Float {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getFloat(KEY_AIM_INITIAL_KICK_BOOST, 0.30f)
            .coerceIn(0.0f, 1.0f)
    }

    fun setAimInitialKickBoost(context: Context, boost: Float) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putFloat(KEY_AIM_INITIAL_KICK_BOOST, boost.coerceIn(0.0f, 1.0f))
            .apply()
    }

    fun getAimStickySlowdown(context: Context): Float {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getFloat(KEY_AIM_STICKY_SLOWDOWN, 0.45f)
            .coerceIn(0.30f, 0.85f)
    }

    fun setAimStickySlowdown(context: Context, factor: Float) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putFloat(KEY_AIM_STICKY_SLOWDOWN, factor.coerceIn(0.30f, 0.85f))
            .apply()
    }

    fun getAimAdsMultiplier(context: Context): Float {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getFloat(KEY_AIM_ADS_MULTIPLIER, 0.70f)
            .coerceIn(0.30f, 1.20f)
    }

    fun setAimAdsMultiplier(context: Context, multiplier: Float) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putFloat(KEY_AIM_ADS_MULTIPLIER, multiplier.coerceIn(0.30f, 1.20f))
            .apply()
    }

    fun getAimAntiRecoil(context: Context): Int {
        val y = getAimAntiRecoilY(context)
        return Math.round(y * 20f).coerceIn(0, 60)
    }

    fun setAimAntiRecoil(context: Context, recoil: Int) {
        setAimAntiRecoilY(context, (recoil / 20.0f).coerceIn(0.00f, 3.00f))
    }

    fun getGlobalOpacity(context: Context): Float {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getFloat(KEY_GLOBAL_OPACITY, 1.0f)
            .coerceIn(0.15f, 1.0f)
    }

    fun setGlobalOpacity(context: Context, opacity: Float) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putFloat(KEY_GLOBAL_OPACITY, opacity.coerceIn(0.15f, 1.0f))
            .apply()
    }

    fun isTouchRippleEnabled(context: Context): Boolean {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_TOUCH_RIPPLE, true)
    }

    fun setTouchRippleEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_TOUCH_RIPPLE, enabled)
            .apply()
    }

    fun isGyroEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_GYRO_ENABLED, false)

    fun setGyroEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_GYRO_ENABLED, enabled)
            .apply()
    }

    fun getGyroMode(context: Context): Int =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getInt(KEY_GYRO_MODE, 0)
            .coerceIn(0, 2)

    fun setGyroMode(context: Context, mode: Int) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY_GYRO_MODE, mode.coerceIn(0, 2))
            .apply()
    }

    fun getGyroSensX(context: Context): Float =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getFloat(KEY_GYRO_SENS_X, 2.0f)
            .coerceIn(0.2f, 8.0f)

    fun setGyroSensX(context: Context, sens: Float) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putFloat(KEY_GYRO_SENS_X, sens.coerceIn(0.2f, 8.0f))
            .apply()
    }

    fun getGyroSensY(context: Context): Float =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getFloat(KEY_GYRO_SENS_Y, 2.0f)
            .coerceIn(0.2f, 8.0f)

    fun setGyroSensY(context: Context, sens: Float) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putFloat(KEY_GYRO_SENS_Y, sens.coerceIn(0.2f, 8.0f))
            .apply()
    }

    fun isGyroInvertX(context: Context): Boolean =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_GYRO_INVERT_X, false)

    fun setGyroInvertX(context: Context, invert: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_GYRO_INVERT_X, invert)
            .apply()
    }

    fun isGyroInvertY(context: Context): Boolean =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_GYRO_INVERT_Y, false)

    fun setGyroInvertY(context: Context, invert: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_GYRO_INVERT_Y, invert)
            .apply()
    }

    fun getGyroSmoothing(context: Context): Float =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getFloat(KEY_GYRO_SMOOTHING, 0.25f)
            .coerceIn(0f, 1.0f)

    fun setGyroSmoothing(context: Context, smoothing: Float) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putFloat(KEY_GYRO_SMOOTHING, smoothing.coerceIn(0f, 1.0f))
            .apply()
    }

    fun isVirtualMousePadEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_VIRTUAL_MOUSE_PAD_ENABLED, false)

    fun setVirtualMousePadEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_VIRTUAL_MOUSE_PAD_ENABLED, enabled)
            .apply()
    }

    fun getVirtualMousePadSensX(context: Context): Float =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getFloat(KEY_VIRTUAL_MOUSE_PAD_SENS_X, 2.0f)
            .coerceIn(0.2f, 8.0f)

    fun setVirtualMousePadSensX(context: Context, sens: Float) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putFloat(KEY_VIRTUAL_MOUSE_PAD_SENS_X, sens.coerceIn(0.2f, 8.0f))
            .apply()
    }

    fun getVirtualMousePadSensY(context: Context): Float =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getFloat(KEY_VIRTUAL_MOUSE_PAD_SENS_Y, 2.0f)
            .coerceIn(0.2f, 8.0f)

    fun setVirtualMousePadSensY(context: Context, sens: Float) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putFloat(KEY_VIRTUAL_MOUSE_PAD_SENS_Y, sens.coerceIn(0.2f, 8.0f))
            .apply()
    }

    fun getVirtualMousePadSmoothing(context: Context): Float =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getFloat(KEY_VIRTUAL_MOUSE_PAD_SMOOTHING, 0.25f)
            .coerceIn(0f, 1.0f)

    fun setVirtualMousePadSmoothing(context: Context, smoothing: Float) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putFloat(KEY_VIRTUAL_MOUSE_PAD_SMOOTHING, smoothing.coerceIn(0f, 1.0f))
            .apply()
    }

    fun getVirtualMousePadPosX(context: Context, defaultX: Int): Int {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return if (prefs.contains(KEY_VIRTUAL_MOUSE_PAD_POS_X)) {
            prefs.getInt(KEY_VIRTUAL_MOUSE_PAD_POS_X, defaultX)
        } else {
            defaultX
        }
    }

    fun getVirtualMousePadPosY(context: Context, defaultY: Int): Int {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return if (prefs.contains(KEY_VIRTUAL_MOUSE_PAD_POS_Y)) {
            prefs.getInt(KEY_VIRTUAL_MOUSE_PAD_POS_Y, defaultY)
        } else {
            defaultY
        }
    }

    fun setVirtualMousePadPos(context: Context, x: Int, y: Int) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY_VIRTUAL_MOUSE_PAD_POS_X, x)
            .putInt(KEY_VIRTUAL_MOUSE_PAD_POS_Y, y)
            .apply()
    }

    fun isVirtualMousePadTapClickEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_VIRTUAL_MOUSE_PAD_TAP_CLICK, true)

    fun setVirtualMousePadTapClickEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_VIRTUAL_MOUSE_PAD_TAP_CLICK, enabled)
            .apply()
    }

    fun isGamepadAimEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_GAMEPAD_AIM_ENABLED, false)

    fun setGamepadAimEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_GAMEPAD_AIM_ENABLED, enabled)
            .apply()
    }

    fun isRPadEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_RPAD_ENABLED, false)

    fun setRPadEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_RPAD_ENABLED, enabled)
            .apply()
    }

    fun getRPadSensitivity(context: Context): Float =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getFloat(KEY_RPAD_SENSITIVITY, 1.0f)
            .coerceIn(0.2f, 5.0f)

    fun setRPadSensitivity(context: Context, sensitivity: Float) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putFloat(KEY_RPAD_SENSITIVITY, sensitivity.coerceIn(0.2f, 5.0f))
            .apply()
    }

    fun getRPadXPct(context: Context): Float =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getFloat(KEY_RPAD_X_PCT, 0.62f)
            .coerceIn(0f, 0.95f)

    fun getRPadYPct(context: Context): Float =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getFloat(KEY_RPAD_Y_PCT, 0.25f)
            .coerceIn(0f, 0.95f)

    fun getRPadWDp(context: Context): Float =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getFloat(KEY_RPAD_W_DP, 220f)
            .coerceIn(100f, 800f)

    fun getRPadHDp(context: Context): Float =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getFloat(KEY_RPAD_H_DP, 180f)
            .coerceIn(90f, 650f)

    fun setRPadGeometry(context: Context, xPct: Float, yPct: Float, wDp: Float, hDp: Float) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putFloat(KEY_RPAD_X_PCT, xPct.coerceIn(0f, 0.95f))
            .putFloat(KEY_RPAD_Y_PCT, yPct.coerceIn(0f, 0.95f))
            .putFloat(KEY_RPAD_W_DP, wDp.coerceIn(100f, 800f))
            .putFloat(KEY_RPAD_H_DP, hDp.coerceIn(90f, 650f))
            .apply()
    }

    fun syncRPadToControls(context: Context, controls: CustomControls?) {
        controls ?: return
        val cfg = controls.rPad ?: CustomControls.RPadConfig().also { controls.rPad = it }
        cfg.enabled = isRPadEnabled(context)
        cfg.sensitivity = getRPadSensitivity(context)
        cfg.xPct = getRPadXPct(context)
        cfg.yPct = getRPadYPct(context)
        cfg.wDp = getRPadWDp(context)
        cfg.hDp = getRPadHDp(context)
        cfg.ensureValid()
    }

    fun applyRPadFromControls(context: Context, controls: CustomControls?) {
        val cfg = controls?.rPad ?: return
        cfg.ensureValid()
        setRPadEnabled(context, cfg.enabled)
        setRPadSensitivity(context, cfg.sensitivity)
        setRPadGeometry(context, cfg.xPct, cfg.yPct, cfg.wDp, cfg.hDp)
    }

    fun getGpRecoilMult(context: Context): Float =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getFloat(KEY_GP_RECOIL_MULT, 1.0f).coerceIn(0.2f, 2.0f)
    fun setGpRecoilMult(context: Context, v: Float) =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().putFloat(KEY_GP_RECOIL_MULT, v.coerceIn(0.2f, 2.0f)).apply()

    fun getGpAntiDeadzone(context: Context): Float =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getFloat(KEY_GP_ANTI_DEADZONE, 0.05f).coerceIn(0.0f, 0.25f)
    fun setGpAntiDeadzone(context: Context, v: Float) =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().putFloat(KEY_GP_ANTI_DEADZONE, v.coerceIn(0.0f, 0.25f)).apply()

    fun getGpResponseCurve(context: Context): Int =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getInt(KEY_GP_RESPONSE_CURVE, 0).coerceIn(0, 2)
    fun setGpResponseCurve(context: Context, v: Int) =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().putInt(KEY_GP_RESPONSE_CURVE, v.coerceIn(0, 2)).apply()

    fun isGpHairTriggerEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getBoolean(KEY_GP_HAIR_TRIGGER, false)
    fun setGpHairTriggerEnabled(context: Context, v: Boolean) =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().putBoolean(KEY_GP_HAIR_TRIGGER, v).apply()

    fun isGpTurboRtEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getBoolean(KEY_GP_TURBO_RT, false)
    fun setGpTurboRtEnabled(context: Context, v: Boolean) =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().putBoolean(KEY_GP_TURBO_RT, v).apply()

    fun getGpTurboCps(context: Context): Int =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getInt(KEY_GP_TURBO_CPS, 10).coerceIn(4, 15)
    fun setGpTurboCps(context: Context, v: Int) =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().putInt(KEY_GP_TURBO_CPS, v.coerceIn(4, 15)).apply()

    fun isGpAdsMicroStrafeEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getBoolean(KEY_GP_ADS_MICRO_STRAFE, false)
    fun setGpAdsMicroStrafeEnabled(context: Context, v: Boolean) =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().putBoolean(KEY_GP_ADS_MICRO_STRAFE, v).apply()

    fun getGpCombatFireMode(context: Context): Int =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getInt(KEY_GP_COMBAT_FIRE_MODE, 0).coerceIn(0, 2)
    fun setGpCombatFireMode(context: Context, v: Int) =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().putInt(KEY_GP_COMBAT_FIRE_MODE, v.coerceIn(0, 2)).apply()

    fun isGpDualStageWalkEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getBoolean(KEY_GP_DUAL_STAGE_WALK, false)
    fun setGpDualStageWalkEnabled(context: Context, v: Boolean) =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().putBoolean(KEY_GP_DUAL_STAGE_WALK, v).apply()

    fun getGpButtonLayout(context: Context): Int =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getInt(KEY_GP_BUTTON_LAYOUT, 0).coerceIn(0, 2)
    fun setGpButtonLayout(context: Context, v: Int) =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().putInt(KEY_GP_BUTTON_LAYOUT, v.coerceIn(0, 2)).apply()

    fun isGpRumbleFeedbackEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getBoolean(KEY_GP_RUMBLE_FEEDBACK, true)
    fun setGpRumbleFeedbackEnabled(context: Context, v: Boolean) =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().putBoolean(KEY_GP_RUMBLE_FEEDBACK, v).apply()

    fun getRealScreenWidth(context: Context): Int {
        return try {
            val wm = context.getSystemService(Context.WINDOW_SERVICE) as android.view.WindowManager
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
                wm.currentWindowMetrics.bounds.width().coerceAtLeast(1)
            } else {
                val dm = android.util.DisplayMetrics()
                @Suppress("DEPRECATION")
                wm.defaultDisplay.getRealMetrics(dm)
                dm.widthPixels.coerceAtLeast(1)
            }
        } catch (_: Throwable) {
            context.resources.displayMetrics.widthPixels.coerceAtLeast(1)
        }
    }

    fun getRealScreenHeight(context: Context): Int {
        return try {
            val wm = context.getSystemService(Context.WINDOW_SERVICE) as android.view.WindowManager
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
                wm.currentWindowMetrics.bounds.height().coerceAtLeast(1)
            } else {
                val dm = android.util.DisplayMetrics()
                @Suppress("DEPRECATION")
                wm.defaultDisplay.getRealMetrics(dm)
                dm.heightPixels.coerceAtLeast(1)
            }
        } catch (_: Throwable) {
            context.resources.displayMetrics.heightPixels.coerceAtLeast(1)
        }
    }

    fun isCrosshairEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_CROSSHAIR_ENABLED, false)

    fun setCrosshairEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_CROSSHAIR_ENABLED, enabled)
            .apply()
    }

    fun getCrosshairStyle(context: Context): Int =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getInt(KEY_CROSSHAIR_STYLE, 0)
            .coerceIn(0, 3)

    fun setCrosshairStyle(context: Context, style: Int) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY_CROSSHAIR_STYLE, style.coerceIn(0, 3))
            .apply()
    }

    fun isHapticEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_HAPTIC_ENABLED, true)

    fun setHapticEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_HAPTIC_ENABLED, enabled)
            .apply()
    }

    fun isAutoPauseAimOnMenu(context: Context): Boolean =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_AUTO_PAUSE_AIM_ON_MENU, true)

    fun setAutoPauseAimOnMenu(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_AUTO_PAUSE_AIM_ON_MENU, enabled)
            .apply()
    }

    fun isPositionsLocked(context: Context): Boolean =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_LOCK_POSITIONS, false)

    fun setPositionsLocked(context: Context, locked: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_LOCK_POSITIONS, locked)
            .apply()
    }

    fun isAutoLoadLastPreset(context: Context): Boolean =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_AUTO_LOAD_LAST, true)

    fun setAutoLoadLastPreset(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_AUTO_LOAD_LAST, enabled)
            .apply()
    }

    fun getLastSeenChangelogVersionCode(context: Context): Int =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getInt(KEY_LAST_CHANGELOG_VERSION, 0)

    fun setLastSeenChangelogVersionCode(context: Context, versionCode: Int) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY_LAST_CHANGELOG_VERSION, versionCode)
            .apply()
    }

    fun getKeyboardPosX(context: Context, defaultX: Int): Int {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return if (prefs.contains(KEY_KEYBOARD_POS_X)) prefs.getInt(KEY_KEYBOARD_POS_X, defaultX) else defaultX
    }

    fun getKeyboardPosY(context: Context, defaultY: Int): Int {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return if (prefs.contains(KEY_KEYBOARD_POS_Y)) prefs.getInt(KEY_KEYBOARD_POS_Y, defaultY) else defaultY
    }

    fun setKeyboardPos(context: Context, x: Int, y: Int) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY_KEYBOARD_POS_X, x)
            .putInt(KEY_KEYBOARD_POS_Y, y)
            .apply()
    }

    fun getAimSensX(context: Context): Float {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return if (prefs.contains(KEY_AIM_SENS_X)) {
            prefs.getFloat(KEY_AIM_SENS_X, 1.2f).coerceIn(0.2f, 5.0f)
        } else {
            getAimSensitivity(context)
        }
    }

    fun setAimSensX(context: Context, sensX: Float) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putFloat(KEY_AIM_SENS_X, sensX.coerceIn(0.2f, 5.0f))
            .apply()
    }

    fun getAimSensY(context: Context): Float {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return if (prefs.contains(KEY_AIM_SENS_Y)) {
            prefs.getFloat(KEY_AIM_SENS_Y, 1.2f).coerceIn(0.2f, 5.0f)
        } else {
            getAimSensitivity(context)
        }
    }

    fun setAimSensY(context: Context, sensY: Float) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putFloat(KEY_AIM_SENS_Y, sensY.coerceIn(0.2f, 5.0f))
            .apply()
    }

    fun getAimInertia(context: Context): Float =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getFloat(KEY_AIM_INERTIA, 0.0f)
            .coerceIn(0.0f, 0.85f)

    fun setAimInertia(context: Context, inertia: Float) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putFloat(KEY_AIM_INERTIA, inertia.coerceIn(0.0f, 0.85f))
            .apply()
    }

    fun getAimAdsRampMs(context: Context): Int =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getInt(KEY_AIM_ADS_RAMP_MS, 80)
            .coerceIn(0, 250)

    fun setAimAdsRampMs(context: Context, rampMs: Int) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY_AIM_ADS_RAMP_MS, rampMs.coerceIn(0, 250))
            .apply()
    }

    fun getAimZoomLevel(context: Context): Int =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getInt(KEY_AIM_ZOOM_LEVEL, 0)
            .coerceIn(0, 2)

    fun setAimZoomLevel(context: Context, level: Int) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY_AIM_ZOOM_LEVEL, level.coerceIn(0, 2))
            .apply()
    }

    fun cycleAimZoomLevel(context: Context): Int {
        val next = (getAimZoomLevel(context) + 1) % 3
        setAimZoomLevel(context, next)
        return next
    }

    fun getZoomFactorForLevel(level: Int): Float = when (level) {
        1 -> 0.65f
        2 -> 0.40f
        else -> 1.0f
    }

    fun getZoomLabel(level: Int): String = when (level) {
        1 -> "2x–4x"
        2 -> "6x+"
        else -> "1x"
    }

    fun getAimEdgeGuardDp(context: Context): Int =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getInt(KEY_AIM_EDGE_GUARD_DP, 6)
            .coerceIn(0, 20)

    fun setAimEdgeGuardDp(context: Context, dp: Int) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY_AIM_EDGE_GUARD_DP, dp.coerceIn(0, 20))
            .apply()
    }

    fun isSnapToGridEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_SNAP_TO_GRID, true)

    fun setSnapToGridEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_SNAP_TO_GRID, enabled)
            .apply()
    }

    fun isAutoHideOutsideGame(context: Context): Boolean =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_AUTO_HIDE_OUTSIDE_GAME, false)

    fun setAutoHideOutsideGame(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_AUTO_HIDE_OUTSIDE_GAME, enabled)
            .apply()
    }

    fun isLiveHudPillEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_LIVE_HUD_PILL, true)

    fun setLiveHudPillEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_LIVE_HUD_PILL, enabled)
            .apply()
    }

    fun getActiveRecoilSlot(context: Context): Int =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getInt(KEY_ACTIVE_RECOIL_SLOT, 1)
            .coerceIn(1, 2)

    fun setActiveRecoilSlot(context: Context, slot: Int) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY_ACTIVE_RECOIL_SLOT, slot.coerceIn(1, 2))
            .apply()
    }

    fun isRecoilAdsOnly(context: Context): Boolean =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_RECOIL_ADS_ONLY, false)

    fun setRecoilAdsOnly(context: Context, adsOnly: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_RECOIL_ADS_ONLY, adsOnly)
            .apply()
    }

    /**
     * Aim Assist ON/OFF toggle (requires Screen Projection service granted & active).
     */
    fun isAiAimEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_AI_AIM_ENABLED, false)

    fun setAiAimEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_AI_AIM_ENABLED, enabled)
            .apply()
    }

    /**
     * AI Vision Aim Assist Strength: Low = 0.5f, Med = 1.0f, High = 5.0f (max 5.0f).
     */
    fun getAiAimStrength(context: Context): Float {
        val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getFloat(KEY_AI_AIM_STRENGTH, 1.0f)
        return if (raw < 0.45f) 1.0f else raw.coerceIn(0.5f, 5.0f)
    }

    fun setAiAimStrength(context: Context, strength: Float) {
        val clean = strength.coerceIn(0.5f, 5.0f)
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putFloat(KEY_AI_AIM_STRENGTH, clean)
            .apply()
    }

    fun getAiFovRadiusPx(context: Context): Float =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getFloat(KEY_AI_FOV_RADIUS_PX, 120f)
            .coerceIn(1f, 250f)

    fun setAiFovRadiusPx(context: Context, radius: Float) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putFloat(KEY_AI_FOV_RADIUS_PX, radius.coerceIn(1f, 250f))
            .apply()
    }

    fun isAiFovCircleVisible(context: Context): Boolean =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_AI_FOV_CIRCLE_VISIBLE, true)

    fun setAiFovCircleVisible(context: Context, visible: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_AI_FOV_CIRCLE_VISIBLE, visible)
            .apply()
    }

    /**
     * FOV Circle Opacity: 0.0f = no opacity (100% visible), 1.0f = completely invisible.
     */
    fun getAiFovOpacity(context: Context): Float =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getFloat(KEY_AI_FOV_OPACITY, 0.0f)
            .coerceIn(0.0f, 1.0f)

    fun setAiFovOpacity(context: Context, opacity: Float) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putFloat(KEY_AI_FOV_OPACITY, opacity.coerceIn(0.0f, 1.0f))
            .apply()
    }

    fun isAiTeamFilterEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_AI_TEAM_FILTER, true)

    fun setAiTeamFilterEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_AI_TEAM_FILTER, enabled)
            .apply()
    }

    /**
     * Maximum target distance in meters (10m–150m) based on apparent MLKit/CV depth and bounding height.
     * Enemies beyond this distance or occluded behind cover are skipped.
     */
    fun getAiMaxTargetDistance(context: Context): Int =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getInt(KEY_AI_MAX_DISTANCE_M, 60)
            .coerceIn(10, 150)

    fun setAiMaxTargetDistance(context: Context, meters: Int) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY_AI_MAX_DISTANCE_M, meters.coerceIn(10, 150))
            .apply()
    }

    /**
     * Aim smoothing factor (interpolation speed) from 1.0 (Snap-to-Target) to 10.0 (Max Anti-Jitter).
     * Controls exponential filter responsiveness in ShizukuInputService and AiAimVisionEngine.
     */
    fun getAiSmoothingFactor(context: Context): Float =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getFloat(KEY_AI_SMOOTHING_FACTOR, 5.0f)
            .coerceIn(1.0f, 10.0f)

    fun setAiSmoothingFactor(context: Context, factor: Float) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putFloat(KEY_AI_SMOOTHING_FACTOR, factor.coerceIn(1.0f, 10.0f))
            .apply()
    }

    fun isScreenCalibrated(context: Context): Boolean =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_SCREEN_CALIBRATED, false)

    fun getCalibrationScaleX(context: Context): Float =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getFloat(KEY_CALIBRATION_SCALE_X, 1.0f)
            .coerceIn(0.5f, 2.0f)

    fun getCalibrationScaleY(context: Context): Float =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getFloat(KEY_CALIBRATION_SCALE_Y, 1.0f)
            .coerceIn(0.5f, 2.0f)

    fun getCalibrationOffsetX(context: Context): Float =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getFloat(KEY_CALIBRATION_OFFSET_X, 0.0f)
            .coerceIn(-200f, 200f)

    fun getCalibrationOffsetY(context: Context): Float =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getFloat(KEY_CALIBRATION_OFFSET_Y, 0.0f)
            .coerceIn(-200f, 200f)

    fun saveScreenCalibration(
        context: Context,
        scaleX: Float,
        scaleY: Float,
        offX: Float,
        offY: Float
    ) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putFloat(KEY_CALIBRATION_SCALE_X, scaleX.coerceIn(0.5f, 2.0f))
            .putFloat(KEY_CALIBRATION_SCALE_Y, scaleY.coerceIn(0.5f, 2.0f))
            .putFloat(KEY_CALIBRATION_OFFSET_X, offX.coerceIn(-200f, 200f))
            .putFloat(KEY_CALIBRATION_OFFSET_Y, offY.coerceIn(-200f, 200f))
            .putBoolean(KEY_SCREEN_CALIBRATED, true)
            .apply()
    }

    fun resetScreenCalibration(context: Context) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putFloat(KEY_CALIBRATION_SCALE_X, 1.0f)
            .putFloat(KEY_CALIBRATION_SCALE_Y, 1.0f)
            .putFloat(KEY_CALIBRATION_OFFSET_X, 0.0f)
            .putFloat(KEY_CALIBRATION_OFFSET_Y, 0.0f)
            .putBoolean(KEY_SCREEN_CALIBRATED, false)
            .apply()
    }

    fun getRecoilEarlyY(context: Context, slot: Int = getActiveRecoilSlot(context)): Float {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val key = "recoil_slot_${slot.coerceIn(1, 2)}_early_y"
        return if (prefs.contains(key)) {
            prefs.getFloat(key, 0.00f).coerceIn(0.00f, 3.00f)
        } else if (slot == 1) {
            getAimAntiRecoilY(context)
        } else {
            0.25f
        }
    }

    fun setRecoilEarlyY(context: Context, slot: Int, value: Float) {
        val clean = value.coerceIn(0.00f, 3.00f)
        val s = slot.coerceIn(1, 2)
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putFloat("recoil_slot_${s}_early_y", clean)
            .apply()
        if (s == 1) {
            setAimAntiRecoilY(context, clean)
        }
    }

    fun getRecoilMidY(context: Context, slot: Int = getActiveRecoilSlot(context)): Float {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val key = "recoil_slot_${slot.coerceIn(1, 2)}_mid_y"
        return if (prefs.contains(key)) {
            prefs.getFloat(key, 0.00f).coerceIn(0.00f, 3.00f)
        } else {
            getRecoilEarlyY(context, slot)
        }
    }

    fun setRecoilMidY(context: Context, slot: Int, value: Float) {
        val clean = value.coerceIn(0.00f, 3.00f)
        val s = slot.coerceIn(1, 2)
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putFloat("recoil_slot_${s}_mid_y", clean)
            .apply()
    }

    fun getRecoilLateY(context: Context, slot: Int = getActiveRecoilSlot(context)): Float {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val key = "recoil_slot_${slot.coerceIn(1, 2)}_late_y"
        return if (prefs.contains(key)) {
            prefs.getFloat(key, 0.00f).coerceIn(0.00f, 3.00f)
        } else {
            (getRecoilMidY(context, slot) * 0.85f).coerceIn(0.00f, 3.00f)
        }
    }

    fun setRecoilLateY(context: Context, slot: Int, value: Float) {
        val clean = value.coerceIn(0.00f, 3.00f)
        val s = slot.coerceIn(1, 2)
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putFloat("recoil_slot_${s}_late_y", clean)
            .apply()
    }

    fun getRecoilDriftX(context: Context, slot: Int = getActiveRecoilSlot(context)): Float {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val key = "recoil_slot_${slot.coerceIn(1, 2)}_drift_x"
        return if (prefs.contains(key)) {
            prefs.getFloat(key, 0.00f).coerceIn(-1.50f, 1.50f)
        } else if (slot == 1) {
            getAimAntiRecoilX(context)
        } else {
            0.00f
        }
    }

    fun setRecoilDriftX(context: Context, slot: Int, value: Float) {
        val clean = value.coerceIn(-1.50f, 1.50f)
        val s = slot.coerceIn(1, 2)
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putFloat("recoil_slot_${s}_drift_x", clean)
            .apply()
        if (s == 1) {
            setAimAntiRecoilX(context, clean)
        }
    }

    fun getSavedMacrosJson(context: Context): String =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_SAVED_MACROS_JSON, "") ?: ""

    fun setSavedMacrosJson(context: Context, json: String) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_SAVED_MACROS_JSON, json)
            .apply()
    }

    fun getMacros(context: Context): MutableList<com.example.input.MacroDefinition> =
        com.example.input.MacroDefinition.listFromJson(getSavedMacrosJson(context))

    fun saveMacros(context: Context, macros: List<com.example.input.MacroDefinition>) {
        setSavedMacrosJson(context, com.example.input.MacroDefinition.listToJson(macros))
    }

    fun getMacroById(context: Context, id: String): com.example.input.MacroDefinition? =
        getMacros(context).firstOrNull { it.id == id }

    fun getGameLinksJson(context: Context): String =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_GAME_LINKS_JSON, "") ?: ""

    fun setGameLinksJson(context: Context, json: String) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_GAME_LINKS_JSON, json)
            .apply()
    }

    fun createDefaultFpsPreset(): CustomControls {
        val controls = CustomControls().apply {
            gameName = "Warzone / CODM (FPS)"
        }

        controls.mJoystickDataList.add(ControlJoystickData().apply {
            name = "WASD"
            dynamicX = "0.06 * ${'$'}{screen_width}"
            dynamicY = "0.48 * ${'$'}{screen_height}"
            width = 148f
            height = 148f
            forwardLock = true
            absolute = false
        })

        controls.mControlDataList.add(
            ControlData(
                "Shoot",
                intArrayOf(LwjglGlfwKeycode.SPECIALBTN_MOUSEPRI, 0, 0, 0),
                "0.83 * ${'$'}{screen_width}",
                "0.58 * ${'$'}{screen_height}",
                74f,
                74f
            ).apply {
                bgColor = 0x993A3A3A.toInt()
                strokeColor = 0xFFFFFFFF.toInt()
                cornerRadius = 100f
                passThruEnabled = true
            }
        )

        controls.mControlDataList.add(
            ControlData(
                "Scope",
                intArrayOf(LwjglGlfwKeycode.SPECIALBTN_MOUSESEC, 0, 0, 0),
                "0.90 * ${'$'}{screen_width}",
                "0.40 * ${'$'}{screen_height}",
                66f,
                56f
            ).apply {
                bgColor = 0x802C2C2C.toInt()
                strokeColor = 0xCCFFFFFF.toInt()
            }
        )

        controls.mControlDataList.add(
            ControlData(
                "Jump",
                intArrayOf(LwjglGlfwKeycode.GLFW_KEY_SPACE, 0, 0, 0),
                "0.91 * ${'$'}{screen_width}",
                "0.68 * ${'$'}{screen_height}",
                62f,
                56f
            ).apply { cornerRadius = 100f }
        )

        controls.mControlDataList.add(
            ControlData(
                "Crouch",
                intArrayOf(LwjglGlfwKeycode.GLFW_KEY_LEFT_CONTROL, 0, 0, 0),
                "0.75 * ${'$'}{screen_width}",
                "0.76 * ${'$'}{screen_height}",
                66f,
                48f
            ).apply { isToggle = true }
        )

        controls.mControlDataList.add(
            ControlData(
                "Reload",
                intArrayOf(LwjglGlfwKeycode.GLFW_KEY_R, 0, 0, 0),
                "0.82 * ${'$'}{screen_width}",
                "0.34 * ${'$'}{screen_height}",
                58f,
                48f
            )
        )

        controls.mControlDataList.add(
            ControlData(
                "Use",
                intArrayOf(LwjglGlfwKeycode.GLFW_KEY_F, 0, 0, 0),
                "0.73 * ${'$'}{screen_width}",
                "0.46 * ${'$'}{screen_height}",
                54f,
                48f
            )
        )

        controls.mControlDataList.add(
            ControlData(
                "Sprint",
                intArrayOf(LwjglGlfwKeycode.GLFW_KEY_LEFT_SHIFT, 0, 0, 0),
                "0.04 * ${'$'}{screen_width}",
                "0.30 * ${'$'}{screen_height}",
                64f,
                44f
            ).apply { isToggle = true }
        )

        controls.mControlDataList.add(
            ControlData(
                "Plate",
                intArrayOf(LwjglGlfwKeycode.GLFW_KEY_4, 0, 0, 0),
                "0.73 * ${'$'}{screen_width}",
                "0.60 * ${'$'}{screen_height}",
                58f,
                46f
            )
        )

        controls.mControlDataList.add(
            ControlData(
                "TAB",
                intArrayOf(LwjglGlfwKeycode.GLFW_KEY_TAB, 0, 0, 0),
                "0.16 * ${'$'}{screen_width}",
                "0.08 * ${'$'}{screen_height}",
                54f,
                38f
            )
        )
        controls.mControlDataList.add(
            ControlData(
                "ESC",
                intArrayOf(LwjglGlfwKeycode.GLFW_KEY_ESCAPE, 0, 0, 0),
                "0.04 * ${'$'}{screen_width}",
                "0.08 * ${'$'}{screen_height}",
                54f,
                38f
            )
        )
        controls.mControlDataList.add(
            ControlData(
                "Map",
                intArrayOf(LwjglGlfwKeycode.GLFW_KEY_M, 0, 0, 0),
                "0.24 * ${'$'}{screen_width}",
                "0.08 * ${'$'}{screen_height}",
                52f,
                38f
            )
        )

        val weaponDrawer = ControlDrawerData().apply {
            properties = ControlData(
                "Menu",
                intArrayOf(0, 0, 0, 0),
                "0.90 * ${'$'}{screen_width}",
                "0.10 * ${'$'}{screen_height}",
                70f,
                40f
            ).apply {
                bgColor = 0x802C2C2C.toInt()
                strokeColor = 0xCCFFFFFF.toInt()
            }
            orientation = ControlDrawerData.ORIENTATION_DOWN
            buttonProperties.add(
                ControlData("1", intArrayOf(LwjglGlfwKeycode.GLFW_KEY_1, 0, 0, 0), "0", "0", 54f, 40f)
            )
            buttonProperties.add(
                ControlData("2", intArrayOf(LwjglGlfwKeycode.GLFW_KEY_2, 0, 0, 0), "0", "0", 54f, 40f)
            )
            buttonProperties.add(
                ControlData("3", intArrayOf(LwjglGlfwKeycode.GLFW_KEY_3, 0, 0, 0), "0", "0", 54f, 40f)
            )
            buttonProperties.add(
                ControlData("G", intArrayOf(LwjglGlfwKeycode.GLFW_KEY_G, 0, 0, 0), "0", "0", 54f, 40f)
            )
        }
        controls.mDrawerDataList.add(weaponDrawer)
        controls.ensureValid()
        return controls
    }

    fun createDefaultActionPreset(): CustomControls {
        val controls = CustomControls().apply {
            gameName = "Action / RPG"
        }
        controls.mJoystickDataList.add(ControlJoystickData().apply {
            name = "WASD"
            dynamicX = "0.06 * ${'$'}{screen_width}"
            dynamicY = "0.50 * ${'$'}{screen_height}"
            width = 140f
            height = 140f
        })
        controls.mControlDataList.add(
            ControlData("Q", intArrayOf(LwjglGlfwKeycode.GLFW_KEY_Q, 0, 0, 0), "0.75 * ${'$'}{screen_width}", "0.68 * ${'$'}{screen_height}", 56f, 56f).apply { cornerRadius = 100f }
        )
        controls.mControlDataList.add(
            ControlData("E", intArrayOf(LwjglGlfwKeycode.GLFW_KEY_E, 0, 0, 0), "0.82 * ${'$'}{screen_width}", "0.52 * ${'$'}{screen_height}", 56f, 56f).apply { cornerRadius = 100f }
        )
        controls.mControlDataList.add(
            ControlData("R", intArrayOf(LwjglGlfwKeycode.GLFW_KEY_R, 0, 0, 0), "0.90 * ${'$'}{screen_width}", "0.40 * ${'$'}{screen_height}", 58f, 58f).apply { cornerRadius = 100f }
        )
        controls.mControlDataList.add(
            ControlData("Primary", intArrayOf(LwjglGlfwKeycode.SPECIALBTN_MOUSEPRI, 0, 0, 0), "0.86 * ${'$'}{screen_width}", "0.68 * ${'$'}{screen_height}", 72f, 72f).apply {
                cornerRadius = 100f
                passThruEnabled = true
            }
        )
        controls.ensureValid()
        return controls
    }

    fun createArenaShooterPreset(): CustomControls {
        val controls = CustomControls().apply {
            gameName = "Tactical Arena Shooter"
        }
        controls.mJoystickDataList.add(ControlJoystickData().apply {
            name = "WASD"
            dynamicX = "0.06 * ${'$'}{screen_width}"
            dynamicY = "0.50 * ${'$'}{screen_height}"
            width = 144f
            height = 144f
            forwardLock = false
        })
        controls.mControlDataList.add(
            ControlData("Fire", intArrayOf(LwjglGlfwKeycode.SPECIALBTN_MOUSEPRI, 0, 0, 0), "0.84 * ${'$'}{screen_width}", "0.60 * ${'$'}{screen_height}", 74f, 74f).apply {
                cornerRadius = 100f
                passThruEnabled = true
            }
        )
        controls.mControlDataList.add(
            ControlData("ADS", intArrayOf(LwjglGlfwKeycode.SPECIALBTN_MOUSESEC, 0, 0, 0), "0.90 * ${'$'}{screen_width}", "0.42 * ${'$'}{screen_height}", 60f, 52f)
        )
        controls.mControlDataList.add(
            ControlData("Jump", intArrayOf(LwjglGlfwKeycode.GLFW_KEY_SPACE, 0, 0, 0), "0.90 * ${'$'}{screen_width}", "0.74 * ${'$'}{screen_height}", 58f, 58f).apply { cornerRadius = 100f }
        )
        controls.mControlDataList.add(
            ControlData("Walk", intArrayOf(LwjglGlfwKeycode.GLFW_KEY_LEFT_SHIFT, 0, 0, 0), "0.05 * ${'$'}{screen_width}", "0.32 * ${'$'}{screen_height}", 58f, 44f).apply { isToggle = true }
        )
        controls.mControlDataList.add(
            ControlData("Crouch", intArrayOf(LwjglGlfwKeycode.GLFW_KEY_LEFT_CONTROL, 0, 0, 0), "0.75 * ${'$'}{screen_width}", "0.76 * ${'$'}{screen_height}", 60f, 46f).apply { isToggle = true }
        )
        controls.mControlDataList.add(
            ControlData("Q", intArrayOf(LwjglGlfwKeycode.GLFW_KEY_Q, 0, 0, 0), "0.73 * ${'$'}{screen_width}", "0.48 * ${'$'}{screen_height}", 52f, 52f).apply { cornerRadius = 100f }
        )
        controls.mControlDataList.add(
            ControlData("E", intArrayOf(LwjglGlfwKeycode.GLFW_KEY_E, 0, 0, 0), "0.80 * ${'$'}{screen_width}", "0.38 * ${'$'}{screen_height}", 52f, 52f).apply { cornerRadius = 100f }
        )
        controls.mControlDataList.add(
            ControlData("Ult X", intArrayOf(LwjglGlfwKeycode.GLFW_KEY_X, 0, 0, 0), "0.88 * ${'$'}{screen_width}", "0.24 * ${'$'}{screen_height}", 58f, 46f)
        )
        controls.mControlDataList.add(
            ControlData("Reload", intArrayOf(LwjglGlfwKeycode.GLFW_KEY_R, 0, 0, 0), "0.74 * ${'$'}{screen_width}", "0.60 * ${'$'}{screen_height}", 56f, 46f)
        )
        controls.mControlDataList.add(
            ControlData("Buy B", intArrayOf(LwjglGlfwKeycode.GLFW_KEY_B, 0, 0, 0), "0.14 * ${'$'}{screen_width}", "0.08 * ${'$'}{screen_height}", 56f, 38f)
        )
        controls.ensureValid()
        return controls
    }

    fun createMobaArpgPreset(): CustomControls {
        val controls = CustomControls().apply {
            gameName = "MOBA / ARPG"
        }
        controls.mJoystickDataList.add(ControlJoystickData().apply {
            name = "Move"
            dynamicX = "0.06 * ${'$'}{screen_width}"
            dynamicY = "0.52 * ${'$'}{screen_height}"
            width = 144f
            height = 144f
        })
        controls.mControlDataList.add(
            ControlData("Atk", intArrayOf(LwjglGlfwKeycode.SPECIALBTN_MOUSEPRI, 0, 0, 0), "0.86 * ${'$'}{screen_width}", "0.68 * ${'$'}{screen_height}", 74f, 74f).apply { cornerRadius = 100f }
        )
        controls.mControlDataList.add(
            ControlData("Q", intArrayOf(LwjglGlfwKeycode.GLFW_KEY_Q, 0, 0, 0), "0.74 * ${'$'}{screen_width}", "0.74 * ${'$'}{screen_height}", 54f, 54f).apply { cornerRadius = 100f }
        )
        controls.mControlDataList.add(
            ControlData("W", intArrayOf(LwjglGlfwKeycode.GLFW_KEY_W, 0, 0, 0), "0.77 * ${'$'}{screen_width}", "0.54 * ${'$'}{screen_height}", 54f, 54f).apply { cornerRadius = 100f }
        )
        controls.mControlDataList.add(
            ControlData("E", intArrayOf(LwjglGlfwKeycode.GLFW_KEY_E, 0, 0, 0), "0.84 * ${'$'}{screen_width}", "0.42 * ${'$'}{screen_height}", 54f, 54f).apply { cornerRadius = 100f }
        )
        controls.mControlDataList.add(
            ControlData("R Ult", intArrayOf(LwjglGlfwKeycode.GLFW_KEY_R, 0, 0, 0), "0.91 * ${'$'}{screen_width}", "0.32 * ${'$'}{screen_height}", 58f, 58f).apply { cornerRadius = 100f }
        )
        controls.mControlDataList.add(
            ControlData("D", intArrayOf(LwjglGlfwKeycode.GLFW_KEY_D, 0, 0, 0), "0.67 * ${'$'}{screen_width}", "0.74 * ${'$'}{screen_height}", 46f, 46f).apply { cornerRadius = 100f }
        )
        controls.mControlDataList.add(
            ControlData("F", intArrayOf(LwjglGlfwKeycode.GLFW_KEY_F, 0, 0, 0), "0.69 * ${'$'}{screen_width}", "0.58 * ${'$'}{screen_height}", 46f, 46f).apply { cornerRadius = 100f }
        )
        controls.mControlDataList.add(
            ControlData("Shop B", intArrayOf(LwjglGlfwKeycode.GLFW_KEY_B, 0, 0, 0), "0.06 * ${'$'}{screen_width}", "0.10 * ${'$'}{screen_height}", 62f, 38f)
        )
        controls.ensureValid()
        return controls
    }

    fun createMinecraftJavaPreset(): CustomControls {
        val controls = CustomControls().apply {
            gameName = "Minecraft Java"
        }
        controls.mJoystickDataList.add(ControlJoystickData().apply {
            name = "WASD"
            dynamicX = "0.06 * ${'$'}{screen_width}"
            dynamicY = "0.48 * ${'$'}{screen_height}"
            width = 144f
            height = 144f
            forwardLock = true
        })
        controls.mControlDataList.add(
            ControlData("Break", intArrayOf(LwjglGlfwKeycode.SPECIALBTN_MOUSEPRI, 0, 0, 0), "0.83 * ${'$'}{screen_width}", "0.56 * ${'$'}{screen_height}", 70f, 70f).apply {
                cornerRadius = 100f
                passThruEnabled = true
            }
        )
        controls.mControlDataList.add(
            ControlData("Use", intArrayOf(LwjglGlfwKeycode.SPECIALBTN_MOUSESEC, 0, 0, 0), "0.91 * ${'$'}{screen_width}", "0.42 * ${'$'}{screen_height}", 64f, 56f)
        )
        controls.mControlDataList.add(
            ControlData("Jump", intArrayOf(LwjglGlfwKeycode.GLFW_KEY_SPACE, 0, 0, 0), "0.90 * ${'$'}{screen_width}", "0.70 * ${'$'}{screen_height}", 64f, 56f).apply {
                cornerRadius = 100f
            }
        )
        controls.mControlDataList.add(
            ControlData("Sneak", intArrayOf(LwjglGlfwKeycode.GLFW_KEY_LEFT_SHIFT, 0, 0, 0), "0.74 * ${'$'}{screen_width}", "0.72 * ${'$'}{screen_height}", 64f, 48f).apply {
                isToggle = true
            }
        )
        controls.mControlDataList.add(
            ControlData("Inv E", intArrayOf(LwjglGlfwKeycode.GLFW_KEY_E, 0, 0, 0), "0.14 * ${'$'}{screen_width}", "0.08 * ${'$'}{screen_height}", 56f, 38f)
        )
        controls.mControlDataList.add(
            ControlData("Drop Q", intArrayOf(LwjglGlfwKeycode.GLFW_KEY_Q, 0, 0, 0), "0.73 * ${'$'}{screen_width}", "0.48 * ${'$'}{screen_height}", 54f, 44f)
        )
        controls.mControlDataList.add(
            ControlData("ESC", intArrayOf(LwjglGlfwKeycode.GLFW_KEY_ESCAPE, 0, 0, 0), "0.04 * ${'$'}{screen_width}", "0.08 * ${'$'}{screen_height}", 54f, 38f)
        )
        controls.mControlDataList.add(
            ControlData("F3", intArrayOf(LwjglGlfwKeycode.GLFW_KEY_F3, 0, 0, 0), "0.23 * ${'$'}{screen_width}", "0.08 * ${'$'}{screen_height}", 50f, 38f)
        )
        controls.mControlDataList.add(
            ControlData("F5", intArrayOf(LwjglGlfwKeycode.GLFW_KEY_F5, 0, 0, 0), "0.31 * ${'$'}{screen_width}", "0.08 * ${'$'}{screen_height}", 50f, 38f)
        )
        val hotbar = ControlDrawerData().apply {
            properties = ControlData("Hotbar", intArrayOf(0, 0, 0, 0), "0.88 * ${'$'}{screen_width}", "0.08 * ${'$'}{screen_height}", 74f, 38f)
            orientation = ControlDrawerData.ORIENTATION_DOWN
            for (slot in 1..5) {
                buttonProperties.add(
                    ControlData(slot.toString(), intArrayOf(LwjglGlfwKeycode.GLFW_KEY_0 + slot, 0, 0, 0), "0", "0", 48f, 38f)
                )
            }
        }
        controls.mDrawerDataList.add(hotbar)
        controls.ensureValid()
        return controls
    }

    fun createBlankCanvasPreset(): CustomControls {
        return CustomControls().apply {
            gameName = "Blank Canvas"
            ensureValid()
        }
    }
}
