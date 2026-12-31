package com.eray.fxyield;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;

import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Ekranın tamamını çizer. Her boyu eldeki yere göre hesaplar: yazı ve satır sayısı ekrana uyar,
 * hiçbir şey taşmaz ve kaydırma gerekmez.
 */
final class Painter {
    static final int L = 0, C = 1, R = 2;

    static final class Theme {
        final String name;
        final int bg, panel, line, text, text2, muted, accent, onAccent, bid, bidE, bidT, ask, askE, askT, up, down, warn, warnBg, hover;

        Theme(String n, int... c) {
            name = n;
            for (int i = 0; i < c.length; i++) c[i] |= 0xFF000000;
            bg = c[0]; panel = c[1]; line = c[2]; text = c[3]; text2 = c[4]; muted = c[5]; accent = c[6]; onAccent = c[7];
            bid = c[8]; bidE = c[9]; bidT = c[10]; ask = c[11]; askE = c[12]; askT = c[13]; up = c[14]; down = c[15]; warn = c[16]; warnBg = c[17]; hover = c[18];
        }
    }

    static final Theme[] THEMES = {
            new Theme("TT Dark", 0x17181A, 0x232527, 0x34383B, 0xF2F3F4, 0xCDD1D4, 0xA0A5AA, 0x2FAFEC, 0xFFFFFF, 0x2A73B5, 0x1C3850, 0x8CC6F5, 0xBC3336, 0x4A2123, 0xFF9C98, 0x6FE39A, 0xFF8E8A, 0xEDF05F, 0x3D3B1D, 0x3A3E42),
            new Theme("FYX Noir", 0x080707, 0x151212, 0x2B2523, 0xFFF3DC, 0xDDD0BB, 0xB0A492, 0xFF3B1F, 0xFFFFFF, 0x2A6CAB, 0x11263A, 0x86C1F2, 0xC4261A, 0x3F1410, 0xFF8D7C, 0x76E09A, 0xFF7A68, 0xFFD34D, 0x33270F, 0x2C2523),
            new Theme("Siyah", 0x000000, 0x0B0B0B, 0x242424, 0xF5F5F5, 0xD2D2D2, 0x9E9E9E, 0xFFA028, 0x111111, 0x1F66A8, 0x0A2135, 0x6DB8F5, 0xB32226, 0x350E10, 0xFF8480, 0x4FE07F, 0xFF6F6B, 0xFFD34D, 0x33290A, 0x262626),
            new Theme("Beyaz", 0xE4E8ED, 0xFFFFFF, 0xDDE3E9, 0x14191F, 0x2B343E, 0x5B6875, 0x0A74B8, 0xFFFFFF, 0x2A75B3, 0xDCEBF7, 0x1B5C91, 0xC12E2F, 0xFBE1E0, 0xA9201F, 0x127A3A, 0xB9201F, 0x6A4B00, 0xFFEFC2, 0xDDE4EB),
    };

    static Theme theme() { return THEMES[Math.max(0, Math.min(THEMES.length - 1, App.sp.getInt("tema", 0)))]; }

    static final class Hit {
        final RectF r;
        final String act;
        Hit(RectF r, String a) { this.r = r; act = a; }
    }

    final List<Hit> hits = new ArrayList<>();
    boolean busy; // yanıp sönme sürüyor, bir kare daha gerek
    String down = "";
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint tp = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
    private final Path path = new Path();
    final Typeface reg, med, bold;
    final float dp;
    private Canvas c;
    private Theme t;
    private long now;

    Painter(Context x, float density) {
        dp = density;
        reg = Typeface.createFromAsset(x.getAssets(), "Roboto-Regular.ttf");
        med = Typeface.createFromAsset(x.getAssets(), "Roboto-Medium.ttf");
        bold = Typeface.createFromAsset(x.getAssets(), "Roboto-Bold.ttf");
        tp.setFontFeatureSettings("tnum");
    }

    // ---- temel çizim

    private void box(float l, float tt, float r, float b, float rad, int col) {
        p.setStyle(Paint.Style.FILL);
        p.setColor(col);
        if (rad > 0) c.drawRoundRect(l, tt, r, b, rad, rad, p);
        else c.drawRect(l, tt, r, b, p);
    }

    private float width(String s, Typeface f, float px) {
        tp.setTypeface(f);
        tp.setTextSize(px);
        return tp.measureText(s);
    }

    /** Yazıyı kutuya sığdırır; sığmıyorsa küçültür, asla kesmez. */
    private void text(String s, float l, float top, float r, float b, float px, Typeface f, int col, int al) {
        if (s.isEmpty() || r <= l) return;
        float w = width(s, f, px);
        if (w > r - l) {
            px *= (r - l) / w * 0.99f;
            w = width(s, f, px);
        }
        tp.setColor(col);
        float x = al == L ? l : al == R ? r - w : (l + r - w) / 2;
        c.drawText(s, x, (top + b) / 2 + px * 0.355f, tp);
    }

    private static int mix(int a, int b, float k) {
        int o = 0xFF;
        for (int s = 16; s >= 0; s -= 8) o = o << 8 | Math.round(((a >> s) & 255) * (1 - k) + ((b >> s) & 255) * k);
        return o;
    }

    private int flash(int bg, long chg) {
        long d = now - chg;
        if (chg == 0 || d < 0 || d > 650) return bg;
        busy = true;
        float k = 1 - d / 650f;
        return mix(bg, 0xFFFFFFFF, 0.28f * k * k);
    }

    private void hit(float l, float tt, float r, float b, String act) { hits.add(new Hit(new RectF(l, tt, r, b), act)); }

    String at(float x, float y) {
        for (int i = hits.size() - 1; i >= 0; i--) if (hits.get(i).r.contains(x, y)) return hits.get(i).act;
        return "";
    }

    /** Dolu alış/satış etiketi; veri taze değilse soluk. */
    private void pill(String s, float l, float tt, float r, float b, float px, boolean ask, boolean live, long chg) {
        box(l, tt, r, b, Math.min((b - tt) * 0.2f, 6 * dp), flash(live ? ask ? t.ask : t.bid : ask ? t.askE : t.bidE, chg));
        float m = (r - l) * 0.05f;
        text(s, l + m, tt, r - m, b, px, med, live ? 0xFFFFFFFF : ask ? t.askT : t.bidT, C);
    }

    private void spark(float l, float tt, float r, float b, List<Double> v, int col) {
        if (v.size() < 8 || r - l < 24 * dp) return;
        double lo = Double.MAX_VALUE, hi = -lo;
        for (double x : v) { lo = Math.min(lo, x); hi = Math.max(hi, x); }
        if (hi == lo) { lo -= 1; hi += 1; }
        path.rewind();
        float x = l, y = b;
        for (int i = 0; i < v.size(); i++) {
            x = l + (r - l) * i / (v.size() - 1);
            y = (float) (b - (b - tt) * (v.get(i) - lo) / (hi - lo));
            if (i == 0) path.moveTo(x, y); else path.lineTo(x, y);
        }
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(1.5f * dp);
        p.setStrokeJoin(Paint.Join.ROUND);
        p.setColor(col);
        c.drawPath(path, p);
        path.lineTo(r, b + 2 * dp);
        path.lineTo(l, b + 2 * dp);
        path.close();
        p.setStyle(Paint.Style.FILL);
        p.setColor(col & 0x00FFFFFF | 0x28000000);
        c.drawPath(path, p);
        p.setColor(col);
        c.drawCircle(x, y, 2.4f * dp, p);
    }

    private void line(float y, float l, float r) { box(l, y, r, y + Math.max(1, dp * 0.7f), 0, t.line); }

    private int dot() { return !Market.live(now) ? t.down : Core.open(Core.now()) ? 0xFF54D98C : 0xFFF1C56A; }

    private static String price(double v, int d) { return v > 0 ? Core.num(v, d) : "—"; }

    private static String rate(double v) { return Double.isNaN(v) ? "—" : Core.num(v, 2) + "%"; }

    // ---- ana ekran

