package com.eray.fxyield;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Bellekteki piyasa verisi. Bütün erişim Market.class kilidiyle yapılır. */
final class Market {
    static final class Trade {
        final long at; // ms
        final double price, qty;
        final boolean min; // dakikalık toplam

        Trade(long at, double p, double q, boolean m) { this.at = at; price = p; qty = q; min = m; }
    }

    static final class Quote {
        double bid, ask, last, pct, hi, lo, avg, qty = -1, tl, oi, lastVol = -1;
        long bidChg, askChg;
        boolean many; // bugünün dakikalık geçmişi alındı
        LocalDate day;
        List<Core.Level> bids = new ArrayList<>(), asks = new ArrayList<>();
        double totBid, totAsk;
        long bookAt;
        final List<Trade> trades = new ArrayList<>();
    }

    static final Map<String, Quote> Q = new HashMap<>();
    static final List<long[]> SPOT_T = new ArrayList<>();   // dakika
    static final List<Double> SPOT_V = new ArrayList<>();
    static long at; // son fiyat cevabı

    static Quote q(String s) {
        Quote x = Q.get(s);
        if (x == null) Q.put(s, x = new Quote());
        return x;
    }

    static synchronized void clear() { Flow.clear(); Q.clear(); SPOT_T.clear(); SPOT_V.clear(); at = 0; }

    static boolean live(long t) { return at > 0 && t - at < 35_000; }

    private static double d(JSONObject o, String k) {
        double v = o.optDouble(k, 0);
        return Double.isNaN(v) || Double.isInfinite(v) ? 0 : v;
    }

    static void setBid(Quote x, double v, long t) { if (v > 0 && v != x.bid) { if (x.bid > 0) x.bidChg = t; x.bid = v; } }

    static void setAsk(Quote x, double v, long t) { if (v > 0 && v != x.ask) { if (x.ask > 0) x.askChg = t; x.ask = v; } }

