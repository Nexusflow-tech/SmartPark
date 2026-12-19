# Kalıcı kayıt (SQLite)

**Tarih:** 8 Aralık 2026 · Sürücü: `org.xerial:sqlite-jdbc:3.54.1.0` (Maven Central, SHA-1
`b74a59de3ae1dbab7c550fe7c46099980261a676` indirildikten sonra doğrulandı), `lib/` klasöründe.

## 1. Ne saklanır

Üç tablo, tek dosya (`smartpark.db`):

- **`parking_session`** — park oturumları. Her oturum yer kimliğini (`1-02`), yerin boyutunu ve
  **girişteki tarifeyi** (giriş ücreti, saatlik ücret ve araç boyutu farkı) kendisiyle birlikte saklar. Böylece kat silinse veya tarife
  değişse bile eski kayıtlar aynen okunur ve içerideki araç girdiği andaki fiyattan öder.
- **`parking_slot`** — güncel yerleşim: her yer için kat, numara, boyut (`SqliteParkingSettingsRepository`).
- **`tariff`** — yeni girişlere uygulanacak güncel tarife (tek satır).

Yerin dolu olup olmadığı hiçbir tabloda ayrıca yazılmaz: çıkış zamanı boş olan oturumun yeri doludur.
Bu, bellekteki tasarımla aynı karardır.

```sql
CREATE TABLE parking_session (
    id           TEXT PRIMARY KEY,
    plate        TEXT NOT NULL,
    vehicle_size TEXT NOT NULL CHECK (vehicle_size IN ('SMALL','STANDARD','LARGE')),
    slot_id      TEXT NOT NULL,          -- "1-02"
    slot_size    TEXT,                   -- yerin boyutu (kat silinse de kayıt okunabilsin)
    entry_fee    TEXT,                   -- girişteki tarife: giriş ücreti, "10.00"
    hourly_rate  TEXT,                   -- girişteki tarife: saatlik ücret, "25.00"
    entry_time   TEXT NOT NULL,          -- 2026-12-15T09:00:00 (sabit biçim)
    exit_time    TEXT,                   -- NULL = aktif oturum
    fee          TEXT,                   -- BigDecimal metin olarak: "50.00" (kayan nokta yok)
    surcharge    TEXT NOT NULL DEFAULT '0.00', -- yeni büyük araç oturumlarında bir kez 50 TL
    CHECK ((exit_time IS NULL) = (fee IS NULL))
);
CREATE UNIQUE INDEX ux_active_plate ON parking_session(plate)   WHERE exit_time IS NULL;
CREATE UNIQUE INDEX ux_active_slot  ON parking_session(slot_id) WHERE exit_time IS NULL;
CREATE INDEX ix_active_sessions ON parking_session(exit_time) WHERE exit_time IS NULL; -- M10 sonrası, hız için

CREATE TABLE parking_slot (
    floor  INTEGER NOT NULL CHECK (floor >= 1),
    number INTEGER NOT NULL CHECK (number >= 1),
    size   TEXT NOT NULL CHECK (size IN ('SMALL','STANDARD','LARGE')),
    PRIMARY KEY (floor, number)
);
CREATE TABLE tariff (id INTEGER PRIMARY KEY CHECK (id = 1), entry_fee TEXT NOT NULL, hourly_rate TEXT NOT NULL);
```

Yeni sütunlar `NULL` kabul eder, çünkü eski dosyalara `ALTER TABLE ... ADD COLUMN` ile eklenirler; okurken
boş olmaları hata sayılır (aşağıda §6).

## 1a. Yerleşim ve tarife değişikliği

- Yerleşim ve tarife **tek transaction** içinde yazılır (`DELETE` + `INSERT` yerler, `UPSERT` tarife): ya hepsi ya hiçbiri.
- Servis önce kaydeder, kayıt başarılıysa yeni yerleşimi/tarifeyi kullanmaya başlar. Kayıt başarısız olursa ekrandaki
  yerleşim ve tarife değişmez (`SettingsTests`: "ayar kaydı başarısızsa ...").
