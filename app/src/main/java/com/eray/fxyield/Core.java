package com.eray.fxyield;

import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Takvim, vade ve faiz hesabı. Masaüstü FX Yield ile aynı kurallar. */
final class Core {
    static final String SPOT = "USDTRY";
    static final ZoneId IST = ZoneId.of("Europe/Istanbul");

    /** Dini bayramlar ve yarım günler: Borsa İstanbul 2027 tatil duyurusu (22.12.2026, sayı 54724). */
    static final Set<String> MOVING = Set.of("2027-03-09", "2027-03-10", "2027-03-11", "2027-05-16", "2027-05-17", "2027-05-18");
    static final Set<String> FIXED = Set.of("01-01", "04-23", "05-01", "05-19", "07-15", "08-30", "10-29");
    static final Set<String> HALF = Set.of("2027-03-08");
    static final String[] AY = {"Ocak", "Şubat", "Mart", "Nisan", "Mayıs", "Haziran", "Temmuz", "Ağustos", "Eylül", "Ekim", "Kasım", "Aralık"};
    static final String[] GUN = {"Pzt", "Sal", "Çar", "Per", "Cum", "Cmt", "Paz"};

    static final class Contract {
        final String sym, code, month;
        final LocalDate exp;

        Contract(LocalDate first) {
            code = String.format(Locale.US, "%02d%02d", first.getMonthValue(), first.getYear() % 100);
            sym = "F_USDTRY" + code;
            month = AY[first.getMonthValue() - 1];
            exp = expiry(first.getYear(), first.getMonthValue());
        }
    }

    static boolean holiday(LocalDate d) { return FIXED.contains(d.toString().substring(5)) || MOVING.contains(d.toString()); }

    static boolean half(LocalDate d) { return d.toString().endsWith("-10-28") || HALF.contains(d.toString()); }

    static boolean biz(LocalDate d) { return d.getDayOfWeek() != DayOfWeek.SATURDAY && d.getDayOfWeek() != DayOfWeek.SUNDAY && !holiday(d); }

    /** Ayın son iş günü; yarım günse bir önceki iş günü. */
    static LocalDate expiry(int y, int m) {
        LocalDate t = LocalDate.of(y, m, 1).plusMonths(1).minusDays(1);
        while (!biz(t) || half(t)) t = t.minusDays(1);
        return t;
    }

    /** Fiyatı ve faizi izlenen vadeler: en yakın dört vade; vade gününde bir fazla. Dolan vade kendiliğinden düşer. */
    static List<Contract> contracts(LocalDate today) {
        LocalDate f = today.withDayOfMonth(1), e = expiry(f.getYear(), f.getMonthValue());
        if (today.isAfter(e)) f = f.plusMonths(1);
        List<Contract> o = new ArrayList<>();
        for (int i = 0; i < (today.equals(e) ? 5 : 4); i++) o.add(new Contract(f.plusMonths(i)));
        return o;
    }

    /** Tahtası, işlem kaydı ve iceberg robotu olan vadeler: en yakın vade; vade gününde bir sonraki de. */
    static List<Contract> boards(LocalDate today) {
        List<Contract> c = contracts(today);
        return c.subList(0, today.equals(c.get(0).exp) ? 2 : 1);
    }

    static boolean board(String sym) {
        for (Contract c : boards(now().toLocalDate())) if (c.sym.equals(sym)) return true;
        return false;
    }

    static int shift; // gün; yalnız sanal telefon denemesinde değişir

    static ZonedDateTime now() { return ZonedDateTime.now(IST).plusDays(shift); }

    static boolean open(ZonedDateTime t) {
        LocalDate d = t.toLocalDate();
        if (!biz(d)) return false;
        int m = t.getHour() * 60 + t.getMinute();
        return m >= 9 * 60 + 30 && m < (half(d) ? 12 * 60 + 40 : 18 * 60 + 10);
    }

    static LocalDate tradeDay(ZonedDateTime t) {
        LocalDate d = t.toLocalDate();
        if (!biz(d) || t.getHour() * 60 + t.getMinute() < 9 * 60 + 30) {
            do d = d.minusDays(1); while (!biz(d));
        }
        return d;
    }