    void main(Canvas cv, float W, float H, float il, float it, float ir, float ib) {
        begin(cv);
        box(0, 0, W, H, 0, t.bg);
        float l = il, r = W - ir, top = it, bot = H - ib, w = r - l;
        boolean wide = w >= 560 * dp || w > (bot - top) * 1.15f;
        float g = Math.min(8 * dp, w * 0.02f), k = Math.max(0.62f, Math.min(1.12f, (bot - top) / (760 * dp)));
        if (wide) k = Math.max(0.62f, Math.min(1.15f, (bot - top) / (640 * dp)));

        // başlık
        float hh = 40 * dp * k, f = hh * 0.42f;
        box(0, 0, W, top + hh, 0, t.panel);
        p.setColor(dot());
        c.drawCircle(l + g + f * 0.3f, top + hh / 2, f * 0.3f, p);
        float x = l + g + f;
        text("FX Yield", x, top, r, top + hh, f * 1.1f, bold, t.text, L);
        x += width("FX Yield", bold, f * 1.1f) + f;
        ZonedDateTime z = Core.now();
        String clk = String.format("%02d:%02d:%02d", z.getHour(), z.getMinute(), z.getSecond());
        float cw = width("00:00:00", med, f * 1.1f);
        text(clk, r - g - cw, top, r - g, top + hh, f * 1.1f, med, t.text, R);
        String d = String.format("%02d.%02d %s", z.getDayOfMonth(), z.getMonthValue(), Core.GUN[z.getDayOfWeek().getValue() - 1]) + (Core.open(z) ? "" : " · VİOP kapalı");
        text(d, x, top, r - g - cw - f, top + hh, f * 0.92f, reg, t.muted, R);
        float y = top + hh;

        // alt düğmeler
        float bh = 50 * dp * k, by = bot - bh;
        box(0, by, W, H, 0, t.panel);
        int al = App.activeAlarms();
        String[][] b = {{"pencere", "Pencere"}, {"ice", "Iceberg"}, {"alarm", al > 0 ? "Alarm " + al : "Alarm"}, {"vkg", "VKG"}, {"bos", "Boş"}, {"ayar", "Ayar"}};
        float bw = Math.min(w / b.length, 150 * dp), bx = l + (w - bw * b.length) / 2;
        for (int i = 0; i < b.length; i++) {
            float x0 = bx + i * bw, m = 3 * dp;
            boolean on = b[i][0].equals("bos") && App.on("bos", false) || b[i][0].equals("alarm") && al > 0;
            if (b[i][0].equals(down)) box(x0 + m, by + m, x0 + bw - m, bot - m, 8 * dp, t.hover);
            icon(b[i][0], x0 + bw / 2, by + bh * 0.36f, bh * 0.15f, on ? t.accent : t.text2);
            text(b[i][1], x0 + m, by + bh * 0.6f, x0 + bw - m, by + bh * 0.94f, bh * 0.25f, med, on ? t.accent : t.text2, C);
            hit(x0, by, x0 + bw, bot, b[i][0]);
        }

        // durum satırı
        String st = FeedService.status();
        if (!st.isEmpty()) {
            float sh = 28 * dp * k;
            box(0, by - sh, W, by, 0, t.warnBg);
            text(st, l + g, by - sh, r - g, by, sh * 0.47f, med, t.warn, C);
            hit(0, by - sh, W, by, "ayar");
            by -= sh;
        }

        // USDTRY
        y += g;
        float sh = 46 * dp * k, sf = sh * 0.36f;
        Market.Quote s = Market.q(Core.SPOT);
        boolean live = Market.live(now);
        box(l + g, y, r - g, y + sh, 8 * dp, t.panel);
        float pw = Math.min(w * 0.255f, sf * 6.2f), pr = r - g - 4 * dp;
        pill(price(s.ask, 4), pr - pw, y + 4 * dp, pr, y + sh - 4 * dp, sf, true, live, s.askChg);
        pill(price(s.bid, 4), pr - 2 * pw - 4 * dp, y + 4 * dp, pr - pw - 4 * dp, y + sh - 4 * dp, sf, false, live, s.bidChg);
        float sx = l + g * 2, se = pr - 2 * pw - 12 * dp;
        text("USDTRY", sx, y, se, y + sh * (wide ? 1 : 0.6f), sf * 0.98f, bold, t.accent, L);
        float nx = sx + width("USDTRY", bold, sf * 0.98f) + sf * 0.7f;
        String pc = s.last > 0 ? Core.pct(s.pct) : "";
        int col = s.pct > 0 ? t.up : s.pct < 0 ? t.down : t.text2;
        if (wide) {
            text(pc, nx, y, se, y + sh, sf * 0.85f, med, col, L);
            nx += width(pc, med, sf * 0.85f) + sf;
            spark(nx, y + sh * 0.24f, se, y + sh * 0.76f, Market.SPOT_V, t.accent);
        } else {
            text(pc, sx, y + sh * 0.5f, se, y + sh * 0.96f, sf * 0.78f, med, col, L);
            spark(nx, y + sh * 0.24f, se, y + sh * 0.76f, Market.SPOT_V, t.accent);
        }
        y += sh + g;

        // görünüm seçimi ve kolonlar
        int view = App.view();
        float vh = 34 * dp * k, kw = Math.min((r - l) * 0.27f, 120 * dp), vf = vh * 0.4f, e = 3 * dp;
        String[] vn = {"Liste", "Liste + tahta", "Tahta"};
        float vr = Math.min(r - g - (view < 2 ? kw + g : 0), l + g + 420 * dp), vw = (vr - l - g) / 3;
        box(l + g, y, vr, y + vh, 7 * dp, t.panel);
        for (int i = 0; i < 3; i++) {
            float x0 = l + g + i * vw;
            if (i == view) box(x0 + e, y + e, x0 + vw - e, y + vh - e, 5 * dp, t.bid);
            text(vn[i], x0 + 2 * e, y, x0 + vw - 2 * e, y + vh, vf, med, i == view ? 0xFFFFFFFF : t.text2, C);
            hit(x0, y - g / 2, x0 + vw, y + vh + g / 2, "gor:" + i);
        }
        if (view < 2) {
            box(r - g - kw, y, r - g, y + vh, 7 * dp, "kolon".equals(down) ? t.hover : t.panel);
            text("Kolonlar", r - g - kw + 2 * e, y, r - g - 2 * e, y + vh, vf, med, t.accent, C);
            hit(r - g - kw, y - g / 2, r - g, y + vh + g / 2, "kolon");
        }
        y += vh + g;

        List<Core.Contract> cs = Core.contracts(z.toLocalDate()), bs = Core.boards(z.toLocalDate());
        float bot2 = by - g, area = bot2 - y;
        Core.Contract one = bs.get(bs.size() - 1);
        for (Core.Contract q : bs) if (q.sym.equals(App.sp.getString("tahta", ""))) one = q;
        boolean two = bs.size() > 1;
        String sel = two && view == 1 ? one.sym : "";
        if (view == 0) {
            FeedService.books = "";
            list(cs, l + g, y, r - g, bot2, 58 * dp, "");
            return;
        }
        if (view == 1 && wide && area < 420 * dp) { // yatay telefonda liste solda, tahta sağda
            float m = l + (r - l) * 0.52f;
            list(cs, l + g, y, m - g / 2, bot2, 58 * dp, sel);
            board(one, m + g / 2, y, r - g, bot2);
            FeedService.books = one.sym;
            return;
        }
        if (view == 1) {
            boolean many = (columns() - 1) * 52 * dp > (r - l - 2 * g) * 0.8f;
            float lh = Math.min(area * (many ? 0.55f : 0.46f), (cs.size() * (many ? 50 : wide ? 36 : 32) + (many ? 40 : 22)) * dp * Math.max(0.8f, k));
            y = list(cs, l + g, y, r - g, y + lh, 58 * dp, wide ? "" : sel) + g;
        }
        if (!two || view == 1 && !wide) {
            board(one, l + g, y, r - g, bot2);
            FeedService.books = one.sym;
            return;
        }
        FeedService.books = bs.get(0).sym + bs.get(1).sym;
        if (wide) {
            float m = (l + r) / 2;
            board(bs.get(0), l + g, y, m - g / 2, bot2);
            board(bs.get(1), m + g / 2, y, r - g, bot2);
        } else {
            float m = (y + bot2) / 2;
            board(bs.get(0), l + g, y, r - g, m - g / 2);
            board(bs.get(1), l + g, m + g / 2, r - g, bot2);
        }
    }

