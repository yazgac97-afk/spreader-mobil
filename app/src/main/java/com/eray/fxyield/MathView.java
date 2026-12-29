package com.eray.fxyield;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import android.view.View;

/** Faiz formülünü ve hesabını kesirli, üslü gerçek matematik yazımıyla çizer. Genişliğe göre küçülür. */
@SuppressLint("ViewConstructor")
final class MathView extends View {
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Typeface rm, it;
    private final float max;
    private final int col, resCol;
    private String name, sub, top, bot, exp, res;

    MathView(Context c, float maxPx, int col, int resCol) {
        super(c);
        rm = Typeface.createFromAsset(c.getAssets(), "STIXGeneral.ttf");
        it = Typeface.createFromAsset(c.getAssets(), "STIXGeneralItalic.ttf");
        max = maxPx;
        this.col = col;
        this.resCol = resCol;
    }

    MathView set(String name, String sub, String top, String bot, String exp, String res) {
        this.name = name; this.sub = sub; this.top = top; this.bot = bot; this.exp = exp; this.res = res;
        requestLayout();
        invalidate();
        return this;
    }

    private float w(String s, Typeface t, float px) { p.setTypeface(t); p.setTextSize(px); return p.measureText(s); }

    private float put(Canvas c, String s, float x, float y, Typeface t, float px, int col) {
        float k = w(s, t, px);
        if (c != null) { p.setColor(col); p.setStyle(Paint.Style.FILL); c.drawText(s, x, y, p); }
        return x + k;
    }

    /** c null ise yalnız ölçer. */
    private float run(Canvas c, float px, float y) {
        float x = 0, a = px * 0.27f;
        x = put(c, name, x, y, it, px, col);
        if (!sub.isEmpty()) x = put(c, sub, x + px * 0.04f, y + px * 0.2f, rm, px * 0.68f, col);
        x = put(c, " = ", x, y, rm, px, col);
        float h0 = y - a - px * 1.12f, h1 = y - a + px * 1.02f, g = px * 0.16f;
        p.setStrokeWidth(Math.max(1.5f, px * 0.055f));
        if (c != null) { p.setStyle(Paint.Style.STROKE); p.setColor(col); path(c, x + g, h0 - px * 0.1f, h1 + px * 0.1f, g, true, true); }
        x += g * 2;
        if (c != null) { p.setStyle(Paint.Style.STROKE); p.setColor(col); path(c, x + g, h0, h1, g, true, false); }
        x += g * 1.7f;
        float fw = Math.max(w(top, rm, px), w(bot, rm, px)) + px * 0.2f;
        put(c, top, x + (fw - w(top, rm, px)) / 2, y - a - px * 0.22f, rm, px, col);
        put(c, bot, x + (fw - w(bot, rm, px)) / 2, y - a + px * 0.86f, rm, px, col);
        if (c != null) { p.setColor(col); p.setStyle(Paint.Style.STROKE); c.drawLine(x, y - a, x + fw, y - a, p); }
        x = put(c, " + 1", x + fw, y, rm, px, col);
        if (c != null) { p.setStyle(Paint.Style.STROKE); p.setColor(col); path(c, x + g * 0.4f, h0, h1, g, false, false); }
        x += g * 1.6f;
        x = put(c, exp, x, h0 + px * 0.35f, rm, px * 0.72f, col);
        x = put(c, " − 1", x, y, rm, px, col);
        if (c != null) { p.setStyle(Paint.Style.STROKE); p.setColor(col); path(c, x + g, h0 - px * 0.1f, h1 + px * 0.1f, g, false, true); }
        x += g * 1.6f;
        x = put(c, " × 365", x, y, rm, px, col);
        if (!res.isEmpty()) {
            x = put(c, " = ", x, y, rm, px, col);
            x = put(c, res, x, y, rm, px, resCol);
        }
        return x;
    }

    private void path(Canvas c, float x, float t, float b, float g, boolean open, boolean square) {
        Path q = new Path();
        float s = open ? 1 : -1;
        q.moveTo(x + s * g * 0.6f, t);
        if (square) { q.lineTo(x - s * g * 0.2f, t); q.lineTo(x - s * g * 0.2f, b); q.lineTo(x + s * g * 0.6f, b); }
        else q.cubicTo(x - s * g * 0.9f, t + (b - t) * 0.3f, x - s * g * 0.9f, b - (b - t) * 0.3f, x + s * g * 0.6f, b);
        c.drawPath(q, p);
    }

    private float px(int w) { float k = run(null, max, 0); return k <= w ? max : max * w / k * 0.985f; }

    @Override protected void onMeasure(int ws, int hs) {
        int w = MeasureSpec.getSize(ws);
        setMeasuredDimension(w, (int) (px(w) * 3f));
    }

    @Override protected void onDraw(Canvas c) { float k = px(getWidth()); run(c, k, k * 1.8f); }
}
