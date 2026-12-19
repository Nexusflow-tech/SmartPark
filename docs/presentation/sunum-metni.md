# SmartPark — sunum metni (yaklaşık 12–15 dakika)

**Sunum günü 21 Aralık 2026 Pazartesi.** Ekrandaki 15 Aralık tarihi, ücret hesabını
her provada aynı koşullarda göstermek için kullanılan sabit demo tarihidir.

Bu metin ezberlemek için değil, sırayı ve söylenecek ana fikri hatırlamak içindir. Her bölümde
**Söyle** (kendi cümlelerinizle anlatacağınız fikir), **Göster** (açılacak dosya veya ekran) ve süre var.

## Sunumdan önce (5 dk)

1. Kalıcılık demosu için kullanılmamış bir dosya adı seçin (ör. `prova.db`).
2. `build.ps1`'i bir kez çalıştırın → son satırlarda **106 başarılı, 0 başarısız** ve **2/2 kabul** görülmeli.
3. Açık bırakılacaklar: `README.md`, `docs/architecture/architecture.md` (GitHub'da açarsanız diyagramlar çizilir),
   `docs/quality/M10-response-time.md`, Eclipse veya bir terminal.
4. Terminal kullanacaksanız yazı tipi Consolas olsun (eski konsolda Türkçe harfler boş görünür).

---

## 1. Problem ve kapsam — M1 (1,5 dk)

**Söyle:** Çok katlı bir otoparkta görevli, gelen araca yer vermeyi ve çıkan aracın ücretini elle takip ediyor.
Üç tipik hata var: aynı yerin iki araca verilmesi, içerideki aracın tekrar kaydedilmesi ve büyük yerlerin küçük
araçlarla dolup büyük araçların geri çevrilmesi. SmartPark tek bir görevlinin kullandığı bir masaüstü uygulaması.
Rezervasyon, plaka tanıma, ödeme gibi konular bilinçli olarak kapsam dışı.

Öncelikli üç kalite niteliğim: **bakım yapılabilirlik** (tahsis kuralı ve tarife değişebilir), **test edilebilirlik**
(kuralları kanıtla göstermek istiyorum) ve **görevliye anlaşılır geri bildirim** (görevli "hata" değil "neden" görmeli).
Performans ve güvenlik bilerek geri planda; tek kullanıcı, tek bilgisayar.

**Göster:** README §1 kalite nitelikleri tablosu (her niteliğin koddaki karşılığı, faydası ve maliyeti).

## 2. Canlı demo (4 dk)

**Göster:** `SmartPark-Sunum.bat` (saat 15.12.2026 09:00'da başlar, kayıt bellekte).

1. `34ABC123` Standart → otomobil soldan gelip Kat 1 / Yer 03'e park eder. Plakayı ve %3,33 doluluğu göster.
   Manevrayı göstermek için yeni işlemden önce yaklaşık dört saniye bekle.
   **Söyle:** "Plandaki araçları aktif park oturumlarından çiziyoruz. Araç çıkınca yer boş görünüyor."
2. Aynı plakayı tekrar gir → kırmızı mesaj: "zaten otoparkta".
3. Her katta 2 küçük, 6 standart ve 2 büyük yer var. Büyük boyutu seç ve sırasıyla B1, B2, B3, B4, B5, B6 gir.
   Katlar otomatik değişir. B7 için "uygun boş yer yok" mesajını ve boş yerlerin dökümünü göster.
4. **+1 saat** → Kat 1 sekmesine geç → plandaki `34ABC123` aracına tıkla → Çıkış Yap → **200.00 TL**. Araç geri çıkıp sağa ilerler.
5. **+15 dk** → Kat 1'de alt sıradaki B1 üzerinde bekle. Balondaki süre ve ücreti göster, ardından tıklayıp çıkış yap. Araç orta yola geri çıkar. 75 dakika için toplam **275 TL**.
   **Söyle:** "İlk saat 200 TL, ikinci saat 25 TL. Araç büyük olduğu için bir kez 50 TL ekliyoruz. Standart bir araç aynı yeri kullansaydı 225 TL öderdi."
6. **Kat ve Tarife Ayarları…** → giriş 10, saatlik 30 → kaydet → 10 Küçük, 15 Standart, 5 Büyük → Yeni Kat Ekle →
   pencereyi kapat. 30 yerlik Kat 4 sekmesi görünür.
7. **Standart** boyutunu yeniden seç. Plaka alanına `06YENI` yazıp giriş yap, **+1 saat**, çıkar → **giriş 10.00 + 1 saat × 30.00 = 40.00 TL**.
   **Söyle:** "Tarifeden önce girmiş araç hâlâ eski fiyattan öder; her oturum girişteki tarifeyi saklıyor."
8. Kat 1’de kalan B2’nin balonunda eski tarifenin uygulandığını göster (135 dk, **300 TL**). Ayarlarda dolu Kat 1'i silmeyi dene → "Kat 1 boş değil".

**Kalıcılık (30 sn):** PowerShell içinde `.\SmartPark.bat --db=prova.db` → iki araç gir → pencereyi kapat → aynı komutla yeniden aç → araçlar yerinde.

## 3. SOLID ve Strategy — M2, M4 (2 dk)

**Söyle:** İlk sürümde tek bir yer seçme yöntemi vardı ve servisin içinde küçük bir metottu; o hali kötü değildi.
İkinci yöntem gerekince metodun iki işi karıştırdığını gördüm: "yer uygun mu" (her yöntemde aynı) ve "uygunlardan
hangisi" (yönteme göre değişen). Uygunluğu `ParkingLot`'a, seçimi `SlotAllocationStrategy` arayüzüne ayırdım.
Bu SRP, OCP ve DIP'in somut karşılığı: yeni yöntem yeni bir sınıf, servis değişmiyor.
Refactor öncesi ve sonrası aynı testler çalıştı (20/20 → 29/29).

Karşılaştırma: tek katta önce Büyük, sonra Küçük yer var; önce küçük, sonra büyük araç geliyor.
First Fit küçük aracı büyük yere koyuyor, büyük araç geri çevriliyor (**1/2**). Smallest Fit ikisini de alıyor (**2/2**).
"Bu örnek farkı göstermek için seçildi; Smallest Fit'in her durumda daha iyi olduğunu kanıtlamaz."

**Göster:** `docs/refactor/SOLID-before-after.md`, konsol demosunun sonundaki 1/2 ve 2/2 satırları.

## 4. Tasarım kalıpları — M3 (1 dk)

**Söyle:** Kalıpları maddeyi doldurmak için eklemedim; ikisi gerçek bir problemi çözüyor.
- **Facade (`ParkingService`):** Ekran bir giriş için plaka kontrolü, aktif oturum, uygun yerler, strateji, saat ve
  kayıt adımlarını bilmek zorunda değil; tek bir `checkIn` çağırıyor. Konsol ve Swing aynı servisi kullanıyor.
- **Builder (`SmartParkSetup`):** Kurulumun varsayılanı olan birkaç seçeneği var ve bazı birleşimler geçersiz
  (demo saati + kalıcı kayıt). Geçerlilik tek yerde, `build()` içinde kontrol ediliyor.
- Singleton'ı bilerek kullanmadım; ihtiyaç yoktu ve test etmeyi zorlaştırırdı.

**Göster:** `docs/design/patterns.md`.

## 5. Mimari — M5, M6, M7, M8, M9 (2,5 dk)

**Söyle:**
- **M5:** Katmanlı monolit. `domain` hiçbir pakete bağlı değil; `application` yalnızca `domain`'e bağlı; veritabanı
  kodu `application`'daki arayüzü uyguluyor. Bu kurallar belgede kalmasın diye testle korunuyor
  (`ArchitectureRulesTests`); alan sınıfına yasak bir import eklediğimde test başarısız oldu.
- **M6:** Tek bir bounded context var: *Parking Operations*. Paketler teknik katman, ayrı bağlam değil.
  Gerçek ödeme eklenseydi "ücret" kelimesi başka anlamlar kazanırdı; o zaman *Billing* ayrı bağlam adayı olurdu.
- **M7:** Tek uygulama + yerel SQLite dosyası. "Bu plaka içeride mi, hangi yer boş, oturumu aç" tek tutarlı adım;
  servislere bölseydim aynı yeri iki araca vermemek için servisler arası koordinasyon gerekirdi.
  Birden fazla gişe olursa ilk adım mikroservis değil, aynı uygulamayı ortak bir veritabanı sunucusuna bağlamak.
- **M8:** Retry, circuit breaker gibi kalıplar ağ çağrılarına karşıdır; burada ağ çağrısı yok, bu yüzden
  uygulamadım. Var olan arızaları ele aldım (kayıt yazılamazsa işlem gerçekleşmez ve ekranda söylenir) ve
  denemediklerimi açıkça yazdım (elektrik kesintisi, disk dolması).
- **M9:** Bu kararların hepsi ADR-0001'de: seçenekler, sonuçlar ve kararın yeniden açılacağı koşullar.

**Göster:** `docs/architecture/architecture.md` (bileşen diyagramı), `docs/architecture/adr/0001-katmanli-monolit.md`.

## 6. Ölçülebilir kalite — M10 (1,5 dk)

**Söyle:** Senaryo: görevli giriş veya çıkışa bastığı andan ekranın güncellenmesine kadar geçen süre; veritabanında
bir yıllık geçmiş (36.500 kayıt). Hedef: p95 ≤ 100 ms, en kötü ≤ 300 ms, başarısız işlem yok.
**Hedefi ölçümden önce commit'ledim** (`28c0f15`), sonuçlar ayrı commit'te (`11ecce1`).
Hedef ilk ölçümde tuttu (giriş p95 19,4 ms), ama ölçüm bir sorun gösterdi: süre geçmiş kayıt sayısıyla büyüyordu,
10 yıllık geçmişte p95 81 ms'ye çıkıyordu. Sorgu planına bakınca aktif araç sorgusunun her seferinde tüm tabloyu
taradığını gördüm. Küçük bir kısmi indeksle süre geçmişten bağımsız hale geldi (10 yılda da ~11 ms).
Her koşulu bir kez ölçtüğümü ve ekran çiziminin süreye dahil olmadığını raporda yazdım.

**Göster** — `docs/quality/M10-response-time.md` §5 ve §7. Son 30 yerlik sürümde giriş p95
16,00 ms, çıkış p95 14,40 ms. 400 ölçümde hata yok. Bu süreler düğme olayından bileşenlerin
güncellenmesine kadar geçer. Araç manevrası ölçüme dahil değildir.

## 7. Kapanış (30 sn)

**Söyle** — 106 otomatik kontrolümüz var. Giriş, çıkış, yeni tarife ve dolu katın silinememesi
dahil bu gösteriyi pencere açmadan da test ediyoruz. Aynı yerel dosya ikinci kez açılırsa kurulum
duruyor. Elektrik kesintisini ve diskin dolmasını denemedik.

---

## Olası sorular ve kısa cevaplar

| Soru | Cevap |
|---|---|
| Neden yerin dolu olduğu ayrı bir alanda tutulmuyor? | Doluluk aktif oturumdan hesaplanıyor; "yer dolu ama oturum yok" çelişkisi hiç oluşamaz. Bedeli her sorguda hesaplama; bu boyutta önemsiz (M10). |
| Para neden `double` değil? | Kayan noktalı sayılarda 0,1 + 0,2 tam 0,3 değil; ücret `BigDecimal` ile hesaplanıyor. |
| Aynı yer iki araca verilebilir mi? | Servis dolu yeri aday yapmıyor; ayrıca veritabanındaki benzersiz indeks ikinci aktif kaydı reddediyor. İki katmanlı koruma. |
| Tarife değişince içerideki araç ne öder? | Girdiği andaki tarifeyi; her oturum tarifeyi kendisiyle saklıyor. Testi var. |
| Dolu bir katı silersem ne olur? | Silinemez; "Kat 1 boş değil (içeride 2 araç var)" mesajı çıkar. Yeni kat her zaman eklenebilir. |
| Neden JUnit yok? | Bağımlılıksız kalsın, Eclipse'te ve komut satırında ek kurulum gerekmesin diye küçük bir kontrol yardımcısı yazdım. Bedeli: JUnit'in raporlama ve IDE entegrasyonu yok. |
| Neden mikroservis değil? | Tek kullanıcı, tek bağlam ve tek tutarlı adım var; bölmek koordinasyon ve ağ hataları getirirdi, karşılığında kazanç yoktu (ADR-0001). |
| Ekranlar alan sınıflarını doğrudan kullanıyor, bu katman ihlali değil mi? | Bilinçli bir gevşetme: `VehicleSize` ve `ParkingException` değiştirilemez tipler; kopya sınıf yazmak kazanç getirmezdi. Belgede yazılı. |
| Neden ayarlarda 175 TL yazıyor? | Giriş 175 TL ve ilk saat 25 TL birlikte 200 TL eder. Sonraki her başlayan saat 25 TL. |
| Büyük yere park eden standart araç fark öder mi? | Hayır. Fark aracın boyutuna bağlıdır ve girişte bir kez kaydedilir. |
| Ekran güncellenemezse işlemi tekrarlar mısınız? | Kayıt başarılıysa tekrarlamayız. Uyarıyı kontrol eder ve kayıtlı planı yeniden açarız. |
| p95 ne anlatıyor? | 200 giriş süresini küçükten büyüğe sıraladık. 190. değer 16,00 ms oldu. |
| İki gişe istersek ne değişir? | Yerel kilit tek bilgisayar içindir. Ortak veri deposu ve işlemler arası tutarlılık tasarımı gerekir. |
| İlk ölçümlerdeki yaklaşık 10 ms nereden geliyor? | Tahminim her sorguda yeni bağlantı açılması ve diske yazma; ayrıca ölçmedim, hedefin çok altında olduğu için değiştirmedim. |
