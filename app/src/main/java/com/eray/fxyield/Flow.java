package com.eray.fxyield;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;
import java.time.LocalDate;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * Hangi fiyattan kaç lot geçti, satan mı bastı alan mı; nerede iceberg olabilir. Masaüstü sürümüyle aynı hesap.
 * En iyi alış/satışın her değişimi (kotasyon kaydı) ile dakikalık hacimden çıkarılır; bütün erişim Market.class kilidiyle.
 */
final class Flow {
    static final int SELL = 0, BUY = 1, UNK = 2; // satan bastı, alan bastı, yönü bilinmiyor
    static final double TICK = 0.001;

    static final class Fill {
        final double ms, price, qty;
        final int side;
        Fill(double ms, double p, double q, int s) { this.ms = ms; price = p; qty = q; side = s; }
    }

    private static final class Drop { // kademede azalma
        final Fill f;
        final boolean gone; // kademe tamamen kalktı
        Drop(Fill f, boolean g) { this.f = f; gone = g; }
    }

    static final class Bar {
        final double lo, hi, avg, qty;
        Bar(double l, double h, double a, double q) { lo = l; hi = h; avg = a; qty = q; }
        boolean same(Bar b) { return lo == b.lo && hi == b.hi && avg == b.avg && qty == b.qty; }
    }

    private static final class Res { int n; Bar b; List<Fill> f; }

    static final class Row {
        final double price;
        final double[] v;
        Row(double p, double[] v) { price = p; this.v = v; }
        double sum() { return v[0] + v[1] + v[2]; }
    }

    static File dir; // günün kaydı burada durur; testte null
    private static final Map<String, Flow> ALL = new HashMap<>();

    LocalDate day;
    final List<double[]> rec = new ArrayList<>(); // ms, alış, miktar, satış, miktar; fiyatlar 0: kayıtta boşluk
    private int saved;
    long at; // son kotasyon kaydı
    final List<double[]> vol = new ArrayList<>();
    final Map<Integer, Bar> bars = new HashMap<>();
    int upTo; // dakikalıklar bu dakikadan öncesi için kesin
    private final Map<Integer, Res> res = new HashMap<>();
    List<Fill> fills = new ArrayList<>();
    TreeMap<Long, double[]> lvl = new TreeMap<>();
    List<Ice> ice = new ArrayList<>();

    static double ms(ZonedDateTime t) { return t.toLocalTime().toNanoOfDay() / 1e6; }

    static long key(double p) { return Math.round(p * 1000); }

    /** Günün kaydı; gün değişince sıfırlanır, uygulama yeniden açılınca dosyadan sürer. */
    static Flow of(String sym) {
        LocalDate d = Core.now().toLocalDate();
        Flow f = ALL.get(sym);
        if (f == null || !f.day.equals(d)) {
            f = new Flow();
            f.day = d;
            ALL.put(sym, f);
            f.load(sym);
            f.calc();
        }
        return f;
    }

    static void clear() { ALL.clear(); }

    static void put(String sym, Flow f) { ALL.put(sym, f); }

    private File file(String sym) { return new File(dir, day + "_" + sym.substring(8) + ".csv"); }

    private void load(String sym) {
        if (dir == null) return;
        dir.mkdirs();
        File[] l = dir.listFiles();
        if (l != null) for (File x : l) if (!x.getName().startsWith(day.toString())) x.delete(); // yalnız bugünün kaydı durur
        try (BufferedReader r = new BufferedReader(new FileReader(file(sym)))) {
            for (String s; (s = r.readLine()) != null; ) {
                String[] a = s.split(",");
                if (a.length != 5) continue;
                double[] x = new double[5];
                try { for (int i = 0; i < 5; i++) x[i] = Double.parseDouble(a[i]); } catch (NumberFormatException e) { continue; }
                if (rec.isEmpty() || x[0] >= rec.get(rec.size() - 1)[0]) rec.add(x);
            }
        } catch (IOException ignored) { }
        saved = rec.size();
    }

