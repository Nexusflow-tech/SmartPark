# Temiz kurulum testi

**Tarih:** 8 Aralık 2026 · **Sürüm:** `08c8fc7` · **JDK:** Temurin 25.0.4.1 · **İşletim sistemi:** Windows 11

Amaç: depoyu hiç derlenmemiş, `bin/`, `out/` ve `smartpark.db` dosyası olmayan yeni bir klasöre GitHub'dan
indirip yalnızca README'deki adımlarla çalıştırmak. Klasör OneDrive dışındaydı (geçici klasör).

## Yapılanlar ve sonuçlar

| # | Adım (README'deki gibi) | Sonuç |
|---|---|---|
| 1 | `git clone` (GitHub, private depo) | ✅ Tüm dosyalar geldi: `.project`, `.classpath`, `.settings/`, `lib/`, `src/`, `test/`, `docs/` |
| 2 | `lib/sqlite-jdbc-3.54.1.0.jar` SHA-1 | ✅ `b74a59de3ae1dbab7c550fe7c46099980261a676` ([persistence.md](../design/persistence.md) ile aynı) |
| 3 | `.classpath` içindeki `src`, `test`, `lib/...jar` yolları | ✅ Hepsi klonda var; `.project` ve `.classpath` geçerli XML. Derleyici ayarı Java 21, kodlama UTF-8 |
| 4 | `powershell -ExecutionPolicy Bypass -File build.ps1` | ✅ Çıkış kodu 0, derleme uyarısı yok, **67 başarılı, 0 başarısız**, demo sonunda First Fit 1/2, Smallest Fit 2/2 |
| 5 | Çıktının, commit'li kanıtla karşılaştırılması | ✅ [v5-architecture-build-test-demo.txt](v5-architecture-build-test-demo.txt) ile satır satır aynı (yalnızca dosya başındaki BOM karakteri farklı) |
| 6 | Konsol, 1. süreç: `06TEMIZ1` Standart giriş | ✅ Kat 1 / Yer 02; `smartpark.db` klon klasöründe oluştu, tam yolu ekranda yazdı |
| 7 | Konsol, 2. süreç: aynı plaka tekrar giriş + aktif araçlar | ✅ "zaten otoparkta: Kat 1 / Yer 02"; doluluk 1/8; kayıt yeni süreçte de var |
| 8 | Swing ekranı (README'deki `java ... SmartParkSwingApp` komutu) | ✅ "SmartPark — Görevli Ekranı" penceresi açıldı, 6 sn sonra kapatıldı; hata çıktısı boş |
| 9 | Ekran görüntüsü komutu (`SwingSnapshot`) | ✅ 729×593 PNG üretildi |
| 10 | Çalıştırma sonrası `git status` | ✅ Temiz: `out/` ve `smartpark.db` `.gitignore` sayesinde depoya karışmıyor |

## Tekrar: son sürümle (19 Aralık 2026, `a756c2f`)

Ayarlanabilir yerleşim/tarife eklendikten sonra aynı test yeni bir klasörde tekrarlandı:
`git clone` → `build.ps1` çıkış kodu 0, uyarı yok, **91 başarılı, 0 başarısız**, demo **1/2** ve **2/2** →
konsolda `34SON01` girişi (Kat 1 / Yer 02), yeni süreçte aynı plaka "zaten otoparkta" →
`SmartPark.bat` ile "SmartPark — Görevli Ekranı" penceresi açıldı → `git status` temiz. Klasör sonra silindi.

## Denenmeyenler (bu bilgisayarda yapılamadı)

- **Eclipse'e içe aktarma.** Bu bilgisayarda Eclipse kurulu değil. Proje dosyaları elle kontrol edildi
  (3. adım), ancak Eclipse'in kendi derleyicisiyle (ECJ) derleme ve "Run As → Java Application" denenmedi.
  Sunumdan önce aşağıdaki kontrol listesiyle bir kez yapılmalı.
- **JDK 21 ile çalıştırma.** Kod `--release 21` ile derleniyor (Java 21'de olmayan bir API kullanılsaydı derleme
  hatası verirdi), ama yalnızca JDK 25 ile çalıştırıldı.
- Başka bir bilgisayar veya Windows dışı işletim sistemi.

## Eclipse kontrol listesi (sunum bilgisayarında)

1. Depoyu yeni bir klasöre klonlayın veya ZIP olarak indirip açın.
2. *File → Import → Existing Projects into Workspace* → klasörü seçin → *Finish*.
3. *Problems* görünümünde kırmızı hata olmamalı. "JavaSE-21 ile tam uyumlu JRE yok" gibi sarı bir uyarı
   görülebilir; JDK 25 kullanılıyorsa zararsızdır.
4. `test/com/smartpark/AllTests.java` → *Run As → Java Application* → son satır **93 başarılı, 0 başarısız**.
5. `SmartParkSwingApp` → *Run As → Java Application* → pencere açılır, başlıkta kayıt yeri görünür.
6. `ConsoleApp`, argüman `--demo` → sonda "Sonuç: 1/2 kabul" ve "Sonuç: 2/2 kabul".
