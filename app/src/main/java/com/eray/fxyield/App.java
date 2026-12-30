package com.eray.fxyield;

import android.app.Application;
import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/** Ayarlar. API anahtarı Android Keystore ile şifreli durur, yedeklere girmez. */
public class App extends Application {
    static SharedPreferences sp;
    static final List<Core.Alarm> alarms = new ArrayList<>(); // Market.class kilidiyle

    @Override public void onCreate() {
        super.onCreate();
        init(this);
    }

    static void init(Context c) {
        if (sp != null) return;
        sp = c.getSharedPreferences("ayar", MODE_PRIVATE);
        Flow.dir = new java.io.File(c.getFilesDir(), "kayit");
        try {
            JSONArray a = new JSONArray(sp.getString("alarm", "[]"));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                Core.Alarm x = new Core.Alarm();
                x.sym = o.getString("s");
                x.kind = o.getInt("k");
                x.up = o.getBoolean("u");
                x.v = o.getDouble("v");
                x.hit = o.optString("h");
                x.lot = o.optDouble("l", 0);
                x.buy = o.optBoolean("b");
                x.rep = o.optBoolean("r");
                x.base = o.optDouble("t", 0);
                x.seen = o.optDouble("n", 0);
                x.day = o.optString("d");
                alarms.add(x);
            }
        } catch (JSONException ignored) { }
    }

    static void saveAlarms() {
        JSONArray a = new JSONArray();
        synchronized (Market.class) {
            for (Core.Alarm x : alarms) a.put(Market.args("s", x.sym, "k", x.kind, "u", x.up, "v", x.v, "h", x.hit, "l", x.lot, "b", x.buy, "r", x.rep, "t", x.base, "n", x.seen, "d", x.day));
        }
        sp.edit().putString("alarm", a.toString()).apply();
    }

    static int activeAlarms() {
        synchronized (Market.class) {
            int n = 0;
            List<Core.Contract> cs = Core.contracts(Core.now().toLocalDate());
            for (Core.Alarm x : alarms) // vadesi dolan kontratın alarmı servisi boşuna açık tutmasın
                if (x.active() && (x.sym.equals(Core.SPOT) || x.sym.equals(cs.get(0).sym) || x.sym.equals(cs.get(1).sym))) n++;
            return n + (on("iceArka", false) ? 1 : 0);
        }
    }

    /** İşlem kaydı uygulama kapalıyken de gerekiyor mu? */
    static boolean flowAlarms() {
        synchronized (Market.class) {
            for (Core.Alarm x : alarms) if (x.flow() && x.active()) return true;
            return on("iceArka", false);
        }
    }

    static boolean on(String k, boolean def) { return sp.getBoolean(k, def); }

    static void set(String k, boolean v) { sp.edit().putBoolean(k, v).apply(); }

    // ---- T0 / T1: elle seçilmezse bugün ve vade sonu

    static LocalDate t0(Core.Contract c) {
        LocalDate d = Core.now().toLocalDate();
        LocalDate t = date("t0" + c.sym);
        return t != null && !t.isBefore(d) ? t : d; // geçmişte kalan T0 bugüne döner
    }

    static LocalDate t1(Core.Contract c) {
        LocalDate t = date("t1" + c.sym);
        return t != null ? t : c.exp;
    }

    static boolean manual(Core.Contract c) { return !t1(c).equals(c.exp) || !t0(c).equals(Core.now().toLocalDate()); }

    static int vkg(Core.Contract c) { return Core.days(t0(c), t1(c)); }

    static int vkg(String sym) {
        for (Core.Contract c : Core.contracts(Core.now().toLocalDate())) if (c.sym.equals(sym)) return vkg(c);
        return 0;
    }

    private static LocalDate date(String k) {
        try {
            String s = sp.getString(k, "");
            return s.isEmpty() ? null : LocalDate.parse(s);
        } catch (RuntimeException e) {
            return null;
        }
    }

    // ---- anahtar

    static String id() { return sp.getString("mid", ""); }

    static boolean hasKey() { return !id().isEmpty() && !sp.getString("mkey", "").isEmpty(); }

    private static SecretKey secret() throws Exception {
        KeyStore k = KeyStore.getInstance("AndroidKeyStore");
        k.load(null);
        SecretKey s = (SecretKey) k.getKey("fxyield", null);
        if (s != null) return s;
        KeyGenerator g = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
        g.init(new KeyGenParameterSpec.Builder("fxyield", KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build());
        return g.generateKey();
    }

    static boolean saveKey(String id, String key) {
        try {
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.ENCRYPT_MODE, secret());
            byte[] iv = c.getIV(), e = c.doFinal(key.getBytes(StandardCharsets.UTF_8)), o = Arrays.copyOf(iv, iv.length + e.length);
            System.arraycopy(e, 0, o, iv.length, e.length);
            sp.edit().putString("mid", id).putString("mkey", Base64.encodeToString(o, Base64.NO_WRAP)).putInt("ivn", iv.length).apply();
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    static String key() {
        try {
            byte[] b = Base64.decode(sp.getString("mkey", ""), Base64.NO_WRAP);
            int n = sp.getInt("ivn", 12);
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.DECRYPT_MODE, secret(), new GCMParameterSpec(128, b, 0, n));
            return new String(c.doFinal(b, n, b.length - n), StandardCharsets.UTF_8);
        } catch (Exception e) {
            return "";
        }
    }
}
