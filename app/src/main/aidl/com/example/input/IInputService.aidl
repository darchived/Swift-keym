package com.example.input;

interface IInputService {
    void injectKey(int keyCode, int action, int metaState) = 1;
    void injectMouseButton(int button, boolean down) = 2;
    void injectMouseMove(float dx, float dy) = 3;
    void injectMouseScroll(float vScroll, float hScroll) = 4;
    void setVirtualMouseActive(boolean active) = 5;
    void sendMouseKeepAlive() = 6;
    void resetAllInputs() = 7;
    String execShell(String command) = 8;
    boolean allowOverlayAppOps(String packageName) = 9;
    void destroyUinput() = 10;
    boolean injectPointerCapture(boolean capture) = 11;
    String getPointerCaptureDebugStatus() = 12;
    void setSmoothingFactor(float factor) = 13;
    void injectGamepadButton(int linuxBtnCode, boolean down) = 14;
    void injectGamepadAxis(int axisCode, int value) = 15;
    void injectGamepadSticks(int lx, int ly, int rx, int ry) = 16;
    void injectGamepadHat(int hatX, int hatY) = 17;
    void resetGamepad() = 18;
    void setGamepadRecoilOffset(int rxOffset, int ryOffset) = 19;
    void destroy() = 16777114;
}
