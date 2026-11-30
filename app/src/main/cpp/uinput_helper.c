#include <errno.h>
#include <fcntl.h>
#include <jni.h>
#include <linux/input.h>
#include <linux/uinput.h>
#include <stdint.h>
#include <stdio.h>
#include <string.h>
#include <sys/ioctl.h>
#include <unistd.h>

/* Fallback Linux key/button constants in case NDK linux/input-event-codes.h is older */
#ifndef BTN_SIDE
#define BTN_SIDE 0x113
#endif
#ifndef BTN_EXTRA
#define BTN_EXTRA 0x114
#endif
#ifndef BTN_SOUTH
#define BTN_SOUTH 0x130
#endif
#ifndef BTN_EAST
#define BTN_EAST 0x131
#endif
#ifndef BTN_NORTH
#define BTN_NORTH 0x133
#endif
#ifndef BTN_WEST
#define BTN_WEST 0x134
#endif
#ifndef BTN_TL
#define BTN_TL 0x136
#endif
#ifndef BTN_TR
#define BTN_TR 0x137
#endif
#ifndef BTN_TL2
#define BTN_TL2 0x138
#endif
#ifndef BTN_TR2
#define BTN_TR2 0x139
#endif
#ifndef BTN_SELECT
#define BTN_SELECT 0x13a
#endif
#ifndef BTN_START
#define BTN_START 0x13b
#endif
#ifndef BTN_MODE
#define BTN_MODE 0x13c
#endif
#ifndef BTN_THUMBL
#define BTN_THUMBL 0x13d
#endif
#ifndef BTN_THUMBR
#define BTN_THUMBR 0x13e
#endif
#ifndef BTN_TOUCH
#define BTN_TOUCH 0x14a
#endif
#ifndef BTN_DPAD_UP
#define BTN_DPAD_UP 0x220
#endif
#ifndef BTN_DPAD_DOWN
#define BTN_DPAD_DOWN 0x221
#endif
#ifndef BTN_DPAD_LEFT
#define BTN_DPAD_LEFT 0x222
#endif
#ifndef BTN_DPAD_RIGHT
#define BTN_DPAD_RIGHT 0x223
#endif
#ifndef BTN_TRIGGER_HAPPY1
#define BTN_TRIGGER_HAPPY1 0x2c0
#endif
#ifndef KEY_RECORD
#define KEY_RECORD 167
#endif
#ifndef KEY_MICMUTE
#define KEY_MICMUTE 248
#endif
#ifndef ABS_X
#define ABS_X 0x00
#endif
#ifndef ABS_Y
#define ABS_Y 0x01
#endif
#ifndef ABS_Z
#define ABS_Z 0x02
#endif
#ifndef ABS_RX
#define ABS_RX 0x03
#endif
#ifndef ABS_RY
#define ABS_RY 0x04
#endif
#ifndef ABS_RZ
#define ABS_RZ 0x05
#endif
#ifndef ABS_HAT0X
#define ABS_HAT0X 0x10
#endif
#ifndef ABS_HAT0Y
#define ABS_HAT0Y 0x11
#endif

static int s_mouse_fd = -1;
static int s_kbd_fd = -1;
static int s_gamepad_fd = -1;

JNIEXPORT void JNICALL
Java_com_example_input_UinputBridge_nativeDestroyUinput(JNIEnv *env, jclass clazz) {
    (void) env;
    (void) clazz;
    if (s_mouse_fd >= 0) {
        ioctl(s_mouse_fd, UI_DEV_DESTROY);
        close(s_mouse_fd);
        s_mouse_fd = -1;
    }
    if (s_kbd_fd >= 0) {
        ioctl(s_kbd_fd, UI_DEV_DESTROY);
        close(s_kbd_fd);
        s_kbd_fd = -1;
    }
    if (s_gamepad_fd >= 0) {
        ioctl(s_gamepad_fd, UI_DEV_DESTROY);
        close(s_gamepad_fd);
        s_gamepad_fd = -1;
    }
}