    private void save(String sym) {
        if (dir == null || saved >= rec.size()) return;
        StringBuilder b = new StringBuilder();
        for (double[] x : rec.subList(saved, rec.size())) b.append(x[0]).append(',').append(x[1]).append(',').append(x[2]).append(',').append(x[3]).append(',').append(x[4]).append('\n');
        try (FileWriter w = new FileWriter(file(sym), true)) {
            w.write(b.toString());
            saved = rec.size();
        } catch (IOException ignored) { }
    }

    /** marketDepth cevabındaki kotasyon değişimleri. */
    static void quotes(String sym, JSONObject j, long t) {
        JSONObject q = j.optJSONObject("bestBidOffer");
        JSONArray a = q == null ? null : q.optJSONArray("snapshots");
        List<double[]> l = new ArrayList<>();
        for (int i = 0; a != null && i < a.length(); i++) {
            JSONObject x = a.optJSONObject(i);
            JSONObject b = x == null ? null : x.optJSONObject("bid"), s = x == null ? null : x.optJSONObject("ask");
            if (b == null && s == null || !(x.optDouble("timestamp") > 0)) continue;
            l.add(new double[]{x.optDouble("timestamp"), d(b, "price"), d(b, "size"), d(s, "price"), d(s, "size")});
        }
        synchronized (Market.class) {
            Flow f = of(sym);
            f.at = t;
            f.add(l);
            f.calc();
            f.save(sym);
        }
    }

    private static double d(JSONObject o, String k) {
        double v = o == null ? 0 : o.optDouble(k, 0);
        return Double.isNaN(v) ? 0 : v;
    }

    /** Dakikalık hacim ve ortalama fiyat. minute: istek anındaki dakika, o daha yarım. */
    static void minutes(String sym, JSONObject j, LocalDate day, int minute) {
        JSONArray a = j.optJSONArray("allBars");
        if (a == null) return;
        synchronized (Market.class) {
            Flow f = of(sym);
            if (!f.day.equals(day)) return;
            for (int i = 0; i < a.length(); i++) {
                JSONObject x = a.optJSONObject(i);
                if (x == null || !(d(x, "quantity") > 0)) continue;
                ZonedDateTime t = Market.time(x.optLong("timestamp"));
                if (t.toLocalDate().equals(day)) f.bars.put(t.getHour() * 60 + t.getMinute(), new Bar(d(x, "low"), d(x, "high"), d(x, "volume") / d(x, "quantity") / 1000, d(x, "quantity")));
            }
            f.upTo = minute;
            f.calc();
        }
    }

    void addVol(double ms, double q) {
        if (!vol.isEmpty() && vol.get(vol.size() - 1)[1] == q) return;
        vol.add(new double[]{ms, q});
        if (vol.size() > 1500) vol.subList(0, 500).clear();
    }

    /** Son 500 değişimden yenileri ekler; arada kaçan varsa boşluk işareti koyar. */
    int add(List<double[]> l) {
        int n = rec.size(), from = 0;
        if (n > 0) {
            double last = rec.get(n - 1)[0];
            int same = 0;
            for (int i = n - 1; i >= 0 && rec.get(i)[0] == last; i--) if (rec.get(i)[1] > 0 || rec.get(i)[3] > 0) same++;
            while (from < l.size() && (l.get(from)[0] < last || l.get(from)[0] == last && same > 0)) {
                if (l.get(from)[0] == last) same--;
                from++;
            }
            if (from == 0 && !l.isEmpty()) rec.add(new double[]{last, 0, 0, 0, 0});
        }
        rec.addAll(l.subList(from, l.size()));
        return l.size() - from;
    }

