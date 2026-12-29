package dev.module.betterstatusbar;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.provider.Settings;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.Typeface;
import android.hardware.display.DisplayManager;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import android.view.Display;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.widget.TextView;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.concurrent.Executors;

import androidx.annotation.NonNull;

import io.github.libxposed.api.XposedInterface;
import io.github.libxposed.api.XposedModule;

/**
 * LSPosed module — status bar brightness gesture.
 */
@SuppressWarnings({"JavaReflectionMemberAccess", "ConstantConditions"})
public class BrightnessGestureHook extends XposedModule implements StatusBarTouchHandler.Target {

    private static final String TAG = "BrightnessGestureHook";
    private static final String SYSTEMUI_PACKAGE = "com.android.systemui";

    public BrightnessGestureHook() {
        super();
    }

    private void logMsg(String msg) {
        log(Log.DEBUG, TAG, msg);
    }

    private void logErr(String msg, Throwable t) {
        log(Log.ERROR, TAG, msg, t);
    }

    private static final String PHONE_STATUS_BAR_VIEW =
            "com.android.systemui.statusbar.phone.PhoneStatusBarView";
    private static final String SHADE_WINDOW_CLASS =
            "com.android.systemui.shade.NotificationShadeWindowView";
    private static final long INDICATOR_DISMISS_DELAY_MS = 800;

    // ── Per-gesture state ─────────────────────────────────────────────────────

    private float mDownX;
    private final StatusBarTouchHandler mTouch = new StatusBarTouchHandler(this);
    private float mInitialBrightness;
    private boolean mForwardingCancel;
    private boolean mResourcesInitialized;
    private int mPreviewGeneration;

    // ── Cached resources ──────────────────────────────────────────────────────

    private DisplayManager mDisplayManager;
    private WindowManager mWindowManager;
    private int mScreenWidth;
    private int mScreenHeight;
    private float mGestureSlopPx = 48f;
    private float mBrightnessMin = -1f;
    private float mBrightnessMax = 1.0f;

    private Method mSetTemporaryBrightnessMethod;
    private Method mSetBrightnessMethod;
    private Method mGetBrightnessInfoMethod;

    private Field mBrightnessField;
    private Field mBrightnessMinField;
    private Field mBrightnessMaxField;

    private final java.util.concurrent.ExecutorService mBgExecutor =
            Executors.newSingleThreadExecutor(r -> {
                Thread t = new Thread(r, "BrightnessGesture-BG");
                t.setDaemon(true);
                return t;
            });
    private Handler mMainHandler;

    // ── Indicator ─────────────────────────────────────────────────────────────

    private TextView mIndicatorView;
    private WindowManager.LayoutParams mIndicatorParams;
    private boolean mIndicatorAttached = false;
    private final Runnable mDismissIndicator = this::hideIndicator;
    private final Runnable mUpdateBrightness = this::updateBrightnessInternal;
    private float mPendingBrightness = -1f;
    private float mPendingFingerX = -1f;
    private long mLastUpdateTime = 0;
    private static final long UPDATE_THROTTLE_MS = 16; // ~60fps

    // ── Action Management ─────────────────────────────────────────────────────

    private final StatusBarActionManager mActionManager = new StatusBarActionManager();
    private StatusBarGestureDetector mGestureDetector;
    private final HapticHandler mHapticHandler = new HapticHandler();

    // ── Prefs ─────────────────────────────────────────────────────────────────

    private boolean mReceiverRegistered = false;
    private volatile boolean mGestureEnabled = true;
    private volatile boolean mOverlayEnabled  = true;
    private volatile boolean mRelativeEnabled = false;
    private volatile boolean mLoggingEnabled  = false;
    private volatile int mHapticIntensity = Prefs.DEFAULT_HAPTIC_INTENSITY;
    private volatile int mSwipeSensitivity = Prefs.DEFAULT_SWIPE_SENSITIVITY;

    // ── Entry point ───────────────────────────────────────────────────────────

