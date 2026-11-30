package com.example.customcontrols;

/**
 * Data model for Swift KeyM virtual analog joystick.
 * stickMode: 0 = Keyboard WASD, 1 = Gamepad Left Stick (ABS_X/Y), 2 = Gamepad Right Stick (ABS_RX/RY).
 */
public class ControlJoystickData extends ControlData {

    public static final int MODE_WASD = 0;
    public static final int MODE_GAMEPAD_LEFT_STICK = 1;
    public static final int MODE_GAMEPAD_RIGHT_STICK = 2;

    public boolean forwardLock = true;
    public boolean absolute = false;
    public int stickMode = MODE_WASD;

    public ControlJoystickData() {
        super();
        this.name = "WASD";
        this.width = 136f;
        this.height = 136f;
        this.cornerRadius = 100f;
        this.bgColor = 0x4D2C2C2C;
        this.strokeColor = 0xCCFFFFFF;
        this.strokeWidth = 2;
        this.dynamicX = "0.06 * ${screen_width}";
        this.dynamicY = "0.48 * ${screen_height}";
        this.stickMode = MODE_WASD;
    }

    public ControlJoystickData(ControlJoystickData other) {
        super(other);
        if (other != null) {
            this.forwardLock = other.forwardLock;
            this.absolute = other.absolute;
            this.stickMode = other.stickMode;
        }
    }
}