- Yeni dosyaya 3 kat × 10 yer, 175 TL sabit giriş ücreti ve 25 TL saatlik ücret yazılır. İlk saatin toplamı 200 TL olur. Var olan ayarlar korunur.
- Dolu bir kat değiştirilemez/silinemez (servis kuralı); bu yüzden aktif bir oturumun yeri yerleşimden kaybolamaz.
  Yine de açılışta her aktif oturumun yeri yerleşimde aranır; yoksa uygulama açılmaz ve sebebi söyler.

## 2. Park yeri ile oturum nasıl çelişmez

| Kural | Uygulama katmanı (ilk kontrol) | Veritabanı (ikinci savunma hattı) |
|---|---|---|
| Aktif araç tekrar giremez | `ParkingService.checkIn` → `ALREADY_PARKED` | `ux_active_plate` |
| Bir yer aynı anda iki araca verilmez | Dolu yerler aday olmaz (`eligibleSlots`) | `ux_active_slot` |
| Kapanmış oturumun ücreti vardır, aktifin yoktur | `ParkingSession.close` | `CHECK` kısıtı |
| Aktif oturumun yeri yerleşimde vardır | Dolu kat değiştirilemez/silinemez (`LAYOUT_CHANGE_REJECTED`) | Açılışta kontrol; yoksa anlaşılır hata (`StorageException`) |
| Yerleşimde aynı yer iki kez yoktur | `ParkingLot` kurucusu | `parking_slot` birincil anahtarı |

Giriş tek bir `INSERT`, çıkış tek bir `UPDATE`'tir. Her biri tek başına atomiktir ve hemen commit edilir;
bu nedenle "yer işaretlendi ama oturum yazılmadı" gibi yarım kalmış bir ara durum oluşamaz.

## 3. Kayıt hangi koşullarda korunur

| Durum | Sonuç | Kanıt |
|---|---|---|
| Uygulama normal kapatılıp açılır | Aktif oturumlar, yerleri ve giriş saatleri aynen gelir | `SqlitePersistenceTests`; ayrı süreçlerle konsol denemesi (aşağıda) |
| Uygulama aniden sonlanır (girişten hemen sonra süreç öldürülür) | Giriş korunur | `Runtime.halt` ile deneme (aşağıda) |
| Ekranda "GİRİŞ OK / ÇIKIŞ OK" görüldü | O işlem dosyaya yazılmıştır (mesaj yazmadan önce gösterilmez) | Kod sırası: `sessions.save(...)` → sonuç |
| Yazma başarısız olur (dosya kilitli, kısıt ihlali) | İşlem gerçekleşmez, ekranda "Kayıt yapılamadı" görünür, doluluk değişmez | `StorageException` yakalanır |
| `--demo` veya `--memory` ile çalıştırma | **Korunmaz** — bilinçli olarak bellek içi | `SetupBuilderTests` |
| Uygulama farklı bir klasörden başlatılır | Farklı bir `smartpark.db` açılır (dosya, çalışma klasörüne göre) | Açılışta tam yol gösterilir |
| `smartpark.db` silinir veya kopyalanmaz | Kayıtlar kaybolur | — |
| Elektrik kesintisi / işletim sistemi çökmesi | **Denenmedi.** SQLite'ın varsayılan senkron yazma ayarına güveniliyor | — |
| Kat/yer sayıları veya tarife değiştirilir, uygulama kapatılıp açılır | Yeni yerleşim ve tarife aynen gelir; içerideki araç girişteki tarifeyle öder | `SettingsTests` (SQLite) |
| Bir kat silinir, o katta daha önce park etmiş aracın kaydı aranır | Eski kayıt okunur ("... tarihinde çıkış yapmış") | `SettingsTests` |
| Dosya elle değiştirilir ve yerleşimde olmayan bir yerde aktif oturum kalır | Uygulama açılmaz, sebebi söyler | `SqlitePersistenceTests` |
| Bu özellikten önceki bir `smartpark.db` açılır | Eksik sütunlar eklenir, eski kayıtlar doldurulur (§6); içerideki araçlar 25,00 TL/saat öder | `SettingsTests` ("eski biçimli smartpark.db") |

