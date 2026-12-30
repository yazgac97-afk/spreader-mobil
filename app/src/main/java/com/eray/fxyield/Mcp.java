package com.eray.fxyield;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/** Matriks MCP istemcisi. */
final class Mcp {
    static class Err extends Exception { Err(String m) { super(m); } }
    static final class Auth extends Err { Auth() { super("Matriks kodu ya da anahtar kabul edilmedi"); } }
    static final class Limit extends Err {
        final long retry;
        Limit(String m, long r) { super(m); retry = r; }
    }

    interface Count { void sent(); }

    private final String url, id, key;
    private final Count count;
    private String sess = "";
    private int n;

    Mcp(String url, String id, String key, Count c) { this.url = url; this.id = id; this.key = key; count = c; }

    private JSONObject rpc(String method, JSONObject params, boolean note) throws Err {
        HttpURLConnection h = null;
        try {
            JSONObject m = new JSONObject().put("jsonrpc", "2.0").put("method", method).put("params", params);
            if (!note) m.put("id", ++n);
            count.sent();
            h = (HttpURLConnection) new URL(url).openConnection();
            h.setConnectTimeout(10_000);
            h.setReadTimeout(12_000);
            h.setRequestMethod("POST");
            h.setDoOutput(true);
            h.setRequestProperty("Content-Type", "application/json");
            h.setRequestProperty("Accept", "application/json, text/event-stream");
            h.setRequestProperty("X-Client-ID", id);
            h.setRequestProperty("X-API-Key", key);
            if (!sess.isEmpty()) h.setRequestProperty("Mcp-Session-Id", sess);
            if (!method.equals("initialize")) h.setRequestProperty("MCP-Protocol-Version", "2025-06-18");
            h.getOutputStream().write(m.toString().getBytes(StandardCharsets.UTF_8));
            int code = h.getResponseCode();
            String s = h.getHeaderField("Mcp-Session-Id");
            if (s != null) sess = s;
            String t = read(code >= 400 ? h.getErrorStream() : h.getInputStream());
            if (code == 401 || code == 403) throw new Auth();
            if (code == 429) {
                long r = Pacer.retryMs(t);
                try { r = Math.max(r, Long.parseLong(String.valueOf(h.getHeaderField("Retry-After")).trim()) * 1000); } catch (NumberFormatException ignored) { }
                throw new Limit(brief(t), r);
            }
            if (code >= 300) throw new Err("Matriks hatası " + code);
            if (note) return null;
            String ct = String.valueOf(h.getContentType());
            for (String x : ct.contains("event-stream") ? events(t) : new String[]{t}) {
                JSONObject o;
                try { o = new JSONObject(x); } catch (JSONException e) { continue; }
                if (o.optInt("id", -1) != n) continue;
                JSONObject e = o.optJSONObject("error");
                if (e != null) throw fail(e.optString("message"));
                JSONObject r = o.optJSONObject("result");
                if (r != null) return r;
            }
            throw new Err("Matriks’ten okunamayan cevap geldi");
        } catch (java.net.UnknownHostException e) {
            throw new Err("İnternete ulaşılamıyor");
        } catch (IOException e) {
            throw new Err("Matriks’e bağlanılamadı");
        } catch (JSONException e) {
            throw new Err("Matriks’ten okunamayan cevap geldi");
        } finally {
            if (h != null) try { InputStream i = h.getErrorStream(); if (i != null) i.close(); } catch (IOException ignored) { }
        }
    }

    private static Err fail(String s) { return Pacer.isLimit(s) ? new Limit(brief(s), Pacer.retryMs(s)) : new Err("Matriks: " + brief(s)); }

    private static String brief(String s) {
        s = s.replaceAll("\\s+", " ").trim();
        return s.length() > 160 ? s.substring(0, 160) : s;
    }

    static String[] events(String t) {
        String[] ev = t.replace("\r\n", "\n").split("\n\n");
        for (int i = 0; i < ev.length; i++) {
            StringBuilder b = new StringBuilder();
            for (String l : ev[i].split("\n")) if (l.startsWith("data:")) b.append(l.startsWith("data: ") ? l.substring(6) : l.substring(5));
            ev[i] = b.toString();
        }
        return ev;
    }

    private static String read(InputStream i) throws IOException {
        if (i == null) return "";
        try (InputStream in = i) {
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            byte[] b = new byte[16384];
            for (int k; (k = in.read(b)) > 0 && o.size() < 8 << 20; ) o.write(b, 0, k);
            return o.toString("UTF-8");
        }
    }

    JSONObject call(String tool, JSONObject args) throws Err {
        try {
            if (n == 0) {
                try {
                    rpc("initialize", new JSONObject().put("protocolVersion", "2025-06-18").put("capabilities", new JSONObject())
                            .put("clientInfo", new JSONObject().put("name", "FX Yield Mobil").put("version", "1")), false);
                    rpc("notifications/initialized", new JSONObject(), true);
                } catch (Err e) {
                    n = 0;
                    throw e;
                }
            }
            JSONObject r = rpc("tools/call", new JSONObject().put("name", tool).put("arguments", args), false);
            StringBuilder b = new StringBuilder();
            JSONArray c = r.optJSONArray("content");
            for (int i = 0; c != null && i < c.length(); i++) {
                JSONObject x = c.optJSONObject(i);
                if (x != null && "text".equals(x.optString("type"))) b.append(x.optString("text"));
            }
            if (r.optBoolean("isError")) throw fail(b.toString());
            return new JSONObject(b.toString());
        } catch (JSONException e) {
            throw new Err("Matriks’ten okunamayan veri geldi");
        }
    }
}
