package com.eray.fxyield;

import java.util.ArrayDeque;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Sorguları dakikaya yayar; Matriks sınırına çarpınca yavaşlar, sonra kendini usulca toparlar. */
final class Pacer {
    static final int MAX = 26, MIN = 8; // hesap sınırı dakikada 60; masaüstü 30 kullanır, ikisi birlikte açıkken de sınır dolmasın
    int max = MAX, ceil = MAX, hits;
    long until;
    private long grew, tried;
    private final ArrayDeque<Long> sent = new ArrayDeque<>();

    synchronized long delay(long t) {
        if (t < until) return until - t;
        while (!sent.isEmpty() && t - sent.peekFirst() >= 60_000) sent.pollFirst();
        if (sent.isEmpty()) return 0;
        if (sent.size() >= max) return 60_000 - (t - sent.peekFirst());
        return Math.max(0, 60_000 / max - (t - sent.peekLast()));
    }

    synchronized void add(long t) { sent.addLast(t); }

    synchronized void ok(long t) {
        hits = 0;
        if (ceil < MAX && t - tried > 900_000) { ceil = Math.min(ceil + 3, MAX); tried = t; }
        if (max < ceil && t - grew > 60_000) { max = Math.min(max + 2, ceil); grew = t; }
    }

    synchronized void limited(long t, long retryMs) {
        hits++;
        ceil = Math.max(MIN, max * 8 / 10);
        max = Math.max(MIN, max * 7 / 10);
        grew = tried = t;
        long[] w = {45_000, 60_000, 120_000, 300_000};
        until = t + (retryMs > 0 ? Math.min(retryMs + 1000, 3_600_000) : w[Math.min(hits - 1, 3)]);
    }

    static boolean isLimit(String s) {
        s = s.toLowerCase(java.util.Locale.ROOT);
        for (String k : new String[]{"rate limit", "rate_limit", "too many", "istek limit", "istek sınır", "sorgu limit", "limit aş", "limiti aş", "limit exceeded", "quota", "kota"})
            if (s.contains(k)) return true;
        return false;
    }

    private static final Pattern RE = Pattern.compile("(?i)retryAfterSeconds\\D{0,3}(\\d+)|retry in (\\d+) sec");

    static long retryMs(String s) {
        Matcher m = RE.matcher(s);
        return m.find() ? Long.parseLong(m.group(1) != null ? m.group(1) : m.group(2)) * 1000 : 0;
    }
}
