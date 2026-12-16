package com.example.customcontrols;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.example.R;
import com.example.customcontrols.utils.ControlUtils;
import com.example.customcontrols.utils.OverlayWindowHelper;
import com.example.input.LwjglGlfwKeycode;

/**
 * 3-Tab Visual Bind Picker modal in Swift KeyM Grey & White theme:
 *   Tab 0: KEYB (Interactive PC QWERTY Keyboard)
 *   Tab 1: GAMEPAD (Custom Vector Xbox/Controller Grid + Gamepad Aim Look & R-Pad widgets)
 *   Tab 2: MOUSE (Interactive Top-Down Gaming Mouse Diagram w/ MB1/MB2/MB3/Scroll/MB4/MB5 + Virtual Mouse Pad)
 */
public class VisualBindPickerDialog {

    public interface OnBindSelectedListener {
        void onBindSelected(int keyCode, String label);
    }

    private static final class KeyCap {
        final String label;
        final int code;
        final float weight;

        KeyCap(String label, int code, float weight) {
            this.label = label;
            this.code = code;
            this.weight = weight;
        }
    }

    private static final class GamepadTileSpec {
        final String shortLabel;
        final String contentDesc;
        final int code;
        final int iconKind;

        GamepadTileSpec(String shortLabel, String contentDesc, int code, int iconKind) {
            this.shortLabel = shortLabel;
            this.contentDesc = contentDesc;
            this.code = code;
            this.iconKind = iconKind;
        }
    }

    private static final int ICON_DPAD_UP = 1;
    private static final int ICON_DPAD_DOWN = 2;
    private static final int ICON_DPAD_LEFT = 3;
    private static final int ICON_DPAD_RIGHT = 4;
    private static final int ICON_DPAD_INT = 5;
    private static final int ICON_LETTER_A = 6;
    private static final int ICON_LETTER_B = 7;
    private static final int ICON_LETTER_X = 8;
    private static final int ICON_LETTER_Y = 9;
    private static final int ICON_LB = 10;
    private static final int ICON_RB = 11;
    private static final int ICON_LT = 12;
    private static final int ICON_RT = 13;
    private static final int ICON_LSTICK = 14;
    private static final int ICON_RSTICK = 15;
    private static final int ICON_L3 = 16;
    private static final int ICON_R3 = 17;
    private static final int ICON_TOUCHPAD = 18;
    private static final int ICON_SELECT = 19;
    private static final int ICON_HOME = 20;
    private static final int ICON_MENU = 21;
    private static final int ICON_SHARE = 22;
    private static final int ICON_MIC_MUTE = 23;
    private static final int ICON_GP_AIM = 24;
    private static final int ICON_RPAD = 25;
    private static final int ICON_VMOUSE_PAD = 26;

    private final Context context;
    private final OverlayWindowHelper windowHost;
    private final OnBindSelectedListener listener;
    private final ControlLayout spawnTargetLayout;

    private LinearLayout keyTabContent;
    private LinearLayout gamepadTabContent;
    private LinearLayout mouseTabContent;
    private TextView tabKeyBtn;
    private TextView tabGamepadBtn;
    private TextView tabMouseBtn;
    private int currentTabIndex = 0;

    public VisualBindPickerDialog(Context context, boolean isOverlayWindow, OnBindSelectedListener listener) {
        this(context, isOverlayWindow, null, listener);
    }

    public VisualBindPickerDialog(
            Context context,
            boolean isOverlayWindow,
            ControlLayout spawnTargetLayout,
            OnBindSelectedListener listener
    ) {
        this.context = context;
        this.spawnTargetLayout = spawnTargetLayout;
        this.listener = listener;
        this.windowHost = new OverlayWindowHelper(context, isOverlayWindow);
        buildUi();
    }

    public static VisualBindPickerDialog forControlSpawner(
            Context context,
            boolean isOverlayWindow,
            ControlLayout controlLayout,
            Runnable onAfterSpawn
    ) {
        return new VisualBindPickerDialog(context, isOverlayWindow, null, (code, label) -> {
            if (controlLayout != null && code != LwjglGlfwKeycode.GLFW_KEY_UNKNOWN) {
                if (!controlLayout.spawnSpecialWidget(code) && !LwjglGlfwKeycode.isWidgetSpawnCode(code)) {
                    controlLayout.setModifiable(true);
                    ControlData data = new ControlData(
                            label,
                            new int[]{code, 0, 0, 0},
                            "0.50 * ${screen_width}",
                            "0.50 * ${screen_height}",
                            60f,
                            56f
                    );
                    if (code == LwjglGlfwKeycode.SPECIALBTN_MOUSEPRI || code == LwjglGlfwKeycode.GAMEPAD_RT) {
                        data.passThruEnabled = true;
                    }
                    controlLayout.addControlButton(data);
                    controlLayout.notifyLayoutModified();
                }
            }
            if (onAfterSpawn != null) {
                onAfterSpawn.run();
            }
        });
    }

    private void buildUi() {
        int pad = (int) ControlUtils.dpToPx(context, 10f);
        LinearLayout root = new LinearLayout(context);
        root.setOrientation(LinearLayout.VERTICAL);

        GradientDrawable panelBg = new GradientDrawable();
        panelBg.setColor(0xF51E1E1E);
        panelBg.setStroke((int) Math.max(1f, ControlUtils.dpToPx(context, 1f)), 0x44FFFFFF);
        panelBg.setCornerRadius(ControlUtils.dpToPx(context, 14f));
        root.setBackground(panelBg);
        root.setPadding(pad, pad, pad, pad);

        // Header + 3 Tabs (KEYB | GAMEPAD | MOUSE)
        LinearLayout headerRow = new LinearLayout(context);
        headerRow.setOrientation(LinearLayout.HORIZONTAL);
        headerRow.setGravity(Gravity.CENTER_VERTICAL);

        TextView title = new TextView(context);
        title.setText(R.string.bind_picker_title);
        title.setTextColor(0xFFFFFFFF);
        title.setTextSize(14f);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        headerRow.addView(title, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        ));

        View spacer = new View(context);
        headerRow.addView(spacer, new LinearLayout.LayoutParams(0, 1, 1f));

        tabKeyBtn = createTabButton(context.getString(R.string.bind_tab_key));
        tabGamepadBtn = createTabButton(context.getString(R.string.bind_tab_gamepad));
        tabMouseBtn = createTabButton(context.getString(R.string.bind_tab_mouse));

        tabKeyBtn.setOnClickListener(v -> selectTab(0));
        tabGamepadBtn.setOnClickListener(v -> selectTab(1));
        tabMouseBtn.setOnClickListener(v -> selectTab(2));

        headerRow.addView(tabKeyBtn);
        headerRow.addView(tabGamepadBtn);
        headerRow.addView(tabMouseBtn);
        root.addView(headerRow);