JNIEXPORT jint JNICALL
Java_com_example_input_UinputBridge_nativeOpenMouseUinput(JNIEnv *env, jclass clazz) {
    (void) env;
    (void) clazz;

    if (s_mouse_fd >= 0) {
        ioctl(s_mouse_fd, UI_DEV_DESTROY);
        close(s_mouse_fd);
        s_mouse_fd = -1;
    }

    int fd = open("/dev/uinput", O_WRONLY | O_NONBLOCK | O_CLOEXEC);
    if (fd < 0) {
        fd = open("/dev/uinput", O_WRONLY | O_NONBLOCK);
    }
    if (fd < 0) {
        return -errno;
    }

    /* Strictly relative mouse mode ONLY: EV_SYN + EV_KEY + EV_REL (zero EV_ABS bits) */
    if (ioctl(fd, UI_SET_EVBIT, EV_SYN) < 0 ||
        ioctl(fd, UI_SET_EVBIT, EV_KEY) < 0 ||
        ioctl(fd, UI_SET_EVBIT, EV_REL) < 0) {
        int err = errno;
        close(fd);
        return -err;
    }

    /* Relative mouse axes: REL_X (0x00), REL_Y (0x01), REL_WHEEL (0x08), REL_HWHEEL (0x06) */
    ioctl(fd, UI_SET_RELBIT, REL_X);
    ioctl(fd, UI_SET_RELBIT, REL_Y);
    ioctl(fd, UI_SET_RELBIT, REL_WHEEL);
    ioctl(fd, UI_SET_RELBIT, REL_HWHEEL);

    /* Mouse buttons: LMB, RMB, MMB, MB4 Forward (BTN_SIDE), MB5 Back (BTN_EXTRA) */
    ioctl(fd, UI_SET_KEYBIT, BTN_LEFT);
    ioctl(fd, UI_SET_KEYBIT, BTN_RIGHT);
    ioctl(fd, UI_SET_KEYBIT, BTN_MIDDLE);
    ioctl(fd, UI_SET_KEYBIT, BTN_SIDE);
    ioctl(fd, UI_SET_KEYBIT, BTN_EXTRA);

    int setup_ok = 0;
#ifdef UI_DEV_SETUP
    struct uinput_setup usetup;
    memset(&usetup, 0, sizeof(usetup));
    usetup.id.bustype = BUS_USB;
    usetup.id.vendor = 0x1234;
    usetup.id.product = 0x5678;
    usetup.id.version = 1;
    snprintf(usetup.name, UINPUT_MAX_NAME_SIZE, "SwiftKeyM-VirtualMouse");
    if (ioctl(fd, UI_DEV_SETUP, &usetup) >= 0) {
        setup_ok = 1;
    }
#endif

    if (!setup_ok) {
        struct uinput_user_dev uidev;
        memset(&uidev, 0, sizeof(uidev));
        snprintf(uidev.name, UINPUT_MAX_NAME_SIZE, "SwiftKeyM-VirtualMouse");
        uidev.id.bustype = BUS_USB;
        uidev.id.vendor = 0x1234;
        uidev.id.product = 0x5678;
        uidev.id.version = 1;
        if (write(fd, &uidev, sizeof(uidev)) != (ssize_t) sizeof(uidev)) {
            int err = errno;
            close(fd);
            return -err;
        }
    }

    if (ioctl(fd, UI_DEV_CREATE) < 0) {
        int err = errno;
        close(fd);
        return -err;
    }

    s_mouse_fd = fd;
    usleep(50000);
    return fd;
}

