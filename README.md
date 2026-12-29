# SPREAD Mobil (DEMO)

SPREAD masaüstü uygulamasının Android karşılığı. Galaxy Z Fold'un kapalı ve açık ekranına uyar.

**Bu sürüm DEMO'dur.** Fiyatlar ve emirler telefonda simüle edilir. Hiçbir emir borsaya ya da SPREAD sunucusuna gitmez.

## Kurulum

[Releases](../../releases/latest) sayfasından `SPREAD-Mobil-<sürüm>.apk` dosyasını telefona indirip açın. Her sürüm aynı imzayla gelir, eskisinin üstüne kurulur.

## Ekranlar

Uygulamada dört ekran var:

| Ekran | Ne için |
|---|---|
| **Ladder** | Kademeleri görmek ve emir iletmek |
| **Derinlik** | Matriks tarzı tahta: canlı 10 kademe, detay bilgileri, gerçekleşen işlemler |
| **OMS** | BİST Emirleri ve Tickets ile emirleri takip etmek |
| **Pozisyonlar** | FX vadeli pozisyonları (USDTRY, EURTRY): net, ortalama, son fiyat, açık ve gerçekleşmiş K/Z |

- **Kapalı ekran** (600 dp'den dar): tek ekran açılır, altta Ladder, Derinlik, OMS ve Pozisyon sekmeleri bulunur.
- **Açık ekran** (600 dp ve üstü): solda Ladder; sağda üstte OMS, altta Pozisyonlar (Ayarlar > Açık ekranda sağı böl). ⇄ iki paneli yer değiştirir, ⛶ paneli büyütür.
- **Hesap:** uygulama yalnızca **MRS** hesabı için çalışır; üst barda MRS, saat ve bağlantı durumu görünür. Kullanıcı menüsünde Ayarlar (titreşim, gerçekleşme bildirimi, ekran açık kalsın, sıkı satırlar, toplu iptal onayı, sağı böl), 7 tema (TT Dark, Gece, Siyah, Grafit, Beyaz, TT Klasik, Yüksek kontrast) ve Çıkış bulunur.
- Pozisyonlar ekranında bir satıra dokunulunca o kontratın Ladder'ı açılır.

### Ladder dokunma kuralları

| Hareket | Sonuç |
|---|---|
| Alışım hücresine dokunmak | O fiyattan alış emri |
| Satışım hücresine dokunmak | O fiyattan satış emri |
| Alış / Satış (derinlik) hücrelerine dokunmak | Emir gitmez |
| Fiyata dokunmak | Hızlı emir menüsü (AL / SAT, miktar − / +) |
| Kendi emrini basılı tutup sürüklemek | Emri başka kademeye taşır, onay sorulmaz |
| Kendi emrine dokunmak | ▲ / ▼ bir kademe taşıma ya da İptal |

Onaysız kapalıysa hücreye dokununca onay sorulur. Açıksa emir onaysız gider.

### OMS

BİST Emirleri sekmesi 28.12 görünümünü kullanır:
- Durum etiketleri: Yeni mavi, Kısmi sarı, Gerçekleşti yeşil, İptal gri.
- Gerç. kolonunda dolum çubuğu, Kalan kalın.
- B/S renkli kutular; biten emirler soluk.

Dar ekranda liste görünümü açılır: satırı sola kaydırınca Düzelt ve İptal çıkar. "Tablo" düğmesi bütün kolonları gösterir.

## Yazılımcı için: gerçek bağlantı

- Ekranlar yalnızca `src/api.js` içindeki `api` nesnesini kullanır. Şu an bu nesne `src/sim.js` simülatörüne bağlı.
- Gerçek bağlantı için aynı fonksiyon adları ve veri biçimleri korunarak `api`, SPREAD sunucusuna bağlanır. Fiyatlar kademe numarasıyla taşınır: `fiyat = idx × tick`.
- `api.live = true` yapılınca DEMO etiketleri kalkar.
- Giriş ekranı (`login()`, `src/main.js`) şu an yalnızca demoya girer; gerçek kullanıcı adı ve şifre burada bağlanır.
- Tickets'taki Cur.Spd şu an örnek bir takvim spread formülüyle hesaplanıyor; uygulamanın gerçek değeriyle değiştirilmeli.

Geliştirme ortamı: Vite + Capacitor 8 (Android).

```
npm ci
npm test
npx vite build && npx cap sync android
cd android && ./gradlew assembleRelease
```

`main` dalına her push'ta GitHub Actions APK'yı derler ve Releases'e koyar. Derleme kayıtları `ci-logs` dalına yazılır.

Not: Uzun vadeli plan Flutter'dır. Bu sürümdeki ekran düzeni ve dokunma kuralları Flutter sürümüne birebir taşınabilir.