    private static final String[][] HEAD = {{"fiyat", "Fiyat alış", "Fiyat satış"}, {"faiz", "Faiz alış", "Faiz satış"}, {"son", "Son"}, {"degisim", "Değişim"}, {"puan", "Puan alış", "Puan satış"}, {"vkg", "VKG"}, {"hacim", "Hacim"}, {"ap", "Açık poz."}};

    private static int columns() {
        int n = 0;
        for (String[] h : HEAD) if (App.col(h[0])) n += h.length - 1;
        return n;
    }

    private String cell(String key, int side, Core.Contract k, Market.Quote q, Market.Quote s) {
        double f = side == 0 ? q.bid : q.ask, sp = side == 0 ? s.bid : s.ask;
        switch (key) {
            case "fiyat": return price(f, 3);
            case "faiz": return rate(Market.value(k.sym, 2 + side, App.vkg(k)));
            case "son": return price(q.last, 3);
            case "degisim": return q.last > 0 ? Core.pct(q.pct) : "—";
            case "puan": return f > 0 && sp > 0 ? Core.points(f - sp) : "—";
            case "vkg": return String.valueOf(App.vkg(k));
            case "hacim": return q.qty >= 0 ? Core.num(q.qty, 0) : "—";
            default: return q.oi > 0 ? Core.num(q.oi, 0) : "—";
        }
    }

    /** Vadelerin listesi; kolonları kullanıcı seçer. Bittiği yeri döndürür. */
    private float list(List<Core.Contract> cs, float l, float y, float r, float bot, float most, String sel) {
        boolean live = Market.live(now);
        Market.Quote s = Market.q(Core.SPOT);
        // çok kolon seçilince yazı küçülmesin diye her vade iki satıra bölünür: üstte fiyat ve faiz, altta kalanlar
        boolean split = (columns() - 1) * 52 * dp > (r - l) * 0.8f;
        List<List<String[]>> tiers = new ArrayList<>();
        tiers.add(new ArrayList<>());
        for (int i = 0; i < HEAD.length; i++) {
            if (split && i == 2 && !tiers.get(0).isEmpty()) tiers.add(new ArrayList<>());
            if (App.col(HEAD[i][0])) tiers.get(tiers.size() - 1).add(HEAD[i]);
        }
        int nt = tiers.size();
        float h1 = Math.min(20 * dp, (bot - y) * 0.13f / nt), hh = h1 * nt, rh = Math.min(most * (nt > 1 ? 1.5f : 1), (bot - y - hh) / cs.size());
        bot = y + hh + rh * cs.size();
        box(l, y, r, bot, 8 * dp, t.panel);
        float in = 2.5f * dp, nw = Math.min((r - l) * 0.2f, 120 * dp), sub = rh / nt, mn = 0, fn = Math.min(sub * 0.48f, 21 * dp);
        for (Core.Contract k : cs) mn = Math.max(mn, width(k.month, bold, fn));
        fn *= Math.min(1, (nw - 12 * dp) / mn);
        float y0 = y;
        y += hh;
        for (Core.Contract k : cs) {
            boolean bd = Core.board(k.sym);
            String act = bd ? "tahta:" + k.sym : "vkg";
            if (act.equals(down) && bd) box(l, y, r, y + rh, 0, t.hover);
            line(y, l, r);
            if (k.sym.equals(sel)) box(l, y + rh * 0.18f, l + 3 * dp, y + rh * 0.82f, 0, t.accent);
            text(k.month, l + 9 * dp, y, l + nw - 2 * dp, y + rh, fn, bold, k.sym.equals(sel) ? t.accent : t.text, L);
            hit(l, y, r, y + rh, act);
            y += rh;
        }
        for (int j = 0; j < nt; j++) {
            List<String[]> hs = tiers.get(j);
            int all = 0;
            for (String[] h : hs) all += h.length - 1;
            // aynı satırdaki bütün hücreler aynı boyda: en geniş yazı kolona sığana kadar küçült
            float cw = (r - l - nw - in) / all, f = Math.min(sub * 0.46f, 21 * dp), mx = 1, mh = 1, hf = h1 * 0.62f;
            for (String[] h : hs) for (int i = 1; i < h.length; i++) {
                mh = Math.max(mh, width(h[i], reg, hf));
                for (Core.Contract k : cs) mx = Math.max(mx, width(cell(h[0], i - 1, k, Market.q(k.sym), s), med, f));
            }
            f *= Math.min(1, (cw - (j == 0 ? 8 : 5) * dp) / mx);
            hf *= Math.min(1, (cw - 2 * dp) / mh);
            float x = l + nw, hy = y0 + j * h1;
            if (j == 0) text("Vade", l + 9 * dp, hy, x, hy + hh, hf, reg, t.muted, L);
            for (String[] h : hs) for (int i = 1; i < h.length; i++, x += cw) text(h[i], x, hy, x + cw, hy + h1, hf, reg, t.muted, C);
            y = y0 + hh + j * sub;
            for (Core.Contract k : cs) {
                Market.Quote q = Market.q(k.sym);
                x = l + nw;
                for (String[] h : hs) for (int i = 1; i < h.length; i++, x += cw) {
                    String v = cell(h[0], i - 1, k, q, s);
                    boolean yl = h[0].equals("faiz");
                    if (yl || h[0].equals("fiyat")) pill(v, x + in / 2, y + in, x + cw - in / 2, y + sub - in, f, i == 2, live && !v.equals("—"), yl ? 0 : i == 1 ? q.bidChg : q.askChg);
                    else text(v, x + 2 * dp, y, x + cw - 2 * dp, y + sub, f, med, h[0].equals("degisim") ? q.pct > 0 ? t.up : q.pct < 0 ? t.down : t.text2 : h[0].equals("puan") ? i == 1 ? t.bidT : t.askT : h[0].equals("vkg") && App.manual(k) ? t.warn : t.text, C);
                }
                y += rh;
            }
        }
        return bot;
    }

    private void begin(Canvas cv) {
        c = cv;
        t = theme();
        now = System.currentTimeMillis();
        hits.clear();
        busy = false;
    }

