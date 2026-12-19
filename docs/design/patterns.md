# Tasarım kalıpları kaydı

Bu belge yalnızca kodda **gerçekten bulunan** kalıpları ve değerlendirilip reddedilen seçenekleri listeler.

| Kalıp | Kategori | Ders maddesi | Durum | Nerede |
|---|---|---|---|---|
| Strategy | Davranışsal | M4 | Uygulandı | `domain/allocation/*` |
| Facade | Yapısal | M3 | Uygulandı (rol olarak `ParkingService`) | `application/ParkingService` |
| Builder | Yaratımsal | M3 | Uygulandı (SQLite aşamasında) | `bootstrap/SmartParkSetup` |

---

## 1. Strategy (M4)

Ayrıntı ve önce/sonra kanıtı: [../refactor/SOLID-before-after.md](../refactor/SOLID-before-after.md).

- **Context:** `ParkingService` — bir `SlotAllocationStrategy` alır.
- **Strategy:** `SlotAllocationStrategy` arayüzü.
- **Concrete strategies:** `FirstFitStrategy`, `SmallestFitStrategy`.
- Uygunluk kuralı ortaktır (`ParkingLot.eligibleSlots`); strateji yalnızca değiştirilemez aday listesinden seçer
  ve durum değiştirmez. Swing ekranında yöntem başlangıçta seçilir (`--first-fit`), varsayılan Smallest Fit.

## 2. Facade (M3) — `ParkingService`

### Problem
Swing ekranı (ve konsol) bir giriş için şunların hepsini doğru sırayla kullanmak zorunda kalırdı:
plaka normalizasyonu (`Vehicle`), aktif oturum kontrolü (`ParkingSessionRepository`), dolu yerlerin hesaplanması,
uygun adaylar (`ParkingLot`), seçim (`SlotAllocationStrategy`), zaman (`Clock`), oturumun açılıp kaydedilmesi
(`ParkingSession`). Çıkışta buna `HourlyTariff` eklenir. Kat görünümü için ise yerleşimin aktif oturumlarla
eşleştirilmesi gerekir.

Bu bilgi ekrana dağılırsa iş kuralı Swing koduna sızar ve konsol ile Swing aynı kuralları iki kez yazar.

### Çözüm
Arayüzler alt sisteme yalnızca `ParkingService`'in birkaç sade işlemiyle erişir:

| İşlem | Ekrandaki karşılığı |
|---|---|
| `checkIn(plate, size)` → `EntryResult` | Giriş formu |
| `checkOut(plate)` → `ExitResult` | Çıkış formu |
| `occupancy()` → `OccupancyReport` | Üstteki doluluk satırı |
| `floorStatus()` → `List<FloorStatus>` | Kat görünümü (kutucuklar) |
| `activeSessions()` | Konsoldaki "Aktif araçlar" listesi |

Swing aşamasında eklenen `floorStatus()` bu rolün doğrudan sonucudur: yerleşim ile aktif oturumları
eşleştirme işi ekranda değil servistedir. `occupancy()` de artık aynı kaynaktan hesaplanır, böylece
kat görünümü ile doluluk satırı birbirini tutmazlık yapamaz (`FloorStatusTests`).