    private Map<Integer, List<Drop>> drops() {
        Map<Integer, List<Drop>> o = new HashMap<>();
        for (int i = 1; i < rec.size(); i++) {
            double[] a = rec.get(i - 1), b = rec.get(i);
            for (int s = 0; s < 2; s++) {
                double p0 = a[1 + 2 * s], q0 = a[2 + 2 * s], p1 = b[1 + 2 * s], q1 = b[2 + 2 * s];
                if (p0 <= 0 || p1 <= 0) continue;
                Drop d = null;
                if (p0 == p1) { if (q1 < q0) d = new Drop(new Fill(b[0], p0, q0 - q1, s), false); }
                else if ((p1 - p0) * (s == 0 ? 1 : -1) < 0) d = new Drop(new Fill(b[0], p0, q0, s), true);
                if (d == null) continue;
                List<Drop> l = o.get((int) (b[0] / 60000));
                if (l == null) o.put((int) (b[0] / 60000), l = new ArrayList<>());
                l.add(d);
            }
        }
        return o;
    }

    /** Toplamı hacme en iyi uyan azalmalar işlemdir, kalanı iptaldir. Bulunanları o'ya ekler, toplamını döndürür. */
    private static double pick(List<Drop> all, double volume, List<Fill> o) {
        int V = (int) volume;
        if (V <= 0) return 0;
        List<Drop> d = new ArrayList<>();
        double keep = 0;
        for (Drop x : all) if (!x.gone) { d.add(x); keep += (int) x.f.qty; }
        double sum = 0;
        if (keep <= V) { // kademede kalanların hepsi işlem; kalkan kademelerden uyanlar eklenir
            for (Drop x : d) o.add(x.f);
            V -= (int) keep;
            sum = keep;
            d.clear();
        }
        for (Drop x : all) if (x.gone) d.add(x);
        int[] from = new int[V + 1]; // from[t]: t toplamına son eklenen azalma (1'den)
        int best = 0;
        for (int i = 0; i < d.size() && (V == 0 || from[V] == 0); i++) {
            int q = (int) d.get(i).f.qty;
            if (q <= 0 || q > V) continue;
            for (int t = V; t >= q; t--)
                if (from[t] == 0 && (t == q || from[t - q] != 0 && from[t - q] != i + 1)) {
                    from[t] = i + 1;
                    best = Math.max(best, t);
                }
        }
        for (int t = best; t > 0; ) {
            Fill x = d.get(from[t] - 1).f;
            o.add(x);
            sum += x.qty;
            t -= (int) x.qty;
        }
        return sum;
    }

    private static double r3(double v) { return Math.round(v * 1000) / 1000.0; }

    /** Bir dakikanın işlemleri. Azalmalarla açıklanamayan lot ortalama fiyattan yerine konur, yönü bilinmez. */
    private static List<Fill> minute(int m, List<Drop> d, Bar b) {
        List<Fill> o = new ArrayList<>();
        List<Drop> in = new ArrayList<>();
        for (Drop x : d) if (b.lo <= 0 || x.f.price >= b.lo - 1e-9 && x.f.price <= b.hi + 1e-9) in.add(x);
        double mid = m * 60000.0 + 30000;
        if (b.lo > 0 && b.hi - b.lo < 1.5 * TICK) { // tek ya da iki fiyat: lotlar ortalamadan kesin çözülür
            double hi = b.hi > b.lo ? Math.round(b.qty * (b.avg - b.lo) / (b.hi - b.lo)) : 0;
            for (int k = 0; k < (b.hi > b.lo ? 2 : 1); k++) {
                double p = k == 0 ? b.lo : b.hi, q = k == 0 ? b.qty - hi : hi;
                if (q < 1) continue;
                List<Drop> same = new ArrayList<>();
                for (Drop x : in) if (Math.abs(x.f.price - p) < 1e-9) same.add(x);
                double s = pick(same, q, o);
                if (q - s >= 1) o.add(new Fill(mid, r3(p), q - s, UNK));
            }
            return o;
        }
        double rest = b.qty - pick(in, b.qty, o);
        if (rest < 1 || b.lo <= 0) return o;
        double pq = 0;
        for (Fill x : o) pq += x.price * x.qty;
        double avg = Math.max(b.lo, Math.min(b.hi, (b.avg * b.qty - pq) / rest)), lo = Math.floor(avg * 1000 + 1e-3) / 1000, hi = r3(lo + TICK);
        double a = Math.round(rest * (avg - lo) / TICK); // iki komşu fiyat arasında ortalamayı tutturan bölüşüm
        if (hi > b.hi + 1e-9 || a < 0) a = 0;
        if (rest - a >= 1) o.add(new Fill(mid, r3(lo), rest - a, UNK));
        if (a >= 1) o.add(new Fill(mid, hi, a, UNK));
        return o;
    }