    static int days(LocalDate a, LocalDate b) { return (int) ChronoUnit.DAYS.between(a, b); }

    /** ((baz/spot+1)^(1/vkg)-1)*365; hesaplanamıyorsa NaN. */
    static double yield(double fut, double spot, int vkg) {
        if (!(fut > 0) || !(spot > 0) || vkg <= 0) return Double.NaN;
        return (Math.pow((fut - spot) / spot + 1, 1.0 / vkg) - 1) * 365;
    }

    private static final DecimalFormat[] DF = new DecimalFormat[6];

    static synchronized String num(double v, int dec) {
        if (DF[dec] == null) {
            DF[dec] = new DecimalFormat("#,##0" + (dec > 0 ? "." + "000000".substring(0, dec) : ""), DecimalFormatSymbols.getInstance(Locale.US));
            DF[dec].setRoundingMode(RoundingMode.HALF_EVEN);
        }
        String s = DF[dec].format(v);
        return s.startsWith("-") && s.replaceAll("[-0.,]", "").isEmpty() ? s.substring(1) : s;
    }

    static String pct(double v) { return (v > 0 ? "+" : "") + num(v, 2) + "%"; }

    static String points(double basis) { return num(Math.round(basis * 1e4), 0); }

    /** "52,95", "52.95" ve "%29,5" yazılışlarını kabul eder; olmazsa NaN. */
    static double parse(String s) {
        s = s.replace("%", "").replace(" ", "").replace("\u00a0", "");
        if (s.contains(",") && s.contains(".")) s = s.lastIndexOf(',') > s.lastIndexOf('.') ? s.replace(".", "") : s.replace(",", "");
        try {
            double v = Double.parseDouble(s.replace(',', '.'));
            return v > 0 && v < 1e6 ? v : Double.NaN;
        } catch (NumberFormatException e) {
            return Double.NaN;
        }
    }

    /** Kutular ters doldurulduysa düzeltir, kopyalarken gelen boşluk ve tırnakları atar. */
    static String[] cleanKeys(String id, String key) {
        id = id.replaceAll("[\\s\"'`]", "");
        key = key.replaceAll("[\\s\"'`]", "");
        return id.startsWith("sk_live_") && !key.startsWith("sk_live_") ? new String[]{key, id} : new String[]{id, key};
    }

    static final class Level {
        final double price, qty;
        final int n;
        long chg; // miktarı en son ne zaman değişti

        Level(double p, double q, int n) { price = p; qty = q; this.n = n; }
    }

    /** En iyi fiyattan başlayıp her 0.001 adımı yazar; emir olmayan kademenin miktarı 0'dır. */
    static List<Level> withGaps(List<Level> l, int dir, int n) {
        if (l.isEmpty()) return l;
        List<Level> o = new ArrayList<>();
        int k = 0;
        for (int i = 0; o.size() < n && k < l.size(); i++) {
            double p = Math.round((l.get(0).price + dir * i * 0.001) * 1e3) / 1e3;
            if (dir * (p - l.get(k).price) >= -1e-7) o.add(l.get(k++));
            else o.add(new Level(p, 0, 0));
        }
        return o;
    }

    static final int PRINT = 4, KEEP = 5;

    static final class Alarm {
        String sym;
        int kind; // 0 fiyat alış, 1 fiyat satış, 2 faiz alış, 3 faiz satış, 4 bu fiyattan işlem, 5 bu fiyattan sürerse
        boolean up;
        double v;
        String hit = "";
        double lot;        // 4: en az lot, 5: kaç lotta bir
        boolean buy, rep;  // 5: alış sürerse; 4: her seferinde
        double base, seen; // 5: son haberdeki toplam; 4: son bakılan işlemin saati (ms)
        String day = "";   // base ve seen'in günü

        static final String[] KIND = {"Fiyat alış", "Fiyat satış", "Faiz alış", "Faiz satış"};

