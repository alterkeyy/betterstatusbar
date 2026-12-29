package dev.module.betterstatusbar;

import android.content.Context;
import android.hardware.display.DisplayManager;
import android.os.Handler;
import android.os.Looper;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowInsets;
import android.graphics.Insets;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowLooper;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;

import io.github.libxposed.api.XposedInterface;

import static dev.module.betterstatusbar.StatusBarTouchHandler.Result.*;
import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

/** Exercise the hook's actual event and commit paths, replacing only the hidden display methods. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35)
public class BrightnessGestureHookTest {
    private BrightnessGestureHook hook;
    private View view;
    private ExecutorService commits;
    private static final List<Float> previews = new ArrayList<>();
    private static final List<Float> writes = new ArrayList<>();
    private static int reads;
    private static Sample sample;

    public static class Sample {
        public float brightness = .18f;
        public float brightnessMinimum = 0;
        public float brightnessMaximum = 1;
    }

    public static Sample read() { reads++; return sample; }
    public static void preview(int display, float value) { previews.add(value); }
    public static void save(int display, float value) { writes.add(value); }

    private void set(String name, Object value) throws Exception {
        Field field = BrightnessGestureHook.class.getDeclaredField(name);
        field.setAccessible(true);
        field.set(hook, value);
    }

    @Before public void setUp() throws Exception {
        previews.clear();
        writes.clear();
        reads = 0;
        sample = new Sample();
        Context context = RuntimeEnvironment.getApplication();
        view = new View(context);
        hook = new BrightnessGestureHook();
        set("mMainHandler", new Handler(Looper.getMainLooper()));
        set("mDisplayManager", context.getSystemService(DisplayManager.class));
        set("mScreenHeight", 2400);
        set("mScreenWidth", 1080);
        set("mHapticIntensity", 0);
        set("mGetBrightnessInfoMethod", getClass().getMethod("read"));
        set("mSetTemporaryBrightnessMethod", getClass().getMethod("preview", int.class, float.class));
        set("mSetBrightnessMethod", getClass().getMethod("save", int.class, float.class));
        Field executor = BrightnessGestureHook.class.getDeclaredField("mBgExecutor");
        executor.setAccessible(true);
        commits = (ExecutorService) executor.get(hook);
    }

    private StatusBarTouchHandler.Result touch(int action, float x, float y) {
        MotionEvent event = MotionEvent.obtain(100, 110, action, x, y, 0);
        try {
            return hook.handleTouchEvent(event, true, view);
        } finally {
            event.recycle();
        }
    }

    private void flush() throws Exception {
        ShadowLooper.idleMainLooper(50, TimeUnit.MILLISECONDS);
        commits.submit(() -> {}).get(2, TimeUnit.SECONDS);
    }

    @After public void close() {
        commits.shutdownNow();
    }

    private void swipe() {
        assertEquals(PASS, touch(MotionEvent.ACTION_DOWN, 100, 10));
        assertEquals(CLAIM, touch(MotionEvent.ACTION_MOVE, 550, 14));
        assertEquals(CONSUME, touch(MotionEvent.ACTION_MOVE, 700, 14));
    }

    @Test public void normalSwipeCommitsOnlyTheLastPosition() throws Exception {
        swipe();
        assertEquals(CONSUME, touch(MotionEvent.ACTION_UP, 810, 14));
        assertEquals(PASS, touch(MotionEvent.ACTION_UP, 810, 14));
        flush();
        assertEquals(1, writes.size());
        assertEquals(.2649f, writes.get(0), .001f);
        assertEquals(1, reads);
    }

    @Test public void originalTargetReceivesOneCancelWhenSwipeTakesOver() throws Throwable {
        set("mResourcesInitialized", true);
        XposedInterface.Chain chain = mock(XposedInterface.Chain.class);
        when(chain.getThisObject()).thenReturn(view);
        List<Integer> original = new ArrayList<>();
        List<Object> args = new ArrayList<>();
        when(chain.getArgs()).thenReturn(args);
        when(chain.proceed()).thenAnswer(call -> {
            original.add(((MotionEvent) args.get(0)).getActionMasked());
            return false;
        });
        when(chain.proceed(any(Object[].class))).thenAnswer(call -> {
            Object[] replaced = call.getArgument(0);
            original.add(((MotionEvent) replaced[0]).getActionMasked());
            return true;
        });
        int x = 100;
        for (int action : new int[]{MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE,
                MotionEvent.ACTION_MOVE, MotionEvent.ACTION_UP}) {
            MotionEvent event = MotionEvent.obtain(100, 110, action, x, 10, 0);
            args.clear();
            args.add(event);
            assertEquals(action != MotionEvent.ACTION_DOWN, hook.interceptTouch(chain, true));
            assertEquals(action, event.getActionMasked());
            event.recycle();
            x += 200;
        }
        flush();
        assertEquals(List.of(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_CANCEL), original);
        assertEquals(1, writes.size());
    }

    @Test public void relativeModeUsesOriginalTouchPositionAndSensitivity() throws Exception {
        set("mRelativeEnabled", true);
        set("mSwipeSensitivity", 150);
        swipe();
        touch(MotionEvent.ACTION_UP, 208, 14);
        flush();
        float expected = BrightnessCalculator.computeRelativeBrightness(.18f, 100, 208, 1080, 0, 1, 1.5f);
        assertEquals(1, writes.size());
        assertEquals(expected, writes.get(0), .0001f);
    }

    @Test public void detachedViewAndInvalidPositionsClearPendingPreview() throws Exception {
        swipe();
        Field handler = BrightnessGestureHook.class.getDeclaredField("mTouch");
        handler.setAccessible(true);
        ((StatusBarTouchHandler) handler.get(hook)).onViewDetachedFromWindow(view);
        assertEquals(PASS, touch(MotionEvent.ACTION_UP, 500, 10));
        assertTrue(Float.isNaN(previews.get(previews.size() - 1)));
        swipe();
        touch(MotionEvent.ACTION_UP, Float.NaN, 14);
        flush();
        assertTrue(writes.isEmpty());
        assertTrue(Float.isNaN(previews.get(previews.size() - 1)));
    }

    @Test public void longPressDoesNotAlsoStartBrightness() throws Exception {
        List<StatusBarGestureDetector.GestureType> gestures = new ArrayList<>();
        set("mGestureDetector", new StatusBarGestureDetector(view.getContext(),
                (source, event, type) -> gestures.add(type)));
        touch(MotionEvent.ACTION_DOWN, 100, 10);
        ShadowLooper.idleMainLooper(1000, TimeUnit.MILLISECONDS);
        assertEquals(List.of(StatusBarGestureDetector.GestureType.LONG_TAP), gestures);
        assertEquals(PASS, touch(MotionEvent.ACTION_MOVE, 500, 10));
        assertTrue(previews.isEmpty());
    }

    @Test public void cancelClearsTemporaryOverrideEvenIfReadbackHasChanged() throws Exception {
        swipe();
        sample.brightness = .72f;
        assertEquals(CONSUME, touch(MotionEvent.ACTION_CANCEL, 700, 14));
        flush();
        assertTrue(writes.isEmpty());
        assertEquals(1, reads);
        assertTrue(Float.isNaN(previews.get(previews.size() - 1)));
    }

    @Test public void cancelNeverCommitsAFallbackWhenReadbackIsLost() throws Exception {
        swipe();
        set("mGetBrightnessInfoMethod", null);
        touch(MotionEvent.ACTION_CANCEL, 700, 14);
        flush();
        assertTrue(writes.isEmpty());
        assertTrue(Float.isNaN(previews.get(previews.size() - 1)));
    }

    @Test public void pullingDownThenSidewaysStaysWithSystemUi() throws Exception {
        assertEquals(PASS, touch(MotionEvent.ACTION_DOWN, 100, 10));
        assertEquals(PASS, touch(MotionEvent.ACTION_MOVE, 105, 120));
        assertEquals(PASS, touch(MotionEvent.ACTION_MOVE, 500, 120));
        assertEquals(PASS, touch(MotionEvent.ACTION_UP, 500, 120));
        flush();
        assertTrue(previews.isEmpty());
        assertTrue(writes.isEmpty());
        assertEquals(0, reads);
    }

    @Test public void secondPointerAndDisabledSwipeDoNotCommitOrLeakUp() throws Exception {
        swipe();
        assertEquals(CONSUME, touch(MotionEvent.ACTION_POINTER_DOWN, 500, 10));
        assertEquals(CONSUME, touch(MotionEvent.ACTION_UP, 500, 10));
        swipe();
        set("mGestureEnabled", false);
        assertEquals(CONSUME, touch(MotionEvent.ACTION_MOVE, 750, 10));
        assertEquals(CONSUME, touch(MotionEvent.ACTION_UP, 750, 10));
        flush();
        assertTrue(writes.isEmpty());
        assertTrue(Float.isNaN(previews.get(previews.size() - 1)));
    }

    @Test public void newDownCancelsPreviousSwipeAndStartsFresh() throws Exception {
        swipe();
        assertEquals(PASS, touch(MotionEvent.ACTION_DOWN, 80, 20));
        assertEquals(PASS, touch(MotionEvent.ACTION_UP, 80, 20));
        flush();
        assertTrue(writes.isEmpty());
        assertTrue(Float.isNaN(previews.get(previews.size() - 1)));
        swipe();
        touch(MotionEvent.ACTION_UP, 620, 22);
        flush();
        assertEquals(1, writes.size());
    }

    @Test public void missingMethodOrInvalidSampleLeavesOriginalStreamAlone() throws Exception {
        for (int test = 0; test < 3; test++) {
            sample = new Sample();
            if (test == 0) sample.brightness = Float.NaN;
            if (test == 1) sample.brightnessMaximum = sample.brightnessMinimum;
            if (test == 2) set("mSetTemporaryBrightnessMethod", null);
            assertEquals(PASS, touch(MotionEvent.ACTION_DOWN, 100, 10));
            assertEquals(PASS, touch(MotionEvent.ACTION_MOVE, 800, 12));
            assertEquals(PASS, touch(MotionEvent.ACTION_UP, 800, 12));
        }
        flush();
        assertTrue(previews.isEmpty());
        assertTrue(writes.isEmpty());
    }

    @Test public void ordinaryTapsAndDisabledSwipesSkipDisplayReads() throws Exception {
        touch(MotionEvent.ACTION_DOWN, 200, 15);
        touch(MotionEvent.ACTION_UP, 200, 15);
        set("mGestureEnabled", false);
        touch(MotionEvent.ACTION_DOWN, 200, 15);
        assertEquals(PASS, touch(MotionEvent.ACTION_MOVE, 600, 15));
        assertEquals(0, reads);
    }

    @Test public void shadeUsesStatusBarInsetsInsteadOfScreenFraction() {
        View shade = new View(view.getContext()) {
            @Override public WindowInsets getRootWindowInsets() {
                return new WindowInsets.Builder().setInsetsIgnoringVisibility(
                        WindowInsets.Type.statusBars(), Insets.of(0, 76, 0, 0)).build();
            }
        };
        assertTrue(BrightnessGestureHook.inStatusBar(shade, 75));
        assertFalse(BrightnessGestureHook.inStatusBar(shade, 76));
        assertFalse(BrightnessGestureHook.inStatusBar(shade, 130));
    }
}
