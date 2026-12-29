# SPREAD Mobil — yazılımcı için teslim notu

Sürüm: **1.3.1** (DEMO). Hesap: yalnızca **MRS**.

## 1. Ne var, ne yok

Uygulamada dört ekran var:

| Ekran | Dosya | İş |
|---|---|---|
| Ladder | `src/panels/ladder.js` | Kademeleri göstermek, emir göndermek, emir taşımak, iptal |
| Derinlik | `src/panels/depth.js` | Matriks tarzı tahta: detay bilgileri, alış/satış baskısı, 10 kademe derinlik ve toplamlar, gerçekleşen işlemler |
| OMS | `src/panels/oms.js` | BİST Emirleri ve Tickets sekmeleri |
| Pozisyonlar | `src/panels/positions.js` | FX vadeli pozisyonlar (USDTRY, EURTRY) |

Trader, Market View, One Click ve bot ekranları bilerek konmadı.

Şu an bütün veri `src/sim.js` içindeki **simülatörden** geliyor. Uygulama hiçbir sunucuya bağlanmıyor ve hiçbir emir göndermiyor.

**Yapılacak iş:** `src/api.js` içindeki `api` nesnesini gerçek SPREAD sunucusuna bağlamak. Ekranlar başka hiçbir yere dokunmuyor.

## 2. Dosyalar

```
src/main.js            iskelet: giriş ekranı, üst bar, kapalı/açık ekran düzeni, alt menü, Android geri tuşu
src/api.js             ekranların kullandığı TEK arayüz  ← gerçek bağlantı buraya
src/sim.js             DEMO simülatör (gerçek bağlantıdan sonra silinebilir)
src/ui.js              ortak yardımcılar (sayı biçimi 1,234.50, alt sayfa, onay penceresi, bildirim, kalıcı ayarlar, titreşim, ekran açık kalsın)
src/style.css          TT Dark varsayılan + 5 tema
src/panels/*.js        üç ekran
android/               Capacitor 8 Android projesi (imza: android/app/stable.keystore, şifre "android")
                       ScreenPlugin.java: 'Ekran açık kalsın' için küçük yerel eklenti (FLAG_KEEP_SCREEN_ON)
.github/workflows/apk.yml   main'e her push'ta APK derler, Releases'e koyar
tests/unit.mjs         simülatör ve emir akışı testleri (npm test)
```

## 3. `api` arayüzü (korunması gerekenler)

### Fiyat kademesi

Fiyatlar tam sayı **kademe numarasıyla** (`idx`) taşınıyor. Formül:

$$\text{fiyat} = \text{idx} \times \text{tick}$$

Örneğin USDTRY'de tick 0.001'dir; 51.7250 fiyatının kademe numarası 51725'tir. Böylece ondalık hatası olmuyor.

### Veri

| Alan | Biçim |
|---|---|
| `accounts` | `['MRS']` |
| `contracts` | `[{ sym:'F_USDTRY1226', name:'USDTRY 12', tick:0.001, dec:4, mult:1000 }, …]` |
| `contract(sym)` | tek kontrat |
| `book(sym)` | `{ bidIdx, askIdx, bids: Map(idx → {q, n}), asks: Map(idx → {q, n}), px(idx), vwap, last, trades, vol, cnt, open, high, low, prevClose, vNum }` — `q` miktar, `n` emir sayısı, `last` son işlem kademesi, `trades` gerçekleşen işlemler (yeniden eskiye `{ time, idx, px, q, side }`, `side` 'B' alıcı / 'S' satıcı tarafından), `vol` toplam lot, `cnt` işlem sayısı, `vNum` Σ fiyat×lot |
| `orders()` | BİST emirleri listesi (yeniden eskiye) |
| `tickets()` | Tickets listesi (yeniden eskiye) |
| `symPos(acct)` | `{ [sym]: { qty, cost, realized } }` — `qty` net lot (+ alış, − satış), `cost` = ort. fiyat × \|qty\|, `realized` fiyat farkı toplamı (çarpan uygulanmamış) |
| `pairs`, `pairQuote(p)` | Tickets'taki Cur.Spd için takvim spread'leri (şu an örnek formül) |
| `isActive(o)` | durumu `Yeni` ya da `Kısmi` olan emir |
| `live` | `true` yapılınca DEMO etiketleri kalkar |

**BİST emri:**
```
{ id, time:'HH:MM:SS', acct, sym, side:'B'|'S', qty, filled, avg, idx, px,
  status:'Yeni'|'Kısmi'|'Gerçekleşti'|'İptal', reason, desc, token, tid, type:'LMT'|'MKT', leg }
```
`tid`: bağlı olduğu ticket numarası. `leg`: true ise ticket bacağıdır; bu emirde Düzelt gösterilmez.