    @Override
    public void onModuleLoaded(@NonNull ModuleLoadedParam param) {
        logMsg(TAG + ": module loaded in process: " + param.getProcessName());

        if (param.getProcessName().equals("dev.module.betterstatusbar")) {
            try {
                Method isModuleActive = ModuleStatusChecker.class.getDeclaredMethod("isModuleActive");
                Method getModuleApiVersion = ModuleStatusChecker.class.getDeclaredMethod("getModuleApiVersion");
                Method getModuleFramework = ModuleStatusChecker.class.getDeclaredMethod("getModuleFramework");
                Method getModuleFrameworkVersion = ModuleStatusChecker.class.getDeclaredMethod("getModuleFrameworkVersion");

                deoptimize(isModuleActive);
                deoptimize(getModuleApiVersion);
                deoptimize(getModuleFramework);
                deoptimize(getModuleFrameworkVersion);

                hook(isModuleActive).intercept(chain -> true);
                hook(getModuleApiVersion).intercept(chain -> getApiVersion());
                hook(getModuleFramework).intercept(chain -> getFrameworkName());
                hook(getModuleFrameworkVersion).intercept(chain -> getFrameworkVersion());
                logMsg(TAG + ": self-hooked ModuleStatusChecker with deoptimization");
            } catch (Throwable t) {
                logErr(TAG + ": self-hook failed", t);
            }
        }
    }

    @Override
    public void onPackageLoaded(@NonNull PackageLoadedParam lp) {
        logMsg(TAG + ": package loaded: " + lp.getPackageName());
        if (lp.getPackageName().equals("dev.module.betterstatusbar")) {
            return;
        }

        if (!SYSTEMUI_PACKAGE.equals(lp.getPackageName())) return;

        logMsg(TAG + ": loading in SystemUI");

        hookTouchTarget(PHONE_STATUS_BAR_VIEW, "onTouchEvent",
                lp.getDefaultClassLoader(), true);
        hookTouchTarget(SHADE_WINDOW_CLASS, "dispatchTouchEvent",
                lp.getDefaultClassLoader(), false);
        hookAttachedToWindow(PHONE_STATUS_BAR_VIEW,
                lp.getDefaultClassLoader());
    }

    private void hookAttachedToWindow(String className, ClassLoader classLoader) {
        try {
            Class<?> cls = Class.forName(className, false, classLoader);
            Method target = cls.getDeclaredMethod("onAttachedToWindow");
            deoptimize(target);
            hook(target).intercept(chain -> {
                Object result = chain.proceed();
                try {
                    View thisView = (View) chain.getThisObject();
                    initDisplayResources(thisView.getContext());
                } catch (Throwable t) {
                    logMsg(TAG + ": onAttachedToWindow init failed: " + t);
                }
                return result;
            });
            logMsg(TAG + ": hooked " + className + ".onAttachedToWindow");
        } catch (Throwable t) {
            logMsg(TAG + ": failed to hook onAttachedToWindow: " + t);
        }
    }

