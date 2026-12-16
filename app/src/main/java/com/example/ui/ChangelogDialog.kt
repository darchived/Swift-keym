package com.example.ui

import android.net.Uri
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.input.ShizukuHelper
import com.example.ui.theme.BgDarkGrey
import com.example.ui.theme.BorderGrey
import com.example.ui.theme.MutedGrey
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SoftWhite
import com.example.ui.theme.SurfaceElevatedGrey
import com.example.ui.theme.SurfaceGrey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private data class ChangelogRelease(
    val version: String,
    val tag: String,
    val items: List<String>
)

private val CHANGELOG_RELEASES = listOf(
    ChangelogRelease(
        version = "v1.1.0-fixing03",
        tag = "Latest Mouse Click Naming & Controller-to-KBM Fix",
        items = listOf(
            "[FIXES] Mouse Click (MB1) & Right Click (MB2) Labels: Renamed primary and secondary mouse bind labels across the Keycode table, Visual Bind Picker, Mouse diagram, and Side Editor from 'Mouse Left / Mouse Right' to 'Mouse Click (MB1)' and 'Right Click (MB2)' with automatic slot-0 name syncing.",
            "[FIXES] Smooth Controller to Keyboard & Mouse Switching: Switching from a Controller preset back to any Keyboard & Mouse layout now resets held triggers/sticks, disables leftover Controller R-Pad and Gamepad Aim Look surfaces, restores Virtual Mouse Pad edit sizing, and keeps Shoot/Aim/HUD buttons responsive.",
            "[FIXES] Hardened Virtual Mouse & Keyboard /dev/uinput Injection: Added lazy FD recovery and retry on stale mouse/keyboard FDs in ShizukuInputService and prevented failed writes from permanently locking mouseButtonState (MB1/MB2)."
        )
    ),
    ChangelogRelease(
        version = "v1.1.0-fixing02",
        tag = "Latest Controller Shoot-While-Aiming & Input Conflict Fix",
        items = listOf(
            "[FIXES] Camera Freezes While Holding Shoot in Controller Mode: Stopped background Mouse Anti-Recoil EV_REL & Pointer Capture injection from firing simultaneously while shooting in Controller mode (Gamepad Aim Look, R-Pad, R-Stick, or RT/LT), which previously locked out Controller Right-Stick camera movement until Shoot was released.",
            "[FIXES] Aim While Holding Shoot Button (Pass-Thru to Right Stick): Fixed Shoot button pass-thru drag forwarding in Gamepad Aim Look and R-Pad modes so sliding your thumb while pressing Shoot smoothly drives Gamepad Right Stick (ABS_RX/ABS_RY) instead of falling back to Mouse or dropping deltas.",
            "[FIXES] R-Pad & Virtual Mouse Mode Isolation + Smoother Shoot Clicks: Automatically disables Virtual Mouse Aim Look when turning on R-Pad (and vice versa), defaults newly spawned RT/Fire buttons to pass-thru enabled, and removes full-screen TouchRipple window relayout churn on Shoot presses."
        )
    ),
    ChangelogRelease(
        version = "v1.1.0-fixing",
        tag = "Latest Level Camera Aiming & Controller Anti-Recoil UI",
        items = listOf(
            "[FIXES] Level Left-Right Turning (Fixed UP/DOWN Camera Jerks): Added horizontal swipe Y-wobble suppression, cross-axis noise gating in deadzone floor projection, and vertical edge-hold guards so swiping left-to-right never snaps the camera up or down.",
            "[FIXES] Butter-Smooth Zero-Lag Look Response: Added dt-normalized swipe velocity with continuous inter-frame stick hold in Gamepad Aim Look and lowered mouse smoothing latency so looking around feels instant without rubber-banding.",
            "[ADDITIONS] MOUSE | CONTROLLER Anti-Recoil Switcher & Controller Testing Pad: Added unified Toggle Anti-Recoil ON/OFF, prominent MOUSE | CONTROLLER selector, Off / Low / Med / High presets, Controller Recoil Strength, deadzone-cleared right-stick recoil compensation (ABS_RX/ABS_RY), and interactive Controller Testing Pad with live R-Stick gauge in both Main App and Cogwheel Drawer."
        )
    ),
    ChangelogRelease(
        version = "v1.1.0",
        tag = "Continuous 360° Controller Turning Fix",
        items = listOf(
            "[FIXES] Unlimited 360° Controller Turning (Fixed ~180° Bezel Stop): Added Edge-Hold Continuous Rotation to both Gamepad Aim Look and R-Pad so holding your thumb near any edge continues turning smoothly past 180° without ever forcing you to lift and re-touch.",
            "[FIXES] Eliminated 60Hz 16ms Mid-Swipe Stick Dropouts: Increased right-stick idle reset watchdog from 16ms to 48ms so 60Hz touch frames no longer snap ABS_RX/ABS_RY to zero between moves.",
            "[FIXES] Controller Deadzone Compensation & Slow-Turn Fix: Added radial deadzone floor compensation (applyDeadzoneFloor) and removed sticky micro-slowdown clamping in Gamepad Aim mode so slow/steady turns always clear game deadzones smoothly.",
            "[FIXES] Edge Back-Gesture & Multi-Touch Recovery: Added Android API 29+ System Gesture Exclusion Rects on AimSwipeZoneView, R-Pad, and Virtual Joysticks to stop system back gestures from cancelling turns at the screen edge, plus automatic pointer recovery on multi-touch transitions."
        )
    ),
    ChangelogRelease(
        version = "v1.0.7-new",
        tag = "Latest Anti-Recoil Engine & Aim Assist Removed",
        items = listOf(
            "[ADDITIONS] Anti-Recoil Engine for Keyboard & Gamepad: Added Master Anti-Recoil ON/OFF switch, Keyboard & Mouse Recoil switch, and Gamepad / Controller Recoil switch.",
            "[ADDITIONS] Gamepad Right-Stick Recoil Compensation (ABS_RX, ABS_RY): Virtual controller anti-recoil automatically pulls down right analog stick with 3-stage curve (Early 0–350ms, Mid 350–1200ms, Late 1200ms+), horizontal drift comp, kick boost, ADS-only trigger gating, and adjustable 0.2x–2.0x strength multiplier.",
            "[REMOVALS] Aim Assist Area Completely Removed: Removed AI FOV circle, AI tracking terminal, AI vision processor, and all aim-assist UI cards as requested.",
            "[FIXES] Clean Input Engine: Preserved Color.argb(1, 0, 0, 0) compositor touch capture fix and unified right-side swipe surface for seamless aiming."
        )
    ),
    ChangelogRelease(
        version = "v1.0.9-fixed",
        tag = "Latest Unified Swipe Surface & Compositor Fix",
        items = listOf(
            "[FIXES] Swipe Zones SurfaceFlinger Compositor Fix: Set swipe zones background color in Play Mode to Color.argb(1, 0, 0, 0) (alpha = 1, 99.6% invisible to the human eye), preventing modern Android SurfaceFlinger and InputDispatcher from optimizing out the overlay as an empty pass-through window so finger drags are captured reliably.",
            "[FIXES] Merged Unified Right-Side Aim Swipe Surface: Eliminated overlapping competing windows between Virtual Mouse Pad and Gamepad Aim Look. A single unified right-half Aim Swipe Surface routes to fd_mouse (REL_X, REL_Y) when Virtual Mouse is active, and to fd_gamepad (ABS_RX, ABS_RY) when Gamepad Aim Look is active, automatically turning the opposing mode OFF to eliminate touch theft.",
            "[ADDITIONS] Live Telemetry Swiping Delta Feedback: Top-left live status pill dynamically shows real-time touch delta feedback (e.g., RX/RY: +XX,-YY or MX/MY: +XX,-YY) while swiping for instant visual confirmation of input injection.",
            "[VERIFICATIONS] Native uinput EV_ABS & EV_REL Dispatch: Verified injectGamepadSticks and injectMouseMove write correct Linux input events with SYN_REPORT synchronization."
        )
    ),
    ChangelogRelease(
        version = "v1.0.8-news",
        tag = "Previous Pro Controller & Anti-Recoil Engine Update",
        items = listOf(
            "[ADDITIONS] Gamepad / Controller Anti-Recoil Engine (ABS_RX / ABS_RY): Full 3-stage anti-recoil (Early 0–350ms, Mid 350–1200ms, Late 1200ms+) working natively in Gamepad mode on virtual right stick axes, with weapon slot G1/G2 profiles, horizontal drift compensation, ADS-Only trigger gating, adjustable 0.2x–2.0x strength multiplier, additive R-Pad blending, and immediate zero stick drift reset on RT/MB1 lift.",
            "[ADDITIONS] Analog Deadzone Compensation (\"Anti-Deadzone\" 0%–25%): Eliminates controller stick slop and dead zones for ultra-crisp response.",
            "[ADDITIONS] Custom Right-Stick Response Curves (Standard, Linear, Dynamic): Choose precise aiming curves tailored for competitive FPS tracking.",
            "[ADDITIONS] Hair-Trigger Mode (LT/RT Instant 255 Snap): Instantly registers full trigger actuation at the slightest pull for zero latency firing.",
            "[ADDITIONS] RT Rapid-Fire Burst Mode (Turbo RT + CPS Slider 4–15): Automatically pulses semi-automatic weapons at configurable clicks per second.",
            "[ADDITIONS] ADS Micro-Strafe Assist: Oscillates left stick ABS_X ±15% every 220ms when aiming down sights and movement stick is idle.",
            "[ADDITIONS] Auto-Drop-Shot & Crouch-Strafe Combat Fire: Automatically drops to prone or crouch-strafes the moment you engage firing.",
            "[ADDITIONS] Dual-Stage Left Stick Walk vs Tactical Sprint Ring: Inner 60% = 50% walk speed, outer 85%+ = 100% sprint + automatic L3 tactical sprint pulse.",
            "[ADDITIONS] Bumper-Jumper & Tactical Paddle Quick-Swap: Instantly remap controller layouts between Default, Tactical, and Bumper Jumper.",
            "[ADDITIONS] Virtual Controller Rumble Feedback (EV_FF -> Phone Haptics): Forwards in-game force-feedback rumble events directly to device haptic vibration motors.",
            "[CHANGES] Expanded Cogwheel Gear Menu & Floating Controls: Added comprehensive pro-controller settings drawer with intuitive toggles and fine-tuned sliders.",
            "[FIXES] uinput Force Feedback Capabilities: Enabled EV_FF and FF_RUMBLE bits on virtual gamepad uinput device descriptors."
        )
    ),
    ChangelogRelease(
        version = "v1.0.7-fixed",
        tag = "Previous Hotfix Release",
        items = listOf(
            "[FIXES] AI Aim Assist Phantom Cursor Movement: Fixed mouse cursor snapping/moving wildly when no enemy is on screen by masking #69F0AE self-overlay lock rings, tightening CV foreground contrast/density gates, rejecting non-human ML Kit categories (Home good / Food / Plant / Place), and requiring corroborated ML Pose landmarks.",
            "[FIXES] R-Pad Swipe Surface Toggle & Play-Mode Visibility Bug: Fixed R-Pad acting like a visible \"R-Pad Swipe Surface ON/OFF\" toggle button—R-Pad is now 100% transparent with zero border/text in Play Mode, attaches a continuous OnTouchListener with 3px touch slop + 16ms zero-drift center reset, and auto-migrates any legacy R-Pad button.",
            "[FIXES] Warzone & GeForce NOW Virtual Gamepad Recognition: Configured /dev/uinput with Microsoft Xbox 360 USB identity (0x045e / 0x028e / 0x0110), UI_DEV_SETUP + UI_ABS_SETUP ioctls, digital + analog triggers (BTN_TL2/BTN_TR2 + ABS_Z/ABS_RZ), and removed BTN_TOUCH conflict so Android EventHub recognizes the controller immediately.",
            "[CHANGES] Smoother AI Aim Steering & HUD Safety Guards: Tuned exponential smoothing deadzone and step gain for jitter-free center tracking, and paused AI steering whenever HUD is hidden, in Edit Mode, Free-Look, or Screen Calibration.",
            "[ADDITIONS] Automated Regression Coverage: Added Robolectric verification for zero phantom movement on empty/UI scenes, continuous R-Pad Play Mode touch tracking, and LT/RT uinput button mappings."
        )
    ),
    ChangelogRelease(
        version = "v1.0.6-new",
        tag = "Previous Controller & Visual Picker Update",
        items = listOf(
            "[ADDITIONS] Full Virtual Gamepad (/dev/uinput SwiftKeyM-VirtualGamepad): Hardware-level virtual Xbox/controller device supporting A/B/X/Y, LB/RB, analog LT/RT triggers, Left & Right analog sticks (ABS_X/Y/RX/RY), L3/R3 stick clicks, 8-way Integrated D-Pad, Touchpad click, Select, Home, Menu, Share, and Mic Mute.",
            "[ADDITIONS] Gamepad Aim Look Toggle (Controller Icon): Top floating bar and settings drawer toggle that routes right-side swipe aiming to the Virtual Gamepad Right Stick with 16ms zero-drift center reset.",
            "[ADDITIONS] Resizable R-Pad Swipe Surface: Flat, rectangular swipe touchpad with a bold \"R\" emblem and corner resize grip in Edit Mode, invisible Play Mode overlay, and preset JSON geometry persistence.",
            "[ADDITIONS] Interactive Gaming Mouse Diagram & Side Buttons (MB4 / MB5): Tap Left/Right/Middle Click, Scroll Up/Down, Forward Side (MB4 / BTN_SIDE), Back Side (MB5 / BTN_EXTRA), or spawn the Virtual Mouse Pad.",
            "[CHANGES] 3-Tab Visual Bind Picker (KEYB | GAMEPAD | MOUSE): Upgraded into a clean Grey & White modal featuring the full QWERTY keyboard, custom Canvas controller vector icons, and clickable top-down gaming mouse diagram.",
            "[FIXES] Screen Projection Portrait/Landscape Lock Bug: Added live DisplayListener orientation monitoring in ScreenAssistService so capture buffers and VirtualDisplay resize properly from portrait launcher screens into landscape games."
        )
    ),
    ChangelogRelease(
        version = "v1.0.5-aim-assist",
        tag = "Previous Aim-Assist Upgrade",
        items = listOf(
            "[ADDITIONS] 3-Step Screen Calibration Wizard: Interactive overlay that lets you tap your in-game reticle and test display scale to accurately map screen coordinates to mouse movement across all screen sizes and ultrawide aspect ratios.",
            "[ADDITIONS] Maximum Target Distance Slider (10m–150m): Configurable distance filter comparing ML Kit depth and bounding height to ignore enemies that are too far away or hidden behind walls and cover.",
            "[ADDITIONS] Aim Smoothing Factor Slider (1.0 to 10.0): Fine-tune between snappy, instant tracking (1.0) and high-damping anti-jitter smoothing (10.0) in both the in-game HUD drawer and main app.",
            "[ADDITIONS] Distance & Calibration Live Telemetry: View real-time target distance (~Xm) and calibration scale status directly inside the in-game terminal.",
            "[CHANGES] System.nanoTime() Dynamic Velocity: Mouse movement and aim-assist steering now calculate velocity with nanosecond precision rather than fixed ticks, eliminating micro-stutters during camera turns.",
            "[CHANGES] Smart Closest-Target Selection: AI models automatically prioritize and track whichever enemy inside your FOV circle is closest to your crosshair.",
            "[CHANGES] APK Size Under 70 MB: Compressed native libraries so the app installs faster and syncs cleanly with GitHub without size limit errors.",
            "[FIXES] Camera Cursor-Flashing & Stutter: Removed idle keep-alive pulses in 3D Look mode so GeForce NOW maintains pointer capture without the mouse cursor flashing.",
            "[FIXES] Leftover Ghost Mouse Pad on Shutdown: Completely clears all overlay windows and virtual pads from screen when turning off the service.",
            "[FIXES] Shizuku Disconnect Stability: Protected all input calls with crash guards so disconnecting Shizuku never freezes or crashes the overlay."
        )
    ),
    ChangelogRelease(
        version = "v1.0.4-bugd-fixed",
        tag = "Previous Major Upgrade",
        items = listOf(
            "FOV Circle AI Person Assist (1–250px): Completely rebuilt AI Aim Assist gated behind Screen Projection grant, detecting persons strictly inside the FOV circle via on-device ML Kit Pose + 30fps CV, with AI Status (ONLINE/OFFLINE), Aim Assist ON/OFF, Levels (Low 0.5 / Med 1.0 / High 5.0), Ignore Teammates, FOV Opacity (0=Visible to 1=Invisible), and Live Tracking Terminal.",
            "Global Crash Guard & Crash Log Viewer: Registered SwiftKeyMApp uncaught exception guard logging to files/last_crash.txt with a 'View Last Crash Log' button on the main screen, plus DeadObjectException/binder-dead guards across all Shizuku IPC calls.",
            "Camera Stutter & Pointer Capture Fix: Removed 1500ms idle keep-alive pulses in 3D Look mode so GeForce NOW keeps pointer capture cleanly, expanded invisible right-65% Aim Swipe Zone, hid Virtual Mouse Pad chrome in Play Mode, and added 2-sample velocity smoothing.",
            "Zero Ghost Windows on Shutdown: Master activeOverlayViews tracker with removeAllOverlayViewsSafely() clears every overlay window immediately on Turn Off / onDestroy.",
            "Built-In Shizuku APK Installer & Diagnostics: Added 'Install Update APK via Shizuku' directly on MainActivity to install APK updates bypassing Play Protect & Android Restricted Settings."
        )
    ),
    ChangelogRelease(
        version = "v1.0.3-fixed-crash",
        tag = "Critical Hotfix",
        items = listOf(
            "Fixed Screen Capture 2–3s Crash (Android 14+): Eliminated illegal VirtualDisplay recreation on onCapturedContentResize by using virtualDisplay.resize() in place to obey Android 14 single-use MediaProjection requirements.",
            "Zero-Padded Direct Image Buffer Copy: Added safe zero-padding buffer for ImageReader RGBA_8888 plane reading, eliminating 'Buffer not large enough for pixels' IllegalArgumentException on devices with row padding gaps.",
            "Fail-Safe Resilient ML Kit OCR: Wrapped text recognition initialization and task callbacks with try-catch and failure listeners to prevent crashes on non-GMS devices, and eliminated premature in-flight bitmap recycling."
        )
    ),
    ChangelogRelease(
        version = "v1.0.2-fixed",
        tag = "Hotfix Release",
        items = listOf(
            "Persistent Full-Time Virtual Mouse Cursor: fd_mouse stays permanently open while Virtual Mouse is ON, paired with a 1500ms background zero-delta keep-alive pulse and immediate pulses on ACTION_DOWN / ACTION_UP so the cursor never disappears when lifting your finger.",
            "Zero Swipe Lag Spikes (Batched uinput + Dedicated 120Hz Thread): Single-syscall struct input_event batch writes in uinput_helper.c plus a dedicated urgent-display HandlerThread 8ms (120Hz) coalescing flush loop for both Aim Swipe Zone and pass-through buttons.",
            "True Physical-Mouse Behavior: Pure relative REL_X / REL_Y deltas work identically across desktop/lobby cursor navigation (tap MB1 to click) and captured 3D camera rotation in-game."
        )
    ),
    ChangelogRelease(
        version = "v1.0.1-fixed",
        tag = "Hotfix Release",
        items = listOf(
            "AI Screen Vision Aim Assist (Macro) & Live Terminal: Real-time screen vision with Off / Low / Med / High presets (0.5–5.0), Warzone teammate squad-marker exclusion, crosshair proximity activation gate, bundled offline ML Kit nametag OCR, and live telemetry terminal.",
            "Full-Time Virtual Mouse with 3D Look + Cursor Mode: Seamless switching between 3D Aim Look Mode and Cursor / Menu Mode, plus Floating Eye (👁) View.GONE / View.VISIBLE toggling that preserves all control positions.",
            "Zero-Conflict Touch + Gyro Additive Blending: Touch swipe deltas and hardware gyroscope deltas merge additively into the unified 120Hz (8ms) float remainder accumulator with 3px touch slop and zero camera jumps on ACTION_DOWN.",
            "Clean Play Protect Release Signing: Non-debuggable release build with verified /dev/uinput teardown in OverlayService.onDestroy() so the system soft keyboard always restores cleanly."
        )
    ),
    ChangelogRelease(
        version = "v1.0.0-Released",
        tag = "Official Release",
        items = listOf(
            "Play Protect & Restricted Settings Hardening: Non-debuggable production release build, zero internet/storage/install permissions, Privacy & Safety Transparency sheet, and Shizuku self-update installer (pm install -i com.android.vending).",
            "Per-App Game Library & Auto-Switch Hub: Link installed games to specific .json HUD presets, launch with 1 tap, and optionally auto-hide the overlay outside the game.",
            "SKM1:// Share Codes & Full .skm Backup Bundles: Export or import all presets, macros, game links, and aim/gyro settings cleanly.",
            "Advanced Controls & Live HUD Pill: Snap-to-grid + alignment guides (Snap All / Center H & V), Layer Shift (Fn), Dual-Action Tap/Hold, 8-Way Radial Quick Wheel, Scroll Wheel Strip, Free-Look button, Quick 90°/180° turns, Auto-Sprint badge, Edge-Guard bezel rejection, and Live Input HUD Pill with ⚡ Release All Keys.",
            "Pro Aiming & 3-Stage Anti-Recoil Engine: Per-axis Sens X & Y, Scope Zoom levels (1x / 2x–4x / 6x+), smooth ADS transition ramp, optional Inertia Glide, Touch-to-Gyro Hybrid Blending, Dual Weapon Slots (G1/G2 auto-switched by 1/2), 3-Stage Timeline Recoil (Early/Mid/Late + Drift X), and Interactive Live Recoil Test Pad.",
            "Pro Macro & Combo Builder: Live recorder, On-Press & On-Release sequence editor, ADS/Sprint conditions, rapid-fire loops with ±humanizer jitter, cooldowns, interrupt cancellation, dry-run step debugger, and macro JSON export/import."
        )
    ),
    ChangelogRelease(
        version = "v1.8.0",
        tag = "Legacy",
        items = listOf(
            "Fixed Aim Zone Camera Jump Bug: Zero movement on ACTION_DOWN/ACTION_POINTER_DOWN, 3px touch slop filter (stationary taps move camera by 0), full accumulator & pointer reset on lift, and pure EV_REL mouse verification.",
            "Draggable Floating QWERTY Keyboard: Added Top Drag Header Bar (⠿ Drag Keyboard / ✕ Close) so you can move the virtual keyboard anywhere on screen with saved position persistence.",
            "Pass-Through Button Stability: Added 3px touch slop filtering on pass-through buttons (e.g. Shoot) so quick taps never nudge the camera."
        )
    ),
    ChangelogRelease(
        version = "v1.7.0",
        tag = "Stable",
        items = listOf(
            "Ultra-Fine Sub-Pixel Anti-Recoil (0.00–3.00 in 0.05 steps): Micro-decimal downward pull routed through the 120Hz sub-pixel float accumulator—eliminates harsh over-pulling at low settings.",
            "1-Tap Recoil Presets: Instant switching between Off (0.00), Low / SMG (0.15), Med / AR (0.35), and High / LMG (0.65).",
            "Horizontal Drift Compensation (-1.50 to +1.50): Counter left or right barrel drift while spraying full-auto.",
            "Initial Kick Boost (0%–100% for first 350ms): Extra downward compensation for the initial 3–5 bullet muzzle climb.",
            "Smart Thumb Override: Automatically subtracts manual downward thumb drag from auto-recoil pull to prevent over-pulling.",
            "CODM-Style Sticky Aim Velocity Curve: Tunable micro-tracking friction (0.30x–0.85x) on micro thumb adjustments for precision target tracking.",
            "Separate ADS / Scope Sensitivity Multiplier (0.30x–1.20x): Hipfire stays fast for turning while scoped aiming slows down for pinpoint accuracy."
        )
    ),
    ChangelogRelease(
        version = "v1.6.2",
        tag = "Stable",
        items = listOf(
            "120Hz (8ms) Aim Coalescing & Sub-Pixel Accumulator: Eliminates swipe micro-stutters and AIDL IPC flooding while preserving fractional precision.",
            "Elevated Shizuku input thread priority (THREAD_PRIORITY_URGENT_DISPLAY) for zero-latency camera look.",
            "Head-Level Horizontal Stabilizer (0%–80%): Dampens accidental vertical wobble during fast turns to keep crosshairs locked at head height.",
            "CODM Speed Acceleration (1.0x–3.0x): Dynamic flick curve allowing 1:1 micro-precision on slow drags and instant 180° turns on fast flicks.",
            "Anti-Recoil Pull-Down (0–20): Automatic 16ms downward compensation while holding Shoot (MB1) for steady full-auto spray control."
        )
    ),
    ChangelogRelease(
        version = "v1.6.1",
        tag = "Stable",
        items = listOf(
            "CRITICAL FIX: Fully restored physical and on-screen soft keyboard usability immediately upon stopping the overlay service.",
            "Enforced immediate uinput device teardown and secure settings synchronization (show_ime_with_hard_keyboard = 1) on service shutdown.",
            "Brand new Floating QWERTY Typing Keyboard (⌨) window and quick toggle buttons."
        )
    ),
    ChangelogRelease(
        version = "v1.6.0",
        tag = "Stable",
        items = listOf(
            "Brand new Floating QWERTY Typing Keyboard (⌨) window for in-game text input, chat, and shortcuts.",
            "Quick keyboard toggle button added directly to both the top floating bar and the Cogwheel menu.",
            "Robust soft keyboard restoration and uinput cleanup when stopping the overlay service."
        )
    ),
    ChangelogRelease(
        version = "v1.5.0",
        tag = "Stable",
        items = listOf(
            "Split /dev/uinput into two separate virtual devices (SwiftKeyM-VirtualMouse and SwiftKeyM-VirtualKeyboard) to fix Android EventHub classification bug where mouse axes suppressed keyboard events.",
            "All WASD joystick movement, keyboard keys, and function shortcuts now inject perfectly into GeForce NOW without being ignored.",
            "Retained permanent swiftkeym-fixed.jks signing configuration for seamless in-place updates."
        )
    ),
    ChangelogRelease(
        version = "v1.4.0",
        tag = "Stable",
        items = listOf(
            "Configured fixed static signing key (swiftkeym-fixed.jks) and debug assemble targets for flawless in-place updates without install errors.",
            "Registered full Linux keyboard keycodes (1..248) in /dev/uinput so all keyboard buttons and WASD joysticks inject correctly.",
            "Fixed Eye Show/Hide button to retain button view states in WindowManager without permanent removal.",
            "Embedded custom button icons as portable Base64 strings in JSON controlmap exports so images never break across installs.",
            "Auto-fit & scale custom button images using FIT_XY scaling to perfectly match button dimensions."
        )
    ),
    ChangelogRelease(
        version = "v1.3.0",
        tag = "Gear Menu & uinput",
        items = listOf(
            "Replaced overlay AlertDialogs with a native WindowManager Floating Settings Drawer so tapping the top Gear (⚙) menu never crashes or resets the HUD.",
            "Added FLAG_SPLIT_TOUCH across every floating window and multi-pointer tracking on Shoot/Scope/Joystick/Aim Zone so holding fire or ADS never freezes camera aiming.",
            "Added kernel /dev/uinput virtual USB Mouse & Keyboard driver (BTN_LEFT 0x110, BTN_RIGHT 0x111, REL_X/REL_Y, KEY_*) with SOURCE_MOUSE_RELATIVE fallback for GeForce NOW MB1/MB2 & 3D look."
        )
    ),
    ChangelogRelease(
        version = "v1.2.0",
        tag = "Gyro & Crosshair",
        items = listOf(
            "Hardware Gyroscope aiming engine (Always On, ADS Only, Firing Only, X/Y sensitivity, axis inversion, anti-shake smoothing).",
            "Quick-Aim and Quick-Gyro floating toggles plus bindable Toggle Gyro HUD key.",
            "Pass-through Custom Center Crosshair overlay with 4 reticle styles.",
            "Sequential 4-slot Multi-Action button combos, 12ms tactile haptics, and position locking.",
            "Auto-pause Aim Swipe Zone when opening menus via ESC, Tab, or M."
        )
    ),
    ChangelogRelease(
        version = "v1.1.0",
        tag = "Live Overlay",
        items = listOf(
            "Zero screen-freeze detached window architecture with individual control windows.",
            "Live in-game Settings Cogwheel menu with preset switching and + Create New Preset.",
            "Minecraft Java and Blank Canvas built-in presets plus Turn Off Service confirmation."
        )
    ),
    ChangelogRelease(
        version = "v1.0.0",
        tag = "Foundation",
        items = listOf(
            "Shizuku privileged input bridge for non-root key, mouse, scroll, and delta look injection.",
            "Global HUD opacity slider, visual touch ripple feedback, and restricted-settings Shizuku unlock."
        )
    )
)

