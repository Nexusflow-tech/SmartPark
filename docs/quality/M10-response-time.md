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
3. Ekran gerçek uygulamadaki gibi kurulur: `ParkingDeskPanel` + `ParkingService` (Smallest Fit, ilk deneyde
   2 katlı yerleşim, §7’de 3 kat ve 30 yer) + `SqliteParkingSessionRepository`. Saat elle ilerler, her işlemde 1 dakika.
   Ekran headless modda çalışır, pencere çizilmez.
4. Sıra: araç *i* giriş yapar; *i* ≥ 4 ise araç *i*−4 çıkış yapar. Böylece otopark 4–5 araçla dolu kalır ve
   yer her zaman bulunur.
5. İlk **10 giriş ve ilk 10 çıkış (20 işlem) ısınma** sayılır ve sonuçlara katılmaz (JIT derlemesi,
   sınıf yükleme). Ardından **200 giriş + 200 çıkış** ölçülür. Tüm işlemlerin ham süreleri CSV olarak saklanır.
6. Her işlem `SwingUtilities.invokeAndWait(() -> button.doClick(0))` ile Swing olay iş parçacığında çalışır;
   süre `System.nanoTime()` ile ölçülür. Her işlemden sonra mesaj renginin "başarılı" olduğu kontrol edilir.
7. Raporlanan değerler: işlem türü başına medyan (p50), p95, en kötü süre.

**Sınırlamalar (önceden bilinen):** Headless modda ekran çizimi (piksellerin boyanması) ölçülmez; yalnızca
olay işleme, iş kuralları, veritabanı ve bileşen güncellemesi ölçülür. Tek makinede, tek çalıştırma;
istatistiksel genelleme yapılmaz.

**Ortam:** AMD Ryzen 5 7600 (6 çekirdek), 31,4 GB RAM, NVMe SSD (Crucial P2), Windows 11 Pro,
Temurin JDK 25.0.4, sqlite-jdbc 3.54.1.0.

## 5. Sonuçlar (8 Aralık 2026, ölçümden sonra eklendi)

Ham çıktılar: [before.txt](../evidence/m10/before.txt), [after.txt](../evidence/m10/after.txt); her çalıştırmanın
işlem işlem süreleri `docs/evidence/m10/*.csv` dosyalarında. Her koşul **bir kez** çalıştırıldı.

### 5.1 İlk ölçüm — hedef koşulu (commit `28c0f15`'teki kod + aynı ölçüm aracı)

| Koşul | Giriş p50 / p95 / max (ms) | Çıkış p50 / p95 / max (ms) | Başarısız |
|---|---|---|---|
| **36.500 geçmiş, TEMP** (hedef koşulu) | 16,53 / **19,43** / 41,26 | 14,17 / **16,08** / 17,85 | 0 |
| Boş veritabanı, TEMP (karşılaştırma) | 9,51 / 10,88 / 22,22 | 9,10 / 10,03 / 11,05 | 0 |
| 36.500 geçmiş, OneDrive proje klasörü | 16,24 / 19,07 / 28,41 | 13,68 / 15,99 / 19,78 | 0 |

**Hedef karşılandı:** p95 ≤ 100 ms ✔, en kötü ≤ 300 ms ✔, başarısız 0 ✔.
OneDrive klasöründe olmak bu ölçümde fark yaratmadı.

### 5.2 Gözlenen sorun

Hedef karşılansa da boş veritabanından 36.500 kayda geçince giriş medyanı **%74 arttı** (9,51 → 16,53 ms).
Süre geçmişe bağlıysa, sistem kullanıldıkça yavaşlar. İnceleme:

- `EXPLAIN QUERY PLAN` çıktısı: aktif oturumları getiren sorgu
  (`WHERE exit_time IS NULL`) için **`SCAN parking_session`** — yani her seferinde tüm tablo okunuyor.
  Mevcut iki kısmi benzersiz indeks bu sorguda kullanılmıyordu.
- Bu sorgu bir giriş tıklamasında **3 kez** çalışır (dolu yerlerin bulunması + ekran yenilemesinde doluluk ve
  kat görünümü).
- Eğilimi görmek için **hedef dışı bir ek gözlem** yapıldı (10 yıllık geçmiş, 365.000 kayıt):
  giriş p50 / p95 / max = 75,57 / **81,08** / 92,94 ms; çıkış 53,25 / 57,72 / 68,12 ms.
  Süre geçmişle yaklaşık doğrusal büyüyor ve 100 ms hedefine yaklaşıyor.

### 5.3 Refactor

Tek, hedefli değişiklik (`SqliteParkingSessionRepository`):

```sql
CREATE INDEX IF NOT EXISTS ix_active_sessions ON parking_session(exit_time) WHERE exit_time IS NULL;
```

Yalnızca aktif oturumları (en fazla yer sayısı kadar satır) içeren bir kısmi indeks. Sorgu planı
`SEARCH parking_session USING INDEX ix_active_sessions` oldu. `IF NOT EXISTS` sayesinde eski
`smartpark.db` dosyaları da ilk açılışta indeksi alır. Planın geri bozulmasını `SqliteQueryPlanTests` yakalar.
Başka hiçbir kod, ayar veya ölçüm parametresi değiştirilmedi.

### 5.4 Aynı koşullarda yeniden ölçüm

