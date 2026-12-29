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
        String[][] b = {{"pencere", "Pencere"}, {"alarm", al > 0 ? "Alarm " + al : "Alarm"}, {"vkg", "VKG"}, {"bos", "Boş"}, {"ayar", "Ayar"}};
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

        // iki vade: geniş ekranda yan yana, dar ekranda alt alta
        List<Core.Contract> cs = Core.contracts(z.toLocalDate());
        float bot2 = by - g;
        if (wide) {
            float m = (l + r) / 2;
            board(cs.get(0), l + g, y, m - g / 2, bot2);
            board(cs.get(1), m + g / 2, y, r - g, bot2);
        } else {
            float m = (y + bot2) / 2;
            board(cs.get(0), l + g, y, r - g, m - g / 2);
            board(cs.get(1), l + g, m + g / 2, r - g, bot2);
        }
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
        int half = hn.length / 2;
        line(y, l, r);
        for (int i = 0; i < hn.length; i++) text(hn[i], l + X[i] * W + pad, y, l + X[i + 1] * W - pad, y + ch * u, f * 0.8f, reg, t.muted, i < half ? R : L);
        y += ch * u;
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
        boolean live = Market.live(now), wide = W >= 215 * dp;
        float y = hh, e = Math.max(1.5f, dp), rh;
        float lw = W * (wide ? 0.21f : 0.27f), cw = (W - lw) / (wide ? 4 : 2);
        float ch = wide && H > 88 * dp ? Math.min(15 * dp, H * 0.11f) : 0;
        if (ch > 0) {
            String[] n = {"Alış", "Satış", "Faiz A.", "Faiz S."};
            for (int i = 0; i < 4; i++) text(n[i], lw + i * cw, y, lw + (i + 1) * cw, y + ch, ch * 0.68f, reg, t.muted, C);
            y += ch;
        }
        rh = (H - y - e) / 3;
        float g = Math.min(rh * 0.5f, cw * 0.235f);
        for (int i = 0; i < 3; i++, y += rh) {
            Market.Quote q = i == 0 ? s : Market.q(cs.get(i - 1).sym);
            text(i == 0 ? "USDTRY" : cs.get(i - 1).month, 5 * dp, y, lw - 2 * dp, y + rh, g * 1.02f, bold, i == 0 ? t.accent : t.text, L);
            int dec = i == 0 ? 4 : 3;
            boolean px = wide || i == 0;
            if (px) {
                pill(price(q.bid, dec), lw + e, y + e, lw + cw - e, y + rh - e, g, false, live, q.bidChg);
                pill(price(q.ask, dec), lw + cw + e, y + e, lw + 2 * cw - e, y + rh - e, g, true, live, q.askChg);
            }
            if (i == 0) {
                if (wide) {
                    int col = s.pct > 0 ? t.up : s.pct < 0 ? t.down : t.text2;
                    String pc = s.last > 0 ? Core.pct(s.pct) : "";
                    float w = width(pc, med, g);
                    text(pc, W - w - 6 * dp, y, W - 6 * dp, y + rh, g, med, col, R);
                    spark(lw + 2 * cw + 6 * dp, y + rh * 0.28f, W - w - 12 * dp, y + rh * 0.72f, Market.SPOT_V, col);
                }
                continue;
            }
            int v = App.vkg(cs.get(i - 1));
            float o = lw + (wide ? 2 * cw : 0);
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
