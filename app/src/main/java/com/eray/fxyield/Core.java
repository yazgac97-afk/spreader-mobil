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

    /** En yakın iki vade (ör. Aralık ve Ocak); vade dolunca kendiliğinden kayar. */
    static List<Contract> contracts(LocalDate today) {
        LocalDate f = today.withDayOfMonth(1);
        if (today.isAfter(expiry(f.getYear(), f.getMonthValue()))) f = f.plusMonths(1);
        List<Contract> o = new ArrayList<>();
        for (int i = 0; i < 2; i++) o.add(new Contract(f.plusMonths(i)));
        return o;
    }

    static ZonedDateTime now() { return ZonedDateTime.now(IST); }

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

    static final class Alarm {
        String sym;
        int kind; // 0 fiyat alış, 1 fiyat satış, 2 faiz alış, 3 faiz satış
        boolean up;
        double v;
        String hit = "";

        static final String[] KIND = {"Fiyat alış", "Fiyat satış", "Faiz alış", "Faiz satış"};

        int dec() { return kind > 1 ? 2 : sym.equals(SPOT) ? 4 : 3; }

        boolean fires(double now) { return !Double.isNaN(now) && (up ? now >= v - 1e-9 : now <= v + 1e-9); }

        @Override public String toString() {
            return name(sym) + " " + KIND[kind].toLowerCase(new Locale("tr")) + (up ? " ≥ " : " ≤ ") + num(v, dec()) + (kind > 1 ? "%" : "");
        }
    }

    static String name(String sym) {
        if (sym.equals(SPOT)) return SPOT;
        int m = Integer.parseInt(sym.substring(8, 10));
        return AY[m - 1] + " (" + sym.substring(8) + ")";
    }

    private Core() {}
}