    private void board(Core.Contract k, float l, float top, float r, float b) {
        float W = r - l, H = b - top;
        Market.Quote q = Market.q(k.sym);
        int vkg = App.vkg(k);
        boolean live = Market.live(now);
        box(l, top, r, b, 8 * dp, t.panel);
        // satır payları: başlık, faiz, bilgi, kolon adları, toplam
        final float hd = 1.5f, rt = 1.45f, in = 0.95f, ch = 0.85f, tot = 0.95f;
        float fixed = hd + rt + in + ch * 2 + tot + 0.25f;
        float f = Math.min(W / 21f, 17 * dp), rows = 0;
        for (; ; f *= 0.96f) {
            rows = H / (f * 1.52f) - fixed;
            if (rows >= 6 || f < 8.5f * dp) break;
        }
        int nT, nD;
        boolean trades = rows >= 5;
        if (!trades) { fixed -= ch; rows += ch; }
        int n = Math.max(1, (int) rows);
        nT = trades ? Math.max(2, Math.round(n * 0.4f)) : 0;
        nD = Math.max(1, n - nT);
        float u = H / (fixed + nD + nT), y = top, pad = f * 0.7f;
        f = Math.min(f, u / 1.35f);

        // başlık: vade, son fiyat, değişim
        String nm = k.month + " " + k.code;
        text(nm, l + pad, y, l + W * 0.45f, y + hd * u, f * 1.05f, bold, t.accent, L);
        int col = q.pct > 0 ? t.up : q.pct < 0 ? t.down : t.text;
        String pc = q.last > 0 ? Core.pct(q.pct) : "";
        float pw = width(pc, med, f * 0.95f);
        text(pc, r - pad - pw - 1, y, r - pad, y + hd * u, f * 0.95f, med, col, R);
        float px = r - pad - pw - f * 0.7f;
        String lp = price(q.last, 3);
        text(lp, l + W * 0.4f, y, px, y + hd * u, f * 1.45f, bold, col, R);
        float a0 = l + pad + width(nm, bold, f * 1.05f) + f, a1 = px - width(lp, bold, f * 1.45f) - f;
        if (a1 - a0 > f * 2.5f) {
            List<Double> v = new ArrayList<>();
            for (int i = Math.max(0, q.trades.size() - 60); i < q.trades.size(); i++) v.add(q.trades.get(i).price);
            spark(Math.max(a0, a1 - f * 10), y + hd * u * 0.3f, a1, y + hd * u * 0.72f, v, col);
        }
        y += hd * u;

        // faiz alış / satış
        float m = (l + r) / 2, e = 3 * dp;
        for (int i = 0; i < 2; i++) {
            float x0 = i == 0 ? l + e : m + e / 2, x1 = i == 0 ? m - e / 2 : r - e;
            double v = Market.value(k.sym, 2 + i, vkg);
            boolean on = live && !Double.isNaN(v);
            long chg = i == 0 ? q.bidChg : q.askChg;
            box(x0, y + 1, x1, y + rt * u - e, f * 0.35f, flash(on ? i == 0 ? t.bid : t.ask : i == 0 ? t.bidE : t.askE, chg));
            int fg = on ? 0xFFFFFFFF : i == 0 ? t.bidT : t.askT;
            String s = rate(v);
            float vw = width(s, bold, f * 1.15f);
            text(i == 0 ? "Faiz Alış" : "Faiz Satış", x0 + f * 0.5f, y, x1 - vw - f * 0.8f, y + rt * u - e, f * 0.95f, reg, fg, L);
            text(s, x0 + f * 0.4f, y, x1 - f * 0.5f, y + rt * u - e, f * 1.15f, bold, fg, R);
        }
        y += rt * u;

        // bilgi satırı
        Market.Quote sp = Market.q(Core.SPOT);
        String info = "VKG " + vkg + "   Puan " + (q.bid > 0 && sp.bid > 0 ? Core.points(q.bid - sp.bid) : "—") + " / " + (q.ask > 0 && sp.ask > 0 ? Core.points(q.ask - sp.ask) : "—");
        String vol = q.qty >= 0 ? "Hacim " + Core.num(q.qty, 0) : "";
        String oi = q.oi > 0 ? "AP " + Core.num(q.oi, 0) : "";
        float iw = width(info, reg, f * 0.86f), vw = width(vol, reg, f * 0.86f), ow = width(oi, reg, f * 0.86f);
        text(info, l + pad, y, r - pad, y + in * u, f * 0.86f, reg, App.manual(k) ? t.warn : t.text2, L);
        if (iw + vw + ow + pad * 4 < W) {
            text(oi, r - pad - ow - 1, y, r - pad, y + in * u, f * 0.86f, reg, t.muted, R);
            text(vol, l + pad + iw + f, y, r - pad - ow - f, y + in * u, f * 0.86f, reg, t.muted, R);
        } else if (iw + vw + pad * 3 < W) text(vol, l + pad + iw + f, y, r - pad, y + in * u, f * 0.86f, reg, t.muted, R);
        y += in * u;

        // derinlik
        boolean cnt = W > f * 27;
        float[] X = cnt ? new float[]{0, 0.13f, 0.30f, 0.5f, 0.70f, 0.87f, 1} : new float[]{0, 0.24f, 0.5f, 0.76f, 1};
        String[] hn = cnt ? new String[]{"Emir", "Miktar", "Alış", "Satış", "Miktar", "Emir"} : new String[]{"Miktar", "Alış", "Satış", "Miktar"};
        Flow.Ice ic = nD > 2 ? Flow.live(k.sym, now) : null;
        if (ic != null) nD--; // şerit bir kademenin yerine gelir
        int half = hn.length / 2;
        line(y, l, r);
        for (int i = 0; i < hn.length; i++) text(hn[i], l + X[i] * W + pad, y, l + X[i + 1] * W - pad, y + ch * u, f * 0.8f, reg, t.muted, i < half ? R : L);
        y += ch * u;
        float lv0 = y;
        List<Core.Level> bs = q.bids, as = q.asks;
        if (App.on("bos", false)) { bs = Core.withGaps(bs, -1, nD); as = Core.withGaps(as, 1, nD); }
        if (bs.isEmpty() && as.isEmpty())
            text(App.hasKey() ? "Kademeler geliyor…" : "Anahtar girilince kademeler gelir", l + pad, y, r - pad, y + nD * u, f, reg, t.muted, C);
        for (int i = 0; i < nD; i++, y += u) {
            if (i < bs.size() || i < as.size()) line(y + u - 1, l, r);
            for (int j = 0; j < 2; j++) {
                List<Core.Level> v = j == 0 ? bs : as;
                if (i >= v.size()) continue;
                Core.Level x = v.get(i);
                int cp = j == 0 ? half - 1 : half, cq = j == 0 ? cp - 1 : cp + 1, cn = j == 0 ? 0 : hn.length - 1;
                float p0 = l + X[cp] * W, p1 = l + X[cp + 1] * W;
                int fg = j == 0 ? t.bidT : t.askT;
                if (i == 0) {
                    box(p0 + 2 * dp, y + 1, p1 - 2 * dp, y + u - 2, f * 0.28f, live ? j == 0 ? t.bid : t.ask : j == 0 ? t.bidE : t.askE);
                    if (live) fg = 0xFFFFFFFF;
                } else if (x.qty == 0) fg = mix(t.panel, fg, 0.5f);
                text(Core.num(x.price, 3), p0 + pad, y, p1 - pad, y + u, f, med, fg, j == 0 ? R : L);
                if (x.qty == 0) continue;
                float q0 = l + X[cq] * W, q1 = l + X[cq + 1] * W;
                if (now - x.chg < 650 && x.chg > 0) box(q0 + 2 * dp, y + 1, q1 - 2 * dp, y + u - 2, f * 0.28f, flash(t.panel, x.chg));
                text(Core.num(x.qty, 0), q0 + pad, y, q1 - pad, y + u, f, med, t.text, j == 0 ? R : L);
                if (cnt) text(String.valueOf(x.n), l + X[cn] * W + pad, y, l + X[cn + 1] * W - pad, y + u, f * 0.9f, reg, t.muted, j == 0 ? R : L);
            }
        }
        if (ic != null) {
            y = Math.max(y, lv0 + nD * u);
            box(l, y, r, y + u - 1, 0, t.warnBg);
            float dq = f * 0.26f, dx = l + pad + dq;
            path.rewind();
            path.moveTo(dx, y + u / 2 - dq); path.lineTo(dx + dq, y + u / 2); path.lineTo(dx, y + u / 2 + dq); path.lineTo(dx - dq, y + u / 2);
            path.close();
            p.setColor(t.warn);
            c.drawPath(path, p);
            text(Core.num(ic.price, 3) + " olası iceberg: en az " + Core.num(ic.total, 0) + " lot", dx + f * 0.6f, y, r - pad, y + u, f * 0.95f, med, t.warn, L);
            hit(l, y, r, y + u, "ice:" + k.sym);
            y += u;
        }
        // toplam ve denge
        text(q.totBid > 0 ? Core.num(q.totBid, 0) : "", l + pad, y, m - W * 0.14f, y + tot * u - 3 * dp, f * 0.92f, med, t.bidT, C);
        text("Toplam", m - W * 0.13f, y, m + W * 0.13f, y + tot * u - 3 * dp, f * 0.8f, reg, t.muted, C);
        text(q.totAsk > 0 ? Core.num(q.totAsk, 0) : "", m + W * 0.14f, y, r - pad, y + tot * u - 3 * dp, f * 0.92f, med, t.askT, C);
        if (q.totBid + q.totAsk > 0) {
            float s = (float) (l + W * q.totBid / (q.totBid + q.totAsk));
            box(l, y + tot * u - 2.5f * dp, s, y + tot * u, 0, t.bid);
            box(s, y + tot * u - 2.5f * dp, r, y + tot * u, 0, t.ask);
        }
        y += tot * u;
        if (nT == 0) return;

        // geçen işlemler
        text("Saat", l + pad, y, l + W * 0.4f, y + ch * u, f * 0.8f, reg, t.muted, L);
        text("Fiyat", l + W * 0.3f, y, l + W * 0.66f, y + ch * u, f * 0.8f, reg, t.muted, R);
        text("Miktar", l + W * 0.7f, y, r - pad, y + ch * u, f * 0.8f, reg, t.muted, R);
        y += ch * u;
        int z = q.trades.size();
        if (z == 0) text("Yeni işlem bekleniyor…", l + pad, y, r - pad, y + nT * u, f, reg, t.muted, C);
        for (int i = 0; i < nT && i < z; i++, y += u) {
            Market.Trade x = q.trades.get(z - 1 - i);
            int dir = t.text;
            for (int j = z - 1 - i; j > 0; j--) {
                double df = q.trades.get(j).price - q.trades.get(j - 1).price;
                if (df != 0) { dir = df > 0 ? t.up : t.down; break; }
            }
            long age = now - x.at;
            if (i < 3 && !x.min && age < 1200) { busy = true; box(l, y, r, y + u - 1, 0, mix(t.panel, dir, 0.35f * (1 - age / 1200f))); }
            box(l, y + 1, l + 2.5f * dp, y + u - 1, 0, dir);
            ZonedDateTime d = Market.time(x.at);
            text(x.min ? String.format("%02d:%02d", d.getHour(), d.getMinute()) : String.format("%02d:%02d:%02d", d.getHour(), d.getMinute(), d.getSecond()), l + pad, y, l + W * 0.4f, y + u, f * 0.95f, reg, t.text2, L);
            text(Core.num(x.price, 3), l + W * 0.3f, y, l + W * 0.66f, y + u, f, med, dir, R);
            text(Core.num(x.qty, 0), l + W * 0.7f, y, r - pad, y + u, f, med, t.text, R);
        }
    }

