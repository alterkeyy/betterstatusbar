package dev.module.betterstatusbar;

import android.content.Context;
import android.os.SystemClock;
import android.util.Log;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.View;

public class StatusBarGestureDetector {
    private static final String TAG = "StatusBarGestureDetector";

    public enum GestureType {
        SINGLE_TAP,
        DOUBLE_TAP,
        LONG_TAP
    }

    public interface OnGestureListener {
        void onGesture(View view, MotionEvent ev, GestureType type);
    }

    private final GestureDetector mDetector;
    private final OnGestureListener mListener;
    private View mCurrentView;
    private boolean triggered;

    public StatusBarGestureDetector(Context context, OnGestureListener listener) {
        mListener = listener;
        mDetector = new GestureDetector(context, new GestureDetector.SimpleOnGestureListener() {
            @Override
            public boolean onSingleTapConfirmed(MotionEvent e) {
                if (mListener != null && mCurrentView != null) {
                    Log.d(TAG, "onSingleTapConfirmed");
                    mListener.onGesture(mCurrentView, e, GestureType.SINGLE_TAP);
                    return true;
                }
                return false;
            }

            @Override
            public boolean onDoubleTap(MotionEvent e) {
                if (mListener != null && mCurrentView != null) {
                    Log.d(TAG, "onDoubleTap");
                    triggered = true;
                    mListener.onGesture(mCurrentView, e, GestureType.DOUBLE_TAP);
                    return true;
                }
                return false;
            }

            @Override
            public void onLongPress(MotionEvent e) {
                if (mListener != null && mCurrentView != null) {
                    Log.d(TAG, "onLongPress");
                    triggered = true;
                    mListener.onGesture(mCurrentView, e, GestureType.LONG_TAP);
                }
            }
        });
    }

    public void onTouchEvent(View view, MotionEvent ev) {
        if (ev.getActionMasked() == MotionEvent.ACTION_DOWN) triggered = false;
        mCurrentView = view;
        mDetector.onTouchEvent(ev);
    }

    boolean hasTriggered() {
        return triggered;
    }

    void cancel() {
        long time = SystemClock.uptimeMillis();
        MotionEvent cancel = MotionEvent.obtain(time, time, MotionEvent.ACTION_CANCEL, 0, 0, 0);
        try {
            mDetector.onTouchEvent(cancel);
        } finally {
            cancel.recycle();
            mCurrentView = null;
        }
    }
}
