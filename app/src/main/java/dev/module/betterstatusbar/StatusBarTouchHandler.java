package dev.module.betterstatusbar;

import android.view.MotionEvent;
import android.view.View;

/** Own a stream only after its first decisive movement and a successful preview. */
final class StatusBarTouchHandler implements View.OnAttachStateChangeListener {
    enum Result { PASS, CLAIM, CONSUME }
    private enum Phase { IDLE, PENDING, SWIPING, DRAINING }

    interface Target {
        boolean beginSwipe(View view, float downX, float x);
        void updateSwipe(View view, float x);
        void finishSwipe(float x);
        void cancelSwipe();
    }

    private final Target target;
    private Phase phase = Phase.IDLE;
    private View owner;
    private StatusBarGestureDetector tapDetector;
    private int pointer;
    private long downTime;
    private float startX, startY;
    private int rotation;

    StatusBarTouchHandler(Target target) {
        this.target = target;
    }

    Result handle(View view, MotionEvent event, boolean eligible, float slop,
                  StatusBarGestureDetector taps) {
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            // Both hooked windows may see the same stream.
            if (owner != null && owner != view && downTime == event.getDownTime()) return Result.PASS;
            if (owner != null) {
                cancel();
                reset();
            }
            if (!eligible || event.getPointerCount() != 1 || !Float.isFinite(event.getX())
                    || !Float.isFinite(event.getY())) return Result.PASS;
            owner = view;
            tapDetector = taps;
            owner.addOnAttachStateChangeListener(this);
            downTime = event.getDownTime();
            pointer = event.getPointerId(0);
            startX = event.getX();
            startY = event.getY();
            rotation = rotationOf(view);
            phase = Phase.PENDING;
            if (taps != null) taps.onTouchEvent(view, event);
            return Result.PASS;
        }
        if (owner != view) return Result.PASS;

        boolean terminal = action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL;
        if (action == MotionEvent.ACTION_CANCEL || action == MotionEvent.ACTION_POINTER_DOWN
                || action == MotionEvent.ACTION_POINTER_UP || event.getPointerCount() != 1
                || event.getPointerId(0) != pointer || event.getDownTime() != downTime
                || rotationOf(view) != rotation || !Float.isFinite(event.getX())
                || !Float.isFinite(event.getY())) {
            cancel();
        }
        if (phase == Phase.DRAINING) {
            if (terminal) reset();
            return Result.CONSUME;
        }
        if (phase == Phase.IDLE) return Result.PASS;

        if (phase == Phase.PENDING) {
            if (taps != null) taps.onTouchEvent(view, event);
            if (terminal) {
                reset();
                return Result.PASS;
            }
            if (action != MotionEvent.ACTION_MOVE) return Result.PASS;
            float dx = Math.abs(event.getX() - startX);
            float dy = Math.abs(event.getY() - startY);
            if (Math.max(dx, dy) <= slop) return Result.PASS;

            boolean tapWon = taps != null && taps.hasTriggered();
            if (taps != null) taps.cancel();
            if (tapWon || dx <= dy * 2f || !target.beginSwipe(view, startX, event.getX())) {
                // Leave this entire stream to System UI, including later sideways moves.
                reset();
                return Result.PASS;
            }
            phase = Phase.SWIPING;
            return Result.CLAIM;
        }

        if (action == MotionEvent.ACTION_UP) {
            target.finishSwipe(event.getX());
            reset();
        } else if (action == MotionEvent.ACTION_MOVE) {
            target.updateSwipe(view, event.getX());
        }
        return Result.CONSUME;
    }

    private static int rotationOf(View view) {
        android.view.Display display = view.getDisplay();
        return display == null ? -1 : display.getRotation();
    }

    void cancel() {
        if (phase == Phase.SWIPING) {
            // The original view has already received CANCEL. Never forward an orphan UP.
            phase = Phase.DRAINING;
            target.cancelSwipe();
        } else if (phase == Phase.PENDING) {
            if (tapDetector != null) tapDetector.cancel();
            reset();
        }
    }

    private void reset() {
        if (owner != null) owner.removeOnAttachStateChangeListener(this);
        owner = null;
        tapDetector = null;
        phase = Phase.IDLE;
    }

    @Override public void onViewDetachedFromWindow(View view) {
        if (owner != view) return;
        cancel();
        reset();
    }

    @Override public void onViewAttachedToWindow(View view) {}
}
