package com.eray.fxyield;

import static org.junit.Assert.*;

import org.junit.Test;

import java.io.BufferedReader;
import java.io.File;
import java.io.InputStreamReader;
import java.time.LocalDate;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** 29.12.2026 gerçek kaydıyla, masaüstü sürümünün verdiği sonuçlarla aynı olmalı. */
public class FlowTest {
    private static List<double[]> nums(String n) throws Exception {
        org.junit.Assume.assumeNotNull(FlowTest.class.getResource("/" + n + ".csv")); // kayıt depoda yok, yalnız yerelde denenir
        List<double[]> o = new ArrayList<>();
        try (BufferedReader r = new BufferedReader(new InputStreamReader(FlowTest.class.getResourceAsStream("/" + n + ".csv")))) {
            for (String s; (s = r.readLine()) != null; ) {
                String[] a = s.split(",");
                double[] x = new double[a.length];
                for (int i = 0; i < a.length; i++) x[i] = Double.parseDouble(a[i]);
                o.add(x);
            }
        }
        return o;
    }

    private static Flow real(String n) throws Exception {
        Flow f = Flow.blank(LocalDate.of(2026, 12, 29));
        f.add(nums(n));
        for (double[] r : nums(n + "_dk")) f.bars.put((int) r[0], new Flow.Bar(r[1], r[2], r[3], r[4]));
        f.upTo = 12 * 60 + 6;
        f.calc();
        return f;
    }

    @Test public void realIceberg() throws Exception {
        Flow f = real("0127"), g = real("1226");
        assertEquals(1, f.ice.size());
        Flow.Ice i = f.ice.get(0);
        assertEquals("52.943 true 1000.0 5 5570.0 3 false", i.price + " " + i.buy + " " + i.clip + " " + i.refills() + " " + i.total + " " + i.conf + " " + i.live);
        assertEquals("Tahtada 1,000 lotluk görünüyordu, aslında en az 5,570 lotluktu.", i.say()[2]);
        assertEquals(1, g.ice.size());
        i = g.ice.get(0);
        assertEquals("51.708 false 2975.0 1", i.price + " " + i.buy + " " + i.total + " " + i.conf);
        for (Flow x : new Flow[]{f, g}) { // hiçbir lot kaybolmaz
            double a = 0, b = 0;
            for (Flow.Fill v : x.fills) if ((int) (v.ms / 60000) < x.upTo) a += v.qty;
            for (Map.Entry<Integer, Flow.Bar> e : x.bars.entrySet()) if (e.getKey() < x.upTo) b += e.getValue().qty;
            assertEquals(b, a, 1);
        }
        System.out.println("52.943 " + Flow.text(f.at(52.943)) + " | 51.708 " + Flow.text(g.at(51.708)));
    }

    @Test public void levelAccuracy() throws Exception {
        Flow f = Flow.blank(LocalDate.of(2026, 12, 29));
        f.add(nums("0327"));
        f.upTo = 1440;
        Map<Integer, double[]> b = new HashMap<>();
        Map<Long, Double> want = new HashMap<>();
        double tot = 0, ok = 0;
        for (double[] r : nums("0327_islem")) {
            double[] x = b.computeIfAbsent((int) (r[0] / 60000), k -> new double[]{r[1], r[1], 0, 0});
            x[0] = Math.min(x[0], r[1]); x[1] = Math.max(x[1], r[1]); x[2] += r[1] * r[2]; x[3] += r[2];
            want.merge(Flow.key(r[1]), r[2], Double::sum);
            tot += r[2];
        }
        for (Map.Entry<Integer, double[]> e : b.entrySet()) { double[] x = e.getValue(); f.bars.put(e.getKey(), new Flow.Bar(x[0], x[1], x[2] / x[3], x[3])); }
        f.calc();
        for (Map.Entry<Long, Double> e : want.entrySet()) ok += Math.min(e.getValue(), f.at(e.getKey() / 1000.0).sum());
        System.out.println("doğru kademe " + ok + " / " + tot);
        assertTrue(ok / tot >= 0.9);
    }

    @Test public void mergeAndGap() {
        Flow f = Flow.blank(LocalDate.now());
        f.add(List.of(q(1, 5, 1), q(2, 5, 2), q(2, 5, 3)));
        assertEquals(2, f.add(List.of(q(2, 5, 2), q(2, 5, 3), q(2, 5, 4), q(3, 5, 1))));
        assertEquals(5, f.rec.size());
        f.add(List.of(q(9, 5, 1)));
        assertEquals(7, f.rec.size());
        assertEquals(0, f.rec.get(5)[1], 0);
    }