    private void registerPrefsReceiver(Context context) {
        if (mReceiverRegistered) return;

        updatePrefsFromContext(context);
        sendStatusBroadcast(context);

        BroadcastReceiver receiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context ctx, Intent intent) {
                if (!Prefs.ACTION_PREFS_CHANGED.equals(intent.getAction())) return;
                boolean wasEnabled = mGestureEnabled;
                boolean previousRelativeMode = mRelativeEnabled;
                
                mGestureEnabled = intent.getBooleanExtra(Prefs.KEY_GESTURE_ENABLED, true);
                mOverlayEnabled  = intent.getBooleanExtra(Prefs.KEY_OVERLAY_ENABLED,  true);
                mRelativeEnabled = intent.getBooleanExtra(Prefs.KEY_RELATIVE_BRIGHTNESS, false);
                mLoggingEnabled = intent.getBooleanExtra(Prefs.KEY_LOGGING_ENABLED, false);
                mHapticIntensity = intent.getIntExtra(Prefs.KEY_HAPTIC_INTENSITY, Prefs.DEFAULT_HAPTIC_INTENSITY);
                mSwipeSensitivity = intent.getIntExtra(Prefs.KEY_SWIPE_SENSITIVITY, Prefs.DEFAULT_SWIPE_SENSITIVITY);

                // Update Actions
                updateActionsFromIntent(intent);

                logMsg(TAG + ": prefs updated via broadcast");
                if ((wasEnabled && !mGestureEnabled) || previousRelativeMode != mRelativeEnabled) {
                    mTouch.cancel();
                }
                if (!mOverlayEnabled || !mGestureEnabled) removeIndicator();
            }
        };

        IntentFilter filter = new IntentFilter(Prefs.ACTION_PREFS_CHANGED);
        // SystemUI is a separate process; require the companion app's signature permission on the sender.
        context.getApplicationContext().registerReceiver(
                receiver, filter, Prefs.PERMISSION_SEND_PREFS, null, Context.RECEIVER_EXPORTED);
        mReceiverRegistered = true;
        logMsg(TAG + ": prefs receiver registered");
    }

    private void updatePrefsFromContext(Context context) {
        try {
            mGestureEnabled = Settings.Secure.getInt(context.getContentResolver(),
                    Prefs.KEY_GESTURE_ENABLED, Prefs.DEFAULT_GESTURE_ENABLED) == 1;
            mOverlayEnabled = Settings.Secure.getInt(context.getContentResolver(),
                    Prefs.KEY_OVERLAY_ENABLED, Prefs.DEFAULT_OVERLAY_ENABLED) == 1;
            mRelativeEnabled = Settings.Secure.getInt(context.getContentResolver(),
                    Prefs.KEY_RELATIVE_BRIGHTNESS, Prefs.DEFAULT_RELATIVE_BRIGHTNESS) == 1;
            mLoggingEnabled = Settings.Secure.getInt(context.getContentResolver(),
                    Prefs.KEY_LOGGING_ENABLED, Prefs.DEFAULT_LOGGING_ENABLED) == 1;
            mHapticIntensity = Settings.Secure.getInt(context.getContentResolver(),
                    Prefs.KEY_HAPTIC_INTENSITY, Prefs.DEFAULT_HAPTIC_INTENSITY);
            mSwipeSensitivity = Settings.Secure.getInt(context.getContentResolver(),
                    Prefs.KEY_SWIPE_SENSITIVITY, Prefs.DEFAULT_SWIPE_SENSITIVITY);

            updateActionsFromSecureSettings(context);
        } catch (Throwable t) {
            logMsg(TAG + ": updatePrefsFromContext failed: " + t);
        }
    }

    private void updateActionsFromIntent(Intent intent) {
        // Battery
        mActionManager.updateAction(StatusBarActionManager.Area.BATTERY, StatusBarGestureDetector.GestureType.SINGLE_TAP, intent.getStringExtra(Prefs.KEY_BATTERY_SINGLE_TAP_ACTION));
        mActionManager.updateAction(StatusBarActionManager.Area.BATTERY, StatusBarGestureDetector.GestureType.DOUBLE_TAP, intent.getStringExtra(Prefs.KEY_BATTERY_DOUBLE_TAP_ACTION));
        mActionManager.updateAction(StatusBarActionManager.Area.BATTERY, StatusBarGestureDetector.GestureType.LONG_TAP,   intent.getStringExtra(Prefs.KEY_BATTERY_LONG_TAP_ACTION));

        // Time
        mActionManager.updateAction(StatusBarActionManager.Area.TIME, StatusBarGestureDetector.GestureType.SINGLE_TAP, intent.getStringExtra(Prefs.KEY_TIME_SINGLE_TAP_ACTION));
        mActionManager.updateAction(StatusBarActionManager.Area.TIME, StatusBarGestureDetector.GestureType.DOUBLE_TAP, intent.getStringExtra(Prefs.KEY_TIME_DOUBLE_TAP_ACTION));
        mActionManager.updateAction(StatusBarActionManager.Area.TIME, StatusBarGestureDetector.GestureType.LONG_TAP,   intent.getStringExtra(Prefs.KEY_TIME_LONG_TAP_ACTION));

        // Background
        mActionManager.updateAction(StatusBarActionManager.Area.BACKGROUND, StatusBarGestureDetector.GestureType.SINGLE_TAP, intent.getStringExtra(Prefs.KEY_STATUSBAR_SINGLE_TAP_ACTION));
        mActionManager.updateAction(StatusBarActionManager.Area.BACKGROUND, StatusBarGestureDetector.GestureType.DOUBLE_TAP, intent.getStringExtra(Prefs.KEY_STATUSBAR_DOUBLE_TAP_ACTION));
        mActionManager.updateAction(StatusBarActionManager.Area.BACKGROUND, StatusBarGestureDetector.GestureType.LONG_TAP,   intent.getStringExtra(Prefs.KEY_STATUSBAR_LONG_TAP_ACTION));
    }

    private void updateActionsFromSecureSettings(Context context) {
        // Battery
        mActionManager.updateAction(StatusBarActionManager.Area.BATTERY, StatusBarGestureDetector.GestureType.SINGLE_TAP, getStringSafe(context, Prefs.KEY_BATTERY_SINGLE_TAP_ACTION, Prefs.DEFAULT_ACTION_BATTERY_TAP));
        mActionManager.updateAction(StatusBarActionManager.Area.BATTERY, StatusBarGestureDetector.GestureType.DOUBLE_TAP, getStringSafe(context, Prefs.KEY_BATTERY_DOUBLE_TAP_ACTION, ""));
        mActionManager.updateAction(StatusBarActionManager.Area.BATTERY, StatusBarGestureDetector.GestureType.LONG_TAP,   getStringSafe(context, Prefs.KEY_BATTERY_LONG_TAP_ACTION, ""));

        // Time
        mActionManager.updateAction(StatusBarActionManager.Area.TIME, StatusBarGestureDetector.GestureType.SINGLE_TAP, getStringSafe(context, Prefs.KEY_TIME_SINGLE_TAP_ACTION, Prefs.DEFAULT_ACTION_TIME_TAP));
        mActionManager.updateAction(StatusBarActionManager.Area.TIME, StatusBarGestureDetector.GestureType.DOUBLE_TAP, getStringSafe(context, Prefs.KEY_TIME_DOUBLE_TAP_ACTION, ""));
        mActionManager.updateAction(StatusBarActionManager.Area.TIME, StatusBarGestureDetector.GestureType.LONG_TAP,   getStringSafe(context, Prefs.KEY_TIME_LONG_TAP_ACTION, ""));

        // Background
        mActionManager.updateAction(StatusBarActionManager.Area.BACKGROUND, StatusBarGestureDetector.GestureType.SINGLE_TAP, getStringSafe(context, Prefs.KEY_STATUSBAR_SINGLE_TAP_ACTION, ""));
        mActionManager.updateAction(StatusBarActionManager.Area.BACKGROUND, StatusBarGestureDetector.GestureType.DOUBLE_TAP, getStringSafe(context, Prefs.KEY_STATUSBAR_DOUBLE_TAP_ACTION, ""));
        mActionManager.updateAction(StatusBarActionManager.Area.BACKGROUND, StatusBarGestureDetector.GestureType.LONG_TAP,   getStringSafe(context, Prefs.KEY_STATUSBAR_LONG_TAP_ACTION, ""));
    }

    private String getStringSafe(Context context, String key, String def) {
        String val = Settings.Secure.getString(context.getContentResolver(), key);
        return val != null ? val : def;
    }

    private void hookTouchTarget(String className, String methodName,
                                 ClassLoader classLoader,
                                 final boolean isStatusBarView) {
        try {
            Class<?> cls = Class.forName(className, false, classLoader);
            Method target = cls.getDeclaredMethod(methodName, MotionEvent.class);
            deoptimize(target);
            hook(target).intercept(chain -> interceptTouch(chain, isStatusBarView));
            logMsg(TAG + ": hooked " + className + "." + methodName);
        } catch (ClassNotFoundException e) {
            logMsg(TAG + ": class not found: " + className);
        } catch (NoSuchMethodException e) {
            logMsg(TAG + ": method not found: " + methodName);
        } catch (Throwable t) {
            logMsg(TAG + ": hook failed for " + className + ": " + t);
        }
    }

    Object interceptTouch(XposedInterface.Chain chain, boolean isStatusBarView) throws Throwable {
        MotionEvent ev = (MotionEvent) chain.getArgs().get(0);
        if (ev == null || mForwardingCancel) return chain.proceed();
        View view = (View) chain.getThisObject();
        if (!mResourcesInitialized && ev.getActionMasked() == MotionEvent.ACTION_DOWN) {
            try {
                initDisplayResources(view.getContext());
            } catch (RuntimeException e) {
                logErr(TAG + ": gesture initialization failed", e);
                return chain.proceed();
            }
        }
        StatusBarTouchHandler.Result result = handleTouchEvent(ev, isStatusBarView, view);
        if (result == StatusBarTouchHandler.Result.PASS) return chain.proceed();
        if (result == StatusBarTouchHandler.Result.CLAIM) {
            // DOWN went to System UI. End its stream before consuming the remaining moves.
            MotionEvent cancel = MotionEvent.obtain(ev);
            cancel.setAction(MotionEvent.ACTION_CANCEL);
            mForwardingCancel = true;
            try {
                chain.proceed(new Object[]{cancel});
            } finally {
                mForwardingCancel = false;
                cancel.recycle();
            }
        }
        return true;
    }

    private void initDisplayResources(Context context) {
        if (mMainHandler == null) mMainHandler = new Handler(Looper.getMainLooper());
        if (!mReceiverRegistered) {
            try {
                registerPrefsReceiver(context);
            } catch (RuntimeException e) {
                logErr(TAG + ": preference registration failed", e);
            }
        }
        mWindowManager = context.getSystemService(WindowManager.class);
        mDisplayManager = context.getSystemService(DisplayManager.class);
        mGestureSlopPx = Math.max(ViewConfiguration.get(context).getScaledTouchSlop(),
                12f * context.getResources().getDisplayMetrics().density);

        // Taps work even on ROMs without the brightness methods.
        if (mGestureDetector == null) {
            mGestureDetector = new StatusBarGestureDetector(context, (view, ev, type) -> {
                View tapped = findTappedView(view, ev.getX(), ev.getY());
                mActionManager.handleGesture(context, tapped, type);
                if (mLoggingEnabled) {
                    sendLog(context, "Gesture: " + type + " on " + tapped.getClass().getSimpleName());
                }
            });
        }
        mSetTemporaryBrightnessMethod = displayMethod(DisplayManager.class,
                "setTemporaryBrightness", int.class, float.class);
        mSetBrightnessMethod = displayMethod(DisplayManager.class, "setBrightness", int.class, float.class);
        mGetBrightnessInfoMethod = displayMethod(Display.class, "getBrightnessInfo");
        if (mIndicatorView == null) initIndicator(context);
        mResourcesInitialized = mDisplayManager != null && mWindowManager != null && mReceiverRegistered;
    }

    private Method displayMethod(Class<?> owner, String name, Class<?>... arguments) {
        try {
            Method method = owner.getDeclaredMethod(name, arguments);
            method.setAccessible(true);
            return method;
        } catch (ReflectiveOperationException | RuntimeException e) {
            logErr(TAG + ": unavailable display method " + name, e);
            return null;
        }
    }

    private void sendStatusBroadcast(Context context) {
        try {
            Intent intent = new Intent(Prefs.ACTION_MODULE_STATUS);
            intent.setPackage("dev.module.betterstatusbar");
            intent.putExtra(Prefs.EXTRA_FRAMEWORK_NAME, getFrameworkName());
            intent.putExtra(Prefs.EXTRA_FRAMEWORK_VERSION, getFrameworkVersion());
            intent.putExtra(Prefs.EXTRA_API_VERSION, getApiVersion());
            context.sendBroadcast(intent);
            logMsg(TAG + ": status broadcast sent from " + context.getPackageName());
        } catch (Throwable t) {
            logErr(TAG + ": failed to send status broadcast", t);
        }
    }

    private void sendLog(Context context, String msg) {
        try {
            Intent intent = new Intent(Prefs.ACTION_GESTURE_LOG);
            intent.setPackage("dev.module.betterstatusbar");
            intent.putExtra(Prefs.EXTRA_LOG_MESSAGE, msg);
            context.sendBroadcast(intent);
        } catch (Throwable t) {
            logMsg(TAG + ": sendLog failed: " + t);
        }
    }

    private View findTappedView(View root, float x, float y) {
        if (!(root instanceof android.view.ViewGroup)) {
            return root;
        }
        android.view.ViewGroup group = (android.view.ViewGroup) root;
        for (int i = group.getChildCount() - 1; i >= 0; i--) {
            View child = group.getChildAt(i);
            if (child.getVisibility() != View.VISIBLE) continue;
            float childX = x - child.getLeft();
            float childY = y - child.getTop();
            if (childX >= 0 && childX < child.getWidth() && childY >= 0 && childY < child.getHeight()) {
                return findTappedView(child, childX, childY);
            }
        }
        return root;
    }

    private boolean readBrightness() {
        if (mGetBrightnessInfoMethod == null || mDisplayManager == null) return false;
        try {
            Display display = mDisplayManager.getDisplay(Display.DEFAULT_DISPLAY);
            if (display == null) return false;
            Object info = mGetBrightnessInfoMethod.invoke(display);
            if (info == null) return false;
            float min = getFloatSafe(info, "brightnessMinimum", Float.NaN);
            float max = getFloatSafe(info, "brightnessMaximum", Float.NaN);
            float current = getFloatSafe(info, "brightness", Float.NaN);
            if (!BrightnessCalculator.validRange(min, max) || !Float.isFinite(current)
                    || current < 0f) return false;
            mBrightnessMin = min;
            mBrightnessMax = max;
            mInitialBrightness = Math.max(min, Math.min(max, current));
            return true;
        } catch (ReflectiveOperationException | RuntimeException e) {
            logErr(TAG + ": reading brightness failed", e);
            return false;
        }
    }

    private float getFloatSafe(Object obj, String fieldName, float def) {
        try {
            Field f;
            if (fieldName.equals("brightness")) {
                if (mBrightnessField == null) mBrightnessField = obj.getClass().getField(fieldName);
                f = mBrightnessField;
            } else if (fieldName.equals("brightnessMinimum")) {
                if (mBrightnessMinField == null) mBrightnessMinField = obj.getClass().getField(fieldName);
                f = mBrightnessMinField;
            } else if (fieldName.equals("brightnessMaximum")) {
                if (mBrightnessMaxField == null) mBrightnessMaxField = obj.getClass().getField(fieldName);
                f = mBrightnessMaxField;
            } else {
                f = obj.getClass().getField(fieldName);
            }
            Object val = f.get(obj);
            if (val instanceof Number) return ((Number) val).floatValue();
        } catch (Throwable ignored) {}
        return def;
    }

    private void initIndicator(Context context) {
        try {
            int accent  = resolveAccentColour(context);
            int textCol = getContrastingTextColour(accent);

            mIndicatorView = new TextView(context);
            mIndicatorView.setTextColor(textCol);
            mIndicatorView.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 13f);
            mIndicatorView.setTypeface(Typeface.DEFAULT_BOLD);
            mIndicatorView.setGravity(Gravity.CENTER);

            android.graphics.drawable.GradientDrawable bg =
                    new android.graphics.drawable.GradientDrawable();
            bg.setShape(android.graphics.drawable.GradientDrawable.RECTANGLE);
            bg.setCornerRadius(100f);
            bg.setColor(accent);
            mIndicatorView.setBackground(bg);

            float d = context.getResources().getDisplayMetrics().density;
            mIndicatorView.setPadding(
                    (int)(14*d), (int)(6*d), (int)(14*d), (int)(6*d));

            mIndicatorParams = new WindowManager.LayoutParams(
                    WindowManager.LayoutParams.WRAP_CONTENT,
                    WindowManager.LayoutParams.WRAP_CONTENT,
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                            | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                            | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                    PixelFormat.TRANSLUCENT);
            mIndicatorParams.gravity = Gravity.TOP | Gravity.START;
            mIndicatorView.setAlpha(0f);
        } catch (Throwable t) {
            logMsg(TAG + ": initIndicator failed: " + t);
        }
    }

    private int resolveAccentColour(Context context) {
        try { return context.getColor(android.R.color.system_accent1_600); }
        catch (Throwable t) { return Color.argb(210, 30, 30, 30); }
    }

    private static final double SRGB_LINEAR_THRESHOLD = 0.03928;
    private static final double SRGB_GAMMA_OFFSET = 0.055;
    private static final double SRGB_GAMMA_DIVISOR = 1.055;
    private static final double SRGB_GAMMA_EXPONENT = 2.4;
    private static final double LUMA_RED = 0.2126;
    private static final double LUMA_GREEN = 0.7152;
    private static final double LUMA_BLUE = 0.0722;
    private static final double CONTRAST_THRESHOLD = 0.35;

    private int getContrastingTextColour(int bg) {
        double r = Color.red(bg)/255.0, g = Color.green(bg)/255.0, b = Color.blue(bg)/255.0;
        r = r <= SRGB_LINEAR_THRESHOLD ? r / 12.92 : Math.pow((r + SRGB_GAMMA_OFFSET) / SRGB_GAMMA_DIVISOR, SRGB_GAMMA_EXPONENT);
        g = g <= SRGB_LINEAR_THRESHOLD ? g / 12.92 : Math.pow((g + SRGB_GAMMA_OFFSET) / SRGB_GAMMA_DIVISOR, SRGB_GAMMA_EXPONENT);
        b = b <= SRGB_LINEAR_THRESHOLD ? b / 12.92 : Math.pow((b + SRGB_GAMMA_OFFSET) / SRGB_GAMMA_DIVISOR, SRGB_GAMMA_EXPONENT);
        return (LUMA_RED * r + LUMA_GREEN * g + LUMA_BLUE * b) < CONTRAST_THRESHOLD ? Color.WHITE : Color.BLACK;
    }

    private int mLastIndicatorW = 0;

    private int linearToDisplayPct(float linear) {
        float min = mBrightnessMin;
        float max = mBrightnessMax;
        if (max <= min) { min = 0f; max = 1f; }

        float x;
        if (linear > max && max <= 1.0f) {
            if (linear <= 255.5f) x = linear / 255f;
            else if (linear <= 1023.5f) x = linear / 1023f;
            else x = 1.0f;
        } else {
            x = (linear - min) / (max - min);
        }
        
        float normalized = Math.max(0f, Math.min(1f, x));
        return Math.max(0, Math.min(100, Math.round(BrightnessCalculator.linearToGamma(normalized) * 100f)));
    }

    private void showIndicator(float fingerX, float targetValue) {
        if (mIndicatorView == null || mWindowManager == null || mMainHandler == null) return;
        if (!mOverlayEnabled) return;

        mMainHandler.removeCallbacks(mDismissIndicator);

        mIndicatorView.animate().cancel();
        int pct = linearToDisplayPct(targetValue);
        mIndicatorView.setText(pct + "%");
        
        if (mLastIndicatorW == 0 || pct % 10 == 0 || pct < 10 || pct > 90) {
            mIndicatorView.measure(
                    android.view.View.MeasureSpec.makeMeasureSpec(0, android.view.View.MeasureSpec.UNSPECIFIED),
                    android.view.View.MeasureSpec.makeMeasureSpec(0, android.view.View.MeasureSpec.UNSPECIFIED));
            mLastIndicatorW = mIndicatorView.getMeasuredWidth();
        }

        int viewW   = mLastIndicatorW;
        int yOffset = (int)(mScreenHeight * 0.055f);
        int xOffset = Math.max(4, Math.min(mScreenWidth - viewW - 4, (int)(fingerX - viewW / 2f)));

        mIndicatorParams.x = xOffset;
        mIndicatorParams.y = yOffset;

        try {
            if (!mIndicatorAttached) {
                mWindowManager.addView(mIndicatorView, mIndicatorParams);
                mIndicatorAttached = true;
            } else {
                mWindowManager.updateViewLayout(mIndicatorView, mIndicatorParams);
            }
            mIndicatorView.setAlpha(1f);
        } catch (Throwable ignored) {}
    }

    private void hideIndicator() {
        if (mIndicatorView == null || mMainHandler == null) return;
        mMainHandler.removeCallbacks(mDismissIndicator);
        mIndicatorView.animate().alpha(0f).setDuration(200).withEndAction(this::removeIndicator).start();
    }

    private void removeIndicator() {
        if (mMainHandler != null) mMainHandler.removeCallbacks(mDismissIndicator);
        if (mIndicatorView != null) mIndicatorView.animate().cancel();
        if (mIndicatorAttached && mWindowManager != null) {
            try { mWindowManager.removeView(mIndicatorView); }
            catch (RuntimeException e) { logErr(TAG + ": cannot remove indicator", e); }
            mIndicatorAttached = false;
        }
    }

    private void refreshWindowGeometry() {
        if (mWindowManager == null) return;
        mScreenWidth = mScreenHeight = 0;
        try {
            android.graphics.Rect bounds = mWindowManager.getCurrentWindowMetrics().getBounds();
            if (bounds.width() > 0 && bounds.height() > 0) {
                mScreenWidth = bounds.width();
                mScreenHeight = bounds.height();
            }
        } catch (RuntimeException e) {
            logErr(TAG + ": cannot refresh status bar window metrics", e);
        }
    }

    StatusBarTouchHandler.Result handleTouchEvent(MotionEvent ev, boolean isStatusBarView, View view) {
        boolean eligible = false;
        if (ev.getActionMasked() == MotionEvent.ACTION_DOWN) {
            refreshWindowGeometry();
            Display display = view.getDisplay();
            eligible = (display == null || display.getDisplayId() == Display.DEFAULT_DISPLAY)
                    && (isStatusBarView || inStatusBar(view, ev.getRawY()));
        }
        return mTouch.handle(view, ev, eligible, mGestureSlopPx, mGestureDetector);
    }

    static boolean inStatusBar(View view, float rawY) {
        WindowInsets insets = view.getRootWindowInsets();
        int top = insets == null ? 0
                : insets.getInsetsIgnoringVisibility(WindowInsets.Type.statusBars()).top;
        if (top <= 0) {
            // A detached or just-created shade may not have insets yet.
            top = Math.round(24 * view.getResources().getDisplayMetrics().density);
        }
        return rawY >= 0 && rawY < top;
    }

    @Override public boolean beginSwipe(View view, float downX, float x) {
        if (!mGestureEnabled || mMainHandler == null || mScreenWidth <= 0 || mScreenHeight <= 0
                || mSetTemporaryBrightnessMethod == null || mSetBrightnessMethod == null
                || !readBrightness()) return false;
        mDownX = downX;
        float first = computeBrightness(x);
        if (!Float.isFinite(first) || !setTemporaryBrightness(first)) return false;
        mPreviewGeneration++;
        mLastUpdateTime = SystemClock.uptimeMillis();
        mHapticHandler.start(view.getContext(), downX, mScreenWidth, mHapticIntensity);
        mHapticHandler.update(view, x);
        showIndicator(x, first);
        return true;
    }

    @Override public void updateSwipe(View view, float x) {
        if (!mGestureEnabled) {
            mTouch.cancel();
            return;
        }
        mHapticHandler.update(view, x);
        mPendingBrightness = computeBrightness(x);
        mPendingFingerX = x;
        long elapsed = SystemClock.uptimeMillis() - mLastUpdateTime;
        if (elapsed >= UPDATE_THROTTLE_MS) {
            mMainHandler.removeCallbacks(mUpdateBrightness);
            updateBrightnessInternal();
        } else if (!mMainHandler.hasCallbacks(mUpdateBrightness)) {
            mMainHandler.postDelayed(mUpdateBrightness, UPDATE_THROTTLE_MS - elapsed);
        }
    }

    private void updateBrightnessInternal() {
        if (mPendingBrightness < 0) return;
        if (!Float.isFinite(mPendingBrightness) || !setTemporaryBrightness(mPendingBrightness)) {
            mTouch.cancel();
            return;
        }
        showIndicator(mPendingFingerX, mPendingBrightness);
        mLastUpdateTime = SystemClock.uptimeMillis();
    }

    private void stopPreviewUpdates() {
        mMainHandler.removeCallbacks(mUpdateBrightness);
        mPendingBrightness = -1f;
        mPendingFingerX = -1f;
    }

    @Override public void cancelSwipe() {
        stopPreviewUpdates();
        // Android's BRIGHTNESS_INVALID_FLOAT sentinel clears only the temporary override.
        setTemporaryBrightness(Float.NaN);
        removeIndicator();
    }

    @Override public void finishSwipe(float fingerX) {
        float brightness = computeBrightness(fingerX);
        if (!mGestureEnabled || !Float.isFinite(brightness) || !setTemporaryBrightness(brightness)) {
            cancelSwipe();
            return;
        }
        stopPreviewUpdates();
        commitBrightness(brightness);
        showIndicator(fingerX, brightness);
        mMainHandler.postDelayed(mDismissIndicator, INDICATOR_DISMISS_DELAY_MS);
    }

    private float computeBrightness(float fingerX) {
        if (mRelativeEnabled) {
            return BrightnessCalculator.computeRelativeBrightness(
                    mInitialBrightness, mDownX, fingerX, mScreenWidth, mBrightnessMin,
                    mBrightnessMax, mSwipeSensitivity / 100f);
        }
        return BrightnessCalculator.computeAbsoluteBrightness(
                fingerX, mScreenWidth, mBrightnessMin, mBrightnessMax);
    }

    private boolean setTemporaryBrightness(float brightness) {
        try {
            mSetTemporaryBrightnessMethod.invoke(mDisplayManager, Display.DEFAULT_DISPLAY, brightness);
            return true;
        } catch (ReflectiveOperationException | RuntimeException e) {
            logErr(TAG + ": setTemporaryBrightness failed", e);
            return false;
        }
    }

    private void commitBrightness(float brightness) {
        int generation = mPreviewGeneration;
        mBgExecutor.execute(() -> {
            try {
                mSetBrightnessMethod.invoke(mDisplayManager, Display.DEFAULT_DISPLAY, brightness);
            } catch (ReflectiveOperationException | RuntimeException e) {
                logErr(TAG + ": setBrightness failed", e);
                mMainHandler.post(() -> {
                    if (generation == mPreviewGeneration) cancelSwipe();
                });
            }
        });
    }
}