JNIEXPORT jint JNICALL
Java_com_example_input_UinputBridge_nativeOpenKeyboardUinput(JNIEnv *env, jclass clazz) {
    (void) env;
    (void) clazz;

    if (s_kbd_fd >= 0) {
        ioctl(s_kbd_fd, UI_DEV_DESTROY);
        close(s_kbd_fd);
        s_kbd_fd = -1;
    }

    int fd = open("/dev/uinput", O_WRONLY | O_NONBLOCK | O_CLOEXEC);
    if (fd < 0) {
        fd = open("/dev/uinput", O_WRONLY | O_NONBLOCK);
    }
    if (fd < 0) {
        return -errno;
    }

    if (ioctl(fd, UI_SET_EVBIT, EV_SYN) < 0 ||
        ioctl(fd, UI_SET_EVBIT, EV_KEY) < 0) {
        int err = errno;
        close(fd);
        return -err;
    }

    /* Standard Linux keyboard keycodes 1..248 */
    for (int code = 1; code <= 248; code++) {
        ioctl(fd, UI_SET_KEYBIT, code);
    }

    int setup_ok = 0;
#ifdef UI_DEV_SETUP
    struct uinput_setup usetup;
    memset(&usetup, 0, sizeof(usetup));
    usetup.id.bustype = BUS_USB;
    usetup.id.vendor = 0x1234;
    usetup.id.product = 0x5679;
    usetup.id.version = 1;
    snprintf(usetup.name, UINPUT_MAX_NAME_SIZE, "SwiftKeyM-VirtualKeyboard");
    if (ioctl(fd, UI_DEV_SETUP, &usetup) >= 0) {
        setup_ok = 1;
    }
#endif

    if (!setup_ok) {
        struct uinput_user_dev uidev;
        memset(&uidev, 0, sizeof(uidev));
        snprintf(uidev.name, UINPUT_MAX_NAME_SIZE, "SwiftKeyM-VirtualKeyboard");
        uidev.id.bustype = BUS_USB;
        uidev.id.vendor = 0x1234;
        uidev.id.product = 0x5679;
        uidev.id.version = 1;
        if (write(fd, &uidev, sizeof(uidev)) != (ssize_t) sizeof(uidev)) {
            int err = errno;
            close(fd);
            return -err;
        }
    }

    if (ioctl(fd, UI_DEV_CREATE) < 0) {
        int err = errno;
        close(fd);
        return -err;
    }

    s_kbd_fd = fd;
    usleep(50000);
    return fd;
}

