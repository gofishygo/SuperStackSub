package io.github.gofishygo.superstack;

import android.view.MotionEvent;

/**
 * Says what one touch amounted to. The pen is treated more kindly than a finger: its tip slips further
 * before it lifts, and a palm landing beside it makes Android cut its touch short and report the palm instead.
 */
final class Touch {
    static final int NONE = 0, DOWN = 1, FAR = 2, END = 3, TAP = 4, FORWARD = 5, BACK = 6;
    float x, y;    // where it came down
    long held;     // how long it stayed, in milliseconds
    private boolean down, pen;
    private long penAt = -10000;

    int read(MotionEvent e) {
        int tool = e.getToolType(0), a = e.getActionMasked();
        boolean stylus = tool == MotionEvent.TOOL_TYPE_STYLUS || tool == MotionEvent.TOOL_TYPE_ERASER;
        long now = e.getEventTime();
        if (stylus) penAt = now;
        else if (now - penAt < 700) return NONE;   // the hand that holds the pen
        if (a == MotionEvent.ACTION_DOWN) {
            x = e.getX();
            y = e.getY();
            pen = stylus;
            down = true;
            return DOWN;
        }
        if (!down) return NONE;
        float dx = e.getX() - x, dy = e.getY() - y, slop = pen ? 90 : 40;
        boolean far = Math.abs(dx) > slop || Math.abs(dy) > slop;
        if (a == MotionEvent.ACTION_MOVE) return far ? FAR : NONE;
        held = now - e.getDownTime();
        boolean cut = a == MotionEvent.ACTION_CANCEL && pen && held < 500;   // a pen's touch cut short still counts
        if (a != MotionEvent.ACTION_UP && a != MotionEvent.ACTION_CANCEL) return NONE;
        down = false;
        if (a == MotionEvent.ACTION_CANCEL && !cut) return END;
        if (Math.abs(dx) > 150 && Math.abs(dx) > 2 * Math.abs(dy)) return dx < 0 ? FORWARD : BACK;
        return far ? END : TAP;
    }
}