        // Body Container (zero-scroll visual grids fitted cleanly)
        LinearLayout bodyContainer = new LinearLayout(context);
        bodyContainer.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams bodyLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
        );
        bodyLp.topMargin = (int) ControlUtils.dpToPx(context, 6f);
        bodyLp.bottomMargin = (int) ControlUtils.dpToPx(context, 6f);
        bodyContainer.setLayoutParams(bodyLp);
        root.addView(bodyContainer);

        keyTabContent = buildKeyboardGrid();
        gamepadTabContent = buildGamepadGrid();
        mouseTabContent = buildMouseTab();

        LinearLayout.LayoutParams fillLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.MATCH_PARENT
        );
        bodyContainer.addView(keyTabContent, fillLp);
        bodyContainer.addView(gamepadTabContent, fillLp);
        bodyContainer.addView(mouseTabContent, fillLp);

        selectTab(0);

        // Bottom Footer (Delete Keybind / Close)
        LinearLayout footer = new LinearLayout(context);
        footer.setOrientation(LinearLayout.HORIZONTAL);
        footer.setGravity(Gravity.END);

        Button clearBtn = createActionPill(context.getString(R.string.bind_clear), 0xFF2C2C2C, 0xFFE0E0E0);
        clearBtn.setOnClickListener(v -> dispatchBindAndDismiss(LwjglGlfwKeycode.GLFW_KEY_UNKNOWN, "UNKNOWN"));

        Button closeBtn = createActionPill(context.getString(R.string.bind_close), 0xFFFFFFFF, 0xFF1E1E1E);
        LinearLayout.LayoutParams closeLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                (int) ControlUtils.dpToPx(context, 34f)
        );
        closeLp.setMarginStart((int) ControlUtils.dpToPx(context, 8f));
        closeBtn.setLayoutParams(closeLp);
        closeBtn.setOnClickListener(v -> windowHost.dismiss());

        footer.addView(clearBtn);
        footer.addView(closeBtn);
        root.addView(footer);

        int w = (int) (ControlUtils.getScreenWidth(context) * 0.92f);
        int h = (int) (ControlUtils.getScreenHeight(context) * 0.90f);
        windowHost.setContentView(root, Math.max((int) ControlUtils.dpToPx(context, 540f), w), h, Gravity.CENTER, false);
    }

    private void dispatchBindAndDismiss(int code, String label) {
        if (listener != null) {
            listener.onBindSelected(code, label);
        }
        windowHost.dismiss();
    }

    private TextView createTabButton(String label) {
        TextView tv = new TextView(context);
        tv.setText(label);
        tv.setTextSize(12f);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        tv.setGravity(Gravity.CENTER);
        int hp = (int) ControlUtils.dpToPx(context, 13f);
        int vp = (int) ControlUtils.dpToPx(context, 6f);
        tv.setPadding(hp, vp, hp, vp);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        lp.setMarginStart((int) ControlUtils.dpToPx(context, 6f));
        tv.setLayoutParams(lp);
        return tv;
    }

    public void selectTab(int index) {
        currentTabIndex = Math.max(0, Math.min(2, index));
        keyTabContent.setVisibility(currentTabIndex == 0 ? View.VISIBLE : View.GONE);
        gamepadTabContent.setVisibility(currentTabIndex == 1 ? View.VISIBLE : View.GONE);
        mouseTabContent.setVisibility(currentTabIndex == 2 ? View.VISIBLE : View.GONE);

        styleTab(tabKeyBtn, currentTabIndex == 0);
        styleTab(tabGamepadBtn, currentTabIndex == 1);
        styleTab(tabMouseBtn, currentTabIndex == 2);
    }

    public int getCurrentTabIndex() {
        return currentTabIndex;
    }

    private void styleTab(TextView tab, boolean active) {
        GradientDrawable gd = new GradientDrawable();
        gd.setCornerRadius(ControlUtils.dpToPx(context, 8f));
        if (active) {
            gd.setColor(0xFFFFFFFF);
            gd.setStroke(1, 0xFFFFFFFF);
            tab.setTextColor(0xFF1E1E1E);
        } else {
            gd.setColor(0xFF2C2C2C);
            gd.setStroke(1, 0x33FFFFFF);
            tab.setTextColor(0xFFD0D0D0);
        }
        tab.setBackground(gd);
    }

    // ---------------------------------------------------------------------------------------------
    // TAB 0: KEYB (PC QWERTY Grid)
    // ---------------------------------------------------------------------------------------------
    private LinearLayout buildKeyboardGrid() {
        LinearLayout board = new LinearLayout(context);
        board.setOrientation(LinearLayout.VERTICAL);
        board.setGravity(Gravity.CENTER_VERTICAL);

        KeyCap[][] rows = new KeyCap[][]{
                {
                        new KeyCap("Esc", LwjglGlfwKeycode.GLFW_KEY_ESCAPE, 1.1f),
                        new KeyCap("F1", LwjglGlfwKeycode.GLFW_KEY_F1, 1f),
                        new KeyCap("F2", LwjglGlfwKeycode.GLFW_KEY_F2, 1f),
                        new KeyCap("F3", LwjglGlfwKeycode.GLFW_KEY_F3, 1f),
                        new KeyCap("F4", LwjglGlfwKeycode.GLFW_KEY_F4, 1f),
                        new KeyCap("F5", LwjglGlfwKeycode.GLFW_KEY_F5, 1f),
                        new KeyCap("F6", LwjglGlfwKeycode.GLFW_KEY_F6, 1f),
                        new KeyCap("F7", LwjglGlfwKeycode.GLFW_KEY_F7, 1f),
                        new KeyCap("F8", LwjglGlfwKeycode.GLFW_KEY_F8, 1f),
                        new KeyCap("F9", LwjglGlfwKeycode.GLFW_KEY_F9, 1f),
                        new KeyCap("F10", LwjglGlfwKeycode.GLFW_KEY_F10, 1f),
                        new KeyCap("F11", LwjglGlfwKeycode.GLFW_KEY_F11, 1f),
                        new KeyCap("F12", LwjglGlfwKeycode.GLFW_KEY_F12, 1f)
                },
                {
                        new KeyCap("`", LwjglGlfwKeycode.GLFW_KEY_GRAVE_ACCENT, 0.9f),
                        new KeyCap("1", LwjglGlfwKeycode.GLFW_KEY_1, 1f),
                        new KeyCap("2", LwjglGlfwKeycode.GLFW_KEY_2, 1f),
                        new KeyCap("3", LwjglGlfwKeycode.GLFW_KEY_3, 1f),
                        new KeyCap("4", LwjglGlfwKeycode.GLFW_KEY_4, 1f),
                        new KeyCap("5", LwjglGlfwKeycode.GLFW_KEY_5, 1f),
                        new KeyCap("6", LwjglGlfwKeycode.GLFW_KEY_6, 1f),
                        new KeyCap("7", LwjglGlfwKeycode.GLFW_KEY_7, 1f),
                        new KeyCap("8", LwjglGlfwKeycode.GLFW_KEY_8, 1f),
                        new KeyCap("9", LwjglGlfwKeycode.GLFW_KEY_9, 1f),
                        new KeyCap("0", LwjglGlfwKeycode.GLFW_KEY_0, 1f),
                        new KeyCap("-", LwjglGlfwKeycode.GLFW_KEY_MINUS, 0.9f),
                        new KeyCap("+", LwjglGlfwKeycode.GLFW_KEY_EQUAL, 0.9f),
                        new KeyCap("Backspace", LwjglGlfwKeycode.GLFW_KEY_BACKSPACE, 1.9f)
                },
                {
                        new KeyCap("Tab", LwjglGlfwKeycode.GLFW_KEY_TAB, 1.35f),
                        new KeyCap("Q", LwjglGlfwKeycode.GLFW_KEY_Q, 1f),
                        new KeyCap("W", LwjglGlfwKeycode.GLFW_KEY_W, 1f),
                        new KeyCap("E", LwjglGlfwKeycode.GLFW_KEY_E, 1f),
                        new KeyCap("R", LwjglGlfwKeycode.GLFW_KEY_R, 1f),
                        new KeyCap("T", LwjglGlfwKeycode.GLFW_KEY_T, 1f),
                        new KeyCap("Y", LwjglGlfwKeycode.GLFW_KEY_Y, 1f),
                        new KeyCap("U", LwjglGlfwKeycode.GLFW_KEY_U, 1f),
                        new KeyCap("I", LwjglGlfwKeycode.GLFW_KEY_I, 1f),
                        new KeyCap("O", LwjglGlfwKeycode.GLFW_KEY_O, 1f),
                        new KeyCap("P", LwjglGlfwKeycode.GLFW_KEY_P, 1f),
                        new KeyCap("[", LwjglGlfwKeycode.GLFW_KEY_LEFT_BRACKET, 0.9f),
                        new KeyCap("]", LwjglGlfwKeycode.GLFW_KEY_RIGHT_BRACKET, 0.9f),
                        new KeyCap("\\", LwjglGlfwKeycode.GLFW_KEY_BACKSLASH, 1.1f)
                },
                {
                        new KeyCap("Capslock", LwjglGlfwKeycode.GLFW_KEY_CAPS_LOCK, 1.55f),
                        new KeyCap("A", LwjglGlfwKeycode.GLFW_KEY_A, 1f),
                        new KeyCap("S", LwjglGlfwKeycode.GLFW_KEY_S, 1f),
                        new KeyCap("D", LwjglGlfwKeycode.GLFW_KEY_D, 1f),
                        new KeyCap("F", LwjglGlfwKeycode.GLFW_KEY_F, 1f),
                        new KeyCap("G", LwjglGlfwKeycode.GLFW_KEY_G, 1f),
                        new KeyCap("H", LwjglGlfwKeycode.GLFW_KEY_H, 1f),
                        new KeyCap("J", LwjglGlfwKeycode.GLFW_KEY_J, 1f),
                        new KeyCap("K", LwjglGlfwKeycode.GLFW_KEY_K, 1f),
                        new KeyCap("L", LwjglGlfwKeycode.GLFW_KEY_L, 1f),
                        new KeyCap(";", LwjglGlfwKeycode.GLFW_KEY_SEMICOLON, 0.95f),
                        new KeyCap("'", LwjglGlfwKeycode.GLFW_KEY_APOSTROPHE, 0.95f),
                        new KeyCap("Enter", LwjglGlfwKeycode.GLFW_KEY_ENTER, 1.75f)
                },
                {
                        new KeyCap("Shift", LwjglGlfwKeycode.GLFW_KEY_LEFT_SHIFT, 1.9f),
                        new KeyCap("Z", LwjglGlfwKeycode.GLFW_KEY_Z, 1f),
                        new KeyCap("X", LwjglGlfwKeycode.GLFW_KEY_X, 1f),
                        new KeyCap("C", LwjglGlfwKeycode.GLFW_KEY_C, 1f),
                        new KeyCap("V", LwjglGlfwKeycode.GLFW_KEY_V, 1f),
                        new KeyCap("B", LwjglGlfwKeycode.GLFW_KEY_B, 1f),
                        new KeyCap("N", LwjglGlfwKeycode.GLFW_KEY_N, 1f),
                        new KeyCap("M", LwjglGlfwKeycode.GLFW_KEY_M, 1f),
                        new KeyCap(",", LwjglGlfwKeycode.GLFW_KEY_COMMA, 0.95f),
                        new KeyCap(".", LwjglGlfwKeycode.GLFW_KEY_PERIOD, 0.95f),
                        new KeyCap("/", LwjglGlfwKeycode.GLFW_KEY_SLASH, 0.95f),
                        new KeyCap("Shift", LwjglGlfwKeycode.GLFW_KEY_RIGHT_SHIFT, 1.9f)
                },
                {
                        new KeyCap("Ctrl", LwjglGlfwKeycode.GLFW_KEY_LEFT_CONTROL, 1.3f),
                        new KeyCap("Alt", LwjglGlfwKeycode.GLFW_KEY_LEFT_ALT, 1.15f),
                        new KeyCap("Space", LwjglGlfwKeycode.GLFW_KEY_SPACE, 4.4f),
                        new KeyCap("Alt", LwjglGlfwKeycode.GLFW_KEY_RIGHT_ALT, 1.15f),
                        new KeyCap("Ctrl", LwjglGlfwKeycode.GLFW_KEY_RIGHT_CONTROL, 1.3f),
                        new KeyCap("←", LwjglGlfwKeycode.GLFW_KEY_LEFT, 0.85f),
                        new KeyCap("↑", LwjglGlfwKeycode.GLFW_KEY_UP, 0.85f),
                        new KeyCap("↓", LwjglGlfwKeycode.GLFW_KEY_DOWN, 0.85f),
                        new KeyCap("→", LwjglGlfwKeycode.GLFW_KEY_RIGHT, 0.85f)
                }
        };

        int rowGap = (int) ControlUtils.dpToPx(context, 4f);
        int keyGap = (int) ControlUtils.dpToPx(context, 3f);

        for (KeyCap[] rowKeys : rows) {
            LinearLayout row = new LinearLayout(context);
            row.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    0,
                    1f
            );
            rLp.bottomMargin = rowGap;
            row.setLayoutParams(rLp);

            for (int i = 0; i < rowKeys.length; i++) {
                KeyCap cap = rowKeys[i];
                Button btn = createKeyCapView(cap.label);
                LinearLayout.LayoutParams kLp = new LinearLayout.LayoutParams(
                        0,
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        cap.weight
                );
                if (i < rowKeys.length - 1) kLp.setMarginEnd(keyGap);
                btn.setLayoutParams(kLp);
                btn.setOnClickListener(v -> dispatchBindAndDismiss(cap.code, cap.label));
                row.addView(btn);
            }
            board.addView(row);
        }
        return board;
    }

    // ---------------------------------------------------------------------------------------------
    // TAB 1: GAMEPAD (Visual Vector Icon Grid - Zero Scrolling)
    // ---------------------------------------------------------------------------------------------
    private LinearLayout buildGamepadGrid() {
        LinearLayout grid = new LinearLayout(context);
        grid.setOrientation(LinearLayout.VERTICAL);

        GamepadTileSpec[][] rows = new GamepadTileSpec[][]{
                // Row 1: D-Pad + Shoulders
                {
                        new GamepadTileSpec("D-Up", "D-pad: Up", LwjglGlfwKeycode.GAMEPAD_DPAD_UP, ICON_DPAD_UP),
                        new GamepadTileSpec("D-Down", "D-pad: Down", LwjglGlfwKeycode.GAMEPAD_DPAD_DOWN, ICON_DPAD_DOWN),
                        new GamepadTileSpec("D-Left", "D-pad: Left", LwjglGlfwKeycode.GAMEPAD_DPAD_LEFT, ICON_DPAD_LEFT),
                        new GamepadTileSpec("D-Right", "D-pad: Right", LwjglGlfwKeycode.GAMEPAD_DPAD_RIGHT, ICON_DPAD_RIGHT),
                        new GamepadTileSpec("D-Pad", "Integrated D-pad", LwjglGlfwKeycode.GAMEPAD_DPAD_INTEGRATED, ICON_DPAD_INT),
                        new GamepadTileSpec("LB", "Gamepad: LB", LwjglGlfwKeycode.GAMEPAD_LB, ICON_LB),
                        new GamepadTileSpec("RB", "Gamepad: RB", LwjglGlfwKeycode.GAMEPAD_RB, ICON_RB)
                },
                // Row 2: Face Buttons + Triggers + Touchpad
                {
                        new GamepadTileSpec("A", "Gamepad: A", LwjglGlfwKeycode.GAMEPAD_A, ICON_LETTER_A),
                        new GamepadTileSpec("B", "Gamepad: B", LwjglGlfwKeycode.GAMEPAD_B, ICON_LETTER_B),
                        new GamepadTileSpec("X", "Gamepad: X", LwjglGlfwKeycode.GAMEPAD_X, ICON_LETTER_X),
                        new GamepadTileSpec("Y", "Gamepad: Y", LwjglGlfwKeycode.GAMEPAD_Y, ICON_LETTER_Y),
                        new GamepadTileSpec("LT", "Gamepad: LT", LwjglGlfwKeycode.GAMEPAD_LT, ICON_LT),
                        new GamepadTileSpec("RT", "Gamepad: RT", LwjglGlfwKeycode.GAMEPAD_RT, ICON_RT),
                        new GamepadTileSpec("Touchpad", "Touchpad (gamepad)", LwjglGlfwKeycode.GAMEPAD_TOUCHPAD, ICON_TOUCHPAD)
                },
                // Row 3: Sticks + System Buttons
                {
                        new GamepadTileSpec("L-Stick", "Gamepad: Left stick", LwjglGlfwKeycode.GAMEPAD_LSTICK, ICON_LSTICK),
                        new GamepadTileSpec("R-Stick", "Gamepad: Right stick", LwjglGlfwKeycode.GAMEPAD_RSTICK, ICON_RSTICK),
                        new GamepadTileSpec("L3", "Gamepad: Left stick click (L3)", LwjglGlfwKeycode.GAMEPAD_L3, ICON_L3),
                        new GamepadTileSpec("R3", "Gamepad: Right stick click (R3)", LwjglGlfwKeycode.GAMEPAD_R3, ICON_R3),
                        new GamepadTileSpec("Select", "Gamepad: Select (View)", LwjglGlfwKeycode.GAMEPAD_SELECT, ICON_SELECT),
                        new GamepadTileSpec("Home", "Gamepad: Home (Xbox Guide)", LwjglGlfwKeycode.GAMEPAD_HOME, ICON_HOME),
                        new GamepadTileSpec("Menu", "Gamepad: Menu (Start)", LwjglGlfwKeycode.GAMEPAD_MENU, ICON_MENU)
                },
                // Row 4: Extra System + Quick-Spawn Widgets (Gamepad Aim Look & R-Pad)
                {
                        new GamepadTileSpec("Share", "Gamepad: Share", LwjglGlfwKeycode.GAMEPAD_SHARE, ICON_SHARE),
                        new GamepadTileSpec("Mic Mute", "Mic mute", LwjglGlfwKeycode.GAMEPAD_MIC_MUTE, ICON_MIC_MUTE),
                        new GamepadTileSpec("Gamepad Aim Look", "Gamepad Aim Look Toggle", LwjglGlfwKeycode.SPECIALBTN_GAMEPAD_AIM_LOOK, ICON_GP_AIM),
                        new GamepadTileSpec("R-Pad", "Resizable R-Pad Swipe Surface", LwjglGlfwKeycode.SPECIALBTN_RPAD, ICON_RPAD)
                }
        };

        int rowGap = (int) ControlUtils.dpToPx(context, 5f);
        int cellGap = (int) ControlUtils.dpToPx(context, 5f);

        for (int r = 0; r < rows.length; r++) {
            GamepadTileSpec[] rowSpecs = rows[r];
            LinearLayout row = new LinearLayout(context);
            row.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    0,
                    1f
            );
            if (r < rows.length - 1) rLp.bottomMargin = rowGap;
            row.setLayoutParams(rLp);

            for (int c = 0; c < rowSpecs.length; c++) {
                GamepadTileSpec spec = rowSpecs[c];
                boolean isWidgetTile = spec.code == LwjglGlfwKeycode.SPECIALBTN_GAMEPAD_AIM_LOOK
                        || spec.code == LwjglGlfwKeycode.SPECIALBTN_RPAD;
                float weight = isWidgetTile ? 1.5f : 1f;
                LinearLayout tile = createGamepadVectorTile(spec, isWidgetTile);
                LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(
                        0,
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        weight
                );
                if (c < rowSpecs.length - 1) cLp.setMarginEnd(cellGap);
                tile.setLayoutParams(cLp);
                tile.setOnClickListener(v -> {
                    if (spawnTargetLayout != null && LwjglGlfwKeycode.isWidgetSpawnCode(spec.code)) {
                        spawnTargetLayout.spawnSpecialWidget(spec.code);
                    }
                    dispatchBindAndDismiss(spec.code, spec.shortLabel);
                });
                row.addView(tile);
            }
            grid.addView(row);
        }
        return grid;
    }

    private LinearLayout createGamepadVectorTile(GamepadTileSpec spec, boolean highlightWidget) {
        LinearLayout tile = new LinearLayout(context);
        tile.setOrientation(LinearLayout.VERTICAL);
        tile.setGravity(Gravity.CENTER);
        tile.setContentDescription(spec.contentDesc);
        int p = (int) ControlUtils.dpToPx(context, 4f);
        tile.setPadding(p, p, p, p);

        GradientDrawable gd = new GradientDrawable();
        gd.setColor(highlightWidget ? 0xFF343434 : 0xFF2C2C2C);
        gd.setStroke(
                (int) Math.max(1f, ControlUtils.dpToPx(context, highlightWidget ? 1.2f : 0.8f)),
                highlightWidget ? 0xAAFFFFFF : 0x44FFFFFF
        );
        gd.setCornerRadius(ControlUtils.dpToPx(context, 8f));
        tile.setBackground(gd);

        VectorGlyphView glyph = new VectorGlyphView(context, spec.iconKind);
        LinearLayout.LayoutParams gLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
        );
        tile.addView(glyph, gLp);

        TextView tv = new TextView(context);
        tv.setText(spec.shortLabel);
        tv.setTextColor(0xFFFFFFFF);
        tv.setTextSize(10f);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        tv.setGravity(Gravity.CENTER);
        tv.setMaxLines(1);
        tv.setEllipsize(TextUtils.TruncateAt.END);
        tile.addView(tv, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        ));

        return tile;
    }

    // ---------------------------------------------------------------------------------------------
    // TAB 2: MOUSE (Interactive Top-Down Gaming Mouse Diagram + Quick Tiles)
    // ---------------------------------------------------------------------------------------------
    private LinearLayout buildMouseTab() {
        LinearLayout container = new LinearLayout(context);
        container.setOrientation(LinearLayout.HORIZONTAL);
        container.setGravity(Gravity.CENTER_VERTICAL);

        // Left: Interactive Top-Down Gaming Mouse Diagram (~58% width)
        LinearLayout diagramFrame = new LinearLayout(context);
        diagramFrame.setOrientation(LinearLayout.VERTICAL);
        diagramFrame.setGravity(Gravity.CENTER);
        GradientDrawable diagBg = new GradientDrawable();
        diagBg.setColor(0xFF242424);
        diagBg.setStroke(1, 0x33FFFFFF);
        diagBg.setCornerRadius(ControlUtils.dpToPx(context, 10f));
        diagramFrame.setBackground(diagBg);
        int dp = (int) ControlUtils.dpToPx(context, 6f);
        diagramFrame.setPadding(dp, dp, dp, dp);

        TextView hint = new TextView(context);
        hint.setText("TAP ANY PART OF THE MOUSE TO BIND");
        hint.setTextColor(0xFFA8A8A8);
        hint.setTextSize(10f);
        hint.setTypeface(Typeface.DEFAULT_BOLD);
        hint.setGravity(Gravity.CENTER);
        diagramFrame.addView(hint);

        GamingMouseDiagramView mouseDiagram = new GamingMouseDiagramView(context, (code, label) -> {
            dispatchBindAndDismiss(code, label);
        });
        diagramFrame.addView(mouseDiagram, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
        ));

        LinearLayout.LayoutParams leftLp = new LinearLayout.LayoutParams(
                0,
                LinearLayout.LayoutParams.MATCH_PARENT,
                1.35f
        );
        leftLp.setMarginEnd((int) ControlUtils.dpToPx(context, 8f));
        container.addView(diagramFrame, leftLp);

        // Right: Side/Quick Action Tiles + Virtual Mouse Pad Spawner (~42% width)
        LinearLayout rightCol = new LinearLayout(context);
        rightCol.setOrientation(LinearLayout.VERTICAL);

        KeyCap[] quickMouseTiles = new KeyCap[]{
                new KeyCap("Mouse Click (MB1)", LwjglGlfwKeycode.SPECIALBTN_MOUSEPRI, 1f),
                new KeyCap("Right Click (MB2)", LwjglGlfwKeycode.SPECIALBTN_MOUSESEC, 1f),
                new KeyCap("Middle Click (MB3)", LwjglGlfwKeycode.SPECIALBTN_MOUSEMID, 1f),
                new KeyCap("Scroll Up", LwjglGlfwKeycode.SPECIALBTN_SCROLLUP, 1f),
                new KeyCap("Scroll Down", LwjglGlfwKeycode.SPECIALBTN_SCROLLDOWN, 1f),
                new KeyCap("Forward Side (MB4)", LwjglGlfwKeycode.SPECIALBTN_MOUSEFWD, 1f),
                new KeyCap("Back Side (MB5)", LwjglGlfwKeycode.SPECIALBTN_MOUSEBACK, 1f)
        };

        int btnGap = (int) ControlUtils.dpToPx(context, 4f);
        for (KeyCap cap : quickMouseTiles) {
            Button b = createKeyCapView(cap.label);
            b.setTextSize(10.5f);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    0,
                    1f
            );
            lp.bottomMargin = btnGap;
            b.setLayoutParams(lp);
            b.setOnClickListener(v -> dispatchBindAndDismiss(cap.code, cap.label));
            rightCol.addView(b);
        }

        // Virtual Mouse Pad Quick-Spawn Tile
        GamepadTileSpec vPadSpec = new GamepadTileSpec(
                "Virtual Mouse Pad",
                "Virtual Mouse Pad Widget",
                LwjglGlfwKeycode.SPECIALBTN_VIRTUAL_MOUSE_PAD,
                ICON_VMOUSE_PAD
        );
        LinearLayout vPadTile = createGamepadVectorTile(vPadSpec, true);
        LinearLayout.LayoutParams vpLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1.45f
        );
        vPadTile.setLayoutParams(vpLp);
        vPadTile.setOnClickListener(v -> {
            if (spawnTargetLayout != null) {
                spawnTargetLayout.spawnSpecialWidget(LwjglGlfwKeycode.SPECIALBTN_VIRTUAL_MOUSE_PAD);
            }
            dispatchBindAndDismiss(LwjglGlfwKeycode.SPECIALBTN_VIRTUAL_MOUSE_PAD, "Virtual Mouse Pad");
        });
        rightCol.addView(vPadTile);

        container.addView(rightCol, new LinearLayout.LayoutParams(
                0,
                LinearLayout.LayoutParams.MATCH_PARENT,
                1f
        ));
        return container;
    }

    private Button createKeyCapView(String label) {
        Button btn = new Button(context);
        btn.setText(label);
        btn.setAllCaps(false);
        btn.setTextSize(11f);
        btn.setTextColor(0xFFFFFFFF);
        btn.setTypeface(Typeface.DEFAULT_BOLD);
        btn.setPadding(4, 2, 4, 2);
        btn.setMinWidth(0);
        btn.setMinHeight(0);
        btn.setStateListAnimator(null);

        GradientDrawable gd = new GradientDrawable();
        gd.setColor(0xFF2C2C2C);
        gd.setStroke(1, 0x55FFFFFF);
        gd.setCornerRadius(ControlUtils.dpToPx(context, 7f));
        btn.setBackground(gd);
        return btn;
    }

    private Button createActionPill(String label, int bgColor, int textColor) {
        Button btn = new Button(context);
        btn.setText(label);
        btn.setAllCaps(false);
        btn.setTextSize(12f);
        btn.setTypeface(Typeface.DEFAULT_BOLD);
        btn.setTextColor(textColor);
        int hp = (int) ControlUtils.dpToPx(context, 14f);
        btn.setPadding(hp, 4, hp, 4);
        btn.setMinHeight(0);
        btn.setStateListAnimator(null);
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(bgColor);
        gd.setCornerRadius(ControlUtils.dpToPx(context, 16f));
        btn.setBackground(gd);
        btn.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                (int) ControlUtils.dpToPx(context, 34f)
        ));
        return btn;
    }

    public void show() {
        windowHost.show();
    }

    // =============================================================================================
    // Interactive Top-Down Gaming Mouse Diagram (Custom Canvas, Grey & White Theme)
    // =============================================================================================
    public static class GamingMouseDiagramView extends View {

        public interface OnMouseZonePickedListener {
            void onZonePicked(int keyCode, String label);
        }

        private final OnMouseZonePickedListener listener;
        private int pressedZoneCode = 0;

        private final Paint bodyFill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint zoneHighlightPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint wheelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint subTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

        private final RectF bodyRect = new RectF();
        private final RectF lmbRect = new RectF();
        private final RectF rmbRect = new RectF();
        private final RectF scrollUpRect = new RectF();
        private final RectF mmbRect = new RectF();
        private final RectF scrollDownRect = new RectF();
        private final RectF fwdSideRect = new RectF();
        private final RectF backSideRect = new RectF();

        public GamingMouseDiagramView(Context context, OnMouseZonePickedListener listener) {
            super(context);
            this.listener = listener;
            setContentDescription("Interactive Top-Down Gaming Mouse Diagram");

            bodyFill.setColor(0xFF2E2E2E);
            bodyFill.setStyle(Paint.Style.FILL);

            zoneHighlightPaint.setColor(0x55FFFFFF);
            zoneHighlightPaint.setStyle(Paint.Style.FILL);

            strokePaint.setColor(0xCCFFFFFF);
            strokePaint.setStyle(Paint.Style.STROKE);
            strokePaint.setStrokeWidth(ControlUtils.dpToPx(context, 1.4f));

            wheelPaint.setColor(0xFF3E3E3E);
            wheelPaint.setStyle(Paint.Style.FILL);

            textPaint.setColor(0xFFFFFFFF);
            textPaint.setTextAlign(Paint.Align.CENTER);
            textPaint.setTypeface(Typeface.DEFAULT_BOLD);
            textPaint.setTextSize(ControlUtils.dpToPx(context, 11f));

            subTextPaint.setColor(0xFFD0D0D0);
            subTextPaint.setTextAlign(Paint.Align.CENTER);
            subTextPaint.setTypeface(Typeface.DEFAULT_BOLD);
            subTextPaint.setTextSize(ControlUtils.dpToPx(context, 9f));
        }

        /**
         * Hit-test normalized coordinates (0..1) inside the gaming mouse diagram.
         * Exposed for Robolectric unit tests.
         */
        public static int hitTestNormalizedZone(float nx, float ny) {
            // Left side thumb buttons (MB4 forward upper-left, MB5 back lower-left)
            if (nx >= 0.08f && nx <= 0.30f && ny >= 0.34f && ny <= 0.50f) {
                return LwjglGlfwKeycode.SPECIALBTN_MOUSEFWD;
            }
            if (nx >= 0.08f && nx <= 0.30f && ny > 0.50f && ny <= 0.67f) {
                return LwjglGlfwKeycode.SPECIALBTN_MOUSEBACK;
            }
            // Center scroll column (Scroll Up, Middle Click, Scroll Down)
            if (nx >= 0.43f && nx <= 0.59f && ny >= 0.08f && ny <= 0.21f) {
                return LwjglGlfwKeycode.SPECIALBTN_SCROLLUP;
            }
            if (nx >= 0.43f && nx <= 0.59f && ny > 0.21f && ny <= 0.36f) {
                return LwjglGlfwKeycode.SPECIALBTN_MOUSEMID;
            }
            if (nx >= 0.43f && nx <= 0.59f && ny > 0.36f && ny <= 0.48f) {
                return LwjglGlfwKeycode.SPECIALBTN_SCROLLDOWN;
            }
            // Top Left & Right Click panels
            if (nx >= 0.24f && nx < 0.51f && ny >= 0.10f && ny <= 0.46f) {
                return LwjglGlfwKeycode.SPECIALBTN_MOUSEPRI;
            }
            if (nx >= 0.51f && nx <= 0.78f && ny >= 0.10f && ny <= 0.46f) {
                return LwjglGlfwKeycode.SPECIALBTN_MOUSESEC;
            }
            return 0;
        }

        public static String labelForMouseZone(int code) {
            switch (code) {
                case LwjglGlfwKeycode.SPECIALBTN_MOUSEPRI: return "Mouse Click (MB1)";
                case LwjglGlfwKeycode.SPECIALBTN_MOUSESEC: return "Right Click (MB2)";
                case LwjglGlfwKeycode.SPECIALBTN_MOUSEMID: return "Middle Click (MB3)";
                case LwjglGlfwKeycode.SPECIALBTN_SCROLLUP: return "Scroll Up";
                case LwjglGlfwKeycode.SPECIALBTN_SCROLLDOWN: return "Scroll Down";
                case LwjglGlfwKeycode.SPECIALBTN_MOUSEFWD: return "Forward Side (MB4)";
                case LwjglGlfwKeycode.SPECIALBTN_MOUSEBACK: return "Back Side (MB5)";
                default: return "Mouse";
            }
        }

        private void updateRects(int w, int h) {
            float mw = Math.min(w * 0.54f, h * 0.62f);
            float mh = Math.min(h * 0.84f, mw * 1.48f);
            float cx = w * 0.52f;
            float cy = h * 0.52f;
            bodyRect.set(cx - mw * 0.5f, cy - mh * 0.5f, cx + mw * 0.5f, cy + mh * 0.5f);

            float splitY = bodyRect.top + mh * 0.42f;
            lmbRect.set(bodyRect.left + 4f, bodyRect.top + 4f, cx - 2f, splitY);
            rmbRect.set(cx + 2f, bodyRect.top + 4f, bodyRect.right - 4f, splitY);

            float wheelW = mw * 0.17f;
            float wheelTop = bodyRect.top + mh * 0.08f;
            float wheelH = mh * 0.30f;
            scrollUpRect.set(cx - wheelW * 0.5f, wheelTop, cx + wheelW * 0.5f, wheelTop + wheelH * 0.32f);
            mmbRect.set(cx - wheelW * 0.5f, wheelTop + wheelH * 0.32f, cx + wheelW * 0.5f, wheelTop + wheelH * 0.68f);
            scrollDownRect.set(cx - wheelW * 0.5f, wheelTop + wheelH * 0.68f, cx + wheelW * 0.5f, wheelTop + wheelH);

            // 2 Left-Side Thumb Buttons protruding slightly along left side edge
            float sideW = mw * 0.16f;
            float sideLeft = bodyRect.left - sideW * 0.55f;
            float sideTop = bodyRect.top + mh * 0.35f;
            float sideH = mh * 0.145f;
            fwdSideRect.set(sideLeft, sideTop, bodyRect.left + sideW * 0.45f, sideTop + sideH);
            backSideRect.set(sideLeft, sideTop + sideH + 6f, bodyRect.left + sideW * 0.45f, sideTop + sideH * 2f + 6f);
        }

        private int hitTestPixels(float x, float y) {
            if (fwdSideRect.contains(x, y)) return LwjglGlfwKeycode.SPECIALBTN_MOUSEFWD;
            if (backSideRect.contains(x, y)) return LwjglGlfwKeycode.SPECIALBTN_MOUSEBACK;
            if (scrollUpRect.contains(x, y)) return LwjglGlfwKeycode.SPECIALBTN_SCROLLUP;
            if (mmbRect.contains(x, y)) return LwjglGlfwKeycode.SPECIALBTN_MOUSEMID;
            if (scrollDownRect.contains(x, y)) return LwjglGlfwKeycode.SPECIALBTN_SCROLLDOWN;
            if (lmbRect.contains(x, y)) return LwjglGlfwKeycode.SPECIALBTN_MOUSEPRI;
            if (rmbRect.contains(x, y)) return LwjglGlfwKeycode.SPECIALBTN_MOUSESEC;
            float nx = getWidth() > 0 ? x / getWidth() : 0f;
            float ny = getHeight() > 0 ? y / getHeight() : 0f;
            return hitTestNormalizedZone(nx, ny);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            int w = getWidth();
            int h = getHeight();
            if (w <= 0 || h <= 0) return;
            updateRects(w, h);

            float bodyCorner = bodyRect.width() * 0.45f;
            // Subtle cable line at top
            canvas.drawLine(bodyRect.centerX(), bodyRect.top, bodyRect.centerX(), 2f, strokePaint);

            // Main gaming mouse shell
            canvas.drawRoundRect(bodyRect, bodyCorner, bodyCorner, bodyFill);
            canvas.drawRoundRect(bodyRect, bodyCorner, bodyCorner, strokePaint);

            // Highlight pressed LMB/RMB zones
            if (pressedZoneCode == LwjglGlfwKeycode.SPECIALBTN_MOUSEPRI) {
                canvas.drawRoundRect(lmbRect, 14f, 14f, zoneHighlightPaint);
            } else if (pressedZoneCode == LwjglGlfwKeycode.SPECIALBTN_MOUSESEC) {
                canvas.drawRoundRect(rmbRect, 14f, 14f, zoneHighlightPaint);
            }

            // Divider lines between LMB / RMB and lower palm rest
            float splitY = lmbRect.bottom;
            canvas.drawLine(bodyRect.left + 8f, splitY, bodyRect.right - 8f, splitY, strokePaint);
            canvas.drawLine(bodyRect.centerX(), bodyRect.top + 4f, bodyRect.centerX(), splitY, strokePaint);

            // LMB / RMB labels
            canvas.drawText("MB1", (lmbRect.left + scrollUpRect.left) * 0.5f, lmbRect.centerY() - 2f, textPaint);
            canvas.drawText("CLICK", (lmbRect.left + scrollUpRect.left) * 0.5f, lmbRect.centerY() + 14f, subTextPaint);
            canvas.drawText("MB2", (scrollUpRect.right + rmbRect.right) * 0.5f, rmbRect.centerY() - 2f, textPaint);
            canvas.drawText("RIGHT", (scrollUpRect.right + rmbRect.right) * 0.5f, rmbRect.centerY() + 14f, subTextPaint);

            // Center Scroll Wheel pill (Scroll Up / MB3 / Scroll Down)
            RectF wholeWheel = new RectF(scrollUpRect.left, scrollUpRect.top, scrollDownRect.right, scrollDownRect.bottom);
            canvas.drawRoundRect(wholeWheel, wholeWheel.width() * 0.45f, wholeWheel.width() * 0.45f, wheelPaint);
            if (pressedZoneCode == LwjglGlfwKeycode.SPECIALBTN_SCROLLUP) {
                canvas.drawRoundRect(scrollUpRect, 8f, 8f, zoneHighlightPaint);
            } else if (pressedZoneCode == LwjglGlfwKeycode.SPECIALBTN_MOUSEMID) {
                canvas.drawRect(mmbRect, zoneHighlightPaint);
            } else if (pressedZoneCode == LwjglGlfwKeycode.SPECIALBTN_SCROLLDOWN) {
                canvas.drawRoundRect(scrollDownRect, 8f, 8f, zoneHighlightPaint);
            }
            canvas.drawRoundRect(wholeWheel, wholeWheel.width() * 0.45f, wholeWheel.width() * 0.45f, strokePaint);
            canvas.drawText("▲", scrollUpRect.centerX(), scrollUpRect.centerY() + 5f, subTextPaint);
            canvas.drawText("MB3", mmbRect.centerX(), mmbRect.centerY() + 5f, subTextPaint);
            canvas.drawText("▼", scrollDownRect.centerX(), scrollDownRect.centerY() + 5f, subTextPaint);

            // 2 Left-Side Thumb Buttons: MB4 (Forward) & MB5 (Back)
            canvas.drawRoundRect(fwdSideRect, 8f, 8f,
                    pressedZoneCode == LwjglGlfwKeycode.SPECIALBTN_MOUSEFWD ? zoneHighlightPaint : wheelPaint);
            canvas.drawRoundRect(fwdSideRect, 8f, 8f, strokePaint);
            canvas.drawRoundRect(backSideRect, 8f, 8f,
                    pressedZoneCode == LwjglGlfwKeycode.SPECIALBTN_MOUSEBACK ? zoneHighlightPaint : wheelPaint);
            canvas.drawRoundRect(backSideRect, 8f, 8f, strokePaint);

            Paint sideLblPaint = new Paint(subTextPaint);
            sideLblPaint.setTextAlign(Paint.Align.RIGHT);
            canvas.drawText("MB4 FWD", fwdSideRect.left - 6f, fwdSideRect.centerY() + 4f, sideLblPaint);
            canvas.drawText("MB5 BACK", backSideRect.left - 6f, backSideRect.centerY() + 4f, sideLblPaint);

            // Palm rest subtle emblem
            Paint palmPaint = new Paint(subTextPaint);
            palmPaint.setColor(0x66FFFFFF);
            canvas.drawText("SWIFT MOUSE", bodyRect.centerX(), bodyRect.bottom - bodyRect.height() * 0.22f, palmPaint);
        }

        @SuppressLint("ClickableViewAccessibility")
        @Override
        public boolean onTouchEvent(MotionEvent event) {
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    pressedZoneCode = hitTestPixels(event.getX(), event.getY());
                    invalidate();
                    return true;
                case MotionEvent.ACTION_MOVE:
                    pressedZoneCode = hitTestPixels(event.getX(), event.getY());
                    invalidate();
                    return true;
                case MotionEvent.ACTION_UP: {
                    int zone = hitTestPixels(event.getX(), event.getY());
                    if (zone == 0) zone = pressedZoneCode;
                    pressedZoneCode = 0;
                    invalidate();
                    if (zone != 0 && listener != null) {
                        listener.onZonePicked(zone, labelForMouseZone(zone));
                    }
                    return true;
                }
                case MotionEvent.ACTION_CANCEL:
                    pressedZoneCode = 0;
                    invalidate();
                    return true;
            }
            return super.onTouchEvent(event);
        }
    }

    // =============================================================================================
    // Crisp Custom Canvas Vector Icons for Gamepad Grid & Widgets (Zero Emojis)
    // =============================================================================================
    private static class VectorGlyphView extends View {
        private final int kind;
        private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();
        private final RectF tmp = new RectF();

        VectorGlyphView(Context context, int kind) {
            super(context);
            this.kind = kind;
            fillPaint.setColor(0xFFFFFFFF);
            fillPaint.setStyle(Paint.Style.FILL);

            strokePaint.setColor(0xFFFFFFFF);
            strokePaint.setStyle(Paint.Style.STROKE);
            strokePaint.setStrokeWidth(ControlUtils.dpToPx(context, 1.7f));
            strokePaint.setStrokeCap(Paint.Cap.ROUND);
            strokePaint.setStrokeJoin(Paint.Join.ROUND);

            textPaint.setColor(0xFFFFFFFF);
            textPaint.setTextAlign(Paint.Align.CENTER);
            textPaint.setTypeface(Typeface.DEFAULT_BOLD);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float w = getWidth();
            float h = getHeight();
            if (w <= 0f || h <= 0f) return;
            float cx = w * 0.5f;
            float cy = h * 0.5f;
            float r = Math.min(w, h) * 0.36f;

            switch (kind) {
                case ICON_DPAD_UP:
                    drawArrow(canvas, cx, cy, r, 0f);
                    break;
                case ICON_DPAD_RIGHT:
                    drawArrow(canvas, cx, cy, r, 90f);
                    break;
                case ICON_DPAD_DOWN:
                    drawArrow(canvas, cx, cy, r, 180f);
                    break;
                case ICON_DPAD_LEFT:
                    drawArrow(canvas, cx, cy, r, 270f);
                    break;
                case ICON_DPAD_INT: {
                    float arm = r * 0.40f;
                    float len = r * 1.05f;
                    canvas.drawRect(cx - arm, cy - len, cx + arm, cy + len, strokePaint);
                    canvas.drawRect(cx - len, cy - arm, cx + len, cy + arm, strokePaint);
                    canvas.drawCircle(cx, cy, arm * 0.45f, fillPaint);
                    break;
                }
                case ICON_LETTER_A:
                case ICON_LETTER_B:
                case ICON_LETTER_X:
                case ICON_LETTER_Y: {
                    canvas.drawCircle(cx, cy, r, strokePaint);
                    String ch = kind == ICON_LETTER_A ? "A" : kind == ICON_LETTER_B ? "B" : kind == ICON_LETTER_X ? "X" : "Y";
                    textPaint.setTextSize(r * 1.15f);
                    canvas.drawText(ch, cx, cy + textPaint.getTextSize() * 0.35f, textPaint);
                    break;
                }
                case ICON_LB:
                case ICON_RB: {
                    tmp.set(cx - r * 1.25f, cy - r * 0.55f, cx + r * 1.25f, cy + r * 0.55f);
                    canvas.drawRoundRect(tmp, r * 0.4f, r * 0.4f, strokePaint);
                    textPaint.setTextSize(r * 0.78f);
                    canvas.drawText(kind == ICON_LB ? "LB" : "RB", cx, cy + textPaint.getTextSize() * 0.34f, textPaint);
                    break;
                }
                case ICON_LT:
                case ICON_RT: {
                    path.reset();
                    path.moveTo(cx - r * 0.9f, cy - r * 0.8f);
                    path.lineTo(cx + r * 0.9f, cy - r * 0.8f);
                    path.lineTo(cx + r * 0.7f, cy + r * 0.85f);
                    path.lineTo(cx - r * 0.7f, cy + r * 0.85f);
                    path.close();
                    canvas.drawPath(path, strokePaint);
                    textPaint.setTextSize(r * 0.78f);
                    canvas.drawText(kind == ICON_LT ? "LT" : "RT", cx, cy + textPaint.getTextSize() * 0.35f, textPaint);
                    break;
                }
                case ICON_LSTICK:
                case ICON_RSTICK:
                case ICON_L3:
                case ICON_R3: {
                    canvas.drawCircle(cx, cy, r, strokePaint);
                    canvas.drawCircle(cx, cy, r * 0.56f, strokePaint);
                    String lbl = kind == ICON_LSTICK ? "LS" : kind == ICON_RSTICK ? "RS" : kind == ICON_L3 ? "L3" : "R3";
                    textPaint.setTextSize(r * 0.68f);
                    canvas.drawText(lbl, cx, cy + textPaint.getTextSize() * 0.35f, textPaint);
                    break;
                }
                case ICON_TOUCHPAD: {
                    tmp.set(cx - r * 1.3f, cy - r * 0.75f, cx + r * 1.3f, cy + r * 0.75f);
                    canvas.drawRoundRect(tmp, r * 0.25f, r * 0.25f, strokePaint);
                    canvas.drawCircle(cx - r * 0.4f, cy - r * 0.2f, 2.2f, fillPaint);
                    canvas.drawCircle(cx, cy - r * 0.2f, 2.2f, fillPaint);
                    canvas.drawCircle(cx + r * 0.4f, cy - r * 0.2f, 2.2f, fillPaint);
                    break;
                }
                case ICON_SELECT: {
                    tmp.set(cx - r * 0.85f, cy - r * 0.7f, cx + r * 0.2f, cy + r * 0.25f);
                    canvas.drawRect(tmp, strokePaint);
                    tmp.set(cx - r * 0.2f, cy - r * 0.25f, cx + r * 0.85f, cy + r * 0.7f);
                    canvas.drawRect(tmp, strokePaint);
                    break;
                }
                case ICON_HOME: {
                    canvas.drawCircle(cx, cy, r, strokePaint);
                    float xOff = r * 0.42f;
                    canvas.drawLine(cx - xOff, cy - xOff, cx + xOff, cy + xOff, strokePaint);
                    canvas.drawLine(cx + xOff, cy - xOff, cx - xOff, cy + xOff, strokePaint);
                    break;
                }
                case ICON_MENU: {
                    for (int i = -1; i <= 1; i++) {
                        float yy = cy + i * r * 0.45f;
                        canvas.drawLine(cx - r * 0.85f, yy, cx + r * 0.85f, yy, strokePaint);
                    }
                    break;
                }
                case ICON_SHARE: {
                    tmp.set(cx - r * 0.9f, cy - r * 0.55f, cx + r * 0.9f, cy + r * 0.7f);
                    canvas.drawRoundRect(tmp, r * 0.2f, r * 0.2f, strokePaint);
                    canvas.drawLine(cx, cy - r * 0.9f, cx, cy + r * 0.2f, strokePaint);
                    canvas.drawLine(cx - r * 0.35f, cy - r * 0.55f, cx, cy - r * 0.9f, strokePaint);
                    canvas.drawLine(cx + r * 0.35f, cy - r * 0.55f, cx, cy - r * 0.9f, strokePaint);
                    break;
                }
                case ICON_MIC_MUTE: {
                    tmp.set(cx - r * 0.32f, cy - r * 0.85f, cx + r * 0.32f, cy + r * 0.15f);
                    canvas.drawRoundRect(tmp, r * 0.32f, r * 0.32f, strokePaint);
                    tmp.set(cx - r * 0.6f, cy - r * 0.35f, cx + r * 0.6f, cy + r * 0.45f);
                    canvas.drawArc(tmp, 0f, 180f, false, strokePaint);
                    canvas.drawLine(cx, cy + r * 0.45f, cx, cy + r * 0.85f, strokePaint);
                    canvas.drawLine(cx - r * 0.85f, cy - r * 0.7f, cx + r * 0.85f, cy + r * 0.7f, strokePaint);
                    break;
                }
                case ICON_GP_AIM: {
                    // Stylized Controller Silhouette
                    tmp.set(cx - r * 1.25f, cy - r * 0.65f, cx + r * 1.25f, cy + r * 0.55f);
                    canvas.drawRoundRect(tmp, r * 0.6f, r * 0.6f, strokePaint);
                    canvas.drawLine(cx - r * 0.75f, cy - r * 0.05f, cx - r * 0.35f, cy - r * 0.05f, strokePaint);
                    canvas.drawLine(cx - r * 0.55f, cy - r * 0.25f, cx - r * 0.55f, cy + r * 0.15f, strokePaint);
                    canvas.drawCircle(cx + r * 0.45f, cy - r * 0.18f, r * 0.11f, fillPaint);
                    canvas.drawCircle(cx + r * 0.68f, cy + r * 0.05f, r * 0.11f, fillPaint);
                    break;
                }
                case ICON_RPAD: {
                    // Flat rectangular swipe pad emblem with bold "R" (never a circle)
                    tmp.set(cx - r * 1.25f, cy - r * 0.82f, cx + r * 1.25f, cy + r * 0.82f);
                    canvas.drawRoundRect(tmp, r * 0.22f, r * 0.22f, strokePaint);
                    textPaint.setTextSize(r * 1.15f);
                    canvas.drawText("R", cx, cy + textPaint.getTextSize() * 0.35f, textPaint);
                    break;
                }
                case ICON_VMOUSE_PAD: {
                    tmp.set(cx - r * 1.25f, cy - r * 0.82f, cx + r * 1.25f, cy + r * 0.82f);
                    canvas.drawRoundRect(tmp, r * 0.22f, r * 0.22f, strokePaint);
                    canvas.drawLine(cx - r * 0.3f, cy - r * 0.3f, cx + r * 0.3f, cy + r * 0.3f, strokePaint);
                    break;
                }
            }
        }

        private void drawArrow(Canvas canvas, float cx, float cy, float r, float deg) {
            canvas.save();
            canvas.rotate(deg, cx, cy);
            path.reset();
            path.moveTo(cx, cy - r * 0.9f);
            path.lineTo(cx + r * 0.78f, cy + r * 0.05f);
            path.lineTo(cx + r * 0.3f, cy + r * 0.05f);
            path.lineTo(cx + r * 0.3f, cy + r * 0.85f);
            path.lineTo(cx - r * 0.3f, cy + r * 0.85f);
            path.lineTo(cx - r * 0.3f, cy + r * 0.05f);
            path.lineTo(cx - r * 0.78f, cy + r * 0.05f);
            path.close();
            canvas.drawPath(path, strokePaint);
            canvas.restore();
        }
    }
}