@Composable
fun ChangelogDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var updateStatus by remember { mutableStateOf<String?>(null) }

    val apkPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        if (!ShizukuHelper.isShizukuAvailable() || !ShizukuHelper.hasPermission()) {
            Toast.makeText(context, "Authorize Shizuku first to self-update.", Toast.LENGTH_LONG).show()
            return@rememberLauncherForActivityResult
        }
        updateStatus = "Staging APK & running pm install via Shizuku..."
        scope.launch {
            val outFile = withContext(Dispatchers.IO) {
                val baseDir = context.externalCacheDir ?: context.cacheDir
                val target = File(baseDir, "swiftkeym_update.apk")
                context.contentResolver.openInputStream(uri)?.use { input ->
                    target.outputStream().use { output -> input.copyTo(output) }
                }
                target
            }
            ShizukuHelper.executeShellCommandAsync(
                context,
                "pm install -i com.android.vending -r \"${outFile.absolutePath}\""
            ) { result ->
                updateStatus = if (result.isSuccess) {
                    "✓ Installed with Play-store attribution (restricted settings bypassed)."
                } else {
                    "Install failed (${result.exitCode}): ${result.output}"
                }
            }
        }
    }

    val versionLabel = if (BuildConfig.VERSION_NAME.startsWith("v")) {
        BuildConfig.VERSION_NAME
    } else {
        "v${BuildConfig.VERSION_NAME}"
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceGrey,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "What's New in Swift KeyM",
                        style = MaterialTheme.typography.titleMedium,
                        color = PureWhite,
                        fontWeight = FontWeight.Bold
                    )
                    Surface(
                        color = SurfaceElevatedGrey,
                        shape = RoundedCornerShape(6.dp),
                        border = BorderStroke(1.dp, PureWhite.copy(alpha = 0.6f))
                    ) {
                        Text(
                            text = versionLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = PureWhite,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
                Text(
                    text = "Created by St3rlight • Team StarDevs",
                    style = MaterialTheme.typography.labelMedium,
                    color = MutedGrey
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 390.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = BgDarkGrey,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, PureWhite.copy(alpha = 0.35f))
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                apkPickerLauncher.launch(arrayOf("application/vnd.android.package-archive", "*/*"))
                            },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, PureWhite.copy(alpha = 0.6f))
                        ) {
                            Text(
                                text = "Self-Update via Shizuku (Bypass Restricted Settings)",
                                color = PureWhite,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        if (!updateStatus.isNullOrBlank()) {
                            Text(
                                text = updateStatus ?: "",
                                style = MaterialTheme.typography.labelSmall,
                                color = SoftWhite
                            )
                        }
                    }
                }

                CHANGELOG_RELEASES.forEach { release ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(BgDarkGrey)
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = release.version,
                                style = MaterialTheme.typography.titleSmall,
                                color = PureWhite,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Surface(
                                color = SurfaceElevatedGrey,
                                shape = RoundedCornerShape(5.dp),
                                border = BorderStroke(1.dp, BorderGrey)
                            ) {
                                Text(
                                    text = release.tag,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SoftWhite,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                )
                            }
                        }
                        release.items.forEach { entry ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.Top
                            ) {
                                Box(
                                    modifier = Modifier
                                        .padding(top = 6.dp, end = 8.dp)
                                        .size(5.dp)
                                        .clip(RoundedCornerShape(50))
                                        .background(PureWhite)
                                )
                                Text(
                                    text = entry,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SoftWhite
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Got It", color = PureWhite, fontWeight = FontWeight.Bold)
            }
        }
    )
}