Kanıt: `presentation/swing` ve `presentation/console` paketleri `ParkingLot`, `ParkingSessionRepository`,
`SlotAllocationStrategy.choose` veya `HourlyTariff.feeFor` çağırmaz; yalnızca servisin işlemlerini ve sonuç
kayıtlarını kullanır. SQLite aşamasından sonra sunum katmanı servisi kendisi de kurmaz (kurulum
`bootstrap/SmartParkSetup`'ta). Sunumda kalan altyapı bağımlılıkları yalnızca demolara aittir:
`ManualClock` (demo saati: `ScriptedDemo`, `DemoClockBar`) ve `DemoLayouts` (strateji karşılaştırma demosu).
(8 Aralık'ta `grep` ile kontrol edildi.)

### Değerlendirilen alternatif: ayrı bir `ParkingDeskFacade` sınıfı
Servisin önüne bir sınıf daha koymak düşünüldü. **Reddedildi:** bu sınıf her işlemi olduğu gibi servise
iletecekti; yeni bir şey gizlemeyen, yalnızca kalıp adı taşıyan bir katman olurdu. Ders yönergesi de
"maddeyi doldurmak için sınıf/katman ekleme" diyor.

### Bedeli
- `ParkingService` hem kullanım senaryolarını yönetir hem dış dünyaya kapıdır; büyürse bölünmesi gerekir
  (ör. sorgular ayrı bir sınıfa). Şu an 5 genel işlem var.
- Ekran, sonuç kayıtları üzerinden domain tiplerini (`ParkingSession`, `ParkingSlot`) okur. Katmanlı mimaride
  sunumun domain'i *okuması* kabul edilebilir; domain'i değiştiremez çünkü bu tipler değişmezdir.

## 3. Builder (M3) — `SmartParkSetup`

### Problem (SQLite aşamasında ortaya çıktı)
Kalıcı kayıt eklenince uygulamayı kurmanın gerçekten birden fazla seçeneği oldu:

| Seçenek | Değerler | Varsayılan |
|---|---|---|
| Yerleşim | üç katlı otopark / karşılaştırma (1 kat) | 3 kat × 10 yer |
| Tahsis | Smallest Fit / First Fit | Smallest Fit |
| Tarife | otopark tarifesi | İlk saat 200 TL, sonraki her başlayan saat 25 TL |
| Saat | sistem saati / elle ilerleyen demo saati | sistem |
| Kayıt | bellek / SQLite dosyası | bellek (`fromArgs` ile: `smartpark.db`) |

Bunlardan biri **geçersiz bir birleşim** üretir: demo saati her açılışta 15.12.2026 09:00'a döner; kalıcı
kayıtla kullanılırsa önceki çalıştırmadan kalan bir oturumun çıkışı girişinden önce düşer ve ücret
hesaplanamaz. Builder'dan önce servis 5 parametreli kurucuyla konsol, Swing ve iki demoda ayrı ayrı
kuruluyordu; komut satırı seçenekleri de iki `main` metodunda ayrı ayrı okunuyordu.

### Çözüm
```java
SmartParkApp app = SmartParkSetup.defaults()
        .layout(DemoLayouts.strategyComparisonLot())
        .strategy(new FirstFitStrategy())
        .demoClockStartingAt(SmartParkSetup.DEMO_START)
        .build();                       // geçerlilik kontrolü burada

SmartParkApp app = SmartParkSetup.fromArgs(args).build();   // konsol ve Swing aynı seçenekler
```
- Seçenekler adıyla verilir; verilmeyen varsayılanını korur.
- `build()` geçersiz birleşimi açık bir mesajla reddeder (`SetupBuilderTests`).
- Sonuç `SmartParkApp`: servis, (varsa) demo saati ve ekranda gösterilen kayıt yeri açıklaması.
- Builder `bootstrap` paketindedir, çünkü hem `application` hem `infrastructure` sınıflarını tanıması gerekir
  (uygulamanın "kurulduğu yer", composition root). İş kuralı içermez.

### Değerlendirilen alternatifler
- **Kurucuyu her yerde doğrudan çağırmak:** geçerlilik kuralı her çağrı yerinde tekrar edilmeliydi.
- **Statik fabrika metotları** (`forDemo()`, `forProduction()` …): seçenekler birbirinden bağımsız
  olduğu için birleşim sayısı kadar metot gerekirdi.

### Bedeli
- İki sınıf daha (`SmartParkSetup`, `SmartParkApp`).
- Testler servisi hâlâ doğrudan kurucuyla kurar (her testte neyin kullanıldığı açıkça görünsün diye);
  yani iki kurulum yolu var. Builder'ın kendisi `SetupBuilderTests` ile test edilir.
