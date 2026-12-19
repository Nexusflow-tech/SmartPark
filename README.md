# SmartPark — A Modular Parking Management System with Pluggable Allocation Strategies

Software Design and Architecture dönem projesi · Son teslim: **18 Aralık 2026**

**Sunum günü 21 Aralık 2026 Pazartesi.** Demo saati tekrarlanabilirlik için 15 Aralık'tan başlar.

> **Durum (sunum sürümü):** Konsol çekirdeği, iki tahsis stratejisi, Swing görevli ekranı ve SQLite kalıcı
> kaydı çalışıyor; katlar, kat başına yer sayıları ve tarife (giriş ücreti dahil) görevli ekranından ayarlanıyor.
> 106/106 kontrol geçiyor. M10 ölçüldü; mimari belge, ADR ve diyagramlar yazıldı.
> Önceki sürümle (`a756c2f`) temiz kurulum testi tekrarlandı ve geçti ([kayıt](docs/evidence/clean-install.md)).
> Sunum metni: [docs/presentation/sunum-metni.md](docs/presentation/sunum-metni.md). Eclipse içe aktarımı ve fiziksel projeksiyon denenmedi.

**Sunum için** `SmartPark-Sunum.bat` dosyasını açın. Araç üzerinde bekleyerek giriş saatini, süreyi ve
anlık ücreti görebilirsiniz. Tutar çıkışta yeniden hesaplanır. Kısa ekranlarda kompakt düzen otomatik
açılır. [1024 × 640 sunum görünümü](docs/images/swing-compact.png) ve
[son ölçüm](docs/quality/M10-response-time.md) belgelenmiştir.

![Swing görevli ekranı](docs/images/swing-desk.png)

![Ortak yoldan üst ve alt sıraya park eden araçlar](docs/images/parking-motion.gif)

Yeni otoparkta üç kat ve toplam 30 yer var. Her katta 01–02 küçük, 03–08 standart, 09–10 büyük araçlara uygundur.
Her katta **01–05** üstte, **06–10** altta görünür. İki sıra ortadaki yolu paylaşır.
Kat sekmeleri dolulukları gösterir. Giriş ve çıkışta ilgili kat otomatik açılır.
Mevcut SQLite dosyasındaki yerleşim korunur.
Hareket yalnızca başarılı kayıttan sonra oynatılır. Doluluk hemen güncellenir.
Yeni bir işlem veya ayar değişikliği sırasında önceki animasyon kesilir ve güncel plan gösterilir.

Üstteki kartlar kapasiteyi, boş ve dolu yer sayısını ve doluluk oranını gösterir.
Giriş için plaka ve araç boyutu seçilir. Çıkış için dolu bir yere tıklayabilir
veya Tab ile yerin üzerine gelip Enter'a basabilirsiniz. Plakayı kontrol ettikten sonra
**Çıkış Yap** düğmesine basın. Kat ve tarife ayarları sağ üsttedir.

<details><summary>Üç katlı plan ve kat ayarları</summary>

![Üç katlı görevli ekranı](docs/images/swing-desk-3-floors.png)
![Kat ve tarife ayarları](docs/images/swing-settings.png)

</details>

---

## 1. Kısa tasarım özeti (M1)

### Problem
Çok katlı tek bir otoparkta görevli, gelen araca hangi yeri vereceğini ve çıkan aracın ne ödeyeceğini
elle takip ediyor. Hatalar: aynı yerin iki araca verilmesi, içerideki aracın tekrar kaydedilmesi,
büyük yerlerin küçük araçlarla dolup büyük araçların geri çevrilmesi.

### Kapsam
- Katlar ve her kattaki **Küçük / Standart / Büyük** yer sayısı görevli ekranından ayarlanır
  (varsayılan: 3 kat × 10 yer; bir katta en fazla 200 yer, en fazla 20 kat).
- Giriş: plaka + boyut → sistem uygun boş yeri seçer, kat ve yer numarasını gösterir.
- Çıkış: plaka → aktif oturum bulunur, süre ve ücret hesaplanır, yer boşalır.
- Kat bazında ve toplam doluluk.
- Tarife görevli tarafından yazılır: isteğe bağlı **giriş ücreti** + **saatlik ücret**.
- Kat ve tarife ayarları Swing ekranındadır (*Kat ve Tarife Ayarları…*); konsol menüsünde yoktur.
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
4. **Kat ve tarife ayarı** — Görevli kat ekler, boş bir katın yer sayılarını değiştirir veya boş katı siler;
   giriş ücretini ve saatlik ücreti değiştirir → değişiklik kaydedilir *veya* sebep gösterilir
   (kat boş değil / son kat silinemez / geçersiz tutar).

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
5. **Kalıcı kayıt yerel SQLite dosyasında; tutarlılık iki katmanda.** Servis kuralları kontrol eder,
   veritabanındaki kısmi benzersiz indeksler "aynı yer/aynı plaka iki aktif oturum" durumunu dosya düzeyinde
   de imkânsız kılar. Ayrıntı: [docs/design/persistence.md](docs/design/persistence.md).
   *Bedel:* tek harici bağımlılık (`lib/sqlite-jdbc`, 12 MB).