    /** Dakikanın hacmi, fiyat sorguları arasındaki toplam hacim farklarından. */
    private double volIn(int m) {
        double a = m * 60000.0, b = a + 60000, s = 0, e = 0;
        boolean any = false;
        for (int i = 0; i < vol.size(); i++) {
            double[] v = vol.get(i);
            if (v[0] < a || i == 0 && v[0] < b) s = v[1];
            if (v[0] < b) { e = v[1]; any = true; }
        }
        return any ? Math.max(0, e - s) : 0;
    }

    /** Kayıttan günün işlemlerini, kademe toplamlarını ve icebergleri yeniden çıkarır. */
    void calc() {
        Map<Integer, List<Drop>> by = drops();
        Set<Integer> ms = new TreeSet<>(by.keySet());
        ms.addAll(bars.keySet());
        for (double[] v : vol) if ((int) (v[0] / 60000) >= upTo) ms.add((int) (v[0] / 60000));
        fills = new ArrayList<>();
        lvl = new TreeMap<>();
        for (int m : ms) {
            List<Drop> d = by.get(m);
            if (d == null) d = new ArrayList<>();
            Bar b = m < upTo ? bars.get(m) : null;
            if (b == null) {
                double q = volIn(m);
                if (vol.isEmpty() || vol.get(0)[0] > m * 60000.0 + 2000) { // hacim o dakikada izlenmiyordu: kademede eksilenler işlem sayılır
                    q = 0;
                    for (Drop x : d) if (!x.gone) q += x.f.qty;
                }
                b = new Bar(0, 0, 0, q);
            }
            Res r = res.get(m);
            if (r == null || r.n != d.size() || !r.b.same(b)) {
                r = new Res();
                r.n = d.size();
                r.b = b;
                r.f = minute(m, d, b);
                r.f.sort((x, y) -> Double.compare(x.ms, y.ms));
                res.put(m, r);
            }
            fills.addAll(r.f);
        }
        for (Fill x : fills) addLvl(x);
        ice = Ice.find(rec, fills);
    }

    void addLvl(Fill x) {
        double[] v = lvl.get(key(x.price));
        if (v == null) lvl.put(key(x.price), v = new double[3]);
        v[x.side] += x.qty;
    }

    Row at(double p) {
        double[] v = lvl.get(key(p));
        return new Row(key(p) / 1000.0, v == null ? new double[3] : v.clone());
    }

    /** En çok lot geçen n fiyat, yüksekten düşüğe. */
    List<Row> top(int n) {
        List<Row> o = new ArrayList<>();
        for (Map.Entry<Long, double[]> e : lvl.descendingMap().entrySet()) o.add(new Row(e.getKey() / 1000.0, e.getValue()));
        o.sort((a, b) -> Double.compare(b.sum(), a.sum()));
        if (o.size() > n) o = new ArrayList<>(o.subList(0, Math.max(0, n)));
        o.sort((a, b) -> Double.compare(b.price, a.price));
        return o;
    }

    /** "toplam 5,647 lot: satış 5,545, alış 102" */
    static String text(Row r) {
        return "toplam " + Core.num(r.sum(), 0) + " lot: satış " + Core.num(r.v[SELL], 0) + ", alış " + Core.num(r.v[BUY], 0) + (r.v[UNK] >= 1 ? ", yönü belirsiz " + Core.num(r.v[UNK], 0) : "");
    }

