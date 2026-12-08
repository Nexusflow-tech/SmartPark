# SmartPark — A Modular Parking Management System with Pluggable Allocation Strategies

Software Design and Architecture dönem projesi · Son teslim: **18 Aralık 2026**

> **Durum (8 Aralık 2026):** Konsol çekirdeği ve iki tahsis stratejisi çalışıyor, 29/29 kontrol geçiyor.
> Swing ekranı ve SQLite kalıcı kaydı henüz yok (bkz. [Takvim](#takvim)).

---

## 1. Kısa tasarım özeti (M1)

### Problem
Çok katlı tek bir otoparkta görevli, gelen araca hangi yeri vereceğini ve çıkan aracın ne ödeyeceğini
elle takip ediyor. Hatalar: aynı yerin iki araca verilmesi, içerideki aracın tekrar kaydedilmesi,
büyük yerlerin küçük araçlarla dolup büyük araçların geri çevrilmesi.

### Kapsam
- Önceden tanımlı en az iki kat; park yerleri **Küçük / Standart / Büyük**.
- Giriş: plaka + boyut → sistem uygun boş yeri seçer, kat ve yer numarasını gösterir.
- Çıkış: plaka → aktif oturum bulunur, süre ve ücret hesaplanır, yer boşalır.
- Kat bazında ve toplam doluluk.
- İki tahsis yöntemi: **First Fit** ve **Smallest Fit**.

**Kapsam dışı:** rezervasyon, plaka tanıma, sensör, gerçek ödeme, bulut, mobil, makine öğrenmesi,
dinamik fiyatlandırma, geniş veri analizi. Doluluk yalnızca uygulamanın kaydettiği işlemlerin sonucudur.

### Paydaşlar
| Paydaş | Beklentisi |
|---|---|
| Otopark görevlisi (birincil kullanıcı) | Hızlı giriş–çıkış, hatanın sebebini anlaşılır görmek |
| Otopark işletmecisi | Doğru ücret, yerlerin verimli kullanılması |
| Geliştirici / bakımcı (ve ders değerlendiricisi) | Kuralları değiştirmesi ve test etmesi kolay kod |

### Ana kullanım senaryoları
1. **Araç girişi** — Görevli plaka ve boyut girer → yer atanır *veya* sebep gösterilir
   (araç zaten içeride / uygun boş yer yok — boş yerler ve kural açıklanır / geçersiz plaka).
2. **Araç çıkışı** — Görevli plaka girer → süre, ücretlenen saat ve ücret gösterilir, yer boşalır
   *veya* sebep gösterilir (bu plakayla giriş yok / araç şu saatte zaten çıkmış).
3. **Doluluk sorgusu** — Kat bazında ve toplam dolu/kapasite.

### Öncelikli kalite nitelikleri

| Nitelik | Neden öncelikli | Koddaki karşılığı | Fayda | Maliyet |
|---|---|---|---|---|
| **Bakım yapılabilirlik** | Tahsis kuralı ve tarife değişebilecek kurallar | Katmanlı paketler; tahsis `SlotAllocationStrategy` arkasında; depolama `ParkingSessionRepository` arkasında | Yeni yöntem yeni bir sınıfla eklenir, servis değişmez | Daha fazla dosya; akış birkaç sınıf üzerinden okunur |
| **Test edilebilirlik** | Kuralların kanıtla gösterilmesi dersin önceliği | Saat dışarıdan verilir (`Clock` / `ManualClock`); iş kuralları Swing'i ve veritabanını bilmez | Tarife ve tam saat sınırı saniyeler içinde, gerçek zamanı beklemeden test edilir | Kurucu parametreleri arttı |
| **Görevli için anlaşılır geri bildirim** | Görevli kod okuyamaz; "hata" değil "neden" görmeli | `ParkingException` = sebep kodu (`Reason`) + Türkçe açıklama | Arayüz mesajı doğrudan gösterir; testler sebep koduna bakar | Mesaj metinleri iş katmanında; çok dilli olmak istenirse taşınmalı |

Bilinçli olarak geri planda: performans/ölçeklenebilirlik (tek görevli, birkaç düzine yer),
güvenlik/yetkilendirme (tek bilgisayar, tek kullanıcı), erişilebilirlik ve görsel tasarım.

### Önemli tasarım kararları (sunumda anlatılacak)
1. **Yerin dolu olup olmadığı ayrı tutulmaz, aktif oturumdan hesaplanır.**
   `ParkingSlot` değişmezdir; bir yer, ona ait açık bir `ParkingSession` varsa doludur. Böylece
   "yer dolu görünüyor ama oturum yok" çelişkisi oluşamaz; çıkışta oturum kapanınca yer kendiliğinden boşalır.
   *Bedel:* doluluk her sorguda aktif oturumlardan hesaplanır (bu boyutta önemsiz).
2. **Uygunluk ortak, seçim değişken.** `ParkingLot.eligibleSlots` boş ve sığan yerleri sabit liste sırasıyla
   verir; strateji yalnızca bu adaylardan birini seçer ve hiçbir şeyi değiştirmez.
3. **Zaman `java.time`, para `BigDecimal`.** Kayan noktalı sayılarda 0.1 + 0.2 ≠ 0.3 sorunu paraya yansımasın diye.
4. **Test için harici kütüphane yok.** JUnit indirmeden, yalnızca JDK ile çalışan küçük bir kontrol yardımcısı
   (`test/com/smartpark/Check.java`). *Bedel:* JUnit'in raporlama ve IDE entegrasyonu yok.

### Örnek tarife
- **Başlayan her saat 25,00 TL, en az 1 saat.**
- Süre önce tam dakikaya **aşağı** yuvarlanır (saniyeler sayılmaz), sonra kısmi saat **yukarı** yuvarlanır.
- Örnekler: 0 dk → 1 saat · 59 dk → 1 saat · **60 dk → 1 saat** · 60 dk 59 sn → 1 saat · **61 dk → 2 saat** · 120 dk → 2 saat · 121 dk → 3 saat.
  Hepsi `HourlyTariffTests` içinde test edilir.

---

## 2. Proje yapısı (katmanlı monolit)

```
SmartPark/
├─ src/com/smartpark/
│  ├─ domain/                 Alan modeli ve kurallar (Swing, veritabanı bilmez)
│  │  ├─ VehicleSize, Vehicle, ParkingSlot, ParkingFloor, ParkingLot
│  │  ├─ ParkingSession, HourlyTariff, ParkingException
│  │  └─ allocation/          SlotAllocationStrategy, FirstFitStrategy, SmallestFitStrategy
│  ├─ application/            Kullanım senaryoları: ParkingService (giriş, çıkış, doluluk),
│  │                          ParkingSessionRepository (depolama sınırı), sonuç tipleri
│  ├─ infrastructure/         InMemoryParkingSessionRepository, ManualClock, DemoLayouts
│  └─ presentation/console/   ConsoleApp (görevli menüsü), ScriptedDemo, StrategyComparisonDemo
├─ test/com/smartpark/        AllTests + davranış, tarife ve strateji kontrolleri
├─ docs/
│  ├─ refactor/               SOLID önce/sonra kaydı ve diff
│  └─ evidence/               Derleme/test/demo çıktılarının ham kayıtları
├─ build.ps1                  Komut satırından derle + test + demo
└─ .project, .classpath       Eclipse proje dosyaları
```

Bağımlılık yönü tek yönlüdür: `presentation → application → domain`; `infrastructure`, `application`'daki
arayüzü uygular. Bounded context: tek bir **Parking Operations** bağlamı (araç, park yeri, oturum,
uygunluk, ücret). Paketler teknik katmanlardır, ayrı bounded context değildir.

---

## 3. Çalıştırma

Gereken: JDK 21 veya üstü (geliştirme makinesinde Temurin 25 kullanıldı; kod Java 21 seviyesinde derlenir).
Harici kütüphane yok.

### Eclipse'te
1. **File → Import… → General → Existing Projects into Workspace → Next**.
2. *Select root directory*: bu `SmartPark` klasörü → **Finish**.
3. Proje Java 21 seviyesindedir. Eclipse'te yalnızca JDK 25 tanımlıysa onu kullanır (gerekirse
   *Project → Properties → Java Build Path → Libraries → JRE System Library → Edit* ile kurulu JDK'yı seçin).
4. Çalıştırma (sağ tık → **Run As → Java Application**):
   | Ne | Sınıf | Argüman |
   |---|---|---|
   | Testler | `test/com/smartpark/AllTests.java` | — |
   | Görevli konsolu (etkileşimli) | `presentation/console/ConsoleApp.java` | — |
   | Tekrarlanabilir demo + strateji karşılaştırması | `ConsoleApp.java` | `--demo` (*Run Configurations… → Arguments*) |
5. Türkçe karakterler bozuk görünürse: *Run Configurations → Common → Encoding → UTF-8*.

### Komut satırında (PowerShell)
```powershell
powershell -ExecutionPolicy Bypass -File build.ps1
```
Derler, tüm kontrolleri çalıştırır (hata varsa durur) ve `--demo` senaryosunu oynatır.

---

## 4. Demo sırası (sunum için)

1. `AllTests` → **29 başarılı, 0 başarısız**.
2. `ConsoleApp --demo`:
   giriş ×3 → aynı aracın tekrar girişi reddedilir → büyük yerler doluyken büyük araç reddedilir
   (boş küçük/standart yerler ve kural gösterilir) → 60 dk'da çıkış **25,00 TL** → 61 dk'da çıkış **50,00 TL**
   → doluluk güncellenir → bekleyen büyük araç boşalan yere girer → çıkmış ve bilinmeyen araç için açıklayıcı hata.
3. Strateji karşılaştırması: **First Fit 1/2, Smallest Fit 2/2**.
4. `ConsoleApp` (etkileşimli): seyircinin söylediği bir plakayla giriş ve çıkış.

---

## 5. Ders maddeleri — durum

| Modül | Durum | Kanıt |
|---|---|---|
| M1 Kalite nitelikleri | Bu README | §1 |
| M2 SOLID + yapı | **Tamam** | [docs/refactor/SOLID-before-after.md](docs/refactor/SOLID-before-after.md) |
| M3 Yaratımsal/yapısal kalıp (≥2) | Planlandı | Swing aşamasında Facade ihtiyacı değerlendirilecek; ikinci kalıp gerekçesiyle seçilecek |
| M4 Strategy | **Tamam** | `domain/allocation`, `AllocationStrategyTests` |
| M5 Mimari stil | Kısmen | Katmanlı monolit kuruldu; gerekçe/alternatifler belgesi yazılacak |
| M6 Bounded context | Kısmen | §2'de tanımlandı; mimari belgede genişletilecek |
| M7 Dağıtım kararı | Planlandı | Tek uygulama; ADR ile birlikte |
| M8 Resilience | Uygulanmadı (gerekçeli) | Servisler arası/harici ağ çağrısı yok |
| M9 ADR | Planlandı | Modüler/katmanlı monolit kararı |
| M10 Ölçülebilir senaryo | Planlandı | Hedef, ölçümden önce yazılacak |

---

## 6. Takvim

Proje 8 Aralık'ta başladığı için takvim sıkıştırıldı.

| Tarih | Hedef | Durum |
|---|---|---|
| 8 Ara | Konsol çekirdeği + iki strateji + SOLID kaydı | ✅ |
| 9–11 Ara | Swing: giriş–çıkış formu, kat görünümü, doluluk, ücret | ⏳ |
| 12–14 Ara | SQLite kalıcı kayıt + yeniden açılış doğrulaması; M10 ölçümü | ⏳ |
| 15 Ara | **Özellik dondurma** | |
| 16–17 Ara | ADR, mimari belge, C4/bileşen diyagramı, temiz kurulum testi, prova | |
| 18 Ara | **Teslim** | |

Süre daralırsa öncelik sırası: çalışan giriş–çıkış → mimari kanıt → testler. Görsel süsler ve ek özellikler önce çıkarılır.