6. **Yerleşim ve tarife ayarlanabilir, ama içerideki araçları asla etkilemez.**
   Yeni kat her zaman eklenebilir; var olan bir kat yalnızca içinde araç yokken değiştirilir veya silinir
   (dolu bir yer kaybolamaz). Her park oturumu **girişteki tarifeyi** kendisiyle saklar; görevli tarifeyi
   değiştirse de içerideki müşteri girdiği andaki fiyattan öder. Değişiklik önce kaydedilir, sonra ekrana yansır.
   *Bedel:* oturum tablosunda tarife ve yer boyutu tekrar saklanır; eski veritabanı dosyaları açılışta dönüştürülür.

### Kayıt hangi koşullarda korunur (özet)
- Varsayılan çalıştırmada her başarılı giriş/çıkış ve her kat/tarife değişikliği, ekranda gösterilmeden önce
  `smartpark.db` dosyasına yazılır.
  Normal kapanış ve ani sonlanma sonrası yeniden açılışta aktif oturumlar bulundu (denendi).
- `--demo` ve `--memory` modları bilinçli olarak **kalıcı değildir**.
- Dosya çalışma klasöründe oluşur (Eclipse'te proje kökü); başka klasörden başlatmak başka bir dosya açar.
  Açılışta tam yol ekranda gösterilir. Elektrik kesintisi senaryosu denenmedi.

### Tarife
- **Toplam = giriş ücreti + ücretlenen saat × saatlik ücret + araç boyutu farkı.** En az bir saat alınır. Giriş ve saatlik ücretleri görevli belirler
  (*Kat ve Tarife Ayarları…*). Giriş ücreti 0 olabilir; saatlik ücret 0'dan büyük olmalı; en fazla 2 ondalık.
- Yeni kurulumda ve sunum modunda küçük ve standart araçlar için **ilk saat toplam 200 TL, sonraki her başlayan saat 25 TL**.
  Sabit giriş bedeli 175 TL ile ilk 25 TL toplam 200 TL eder. 60 dakika 200 TL, 61 ve 120 dakika 225 TL, 121 dakika 250 TL tutar.
- **Büyük araçlara oturum başına bir kez 50 TL eklenir.** 60 dakika 250 TL, 61 ve 120 dakika 275 TL, 121 dakika 300 TL tutar.
  Büyük yere park eden küçük veya standart araç ek ücret ödemez. Değişiklikten önce açılmış oturumlar eski ücretini korur.
- Kayıtlı ayarlar korunur. Eski dosyada yeni fiyatlara geçmek için **Kat ve Tarife Ayarları → Otopark tarifesini doldur → Tarifeyi Kaydet** adımlarını uygulayın.
- Süre önce tam dakikaya **aşağı** yuvarlanır (saniyeler sayılmaz), sonra kısmi saat **yukarı** yuvarlanır.
- Saat örnekleri: 0 dk → 1 saat · 59 dk → 1 saat · **60 dk → 1 saat** · 60 dk 59 sn → 1 saat · **61 dk → 2 saat** · 120 dk → 2 saat · 121 dk → 3 saat
  (`HourlyTariffTests`).
- Giriş ücretiyle örnek (giriş 10 TL, saatlik 25 TL): 0 dk → 35,00 · 60 dk → 35,00 · 61 dk → 60,00 TL (`SettingsTests`).
- Sistem saati girişten gerideyse çıkış reddedilir. Oturum açık kalır. Tarih ve saat düzeltildikten sonra çıkış tekrar denenebilir.
- Tarife değişince içerideki araç **girişteki** tarifeyle öder; yeni tarife yalnızca sonraki girişlere uygulanır.

---

## 2. Proje yapısı (katmanlı monolit)

```
SmartPark/
├─ src/com/smartpark/
│  ├─ domain/                 Alan modeli ve kurallar (Swing, veritabanı bilmez)
│  │  ├─ VehicleSize, Vehicle, ParkingSlot, ParkingFloor, ParkingLot
│  │  ├─ ParkingSession, HourlyTariff, ParkingException
│  │  └─ allocation/          SlotAllocationStrategy, FirstFitStrategy, SmallestFitStrategy
│  ├─ application/            Kullanım senaryoları: ParkingService (giriş, çıkış, doluluk, kat görünümü;
│  │                          kat/tarife ayarları; arayüzler için Facade rolü), ParkingSessionRepository ve
│  │                          ParkingSettingsRepository (depolama sınırları), ParkingSettings, sonuç tipleri
│  ├─ infrastructure/         Bellek ve SQLite depoları (oturumlar + yerleşim/tarife), ManualClock, DemoLayouts
│  ├─ bootstrap/              SmartParkSetup (Builder: uygulamayı kurar, seçenekleri doğrular), SmartParkApp
│  └─ presentation/
│     ├─ console/             ConsoleApp (görevli menüsü), ScriptedDemo, StrategyComparisonDemo
│     └─ swing/               SmartParkSwingApp, ParkingDeskPanel (formlar), FloorMapPanel, DemoClockBar,
│                             SettingsPanel (kat ve tarife ayarları)
├─ test/com/smartpark/        AllTests + davranış (bellek ve SQLite ile), tarife, strateji, kat görünümü,
│                             Swing (headless), kalıcılık, kurulum, ayarlar ve katman bağımlılık kontrolleri
├─ lib/                       sqlite-jdbc-3.54.1.0.jar (tek harici bağımlılık)
├─ docs/
│  ├─ architecture/           Mimari belge (M5–M8, C4 diyagramları) ve adr/ (M9)
│  ├─ presentation/           Sunum metni ve olası sorular
│  ├─ refactor/               SOLID önce/sonra kaydı ve diff
│  ├─ design/patterns.md      Kalıplar (Strategy, Facade, Builder) ve reddedilen alternatifler
│  ├─ design/persistence.md   SQLite şeması, tutarlılık kuralları, kaydın korunduğu koşullar
│  ├─ quality/                M10 yanıt süresi senaryosu, hedef, önce/sonra ölçümleri
│  ├─ images/                 Ekran görüntüleri
│  └─ evidence/               Derleme/test/demo çıktılarının ham kayıtları
├─ build.ps1                  Komut satırından derle + test + demo
└─ .project, .classpath       Eclipse proje dosyaları
```

Konsol ve Swing aynı `ParkingService` işlemlerini kullanır; iş kuralı arayüz koduna yazılmaz.
Bağımlılık yönü tek yönlüdür: `presentation → application → domain`; `infrastructure`, `application`'daki
arayüzü uygular; `bootstrap` hepsini birleştirip uygulamayı kurar. Bu yön `ArchitectureRulesTests` ile test edilir.
Diyagramlar ve gerekçeler: [docs/architecture/architecture.md](docs/architecture/architecture.md). Bounded context: tek bir **Parking Operations** bağlamı (araç, park yeri, oturum,
uygunluk, ücret). Paketler teknik katmanlardır, ayrı bounded context değildir.

---

## 3. Çalıştırma

Windows başlatıcısı önce `JAVA_HOME` dizinine, ardından kayıtlı Oracle JDK sürümlerine, son olarak PATH’e bakar.
Gereken: JDK 21 veya üstü (geliştirme makinesinde Temurin 25 kullanıldı; kod Java 21 seviyesinde derlenir).
GitHub'dan yeni bir klasöre indirip bu adımlarla çalıştırma denendi: [docs/evidence/clean-install.md](docs/evidence/clean-install.md).
Tek harici kütüphane SQLite sürücüsüdür ve `lib/` klasöründe depoyla birlikte gelir (indirme gerekmez).

### En kolay yol: çift tıklama (Windows)
- **`SmartPark.bat`** → görevli ekranı açılır; kayıtlar bu klasördeki `smartpark.db` dosyasında saklanır.
- **`SmartPark-Sunum.bat`** → sunum modu (`--demo`): saat 15.12.2026 09:00, +15 dk / +1 saat düğmeleri, kayıt kalıcı değil.

Kalıcı modda aynı yerel veritabanını ikinci bir SmartPark açamaz. Yanındaki `.lock` dosyası
kapanıştan sonra kalabilir. Dosyanın varlığı tek başına kilit anlamına gelmez.

İlk açılışta `out/` klasörü yoksa program önce `build.ps1` ile derlenir ve testler çalışır (bir kez, yaklaşık
yarım dakika). Kod değiştirildiyse önce `build.ps1`'i yeniden çalıştırın; kısayol eski derlemeyi açar.

### Eclipse'te
1. **File → Import… → General → Existing Projects into Workspace → Next**.
2. *Select root directory*: bu `SmartPark` klasörü → **Finish**.
3. Proje Java 21 seviyesindedir. Eclipse'te yalnızca JDK 25 tanımlıysa onu kullanır (gerekirse
   *Project → Properties → Java Build Path → Libraries → JRE System Library → Edit* ile kurulu JDK'yı seçin).
4. Çalıştırma (sağ tık → **Run As → Java Application**):
   | Ne | Sınıf | Argüman |
   |---|---|---|
   | Testler | `test/com/smartpark/AllTests.java` | — |
   | **Swing görevli ekranı** | `presentation/swing/SmartParkSwingApp.java` | — (sistem saati, kayıt `smartpark.db`) |
   | Swing, sunum modu | `SmartParkSwingApp.java` | `--demo` (saat ileri alma düğmeleri; kayıt bellekte) |
   | Görevli konsolu (etkileşimli) | `presentation/console/ConsoleApp.java` | — (kayıt `smartpark.db`) |
   | Tekrarlanabilir demo + strateji karşılaştırması | `ConsoleApp.java` | `--demo` (*Run Configurations… → Arguments*) |
   Diğer seçenekler (Swing ve konsol için aynı): `--first-fit`, `--memory` (kalıcı değil), `--db=<dosya>`.
5. Türkçe karakterler bozuk görünürse: *Run Configurations → Common → Encoding → UTF-8*.
6. Konsolda `WARNING: A restricted method ... System::load` görülürse bu yalnızca JDK 24+ uyarısıdır;
   kaldırmak için *Run Configurations → Arguments → VM arguments*: `--enable-native-access=ALL-UNNAMED`.
7. `lib/sqlite-jdbc-3.54.1.0.jar` sınıf yolunda değilse (*Build Path*'te görünmüyorsa): jar'a sağ tık →
   *Build Path → Add to Build Path*.

### Komut satırında (PowerShell)

`java -version` ve `javac -version` ile JDK 21+ seçildiğini kontrol edin. Komutlar yanıt vermezse
veya farklı sürümler gelirse kurulu JDK yolunu bu PowerShell oturumunda öne alın. Örneğin
`$env:Path="C:\Program Files\Java\jdk-25.0.2\bin;$env:Path"` çalıştırıp sürümleri yeniden kontrol edin.

```powershell
powershell -ExecutionPolicy Bypass -File build.ps1
```
Derler, tüm kontrolleri çalıştırır (hata varsa durur) ve konsol `--demo` senaryosunu oynatır.
Swing ekranını komut satırından açmak için (önce `build.ps1` çalışmış olmalı):
```powershell
java --enable-native-access=ALL-UNNAMED -cp "out;lib\sqlite-jdbc-3.54.1.0.jar" com.smartpark.presentation.swing.SmartParkSwingApp
```
Ekran görüntüsünü yeniden üretmek için:
```powershell
java -cp out com.smartpark.presentation.swing.SwingSnapshot docs/images/swing-desk.png
```

---

## 4. Demo sırası (sunum için)

1. `AllTests` → **106 başarılı, 0 başarısız** (Swing kontrolleri pencere açmadan çalışır).
2. **Swing, `--demo`** (saat 15.12.2026 09:00):
   `34ABC123` Standart → *Kat 1 / Yer 03*, planda araç ve plaka görünür, doluluk 1/30 →
   aynı plakayı tekrar gir → kırmızı hata mesajı →
   altı Büyük araç gir, yedinci Büyük araç → "uygun boş yer yok" ve boş yerlerin dökümü →
   **+1 saat** → Kat 1 sekmesine geç, plandaki `34ABC123` aracına tıkla, Çıkış Yap → **200.00 TL** →
   **+15 dk** → alt sıradan 09:00'da giren Büyük aracı 75 dk sonra çıkar → 2 saat ve 50 TL fark, **275.00 TL** → doluluk ve kat görünümü güncellenir.
2b. **Ayarlar** (aynı pencerede, *Kat ve Tarife Ayarları…*):
   giriş ücreti **10**, saatlik **30** → *Tarifeyi Kaydet* → Küçük 10, Standart 15, Büyük 5 → *Yeni Kat Ekle* →
   pencereyi kapat → **Kat 4 (30 yer)** sekmesi ve plan altında yeni tarife görünür → yeni bir Standart araç gir, **+1 saat**, çıkar →
   **giriş 10.00 TL + 1 saat × 30.00 TL = 40.00 TL**; tarife değişmeden önce girmiş araç hâlâ eski tarifeyle öder →
   ayarlarda dolu Kat 1'i seçip *Seçili Katı Sil* → "Kat 1 boş değil (içeride … araç var)".
3. `ConsoleApp --demo` (aynı kurallar, sabit çıktı):
   giriş ×3 → aynı aracın tekrar girişi reddedilir → dört büyük araç daha girer → büyük yerler doluyken büyük araç reddedilir
   (boş küçük/standart yerler ve kural gösterilir) → 60 dk'da standart araç çıkışı **200,00 TL** → 61 dk'da büyük araç çıkışı **275,00 TL**
   → doluluk güncellenir → bekleyen büyük araç boşalan yere girer → çıkmış ve bilinmeyen araç için açıklayıcı hata.
4. Strateji karşılaştırması: **First Fit 1/2, Smallest Fit 2/2**.
5. **Kalıcılık:** PowerShell içinde yeni bir dosya adıyla `.\SmartPark.bat --db=prova.db` çalıştır → iki araç gir → pencereyi kapat → aynı komutla yeniden aç: kutucuklar ve doluluk
   aynı; aynı plakayla giriş "zaten otoparkta" der. Mevcut `smartpark.db` dosyasını koruyun.

---

## 5. Ders maddeleri — durum

| Modül | Durum | Kanıt |
|---|---|---|
| M1 Kalite nitelikleri | Bu README | §1 |
| M2 SOLID + yapı | **Tamam** | [docs/refactor/SOLID-before-after.md](docs/refactor/SOLID-before-after.md) |
| M3 Yaratımsal/yapısal kalıp (≥2) | **Tamam** (2/2) | Facade (rol: `ParkingService`), Builder (`SmartParkSetup`) — [docs/design/patterns.md](docs/design/patterns.md) |
| M4 Strategy | **Tamam** | `domain/allocation`, `AllocationStrategyTests` |
| M5 Mimari stil | **Tamam** | Katmanlı monolit; alternatifler ve bileşen diyagramı: [architecture.md §3–4](docs/architecture/architecture.md); yön `ArchitectureRulesTests` ile korunur |
| M6 Bounded context | **Tamam** | Tek bağlam *Parking Operations*, ortak dil sözlüğü, sınırın dışı: [architecture.md §5](docs/architecture/architecture.md) |
| M7 Dağıtım kararı | **Tamam** | Tek uygulama + yerel SQLite; kararı ne değiştirir: [architecture.md §6](docs/architecture/architecture.md) |
| M8 Resilience | Uygulanmadı (gerekçeli) | Ağ çağrısı yok; mevcut arıza durumları ve denenmeyenler: [architecture.md §7](docs/architecture/architecture.md) |
| M9 ADR | **Tamam** | [ADR-0001: tek bağlamlı katmanlı monolit](docs/architecture/adr/0001-katmanli-monolit.md) |
| M10 Ölçülebilir senaryo | **Tamam** | [docs/quality/M10-response-time.md](docs/quality/M10-response-time.md): hedef (p95 ≤ 100 ms) ölçümden önce commit'lendi; önce 19,4 ms, indeks refactor'ı sonrası 11,3 ms; 30 yerlik sürümde giriş p95 16,00 ms, çıkış p95 14,40 ms |

---

## 6. Takvim

Proje 8 Aralık'ta başladığı için takvim sıkıştırıldı.

| Tarih | Hedef | Durum |
|---|---|---|
| 8 Ara | Konsol çekirdeği + iki strateji + SOLID kaydı | ✅ |
| 9–11 Ara | Swing: giriş–çıkış formu, kat görünümü, doluluk, ücret | ✅ (8 Ara'da bitti) |
| 12–14 Ara | SQLite kalıcı kayıt + yeniden açılış doğrulaması | ✅ (8 Ara'da bitti) |
| 12–14 Ara | M10 ölçülebilir kalite senaryosu | ✅ (8 Ara'da bitti) |
| 15 Ara | **Özellik dondurma** | ✅ (son özellik 8 Ara'da eklendi) |
| 16–17 Ara | ADR, mimari belge, C4/bileşen diyagramı | ✅ (8 Ara'da bitti) |
| 16–17 Ara | Temiz kurulum testi (komut satırı) | ✅ (8 Ara'da bitti) |
| 16–19 Ara | Önceki sürümle temiz kurulum testi, sunum metni | ✅ (19 Ara) |
| 16–17 Ara | Eclipse'te içe aktarma kontrolü, prova | Öğrencide (kontrol listesi: [clean-install.md](docs/evidence/clean-install.md)) |
| 18 Ara | **Teslim** | |

Süre daralırsa öncelik sırası: çalışan giriş–çıkış → mimari kanıt → testler. Görsel süsler ve ek özellikler önce çıkarılır.