    /** marketSnapshot cevabı. */
    static synchronized void prices(JSONObject j, long t, ZonedDateTime now) throws Mcp.Err {
        JSONArray a = j.optJSONArray("data");
        if (a == null || a.length() == 0) throw new Mcp.Err("Matriks fiyat göndermedi");
        boolean any = false;
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            if (o == null) continue;
            String s = o.optString("symbol");
            if (!s.equals(Core.SPOT) && !s.startsWith("F_USDTRY")) continue;
            Quote x = q(s);
            setBid(x, d(o, "bid"), t);
            setAsk(x, d(o, "ask"), t);
            double p = d(o, "price");
            if (p > 0) { x.last = p; any = true; }
            x.pct = d(o, "changePercent");
            x.hi = d(o, "high");
            x.lo = d(o, "low");
            x.avg = d(o, "priceMean");
            if (s.equals(Core.SPOT)) {
                spot(t, x.last);
                continue;
            }
            double v = d(o, "quantity");
            if (v > 0 || Core.open(now)) {
                if (x.day != null && !x.day.equals(now.toLocalDate())) { x.trades.clear(); x.many = false; x.lastVol = -1; }
                x.day = now.toLocalDate();
                if (x.lastVol >= 0 && v > x.lastVol && x.last > 0) { // iki sorgu arasındaki hacim farkı bir işlem satırı olur
                    x.trades.add(new Trade(t, x.last, v - x.lastVol, false));
                    if (x.trades.size() > 400) x.trades.subList(0, 100).clear();
                }
                x.lastVol = v;
                Flow.of(s).addVol(Flow.ms(now), v);
                x.qty = v;
                x.tl = d(o, "volume");
            }
        }
        if (!any) throw new Mcp.Err("Matriks fiyat göndermedi");
        at = t;
    }

    static void spot(long t, double v) {
        if (!(v > 0)) return;
        long m = t / 60_000;
        int n = SPOT_T.size();
        if (n > 0 && SPOT_T.get(n - 1)[0] >= m) { SPOT_V.set(n - 1, v); return; }
        SPOT_T.add(new long[]{m});
        SPOT_V.add(v);
        if (SPOT_T.size() > 240) { SPOT_T.remove(0); SPOT_V.remove(0); }
    }

    static synchronized void depth(String sym, JSONObject j, long t) throws Mcp.Err {
        JSONObject e = j.optJSONObject("depth");
        if (e == null) throw new Mcp.Err("Derinlik gelmedi");
        Quote x = q(sym);
        List<Core.Level> b = side(e.optJSONArray("bids"), x.bids, t, -1), a = side(e.optJSONArray("asks"), x.asks, t, 1);
        x.bids = b;
        x.asks = a;
        JSONObject s = e.optJSONObject("summary");
        if (s != null) { x.totBid = d(s, "totalBidQuantity"); x.totAsk = d(s, "totalAskQuantity"); }
        x.bookAt = t;
        if (!b.isEmpty()) setBid(x, b.get(0).price, t);
        if (!a.isEmpty()) setAsk(x, a.get(0).price, t);
    }

    private static List<Core.Level> side(JSONArray a, List<Core.Level> old, long t, int dir) {
        List<Core.Level> o = new ArrayList<>();
        for (int i = 0; a != null && i < a.length(); i++) {
            JSONObject k = a.optJSONObject(i);
            if (k == null) continue;
            double p = d(k, "price"), v = d(k, "quantity");
            if (p <= 0 || v <= 0) continue; // seans dışında 0 fiyatlı boş kademe gelebiliyor
            Core.Level l = new Core.Level(p, v, (int) d(k, "orderCount"));
            if (!old.isEmpty()) {
                l.chg = t;
                for (Core.Level z : old) if (z.price == p && z.qty == v) l.chg = z.chg;
            }
            o.add(l);
        }
        Collections.sort(o, (m, n) -> dir * Double.compare(m.price, n.price));
        return o;
    }

    static synchronized void openInterest(JSONObject j) {
        JSONArray a = j.optJSONArray("rankings");
        for (int i = 0; a != null && i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            if (o == null || !o.optString("symbol").startsWith("F_USDTRY")) continue;
            Quote x = q(o.optString("symbol"));
            if (d(o, "openInterest") > 0) x.oi = d(o, "openInterest");
            if (x.qty < 0) { x.qty = d(o, "quantity"); x.tl = d(o, "volume"); }
        }
    }

    /** Günün dakikalık çubukları: vadelide geçmiş işlem listesi, spotta küçük grafik. */
    static synchronized void minutes(String sym, JSONObject j) {
        JSONArray a = j.optJSONArray("allBars");
        if (a == null) return;
        if (sym.equals(Core.SPOT)) {
            List<long[]> ot = new ArrayList<>(SPOT_T);
            List<Double> ov = new ArrayList<>(SPOT_V);
            SPOT_T.clear();
            SPOT_V.clear();
            for (int i = 0; i < a.length(); i++) if (a.optJSONObject(i) != null) spot(a.optJSONObject(i).optLong("timestamp"), d(a.optJSONObject(i), "close"));
            for (int i = 0; i < ot.size(); i++)
                if (SPOT_T.isEmpty() || ot.get(i)[0] > SPOT_T.get(SPOT_T.size() - 1)[0]) spot(ot.get(i)[0] * 60_000, ov.get(i));
            return;
        }
        Quote x = q(sym);
        long first = x.trades.isEmpty() ? Long.MAX_VALUE : x.trades.get(0).at;
        List<Trade> o = new ArrayList<>();
        for (int i = 0; i < a.length(); i++) {
            JSONObject k = a.optJSONObject(i);
            if (k == null || d(k, "quantity") <= 0) continue;
            long t = k.optLong("timestamp");
            if (t + 60_000 < first) o.add(new Trade(t, d(k, "close"), d(k, "quantity"), true));
        }
        x.trades.addAll(0, o);
        x.many = true;
    }

    /** Alarmın ve ekranın kullandığı değer; yoksa NaN. kind: 0/1 fiyat alış-satış, 2/3 faiz alış-satış (yüzde). */
    static synchronized double value(String sym, int kind, int vkg) {
        Quote x = Q.get(sym), s = Q.get(Core.SPOT);
        if (x == null) return Double.NaN;
        double v = kind % 2 == 0 ? x.bid : x.ask;
        if (kind < 2) return v > 0 ? v : Double.NaN;
        return s == null ? Double.NaN : Core.yield(v, kind == 2 ? s.bid : s.ask, vkg) * 100;
    }

    static JSONObject args(Object... kv) {
        try {
            JSONObject o = new JSONObject();
            for (int i = 0; i < kv.length; i += 2) o.put((String) kv[i], kv[i + 1]);
            return o;
        } catch (JSONException e) {
            throw new IllegalArgumentException(e);
        }
    }

    static ZonedDateTime time(long ms) { return Instant.ofEpochMilli(ms).atZone(Core.IST); }

    private Market() {}
}
