# ADR-0001: SmartPark tek bağlamlı, katmanlı (modüler) bir monolit olarak kurulur

- **Durum:** Kabul edildi
- **Tarih:** 8 Aralık 2026 (karar projenin başında uygulandı; bu kayıt kod, testler ve M10 ölçümü tamamlandıktan sonra yazıldı)
- **Karar veren:** Proje sahibi (tek kişilik ekip)
- **İlgili:** [Mimari belge](../architecture.md) §4–§7, [M10 ölçümü](../../quality/M10-response-time.md)

## Bağlam

- Kullanıcı tek bir otopark görevlisi; uygulama tek bir bilgisayarda çalışacak.
- Yük küçük: en az iki kat, birkaç düzine park yeri, günde yaklaşık 100 işlem (M10 varsayımı).
- En önemli kurallar tutarlılıkla ilgili: aynı yer iki araca verilmemeli, içerideki araç tekrar girmemeli.
  Bu kontroller ile oturumun açılması tek bir adımda doğru olmalı.
- Öncelikli kalite nitelikleri (README §1): bakım yapılabilirlik, test edilebilirlik, görevliye anlaşılır
  geri bildirim. Performans ve ölçeklenebilirlik bilinçli olarak geri planda.
- Değişmesi beklenen kurallar: park yeri seçme yöntemi (First Fit / Smallest Fit) ve tarife.
- Teslim süresi 10 gün; tek geliştirici; Eclipse'te kolayca açılıp çalışması gerekiyor.

## Karar

1. Uygulama **tek bir süreç olarak çalışan bir monolit** olacak; kalıcı kayıt aynı bilgisayardaki tek bir
   SQLite dosyasında tutulacak.
2. Tek bir bounded context olacak: **Parking Operations**. Monolitin içinde bu tek modül vardır.
3. Modülün içi teknik katmanlara ayrılacak: `domain` → `application` → (`infrastructure`, `presentation`),
   kurulum `bootstrap`'ta. Bağımlılık yalnızca içe doğru: `domain` hiçbir pakete bağlı olmayacak.
4. Değişebilecek veya dışa bağlı her şey arayüz arkasında olacak: depolama (`ParkingSessionRepository`),
   yer seçme yöntemi (`SlotAllocationStrategy`), saat (`java.time.Clock`).
5. Bağımlılık kuralları belgeyle değil testle korunacak (`ArchitectureRulesTests`).

"Modüler" kelimesi burada sınırlı bir anlama sahiptir: bugün tek modül var. Karar, ileride ikinci bir bağlam
eklenirse (ör. ödeme) onun da aynı süreç içinde **ayrı bir paket ağacı** olarak eklenmesini, ayrı bir servise
taşınmamasını öngörür.

## Değerlendirilen seçenekler

| Seçenek | Lehine | Aleyhine | Sonuç |
|---|---|---|---|
| **A. Katmanlı monolit (seçilen)** | Tek süreç ve tek `INSERT` ile tutarlılık; ekransız test; kolay kurulum | Akış birkaç sınıftan geçerek okunur | Seçildi |
| B. Katmansız masaüstü uygulaması | En az dosya, en hızlı başlangıç | Kurallar ekran koduna karışır; ekransız test edilemez; konsol ve Swing kodu kopyalar | Reddedildi |
| C. İstemci–sunucu (ayrı veritabanı sunucusu) | Birden fazla gişeyi destekler | Kurulum ve ağ yükü; bugün tek gişe var | Ertelendi |
| D. Mikroservisler (ör. tahsis, oturum, ücret ayrı servis) | Parçalar ayrı ölçeklenir ve güncellenir | Tek tutarlı adım servisler arasında bölünür: çift yer vermeyi engellemek için dağıtık kilit veya telafi gerekir. Ağ hataları için dayanıklılık kalıpları gerekir. Tek bağlam olduğu için doğal bir bölme sınırı yok | Reddedildi |

## Sonuçlar

**Olumlu (gerçekleşen)**
- Aynı davranış testleri hem bellek hem SQLite deposuyla geçiyor; SQLite eklenirken `ParkingService` hiç
  değişmedi. Swing eklenirken yalnızca kat görünümü için `floorStatus()` eklendi.
- Yeni yer seçme yöntemi yeni bir sınıfla ekleniyor (First Fit / Smallest Fit karşılaştırması: 1/2 ve 2/2).
- Tutarlılık iki katmanda korunuyor: servis kuralları ve veritabanı benzersiz indeksleri.
- Performans hedefi karşılandı: M10'da 36.500 geçmiş kayıtla bir tıklamanın p95 süresi 11,3 ms (hedef ≤ 100 ms).
- Dayanıklılık kalıplarına (M8) gerek kalmadı, çünkü ağ çağrısı yok.
- Testler (`a756c2f` sürümünde): 91/91 başarılı (4'ü bağımlılık kuralları).
- Kat/yer sayıları ve tarife sonradan görevli tarafından ayarlanabilir hale getirildi. Değişiklik servis, depolar ve
  yeni bir ayarlar paneliyle sınırlı kaldı; katman kuralları değişmedi, tahsis stratejilerine dokunulmadı.

**Olumsuz (kabul edilen)**
- Aynı otoparkı birden fazla bilgisayardan aynı anda kullanmak mümkün değil.
- Parçalar ayrı ayrı güncellenemez; her değişiklik tüm uygulamanın yeniden dağıtılmasını gerektirir.
- Katmanlar akışı uzatır; küçük bir değişiklik birkaç dosyaya dokunabilir.
- Gevşek katmanlama: ekranlar bazı alan tiplerini (`VehicleSize`, `ParkingException`) doğrudan kullanıyor.

## Kararı yeniden açma koşulları

- **Birden fazla gişe aynı otoparkı kullanacaksa** → önce seçenek C: aynı monolit, ortak bir veritabanı
  sunucusu, yeni bir `ParkingSessionRepository` uygulaması. Ağ çağrısı ortaya çıktığı için zaman aşımı ve
  sınırlı yeniden deneme eklenir.
- **Gerçek ödeme veya rezervasyon kapsama girerse** → ayrı bir bounded context, önce aynı süreç içinde ayrı
  paket ağacı olarak.
- **Ölçülen yanıt süresi hedefi aşarsa** → önce ölçüm ve sorgu düzeltmesi (M10'da yapıldığı gibi), mimari
  değişiklik değil.
