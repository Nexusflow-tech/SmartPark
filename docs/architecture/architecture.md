# SmartPark mimari belgesi (M5, M6, M7, M8)

**Sunum sürümü · Aralık 2026** · İlgili karar kaydı: [ADR-0001](adr/0001-katmanli-monolit.md)

Bu belge dört soruya cevap verir: uygulama hangi mimari stilde kuruldu (M5), alan sınırı nerede (M6),
neden tek uygulama olarak dağıtılıyor (M7) ve dayanıklılık kalıpları neden uygulanmadı (M8).
Her iddianın yanında koddaki veya testteki karşılığı verilmiştir.

---

## 1. Bağlam (C4 seviye 1)

```mermaid
flowchart LR
    G["👤 Otopark görevlisi<br/>(tek kullanıcı)"]
    S["SmartPark<br/>Java Swing masaüstü uygulaması<br/>giriş, çıkış, ücret, doluluk"]
    DB[("smartpark.db<br/>yerel SQLite dosyası")]
    G -- "plaka + boyut girer,<br/>yer / ücret / hata görür" --> S
    S -- "oturumları ve ayarları saklar<br/>(JDBC, aynı bilgisayar)" --> DB
```

Sistemin dışında başka bir yazılım, servis veya ağ bağlantısı yoktur. Ödeme, plaka tanıma, sensör ve
rezervasyon kapsam dışıdır (README §1).

## 2. Kapsayıcılar (C4 seviye 2)

