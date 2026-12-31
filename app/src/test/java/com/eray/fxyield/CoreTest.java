package com.eray.fxyield;

import static org.junit.Assert.*;

import org.json.JSONObject;
import org.junit.Before;
import org.junit.Test;

import java.time.LocalDate;
import java.time.ZonedDateTime;
import java.util.Arrays;
import java.util.List;

public class CoreTest {
    static final ZonedDateTime IN = ZonedDateTime.of(2026, 12, 29, 11, 0, 0, 0, Core.IST);

    @Before public void clean() { Market.clear(); }

    @Test public void expiries() { // masaüstü sürümüyle aynı vadeler: 30.12.2026'dan kalan günler
        int[] want = {1, 30, 58, 91, 121, 152, 182, 212, 244, 274, 301, 335, 366, 397, 426, 457};
        for (int i = 0; i < want.length; i++) {
            LocalDate m = LocalDate.of(2026, 12, 1).plusMonths(i);
            assertEquals(m.toString(), want[i], Core.days(LocalDate.of(2026, 12, 30), Core.expiry(m.getYear(), m.getMonthValue())));
        }
    }

    @Test public void contracts() {
        List<Core.Contract> c = Core.contracts(LocalDate.of(2026, 12, 29));
        assertEquals("F_USDTRY1226", c.get(0).sym);
        assertEquals("F_USDTRY0127", c.get(1).sym);
        assertEquals("Aralık", c.get(0).month);
        assertEquals("0127", Core.contracts(LocalDate.of(2027, 1, 1)).get(0).code);
        assertEquals("0227", Core.contracts(LocalDate.of(2027, 1, 30)).get(0).code);
        assertEquals("Ocak (0127)", Core.name("F_USDTRY0127"));
        assertEquals(4, c.size());
        assertEquals("Mart", c.get(3).month);
        assertEquals(1, Core.boards(LocalDate.of(2026, 12, 29)).size());
        c = Core.contracts(LocalDate.of(2026, 12, 31)); // vade günü: biten vade ve sonraki dört vade
        assertEquals(5, c.size());
        assertEquals("Nisan", c.get(4).month);
        assertEquals("0127", Core.boards(LocalDate.of(2026, 12, 31)).get(1).code);
        c = Core.contracts(LocalDate.of(2027, 1, 4));
        assertEquals("Ocak", c.get(0).month);
        assertEquals("Nisan", c.get(3).month);
        assertEquals(1, Core.boards(LocalDate.of(2027, 1, 4)).size());
    }

    @Test public void yields() {
        assertEquals((Math.pow((52.955 - 51.6655) / 51.6655 + 1, 1 / 31.0) - 1) * 365, Core.yield(52.955, 51.6655, 31), 1e-12);
        assertEquals("29.04", Core.num(Core.yield(52.955, 51.6655, 31) * 100, 2));
        assertTrue(Double.isNaN(Core.yield(52, 51, 0)));
        assertTrue(Double.isNaN(Core.yield(0, 51, 5)));
        assertEquals("12,895", Core.points(52.955 - 51.6655));
        assertEquals("0.00", Core.num(-0.001, 2));
    }

    @Test public void parsing() {
        assertEquals(52.95, Core.parse("52,95"), 0);
        assertEquals(28.83, Core.parse("%28.83"), 0);
        assertEquals(1234.5, Core.parse("1.234,5"), 0);
        assertTrue(Double.isNaN(Core.parse("abc")));
        assertArrayEquals(new String[]{"ABCD", "sk_live_x"}, Core.cleanKeys(" sk_live_x ", "\"ABCD\""));
    }

    @Test public void gaps() {
        List<Core.Level> l = Core.withGaps(Arrays.asList(new Core.Level(52.955, 5, 1), new Core.Level(52.952, 7, 1)), -1, 10);
        assertEquals(4, l.size());
        assertEquals(52.954, l.get(1).price, 1e-9);
        assertEquals(0, l.get(1).qty, 0);
        assertEquals(7, l.get(3).qty, 0);
    }