    static String say(Row r) {
        double s = r.v[SELL], b = r.v[BUY];
        if (r.sum() < 1) return "Bu fiyattan bugün işlem geçmedi.";
        if (s + b < 1) return "Bu lotların yönü bilinmiyor; robot o sırada kayıtta değildi.";
        if (s > 3 * b) return "Çoğunda satan bastı, bekleyen alıcı karşıladı.";
        if (b > 3 * s) return "Çoğunda alan bastı, bekleyen satıcı karşıladı.";
        if (s > 1.3 * b) return "Satan taraf daha ağır bastı.";
        if (b > 1.3 * s) return "Alan taraf daha ağır bastı.";
        return "Satan da alan da birbirine yakın.";
    }

    /** Tahtada işaretlenecek, şu an süren en güçlü iceberg. */
    static Ice live(String sym, long t) {
        Flow f = ALL.get(sym);
        if (f == null || t - f.at > 90_000) return null;
        Ice b = null;
        for (Ice i : f.ice) if (i.live && i.conf >= 2 && (b == null || i.conf > b.conf || i.conf == b.conf && i.total > b.total)) b = i;
        return b;
    }

    // ---- iceberg: en iyi fiyatta görünen miktar bittikçe aynı büyüklükte yeniden konuyorsa

    static final class Ice {
        static final int MIN = 100;             // bundan küçük parçalar piyasa yapıcı kotasyonudur
        static final double GAP = 120_000;      // ms: fiyat bu kadar uzaklaşırsa ayrı emir sayılır
        static final double WAIT = 180_000;     // ms: son yenilemeden sonra bu kadar "sürüyor"
        static final String[] CONF = {"", "Zayıf ihtimal", "Olası", "Çok olası"};

        double price, clip, total, first, last;
        boolean buy, live;
        int conf;
        List<double[]> parts = new ArrayList<>(); // ms, lot: ilk görünen ve yeniden konanlar

        int refills() { return parts.size() - 1; }

        String who() { return buy ? "alıcı" : "satıcı"; }

        private static final class Ep {
            double price, first, last, q0, q, eaten;
            boolean buy;
            final List<double[]> incs = new ArrayList<>(); // ms, önceki, yeni, arada azalan
        }

        static List<Ice> find(List<double[]> r, List<Fill> fl) {
            List<Ice> o = new ArrayList<>();
            for (int s = 0; s < 2; s++) {
                Map<Double, Ep> act = new HashMap<>();
                List<Ep> all = new ArrayList<>();
                for (int i = 0; i < r.size(); i++) {
                    double[] x = r.get(i);
                    double p = x[1 + 2 * s], q = x[2 + 2 * s];
                    if (x[1] <= 0 && x[3] <= 0) { act.clear(); continue; } // kayıtta boşluk: sayım baştan
                    if (p <= 0 || q <= 0) continue;
                    Ep e = act.get(p);
                    if (e == null || x[0] - e.last > GAP) {
                        e = new Ep();
                        e.price = p;
                        e.buy = s == 0;
                        e.first = x[0];
                        e.q0 = e.q = q;
                        act.put(p, e);
                        all.add(e);
                    }
                    boolean away = i > 0 && r.get(i - 1)[1 + 2 * s] != p; // kademe gidip geri geldiyse kalan da bitmiştir
                    if (q < e.q) e.eaten += e.q - q;
                    else if (q > e.q) {
                        if (away && e.q < 0.3 * q) e.eaten += e.q;
                        e.incs.add(new double[]{x[0], e.q, q, e.eaten});
                        e.eaten = 0;
                    }
                    e.q = q;
                    e.last = x[0];
                }
                for (Ep e : all) {
                    Ice i = judge(e, fl);
                    if (i == null) continue;
                    double[] x = r.get(r.size() - 1);
                    i.live = x[i.buy ? 1 : 3] == i.price && x[0] - i.parts.get(i.parts.size() - 1)[0] < WAIT;
                    o.add(i);
                }
            }
            o.sort((a, b) -> a.live != b.live ? (a.live ? -1 : 1) : Double.compare(b.last, a.last));
            return o;
        }