    // ---- iceberg sayfası: Aralık ve Ocak ayrı; üstte (geniş ekranda solda) icebergler, altta hangi fiyattan kaç lot geçtiği

    static String iceSym = "";
    static double iceP = Double.NaN; // kullanıcının yazdığı ya da dokunduğu fiyat
    static int icePg;
    static boolean iceHelp;
    private float u;

    void ice(Canvas cv, float W, float H, float il, float it, float ir, float ib) {
        begin(cv);
        box(0, 0, W, H, 0, t.panel);
        float l = il, r = W - ir, top = it, bot = H - ib, w = r - l, h = bot - top;
        boolean wide = w >= 560 * dp;
        u = wide ? Math.max(0.7f, Math.min(1.1f, h / (560 * dp))) * dp : Math.max(0.6f, Math.min(1.15f, Math.min(w / (380 * dp), h / (620 * dp)))) * dp;
        float hh = 42 * u;
        box(0, 0, W, top + hh, 0, t.bg);
        if ("icekapat".equals(down)) box(l, top, l + hh, top + hh, 0, t.hover);
        icon("geri", l + hh * 0.5f, top + hh / 2, hh * 0.17f, t.text);
        hit(l, top, l + 160 * u, top + hh, "icekapat");
        text(iceHelp ? "Nasıl okunur?" : "Iceberg robotu", l + hh, top, l + w * 0.6f, top + hh, 16.5f * u, bold, t.text, L);
        float bx = r - 12 * u - 30 * u;
        box(bx, top + 6 * u, bx + 30 * u, top + hh - 6 * u, 15 * u, iceHelp ? t.accent : t.hover);
        text("?", bx, top, bx + 30 * u, top + hh, 16 * u, bold, iceHelp ? t.onAccent : t.text, C);
        hit(bx - 14 * u, top, r, top + hh, "yardim");
        ZonedDateTime z = Core.now();
        text(String.format("%02d:%02d:%02d", z.getHour(), z.getMinute(), z.getSecond()), bx - 90 * u, top, bx - 14 * u, top + hh, 14 * u, med, t.text2, R);
        float y = top + hh;
        if (iceHelp) { help(l + (w - Math.min(w, 600 * dp)) / 2, y, r - (w - Math.min(w, 600 * dp)) / 2, bot); return; }

        List<Core.Contract> cs = Core.boards(z.toLocalDate());
        if (!Core.board(iceSym)) iceSym = cs.get(cs.size() - 1).sym;
        FeedService.books = cs.get(0).sym + cs.get(cs.size() - 1).sym;
        float th = 40 * u;
        for (int i = 0; i < cs.size(); i++) {
            float x0 = l + w / cs.size() * i, x1 = x0 + w / cs.size();
            boolean on = cs.get(i).sym.equals(iceSym);
            box(x0, y, x1, y + th, 0, on ? t.panel : t.bg);
            box(x0, y + th - 3 * u, x1, y + th, 0, on ? t.accent : t.line);
            text(cs.get(i).month + " " + cs.get(i).code, x0, y, x1, y + th - 2 * u, 16 * u, bold, on ? t.text : t.muted, C);
            hit(x0, y, x1, y + th, "sym:" + cs.get(i).sym);
        }
        y += th + 6 * u;
        Flow f = Flow.of(iceSym);
        float mid = wide ? l + w / 2 : r;

        // özet ve haber düğmesi
        int n = f.ice.size(), run = 0, strong = 0;
        boolean old = now - f.at > 90_000;
        for (Flow.Ice i : f.ice) { if (i.live && !old) run++; if (i.conf > 1) strong++; }
        String st = FeedService.status(), msg;
        int mc = t.text;
        if (!st.isEmpty()) { msg = st; mc = t.warn; }
        else if (f.rec.isEmpty() || old) { msg = "Kayıt geliyor…"; mc = t.muted; }
        else if (run > 0) msg = "Şu an " + run + " olası iceberg sürüyor.";
        else if (n == 0) msg = "Şu an iceberg yok. Robot izliyor.";
        else if (strong == 0) msg = "Süren iceberg yok. Bugün " + n + " zayıf ihtimal görüldü.";
        else msg = "Süren iceberg yok. Bugün " + n + " tane görüldü.";
        boolean say = App.on("iceHaber", true) || App.on("iceArka", false);
        float bw = 98 * u, m = 12 * u;
        text(msg, l + m + 2 * u, y, mid - m - bw - 8 * u, y + 30 * u, 14 * u, med, mc, L);
        box(mid - m - bw, y, mid - m, y + 30 * u, 6 * u, say ? t.bid : t.hover);
        text(say ? "Haber ver" : "Haber verme", mid - m - bw + 6 * u, y, mid - m - 6 * u, y + 30 * u, 13 * u, med, say ? 0xFFFFFFFF : t.text2, C);
        hit(mid - m - bw - 6 * u, y - 4 * u, mid, y + 34 * u, "haber");
        float y0 = y;
        y += 38 * u;

        // kartlar: dar ekranda alttaki tabloya en az altı satır kalacak kadar
        float low = wide ? 0 : 296 * u, ch = 178 * u, gap = 8 * u;
        if (bot - y - low < ch) ch = 98 * u;
        int fit = Math.max(1, Math.min(wide ? 4 : 2, (int) ((bot - y - low + gap - (n > 1 ? 30 * u : 0)) / (ch + gap))));
        int pages = Math.max(1, (n + fit - 1) / fit);
        icePg = Math.max(0, Math.min(pages - 1, icePg));
        for (int i = icePg * fit; i < Math.min(n, (icePg + 1) * fit); i++, y += ch + gap) card(f.ice.get(i), l + m, y, mid - m, y + ch, ch < 120 * u, old);
        if (pages > 1) {
            float px = mid - m - 40 * u, ph = 26 * u;
            box(px, y, mid - m, y + ph, 5 * u, t.hover);
            icon("sag", px + 20 * u, y + ph / 2, 5 * u, icePg < pages - 1 ? t.text : t.muted);
            hit(px, y - 4 * u, mid, y + ph + 4 * u, "sonra");
            box(px - 126 * u, y, px - 86 * u, y + ph, 5 * u, t.hover);
            icon("geri", px - 106 * u, y + ph / 2, 5 * u, icePg > 0 ? t.text : t.muted);
            hit(px - 130 * u, y - 4 * u, px - 82 * u, y + ph + 4 * u, "once");
            text((icePg + 1) + " / " + pages, px - 84 * u, y, px - 2 * u, y + ph, 12.5f * u, med, t.text2, C);
            text("Toplam " + n + " iceberg", l + m + 2 * u, y, px - 130 * u, y + ph, 12.5f * u, reg, t.muted, L);
            y += ph + gap;
        }
        if (wide) {
            box(mid, y0 - 6 * u, mid + Math.max(1, dp), bot, 0, t.line);
            levels(f, mid + m, y0, r - m, bot);
        } else {
            line(y, l, r);
            levels(f, l + m, y + 6 * u, r - m, bot);
        }
    }

