package com.android.pifmanager;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

/**
 * A soft light that follows the finger over the whole screen, like a cursor spotlight on a web page.
 * Sits on top of the content but takes no touches: MainActivity feeds it every event first.
 * Off when the system's animations are disabled (Settings > Remove animations).
 */
final class TouchSpotlight extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final int color;
    private final float radius;
    private float x, y, level; // level: 0 hidden .. 1 fully lit
    private ValueAnimator fade;

    TouchSpotlight(Context ctx, int color, float radiusPx) {
        super(ctx);
        this.color = color;
        this.radius = radiusPx;
        setWillNotDraw(false);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    void track(MotionEvent ev) {
        if (!ValueAnimator.areAnimatorsEnabled()) return;
        switch (ev.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                x = ev.getX();
                y = ev.getY();
                fadeTo(1f, 160);
                break;
            case MotionEvent.ACTION_MOVE:
                x = ev.getX();
                y = ev.getY();
                invalidate();
                break;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                fadeTo(0f, 420);
                break;
            default:
                break;
        }
    }

    private void fadeTo(float target, long ms) {
        if (fade != null) fade.cancel();
        fade = ValueAnimator.ofFloat(level, target);
        fade.setDuration(ms);
        fade.setInterpolator(new DecelerateInterpolator());
        fade.addUpdateListener(a -> {
            level = (float) a.getAnimatedValue();
            invalidate();
        });
        fade.start();
    }

    @Override
    protected void onDraw(Canvas c) {
        if (level <= 0.001f) return;
        int a = Math.round((color >>> 24) * level);
        int center = (color & 0x00FFFFFF) | (a << 24);
        paint.setShader(new RadialGradient(x, y, radius,
                new int[] {center, (color & 0x00FFFFFF) | ((a / 3) << 24), color & 0x00FFFFFF},
                new float[] {0f, 0.45f, 1f}, Shader.TileMode.CLAMP));
        c.drawCircle(x, y, radius, paint);
    }
}
