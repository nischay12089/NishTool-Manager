package com.android.pifmanager;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

/** Ring gauge for the Monitor dashboard: a track, an arc for 0..100 % from 12 o'clock, the value in the middle. */
final class RingView extends View {
    private final Paint track = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint arc = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint label = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF box = new RectF();
    private final String name;
    private float shown;
    private boolean known;
    private ValueAnimator anim;

    RingView(Context c, String name, int color, int trackColor, float strokePx, float textPx) {
        super(c);
        this.name = name;
        for (Paint p : new Paint[] { track, arc }) {
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(strokePx);
            p.setStrokeCap(Paint.Cap.ROUND);
        }
        track.setColor(trackColor);
        arc.setColor(color);
        label.setColor(color);
        label.setTextSize(textPx);
        label.setTextAlign(Paint.Align.CENTER);
        label.setTypeface(Typeface.create(Typeface.DEFAULT, 700, false));
        label.setFontVariationSettings("'wght' 700"); // ColorOS' variable system font ignores the typeface weight
        setContentDescription(name + " unavailable");
    }

    /** value in percent; negative = not readable (shows a dash). */
    void set(float value) {
        known = value >= 0;
        float to = known ? Math.max(0f, Math.min(100f, value)) : 0f;
        setContentDescription(known ? name + " " + Math.round(to) + " percent" : name + " unavailable");
        if (anim != null) anim.cancel();
        anim = ValueAnimator.ofFloat(shown, to);
        anim.setDuration(450L);
        anim.setInterpolator(new DecelerateInterpolator());
        anim.addUpdateListener(a -> {
            shown = (float) a.getAnimatedValue();
            invalidate();
        });
        anim.start();
    }

    @Override
    protected void onDraw(Canvas c) {
        float half = arc.getStrokeWidth() / 2f;
        float size = Math.min(getWidth(), getHeight());
        float left = (getWidth() - size) / 2f, top = (getHeight() - size) / 2f;
        box.set(left + half, top + half, left + size - half, top + size - half);
        c.drawArc(box, 0f, 360f, false, track);
        if (known && shown > 0.5f) c.drawArc(box, -90f, 3.6f * shown, false, arc);
        float y = box.centerY() - (label.descent() + label.ascent()) / 2f;
        c.drawText(known ? Math.round(shown) + "%" : "–", box.centerX(), y, label);
    }
}