    private void card(Flow.Ice i, float l, float y, float r, float b, boolean small, boolean old) {
        boolean live = i.live && !old;
        float e = Math.max(1, dp), in = 10 * u;
        box(l, y, r, b, 8 * u, live && i.conf > 1 ? t.warn : t.line);
        box(l + e, y + e, r - e, b - e, 7 * u, mix(t.panel, t.bg, 0.45f));
        hit(l, y, r, b, "p:" + i.price);
        int col = i.buy ? t.bid : t.ask;
        if (!live) col = mix(t.panel, col, 0.72f);
        box(l + in, y + in, l + in + 150 * u, y + in + 34 * u, 6 * u, col);
        text(i.buy ? "ALICI" : "SATICI", l + in + 9 * u, y + in, l + in + 62 * u, y + in + 34 * u, 12.5f * u, med, 0xFFFFFFFF, L);
        text(Core.num(i.price, 3), l + in + 62 * u, y + in, l + in + 142 * u, y + in + 34 * u, 19 * u, bold, 0xFFFFFFFF, R);
        text(Flow.Ice.CONF[i.conf], l + 172 * u, y + in - 1 * u, r - in, y + in + 17 * u, 13.5f * u, med, t.warn, R);
        text(live ? "sürüyor" : i.lasted(), l + 172 * u, y + in + 17 * u, r - in, y + in + 34 * u, 12.5f * u, med, live ? t.up : t.muted, R);
        String[] s = i.say();
        if (small) {
            text(s[1], l + in, y + 48 * u, r - in, y + 67 * u, 13.5f * u, med, t.text, L);
            text("Toplam en az", l + in, y + 68 * u, l + 160 * u, y + 92 * u, 13.5f * u, reg, t.muted, L);
            text(Core.num(i.total, 0) + " lot", l + 160 * u, y + 68 * u, r - in, y + 92 * u, 18 * u, bold, t.warn, R);
            return;
        }
        text(s[0], l + in, y + 49 * u, r - in, y + 67 * u, 13.5f * u, med, t.text, L);
        text(s[1], l + in, y + 67 * u, r - in, y + 85 * u, 13.5f * u, med, t.text, L);
        float xl = l + 126 * u, xr = r - in - 58 * u, bh = 21 * u;
        List<double[]> ps = i.parts;
        int most = Math.max(3, Math.min(7, (int) ((xr - xl) / (25 * u)))), skip = ps.size() > most ? ps.size() - most + 1 : 0; // her kutunun rakamı okunsun
        if (skip > 0) ps = ps.subList(skip, ps.size());
        double mx = i.clip, sum = 0;
        for (double[] p : ps) { mx = Math.max(mx, p[1]); sum += p[1]; }
        float room = xr - xl - (skip > 0 ? 30 * u : 0), k = (float) Math.min(room / sum, 74 * u / mx);
        text("Ekranda gösterdiği", l + in, y + 92 * u, xl - 6 * u, y + 92 * u + bh, 12.5f * u, med, t.text, L);
        text("Toplamda koyduğu", l + in, y + 119 * u, xl - 6 * u, y + 119 * u + bh, 12.5f * u, med, t.text, L);
        part(i.clip, xl, y + 92 * u, (float) (i.clip * k), bh, col);
        float x = xl;
        if (skip > 0) { text("+" + skip, x, y + 119 * u, x + 26 * u, y + 119 * u + bh, 12.5f * u, med, t.muted, L); x += 30 * u; }
        for (double[] p : ps) { part(p[1], x, y + 119 * u, (float) (p[1] * k), bh, col); x += p[1] * k; }
        text("= " + Core.num(i.total, 0), Math.min(x + 5 * u, xr + 4 * u), y + 117 * u, r - in, y + 121 * u + bh, 17 * u, bold, t.warn, L);
        line(y + 147 * u, l + in, r - in);
        text("Kısacası:", l + in, y + 150 * u, l + 74 * u, b - 3 * u, 13.5f * u, bold, t.warn, L);
        text(s[2], l + 77 * u, y + 150 * u, r - in, b - 3 * u, 13.5f * u, med, t.text, L);
    }

    private void part(double q, float x, float y, float w, float h, int col) {
        w = Math.max(2 * u, w - 2 * u);
        box(x, y, x + w, y + h, 3 * u, col);
        if (w > 15 * u) text(Core.num(q, 0), x + 2 * u, y, x + w - 2 * u, y + h, 12 * u, bold, 0xFFFFFFFF, C);
    }

