package com.eray.fxyield;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.content.res.Configuration;
import android.media.AudioAttributes;
import android.media.Ringtone;
import android.media.RingtoneManager;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.provider.Settings;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONObject;

import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Veriyi çeken, yüzen pencereyi taşıyan ve alarmları çalan servis. Uygulama kapansa da sürer. */
public class FeedService extends Service {
    static final String FLOAT = "pencere", STOP = "kapat", MUTE = "sustur";
    static volatile FeedService me;
    static volatile boolean visible;          // ana ekran görünüyor
    static volatile String error = "";
    static volatile long limitUntil;
    static volatile int limitHits;
    static volatile String books = "";        // ekranda tahtası açık vadeler
    static final List<Runnable> watchers = new ArrayList<>(); // ana iş parçacığında

    private final Handler main = new Handler(Looper.getMainLooper());
    private Thread loop;
    private volatile boolean dead;
    private final Object bell = new Object();
    private volatile boolean reset;
    FloatWindow win;
    private PowerManager.WakeLock lock;
    private Ringtone ring;
    private String lastNote = "";

    static void start(Context c, String action) {
        Intent i = new Intent(c, FeedService.class).setAction(action);
        try { c.startForegroundService(i); } catch (RuntimeException e) { Log.w("FXYield", "servis", e); }
    }

    /** Anahtar değişti: bekleme sıfırlanır. */
    static void rekey() {
        FeedService s = me;
        if (s == null) return;
        s.reset = true;
        synchronized (s.bell) { s.bell.notifyAll(); }
    }

    static String status() {
        long t = System.currentTimeMillis();
        if (!App.hasKey()) return "Başlamak için buraya dokun ve Matriks anahtarını gir";
        long d = limitUntil - t;
        if (d > 0 && t - Market.at > 10_000) {
            String s = d > 99_000 ? (d + 59_999) / 60_000 + " dk" : (d / 1000 + 1) + " sn";
            return limitHits >= 4 ? "Matriks sorgu hakkı dolu, " + s + " sonra yeniden denenecek" : "Matriks sorgu sınırı doldu, " + s + " sonra devam";
        }
        if (Market.live(t)) return "";
        return error.isEmpty() ? "Matriks’e bağlanılıyor…" : error;
    }