JNIEXPORT jint JNICALL
Java_com_example_input_UinputBridge_nativeOpenGamepadUinput(JNIEnv *env, jclass clazz) {
    (void) env;
    (void) clazz;

    if (s_gamepad_fd >= 0) {
        ioctl(s_gamepad_fd, UI_DEV_DESTROY);
        close(s_gamepad_fd);
        s_gamepad_fd = -1;
    }

    int fd = open("/dev/uinput", O_WRONLY | O_NONBLOCK | O_CLOEXEC);
    if (fd < 0) {
        fd = open("/dev/uinput", O_WRONLY | O_NONBLOCK);
    }
    if (fd < 0) {
        return -errno;
    }

    if (ioctl(fd, UI_SET_EVBIT, EV_SYN) < 0 ||
        ioctl(fd, UI_SET_EVBIT, EV_KEY) < 0 ||
        ioctl(fd, UI_SET_EVBIT, EV_ABS) < 0 ||
        ioctl(fd, UI_SET_EVBIT, EV_FF) < 0) {
        int err = errno;
        close(fd);
        return -err;
    }
    ioctl(fd, UI_SET_FFBIT, FF_RUMBLE);

    /* Gamepad buttons (Xbox 360 / Android Generic.kl compatible; omit BTN_TOUCH to prevent touch misclassification) */
    ioctl(fd, UI_SET_KEYBIT, BTN_SOUTH);
    ioctl(fd, UI_SET_KEYBIT, BTN_EAST);
    ioctl(fd, UI_SET_KEYBIT, BTN_NORTH);
    ioctl(fd, UI_SET_KEYBIT, BTN_WEST);
    ioctl(fd, UI_SET_KEYBIT, BTN_TL);
    ioctl(fd, UI_SET_KEYBIT, BTN_TR);
    ioctl(fd, UI_SET_KEYBIT, BTN_TL2);
    ioctl(fd, UI_SET_KEYBIT, BTN_TR2);
    ioctl(fd, UI_SET_KEYBIT, BTN_SELECT);
    ioctl(fd, UI_SET_KEYBIT, BTN_START);
    ioctl(fd, UI_SET_KEYBIT, BTN_MODE);
    ioctl(fd, UI_SET_KEYBIT, BTN_THUMBL);
    ioctl(fd, UI_SET_KEYBIT, BTN_THUMBR);
    ioctl(fd, UI_SET_KEYBIT, BTN_DPAD_UP);
    ioctl(fd, UI_SET_KEYBIT, BTN_DPAD_DOWN);
    ioctl(fd, UI_SET_KEYBIT, BTN_DPAD_LEFT);
    ioctl(fd, UI_SET_KEYBIT, BTN_DPAD_RIGHT);
    ioctl(fd, UI_SET_KEYBIT, BTN_TRIGGER_HAPPY1);
    ioctl(fd, UI_SET_KEYBIT, KEY_RECORD);
    ioctl(fd, UI_SET_KEYBIT, KEY_MICMUTE);

    /* Analog axes + Triggers + D-Pad Hat */
    ioctl(fd, UI_SET_ABSBIT, ABS_X);
    ioctl(fd, UI_SET_ABSBIT, ABS_Y);
    ioctl(fd, UI_SET_ABSBIT, ABS_Z);
    ioctl(fd, UI_SET_ABSBIT, ABS_RX);
    ioctl(fd, UI_SET_ABSBIT, ABS_RY);
    ioctl(fd, UI_SET_ABSBIT, ABS_RZ);
    ioctl(fd, UI_SET_ABSBIT, ABS_HAT0X);
    ioctl(fd, UI_SET_ABSBIT, ABS_HAT0Y);

    int setup_ok = 0;
#if defined(UI_DEV_SETUP) && defined(UI_ABS_SETUP)
    struct uinput_setup usetup;
    memset(&usetup, 0, sizeof(usetup));
    usetup.id.bustype = BUS_USB;
    usetup.id.vendor = 0x045e;
    usetup.id.product = 0x028e;
    usetup.id.version = 0x0110;
    snprintf(usetup.name, UINPUT_MAX_NAME_SIZE, "Microsoft X-Box 360 pad");

    if (ioctl(fd, UI_DEV_SETUP, &usetup) >= 0) {
        int abs_ok = 1;
        int stickAxes[4] = {ABS_X, ABS_Y, ABS_RX, ABS_RY};
        for (int i = 0; i < 4; i++) {
            struct uinput_abs_setup abs_setup;
            memset(&abs_setup, 0, sizeof(abs_setup));
            abs_setup.code = (uint16_t) stickAxes[i];
            abs_setup.absinfo.minimum = -32768;
            abs_setup.absinfo.maximum = 32767;
            abs_setup.absinfo.flat = 128;
            abs_setup.absinfo.fuzz = 16;
            if (ioctl(fd, UI_ABS_SETUP, &abs_setup) < 0) {
                abs_ok = 0;
                break;
            }
        }
        int triggerAxes[2] = {ABS_Z, ABS_RZ};
        for (int i = 0; i < 2 && abs_ok; i++) {
            struct uinput_abs_setup abs_setup;
            memset(&abs_setup, 0, sizeof(abs_setup));
            abs_setup.code = (uint16_t) triggerAxes[i];
            abs_setup.absinfo.minimum = 0;
            abs_setup.absinfo.maximum = 255;
            if (ioctl(fd, UI_ABS_SETUP, &abs_setup) < 0) {
                abs_ok = 0;
                break;
            }
        }
        int hatAxes[2] = {ABS_HAT0X, ABS_HAT0Y};
        for (int i = 0; i < 2 && abs_ok; i++) {
            struct uinput_abs_setup abs_setup;
            memset(&abs_setup, 0, sizeof(abs_setup));
            abs_setup.code = (uint16_t) hatAxes[i];
            abs_setup.absinfo.minimum = -1;
            abs_setup.absinfo.maximum = 1;
            if (ioctl(fd, UI_ABS_SETUP, &abs_setup) < 0) {
                abs_ok = 0;
                break;
            }
        }
        if (abs_ok) {
            setup_ok = 1;
        }
    }
#endif

    if (!setup_ok) {
        /* Fallback for older kernels without UI_ABS_SETUP */
        struct uinput_user_dev uidev;
        memset(&uidev, 0, sizeof(uidev));
        snprintf(uidev.name, UINPUT_MAX_NAME_SIZE, "Microsoft X-Box 360 pad");
        uidev.id.bustype = BUS_USB;
        uidev.id.vendor = 0x045e;
        uidev.id.product = 0x028e;
        uidev.id.version = 0x0110;

        int stickAxes[4] = {ABS_X, ABS_Y, ABS_RX, ABS_RY};
        for (int i = 0; i < 4; i++) {
            int a = stickAxes[i];
            uidev.absmin[a] = -32768;
            uidev.absmax[a] = 32767;
            uidev.absflat[a] = 128;
            uidev.absfuzz[a] = 16;
        }

        uidev.absmin[ABS_Z] = 0;
        uidev.absmax[ABS_Z] = 255;
        uidev.absmin[ABS_RZ] = 0;
        uidev.absmax[ABS_RZ] = 255;

        uidev.absmin[ABS_HAT0X] = -1;
        uidev.absmax[ABS_HAT0X] = 1;
        uidev.absmin[ABS_HAT0Y] = -1;
        uidev.absmax[ABS_HAT0Y] = 1;

        if (write(fd, &uidev, sizeof(uidev)) != (ssize_t) sizeof(uidev)) {
            int err = errno;
            close(fd);
            return -err;
        }
    }

    if (ioctl(fd, UI_DEV_CREATE) < 0) {
        int err = errno;
        close(fd);
        return -err;
    }

    s_gamepad_fd = fd;
    usleep(50000);
    return fd;
}