    private void levels(Flow f, float l, float y, float r, float bot) {
        double q = iceP;
        if (Double.isNaN(q)) { // yazılmadıysa iceberg'in, yoksa son işlemin; o da kayda girmediyse en çok lot geçen fiyat
            q = f.ice.isEmpty() ? Market.q(iceSym).last : f.ice.get(0).price;
            if (f.at(q).sum() < 1 && !f.lvl.isEmpty()) q = f.top(1).get(0).price;
        }
        Flow.Row row = f.at(q);
        text("Hangi fiyattan kaç lot geçti?", l + 2 * u, y, r - 58 * u, y + 26 * u, 16 * u, bold, t.text, L);
        text("yaklaşık", r - 56 * u, y, r, y + 26 * u, 12 * u, reg, t.muted, R);
        y += 28 * u;
        float ew = Math.min(118 * u, (r - l) * 0.29f), h = 50 * u;
        box(l, y, l + ew, y + h, 7 * u, t.accent);
        float e = 2 * dp;
        box(l + e, y + e, l + ew - e, y + h - e, 6 * u, "yaz".equals(down) ? t.hover : t.bg);
        text("Fiyatı yaz", l + 9 * u, y + 4 * u, l + ew - 6 * u, y + 20 * u, 11.5f * u, reg, t.muted, L);
        text(q > 0 ? Core.num(q, 3) : "dokun", l + 9 * u, y + 20 * u, l + ew - 6 * u, y + 46 * u, 18 * u, bold, t.text, L);
        hit(l, y, l + ew, y + h, "yaz");
        String[] n = {"Toplam", "Satış", "Alış", "Belirsiz"};
        double[] v = {row.sum(), row.v[Flow.SELL], row.v[Flow.BUY], row.v[Flow.UNK]};
        int[] co = {t.warn, t.ask, t.bid, t.muted};
        int k = v[3] >= 1 ? 4 : 3;
        float x0 = l + ew + 6 * u, bw = (r - x0 + 5 * u) / k;
        for (int i = 0; i < k; i++) {
            float a = x0 + bw * i, z = a + bw - 5 * u;
            box(a, y, z, y + h, 0, t.bg);
            box(a, y, a + 3 * u, y + h, 0, co[i]);
            text(n[i], a + 8 * u, y + 4 * u, z - 3 * u, y + 20 * u, 11.5f * u, reg, t.muted, L);
            text(q > 0 ? Core.num(v[i], 0) : "—", a + 8 * u, y + 20 * u, z - 3 * u, y + 46 * u, 17 * u, bold, t.text, L);
        }
        y += h + 3 * u;
        if (q > 0) text(Flow.say(row), l + 2 * u, y, r, y + 22 * u, 13.5f * u, med, t.warn, L);
        y += 24 * u;
        // çubuklar
        float xt = l + 128 * u, xb = xt + 10 * u;
        text("Fiyat", l + 2 * u, y, l + 60 * u, y + 18 * u, 11.5f * u, reg, t.muted, L);
        text("Toplam", l + 60 * u, y, xt, y + 18 * u, 11.5f * u, reg, t.muted, R);
        float x = xb;
        String[] kn = {"satış", "alış", "belirsiz"};
        int[] kc = {t.ask, t.bid, mix(t.panel, t.muted, 0.5f)};
        for (int i = 0; i < 3; i++) {
            box(x, y + 5 * u, x + 8 * u, y + 13 * u, 1 * u, kc[i]);
            float tw = width(kn[i], reg, 11.5f * u);
            text(kn[i], x + 11 * u, y, x + 12 * u + tw, y + 18 * u, 11.5f * u, reg, t.text2, L);
            x += tw + 20 * u;
        }
        String src = !f.bars.isEmpty() ? "09:30’dan beri" : f.rec.isEmpty() ? "" : hm(f.rec.get(0)[0]) + " sonrası";
        if (r - x > 70 * u) text(src, x, y, r, y + 18 * u, 11.5f * u, reg, t.muted, R);
        y += 20 * u;
        float rh = 25 * u;
        List<Flow.Row> rows = f.top(Math.min(24, (int) ((bot - y - 4 * u) / rh)));
        if (rows.isEmpty()) { text("İşlemler geliyor…", l, y, r, y + rh, 13 * u, reg, t.muted, L); return; }
        rh = Math.min(32 * u, (bot - y - 4 * u) / rows.size());
        double mx = 1;
        for (Flow.Row a : rows) mx = Math.max(mx, a.sum());
        for (Flow.Row a : rows) {
            if (Flow.key(a.price) == Flow.key(q)) box(l - 6 * u, y, r + 6 * u, y + rh, 4 * u, t.hover);
            hit(l, y, r, y + rh, "p:" + a.price);
            text(Core.num(a.price, 3), l + 2 * u, y, l + 66 * u, y + rh, 14.5f * u, bold, t.text, L);
            text(Core.num(a.sum(), 0), l + 66 * u, y, xt, y + rh, 14 * u, med, t.text2, R);
            float xx = xb;
            for (int i = 0; i < 3; i++) {
                float s = (float) ((r - xb) * a.v[i] / mx);
                if (s < 0.5f) continue;
                box(xx, y + rh * 0.24f, xx + Math.max(dp, s - dp), y + rh * 0.76f, 0, kc[i]);
                xx += s;
            }
            y += rh;
        }
    }

    private static String hm(double ms) { return String.format("%02d:%02d", (int) (ms / 3_600_000), (int) (ms / 60_000) % 60); }

    private static final String[][] HELP = {
            {"h", "Iceberg nedir?"},
            {"m", "1.  Büyük bir alıcı ya da satıcı vardır."}, {"m", "2.  Hepsini göstermez, tahtaya az bir parça koyar."}, {"m", "3.  O parça biter."}, {"m", "4.  Aynı fiyata aynısını yeniden koyar. Robot bunu arar."},
            {"h", "Satış mı, alış mı?"},
            {"b", "Satış: satan bastı"}, {"t", "Satan beklemedi, alışta duran emre sattı."}, {"b", "Alış: alan bastı"}, {"t", "Alan beklemedi, satışta duran emirden aldı."}, {"b", "Yönü belirsiz"}, {"t", "İşlem geçti ama kimin bastığı kayıttan anlaşılmıyor."},
            {"h", "Ne kadar emin?"},
            {"b", "Çok olası"}, {"t", "Aynı parça en az üç kez, bittikçe yeniden kondu."}, {"b", "Zayıf ihtimal"}, {"t", "Az tekrar var; ayrı emirler de olabilir."},
            {"h", "Nerede yanılabilir?"},
            {"t", "Yalnız en iyi alış ve satışı izler. Piyasa yapıcı da aynı izi bırakabilir. Toplam, görülen kadarıdır; gizli kalan bilinemez."}, {"t", "Telefonda lotlar yaklaşıktır."}};

    private void help(float l, float top, float r, float bot) {
        float k = 1.25f;
        while (k > 0.45f && helpAt(l, top, r, k, false) > bot - 8 * dp) k -= 0.03f;
        helpAt(l, top, r, k, true);
    }

    private float helpAt(float l, float y, float r, float k, boolean draw) {
        l += 16 * dp;
        r -= 16 * dp;
        for (String[] s : HELP) {
            char a = s[0].charAt(0);
            float px = (a == 'h' ? 17 : 14.5f) * k * dp, h = (a == 'h' ? 27 : a == 'm' ? 23 : 20.5f) * k * dp;
            Typeface f = a == 'h' || a == 'b' ? bold : a == 'm' ? med : reg;
            int col = a == 'h' ? t.accent : a == 't' ? t.text2 : t.text;
            if (a == 'h') y += 9 * k * dp;
            else if (a == 'b') y += 3 * k * dp;
            String cur = "";
            for (String w : s[1].split(" ")) {
                String q = cur.isEmpty() ? w : cur + " " + w;
                if (width(q, f, px) > r - l) {
                    if (draw) text(cur, l, y, r, y + h, px, f, col, L);
                    y += h;
                    q = w;
                }
                cur = q;
            }
            if (draw) text(cur, l, y, r, y + h, px, f, col, L);
            y += h;
        }
        return y;
    }

    // ---- küçük pencere

