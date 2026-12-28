# SPREAD Mobil (DEMO)

SPREAD masaüstü uygulamasının Android karşılığı. Galaxy Z Fold'un kapalı ve açık ekranına uyar.

**Bu sürüm DEMO'dur.** Fiyatlar ve emirler telefonda simüle edilir. Hiçbir emir borsaya ya da SPREAD sunucusuna gitmez.

## Kurulum

[Releases](../../releases/latest) sayfasından `SPREAD-Mobil-<sürüm>.apk` dosyasını telefona indirip açın. Her sürüm aynı imzayla gelir, eskisinin üstüne kurulur.

## Ekranlar

Menü, masaüstündeki "Panel ekle" menüsüyle aynı gruplardan oluşur:

| Grup | Paneller |
|---|---|
| PİYASA | Market View, Spread Chart (Faz 4), Ladder |
| İŞLEM | One Click, OMS / Tickets, Stop Orders (Faz 4), Execution Report (Faz 5) |
| POZİSYON | Positions, Account Summary |
| BOT | Index Arb, Bots / Jobs, FRA Bots, RVT Ratios (Faz 5) |
| TANIMLAR | Pair Groups (Faz 5), Pairs, Settle Dates, Index Stocks |

Trader mobilde yoktur.

- **Kapalı ekran** (600 dp'den dar): tek panel açılır. Altta Market, Ladder, OMS, Pozisyon ve Menü bulunur.
- **Açık ekran** (600 dp ve üstü): iki panel yan yana açılır, varsayılan olarak solda Ladder, sağda OMS. Her panelin başlığından panel değiştirilir. ⇄ iki paneli yer değiştirir, ⛶ paneli büyütür.
- **Üst bar:** hesap seçimi (BRC, CCH, MTF, RPL), saat ve bağlantı. Kullanıcı menüsünde 6 tema ve Çıkış vardır. Menüde ayrıca ekran düzeni profilleri bulunur.

### Ladder dokunma kuralları

| Hareket | Sonuç |
|---|---|
| Alışım hücresine dokunmak | O fiyattan alış emri |
| Satışım hücresine dokunmak | O fiyattan satış emri |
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
- Market View'daki B.Yld / A.Yld ve LM / MM hesapları **örnek formüldür**; uygulamanın gerçek formülleriyle değiştirilmelidir.
- Index Stocks bileşenleri ve bölen de **örnek değerlerdir**.

Geliştirme ortamı: Vite + Capacitor 8 (Android).

```
npm ci
npm test
npx vite build && npx cap sync android
cd android && ./gradlew assembleRelease
```

`main` dalına her push'ta GitHub Actions APK'yı derler ve Releases'e koyar. Derleme kayıtları `ci-logs` dalına yazılır.

Not: Uzun vadeli plan Flutter'dır. Bu sürümdeki ekran düzeni ve dokunma kuralları Flutter sürümüne birebir taşınabilir.