**Ticket:**
```
{ id, time, acct, pair, ticker:'USDTRY 12/01', side:'B'|'S', type:'LM'|'MM', lot, filled, px, avg,
  status:'Yeni'|'Kısmi'|'Gerçekleşti'|'İptal', desc, user }
```

### Olaylar

`api.on(olay, fn)` ile dinlenir:

| Olay | Ne zaman |
|---|---|
| `tick` | Kademe / fiyat değişti. Ladder ve Pozisyonlar yeniden çizilir. |
| `orders` | Emir ya da ticket eklendi veya durumu değişti. Ladder ve OMS yenilenir. |
| `pos` | Pozisyon değişti. |

`fills()` listesine yeni kayıt eklenip `orders` olayı tetiklenince uygulama "Gerçekleşti" bildirimi ve titreşim verir (`src/main.js` → `watchFills`). Gerçekleşme kaydı: `{ time, acct, sym, side, q, px, oid }`.

Sunucudan gelen akış (websocket vb.) bu üç olayı tetiklemeli.

### Eylemler

| Fonksiyon | Ne yapar |
|---|---|
| `sendOrder({ acct, sym, side, qty, idx, type })` | Emir gönderir. Ladder'da hücreye dokununca ve hızlı menüde çağrılır. |
| `cancelOrder(id)` | Tek emri iptal eder. |
| `modifyOrder(id, { idx?, qty? })` | Emri düzeltir. Ladder'da sürükleme, ▲▼ ve OMS'te Düzelt bunu kullanır. |
| `cancelWhere(koşul)` | Toplu iptal (Alışları / Satışları / Tümünü iptal). Gerçekte sunucunun toplu iptal komutuna bağlanabilir. |
| `cancelTicket(id)` | Ticket'ı ve bacaklarını iptal eder. |
| `sendTicket(...)` | Mobilde kullanılmıyor (Trader ekranı yok). |

Sunucu bir emri reddederse, emrin `status` / `reason` alanı güncellenip `orders` olayı tetiklenmeli. Neden kolonunda o zaman görünür.

## 4. Giriş

`src/main.js` içindeki `login()` şu an yalnızca "Demo ile başla" düğmesini gösteriyor.

Gerçek sürümde kullanıcı adı ve şifre burada alınmalı. Oturum anahtarı düz `localStorage`'da tutulmamalı; Android Keystore (güvenli depolama eklentisi) kullanılmalı.

## 5. Ekran davranışı (değiştirilmemesi istenenler)

**1.3.0 — SPREAD masaüstü / TT görünümü (geçerli):**
- Düz ve köşeli tasarım: yuvarlak köşe, hap, gölge yok. Ladder masaüstüyle aynı: mavi alış, kırmızı satış blokları, gri fiyat kolonu; kontrat kutusu, Onaysız (onay kutusu), miktar ve 1/5/10/50, mavi "Boş kademeleri göster" düğmesi; altta emir sayılı Alışları / Tümünü / Satışları iptal ve Ortala.
- **Ladder'da emir:** kademenin alış tarafına (Alışım veya Alış hücresi) dokunmak o fiyattan alış, satış tarafına (Satış veya Satışım) dokunmak satış emri gönderir. Onaysız kapalıysa o kademe sarı yanar ve onay sorulur. Fiyata dokunmak AL/SAT menüsünü açar; fiyata iki kez hızlı dokunmak ortalar.
- **Bilgi satırı** (TT MD Trader'dan): Son fiyat, Lot (son işlemin miktarı, TT'deki LTQ; fiyat önceki işleme göre yükseldiyse yeşil, düştüyse kırmızı, aynıysa beyaz), Değ. (önceki kapanışa göre %), Net Poz (long mavi, short kırmızı; dokununca Pozisyonlar), VWAP. K/Z bu satırda yok (Pozisyonlar ekranında).
- **Kontrat seçimi:** kontrat kutusuna dokununca arama kutulu liste açılır, yazdıkça süzülür (Ladder, Derinlik, OMS filtresi). Liste: USDTRY 12/01/02/03/04/06, EURTRY 12/01/02/03 (demo).
- **Derinlik'ten emir:** "Emir gir" düğmesi ya da bir kademeye dokunmak emir biletini açar (Alış/Satış, Limit/Piyasa, fiyat, miktar). Detay Bilgileri varsayılan kapalı.

