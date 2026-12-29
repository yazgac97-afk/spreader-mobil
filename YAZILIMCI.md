# SPREAD Mobil — Yazılımcı Rehberi

**Sürüm:** 1.3.3 (DEMO) · **Hesap:** yalnızca MRS · **Platform:** Android (Galaxy Z Fold 8 kapalı ve açık ekran)
**Repo:** github.com/yazgac97-afk/spreader-mobil · **Hazırlayan:** Eray Yazgaç

Bu rehber uygulamayı devralacak yazılımcı içindir. Uygulamanın ne yaptığı, nasıl kurulduğu, ekranların davranış kuralları, veri arayüzü ve gerçek SPREAD sunucusuna bağlanma adımları burada anlatılıyor.

---

## 0. Tanıtım: SPREAD Mobil nedir?

SPREAD Mobil, masaüstündeki SPREAD işlem uygulamasının telefon sürümüdür. Amaç, masa başında değilken **USDTRY / EURTRY vadeli pozisyonlarını izlemek**, **OMS'ten emirleri ve ticket'ları takip etmek** ve **Ladder'dan hızlıca emir girmek**tir. Masaüstünün bütün ekranlarını taşımaz; bilerek dar tutuldu.

| | |
|---|---|
| **Güncel sürüm** | 1.3.3 · GitHub Releases: `v1.3.3-9` · dosya `SPREAD-Mobil-1.3.3.apk` |
| **Kurulum** | APK telefona kopyalanıp açılır ("Bilinmeyen kaynaklar" izni istenir). Yeni sürümler eskisinin üstüne kurulur. |
| **Giriş** | Şu an "Demo ile başla" düğmesi; kullanıcı adı/şifre yok |
| **Ekranlar** | Ladder · Derinlik · OMS (Tickets + BİST Emirleri) · Pozisyonlar |
| **Hesap** | Yalnızca MRS |
| **Veri** | Tamamen simülasyon; **hiçbir emir borsaya gitmez** |
| **Senden beklenen** | `src/api.js` dosyasını gerçek SPREAD sunucusuna bağlamak (bölüm 4 ve 5). Ekran koduna dokunmaya gerek yok. |
| **Simge** | SPDR logosu (kaynak: `docs/SPDR-01-Spread.ico`), siyah zemin; açılış ekranı da aynı logo |

**Sürüm geçmişi (kısa):**

| Sürüm | Değişiklik |
|---|---|
| 1.0.x | İlk APK; yalnızca MRS hesabı |
| 1.1 – 1.2 | Derinlik (Matriks tarzı tahta), yazdıkça süzülen kontrat seçimi, emir bileti, temalar |
| 1.3.0 | Ladder masaüstündeki orijinal tasarıma döndü; düz, köşeli görünüm; Onaysız onay kutusu |
| 1.3.1 | Ladder bilgi satırından K/Z çıktı; son işlem miktarı "Lot" etiketiyle |
| 1.3.2 | Emir yalnızca boş Alışım/Satışım hücresinden girer; derinlik hücreleri emir göndermez; kendi emirleri hücreyi dolduran düz blok (adet, kısmi dolum çizgisi); emir menüsüne "bu fiyata daha ekle" |
| 1.3.3 | Yeni SPDR uygulama simgesi ve açılış ekranı |

---

## 1. Özet

| Konu | Durum |
|---|---|
| Ekranlar | **Ladder**, **Derinlik**, **OMS** (BİST Emirleri + Tickets), **Pozisyonlar** |
| Veri | Şu an tamamen **simülasyon** (`src/sim.js`). Hiçbir emir borsaya ya da SPREAD sunucusuna gitmez. |
| Bağlanacak yer | Yalnızca `src/api.js`. Ekranlar başka hiçbir dosyadan veri almaz, başka hiçbir yere emir göndermez. |
| Görünüm | SPREAD masaüstü / TT Autospreader: düz, köşeli, Roboto yazı tipi, 7 tema (varsayılan TT Dark) |
| Teknoloji | Vite + düz JavaScript (framework yok) + Capacitor 8 (Android) |
| Derleme | `main` dalına her push'ta GitHub Actions APK derler ve Releases'e koyar |