        private static boolean near(double a, double b) { return Math.abs(a - b) <= 0.05 * b; }

        private static Ice judge(Ep e, List<Fill> fl) {
            Ice best = null;
            Set<Double> seen = new HashSet<>();
            for (double[] c : e.incs) for (double clip : new double[]{c[2], c[2] - c[1]}) {
                if (clip < MIN || !seen.add(clip)) continue;
                Ice i = new Ice();
                i.price = e.price;
                i.buy = e.buy;
                i.clip = clip;
                i.first = e.first;
                i.last = e.last;
                i.parts.add(new double[]{e.first, e.q0});
                int clean = 0;
                double eaten = 0;
                for (double[] x : e.incs) {
                    eaten += x[3];
                    boolean full = near(x[2], clip) && x[1] <= 0.3 * clip; // bitti, aynısı kondu
                    boolean more = !full && near(x[2] - x[1], clip);       // bitmeden aynısı eklendi
                    if (!full && !more) continue;
                    if (eaten < 0.3 * clip) { eaten = 0; continue; }       // tüketilmeden eklenen: tek emrin parça parça girilmesi
                    if (full) clean++;
                    i.parts.add(new double[]{x[0], Math.round(more ? x[2] - x[1] : x[2])});
                    eaten = 0;
                }
                int n = i.refills();
                if (n < 2) continue;
                if (e.q0 > 1.05 * clip) { // önce duran büyük emir bu dizinin parçası değil
                    i.parts.remove(0);
                    i.first = i.parts.get(0)[0];
                    if (--n < 2) continue;
                }
                for (double[] p : i.parts) i.total += p[1];
                double traded = 0; // geçen işlem azalmayı doğrulamıyorsa emir çek-koy yapılmıştır
                for (Fill x : fl) if (x.ms >= i.first - 1000 && x.ms <= i.last + 60000 && Math.abs(x.price - e.price) < 1e-9 && (x.side == UNK || x.side == (e.buy ? SELL : BUY))) traded += x.qty;
                if (traded < 0.5 * (i.total - i.parts.get(i.parts.size() - 1)[1])) continue;
                if (clean >= 3) i.conf = 3;
                else if (clean == 2 || n >= 4) i.conf = 2;
                else if (i.total >= 5 * MIN) i.conf = 1;
                else continue; // iki küçük yuvarlak emir üst üste gelmiş olabilir
                if (best == null || i.conf > best.conf || i.conf == best.conf && i.total > best.total) best = i;
            }
            return best;
        }

        /** İki satır anlatım ve kısacası. */
        String[] say() {
            String c = Core.num(clip, 0), t = Core.num(total, 0);
            return new String[]{
                    "Burada bekleyen büyük bir " + who() + (conf == 1 ? " olabilir." : live ? " var." : " vardı."),
                    c + " lot gösterdi, " + refills() + " kez yeniden koydu.",
                    conf == 1 ? "Tek " + who() + " da olabilir, üst üste gelen ayrı emirler de."
                            : live ? "Tahtada " + c + " lot görünüyor, aslında en az " + t + " lotluk."
                            : "Tahtada " + c + " lotluk görünüyordu, aslında en az " + t + " lotluktu."};
        }

        String lasted() {
            int s = (int) Math.max(1, Math.round((last - first) / 1000));
            return "bitti, " + (s < 90 ? s + " saniye" : (s + 30) / 60 + " dakika") + " sürdü";
        }
    }

    private Flow() {}

    static Flow blank(LocalDate d) { Flow f = new Flow(); f.day = d; return f; }
}