    @Override public void onCreate() {
        super.onCreate();
        App.init(this);
        me = this;
        NotificationManager nm = getSystemService(NotificationManager.class);
        NotificationChannel a = new NotificationChannel("canli", "Canlı fiyat", NotificationManager.IMPORTANCE_LOW);
        a.setShowBadge(false);
        nm.createNotificationChannel(a);
        NotificationChannel b = new NotificationChannel("alarm", "Alarmlar", NotificationManager.IMPORTANCE_HIGH);
        b.setSound(null, null); // sesi servis çalar, böylece susturulabilir
        b.enableVibration(false);
        nm.createNotificationChannel(b);
        lock = getSystemService(PowerManager.class).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "fxyield:alarm");
        lock.setReferenceCounted(false);
        win = new FloatWindow(this);
        loop = new Thread(this::run, "veri");
        loop.start();
    }

    @Override public int onStartCommand(Intent i, int flags, int id) {
        lastNote = "";
        Notification n = note();
        if (Build.VERSION.SDK_INT >= 34) startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        else startForeground(1, n);
        String a = i == null ? "" : String.valueOf(i.getAction());
        switch (a) {
            case FLOAT: win.show(); break;
            case MUTE: mute(); break;
            case STOP:
                mute();
                win.hide();
                App.set("acik", false);
                stopForeground(STOP_FOREGROUND_REMOVE);
                stopSelf();
                return START_NOT_STICKY;
            default:
                if (i == null && App.on("acik", false)) win.show(); // sistem servisi yeniden başlattı
        }
        settle();
        return START_STICKY;
    }

    @Override public IBinder onBind(Intent i) { return null; }

    @Override public void onConfigurationChanged(Configuration c) { super.onConfigurationChanged(c); win.refit(); }

    @Override public void onDestroy() {
        dead = true;
        synchronized (bell) { bell.notifyAll(); }
        win.hide();
        mute();
        if (lock.isHeld()) lock.release();
        if (me == this) me = null;
        super.onDestroy();
    }

    /** Ne ekran, ne pencere, ne de kurulu alarm varsa servis boşuna çalışmasın. */
    void settle() {
        main.removeCallbacks(quit);
        main.postDelayed(quit, 4000);
    }

    private final Runnable quit = () -> {
        if (!visible && !win.shown() && App.activeAlarms() == 0) {
            stopForeground(STOP_FOREGROUND_REMOVE);
            stopSelf();
        }
    };

    // ---- veri döngüsü

    private interface Run { void go(Mcp c) throws Mcp.Err; }

    private static final class Job {
        final String key;
        final long every;
        final Run run;
        Job(String k, long e, Run r) { key = k; every = e; run = r; }
    }

    private List<Job> jobs(boolean screen) {
        ZonedDateTime now = Core.now();
        int m = now.getHour() * 60 + now.getMinute();
        boolean day = Core.biz(now.toLocalDate()) && m >= 9 * 60 + 20 && m <= 18 * 60 + 20;
        long k = day ? 1 : 3;
        List<Core.Contract> cs = Core.contracts(now.toLocalDate()), bs = Core.boards(now.toLocalDate());
        List<Job> o = new ArrayList<>();
        boolean full = visible && screen;
        o.add(new Job("fiyat", (full ? 4000 : screen ? 3000 : 10_000) * k, c -> {
            JSONArray a = new JSONArray().put(Core.SPOT);
            for (Core.Contract x : cs) a.put(x.sym);
            Market.prices(c.call("marketSnapshot", Market.args("action", "price", "symbols", a, "includeDetails", true)), System.currentTimeMillis(), Core.now());
        }));
        boolean flow = App.flowAlarms() || (screen && App.on("iceHaber", true));
        for (Core.Contract x : bs) { // işlem kaydı ve iceberg robotu; tahta açıkken derinlik isteğinin içinde gelir
            boolean see = full && books.contains(x.sym);
            if (see || flow) o.add(new Job("derinlik " + x.sym, (see ? 4000 : 45_000) * k, c -> depth(c, x.sym)));
            if (see || flow) o.add(new Job("dakika " + x.sym, (full ? 180_000 : 300_000) * k, c -> bars(c, x.sym)));
        }
        if (!full) return o; // yüzen pencere ve alarm için fiyatlar yeter, sorgu hakkı boşa gitmesin
        o.add(new Job("ap", 60_000 * k, c -> Market.openInterest(c.call("derivativeAnalysis",
                Market.args("mode", "ranker", "type", "future", "analysisType", "volume", "assetType", "X", "period", "today", "top", 25)))));
        o.add(new Job("grafik", 3_600_000, c -> bars(c, Core.SPOT)));
        return o;
    }

    private static void bars(Mcp c, String sym) throws Mcp.Err {
        ZonedDateTime now = Core.now();
        String d = Core.tradeDay(now).toString();
        JSONObject j = c.call("historicalData", Market.args("symbol", sym, "startDate", d, "endDate", d, "interval", "1min", "rawBars", true, "limit", 1000, "includeStatistics", false, "includeBenchmark", false));
        boolean many;
        synchronized (Market.class) { many = Market.q(sym).many; }
        if (!many || sym.equals(Core.SPOT)) Market.minutes(sym, j);
        if (!sym.equals(Core.SPOT) && d.equals(now.toLocalDate().toString())) Flow.minutes(sym, j, now.toLocalDate(), now.getHour() * 60 + now.getMinute());
    }

    /** Kademeler. Otuz saniyede bir aynı istekle en iyi alış/satışın bütün değişimleri de alınır; ayrı sorgu harcanmaz. */
    private static void depth(Mcp c, String sym) throws Mcp.Err {
        long t = System.currentTimeMillis(), at;
        synchronized (Market.class) { at = Flow.of(sym).at; }
        boolean rec = t - at >= 29_000;
        JSONObject j = c.call("marketDepth", rec ? Market.args("symbol", sym, "action", "all", "includeSnapshots", true) : Market.args("symbol", sym, "action", "depth"));
        Market.depth(sym, j, System.currentTimeMillis());
        if (rec) Flow.quotes(sym, j, System.currentTimeMillis());
    }

    private final java.util.Set<String> iceSeen = new java.util.HashSet<>(); // haber verilmiş icebergler


    private void nap(long ms) {
        synchronized (bell) {
            if (dead || reset) return;
            try { bell.wait(Math.max(1, ms)); } catch (InterruptedException ignored) { }
        }
    }

    private void run() {
        Pacer pc = new Pacer();
        int pace = App.sp.getInt("hiz", Pacer.MAX);
        pc.max = pc.ceil = Math.max(Pacer.MIN, Math.min(Pacer.MAX, pace));
        Map<String, Long> last = new HashMap<>();
        Mcp c = null;
        int fails = 0;
        PowerManager pm = getSystemService(PowerManager.class);
        while (!dead) {
            if (reset) { reset = false; c = null; fails = 0; last.clear(); pc.until = 0; pc.hits = 0; limitUntil = 0; error = ""; }
            boolean screen = pm.isInteractive(), alarms = App.activeAlarms() > 0;
            boolean need = alarms && Core.open(Core.now());
            if (need && !screen) lock.acquire(120_000); // ekran kapalıyken yalnız kurulu alarm için uyanık kal
            else if (lock.isHeld()) lock.release();
            if (!App.hasKey() || (!screen && !alarms) || (!visible && !win.shown() && !alarms)) { nap(1000); continue; }
            long w = pc.delay(System.currentTimeMillis());
            if (w > 0) { nap(Math.min(w, 1000)); continue; }
            Job best = null;
            double r0 = 1;
            for (Job j : jobs(screen)) {
                Long l = last.get(j.key);
                double r = l == null ? 1e9 + (j.key.equals("fiyat") ? 2 : j.key.startsWith("derinlik") ? 1 : 0) : (double) (System.currentTimeMillis() - l) / j.every;
                if (r >= r0) { r0 = r; best = j; }
            }
            if (best == null) { nap(200); continue; }
            if (c == null) c = new Mcp(BuildConfig.MCP_URL, App.id(), App.key(), () -> pc.add(System.currentTimeMillis()));
            last.put(best.key, System.currentTimeMillis());
            try {
                best.run.go(c);
                pc.ok(System.currentTimeMillis());
                limitUntil = 0;
                if (best.key.equals("fiyat")) { fails = 0; error = ""; }
                if (pc.ceil != pace) App.sp.edit().putInt("hiz", pace = pc.ceil).apply();
                check();
            } catch (Mcp.Limit e) {
                pc.limited(System.currentTimeMillis(), e.retry);
                Log.i("FXYield", "sinir: " + e.getMessage() + " hiz " + pc.max);
                last.remove(best.key);
                limitUntil = pc.until;
                limitHits = pc.hits;
                App.sp.edit().putInt("hiz", pace = pc.ceil).apply();
            } catch (Mcp.Auth e) {
                error = e.getMessage();
                c = null;
                tell();
                long end = System.currentTimeMillis() + 60_000;
                while (!dead && !reset && System.currentTimeMillis() < end) nap(1000);
            } catch (Mcp.Err | RuntimeException e) { // beklenmedik cevap uygulamayı kapatmasın
                Log.w("FXYield", best.key, e);
                if (best.key.equals("fiyat")) {
                    if (++fails > 1) error = (e instanceof Mcp.Err ? e.getMessage() : "Matriks’ten beklenmedik cevap geldi") + ", yeniden deneniyor"; // tek seferlik kopma ekrana yazılmaz
                    c = null;
                    tell();
                    nap(Math.min(3000L * fails, 30_000));
                }
            }
            tell();
        }
    }

    private void tell() {
        main.post(() -> {
            for (Runnable r : new ArrayList<>(watchers)) r.run();
            win.redraw();
            Notification n = note();
            if (n != null && !dead) getSystemService(NotificationManager.class).notify(1, n);
        });
    }

    // ---- alarm

    private void check() {
        long t = System.currentTimeMillis();
        ZonedDateTime now = Core.now();
        List<String> l = new ArrayList<>();
        synchronized (Market.class) {
            if (!Market.live(t)) return;
            for (Core.Alarm a : App.alarms) {
                if (!a.active() || (!a.sym.equals(Core.SPOT) && !Core.open(now))) continue; // vadelide yalnız seans içinde
                if (a.flow()) {
                    List<Market.Trade> tr = Market.q(a.sym).trades;
                    String s = a.check(now, Flow.of(a.sym), tr.isEmpty() ? null : tr.get(tr.size() - 1));
                    if (s == null) continue;
                    a.hit = String.format("%02d:%02d:%02d", now.getHour(), now.getMinute(), now.getSecond());
                    l.add(s);
                    continue;
                }
                double v = Market.value(a.sym, a.kind, App.vkg(a.sym));
                if (!a.fires(v)) continue;
                a.hit = String.format("%02d:%02d:%02d", now.getHour(), now.getMinute(), now.getSecond());
                l.add(a + "  (şu an " + Core.num(v, a.dec()) + ")");
            }
            if (Core.open(now) && (App.on("iceHaber", true) || App.on("iceArka", false)))
                for (Core.Contract k : Core.boards(now.toLocalDate())) {
                    Flow f = Flow.of(k.sym);
                    if (t - f.at > 90_000) continue;
                    for (Flow.Ice i : f.ice)
                        if (i.live && i.conf >= 2 && iceSeen.add(k.sym + i.price + i.buy + i.first))
                            l.add(k.month + " " + Core.num(i.price, 3) + ": olası iceberg, " + i.who() + ". " + Core.num(i.clip, 0) + " lot gösteriyor, toplamı en az " + Core.num(i.total, 0));
                }
        }
        if (l.isEmpty()) return;
        App.saveAlarms();
        main.post(() -> ring(l));
    }

    private void ring(List<String> l) {
        // başlıkta ne olduğu, altında günün toplamı; açınca hepsi tam görünür
        String one = l.get(0);
        int cut = one.indexOf(". ");
        String head = l.size() > 1 ? "FX Yield: " + l.size() + " alarm" : cut > 0 ? one.substring(0, cut) : "FX Yield alarmı", body = l.size() > 1 ? String.join("\n", l) : cut > 0 ? one.substring(cut + 2) : one;
        PendingIntent open = PendingIntent.getActivity(this, 2, new Intent(this, MainActivity.class).setFlags(Intent.FLAG_ACTIVITY_NEW_TASK).putExtra("sustur", true), PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        PendingIntent mute = PendingIntent.getService(this, 3, new Intent(this, FeedService.class).setAction(MUTE), PendingIntent.FLAG_IMMUTABLE);
        getSystemService(NotificationManager.class).notify((int) (System.currentTimeMillis() % 100_000) + 10, new Notification.Builder(this, "alarm")
                .setSmallIcon(R.drawable.ic_note).setColor(0xFFFF3B1F).setContentTitle(head).setContentText(body).setStyle(new Notification.BigTextStyle().bigText(body))
                .setGroup("alarm").setCategory(Notification.CATEGORY_ALARM).setVisibility(Notification.VISIBILITY_PUBLIC).setAutoCancel(true).setContentIntent(open).setDeleteIntent(mute)
                .addAction(new Notification.Action.Builder(null, "Sustur", mute).build()).build());
        win.flash(cut > 0 ? one.substring(0, cut) : one);
        mute();
        try {
            ring = RingtoneManager.getRingtone(this, Settings.System.DEFAULT_ALARM_ALERT_URI);
            if (ring != null) {
                ring.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build());
                ring.play();
            }
            getSystemService(Vibrator.class).vibrate(VibrationEffect.createWaveform(new long[]{0, 500, 300, 500, 300, 500}, -1));
        } catch (RuntimeException e) {
            Log.w("FXYield", "ses", e);
        }
        main.removeCallbacks(hush);
        main.postDelayed(hush, 15_000);
        for (Runnable r : new ArrayList<>(watchers)) r.run();
        settle();
    }

    private final Runnable hush = this::mute;

    void mute() {
        if (ring != null) try { ring.stop(); } catch (RuntimeException ignored) { }
        ring = null;
    }

    // ---- bildirim: kapalıyken de faizler görünür

    private Notification note() {
        StringBuilder b = new StringBuilder(), big = new StringBuilder();
        String spot = "—";
        synchronized (Market.class) {
            Market.Quote s = Market.q(Core.SPOT);
            if (s.bid > 0) spot = Core.num(s.bid, 4) + " / " + Core.num(s.ask, 4);
            for (Core.Contract c : Core.contracts(Core.now().toLocalDate())) {
                double x = Market.value(c.sym, 2, App.vkg(c)), y = Market.value(c.sym, 3, App.vkg(c));
                if (b.length() > 0) b.append("   ");
                String l = c.month + " %" + (Double.isNaN(x) ? "—" : Core.num(x, 2)) + " / " + (Double.isNaN(y) ? "—" : Core.num(y, 2));
                b.append(l);
                big.append(big.length() > 0 ? "\n" : "").append(l);
            }
        }
        String t = "USDTRY " + spot, all = t + b;
        if (all.equals(lastNote)) return null;
        PendingIntent open = PendingIntent.getActivity(this, 1, new Intent(this, MainActivity.class).setFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE);
        Notification n = new Notification.Builder(this, "canli").setSmallIcon(R.drawable.ic_note).setColor(0xFF2FAFEC).setContentTitle(t).setContentText(b).setStyle(new Notification.BigTextStyle().bigText(big))
                .setGroup("canli").setOnlyAlertOnce(true).setOngoing(true).setShowWhen(false).setContentIntent(open).setVisibility(Notification.VISIBILITY_PUBLIC)
                .addAction(new Notification.Action.Builder(null, "Pencere", PendingIntent.getService(this, 4, new Intent(this, FeedService.class).setAction(FLOAT), PendingIntent.FLAG_IMMUTABLE)).build())
                .addAction(new Notification.Action.Builder(null, "Kapat", PendingIntent.getService(this, 5, new Intent(this, FeedService.class).setAction(STOP), PendingIntent.FLAG_IMMUTABLE)).build())
                .build();
        lastNote = all;
        return n;
    }

    @Override public void onTaskRemoved(Intent root) { // son uygulamalardan silindi
        visible = false;
        if (App.on("kapaninca", true) && Settings.canDrawOverlays(this)) win.show();
        settle();
    }
}
