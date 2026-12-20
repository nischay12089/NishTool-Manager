package com.android.pifmanager;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.view.View;

/** The last 60 samples (0..100) as a line with a fading fill: the Monitor tab's history graph. */
final class SparkView extends View {
    private static final int N = 60;
    private final float[] vals = new float[N];
    private int count, head;
    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint base = new Paint();
    private final Path path = new Path();
    private final int color;

    SparkView(Context c, int color, float strokePx) {
        super(c);
        this.color = color;
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeWidth(strokePx);
        line.setStrokeJoin(Paint.Join.ROUND);
        line.setStrokeCap(Paint.Cap.ROUND);
        line.setColor(color);
        base.setColor((color & 0xFFFFFF) | 0x26000000); // the 0% line: the graph reads as a graph while it fills up
        base.setStrokeWidth(Math.max(1f, strokePx / 2));
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO); // the numbers beside it carry the value
    }

    void push(float v) {
        vals[head] = Math.max(0f, Math.min(100f, v));
        head = (head + 1) % N;
        if (count < N) count++;
        invalidate();
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        fill.setShader(new LinearGradient(0, 0, 0, h, (color & 0xFFFFFF) | 0x40000000, color & 0xFFFFFF,
                Shader.TileMode.CLAMP));
    }

    @Override
    protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight(), pad = line.getStrokeWidth();
        c.drawLine(0, h - pad, w, h - pad, base);
        if (count < 2) return;
        float step = w / (N - 1);
        path.reset();
        for (int i = 0; i < count; i++) {
            float v = vals[(head - count + i + N) % N];
            float x = w - (count - 1 - i) * step; // newest sample on the right edge
            float y = pad + (h - 2 * pad) * (1f - v / 100f);
            if (i == 0) path.moveTo(x, y); else path.lineTo(x, y);
        }
        c.drawPath(path, line);
        path.lineTo(w, h);
        path.lineTo(w - (count - 1) * step, h);
        path.close();
        c.drawPath(path, fill);
    }
}
