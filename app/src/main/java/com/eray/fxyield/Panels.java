package com.eray.fxyield;

import android.app.Activity;
import android.app.DatePickerDialog;
import android.app.Dialog;
import android.content.Context;
import android.content.Intent;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.PowerManager;
import android.provider.Settings;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.function.Supplier;

/** Ayar, alarm ve VKG panelleri. */
final class Panels {
    private final Activity a;
    private final float dp;
    private final Painter.Theme t = Painter.theme();
    private final Typeface reg, med, bold;
    private Dialog dlg;
    private LinearLayout col;
    private Runnable watch;

    Panels(Activity a) {
        this.a = a;
        dp = a.getResources().getDisplayMetrics().density;
        reg = Typeface.createFromAsset(a.getAssets(), "Roboto-Regular.ttf");
        med = Typeface.createFromAsset(a.getAssets(), "Roboto-Medium.ttf");
        bold = Typeface.createFromAsset(a.getAssets(), "Roboto-Bold.ttf");
    }

    private int px(float v) { return Math.round(v * dp); }

    private GradientDrawable bg(int c, float r) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(c);
        g.setCornerRadius(r * dp);
        return g;
    }

    private TextView txt(String s, float sz, int c, Typeface f) {
        TextView v = new TextView(a);
        v.setText(s);
        v.setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, sz);
        v.setTextColor(c);
        v.setTypeface(f);
        v.setIncludeFontPadding(false);
        return v;
    }

    private TextView btn(String s, boolean on, Runnable r) {
        TextView v = txt(s, 14, on ? 0xFFFFFFFF : t.text, med);
        v.setGravity(Gravity.CENTER);
        v.setMaxLines(1);
        v.setAutoSizeTextTypeUniformWithConfiguration(9, 14, 1, android.util.TypedValue.COMPLEX_UNIT_DIP);
        v.setPadding(px(6), 0, px(6), 0);
        v.setBackground(bg(on ? t.bid : t.hover, 7));
        v.setMinHeight(px(38));
        v.setOnClickListener(x -> r.run());
        return v;
    }

    private LinearLayout row(View... v) {
        LinearLayout l = new LinearLayout(a);
        for (int i = 0; i < v.length; i++) {
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, px(40), 1);
            if (i > 0) p.leftMargin = px(6);
            l.addView(v[i], p);
        }
        return l;
    }

    private void add(View v, float top) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        p.topMargin = px(top);
        col.addView(v, p);
    }

    private void lab(String s) { add(txt(s, 12.5f, t.muted, reg), 14); }

    private EditText edit(String hint, String val, int type) {
        EditText e = new EditText(a);
        e.setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, 16);
        e.setTextColor(t.text);
        e.setHintTextColor(t.muted);
        e.setHint(hint);
        e.setText(val);
        e.setSingleLine(true);
        e.setInputType(type);
        e.setTypeface(med);
        e.setImeOptions(EditorInfo.IME_ACTION_DONE);
        GradientDrawable g = bg(t.bg, 7);
        g.setStroke(px(1), t.line);
        e.setBackground(g);
        e.setPadding(px(12), px(10), px(12), px(10));
        return e;
    }

    private void open(String title) {
        dlg = new Dialog(a);
        dlg.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackground(bg(t.panel, 14));
        LinearLayout h = new LinearLayout(a);
        h.setGravity(Gravity.CENTER_VERTICAL);
        h.setPadding(px(18), px(12), px(10), px(4));
        h.addView(txt(title, 18, t.text, bold), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        TextView x = btn("Kapat", false, () -> dlg.dismiss());
        h.addView(x, new LinearLayout.LayoutParams(px(72), px(36)));
        box.addView(h);
        ScrollView sc = new ScrollView(a);
        sc.setVerticalScrollBarEnabled(false);
        col = new LinearLayout(a);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(px(18), 0, px(18), px(18));
        sc.addView(col);
        box.addView(sc);
        dlg.setContentView(box);
        Window w = dlg.getWindow();
        w.setBackgroundDrawable(new ColorDrawable(0));
        w.setLayout(Math.min(a.getWindow().getDecorView().getWidth() - px(16), px(460)), ViewGroup.LayoutParams.WRAP_CONTENT);
        w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE | WindowManager.LayoutParams.SOFT_INPUT_STATE_HIDDEN);
        dlg.setOnDismissListener(d -> {
            if (watch != null) FeedService.watchers.remove(watch);
            ((MainActivity) a).redraw();
            if (FeedService.me != null) FeedService.me.settle();
        });
    }

    void close() { if (dlg != null) dlg.dismiss(); }

    // ---- ayar

    void settings() {
        open("Ayarlar");
        lab("Matriks kullanıcı kodun (4 harfli, Matriks’e girerken yazdığın)");
        EditText id = edit("ör. ABCD", App.id(), InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD);
        add(id, 6);
        lab("API anahtarın (sk_live_ ile başlar)");
        EditText key = edit(App.hasKey() ? "kayıtlı anahtar kullanılıyor" : "anahtarı yapıştır", "", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        key.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        add(key, 6);
        TextView msg = txt("mcp.matriks.ai > API Keys > + Yeni API Key. Anahtar bu telefonda şifreli saklanır.", 12, t.muted, reg);
        TextView save = btn("Kaydet ve bağlan", true, () -> { });
        save.setOnClickListener(v -> connect(id.getText().toString(), key.getText().toString(), msg, save));
        add(row(btn("Siteyi aç", false, () -> a.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://mcp.matriks.ai")))), save), 12);
        add(msg, 8);

        lab("Tema");
        TextView[] b = new TextView[Painter.THEMES.length];
        for (int i = 0; i < b.length; i++) {
            int k = i;
            b[i] = btn(Painter.THEMES[i].name, App.sp.getInt("tema", 0) == i, () -> {
                App.sp.edit().putInt("tema", k).apply();
                dlg.dismiss();
                new Panels(a).settings();
            });
        }
        add(row(b), 6);

        lab("Ana ekran");
        add(btn("Kolonları seç: fiyat, faiz, puan…", false, () -> { dlg.dismiss(); new Panels(a).columns(); }), 6);

        lab("Uygulamadan çıkınca");
        add(toggle("Küçük pencere açılsın", "kapaninca", true, null), 6);
        add(toggle("Küçük pencerede bütün vadeler", "kucukHepsi", true, null), 6);
        boolean over = Settings.canDrawOverlays(a);
        if (!over) add(btn("“Diğer uygulamaların üstünde göster” iznini ver", true, () -> overlay(a)), 6);
        boolean free = a.getSystemService(PowerManager.class).isIgnoringBatteryOptimizations(a.getPackageName());
        if (!free) {
            add(btn("Pil kısıtlamasını kaldır (alarm için önerilir)", false, () -> {
                try { a.startActivity(new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:" + a.getPackageName()))); } catch (RuntimeException ignored) { }
                dlg.dismiss();
            }), 6);
        }
        add(toggle("Uygulama açıkken ekran kapanmasın", "ekran", false, () -> ((MainActivity) a).keepOn()), 6);
        add(txt("FX Yield Mobil " + BuildConfig.VERSION_NAME, 11.5f, t.muted, reg), 14);
        dlg.show();
    }

    /** Listede hangi kolonlar görünsün? */
    void columns() {
        if (dlg == null) open("Kolonlar");
        col.removeAllViews();
        boolean f = App.col("fiyat"), y = App.col("faiz");
        boolean more = false;
        for (int i = 2; i < App.COLS.length; i++) more |= App.col(App.COLS[i][0]);
        add(row(btn("Sadece faiz", y && !f && !more, () -> only(false, true)), btn("Sadece fiyat", f && !y && !more, () -> only(true, false)), btn("İkisi de", f && y && !more, () -> only(true, true))), 4);
        lab("Ya da tek tek seç");
        for (String[] c : App.COLS) {
            boolean on = App.col(c[0]);
            TextView v = btn((on ? "✓  " : "     ") + c[1], false, () -> {
                App.set("k_" + c[0], !on);
                columns();
            });
            v.setGravity(Gravity.CENTER_VERTICAL);
            v.setPadding(px(12), 0, px(8), 0);
            v.setTextColor(on ? t.accent : t.text2);
            add(v, 5);
        }
        add(txt("Fiyat ve faiz seçimi küçük pencerede de geçerli.", 12.5f, t.muted, reg), 10);
        ((MainActivity) a).redraw();
        dlg.show();
    }

    private void only(boolean f, boolean y) {
        for (String[] c : App.COLS) App.set("k_" + c[0], c[0].equals("fiyat") && f || c[0].equals("faiz") && y);
        columns();
    }

    static void overlay(Context c) {
        try {
            c.startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + c.getPackageName())));
        } catch (RuntimeException e) {
            c.startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + c.getPackageName())));
        }
    }

    private View toggle(String s, String k, boolean def, Runnable after) {
        TextView[] v = new TextView[1];
        Runnable paint = () -> {
            boolean on = App.on(k, def);
            v[0].setText((on ? "✓  " : "     ") + s);
            v[0].setTextColor(on ? t.accent : t.text2);
        };
        v[0] = btn(s, false, () -> {
            App.set(k, !App.on(k, def));
            paint.run();
            if (after != null) after.run();
        });
        v[0].setGravity(Gravity.CENTER_VERTICAL);
        v[0].setPadding(px(12), 0, px(8), 0);
        paint.run();
        return v[0];
    }

    /** Kaydetmeden önce gerçekten bağlanmayı dener. */
    private void connect(String i, String k, TextView msg, TextView save) {
        String[] c = Core.cleanKeys(i, k);
        String id = c[0], key = c[1].isEmpty() && App.hasKey() ? App.key() : c[1];
        msg.setTextColor(t.warn);
        if (id.isEmpty() || key.isEmpty()) { msg.setText("İki kutuyu da doldur."); return; }
        msg.setText("Matriks’e bağlanılıyor…");
        save.setEnabled(false);
        new Thread(() -> {
            String err = "";
            try {
                new Mcp(BuildConfig.MCP_URL, id, key, () -> { }).call("marketSnapshot", Market.args("action", "price", "symbols", new JSONArray().put(Core.SPOT)));
            } catch (Mcp.Auth e) {
                err = id.length() > 12 ? "Kabul edilmedi. Üst kutuya uzun kodu değil, 4 harfli kullanıcı kodunu yaz." : "Kabul edilmedi. Kod doğruysa sitede yeni API anahtarı oluşturup yapıştır.";
            } catch (Mcp.Limit ignored) { // sınır dolu olması anahtarın geçerli olduğunu gösterir
            } catch (Mcp.Err e) {
                err = e.getMessage();
            }
            String m = err;
            a.runOnUiThread(() -> {
                save.setEnabled(true);
                if (!m.isEmpty()) { msg.setText(m); return; }
                if (!App.saveKey(id, key)) { msg.setText("Anahtar kaydedilemedi."); return; }
                FeedService.rekey();
                if (dlg.isShowing()) dlg.dismiss();
                ((MainActivity) a).connected();
            });
        }).start();
    }

    // ---- alarm

    private final Core.Alarm nw = new Core.Alarm();
    private String typed;

    void alarms() {
        if (nw.sym == null) {
            nw.sym = Core.contracts(Core.now().toLocalDate()).get(1).sym;
            nw.up = true;
        }
        if (dlg == null) {
            open("Alarm kur");
            watch = this::cur;
            FeedService.watchers.add(watch);
        }
        fill();
        dlg.show();
    }

    private TextView curV;

    private double value() {
        if (nw.flow()) synchronized (Market.class) { double v = Market.q(nw.sym).last; return v > 0 ? v : Double.NaN; }
        return Market.value(nw.sym, nw.kind, App.vkg(nw.sym));
    }

    private void cur() {
        double v = value();
        if (curV != null) curV.setText(Double.isNaN(v) ? (nw.flow() ? "Fiyat" : "şu an fiyat yok") : nw.flow() ? "Fiyat (son işlem " + Core.num(v, 3) + ")" : (nw.kind < 2 ? "Fiyat" : "Faiz %") + "   (şu an " + Core.num(v, nw.dec()) + ")");
    }

    private static final String[][] TYPES = {{"Fiyat bir seviyeye gelince", "alış ya da satış"}, {"Faiz bir seviyeye gelince", "alış ya da satış"}, {"Bu fiyattan işlem geçince", "alım satım olunca"}, {"Bu fiyattan satış / alış sürerse", "her şu kadar lotta"}, {"Iceberg çıkınca", "robot bulunca"}};
    private boolean iceSel;
    private String typedLot = "";

    private void step(String n, String s) {
        LinearLayout h = new LinearLayout(a);
        h.setGravity(Gravity.CENTER_VERTICAL);
        TextView k = txt(n, 13, t.onAccent, bold);
        k.setGravity(Gravity.CENTER);
        k.setBackground(bg(t.accent, 11));
        h.addView(k, new LinearLayout.LayoutParams(px(22), px(22)));
        TextView q = txt(s, 15, t.text, bold);
        q.setPadding(px(9), 0, 0, 0);
        h.addView(q);
        add(h, 13);
    }

    private View type(int i) {
        boolean on = (iceSel ? 4 : nw.kind < 4 ? nw.kind / 2 : nw.kind - 2) == i, off = i > 1 && i < 4 && !Core.board(nw.sym);
        LinearLayout l = new LinearLayout(a);
        l.setGravity(Gravity.CENTER_VERTICAL);
        l.setPadding(px(12), 0, px(10), 0);
        l.setBackground(bg(on ? t.bid : t.hover, 7));
        l.addView(txt(TYPES[i][0], 14, on ? 0xFFFFFFFF : t.text, med), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        l.addView(txt(off ? "yalnız en yakın vade" : TYPES[i][1], 12, on ? 0xFFFFFFFF : t.text2, reg));
        l.setMinimumHeight(px(34));
        l.setAlpha(off ? 0.45f : 1);
        if (!off) l.setOnClickListener(v -> {
            iceSel = i == 4;
            if (i < 4) nw.kind = i < 2 ? i * 2 : i + 2;
            typed = null;
            typedLot = i == 3 ? "1000" : "";
            fill();
        });
        return l;
    }

    /** Kutulardaki değerlerle alarm; eksikse null. */
    private Core.Alarm read(EditText e, EditText lot) {
        double x = Core.parse(e.getText().toString());
        if (Double.isNaN(x) || x <= 0) return null;
        Core.Alarm n = new Core.Alarm();
        n.sym = nw.sym; n.kind = nw.kind; n.up = nw.up; n.v = n.flow() ? Math.round(x * 1000) / 1000.0 : x; n.rep = nw.rep && nw.kind == Core.PRINT; n.buy = nw.buy && nw.kind == Core.KEEP;
        if (n.flow()) {
            String s = lot.getText().toString().replaceAll("[^0-9]", "");
            n.lot = s.isEmpty() ? 0 : Double.parseDouble(s);
            if (n.kind == Core.KEEP && n.lot < 1) return null;
        }
        return n;
    }

    private static final class Watch implements android.text.TextWatcher {
        final Runnable r;
        Watch(Runnable r) { this.r = r; }
        @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
        @Override public void onTextChanged(CharSequence s, int a, int b, int c) { }
        @Override public void afterTextChanged(android.text.Editable s) { r.run(); }
    }

    private LinearLayout pair(View x, View y) {
        LinearLayout r = new LinearLayout(a);
        r.setBaselineAligned(false);
        r.addView(x, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        p.leftMargin = px(8);
        r.addView(y, p);
        return r;
    }

    private void fill() {
        col.removeAllViews();
        List<Core.Contract> cs = Core.contracts(Core.now().toLocalDate());
        if (!nw.sym.equals(Core.SPOT) && App.vkg(nw.sym) == 0 && cs.stream().noneMatch(k -> k.sym.equals(nw.sym))) nw.sym = cs.get(0).sym;
        step("1", "Hangisi için?");
        List<View> sy = new java.util.ArrayList<>();
        sy.add(sym(Core.SPOT, "USDTRY"));
        for (Core.Contract k : cs) sy.add(sym(k.sym, k.month));
        add(row(sy.subList(0, 3).toArray(new View[0])), 6);
        add(row(sy.subList(3, sy.size()).toArray(new View[0])), 5);
        step("2", "Ne olunca çalsın?");
        for (int i = 0; i < 5; i++) add(type(i), i == 0 ? 6 : 4);
        step("3", iceSel ? "Değer yazmana gerek yok" : "Değerleri yaz");
        TextView say = txt("", 13.5f, t.warn, med), info = txt("", 12.5f, t.text2, reg);
        curV = null;
        Runnable go;
        if (iceSel) {
            List<Core.Contract> bs = Core.boards(Core.now().toLocalDate());
            say.setText(bs.get(0).month + (bs.size() > 1 ? " ya da " + bs.get(1).month : "") + " kontratında yeni bir iceberg görülünce çalacak, ekran kapalıyken de.");
            go = () -> {
                App.set("iceArka", true);
                iceSel = false;
                fill();
                FeedService.start(a, "");
            };
        } else {
            boolean fl = nw.flow();
            if (nw.kind < 4) {
                TextView[] b = {btn("Alış", nw.kind % 2 == 0, () -> { nw.kind = nw.kind / 2 * 2; typed = null; fill(); }), btn("Satış", nw.kind % 2 == 1, () -> { nw.kind = nw.kind / 2 * 2 + 1; typed = null; fill(); }),
                        btn("Çıkınca", nw.up, () -> { nw.up = true; fill(); }), btn("İnince", !nw.up, () -> { nw.up = false; fill(); })};
                add(row(b), 6);
            } else if (nw.kind == Core.PRINT) add(row(btn("Bir kez çalsın", !nw.rep, () -> { nw.rep = false; fill(); }), btn("Her seferinde çalsın", nw.rep, () -> { nw.rep = true; fill(); })), 6);
            else add(row(btn("Satış sürerse", !nw.buy, () -> { nw.buy = false; fill(); }), btn("Alış sürerse", nw.buy, () -> { nw.buy = true; fill(); })), 6);
            double v = value();
            if (nw.kind == Core.KEEP && typed == null && typedLot.isEmpty()) typedLot = "1000";
            EditText e = edit(fl ? "fiyat" : "değer", typed != null ? typed : Double.isNaN(v) || v <= 0 ? "" : String.format(java.util.Locale.US, "%." + nw.dec() + "f", v), InputType.TYPE_CLASS_PHONE);
            e.setSelectAllOnFocus(true);
            EditText lot = edit(nw.kind == Core.KEEP ? "1000" : "hepsi", typedLot, InputType.TYPE_CLASS_NUMBER);
            lot.setSelectAllOnFocus(true);
            curV = txt("", 12.5f, t.muted, reg);
            if (fl) {
                add(pair(curV, txt(nw.kind == Core.KEEP ? "Kaç lotta bir haber versin" : "En az lot (boşsa hepsi)", 12.5f, t.muted, reg)), 9);
                add(pair(e, lot), 4);
            } else {
                add(curV, 9);
                add(e, 4);
            }
            cur();
            Runnable tell = () -> {
                typed = e.getText().toString();
                typedLot = lot.getText().toString();
                Core.Alarm n = read(e, lot);
                info.setText("");
                if (n == null) { say.setText(fl ? "Fiyatı ve lotu rakamla yaz." : "Değeri rakamla yaz, örneğin " + (nw.kind < 2 ? "52.950" : "29.50")); return; }
                say.setText(n + (n.rep || n.kind == Core.KEEP ? " çalacak." : " bir kez çalacak."));
                if (fl) synchronized (Market.class) { info.setText("Bugün bu fiyattan " + Flow.text(Flow.of(n.sym).at(n.v))); }
            };
            e.addTextChangedListener(new Watch(tell));
            lot.addTextChangedListener(new Watch(tell));
            tell.run();
            go = () -> {
                Core.Alarm n = read(e, lot);
                if (n == null) { tell.run(); return; }
                if (n.fires(n.flow() ? Double.NaN : value())) { say.setText("Değer zaten orada; alarm hemen çalardı."); return; }
                synchronized (Market.class) {
                    if (App.alarms.size() >= 10) App.alarms.removeIf(q -> !q.active());
                    if (App.alarms.size() >= 10) { say.setText("En çok 10 alarm kurulabilir; birini sil."); return; }
                    if (n.flow()) n.start(Core.now(), Flow.of(n.sym));
                    App.alarms.add(n);
                }
                App.saveAlarms();
                typed = null;
                fill();
                FeedService.start(a, "");
            };
            Runnable g = go;
            for (EditText q : new EditText[]{e, lot}) q.setOnEditorActionListener((x, w, z) -> { g.run(); return true; });
        }
        add(say, 9);
        if (!iceSel && nw.flow()) add(info, 4);
        Runnable g = go;
        add(btn("Alarmı kur", true, g), 9);
        List<Core.Alarm> ls;
        synchronized (Market.class) { ls = new java.util.ArrayList<>(App.alarms); }
        boolean ic = App.on("iceArka", false);
        add(txt("Kurulu alarmlar", 13, t.text, bold), 13);
        if (ls.isEmpty() && !ic) add(txt("Yok. Alarmlar uygulama kapalıyken de çalışır.", 12.5f, t.muted, reg), 6);
        if (ic) item("Iceberg çıkınca", "", true, () -> App.set("iceArka", false));
        for (Core.Alarm x : ls) item(x.toString(), x.hit, x.active(), () -> {
            synchronized (Market.class) { App.alarms.remove(x); }
            App.saveAlarms();
        });
    }

    private void item(String s, String hit, boolean on, Runnable del) {
        LinearLayout l = new LinearLayout(a);
        l.setGravity(Gravity.CENTER_VERTICAL);
        l.setBackground(bg(t.bg, 7));
        l.setPadding(px(12), 0, px(4), 0);
        LinearLayout tx = new LinearLayout(a);
        tx.setOrientation(LinearLayout.VERTICAL);
        tx.addView(txt(s, 13.5f, on ? t.text : t.muted, med));
        if (!hit.isEmpty()) tx.addView(txt("çaldı " + hit, 11.5f, t.warn, reg));
        l.addView(tx, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        l.addView(btn("Sil", false, () -> { del.run(); fill(); }), new LinearLayout.LayoutParams(px(54), px(34)));
        l.setMinimumHeight(px(42));
        add(l, 5);
    }

    private TextView sym(String s, String n) {
        return btn(n, nw.sym.equals(s), () -> {
            nw.sym = s;
            if (nw.flow() && !Core.board(s)) nw.kind = 0;
            typed = null;
            fill();
        });
    }

    // ---- iceberg sayfasındaki fiyat kutusu

    void price() {
        open("Hangi fiyat?");
        EditText e = edit("ör. 52.950", Double.isNaN(Painter.iceP) ? "" : String.format(java.util.Locale.US, "%.3f", Painter.iceP), InputType.TYPE_CLASS_PHONE);
        e.setSelectAllOnFocus(true);
        TextView msg = txt("Bu fiyattan bugün kaç lot satış, kaç lot alış geçtiğini gösterir.", 12.5f, t.muted, reg);
        Runnable go = () -> {
            double x = Core.parse(e.getText().toString());
            if (Double.isNaN(x) || x <= 0) { msg.setText("Fiyatı rakamla yaz, örneğin 52.950"); msg.setTextColor(t.warn); return; }
            Painter.iceP = Math.round(x * 1000) / 1000.0;
            dlg.dismiss();
        };
        e.setOnEditorActionListener((q, w, z) -> { go.run(); return true; });
        LinearLayout r = new LinearLayout(a);
        r.setBaselineAligned(false);
        r.addView(e, new LinearLayout.LayoutParams(0, px(46), 1.3f));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, px(46), 1);
        p.leftMargin = px(8);
        r.addView(btn("Göster", true, go), p);
        add(r, 8);
        add(msg, 8);
        dlg.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE | WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);
        dlg.show();
        e.requestFocus();
    }

    // ---- VKG

    private static final DateTimeFormatter DF = DateTimeFormatter.ofPattern("dd.MM.yyyy");

    void vkg() {
        open("VKG ve faiz hesabı");
        watch = this::calc;
        FeedService.watchers.add(watch);
        calc();
        dlg.show();
    }

    private void calc() {
        col.removeAllViews();
        add(new MathView(a, 19 * dp, t.text, t.text).set("Faiz", "", "Baz", "Spot", "1/VKG", ""), 2);
        synchronized (Market.class) {
            Market.Quote s = Market.q(Core.SPOT);
            for (Core.Contract c : Core.contracts(Core.now().toLocalDate())) {
                Market.Quote q = Market.q(c.sym);
                int n = App.vkg(c);
                LinearLayout h = new LinearLayout(a);
                h.setGravity(Gravity.CENTER_VERTICAL);
                h.addView(txt(c.month + " " + c.code, 16, t.accent, bold), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
                h.addView(txt("VKG = " + n, 16, App.manual(c) ? t.warn : t.text, bold));
                add(h, 14);
                TextView auto = btn("Otomatik", false, () -> {
                    App.sp.edit().remove("t0" + c.sym).remove("t1" + c.sym).apply();
                    calc();
                });
                add(row(btn("T0  " + App.t0(c).format(DF), false, () -> pick("t0" + c.sym, () -> App.t0(c))), btn("T1  " + App.t1(c).format(DF), false, () -> pick("t1" + c.sym, () -> App.t1(c))), auto), 6);
                for (int i = 0; i < 2; i++) {
                    double f = i == 0 ? q.bid : q.ask, sp = i == 0 ? s.bid : s.ask, y = Core.yield(f, sp, n);
                    if (Double.isNaN(y)) continue;
                    add(new MathView(a, 16 * dp, t.text2, i == 0 ? t.bidT : t.askT).set("Faiz", i == 0 ? "alış" : "satış", Core.num(f - sp, 4), Core.num(sp, 4), "1/" + n, Core.num(y * 100, 2) + "%"), 0);
                }
            }
        }
    }

    private void pick(String key, Supplier<LocalDate> cur) {
        LocalDate d = cur.get();
        DatePickerDialog p = new DatePickerDialog(a, (v, y, m, g) -> {
            App.sp.edit().putString(key, LocalDate.of(y, m + 1, g).toString()).apply();
            calc();
        }, d.getYear(), d.getMonthValue() - 1, d.getDayOfMonth());
        p.show();
    }
}