**1.2.0 — önceki görünüm (yerini 1.3.0 aldı):**
- Yazı tipi Roboto, rakamlar sabit genişlikte. Kart yapısı, yuvarlatılmış köşeler, simgeli alt menü (Ladder, Derinlik, OMS, Pozisyon).
- **Temalar:** TT Dark (varsayılan), Gece, Siyah (OLED), Grafit, Beyaz, TT Klasik, Yüksek kontrast. Hepsi `src/style.css` başındaki renk değişkenleriyle tanımlı.
- **Ladder:** üstte fiyat kartı (son fiyat yukarı/aşağı renkli; en iyi alış/satış ve miktarları; spread, VWAP; pozisyon, K/Z, bekleyen). Alış/Satış hücrelerinde miktara göre derinlik çubuğu. En iyi alış fiyatı mavi, en iyi satış kırmızı; aradaki boş kademeler soluk. Son işlem fiyatı çerçeveli, pozisyon ortalaması sarı ◆. Kendi emirleriniz renkli hap; basılı tutup sürüklenir. Miktar −/+ ve 1/5/10/50; Onaysız ve Boş kademeleri göster anahtar. "Ortala" düğmesi Ladder'ın üstünde yüzer.
- **Derinlik:** kademeye dokununca o kontratın Ladder'ı açılır. Tavan/Taban şu an örnek (önceki kapanış ±%10); gerçek değer sunucudan gelmeli.


**1.1.0'da eklenenler:**
- **Ladder:** üstte kontrat sekmeleri (USDTRY 12 / 01 / 02, EURTRY 12). Bilgi şeridinde pozisyon @ ortalama, açık K/Z, spread (tick) ve bekleyen alış/satış sayısı; şeride dokununca Pozisyonlar açılır. Pozisyon ortalamasının kademesi Fiyat kolonunda sarı çizgi ve ◆ ile işaretli. Fiyata dokununca açılan menüde o kademedeki alış/satış miktarı, emir sayısı ve sizin emirleriniz görünür; hızlı miktar 5 / 10.
- **OMS:** kontrat (BİST) / spread (Tickets) filtre sekmeleri. Durum özeti (Yeni, Kısmi, Gerçekleşti, İptal sayıları); bir duruma dokununca liste o duruma süzülür. Ticket detayında bacakları (BİST emirleri) dolum çubuğuyla gösterilir.
- **Pozisyonlar:** her kontratta bekleyen alış/satış lotu. Altta "Bugünkü gerçekleşmeler" listesi.
- **Ayarlar** (Kullanıcı menüsü): Titreşim, Gerçekleşme bildirimi, Ekran açık kalsın, Toplu iptalde onay sor, Sıkı Ladder satırları, Açık ekranda sağı böl (sağda üstte OMS, altta Pozisyonlar; varsayılan açık).


**Ladder:**
- Kolonlar: Alışım / Alış / Fiyat / Satış / Satışım.
- Alış ve satış hücrelerinde miktarın yanında küçük emir sayısı görünür.
- En iyi alış ve en iyi satış daha açık renktedir, aralarında kalın çizgi vardır.
- Onaysız kapalıyken her emirde onay sorulur.
- Hızlı miktarlar 1 / 5 / 10 / 50.
- "Boş kademeleri göster" düğmesi vardır.
- Alt bar: Alışları iptal, Tümünü iptal, Satışları iptal, VWAP, Ortala.
- Fiyata dokununca AL / SAT menüsü açılır.
- Kendi emrini basılı tutup sürüklemek emri taşır, **onay sorulmaz**.
- Klavye kısayolu yoktur.

**OMS / BİST Emirleri:**
- Durum renkleri: Yeni #2A93D6, Kısmi #EFE765, Gerçekleşti #8CCB5E, İptal #7A7A7A.
- Gerç. kolonunda dolum çubuğu, Kalan kalın.
- B/S renkli kutular; biten satırlar soluk, sıfır değerler soluk.
- Fiyatlar 3 ondalıklı.
- Dar ekranda liste görünümü açılır; sola kaydırınca Düzelt ve İptal çıkar.

**Ekran düzeni:**
- 600 dp'den dar ekranda (Fold kapalı) tek panel ve simgeli alt menü (Ladder, Derinlik, OMS, Pozisyon).
- 600 dp ve üstünde (Fold açık): solda Ladder; sağda üstte OMS, altta Pozisyonlar (Ayarlar'dan kapatılırsa sağda tek panel).
- ⇄ iki paneli yer değiştirir, ⛶ paneli büyütür.

**Sayı biçimi:** `1,234.50`.

## 6. Derleme

```
npm ci
npm test
npx vite build && npx cap sync android
cd android && ./gradlew assembleRelease     # app/build/outputs/apk/release/app-release.apk
```

GitHub'da `main` dalına push edince APK otomatik derlenip Releases'e eklenir. Sürüm numarası `package.json` → `version` alanından gelir.

## 7. Flutter'a taşınacaksa

Ekranlar ve kurallar aynen taşınabilir:
- `api` arayüzü → bir Dart servis sınıfı (`Stream`'ler `tick` / `orders` / `pos`).
- 600 dp kırılımı → `MediaQuery.sizeOf(context).width >= 600`.
- Menteşe bilgisi gerekirse → `MediaQuery.displayFeaturesOf(context)`.
