package dev.module.betterstatusbar;

import android.animation.ValueAnimator;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.RenderEffect;
import android.graphics.RenderNode;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.animation.PathInterpolator;
import android.widget.FrameLayout;

import com.google.android.material.tabs.TabLayout;

import dev.oneuiproject.oneui.widget.BottomTabLayout;

/** A floating surface around the library tabs. The tabs own focus, hit testing and selection. */
public final class FloatingNavigation extends FrameLayout {
    private final float dp = getResources().getDisplayMetrics().density;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Rect bounds = new Rect();
    private final RectF pill = new RectF();
    private final int[] offset = new int[2];
    private final int[] origin = new int[2];
    private final int surface = getContext().getColor(R.color.tab_glass);
    private final int rim = getContext().getColor(R.color.tab_edge);
    private final int highlight = getContext().getColor(R.color.tab_selected);
    private final ValueAnimator slide = new ValueAnimator();
    private BottomTabLayout tabs;
    private View content;
    private RenderNode blur;
    private float position;
    private int selected;

    public FloatingNavigation(Context context, AttributeSet attrs) {
        super(context, attrs);
        setWillNotDraw(false);
        setClipToOutline(true);
        setOutlineProvider(new ViewOutlineProvider() {
            @Override public void getOutline(View view, Outline outline) {
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), view.getHeight() / 2f);
            }
        });
        slide.setDuration(240);
        slide.setInterpolator(new PathInterpolator(.2f, 0, .1f, 1));
        slide.addUpdateListener(anim -> {
            position = (float) anim.getAnimatedValue();
            invalidate();
        });
    }

    @Override protected void onFinishInflate() {
        super.onFinishInflate();
        tabs = findViewById(R.id.nav_view);
        tabs.setTabMode(TabLayout.MODE_FIXED);
        tabs.setTabGravity(TabLayout.GRAVITY_FILL);
        int active = getContext().getColor(R.color.main_text);
        int idle = getContext().getColor(R.color.secondary_text);
        tabs.setTabTextColors(idle, active);
        tabs.setTabIconTint(new ColorStateList(new int[][]{{android.R.attr.state_selected}, {}},
                new int[]{active, idle}));
    }

    void attachBackdrop(View toolbar) {
        content = toolbar;
        toolbar.getViewTreeObserver().addOnScrollChangedListener(this::invalidate);
    }

    void select(int page) {
        slide.cancel();
        selected = page;
        if (isLaidOut() && ValueAnimator.areAnimatorsEnabled()) {
            slide.setFloatValues(position, page);
            slide.start();
        } else {
            position = page;
            invalidate();
        }
    }

    @Override protected void onMeasure(int widthSpec, int heightSpec) {
        int width = Math.min(Math.round(318 * dp), MeasureSpec.getSize(widthSpec));
        super.onMeasure(MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY), heightSpec);
    }

    @Override protected void onDetachedFromWindow() {
        slide.cancel();
        position = selected;
        blur = null;
        super.onDetachedFromWindow();
    }

    // Only sample the app's content sibling. Including the navigation itself would recurse.
    private void drawBackdrop(Canvas canvas) {
        if (blur == null) {
            blur = new RenderNode("Navigation background");
            blur.setRenderEffect(RenderEffect.createBlurEffect(14 * dp, 14 * dp, Shader.TileMode.CLAMP));
        }
        content.getLocationInWindow(origin);
        getLocationInWindow(offset);
        blur.setPosition(0, 0, getWidth(), getHeight());
        Canvas recording = blur.beginRecording();
        try {
            recording.translate(origin[0] - offset[0], origin[1] - offset[1]);
            content.draw(recording);
        } finally {
            blur.endRecording();
        }
        canvas.drawRenderNode(blur);
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float h = getHeight(), w = getWidth();
        boolean glass = content != null && content.isLaidOut() && canvas.isHardwareAccelerated();
        if (glass) drawBackdrop(canvas);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(glass ? surface : surface | 0xff000000);
        canvas.drawRoundRect(0, 0, w, h, h / 2, h / 2, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(dp);
        paint.setColor(rim);
        canvas.drawRoundRect(dp / 2, dp / 2, w - dp / 2, h - dp / 2, h / 2, h / 2, paint);

        if (!(tabs.getChildAt(0) instanceof ViewGroup strip) || strip.getChildCount() <= selected) return;
        // Interpolate actual tab bounds so unequal label widths and RTL layouts work.
        int first = (int) position;
        int last = Math.min(first + 1, strip.getChildCount() - 1);
        measureTab(strip.getChildAt(first));
        float left = bounds.left;
        float right = bounds.right;
        measureTab(strip.getChildAt(last));
        float t = position - first;
        float gap = 5 * dp;
        pill.set(Math.max(gap, left + (bounds.left - left) * t), gap,
                Math.min(w - gap, right + (bounds.right - right) * t), h - gap);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(highlight);
        canvas.drawRoundRect(pill, h / 2, h / 2, paint);
    }

    private void measureTab(View tab) {
        tab.getDrawingRect(bounds);
        offsetDescendantRectToMyCoords(tab, bounds);
    }
}
