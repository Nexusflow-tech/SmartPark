# SOLID refactor kaydı: tahsis davranışını `SlotAllocationStrategy` arkasına çıkarma

**Tarih:** 8 Aralık 2026 · **İlgili maddeler:** M2 (SOLID), M4 (Strategy)

## 1. Başlangıç durumu (v1)

İlk çalışan sürümde tek bir tahsis yöntemi gerekiyordu: sabit listedeki ilk uygun boş yer.
Bu davranış `ParkingService` içinde küçük bir özel metottu:

```java
/** Sabit liste sırasındaki ilk boş ve araca uygun yeri seçer. */
private Optional<ParkingSlot> findFirstFreeSlot(VehicleSize size, Set<String> occupied) {
    for (ParkingSlot slot : lot.allSlots()) {
        if (!occupied.contains(slot.id()) && slot.fits(size)) {
            return Optional.of(slot);
        }
    }
    return Optional.empty();
}
```

Tek yöntem varken bu kod **kötü değildi**: kısa, okunur ve test ediliyordu (20 kontrol geçti).
Tam dosya: [before/ParkingService.java](before/ParkingService.java) · çıktı: [../evidence/v1-build-test-demo.txt](../evidence/v1-build-test-demo.txt)

## 2. Değişiklik ihtiyacı

İkinci yöntem (**Smallest Fit**) eklenecekti. Metodun içinde iki ayrı iş iç içeydi:

1. **Uygunluk kuralı:** yer boş mu, araç sığıyor mu? → Her yöntem için *aynı*.
2. **Seçim kuralı:** uygun yerlerden hangisi? → Yöntemden yönteme *değişen*.

İkinci yöntemi aynı yere `if (mode == ...)` ile eklemek, her yeni yöntemde `ParkingService`'i
yeniden açmak ve uygunluk kuralını kopyalamak demekti.

## 3. Uygulanan refactor (v2)

| Ne | Nereye |
|---|---|
| Uygunluk kuralı (boş + sığıyor) | `ParkingLot.eligibleSlots(size, occupiedIds)` — tek yerde, değiştirilemez liste döner |
| Seçim kuralı | `domain.allocation.SlotAllocationStrategy` arayüzü |
| İlk uygun yer | `FirstFitStrategy` |
| En küçük uygun yer (eşitlikte liste sırası) | `SmallestFitStrategy` |
| Strateji seçimi | `ParkingService` kurucusuna dışarıdan verilir |

`ParkingService` içindeki değişiklik ([ParkingService.diff](ParkingService.diff)):

```java
// önce
ParkingSlot slot = findFirstFreeSlot(vehicle.size(), occupied)
        .orElseThrow(() -> noSuitableSlot(vehicle, occupied));

// sonra
List<ParkingSlot> candidates = lot.eligibleSlots(vehicle.size(), occupied);
ParkingSlot slot = allocation.choose(vehicle.size(), candidates)
        .orElseThrow(() -> noSuitableSlot(vehicle, occupied));
if (!candidates.contains(slot)) { // strateji aday dışı bir yer döndüremez
    throw new IllegalStateException(...);
}
```

Strateji **durumu değiştirmez**: değiştirilemez aday listesini alır, bir seçim döndürür.
Oturumu açmak ve kaydetmek servisin işidir. Servis, stratejinin aday dışı bir yer
döndürmesine de izin vermez (bunun için ayrı test var).

## 4. Hangi SOLID ilkeleri, somut olarak

- **SRP (Tek Sorumluluk):** "Hangi yer uygun?" (`ParkingLot`) ile "uygunlar arasından hangisi?"
  (strateji) ayrıldı. `ParkingService` artık yalnızca akışı yönetir.
- **OCP (Açık/Kapalı):** Üçüncü bir yöntem (ör. "en düşük kat") yeni bir sınıf yazılarak eklenir;
  `ParkingService` değişmez.
- **DIP (Bağımlılıkların Tersine Çevrilmesi):** `ParkingService` somut bir yönteme değil,
  `SlotAllocationStrategy` soyutlamasına bağlıdır; hangisinin kullanılacağına uygulamayı kuran kod
  (`ConsoleApp`, testler) karar verir.

## 5. Davranışın korunduğunun kanıtı

Aynı `ParkingServiceBehaviorTests` (11 kontrol) ve `HourlyTariffTests` (9 kontrol) iki aşamada da çalıştırıldı.
Test dosyasında değişen tek satır, servisin kurulduğu düzenek metodudur (kurucuya `new FirstFitStrategy()` eklendi);
kontrollerin kendisine dokunulmadı.

| Aşama | Temel kontroller | Yeni strateji kontrolleri | Toplam |
|---|---|---|---|
| v1 (refactor öncesi) | 20/20 OK | — | 20/20 |
| v2 (refactor sonrası) | 20/20 OK | 9/9 OK | 29/29 |

Ham çıktılar: [v1](../evidence/v1-build-test-demo.txt), [v2](../evidence/v2-build-test-demo.txt).

Karşılaştırma demosu (Kat 1 = [01 Büyük, 02 Küçük]; önce küçük, sonra büyük araç gelir):

| Yöntem | Küçük araç | Büyük araç | Kabul |
|---|---|---|---|
| First Fit | 1-01 (Büyük yer) | reddedildi — "uygun boş yer yok, boş: 1 Küçük" | **1/2** |
| Smallest Fit | 1-02 (Küçük yer) | 1-01 | **2/2** |

> Bu örnek yalnızca iki yöntemin farkını göstermek için seçildi; Smallest Fit'in her durumda
> daha iyi olduğunu kanıtlamaz.

## 6. Bedeli

- Bir arayüz ve iki küçük sınıf eklendi (okunacak dosya sayısı arttı).
- Akışı takip ederken servisten stratejiye bir adım daha atlamak gerekiyor.
- Tek yöntem kalsaydı bu soyutlama gereksiz olurdu; ikinci yöntem gerçek ihtiyaç olduğu için eklendi.
