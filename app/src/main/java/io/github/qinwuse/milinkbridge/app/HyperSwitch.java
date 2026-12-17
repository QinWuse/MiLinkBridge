package io.github.qinwuse.milinkbridge.app;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

/** Minimal HyperOS-style pill switch with an animated thumb. */
public class HyperSwitch extends View {
    public interface OnCheckedChangeListener {
        void onCheckedChanged(HyperSwitch view, boolean isChecked);
    }

    private static final int COLOR_ON = Color.parseColor("#3482FF");
    private static final int COLOR_OFF = Color.parseColor("#D8DAE0");

    private final Paint trackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint thumbPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint shadowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF trackRect = new RectF();

    private boolean checked;
    private float progress;
    private OnCheckedChangeListener listener;
    private ValueAnimator animator;
    private final float density;

    public HyperSwitch(Context context) {
        this(context, null);
    }

    public HyperSwitch(Context context, AttributeSet attrs) {
        super(context, attrs);
        density = context.getResources().getDisplayMetrics().density;
        trackPaint.setStyle(Paint.Style.FILL);
        thumbPaint.setStyle(Paint.Style.FILL);
        thumbPaint.setColor(Color.WHITE);
        shadowPaint.setStyle(Paint.Style.FILL);
        shadowPaint.setColor(0x22000000);
        strokePaint.setStyle(Paint.Style.STROKE);
        strokePaint.setStrokeWidth(dp(0.75f));
        strokePaint.setColor(0x14000000);
        setClickable(true);
        setFocusable(true);
    }

    public boolean isChecked() {
        return checked;
    }

    public void setOnCheckedChangeListener(OnCheckedChangeListener listener) {
        this.listener = listener;
    }

    /** Updates state without invoking the listener (used when binding rows). */
    public void setChecked(boolean value) {
        if (animator != null) {
            animator.cancel();
            animator = null;
        }
        checked = value;
        progress = value ? 1f : 0f;
        invalidate();
    }

    @Override
    public boolean performClick() {
        super.performClick();
        toggle();
        return true;
    }

    private void toggle() {
        checked = !checked;
        if (animator != null) animator.cancel();
        animator = ValueAnimator.ofFloat(progress, checked ? 1f : 0f);
        animator.setDuration(180);
        animator.setInterpolator(new DecelerateInterpolator());
        animator.addUpdateListener(animation -> {
            progress = (float) animation.getAnimatedValue();
            invalidate();
        });
        animator.start();
        if (listener != null) listener.onCheckedChanged(this, checked);
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            setPressed(true);
            return true;
        }
        if (action == MotionEvent.ACTION_UP) {
            setPressed(false);
            if (isEnabled()) performClick();
            return true;
        }
        if (action == MotionEvent.ACTION_CANCEL) {
            setPressed(false);
            return true;
        }
        return super.onTouchEvent(event);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float w = getWidth();
        float h = getHeight();
        float pad = dp(2f);
        float trackTop = pad;
        float trackBottom = h - pad;
        float radius = (trackBottom - trackTop) / 2f;
        trackRect.set(0, trackTop, w, trackBottom);

        int trackColor = blend(COLOR_OFF, COLOR_ON, progress);
        trackPaint.setColor(trackColor);
        canvas.drawRoundRect(trackRect, radius, radius, trackPaint);

        float thumbRadius = radius - dp(2.5f);
        float left = dp(2.5f) + thumbRadius;
        float right = w - dp(2.5f) - thumbRadius;
        float cx = left + (right - left) * progress;
        float cy = h / 2f;

        canvas.drawCircle(cx, cy + dp(1.2f), thumbRadius, shadowPaint);
        canvas.drawCircle(cx, cy, thumbRadius, thumbPaint);
        canvas.drawCircle(cx, cy, thumbRadius, strokePaint);
    }

    private float dp(float value) {
        return value * density;
    }

    private static int blend(int from, int to, float fraction) {
        float t = Math.max(0f, Math.min(1f, fraction));
        int a = (int) (Color.alpha(from) + (Color.alpha(to) - Color.alpha(from)) * t);
        int r = (int) (Color.red(from) + (Color.red(to) - Color.red(from)) * t);
        int g = (int) (Color.green(from) + (Color.green(to) - Color.green(from)) * t);
        int b = (int) (Color.blue(from) + (Color.blue(to) - Color.blue(from)) * t);
        return Color.argb(a, r, g, b);
    }
}
