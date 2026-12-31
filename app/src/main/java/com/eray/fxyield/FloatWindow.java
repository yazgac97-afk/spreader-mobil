package com.eray.fxyield;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.os.Build;
import android.os.SystemClock;
import android.provider.Settings;
import android.util.DisplayMetrics;
import android.util.Log;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;

/** Diğer uygulamaların üstünde duran küçük pencere: sürüklenir, köşesinden boyutlanır, dokununca uygulama açılır. */
@SuppressLint("ViewConstructor")
final class FloatWindow extends View {
    private final FeedService svc;
    private final WindowManager wm;
    private WindowManager.LayoutParams lp;
    private Painter pt;
    private volatile boolean on;
    private String flash = "";
    private long flashEnd;
    private float dx, dy, dp;
    private int ox, oy, ow, oh;
    private long t0;
    private boolean moved, size;

    FloatWindow(FeedService s) {
        super(s);
        svc = s;
        wm = (WindowManager) s.getSystemService(Context.WINDOW_SERVICE);
    }

    boolean shown() { return on; }

    private Rect screen() {
        if (Build.VERSION.SDK_INT >= 30) return new Rect(0, 0, wm.getMaximumWindowMetrics().getBounds().width(), wm.getMaximumWindowMetrics().getBounds().height());
        DisplayMetrics m = new DisplayMetrics();
        wm.getDefaultDisplay().getRealMetrics(m);
        return new Rect(0, 0, m.widthPixels, m.heightPixels);
    }

    void show() {
        if (on || !Settings.canDrawOverlays(svc)) return;
        dp = svc.getResources().getDisplayMetrics().density;
        pt = new Painter(svc, dp);
        lp = new WindowManager.LayoutParams(0, 0, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS, PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP | Gravity.START;
        lp.setTitle("FX Yield");
        load();
        try {
            wm.addView(this, lp);
            on = true;
            App.set("acik", true);
            tick();
        } catch (RuntimeException e) {
            Log.w("FXYield", "pencere", e);
        }
    }

    void hide() {
        if (!on) return;
        on = false;
        removeCallbacks(sec);
        try { wm.removeView(this); } catch (RuntimeException ignored) { }
        svc.settle();
    }

    /** Boyut dp olarak saklanır; konum ekranın oranı olarak. Böylece telefon katlanınca da ekranda kalır. */
    private void load() {
        Rect s = screen();
        lp.width = (int) (App.sp.getFloat("pw", 300) * dp);
        lp.height = (int) (App.sp.getFloat("ph", 200) * dp);
        fit(s);
        lp.x = (int) (App.sp.getFloat("px", 0.5f) * (s.width() - lp.width));
        lp.y = (int) (App.sp.getFloat("py", 0.12f) * (s.height() - lp.height));
    }

    private void fit(Rect s) {
        lp.width = (int) Math.max(120 * dp, Math.min(lp.width, s.width() * 0.96f));
        lp.height = (int) Math.max(64 * dp, Math.min(lp.height, s.height() * 0.6f));
    }

    void refit() {
        if (!on) return;
        load();
        wm.updateViewLayout(this, lp);
    }

    void redraw() { if (on) invalidate(); }

    void flash(String s) {
        flash = s;
        flashEnd = SystemClock.uptimeMillis() + 15_000;
        redraw();
    }

    private final Runnable sec = this::tick;

    private void tick() {
        if (!on) return;
        invalidate();
        removeCallbacks(sec);
        postDelayed(sec, 1000 - System.currentTimeMillis() % 1000 + 5);
    }

    @Override protected void onDraw(Canvas c) {
        if (SystemClock.uptimeMillis() > flashEnd) flash = "";
        synchronized (Market.class) { pt.mini(c, getWidth(), getHeight(), true, flash); }
        if (pt.busy) postInvalidateDelayed(33);
    }

    @SuppressLint("ClickableViewAccessibility")
    @Override public boolean onTouchEvent(MotionEvent e) {
        float x = e.getRawX(), y = e.getRawY();
        Rect s = screen();
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                dx = x;
                dy = y;
                ox = lp.x;
                oy = lp.y;
                ow = lp.width;
                oh = lp.height;
                t0 = SystemClock.uptimeMillis();
                moved = false;
                size = e.getX() > getWidth() - 28 * dp && e.getY() > getHeight() - 28 * dp;
                return true;
            case MotionEvent.ACTION_MOVE:
                if (!moved && Math.hypot(x - dx, y - dy) < 6 * dp) return true;
                moved = true;
                if (size) {
                    lp.width = (int) (ow + x - dx);
                    lp.height = (int) (oh + y - dy);
                    fit(s);
                } else {
                    lp.x = Math.max(0, Math.min((int) (ox + x - dx), s.width() - lp.width));
                    lp.y = Math.max(0, Math.min((int) (oy + y - dy), s.height() - lp.height));
                }
                if (on) wm.updateViewLayout(this, lp);
                return true;
            case MotionEvent.ACTION_UP:
                if (moved) {
                    App.sp.edit().putFloat("pw", lp.width / dp).putFloat("ph", lp.height / dp)
                            .putFloat("px", lp.x / Math.max(1f, s.width() - lp.width)).putFloat("py", lp.y / Math.max(1f, s.height() - lp.height)).apply();
                    return true;
                }
                if (SystemClock.uptimeMillis() - t0 > 600) return true;
                svc.mute();
                if (pt.at(e.getX(), e.getY()).equals("kapat")) {
                    App.set("acik", false);
                    hide();
                } else {
                    svc.startActivity(new Intent(svc, MainActivity.class).setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT));
                }
                return true;
        }
        return true;
    }
}