Eclipse'ten çalıştırıldığında çalışma klasörü proje kökü olduğu için dosya `SmartPark/smartpark.db` olur.
`*.db` dosyaları `.gitignore` ile depoya eklenmez.

## 4. Ayrı süreçlerle yapılan deneme (8 Aralık 2026)

1. `ConsoleApp --db=e2e.db`: `34ABC123` (Standart) → 1-02, `06XYZ06` (Büyük) → 1-04; menüden kapat.
2. Yeni süreç, aynı dosya: aktif araçlar listesinde ikisi de var, doluluk 2/8; `34ABC123` tekrar giriş →
   "zaten otoparkta: Kat 1 / Yer 02"; `34ABC123` çıkış → 25.00 TL, doluluk 1/8.
3. Yeni süreç: doluluk 1/8.
4. Ani sonlanma: `41CRASH1` girişi yapıldıktan hemen sonra süreç `Runtime.halt(9)` ile kapanış adımları
   çalışmadan sonlandırıldı (çıkış kodu 9). Yeniden açılışta `41CRASH1` → 1-01 aktif, doluluk 1/8.

## 5. Bilinen sınırlamalar

- **Tek görevli sınırı.** `SmartParkSetup`, SQLite depolarını açmadan önce `DatabaseLease` ile
  veritabanının yanındaki `.lock` dosyasına işletim sistemi kilidi alır. Başka bir SmartPark aynı
  dosyayı açamaz. Kapatma veya başarısız kurulum kilidi serbest bırakır. Boş kilit dosyasının diskte
  kalması normaldir. Çalışan uygulamanın kilit dosyasını silmeyin. Bu yöntem harici SQLite araçlarına,
  farklı bilgisayarlardaki eşitlenmiş kopyalara veya doğrudan depo kullanımına karşı koruma sağlamaz.
- **Kayıt sonrası okuma hatası.** Başarılı giriş, çıkış veya ayar değişikliğinin ardından yenileme
  başarısız olursa kayıt korunur ve görevliye ekranın güncellenemediği bildirilir. Görüntüyü
  doğrulamak için uygulamayı aynı dosyayla yeniden açın.
- Her işlem için kısa ömürlü bir bağlantı açılır (basitlik için). M10 ölçümünde bir tıklama ~10 ms sürdü
  (hedef 100 ms); bu nedenle değiştirilmedi. Bkz. [M10](../quality/M10-response-time.md).
- JDK 24+ sürücünün yerel kütüphane yüklemesi için uyarı yazar; `--enable-native-access=ALL-UNNAMED`
  JVM argümanı uyarıyı kaldırır (işlevi etkilemez).

## 6. Eski dosyaların dönüştürülmesi (8 Aralık 2026)

Bu özellikten önce yerleşim ve tarife kodda sabitti (2 kat × 4 yer, saatlik 25,00 TL, giriş ücreti yok) ve
`parking_session` tablosunda `slot_size`, `entry_fee`, `hourly_rate` sütunları yoktu. Eski bir dosya açıldığında:

1. Önce ayarlar deposu açılır. Ayar tabloları eksikse oluşturulur. `slot_size` sütunu bulunmayan eski
   oturumlar için ilk sürümün sekiz yerli planı kullanılır. Kayıtlı tarife yoksa yeni girişler için
   güncel varsayılan tarife yazılır.
2. Sonra oturum deposu eksik sütunları ekler. `surcharge` alanı bulunmayan kayıtlar sıfır ek ücretle açılır.
   Eski oturumlarda tarife ve boyut bilgisi eksikse şu değerler kullanılır:
   tarife = o zamanki tek tarife (25,00 TL/saat, giriş yok); yer boyutu = `parking_slot` tablosundaki aynı kimlikli yer.
3. Ayarlar ve oturumlar kendi işlemleri içinde kaydedilir.

**Varsayım:** Eski dosyalarda tarife hiçbir zaman 25,00 TL dışında olmadı (kodda sabitti, değiştiren bir seçenek yoktu).
Test: `SettingsTests` → eski şemayla elle oluşturulan dosyada aktif araç 61 dk sonra 50,00 TL öder, kapanmış eski kayıt okunur.