    void mini(Canvas cv, float W, float H, boolean buttons, String flash) {
        begin(cv);
        float rad = Math.min(12 * dp, H * 0.12f);
        path.rewind();
        path.addRoundRect(0, 0, W, H, rad, rad, Path.Direction.CW);
        int sv = c.save();
        c.clipPath(path);
        box(0, 0, W, H, 0, t.bg);
        float hh = Math.max(16 * dp, Math.min(26 * dp, H * 0.19f)), f = hh * 0.52f, bw = hh * 1.25f;
        box(0, 0, W, hh, 0, t.panel);
        p.setColor(dot());
        c.drawCircle(f * 0.9f, hh / 2, f * 0.3f, p);
        float x1 = W - f * 0.5f;
        if (buttons) {
            x1 = W - bw * 2;
            icon("kapat", W - bw / 2, hh / 2, hh * 0.2f, t.text2);
            hit(W - bw, 0, W, hh, "kapat");
            icon("buyut", W - bw * 1.5f, hh / 2, hh * 0.2f, t.text2);
            hit(W - bw * 2, 0, W - bw, hh, "ac");
        }
        ZonedDateTime z = Core.now();
        String clk = String.format("%02d:%02d:%02d", z.getHour(), z.getMinute(), z.getSecond());
        String st = FeedService.status();
        if (!flash.isEmpty()) {
            box(0, 0, x1, hh, 0, t.accent);
            text(flash, f * 0.5f, 0, x1 - f * 0.3f, hh, f, bold, t.onAccent, L);
        } else if (!st.isEmpty()) text(st, f * 1.6f, 0, x1 - f * 0.3f, hh, f * 0.95f, med, t.warn, L);
        else {
            float cw = width(clk, med, f);
            text(clk, x1 - f * 0.3f - cw - 1, 0, x1 - f * 0.3f, hh, f, med, t.text2, R);
            text(Core.open(z) ? "FX Yield" : "VİOP kapalı", f * 1.6f, 0, x1 - f - cw, hh, f, bold, t.text, L);
        }

        List<Core.Contract> cs = Core.contracts(z.toLocalDate());
        Market.Quote s = Market.q(Core.SPOT);
        boolean live = Market.live(now), wide = W >= 215 * dp, yl = App.col("faiz") || !App.col("fiyat"), pr = App.col("fiyat") && (wide || !yl);
        int cols = pr && yl ? 4 : 2;
        if (!App.on("kucukHepsi", true) || (H - hh) / (cs.size() + 1) < 14 * dp) cs = cs.subList(0, 2); // çok küçükse en yakın iki vade
        float y = hh, e = Math.max(1.5f, dp), rh;
        float lw = W * (wide ? 0.21f : 0.27f), cw = (W - lw) / cols;
        float ch = wide && H > 88 * dp ? Math.min(15 * dp, H * 0.11f) : 0;
        if (ch > 0) {
            String[] n = cols == 4 ? new String[]{"Alış", "Satış", "Faiz A.", "Faiz S."} : yl ? new String[]{"Faiz alış", "Faiz satış"} : new String[]{"Alış", "Satış"};
            for (int i = 0; i < cols; i++) text(n[i], lw + i * cw, y, lw + (i + 1) * cw, y + ch, ch * 0.68f, reg, t.muted, C);
            y += ch;
        }
        rh = (H - y - e) / (cs.size() + 1);
        float g = Math.min(rh * 0.5f, cw * 0.235f);
        for (int i = 0; i <= cs.size(); i++, y += rh) {
            Market.Quote q = i == 0 ? s : Market.q(cs.get(i - 1).sym);
            text(i == 0 ? "USDTRY" : cs.get(i - 1).month, 5 * dp, y, lw - 2 * dp, y + rh, g * 1.02f, bold, i == 0 ? t.accent : t.text, L);
            int dec = i == 0 ? 4 : 3;
            boolean px = pr || i == 0;
            if (px) {
                pill(price(q.bid, dec), lw + e, y + e, lw + cw - e, y + rh - e, g, false, live, q.bidChg);
                pill(price(q.ask, dec), lw + cw + e, y + e, lw + 2 * cw - e, y + rh - e, g, true, live, q.askChg);
            }
            if (i == 0) {
                if (cols == 4) {
                    int col = s.pct > 0 ? t.up : s.pct < 0 ? t.down : t.text2;
                    String pc = s.last > 0 ? Core.pct(s.pct) : "";
                    float w = width(pc, med, g);
                    text(pc, W - w - 6 * dp, y, W - 6 * dp, y + rh, g, med, col, R);
                    spark(lw + 2 * cw + 6 * dp, y + rh * 0.28f, W - w - 12 * dp, y + rh * 0.72f, Market.SPOT_V, col);
                }
                continue;
            }
            if (!yl) continue;
            int v = App.vkg(cs.get(i - 1));
            float o = lw + (cols == 4 ? 2 * cw : 0);
            double a = Market.value(cs.get(i - 1).sym, 2, v), b = Market.value(cs.get(i - 1).sym, 3, v);
            pill(rate(a), o + e, y + e, o + cw - e, y + rh - e, g, false, live && !Double.isNaN(a), q.bidChg);
            pill(rate(b), o + cw + e, y + e, o + 2 * cw - e, y + rh - e, g, true, live && !Double.isNaN(b), q.askChg);
        }
        if (buttons) { // boyutlandırma köşesi
            p.setColor(t.muted);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(1.4f * dp);
            for (int i = 1; i <= 2; i++) c.drawLine(W - i * 4.5f * dp - 2 * dp, H - 2 * dp, W - 2 * dp, H - i * 4.5f * dp - 2 * dp, p);
        }
        c.restoreToCount(sv);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(Math.max(1, dp));
        p.setColor(mix(t.line, t.muted, 0.4f));
        c.drawRoundRect(0.5f, 0.5f, W - 0.5f, H - 0.5f, rad, rad, p);
        p.setStyle(Paint.Style.FILL);
    }

    // ---- simgeler

    private void icon(String k, float x, float y, float u, int col) {
        p.setColor(col);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(Math.max(1.6f, u * 0.27f));
        p.setStrokeCap(Paint.Cap.ROUND);
        switch (k) {
            case "pencere":
                c.drawRoundRect(x - u * 1.3f, y - u, x + u * 1.3f, y + u, u * 0.3f, u * 0.3f, p);
                p.setStyle(Paint.Style.FILL);
                c.drawRoundRect(x, y, x + u * 1.3f, y + u, u * 0.2f, u * 0.2f, p);
                break;
            case "alarm":
                path.rewind();
                path.moveTo(x - u, y + u * 0.6f);
                path.quadTo(x - u * 0.65f, y + u * 0.2f, x - u * 0.65f, y - u * 0.3f);
                path.arcTo(x - u * 0.65f, y - u * 1.05f, x + u * 0.65f, y + u * 0.25f, 180, 180, false);
                path.quadTo(x + u * 0.65f, y + u * 0.2f, x + u, y + u * 0.6f);
                path.close();
                c.drawPath(path, p);
                c.drawLine(x - u * 0.25f, y + u, x + u * 0.25f, y + u, p);
                break;
            case "vkg":
                c.drawRoundRect(x - u, y - u * 0.8f, x + u, y + u, u * 0.25f, u * 0.25f, p);
                c.drawLine(x - u, y - u * 0.2f, x + u, y - u * 0.2f, p);
                c.drawLine(x - u * 0.5f, y - u * 1.15f, x - u * 0.5f, y - u * 0.6f, p);
                c.drawLine(x + u * 0.5f, y - u * 1.15f, x + u * 0.5f, y - u * 0.6f, p);
                break;
            case "ice":
                path.rewind();
                path.moveTo(x - u * 0.55f, y - u * 0.15f);
                path.lineTo(x, y - u * 1.05f);
                path.lineTo(x + u * 0.55f, y - u * 0.15f);
                c.drawPath(path, p);
                c.drawLine(x - u * 1.25f, y - u * 0.15f, x + u * 1.25f, y - u * 0.15f, p);
                path.rewind();
                path.moveTo(x - u * 0.95f, y - u * 0.15f);
                path.lineTo(x - u * 0.35f, y + u);
                path.lineTo(x + u * 0.4f, y + u);
                path.lineTo(x + u * 0.95f, y - u * 0.15f);
                c.drawPath(path, p);
                break;
            case "geri": case "sag":
                float k1 = k.equals("geri") ? 1 : -1;
                c.drawLine(x + k1 * u * 0.5f, y - u, x - k1 * u * 0.5f, y, p);
                c.drawLine(x - k1 * u * 0.5f, y, x + k1 * u * 0.5f, y + u, p);
                break;
            case "bos":
                c.drawLine(x - u, y - u * 0.8f, x + u, y - u * 0.8f, p);
                c.drawLine(x - u, y, x - u * 0.6f, y, p);
                c.drawLine(x - u * 0.15f, y, x + u * 0.15f, y, p);
                c.drawLine(x + u * 0.6f, y, x + u, y, p);
                c.drawLine(x - u, y + u * 0.8f, x + u, y + u * 0.8f, p);
                break;
            case "ayar":
                for (int i = -1; i <= 1; i++) {
                    float yy = y + i * u * 0.8f, k0 = x + (i == 0 ? -0.35f : 0.35f) * u;
                    c.drawLine(x - u * 1.1f, yy, x + u * 1.1f, yy, p);
                    p.setStyle(Paint.Style.FILL);
                    c.drawCircle(k0, yy, u * 0.3f, p);
                    p.setStyle(Paint.Style.STROKE);
                }
                break;
            case "kapat":
                c.drawLine(x - u, y - u, x + u, y + u, p);
                c.drawLine(x - u, y + u, x + u, y - u, p);
                break;
            case "buyut":
                c.drawRoundRect(x - u, y - u, x + u, y + u, u * 0.3f, u * 0.3f, p);
                break;
        }
        p.setStyle(Paint.Style.FILL);
        p.setStrokeCap(Paint.Cap.BUTT);
    }
}