| Koşul | Giriş p50 / p95 / max (ms) | Çıkış p50 / p95 / max (ms) | Başarısız |
|---|---|---|---|
| **36.500 geçmiş, TEMP** (hedef koşulu) | 9,73 / **11,30** / 17,73 | 9,28 / **10,49** / 38,95 | 0 |
| Boş veritabanı, TEMP | 9,58 / 11,00 / 20,73 | 9,14 / 10,24 / 31,28 | 0 |
| 36.500 geçmiş, OneDrive proje klasörü | 9,55 / 11,12 / 60,43 | 9,10 / 9,96 / 10,82 | 0 |
| 365.000 geçmiş, TEMP (ek gözlem) | 9,81 / 11,17 / 14,77 | 9,20 / 10,49 / 17,36 | 0 |

### 5.5 Değerlendirme

| | Önce | Sonra |
|---|---|---|
| Hedef koşulunda giriş p95 | 19,43 ms | 11,30 ms (−%42) |
| Hedef koşulunda çıkış p95 | 16,08 ms | 10,49 ms (−%35) |
| 365.000 kayıtta giriş p95 | 81,08 ms | 11,17 ms (−%86) |
| Geçmiş büyüklüğünün etkisi (giriş p50, 0 → 365.000) | 9,51 → 75,57 ms | 9,58 → 9,81 ms |

- Hedef hem önce hem sonra karşılandı; refactor bir hedef ihlalini değil, **ölçümle görülen büyüme eğilimini**
  giderdi. Yanıt süresi artık geçmiş kayıt sayısından bağımsız.
- Kalan ~9–10 ms'lik taban süre büyük olasılıkla her sorguda yeni bağlantı açılmasından ve her yazmanın
  diske commit edilmesinden geliyor. Bu **ölçülerek ayrıştırılmadı**; hedefin çok altında olduğu için
  bağlantı havuzu gibi bir değişiklik yapılmadı.
- Tek seferlik "en kötü" değerlerde dalgalanma var (ör. sonra/OneDrive girişte 60,43 ms); bunlar
  tekrarlı ölçümle incelenmedi. Hepsi 300 ms sınırının altında.

### 5.6 Sınırlamalar

- Headless ölçüm: ekranın boyanması dahil değil; gerçek pencerede birkaç ms ek süre beklenir.
- Tek makine, her koşul tek çalıştırma; sonuçlar genelleştirilemez.
- Geçmiş veriler sentetik (düzenli aralıklarla, tüm yerlere dağıtılmış).
- Hata yolundaki `findLatestByPlate` sorgusu da tablo taraması yapıyor (plan: `SCAN` + geçici sıralama);
  yalnızca "aktif kaydı olmayan plaka" hata mesajında çalışır, bu senaryoda ölçülmedi ve değiştirilmedi.

## 6. Swing arayüzü yenilendikten sonra doğrulama

Windows 11 ve Oracle JDK 25.0.2 ile geçici SQLite dosyasında 36.500 kapanmış oturum kullanıldı.
20 ısınma işlemi dışarıda bırakıldı. 200 giriş ve 200 çıkışın hepsi başarılı oldu.

| İşlem | p50 (ms) | p95 (ms) | En uzun (ms) |
|---|---:|---:|---:|
| Giriş | 19,03 | 28,14 | 55,73 |
| Çıkış | 16,42 | 23,85 | 39,64 |

Her iki p95 değeri de 100 ms hedefinin altında kaldı. [Ham ölçümler](../evidence/m10/swing-ui-36500-temp.csv)
ekran boyama süresini içermiyor. Önceki ölçüm farklı bir ortamda yapıldığından süre farkının ne kadarının
arayüz değişikliğinden kaynaklandığını bu verilerle belirleyemiyoruz.

## 7. Sunum sürümü · 3 kat ve 30 yer

Windows 11, JDK 25.0.2 ve geçici SQLite dosyasıyla tek koşu. 36.500 sentetik kapalı oturum ve
4–5 aktif araç kullanıldı. 20 ısınma işlemi ve döngünün sonundaki dört ek giriş istatistiklere
katılmadı. [Ham veride](../evidence/m10/final-30.csv) yalnızca `olculdu=true` satırları sayılır.

| İşlem | Ölçülen | p50 | p95 | En uzun | Başarısız |
|---|---:|---:|---:|---:|---:|
| Giriş | 200 | 11,41 ms | 16,00 ms | 49,17 ms | 0 |
| Çıkış | 200 | 9,52 ms | 14,40 ms | 22,24 ms | 0 |

İki işlem de p95 ≤ 100 ms ve en uzun süre ≤ 300 ms hedeflerini karşıladı.
Kat planı ve sayaçlar aynı aktif oturum listesinden güncelleniyor. Tarife ilk saat 200 TL,
ek saat 25 TL ve büyük araç başına bir kez 50 TL. Bu koşu güncel sürümün hedef kontrolüdür.
İndeks değişikliğinin önce ve sonra karşılaştırması §5’te bulunur. Ekranın fiziksel çizimi,
animasyon, dosya kilidini alma ve başlangıç süresi ölçüm dışındadır.

Derlemeden sonra PowerShell üzerinden yeniden ölçmek için aşağıdaki komutu kullanın.

```powershell
java --enable-native-access=ALL-UNNAMED -cp "out;lib/*" com.smartpark.presentation.swing.ResponseTimeBenchmark --history=36500 --label=sunum
```

Varsayılan geçici veritabanı süreç sonunda temizlenir. İsteğe bağlı `--db` ve `--csv`
parametrelerinde yalnızca yeni dosya adı kabul edilir. Mevcut dosyalar korunur.