JNIEXPORT jboolean JNICALL
Java_com_example_input_UinputBridge_nativeInjectMouseButton(
        JNIEnv *env, jclass clazz, jint fd, jint linuxButton, jboolean down) {
    (void) env;
    (void) clazz;
    if (fd < 0) return JNI_FALSE;

    struct input_event events[2];
    memset(events, 0, sizeof(events));
    events[0].type = EV_KEY;
    events[0].code = (uint16_t) linuxButton;
    events[0].value = down ? 1 : 0;
    events[1].type = EV_SYN;
    events[1].code = SYN_REPORT;
    events[1].value = 0;

    ssize_t written = write(fd, events, sizeof(events));
    return (written == (ssize_t) sizeof(events)) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jboolean JNICALL
Java_com_example_input_UinputBridge_nativeInjectMouseMove(
        JNIEnv *env, jclass clazz, jint fd, jint dx, jint dy) {
    (void) env;
    (void) clazz;
    if (fd < 0) return JNI_FALSE;

    struct input_event events[3];
    memset(events, 0, sizeof(events));
    events[0].type = EV_REL;
    events[0].code = REL_X;
    events[0].value = (int32_t) dx;
    events[1].type = EV_REL;
    events[1].code = REL_Y;
    events[1].value = (int32_t) dy;
    events[2].type = EV_SYN;
    events[2].code = SYN_REPORT;
    events[2].value = 0;

    ssize_t written = write(fd, events, sizeof(events));
    return (written == (ssize_t) sizeof(events)) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jboolean JNICALL
Java_com_example_input_UinputBridge_nativeInjectMouseKeepAlive(
        JNIEnv *env, jclass clazz, jint fd) {
    (void) env;
    (void) clazz;
    if (fd < 0) return JNI_FALSE;

    struct input_event events[2];
    memset(events, 0, sizeof(events));
    events[0].type = EV_REL;
    events[0].code = REL_X;
    events[0].value = 0;
    events[1].type = EV_SYN;
    events[1].code = SYN_REPORT;
    events[1].value = 0;

    ssize_t written = write(fd, events, sizeof(events));
    return (written == (ssize_t) sizeof(events)) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jboolean JNICALL
Java_com_example_input_UinputBridge_nativeInjectMouseScroll(
        JNIEnv *env, jclass clazz, jint fd, jint vScroll, jint hScroll) {
    (void) env;
    (void) clazz;
    if (fd < 0) return JNI_FALSE;
    if (vScroll == 0 && hScroll == 0) return JNI_TRUE;

    struct input_event events[3];
    memset(events, 0, sizeof(events));
    int count = 0;
    if (vScroll != 0) {
        events[count].type = EV_REL;
        events[count].code = REL_WHEEL;
        events[count].value = (int32_t) vScroll;
        count++;
    }
    if (hScroll != 0) {
        events[count].type = EV_REL;
        events[count].code = REL_HWHEEL;
        events[count].value = (int32_t) hScroll;
        count++;
    }
    events[count].type = EV_SYN;
    events[count].code = SYN_REPORT;
    events[count].value = 0;
    count++;

    ssize_t bytes = (ssize_t) (count * sizeof(struct input_event));
    ssize_t written = write(fd, events, (size_t) bytes);
    return (written == bytes) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jboolean JNICALL
Java_com_example_input_UinputBridge_nativeInjectKey(
        JNIEnv *env, jclass clazz, jint fd, jint linuxKeyCode, jboolean down) {
    (void) env;
    (void) clazz;
    if (fd < 0 || linuxKeyCode <= 0) return JNI_FALSE;

    struct input_event events[2];
    memset(events, 0, sizeof(events));
    events[0].type = EV_KEY;
    events[0].code = (uint16_t) linuxKeyCode;
    events[0].value = down ? 1 : 0;
    events[1].type = EV_SYN;
    events[1].code = SYN_REPORT;
    events[1].value = 0;

    ssize_t written = write(fd, events, sizeof(events));
    return (written == (ssize_t) sizeof(events)) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jboolean JNICALL
Java_com_example_input_UinputBridge_nativeInjectGamepadButton(
        JNIEnv *env, jclass clazz, jint fd, jint linuxBtnCode, jboolean down) {
    (void) env;
    (void) clazz;
    if (fd < 0 || linuxBtnCode <= 0) return JNI_FALSE;

    struct input_event events[2];
    memset(events, 0, sizeof(events));
    events[0].type = EV_KEY;
    events[0].code = (uint16_t) linuxBtnCode;
    events[0].value = down ? 1 : 0;
    events[1].type = EV_SYN;
    events[1].code = SYN_REPORT;
    events[1].value = 0;

    ssize_t written = write(fd, events, sizeof(events));
    return (written == (ssize_t) sizeof(events)) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jboolean JNICALL
Java_com_example_input_UinputBridge_nativeInjectGamepadAxis(
        JNIEnv *env, jclass clazz, jint fd, jint axisCode, jint value) {
    (void) env;
    (void) clazz;
    if (fd < 0) return JNI_FALSE;

    struct input_event events[2];
    memset(events, 0, sizeof(events));
    events[0].type = EV_ABS;
    events[0].code = (uint16_t) axisCode;
    events[0].value = (int32_t) value;
    events[1].type = EV_SYN;
    events[1].code = SYN_REPORT;
    events[1].value = 0;

    ssize_t written = write(fd, events, sizeof(events));
    return (written == (ssize_t) sizeof(events)) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jboolean JNICALL
Java_com_example_input_UinputBridge_nativeInjectGamepadSticks(
        JNIEnv *env, jclass clazz, jint fd, jint lx, jint ly, jint rx, jint ry) {
    (void) env;
    (void) clazz;
    if (fd < 0) return JNI_FALSE;

    struct input_event events[5];
    memset(events, 0, sizeof(events));
    events[0].type = EV_ABS;
    events[0].code = ABS_X;
    events[0].value = (int32_t) lx;
    events[1].type = EV_ABS;
    events[1].code = ABS_Y;
    events[1].value = (int32_t) ly;
    events[2].type = EV_ABS;
    events[2].code = ABS_RX;
    events[2].value = (int32_t) rx;
    events[3].type = EV_ABS;
    events[3].code = ABS_RY;
    events[3].value = (int32_t) ry;
    events[4].type = EV_SYN;
    events[4].code = SYN_REPORT;
    events[4].value = 0;

    ssize_t written = write(fd, events, sizeof(events));
    return (written == (ssize_t) sizeof(events)) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jboolean JNICALL
Java_com_example_input_UinputBridge_nativeInjectGamepadHat(
        JNIEnv *env, jclass clazz, jint fd, jint hatX, jint hatY) {
    (void) env;
    (void) clazz;
    if (fd < 0) return JNI_FALSE;

    struct input_event events[3];
    memset(events, 0, sizeof(events));
    events[0].type = EV_ABS;
    events[0].code = ABS_HAT0X;
    events[0].value = (int32_t) hatX;
    events[1].type = EV_ABS;
    events[1].code = ABS_HAT0Y;
    events[1].value = (int32_t) hatY;
    events[2].type = EV_SYN;
    events[2].code = SYN_REPORT;
    events[2].value = 0;

    ssize_t written = write(fd, events, sizeof(events));
    return (written == (ssize_t) sizeof(events)) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT void JNICALL
Java_com_example_input_UinputBridge_nativeCloseUinput(JNIEnv *env, jclass clazz, jint fd) {
    (void) env;
    (void) clazz;
    if (fd >= 0) {
        ioctl(fd, UI_DEV_DESTROY);
        close(fd);
        if (fd == s_mouse_fd) s_mouse_fd = -1;
        if (fd == s_kbd_fd) s_kbd_fd = -1;
        if (fd == s_gamepad_fd) s_gamepad_fd = -1;
    }
}
