# Kalıcı kayıt (SQLite)

**Tarih:** 8 Aralık 2026 · Sürücü: `org.xerial:sqlite-jdbc:3.54.1.0` (Maven Central, SHA-1
`b74a59de3ae1dbab7c550fe7c46099980261a676` indirildikten sonra doğrulandı), `lib/` klasöründe.

## 1. Ne saklanır

Yalnızca **park oturumları**. Katlar ve park yerleri kodda tanımlıdır (`DemoLayouts`), veritabanında
yalnızca yer kimliği (`1-02` gibi) tutulur. Yerin dolu olup olmadığı tabloda ayrıca yazılmaz:
çıkış zamanı boş olan oturumun yeri doludur. Bu, bellekteki tasarımla aynı karardır.

```sql
CREATE TABLE parking_session (
    id           TEXT PRIMARY KEY,
    plate        TEXT NOT NULL,
    vehicle_size TEXT NOT NULL CHECK (vehicle_size IN ('SMALL','STANDARD','LARGE')),
    slot_id      TEXT NOT NULL,
    entry_time   TEXT NOT NULL,          -- 2026-12-15T09:00:00 (sabit biçim)
    exit_time    TEXT,                   -- NULL = aktif oturum
    fee          TEXT,                   -- BigDecimal metin olarak: "50.00" (kayan nokta yok)
    CHECK ((exit_time IS NULL) = (fee IS NULL))
);
CREATE UNIQUE INDEX ux_active_plate ON parking_session(plate)   WHERE exit_time IS NULL;
CREATE UNIQUE INDEX ux_active_slot  ON parking_session(slot_id) WHERE exit_time IS NULL;
CREATE INDEX ix_active_sessions ON parking_session(exit_time) WHERE exit_time IS NULL; -- M10 sonrası, hız için
```

## 2. Park yeri ile oturum nasıl çelişmez

| Kural | Uygulama katmanı (ilk kontrol) | Veritabanı (ikinci savunma hattı) |
|---|---|---|
| Aktif araç tekrar giremez | `ParkingService.checkIn` → `ALREADY_PARKED` | `ux_active_plate` |
| Bir yer aynı anda iki araca verilmez | Dolu yerler aday olmaz (`eligibleSlots`) | `ux_active_slot` |
| Kapanmış oturumun ücreti vardır, aktifin yoktur | `ParkingSession.close` | `CHECK` kısıtı |
| Kayıtlı yer, yerleşimde vardır | — | Açılışta kontrol; yoksa anlaşılır hata (`StorageException`) |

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
| Kodda yerleşim değiştirilir ve eski dosyada artık olmayan bir yerde aktif oturum vardır | Uygulama açılmaz, sebebi söyler | `SqlitePersistenceTests` |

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

- Aynı dosya aynı anda iki uygulama penceresinde açılırsa: depo her işlemde dosyayı yeniden okuduğu için
  çoğu çakışmayı servis zaten yakalar; iki pencerenin aynı anda aynı yere yazdığı nadir yarışta ise
  veritabanı indeksi ikinci yazmayı reddeder ("Kayıt yapılamadı"). Ancak bir pencerenin kat görünümü,
  diğer pencerenin işlemlerini kendi bir sonraki işlemine kadar göstermez. Tek görevli/tek bilgisayar
  kapsamında kabul edildi; denenmedi.
- Her işlem için kısa ömürlü bir bağlantı açılır (basitlik için). M10 ölçümünde bir tıklama ~10 ms sürdü
  (hedef 100 ms); bu nedenle değiştirilmedi. Bkz. [M10](../quality/M10-response-time.md).
- JDK 24+ sürücünün yerel kütüphane yüklemesi için uyarı yazar; `--enable-native-access=ALL-UNNAMED`
  JVM argümanı uyarıyı kaldırır (işlevi etkilemez).