    private static JSONObject snap(double b, double a, double f, double g, int q) throws org.json.JSONException {
        return new JSONObject("{\"data\":[{\"symbol\":\"USDTRY\",\"price\":51.67,\"bid\":" + b + ",\"ask\":" + a + ",\"changePercent\":0.05,\"ceiling\":null},{\"symbol\":\"F_USDTRY0127\",\"price\":52.956,\"bid\":" + f + ",\"ask\":" + g + ",\"quantity\":" + q + ",\"volume\":1000}]}");
    }

    @Test public void market() throws Exception {
        Market.prices(snap(51.6655, 51.6755, 52.955, 52.957, 100), 1000, IN);
        Market.prices(snap(51.6655, 51.6755, 0, 52.957, 130), 4000, IN);
        Market.Quote q = Market.q("F_USDTRY0127");
        assertEquals(52.955, q.bid, 0); // 0 fiyat son bilineni silmez
        assertEquals(1, q.trades.size());
        assertEquals(30, q.trades.get(0).qty, 0);
        Market.depth("F_USDTRY0127", new JSONObject("{\"depth\":{\"asks\":[{\"price\":0,\"quantity\":0,\"orderCount\":0},{\"price\":52.960,\"quantity\":2,\"orderCount\":1},{\"price\":52.958,\"quantity\":4,\"orderCount\":1}],\"bids\":[{\"price\":52.956,\"quantity\":5,\"orderCount\":1}],\"summary\":{\"totalAskQuantity\":6,\"totalBidQuantity\":5}}}"), 5000);
        assertEquals(2, q.asks.size());
        assertEquals(52.958, q.ask, 0);
        assertEquals(((Math.pow(52.956 / 51.6655, 1 / 31.0) - 1) * 36500), Market.value("F_USDTRY0127", 2, 31), 1e-9);
        Market.minutes("F_USDTRY0127", new JSONObject("{\"allBars\":[{\"timestamp\":-120000,\"close\":52.9,\"quantity\":7},{\"timestamp\":3000,\"close\":52.9,\"quantity\":9}]}"));
        assertEquals(2, q.trades.size());
        assertTrue(q.trades.get(0).min);
    }

    @Test public void alarm() {
        Core.Alarm a = new Core.Alarm();
        a.sym = "F_USDTRY0127"; a.up = true; a.v = 52.95;
        assertTrue(a.fires(52.95));
        assertFalse(a.fires(52.949));
        assertFalse(a.fires(Double.NaN));
        a.up = false;
        assertTrue(a.fires(52.94));
        assertEquals("Ocak fiyat alış 52.950 altına inince", a.toString());
    }

    @Test public void pacer() {
        Pacer p = new Pacer();
        long t = 1_000_000, n = 0, end = t + 300_000;
        while (t < end) {
            long w = p.delay(t);
            if (w > 0) { t += w; continue; }
            p.add(t);
            n++;
            t += 50;
        }
        assertTrue("" + n, n >= 120 && n <= 131);
        String s = "RATE_LIMIT_EXCEEDED: Too many requests. Limit is 60/minute. Retry in 60 seconds. (retryAfterSeconds=60)";
        assertTrue(Pacer.isLimit(s));
        assertEquals(60_000, Pacer.retryMs(s));
        assertFalse(Pacer.isLimit("limit parametresi hatalı"));
        p.limited(t, 60_000);
        assertEquals(61_000, p.delay(t));
        assertEquals(18, p.max);
    }

    @Test public void session() {
        assertTrue(Core.open(IN));
        assertFalse(Core.open(IN.withHour(18).withMinute(10)));
        assertFalse(Core.open(IN.withHour(9).withMinute(29)));
        assertEquals(LocalDate.of(2026, 12, 28), Core.tradeDay(IN.withHour(8)));
    }

    @Test public void stream() {
        String[] e = Mcp.events("event: message\r\ndata: {\"id\":1}\r\n\r\n");
        assertEquals("{\"id\":1}", e[0]);
    }
}