Tek süreç ve yerel SQLite veritabanı. Swing ekranı ve görevli konsolu **aynı kodun iki ayrı giriş
noktasıdır**. Kurulum aynı yerel dosyanın ikinci kez açılmasını engeller.
[Dosya kilidinin kapsamı](../design/persistence.md#5-bilinen-sınırlamalar) tek bilgisayardır.

| Kapsayıcı | Teknoloji | Görevi |
|---|---|---|
| SmartPark uygulaması | Java 21, Swing (veya konsol), tek JVM süreci | Tüm iş kuralları ve ekran |
| `smartpark.db` | SQLite dosyası, `lib/sqlite-jdbc` sürücüsü | Oturumlar, kat yerleşimi ve geçerli tarife |

## 3. Bileşenler ve bağımlılık yönü (C4 seviye 3)

```mermaid
flowchart TB
    subgraph presentation["presentation — ekranlar"]
        SW["swing<br/>SmartParkSwingApp, ParkingDeskPanel,<br/>FloorMapPanel, ParkingPlan, ParkingMotion,<br/>SettingsPanel, DemoClockBar"]
        CO["console<br/>ConsoleApp, ScriptedDemo,<br/>StrategyComparisonDemo"]
    end
    subgraph bootstrap["bootstrap — kurulum"]
        BS["SmartParkSetup (Builder)<br/>SmartParkApp"]
    end
    subgraph application["application — kullanım senaryoları"]
        PS["ParkingService (Facade)<br/>checkIn, checkOut, occupancy, floorStatus,<br/>addFloor, updateFloor, removeFloor, changeTariff"]
        RP{{"ParkingSessionRepository<br/>ParkingSettingsRepository<br/>(arayüzler)"}}
    end
    subgraph domain["domain — alan modeli ve kurallar"]
        DM["Vehicle, ParkingLot, ParkingSlot,<br/>ParkingSession, HourlyTariff"]
        ST{{"SlotAllocationStrategy<br/>FirstFit / SmallestFit"}}
    end
    subgraph infrastructure["infrastructure — teknik ayrıntılar"]
        LK["DatabaseLease<br/>yerel dosya kilidi"]
        SQ["SqliteParkingSessionRepository<br/>SqliteParkingSettingsRepository"]
        IM["InMemoryParkingSessionRepository<br/>InMemoryParkingSettingsRepository"]
        MC["ManualClock, DemoLayouts"]
    end

    SW --> BS
    CO --> BS
    SW --> PS
    CO --> PS
    BS --> PS
    BS --> LK
    BS --> SQ
    SW --> DM
    SW --> MC
    CO --> MC
    BS --> IM
    BS --> MC
    PS --> RP
    PS --> DM
    PS --> ST
    SQ -. "uygular" .-> RP
    IM -. "uygular" .-> RP
    SQ --> DM
```

Okunuşu: oklar "kullanır" anlamındadır. Kesikli ok "arayüzü uygular" demektir.
**`domain` hiçbir paketi kullanmaz; `application` yalnızca `domain`'i kullanır; veritabanı kodu `application`'daki
arayüzü uygular.** Böylece iş kuralları Swing'i ve SQLite'ı tanımaz.

Bu kurallar belgede kalmasın diye testle korunur: `test/com/smartpark/ArchitectureRulesTests.java`
kaynak dosyalardaki `com.smartpark.*` kullanımlarını okur ve aşağıdaki tabloyla karşılaştırır.

| Paket | Kullanabileceği paketler | Ayrıca |
|---|---|---|
| `domain` | — (yalnızca JDK) | |
| `application` | `domain` | |
| `infrastructure` | `domain`, `application` | `java.sql` yalnızca burada |
| `bootstrap` | `domain`, `application`, `infrastructure` | |
| `presentation` | hepsi (ama `console` ile `swing` birbirini kullanmaz) | `javax.swing`/`java.awt` yalnızca `presentation.swing`'de |

Testin gerçekten yakaladığı denendi: `HourlyTariff`'e geçici olarak `application` ve `java.sql` importu
eklendiğinde iki kontrol başarısız oldu (`domain\HourlyTariff.java -> application`,
`domain\HourlyTariff.java -> java.sql`), değişiklik geri alınınca yine geçti.

### Bilinçli gevşetmeler (sunumda sorulursa)
- **Ekranlar alan tiplerini doğrudan kullanır.** `ParkingDeskPanel` ve `ConsoleApp`, `VehicleSize`,
  `ParkingException` gibi `domain` tiplerini doğrudan import eder. Katı katmanlamada her şey `application`
  üzerinden geçerdi; bunun için aynı alanları tekrar eden kopya sınıflar (DTO) gerekirdi. Bu tipler değişmez
  (`record`/`enum`) olduğu için ekran onları bozamaz; kopyalama kazanç getirmez. Buna *gevşek katmanlama*
  (relaxed layering) denir.
- **Demo sınıfları `infrastructure`'ı kullanır.** `ScriptedDemo` ve `DemoClockBar` saati ileri almak için
  `ManualClock`'u, `StrategyComparisonDemo` iki yerlik demo yerleşimini (`DemoLayouts`) kullanır. Bunlar
  sunum araçlarıdır; asıl giriş–çıkış ekranı veritabanını tanımaz.

---

## 4. M5 — Mimari stil: katmanlı monolit

**Seçilen:** Tek süreçte çalışan, içi dört katmana ayrılmış monolit (domain, application, infrastructure,
presentation; bunları birleştiren küçük bir `bootstrap` paketi). Depolama ve tahsis yöntemi arayüz
arkasında olduğu için yapı, *ports and adapters* (hexagonal) fikrinin hafif bir uygulamasıdır; ancak bunun
için ayrı "port" paketleri açılmadı.

| Seçenek | Bu proje için değerlendirme | Sonuç |
|---|---|---|
| **Katmanlı monolit** | Tek kullanıcı, tek bilgisayar. Katmanlar iş kuralını ekrandan ve veritabanından ayırıyor; Swing ve konsol aynı servisi kullanıyor | **Seçildi** |
| Katmansız tek paket (her şey ekran sınıfında) | En az dosya; ama tarife ve tahsis kuralı ekran açılmadan test edilemez, ikinci arayüz kodu kopyalar | Reddedildi |
| Tam hexagonal (ayrı port/adapter paketleri) | Bugünkü iki arayüz (`ParkingSessionRepository`, `SlotAllocationStrategy`) ve `Clock` zaten bu işi görüyor; ek paketler yalnızca isim değiştirir | Gerek görülmedi |
| İstemci–sunucu (ayrı veritabanı sunucusu) | Birden fazla gişe olsaydı anlamlı olurdu; tek görevlide kurulum yükü getirir | Reddedildi (ileride ilk adım bu olur, bkz. §6) |
| Mikroservisler | Bkz. M7 | Reddedildi |
| Olay güdümlü (event-driven) | Giriş–çıkış eşzamanlı ve anında cevap bekliyor; dinleyecek ikinci bir sistem yok | Reddedildi |

**Kazanılan:** iş kuralları 106 kontrolün çoğunda ekran ve gerçek saat olmadan test ediliyor; aynı davranış
testleri hem bellek hem SQLite deposuyla çalışıyor (`ParkingServiceBehaviorTests`); Swing eklenirken
`ParkingService`'e yalnızca kat görünümü için `floorStatus()` eklendi, giriş–çıkış kodu değişmedi; SQLite
eklenirken servis hiç değişmedi.
**Ödenen bedel:** basit bir giriş işlemi beş-altı sınıftan geçerek okunur; yeni başlayan biri için akışı
takip etmek tek dosyaya göre zordur.

---

## 5. M6 — Bounded context: Parking Operations

Uygulamada **tek bir bounded context** vardır: *Parking Operations* (park işlemleri).
`domain`, `application`, `infrastructure`, `presentation` teknik katmanlardır; **ayrı bounded context
değildir**. Bounded context, aynı kelimelerin aynı anlama geldiği iş alanı sınırıdır; katmanlar ise bu alanın
kodunu teknik sorumluluğa göre böler.

### Ortak dil (ubiquitous language)
Görevlinin ekranda gördüğü kelime, kodda aynı kavrama karşılık gelir.

| Ekranda / konuşmada | Kodda | Anlamı |
|---|---|---|
| Araç, plaka | `Vehicle`, `plate` | Büyük harfe çevrilmiş, boşluksuz 2–10 harf/rakam |
| Araç boyutu: Küçük / Standart / Büyük | `VehicleSize` | Araç ve park yeri için aynı ölçek |
| Kat, yer (`1-02`) | `ParkingFloor`, `ParkingSlot` | Görevlinin ayarladığı yerleşim; kat başına Küçük/Standart/Büyük adedi. İçinde araç olan kat değişmez |
| Uygun yer | `ParkingLot.eligibleSlots` | Boş ve aracın sığdığı yer (yer boyutu ≥ araç boyutu) |
| Yer seçme yöntemi | `SlotAllocationStrategy` | Uygun yerlerden birini seçme kuralı |
| Park oturumu, aktif araç | `ParkingSession`, `isActive` | Girişten çıkışa kadar olan kayıt; çıkış zamanı yoksa aktif |
| Dolu yer | (ayrı alan yok) | Aktif oturumu olan yer |
| Tarife ve büyük araç farkı | `HourlyTariff`, `ParkingSession` | Girişte tarife ve tek seferlik araç farkı saklanır. Balon ve çıkış aynı `feeFor` hesabını kullanır |
| Ücretlenen saat, ücret | `HourlyTariff.billableHours`, `feeFor` | Giriş ücreti + başlayan her saat; en az 1 saat |
| Doluluk | `OccupancyReport`, `FloorStatus` | Kat bazında ve toplam dolu/kapasite |

### Sınırın içi ve dışı
- **İçeride:** yerleşim, uygunluk, yer seçimi, oturumun açılıp kapanması, süre ve ücret hesabı, doluluk.
- **Dışarıda (uygulanmadı):** gerçek ödeme, rezervasyon, plaka tanıma, sensör, raporlama/analiz.
  Bunlardan biri eklenseydi ayrı bir bağlam adayı olurdu. Örneğin gerçek ödeme gelirse "ücret" kelimesi
  ödeme tarafında fatura, iade, vergi gibi başka anlamlar kazanır; o zaman *Billing* ayrı bir bağlam olarak
  düşünülür ve Parking Operations ona yalnızca "bu oturum için şu tutar" bilgisini verir.
  Bugün bu ayrım yapılmadı, çünkü ikinci bağlamın hiçbir kuralı yok.

### Tutarlılık sınırı
Bağlamın değişmez kuralları (invariant) ve nerede korundukları:

| Kural | Servis | Veritabanı |
|---|---|---|
| Bir plakanın en fazla bir aktif oturumu olur | `checkIn` → `ALREADY_PARKED` | `ux_active_plate` |
| Bir yerin en fazla bir aktif oturumu olur | dolu yer aday olmaz | `ux_active_slot` |
| Kapanmış oturumun ücreti vardır, aktifin yoktur | `ParkingSession.close` | `CHECK` |
| Aktif oturumun yeri yerleşimde vardır | dolu kat değiştirilemez/silinemez | açılışta kontrol |
| İçerideki araç girişteki tarifeyle öder | oturum tarifeyi saklar, çıkış onu kullanır | `entry_fee`, `hourly_rate`, `surcharge` sütunları |

Ayrıntı: [../design/persistence.md](../design/persistence.md).

---

## 6. M7 — Dağıtım kararı: tek uygulama

**Karar:** SmartPark tek bir masaüstü uygulaması olarak, görevlinin bilgisayarında, yanında tek bir SQLite
dosyasıyla çalışır. Ayrı servis, sunucu veya ağ bileşeni yoktur.

**Gerekçeler**
1. **Tek kullanıcı, tek bilgisayar.** Ölçeklenecek bir yük yok; M10'da bir tıklama 36.500 geçmiş kayıtla
   son sürümde giriş p95 16,00 ms, çıkış p95 14,40 ms sürdü ([M10](../quality/M10-response-time.md)).
2. **Giriş tek tutarlı adımdır.** "Bu plaka içeride mi", "hangi yer boş", "oturumu aç" aynı anda doğru olmalı.
   Tek süreçte bu, `synchronized` bir servis ve tek bir `INSERT` ile sağlanıyor. Bu adımlar ayrı servislere
   bölünseydi, aynı yeri iki araca vermemek için servisler arası koordinasyon gerekirdi.
3. **Bölünecek ikinci bir bağlam yok** (M6). Mikroservis sınırı genellikle bounded context sınırını izler;
   burada tek bağlam var.
4. **Kurulum ve teslim basit kalır.** Eclipse'te projeyi içe aktarıp çalıştırmak yeterli; ağ, port, kimlik
   doğrulama veya konteyner yok.

**Vazgeçilen:** parçaların ayrı ayrı ölçeklenmesi ve ayrı ayrı güncellenmesi. Birden fazla bilgisayardan
aynı anda kullanım şu an desteklenmiyor.

**Kararı ne değiştirir?** Birden fazla giriş/çıkış gişesinin aynı otoparkı aynı anda kullanması. O durumda ilk
adım mikroservis değil, aynı monoliti ortak bir veritabanı sunucusuna bağlamak olur: depolama zaten
`ParkingSessionRepository` arkasında olduğu için yalnızca yeni bir depo sınıfı yazılır, servis değişmez.

---

## 7. M8 — Dayanıklılık kalıpları: uygulanmadı (gerekçeli)

Retry, circuit breaker, timeout, bulkhead ve fallback, **ağ üzerinden başka bir servise yapılan çağrıların**
yavaşlaması veya düşmesine karşı kullanılır. SmartPark'ta böyle bir çağrı yoktur: veritabanı aynı
bilgisayardaki bir dosyadır ve aynı süreç içinden okunur. Bu kalıpları eklemek, korunacak bir şey olmadan kod
eklemek olurdu; proje kuralı gereği eklenmedi.

Bunun yerine var olan arıza durumları şöyle ele alındı:

| Durum | Davranış | Kanıt |
|---|---|---|
| Veritabanı açılamıyor / yazılamıyor | `StorageException`; Swing ve konsol işlemi başarısız sayıp anlaşılır mesaj gösterir, ekran yanlış "başarılı" göstermez | `ParkingDeskPanel`, `ConsoleApp` içinde yakalanıyor |
| Veritabanında yerleşimde olmayan bir yer var | Açılışta anlaşılır hata (yer kimliği ve dosya yolu ile) | `SqlitePersistenceTests` |
| Uygulama girişten hemen sonra aniden kapanıyor | Her işlem tek `INSERT`/`UPDATE` ve hemen commit; yeniden açılışta oturum yerinde | Elle yapılan deneme, `Runtime.halt(9)` ile ([persistence.md §4](../design/persistence.md)); otomatik testte yok |
| Aynı plaka/yer için iki aktif kayıt | Veritabanı benzersiz indeksleri reddeder | `ux_active_plate`, `ux_active_slot` |
| İkinci SmartPark aynı yerel dosyayı açıyor | Kurulum durur, ilk pencere çalışmayı sürdürür | `DatabaseLease`, `SetupBuilderTests` |
| Kayıttan sonra yenileme başarısız | Görevli kaydın yapıldığını ve görüntünün güncellenemediğini görür | `SwingDeskTests` |

**Denenmeyenler** elektrik kesintisi ve disk dolmasıdır.

**Kararı ne değiştirir?** §6'daki gibi ortak bir veritabanı sunucusuna geçilirse ağ çağrısı ortaya çıkar;
o zaman bağlantı zaman aşımı ve sınırlı sayıda yeniden deneme ilk eklenecek kalıplar olur.
