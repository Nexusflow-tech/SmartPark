package com.smartpark.domain;

/**
 * Tek bir park yeri. Değişmezdir (immutable): yerin dolu olup olmadığı burada tutulmaz,
 * aktif park oturumlarından hesaplanır. Böylece "yer dolu ama oturum yok" gibi bir çelişki oluşamaz.
 */
public record ParkingSlot(int floorNumber, int number, VehicleSize size) {

    public ParkingSlot {
        if (floorNumber < 1 || number < 1) {
            throw new IllegalArgumentException("Kat ve yer numarası 1 veya daha büyük olmalıdır.");
        }
        if (size == null) {
            throw new IllegalArgumentException("Park yeri boyutu belirtilmelidir.");
        }
    }

    /** Benzersiz kimlik, örn. "2-03" (kat 2, yer 3). */
    public String id() {
        return floorNumber + "-" + String.format("%02d", number);
    }

    /** Bu yer verilen boyuttaki aracı alabilir mi? (Ortak uygunluk kuralı.) */
    public boolean fits(VehicleSize vehicleSize) {
        return size.canHold(vehicleSize);
    }

    /** Görevliye gösterilecek açıklama, örn. "Kat 2 / Yer 03 (Standart)". */
    public String describe() {
        return "Kat " + floorNumber + " / Yer " + String.format("%02d", number) + " (" + size.label() + ")";
    }
}