    private static double[] q(double ms, double p, double n) { return new double[]{ms, p, n, p + 1, 10}; }

    @Test public void notIceberg() {
        List<double[]> load = new ArrayList<>(), flick = new ArrayList<>(), mm = new ArrayList<>();
        for (int i = 0; i < 8; i++) load.add(q(i * 100, 50, 900 * (i + 1)));
        for (int i = 0; i < 20; i++) { flick.add(q(i * 1000, 50, i % 2 == 0 ? 1000 : 5)); mm.add(q(i * 1000, 50, i % 2 == 0 ? 40 : 5)); }
        List<Flow.Fill> few = Collections.singletonList(new Flow.Fill(5000, 50, 100, Flow.SELL));
        for (List<double[]> r : List.of(load, flick, mm)) assertEquals(0, Flow.Ice.find(r, few).size());
        List<Flow.Ice> o = Flow.Ice.find(flick, Collections.singletonList(new Flow.Fill(5000, 50, 9950, Flow.SELL)));
        assertEquals(1, o.size());
        assertTrue(o.get(0).conf == 3 && o.get(0).live);
    }

    private static void fill(Flow f, double ms, double p, double q, int s) { Flow.Fill x = new Flow.Fill(ms, p, q, s); f.fills.add(x); f.addLvl(x); }

    @Test public void flowAlarms() {
        ZonedDateTime t = ZonedDateTime.of(2026, 12, 29, 12, 0, 0, 0, Core.IST);
        double m = Flow.ms(t);
        Flow f = Flow.blank(t.toLocalDate());
        fill(f, m - 9000, 52.943, 700, Flow.SELL);
        Core.Alarm a = new Core.Alarm(), b = new Core.Alarm();
        a.sym = b.sym = "F_USDTRY0127"; a.v = b.v = 52.943; a.kind = Core.PRINT; a.lot = 100; b.kind = Core.KEEP; b.lot = 1000;
        a.start(t, f); b.start(t, f);
        assertNull(a.check(t, f, null)); // kurulmadan önceki işlem sayılmaz
        fill(f, m + 1000, 52.943, 50, Flow.SELL);
        assertNull(a.check(t.plusSeconds(2), f, null)); // en az lotun altında
        fill(f, m + 3000, 52.943, 800, Flow.SELL);
        assertEquals("Ocak 52.943’ten 800 lot geçti. Bugün toplam 1,550 lot: satış 1,550, alış 0", a.check(t.plusSeconds(4), f, null));
        assertNull(b.check(t.plusSeconds(4), f, null));
        fill(f, m + 5000, 52.943, 200, Flow.SELL);
        fill(f, m + 5000, 52.943, 40, Flow.BUY);
        assertEquals("Ocak 52.943’ten satış sürüyor. Bugün toplam 1,790 lot: satış 1,750, alış 40", b.check(t.plusSeconds(6), f, null));
        assertNull(b.check(t.plusSeconds(6), f, null));
        assertEquals("Ocak 52.943’ten her 1,000 lot satışta", b.toString());
        a.rep = true;
        assertEquals("Ocak 52.943’ten en az 100 lot geçince, her seferinde", a.toString());
        a.lot = 0; a.v = 52.93;
        assertEquals("Ocak 52.930’dan işlem geçince, her seferinde", a.toString());
    }

    @Test public void survivesRestart() throws Exception {
        File d = java.nio.file.Files.createTempDirectory("fx").toFile();
        Flow.dir = d;
        Flow.clear();
        String s = "F_USDTRY0127";
        org.json.JSONObject j = new org.json.JSONObject("{\"bestBidOffer\":{\"snapshots\":[{\"timestamp\":1000.5,\"bid\":{\"price\":52.9,\"size\":10},\"ask\":{\"price\":52.91,\"size\":4}},{\"timestamp\":2000,\"bid\":{\"price\":52.9,\"size\":7},\"ask\":{\"price\":52.91,\"size\":4}}]}}");
        Flow.quotes(s, j, 1);
        Flow.quotes(s, j, 2);
        Flow.clear();
        assertEquals(2, Flow.of(s).rec.size());
        assertEquals(1000.5, Flow.of(s).rec.get(0)[0], 0);
        assertEquals(1, d.listFiles().length);
        Flow.clear();
        Flow.dir = null;
    }
}
