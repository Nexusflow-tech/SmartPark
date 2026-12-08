# M10 — Ölçülebilir kalite senaryosu: görevli ekranında giriş/çıkış yanıt süresi

> **Bu belgenin 1–4. bölümleri ölçüm yapılmadan önce yazıldı ve ayrı bir commit olarak kaydedildi.**
> Hedefler sonuçlara bakılarak değiştirilmez. Sonuçlar 5. bölüme ölçümden sonra eklenir.

## 1. Neden bu senaryo

Strategy refactor'ı (M2/M4) bakım yapılabilirlikle ilgiliydi. Bu senaryo ondan bağımsız bir nitelik
olan **yanıt verebilirliği** (performance / responsiveness) ölçer.

Gerekçe: SQLite aşamasında depo, basitlik için **her sorguda yeni bir veritabanı bağlantısı** açacak şekilde
yazıldı ve tek bir "Giriş Yap" tıklaması servisi ve ekran yenilemesini çalıştırarak veritabanını birkaç kez
okuyor. Ayrıca proje klasörü OneDrive ile eşitlenen bir klasörde. Tasarımın görevliyi bekletip
bekletmediği ölçülmeden bilinmiyor. Kayıt sayısı zamanla büyüdüğü için, birikmiş geçmişin etkisi de görülmeli.

## 2. Kalite senaryosu (altı parça)

| Parça | Değer |
|---|---|
| **Kaynak** | Otopark görevlisi |
| **Uyarı (stimulus)** | Swing ekranında "Giriş Yap" veya "Çıkış Yap" düğmesine basılması |
| **Ortam** | Normal çalışma: tek bilgisayar, kalıcı kayıt (SQLite dosyası), veritabanında **36.500 kapanmış oturum** (günde 100 işlem × 1 yıl varsayımı) ve 4–5 aktif araç |
| **Etkilenen parça** | `ParkingDeskPanel` → `ParkingService` → `SqliteParkingSessionRepository` → dosya |
| **Yanıt** | Sonuç mesajı (yer / ücret ya da hata sebebi), doluluk satırı ve kat görünümü güncellenmiş olur |
| **Yanıt ölçüsü** | Düğme olayının başlangıcından ekran bileşenlerinin güncellenmesi bitene kadar geçen süre (ms) |

## 3. Hedef (ölçümden önce)

Hedef, kullanıcı arayüzü literatüründeki yaygın eşiğe dayanır: ~0,1 s altındaki tepkiler kullanıcıya
"anında" gelir. Görevli kuyruktaki araçlar için art arda işlem yaptığı için bu eşik seçildi.

| Ölçü | Hedef (36.500 kayıtlık geçmişle) |
|---|---|
| Giriş işlemi **p95** | **≤ 100 ms** |
| Çıkış işlemi **p95** | **≤ 100 ms** |
| Herhangi bir işlemin **en kötü** süresi | **≤ 300 ms** |
| Başarısız işlem | 0 (her ölçülen işlem başarı mesajıyla bitmeli) |

Ek olarak, hedefi olmayan bir **karşılaştırma ölçümü** yapılır: aynı senaryo boş veritabanıyla.
Amaç, geçmiş büyüklüğünün etkisini görmektir.

Hedef karşılanmazsa sebebi incelenir, ona yönelik bir refactor yapılır ve **aynı koşullarda** yeniden ölçülür.

## 4. Yöntem

Ölçüm aracı: `test/com/smartpark/presentation/swing/ResponseTimeBenchmark.java` (ölçümden önce yazıldı,
aynı commit'te; ekranın düğmelerine erişebilmek için Swing paketinde).

1. Geçici klasörde yeni bir SQLite dosyası oluşturulur. Dosya OneDrive klasörü değil, `%TEMP%` olur; OneDrive
   etkisi ayrıca, proje klasöründeki bir dosyayla bir kez daha ölçülür ("OneDrive koşulu").
2. Dosyaya 36.500 kapanmış oturum tek bir transaction içinde eklenir (ölçüme dahil değil).
3. Ekran gerçek uygulamadaki gibi kurulur: `ParkingDeskPanel` + `ParkingService` (Smallest Fit, standart
   2 katlı yerleşim) + `SqliteParkingSessionRepository`. Saat elle ilerler, her işlemde 1 dakika.
   Ekran headless modda çalışır, pencere çizilmez.
4. Sıra: araç *i* giriş yapar; *i* ≥ 4 ise araç *i*−4 çıkış yapar. Böylece otopark 4–5 araçla dolu kalır ve
   yer her zaman bulunur.
5. İlk **10 giriş ve ilk 10 çıkış (20 işlem) ısınma** sayılır ve sonuçlara katılmaz (JIT derlemesi,
   sınıf yükleme). Ardından **200 giriş + 200 çıkış** ölçülür. Tüm işlemlerin ham süreleri CSV olarak saklanır.
6. Her işlem `SwingUtilities.invokeAndWait(() -> button.doClick())` ile Swing olay iş parçacığında çalışır;
   süre `System.nanoTime()` ile ölçülür. Her işlemden sonra mesaj renginin "başarılı" olduğu kontrol edilir.
7. Raporlanan değerler: işlem türü başına medyan (p50), p95, en kötü süre.

**Sınırlamalar (önceden bilinen):** Headless modda ekran çizimi (piksellerin boyanması) ölçülmez; yalnızca
olay işleme, iş kuralları, veritabanı ve bileşen güncellemesi ölçülür. Tek makinede, tek çalıştırma;
istatistiksel genelleme yapılmaz.

**Ortam:** AMD Ryzen 5 7600 (6 çekirdek), 31,4 GB RAM, NVMe SSD (Crucial P2), Windows 11 Pro,
Temurin JDK 25.0.4, sqlite-jdbc 3.54.1.0.

## 5. Sonuçlar

*(Ölçümden sonra doldurulacak.)*
