# Tasarım kalıpları kaydı

Bu belge yalnızca kodda **gerçekten bulunan** kalıpları ve değerlendirilip reddedilen seçenekleri listeler.

| Kalıp | Kategori | Ders maddesi | Durum | Nerede |
|---|---|---|---|---|
| Strategy | Davranışsal | M4 | Uygulandı | `domain/allocation/*` |
| Facade | Yapısal | M3 | Uygulandı (rol olarak `ParkingService`) | `application/ParkingService` |
| İkinci M3 kalıbı | Yaratımsal/yapısal | M3 | Açık | Gerçek ihtiyaç doğarsa (aday: SQLite aşamasında uygulamayı kuran kod) |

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
kayıtlarını kullanır. Altyapı sınıflarını (`InMemoryParkingSessionRepository`, `DemoLayouts`, `ManualClock`)
yalnızca servisi kuran `main`/demo kodu ve `--demo` modundaki saat çubuğu (`DemoClockBar`) kullanır.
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