**Kapsam kararları (kullanıcının açık istekleri):**

- Yalnızca FX vadeli kontratlar (USDTRY, EURTRY) ve yalnızca **MRS** hesabı.
- Trader, Market View, One Click, bot ve tanım ekranları **yok**.
- Ladder görünümü masaüstündeki Ladder ile **aynı** kalmalı (renkler, kolonlar, düğmeler).
- Yuvarlak köşe, hap (pill) ya da elips kutu kullanılmamalı.

---

## 2. Dosya yapısı

```
index.html                  giriş sayfası (yalnızca main.js'i yükler)
src/main.js                 iskelet: giriş ekranı, üst bar, panel yönetimi, alt menü, kapalı/açık ekran düzeni,
                            menüler (panel seçimi, kullanıcı, tema, ayarlar), gerçekleşme bildirimi, Android geri tuşu
src/api.js                  EKRANLARIN KULLANDIĞI TEK ARAYÜZ  ← gerçek bağlantı burada yapılır
src/sim.js                  DEMO simülatör: emir defteri, işlemler, emir eşleştirme, ticket'lar, pozisyonlar
src/ui.js                   ortak yardımcılar: sayı biçimi, alt sayfa (sheet), onay penceresi, kısa bildirim (toast),
                            kalıcı ayarlar, tablo sıralama, kolon seçici, uzun basma, titreşim, ekran açık kalsın,
                            yazdıkça süzülen liste (pickList)
src/style.css               bütün görünüm; en üstte 7 temanın renk değişkenleri
src/panels/ladder.js        Ladder ekranı
src/panels/depth.js         Derinlik ekranı (Matriks tarzı tahta)
src/panels/oms.js           OMS: BİST Emirleri ve Tickets sekmeleri
src/panels/positions.js     Pozisyonlar ekranı
src/panels/common.js        kontrat seçici ve emir bileti (Derinlik'te kullanılır)
tests/unit.mjs              simülatör ve emir akışı testleri (npm test)
android/                    Capacitor Android projesi (simge: res/mipmap-*, açılış ekranı: res/drawable*/splash.png)
  app/stable.keystore       sabit imza anahtarı (şifre "android") — sürümler birbirinin üstüne kurulur
  app/src/main/java/com/eray/spreadmobile/ScreenPlugin.java   "Ekran açık kalsın" için küçük yerel eklenti
.github/workflows/apk.yml   APK derleme ve yayınlama
docs/                       ekran görüntüleri ve bu rehberin PDF'i
```

**Panel sözleşmesi:** her ekran `{ id, title, mount(root, ctx) }` nesnesidir. `mount` ekranı `root` içine çizer, isterse temizlik fonksiyonu döndürür. `ctx` şunları verir:

| `ctx` alanı | Ne işe yarar |
|---|---|
| `acct()` | Geçerli hesap (şu an hep `'MRS'`) |
| `opts` | Ekran açılırken verilen seçenekler (ör. `{ sym: 'F_USDTRY1226' }`) |
| `setTitle(t)` | Açık ekranda panel başlığını değiştirir |
| `on(olay, fn)` | `tick`, `orders`, `pos`, `acct`, `resize`, `settings` olaylarına abone olur; panel kapanınca abonelik otomatik silinir. Parmak ekrandayken `tick` yenilemesi bekletilir, böylece dokunuşlar kaybolmaz. |
| `open(id, opts)` | Başka bir ekranı açar (kapalı ekranda aynı yerde, açık ekranda öbür panelde) |

---

## 3. Ekranlar ve davranış kuralları

### 3.1 Ladder

Masaüstündeki Ladder'ın birebir karşılığıdır.

**Üst araç çubuğu (masaüstüyle aynı):**

- **Kontrat kutusu:** dokununca yazdıkça süzülen liste açılır.
- **Onaysız** onay kutusu.
- **Miktar kutusu** ve **1 / 5 / 10 / 50** düğmeleri.
- Mavi **"Boş kademeleri göster"** düğmesi.