        boolean flow() { return kind >= PRINT; }

        /** Bekleyen alarm: henüz çalmadı ya da her seferinde çalıyor. */
        boolean active() { return hit.isEmpty() || kind == KEEP || kind == PRINT && rep; }

        int dec() { return kind == 2 || kind == 3 ? 2 : sym.equals(SPOT) ? 4 : 3; }

        boolean fires(double now) { return !Double.isNaN(now) && (up ? now >= v - 1e-9 : now <= v + 1e-9); }

        String act() { return buy ? "alış" : "satış"; }

        private int side() { return buy ? Flow.BUY : Flow.SELL; }

        /** Kurulduğu andan sonrasına bakar. */
        void start(ZonedDateTime t, Flow f) {
            day = t.toLocalDate().toString();
            seen = Flow.ms(t);
            base = f.at(v).v[side()];
        }

        /** İşlem ve kademe alarmı; çalacaksa metni, yoksa null. last: ayrıntı gelmeden görülen son işlem. */
        String check(ZonedDateTime t, Flow f, Market.Trade last) {
            if (!day.equals(t.toLocalDate().toString())) { day = t.toLocalDate().toString(); seen = base = 0; } // yeni gün baştan sayılır
            String p = ay(sym) + " " + dan(num(v, 3)) + " ";
            Flow.Row r = f.at(v);
            if (kind == KEEP) {
                double s = r.v[side()];
                if (lot < 1 || s - base < lot) return null;
                base += Math.floor((s - base) / lot) * lot;
                return p + act() + " sürüyor. Bugün " + Flow.text(r);
            }
            if (!hit.isEmpty() && Flow.ms(t) - seen < 15_000) return null; // her seferinde çalan alarm üst üste ötmesin
            double best = 0;
            for (Flow.Fill x : f.fills) if (x.ms > seen && Math.abs(x.price - v) < 1e-9 && x.qty >= Math.max(1, lot)) best = Math.max(best, x.qty);
            if (best == 0 && lot <= 1 && last != null && !last.min && Math.abs(last.price - v) < 1e-9 && Market.time(last.at).toLocalDate().equals(t.toLocalDate()) && Flow.ms(Market.time(last.at)) > seen) best = last.qty;
            if (best == 0) return null;
            seen = Flow.ms(t);
            return p + num(best, 0) + " lot geçti. Bugün " + Flow.text(r);
        }

        @Override public String toString() {
            String p = num(v, dec()), n = ay(sym) + " ";
            if (kind == PRINT) return n + dan(p) + (lot > 0 ? " en az " + num(lot, 0) + " lot" : " işlem") + " geçince" + (rep ? ", her seferinde" : "");
            if (kind == KEEP) return n + dan(p) + " her " + num(lot, 0) + " lot " + act() + "ta";
            return n + KIND[kind].toLowerCase(new Locale("tr")) + " " + p + (kind > 1 ? "%" : "") + (up ? " üstüne çıkınca" : " altına inince");
        }
    }

    static String ay(String sym) { return sym.equals(SPOT) ? SPOT : AY[Integer.parseInt(sym.substring(8, 10)) - 1]; }

    /** Rakamla yazılan fiyata gelen ek, son okunan sayıya göre: 52.930'dan, 52.943'ten. */
    static String dan(String v) {
        String d = v.substring(Math.max(0, v.length() - 3));
        int a = d.charAt(0) - '0', b = d.charAt(1) - '0', c = d.charAt(2) - '0';
        String s = c != 0 ? new String[]{"", "den", "den", "ten", "ten", "ten", "dan", "den", "den", "dan"}[c]
                : b != 0 ? new String[]{"", "dan", "den", "dan", "tan", "den", "tan", "ten", "den", "dan"}[b] : a != 0 ? "den" : "dan";
        return v + "’" + s;
    }

    static String name(String sym) {
        if (sym.equals(SPOT)) return SPOT;
        int m = Integer.parseInt(sym.substring(8, 10));
        return AY[m - 1] + " (" + sym.substring(8) + ")";
    }

    private Core() {}
}
