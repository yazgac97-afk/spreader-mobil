package com.eray.fxyield;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.PictureInPictureParams;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Canvas;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.util.Rational;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowManager;

import java.util.List;

public class MainActivity extends Activity {
    private Screen v;
    private Panels panel;
    private boolean asked;
    private boolean ice; // iceberg sayfası açık
    private final Runnable watch = () -> v.invalidate();

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        App.init(this);
        Window w = getWindow();
        w.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
        w.setStatusBarColor(0);
        w.setNavigationBarColor(0);
        if (Build.VERSION.SDK_INT >= 30) w.setDecorFitsSystemWindows(false);
        else w.getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        if (Build.VERSION.SDK_INT >= 28) {
            WindowManager.LayoutParams p = w.getAttributes();
            p.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
            w.setAttributes(p);
        }
        v = new Screen();
        setContentView(v);
        bars();
        keepOn();
        intent(getIntent());
    }

    @Override protected void onNewIntent(Intent i) { super.onNewIntent(i); intent(i); }

    private void intent(Intent i) {
        if (i != null && i.getBooleanExtra("sustur", false) && FeedService.me != null) FeedService.me.mute();
        if (BuildConfig.DEBUG && i != null && i.hasExtra("deneme")) test(i); // yalnız sanal telefon denemesi
    }

    private void test(Intent i) {
        if (i.hasExtra("anahtar")) { App.saveKey("DENE", i.getStringExtra("anahtar")); FeedService.rekey(); asked = true; }
        if (i.hasExtra("tema")) App.sp.edit().putInt("tema", i.getIntExtra("tema", 0)).apply();
        if (i.hasExtra("alarm")) {
            Core.Alarm a = new Core.Alarm();
            a.sym = Core.SPOT;
            a.up = true;
            a.v = i.getFloatExtra("alarm", 0);
            synchronized (Market.class) { App.alarms.clear(); App.alarms.add(a); }
            App.saveAlarms();
        }
        if (i.hasExtra("akis")) synchronized (Market.class) { // Ocak'ın alışından geçen işlem ve süren satış
            App.alarms.clear();
            List<Core.Contract> cs = Core.boards(Core.now().toLocalDate());
            String s = cs.get(cs.size() - 1).sym;
            for (int k = 0; k < 2; k++) {
                Core.Alarm x = new Core.Alarm();
                x.sym = s; x.kind = Core.PRINT + k; x.v = Market.q(s).bid; x.lot = k == 0 ? 20 : 300; x.rep = true;
                x.start(Core.now(), Flow.of(s));
                App.alarms.add(x);
            }
            App.saveAlarms();
        }
        if (i.hasExtra("gun")) Core.shift = i.getIntExtra("gun", 0);
        String p = i.getStringExtra("panel");
        if (p != null) v.postDelayed(() -> act(p), 400);
    }

    void bars() {
        boolean light = Painter.theme().name.equals("Beyaz");
        if (Build.VERSION.SDK_INT >= 30) {
            int m = android.view.WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS | android.view.WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
            if (getWindow().getInsetsController() != null) getWindow().getInsetsController().setSystemBarsAppearance(light ? m : 0, m);
        }
    }

    void keepOn() {
        if (App.on("ekran", false)) getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    }

    void redraw() { bars(); v.invalidate(); }

    @Override protected void onStart() {
        super.onStart();
        FeedService.visible = true;
        if (!FeedService.watchers.contains(watch)) FeedService.watchers.add(watch);
        if (FeedService.me != null) FeedService.me.win.hide();
        FeedService.start(this, "");
        v.tick();
        redraw();
        if (!App.hasKey() && !asked) {
            asked = true;
            v.post(() -> act("ayar"));
        }
    }

    @Override protected void onStop() {
        super.onStop();
        FeedService.visible = false;
        FeedService.watchers.remove(watch);
        FeedService s = FeedService.me;
        if (s != null) {
            if (App.on("kapaninca", true) && App.hasKey() && !isChangingConfigurations()) s.win.show();
            s.settle();
        }
    }

    /** Üstte gösterme izni yoksa Android'in kendi küçük penceresi (resim içinde resim) kullanılır. */
    @Override protected void onUserLeaveHint() {
        super.onUserLeaveHint();
        if (App.on("kapaninca", true) && App.hasKey() && !Settings.canDrawOverlays(this) && (panel == null || !leaving)) pip();
        leaving = false;
    }

    private boolean leaving; // izin ekranına gidiliyor

    private void pip() {
        if (!getPackageManager().hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)) return;
        try { enterPictureInPictureMode(new PictureInPictureParams.Builder().setAspectRatio(new Rational(22, 14)).build()); } catch (RuntimeException ignored) { }
    }

    /** Anahtar kabul edildi: ilk kurulumda gereken izinler sırayla istenir. */
    void connected() {
        redraw();
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
        else askOverlay();
    }

    @Override public void onRequestPermissionsResult(int r, String[] p, int[] g) { if (!Settings.canDrawOverlays(this) && !App.on("soruldu", false)) askOverlay(); }

    private void askOverlay() {
        if (Settings.canDrawOverlays(this)) return;
        App.set("soruldu", true);
        new AlertDialog.Builder(this).setTitle("Küçük pencere izni")
                .setMessage("Uygulamadan çıkınca fiyatların diğer uygulamaların üstünde görünmesi için açılan listede FX Yield’ı aç.\n\nAyar gri ise: Telefon ayarları > Apps > FX Yield > sağ üstteki üç nokta > Allow restricted settings.")
                .setPositiveButton("İzni aç", (d, w) -> { leaving = true; Panels.overlay(this); }).setNegativeButton("Şimdi değil", null).show();
    }

    private void act(String a) {
        if (panel != null) panel.close();
        panel = null;
        if (a.startsWith("ice:") || a.startsWith("sym:")) { ice = true; Painter.iceSym = a.substring(4); Painter.iceP = Double.NaN; Painter.icePg = 0; }
        if (a.startsWith("p:")) Painter.iceP = Double.parseDouble(a.substring(2));
        if (a.startsWith("gor:")) App.sp.edit().putInt("gorunum", Integer.parseInt(a.substring(4))).apply();
        if (a.startsWith("tahta:")) {
            App.sp.edit().putString("tahta", a.substring(6)).apply();
            if (App.view() == 0) App.sp.edit().putInt("gorunum", 1).apply();
        }
        switch (a) {
            case "kolon": (panel = new Panels(this)).columns(); break;
            case "ice": ice = true; Painter.iceHelp = false; break;
            case "icekapat": if (Painter.iceHelp) Painter.iceHelp = false; else ice = false; break;
            case "yardim": Painter.iceHelp = !Painter.iceHelp; break;
            case "sonra": Painter.icePg++; break;
            case "once": Painter.icePg--; break;
            case "haber":
                boolean on = App.on("iceHaber", true) || App.on("iceArka", false);
                App.set("iceHaber", !on);
                if (on) App.set("iceArka", false);
                break;
            case "yaz": (panel = new Panels(this)).price(); break;
            case "pencere":
                if (Settings.canDrawOverlays(this)) {
                    FeedService.start(this, FeedService.FLOAT);
                    moveTaskToBack(true);
                } else askOverlay();
                break;
            case "bos":
                App.set("bos", !App.on("bos", false));
                break;
            case "alarm":
                if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
                    requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
                (panel = new Panels(this)).alarms();
                break;
            case "vkg": (panel = new Panels(this)).vkg(); break;
            case "ayar": (panel = new Panels(this)).settings(); break;
        }
        redraw();
    }

    @Override public void onPictureInPictureModeChanged(boolean in, android.content.res.Configuration c) {
        super.onPictureInPictureModeChanged(in, c);
        if (in && panel != null) panel.close();
        v.invalidate();
    }

    @SuppressWarnings("deprecation")
    @Override public void onBackPressed() {
        if (ice) act("icekapat");
        else super.onBackPressed();
    }

    @Override protected void onDestroy() {
        if (panel != null) panel.close();
        super.onDestroy();
    }

    @SuppressLint("ViewConstructor")
    private final class Screen extends View {
        private Painter p;
        private float il, it, ir, ib, dens;
        private final Runnable sec = this::tick;

        Screen() { super(MainActivity.this); }

        void tick() {
            removeCallbacks(sec);
            invalidate();
            if (FeedService.visible) postDelayed(sec, 1000 - System.currentTimeMillis() % 1000 + 5);
        }

        @Override public WindowInsets onApplyWindowInsets(WindowInsets i) {
            if (Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets x = i.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                il = x.left; it = x.top; ir = x.right; ib = x.bottom;
            } else {
                il = i.getSystemWindowInsetLeft(); it = i.getSystemWindowInsetTop(); ir = i.getSystemWindowInsetRight(); ib = i.getSystemWindowInsetBottom();
            }
            invalidate();
            return i;
        }

        @Override protected void onDraw(Canvas c) {
            float d = getResources().getDisplayMetrics().density;
            if (p == null || dens != d) { p = new Painter(getContext(), d); dens = d; }
            synchronized (Market.class) {
                if (isInPictureInPictureMode()) p.mini(c, getWidth(), getHeight(), false, "");
                else if (ice) p.ice(c, getWidth(), getHeight(), il, it, ir, ib);
                else p.main(c, getWidth(), getHeight(), il, it, ir, ib);
            }
            if (p.busy) postInvalidateDelayed(33);
        }

        @SuppressLint("ClickableViewAccessibility")
        @Override public boolean onTouchEvent(MotionEvent e) {
            if (p == null) return false;
            String a = p.at(e.getX(), e.getY());
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN: p.down = a; invalidate(); break;
                case MotionEvent.ACTION_MOVE: if (!a.equals(p.down)) { p.down = ""; invalidate(); } break;
                case MotionEvent.ACTION_UP:
                    if (!a.isEmpty() && a.equals(p.down)) { performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY); act(a); }
                    p.down = "";
                    invalidate();
                    break;
                case MotionEvent.ACTION_CANCEL: p.down = ""; invalidate(); break;
            }
            return true;
        }
    }
}