**Bilgi satırı** (TT MD Trader'dan uyarlandı):

| Alan | Anlamı | Renk kuralı |
|---|---|---|
| Son | Son işlem fiyatı | — |
| Lot | Son işlemin miktarı (TT'de "LTQ") | Önceki işleme göre fiyat **yükseldiyse yeşil**, **düştüyse kırmızı**, **aynıysa beyaz** |
| Değ. | Önceki kapanışa göre değişim (%) | Pozitif yeşil, negatif kırmızı |
| Net Poz | Bu kontrattaki net pozisyon | **Long mavi**, **short kırmızı** zemin; dokununca Pozisyonlar açılır |
| VWAP | Günün hacim ağırlıklı ortalama fiyatı | — |

K/Z bu satırda yoktur; Pozisyonlar ekranındadır.

**Kolonlar:** Alışım | Alış | Fiyat | Satış | Satışım

- Alış hücreleri mavi, en iyi alış daha açık mavidir. Satış hücreleri kırmızı, en iyi satış daha açık kırmızıdır.
- Fiyat kolonu açık gridir.
- Miktarın yanında küçük yazıyla o kademedeki **emir sayısı** görünür.
- En iyi satışın altında **kalın ayırıcı çizgi** vardır.
- **Son işlem fiyatı** altı çizili gösterilir.
- **Pozisyon ortalaması** Fiyat kolonunda sarı çizgi ve ◆ ile işaretlidir.
- **Kendi emirleri** Alışım/Satışım hücresini dolduran düz bir blok olarak görünür: alışlar koyu mavi (solda açık mavi şerit), satışlar koyu kırmızı (sağda kırmızı şerit). Blokta kalan lot kalın yazar; aynı fiyatta birden çok emir varsa yanında `×2` gibi adet çıkar; kısmen dolan emirde altta sarı dolum çizgisi olur.

**Dokunma kuralları (kritik):**

| Hareket | Sonuç |
|---|---|
| Boş **Alışım** hücresine dokunmak | O fiyattan **alış** emri |
| Boş **Satışım** hücresine dokunmak | O fiyattan **satış** emri |
| **Alış / Satış** (derinlik) hücrelerine dokunmak | **Hiçbir şey olmaz** (yanlışlıkla emir gitmesin diye) |
| Onaysız **kapalıyken** yukarıdakiler | Dokunulan hücre **sarı** yanar, onay penceresi açılır; "Gönder" ile emir gider |
| Onaysız **açıkken** yukarıdakiler | Emir **onaysız** gider |
| **Fiyat** hücresine dokunmak | Hızlı emir menüsü açılır: o kademedeki alış/satış miktarı ve emir sayısı, sizin emirleriniz, **AL / SAT**, miktar −/+ ve 5/10 |
| Fiyata **iki kez hızlı** dokunmak | Ladder ortalanır |
| Kendi emrine dokunmak | ▲ / ▼ ile 1 kademe taşıma ya da İptal |
| Kendi emrini **basılı tutup sürüklemek** | Emir bırakılan kademeye taşınır, **onay sorulmaz** |

Not: satış fiyatının üstündeki bir kademeye alış (ya da alış fiyatının altındaki bir kademeye satış) verilirse emir hemen gerçekleşir. Bu borsanın davranışıdır; simülatör de aynısını yapar.

**Alt çubuk:** **Alışları iptal (n)**, **Tümünü iptal (n)**, **Satışları iptal (n)** ve **Ortala**. `n` o kontrattaki bekleyen emir sayısıdır. İptalden önce onay sorulur; bu, Ayarlar'daki "Toplu iptalde onay sor" ile kapatılabilir.

**Otomatik ortalama:** en iyi alış ya da satış görünen aralığın kenarına 6 kademeden fazla yaklaşınca Ladder kendini ortalar (görünen aralık ortanın ±30 kademesi).

### 3.2 Derinlik (Matriks tarzı tahta)

**Üst kısım:**

- **Kontrat seçici** (yazdıkça süzülür) ve **Emir gir** düğmesi.
- Bilgi şeridi: Son + Lot, Değ., Yüksek / Düşük, Hacim.

**Derinlik bölümü:** 10 kademe gösterilir.

- Kolonlar: Emir | Miktar | Alış ‖ Satış | Miktar | Emir.
- En altta **toplam satırı** var: toplam emir, toplam miktar ve ağırlıklı ortalama fiyat.
- Başlıkta **alış/satış baskı çubuğu** var: ilk 10 kademedeki toplam alış ve satış miktarının yüzdesi.

**Gerçekleşen İşlemler:** son 30 işlem listelenir (Saat, Fiyat, Lot, Hacim TL).

- Alıcının başlattığı işlem yeşil, satıcının başlattığı kırmızı.
- Yeni gelen işlem kısa bir an parlar.

**Detay Bilgileri (varsayılan kapalı):** gerçekleşen adet, ağırlıklı ortalama, açılış, önceki kapanış, yüksek, düşük, tavan, taban, fark, işlem sayısı.

**Emir:**

- Bir kademeye dokunmak emir biletini açar. Alış tarafında alış, satış tarafında satış seçili gelir; fiyat o kademenin fiyatıdır.
- Biletin içeriği: Alış/Satış, Limit/Piyasa, fiyat −/+ ("En iyi alış" / "En iyi satış" kısayolları), miktar −/+ ve 1/5/10/50.
- Gönder düğmesinde emrin özeti yazar (ör. "AL 5 @ 51.7240"). Onaysız kapalıysa onay sorulur.

**Örnek değerler:** Tavan/Taban şu an **önceki kapanış ±%10** olarak örnek hesaplanıyor. **Gerçek değer sunucudan gelmeli.**

### 3.3 OMS

**Sekmeler:** Tickets ve BİST Emirleri. Sekme adlarının yanındaki sayı aktif emir sayısıdır.

**Araçlar:**

- Bitenleri gizle, Kolonlar (tablo görünümü için), Tablo/Liste geçişi, Tümünü iptal.
- Filtre: kontrat (BİST) ya da spread (Tickets); yazdıkça süzülen listeden seçilir.
- Durum özeti düğmeleri: Yeni / Kısmi / Gerçekleşti / İptal sayıları. Birine dokunmak o duruma süzer.

**BİST Emirleri görünümü** (28.12 kararı, yalnızca görünüm):

| Durum | Renk |
|---|---|
| Yeni | `#2A93D6` mavi |
| Kısmi | `#EFE765` sarı |
| Gerçekleşti | `#8CCB5E` yeşil |
| İptal | `#7A7A7A` gri |

- Gerç. kolonunda **dolum çubuğu**, Kalan **kalın**.
- B/S renkli kare kutu.
- Aktif satırlar parlak, bitenler soluk, sıfır değerler soluk.
- Fiyatlar 3 ondalıklı.

**Liste görünümü (dar ekran):**

- Satırı **sola kaydırınca** Düzelt ve İptal çıkar.
- Satıra dokununca bütün kolonlar ve işlemler bir detay sayfasında görünür.
- Ticket detayında ticket'ın **bacakları** (BİST emirleri) dolum çubuğuyla listelenir.

**Tablo görünümü:** bütün kolonlar görünür. Başlığa dokunmak sıralar; sağdaki sabit kolonda Düzelt ve İptal var.

**Düzelt:** fiyat ve lot −/+ ile değiştirilir. Lot, gerçekleşen miktarın altına inemez. Ticket bacağı olan emirde Düzelt gösterilmez.

### 3.4 Pozisyonlar

- **Üstte:** USDTRY net (bütün USDTRY vadelerinin toplamı), toplam açık K/Z, toplam gerçekleşmiş K/Z.
- **Kontrat satırları:** net lot (long mavi, short kırmızı), ortalama, son, açık K/Z, gerçekleşmiş K/Z, bekleyen alış/satış lotu. Satıra dokununca o kontratın Ladder'ı açılır.
- **Bugünkü gerçekleşmeler:** saat, kontrat, yön, lot, fiyat.

**K/Z formülü** (çarpan: kontrat büyüklüğü):

$$K/Z_{açık} = (\text{Son} - \text{Ort.}) \times \text{Net lot} \times \text{Çarpan}$$

Ortalama, pozisyon artarken ağırlıklı ortalama olarak güncellenir. Pozisyon azalırken ortalama değişmez, kapanan kısım gerçekleşmiş K/Z'ye yazılır.

### 3.5 İskelet, menüler, ayarlar

- **Üst bar:** SPREAD, MRS, DEMO, saat, bağlantı göstergesi, kullanıcı düğmesi.
- **Kapalı ekran (< 600 dp):** tek panel ve alt menü (Ladder, Derinlik, OMS, Pozisyon).
- **Açık ekran (≥ 600 dp):** solda Ladder; sağda üstte OMS, altta Pozisyonlar ("Açık ekranda sağı böl" ayarı).
  - Panel başlığına dokunmak paneli değiştirir.
  - Yer değiştir düğmesi (⇄) sol ve sağ paneli yer değiştirir; Büyüt düğmesi paneli büyütür.
  - Telefon açılıp kapanınca düzen otomatik değişir.
- **Kullanıcı menüsü:** tema (7 seçenek), Ayarlar, Hakkında, Çıkış.
- **Ayarlar:** Titreşim, Gerçekleşme bildirimi, Ekran açık kalsın, Toplu iptalde onay sor, Sıkı Ladder satırları, Açık ekranda sağı böl.
- **Gerçekleşme bildirimi:** kendi emriniz dolunca altta "Gerçekleşti: Alış 5 USDTRY 12 @ 51.7250" çıkar ve telefon titrer.
- **Android geri tuşu:** önce açık sayfayı kapatır, sonra büyütülmüş paneli küçültür, sonra Ladder'a döner, en son uygulamayı arka plana alır.

---

## 4. `api` arayüzü (sözleşme)

Ekranlar yalnızca `api` nesnesini kullanır. Gerçek bağlantıda **fonksiyon adları, parametreler ve veri biçimleri aynı kalmalı**; böylece ekran kodunda hiçbir değişiklik gerekmez.

### 4.1 Fiyat kademesi

Fiyatlar tam sayı **kademe numarasıyla** (`idx`) taşınır:

$$\text{fiyat} = \text{idx} \times \text{tick}$$

Örneğin USDTRY'de tick 0.001'dir; 51.7250 fiyatının kademe numarası 51725'tir. Ondalık hatası olmaz, kademeler birebir karşılaştırılır.

### 4.2 Veri

| Alan | Biçim |
|---|---|
| `accounts` | `['MRS']` |
| `contracts` | `[{ sym, name, tick, dec, mid, mult }]` — ör. `{ sym:'F_USDTRY1226', name:'USDTRY 12', tick:0.001, dec:4, mult:1000 }`. `dec` gösterilen ondalık sayısı, `mult` kontrat çarpanı. |
| `contract(sym)` | Tek kontrat |
| `book(sym)` | Emir defteri ve gün istatistikleri (aşağıda) |
| `orders()` | BİST emirleri (yeniden eskiye) |
| `tickets()` | Tickets (yeniden eskiye) |
| `fills()` | Gerçekleşmeler (yeniden eskiye): `{ time, acct, sym, side, q, px, oid }` |
| `symPos(acct)` | `{ [sym]: { qty, cost, realized } }` — `qty` net lot (+ long / − short), `cost` = ort. fiyat × \|qty\|, `realized` fiyat farkı toplamı (çarpan uygulanmamış) |
| `pairs`, `pairQuote(p)` | Tickets'taki takvim spread'leri ve Cur.Spd için `{ bid, ask }` (örnek formül) |
| `isActive(o)` | Durumu `Yeni` ya da `Kısmi` olan emir |
| `live` | `true` olunca DEMO etiketleri kalkar |

**`book(sym)` alanları:**

| Alan | Anlamı |
|---|---|
| `bidIdx`, `askIdx` | En iyi alış / satış kademesi |
| `bids`, `asks` | `Map(idx → { q, n })` — `q` miktar, `n` emir sayısı |
| `px(idx)` | Kademe → fiyat |
| `last`, `ltq`, `ltqDir` | Son işlem kademesi, son işlem miktarı, son işlemin yönü (1 yukarı, −1 aşağı, 0 aynı) |
| `trades` | Gerçekleşen işlemler `{ time, idx, px, q, side }` — `side` 'B' alıcı, 'S' satıcı başlatmış |
| `vwap`, `vNum` | VWAP ve Σ(fiyat × lot) |
| `vol`, `cnt` | Toplam lot, işlem sayısı |
| `open`, `high`, `low`, `prevClose` | Açılış, yüksek, düşük, önceki kapanış |

**BİST emri:**
```
{ id, time:'HH:MM:SS', acct, sym, side:'B'|'S', qty, filled, avg, idx, px,
  status:'Yeni'|'Kısmi'|'Gerçekleşti'|'İptal', reason, desc, token, tid, type:'LMT'|'MKT', leg }
```

- `tid`: bağlı olduğu ticket numarası.
- `leg`: true ise ticket bacağıdır; Düzelt gösterilmez.
- `reason`: Neden kolonu (ör. "Kullanıcı iptali", borsa red sebebi).

**Ticket:**
```
{ id, time, acct, pair, ticker:'USDTRY 12/01', side:'B'|'S', type:'LM'|'MM', lot, filled, px, avg,
  status:'Yeni'|'Kısmi'|'Gerçekleşti'|'İptal', desc, user }
```

### 4.3 Olaylar

`api.on(olay, fn)` ile dinlenir. Abonelikten çıkmak için dönen fonksiyon çağrılır.

| Olay | Ne zaman tetiklenmeli |
|---|---|
| `tick` | Emir defteri ya da son işlem değiştiğinde. Simülatörde 700 ms'de bir; gerçek akışta ekran yenilemesini saniyede birkaç kezle sınırlamak yeterli. |
| `orders` | Emir ya da ticket eklendiğinde veya durumu değiştiğinde. `fills()` listesine yeni kayıt eklendiyse bu olay "Gerçekleşti" bildirimini de tetikler. |
| `pos` | Pozisyon değiştiğinde |

### 4.4 Eylemler

| Fonksiyon | Ne yapar | Nereden çağrılır |
|---|---|---|
| `sendOrder({ acct, sym, side, qty, idx, type })` | Emir gönderir; oluşan emir nesnesini döndürür. `type:'MKT'` ise `idx` verilmez. | Ladder (kademe, hızlı menü), Derinlik (emir bileti) |
| `cancelOrder(id)` | Tek emri iptal eder; başarılıysa `true` | Ladder, OMS |
| `modifyOrder(id, { idx?, qty? })` | Fiyat ve/veya lot düzeltir | Ladder (sürükle, ▲▼), OMS (Düzelt) |
| `cancelWhere(koşul)` | Koşula uyan bütün aktif emirleri iptal eder; iptal edilen sayıyı döndürür | Ladder alt çubuğu, OMS Tümünü iptal |
| `cancelTicket(id)` | Ticket'ı ve bacaklarını iptal eder | OMS |
| `sendTicket(...)` | Mobilde kullanılmıyor (Trader yok); Tickets masaüstünden gelir | — |

**Asenkron yanıt:** gerçek sunucuda `sendOrder` hemen yanıt vermeyebilir. Önerilen yol şu: emir nesnesini `status:'Yeni'` ile hemen döndürün, borsa yanıtı gelince aynı nesneyi güncelleyip `orders` olayını tetikleyin. Ekranlar buna göre yazıldı. Red durumunda `status:'İptal'` ve `reason` doldurulmalı.

---

## 5. Gerçek sunucuya bağlanma adımları

1. **Giriş:** `src/main.js` → `login()` şu an yalnızca "Demo ile başla" düğmesi gösteriyor.
   - Buraya kullanıcı adı ve şifre alanları eklenip SPREAD sunucusuna giriş yapılmalı.
   - Oturum anahtarı **düz `localStorage`'da tutulmamalı**; Android Keystore kullanan bir güvenli depolama eklentisi kullanılmalı.
2. **Bağlantı:** masaüstü SPREAD'in kullandığı sunucu protokolüyle bir istemci yazılır. Gizli adresler ve anahtarlar repoya konmamalı (repo herkese açık).
3. **`src/api.js`:** `import * as sim from './sim.js'` kaldırılır.
   - Veri alanları gerçek kaynaklara bağlanır (emir defteri, emirler, ticket'lar, pozisyonlar).
   - Olaylar (`tick`, `orders`, `pos`) sunucu akışından tetiklenir.
4. **Emir defteri:** sunucudan gelen fiyatlar `idx = round(fiyat / tick)` ile kademeye çevrilir. `bids` ve `asks` Map olarak tutulur.
5. **Pozisyonlar:** `symPos` sunucudaki pozisyonlarla beslenir. Sunucu ortalama ve K/Z veriyorsa doğrudan kullanılabilir.
6. **Kontrat listesi:** `contracts` sunucudan alınmalı. Vade, tick ve çarpan bilgisi resmi kontrat şartnamesinden gelmeli; demo değerler örnektir.
7. **Gün istatistikleri:** önceki kapanış, tavan/taban ve açılış sunucudan alınmalı. Derinlik'teki tavan/taban hesabı (±%10) kaldırılmalı.
8. **Cur.Spd:** Tickets'taki Cur.Spd şu an örnek takvim spread formülüyle hesaplanıyor; masaüstündeki değerle değiştirilmeli.
9. **`api.live = true`** yapılınca DEMO etiketleri kalkar.
10. **Test:** önce sunucunun test/simülasyon ortamında, en küçük lotla.
    - Ladder: kademeye emir, onay, sürükleyerek taşıma, toplu iptal.
    - OMS: Düzelt ve İptal.
    - Derinlik: emir bileti.

**Güvenlik notları:**

- Onaysız varsayılan olarak **kapalı** gelir; açıldığında uyarı gösterilir.
- Toplu iptal onayı varsayılan olarak **açık**.
- Emir gönderen her ekran onay penceresinde hesabı ve "DEMO" bilgisini gösterir; canlıda hesap bilgisi gösterilmeye devam etmeli.

---

## 6. Kalıcı ayarlar

Hepsi tarayıcı deposunda `spread-mobile.v1` anahtarı altında, tek bir JSON nesnesi olarak durur:

| Anahtar | Anlamı |
|---|---|
| `in` | Giriş yapıldı mı (demo) |
| `theme` | Seçili tema |
| `layout` | Açık panel(ler) |
| `ladder.sym`, `ladder.qty`, `ladder.ony`, `ladder.empty` | Ladder kontratı, miktarı, Onaysız, Boş kademeleri göster |
| `depth.sym`, `depth.open2` | Derinlik kontratı, açık bölümler |
| `oms.tab`, `oms.hide`, `oms.table`, `oms.hidB`, `oms.hidT` | OMS sekmesi, bitenleri gizle, tablo görünümü, gizli kolonlar |
| `set.haptic`, `set.fillAlert`, `set.keepOn`, `set.confirmCancel`, `set.dense`, `set.split` | Ayarlar ekranı |

---

## 7. Görünüm ve temalar

- Bütün renkler `src/style.css` başındaki CSS değişkenleriyle tanımlı.
- **7 tema:** TT Dark (varsayılan), Gece, Siyah, Grafit, Beyaz, TT Klasik, Yüksek kontrast.
- Ladder'ın temel renkleri:

| Değişken | Ne | TT Dark değeri |
|---|---|---|
| `--bid` / `--bidb` | Alış / en iyi alış | `#2f6aa6` / `#4a97dc` |
| `--ask` / `--askb` | Satış / en iyi satış | `#9a2023` / `#d03b3b` |
| `--pxbg` / `--pxtx` | Fiyat kolonu zemin / yazı | `#d9d9d9` / `#222` |
| `--pn` / `--hd` / `--cell` | Panel / başlık / boş hücre | `#2B2B2B` / `#232323` / `#3a3a3a` |
| `--blue` / `--red` | Vurgu mavi / kırmızı | `#2A93D6` / `#DA3738` |

**Kurallar:**

- `* { border-radius: 0 }`: yuvarlak köşe yok.
- Yazı tipi Roboto (400/500/700, uygulamanın içinde gömülü); rakamlar sabit genişlikte (`tabular-nums`).
- Sayı biçimi `1,234.50`.
- Fiyatlar kontratın ondalığıyla (USDTRY 4), BİST Emirleri'nde 3 ondalık.

---

## 8. Derleme ve yayın

```
npm ci
npm test                       # simülatör/emir akışı testleri
npx vite build                 # web paketini dist/ içine üretir
npx cap sync android           # dist/ → android projesi
cd android && ./gradlew assembleRelease   # app/build/outputs/apk/release/app-release.apk
```

**GitHub Actions (`.github/workflows/apk.yml`):**

- `main` dalına her push'ta test, derleme ve imza adımları çalışır; ardından `SPREAD-Mobil-<sürüm>.apk` Releases'e yüklenir.
- Sürüm adı `package.json` → `version` alanından gelir. `versionCode` = 100 + derleme numarası; böylece her yeni APK eskisinin üstüne kurulur.
- Derleme kayıtları `ci-logs` dalına yazılır.
- Repo herkese açık olduğu için derleme ücretsizdir. Private yapılırsa GitHub ücretli dakika ister.
- Commit mesajına `[skip ci]` yazılırsa derleme çalışmaz (yalnızca belge değişikliklerinde kullanın).

**İmza:**

- `android/app/stable.keystore`: şifre `android`, alias `spread`.
- Bu anahtar demo içindir. **Canlı dağıtımdan önce yeni bir anahtar** üretilip GitHub Secrets'ta saklanmalı.
- Anahtar değişince telefonda eski sürüm silinip yenisi kurulmalı.

---

## 9. Flutter'a taşıma (uzun vadeli plan)

Uzun vadeli hedef Flutter. Bu sürümdeki kurallar birebir taşınabilir:

| Bu sürümde | Flutter karşılığı |
|---|---|
| `api` nesnesi | Bir Dart servis sınıfı; `tick` / `orders` / `pos` için `Stream` |
| Paneller (`mount`) | Her ekran bir `StatefulWidget` |
| 600 dp kırılımı | `MediaQuery.sizeOf(context).width >= 600` |
| Menteşe bilgisi | `MediaQuery.displayFeaturesOf(context)` |
| Ladder tablosu | `ListView.builder`, sabit satır yüksekliği (27 dp) |
| Sürükle-bırak | `LongPressDraggable` + `DragTarget` (kademe satırları) |
| Titreşim | `HapticFeedback` |
| Temalar | `ThemeData` + `ThemeExtension` (`--bid`, `--ask`... değişkenleri) |

---

## 10. Demo veriler (gerçek değil)

- Kontrat listesi, fiyatlar, vadeler, çarpanlar, önceki kapanış, tavan/taban, emir defteri, işlemler, pozisyonlar, ticket'lar ve Cur.Spd formülünün **hepsi örnektir**.
- Simülatörde VİOP vadeleri ayın son iş günü kabul edilmiştir; resmi takvimle doğrulanmalı.
- Simülatör emir eşleştirmesi basittir:
  - Karşı tarafın en iyi fiyatını geçen emir hemen gerçekleşir.
  - En iyi fiyattaki emir küçük olasılıkla kısmen gerçekleşir.
  - Piyasa emri karşı tarafın en iyi fiyatından gerçekleşir.

---

## 11. Ekran görüntüleri

`docs/` klasöründe:

- `SPREAD-Mobil-ekranlar.png`: bütün ekranlar.
- `SPREAD-Mobil-temalar.png`: 7 tema.
- `SPREAD-Mobil-acik-ekran.png`: telefon açıkken görünüm.

![Ekranlar](docs/SPREAD-Mobil-ekranlar.png)

![Temalar](docs/SPREAD-Mobil-temalar.png)

![Açık ekran](docs/SPREAD-Mobil-acik-ekran.png)
