package com.smartpark.domain;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Otoparkın yerleşimi: katlar ve park yerleri. Değişmezdir (immutable); yerleşim değiştirildiğinde
 * {@link #withFloor} / {@link #withoutFloor} yeni bir {@code ParkingLot} döndürür.
 * {@link #allSlots()} her zaman aynı "sabit liste sırasını" döndürür (önce kat, sonra yer sırası);
 * tahsis yöntemleri ve eşitlik durumları bu sıraya dayanır.
 */
public final class ParkingLot {

    private final List<ParkingFloor> floors;
    private final List<ParkingSlot> allSlots;

    public ParkingLot(List<ParkingFloor> floors) {
        if (floors == null || floors.isEmpty()) {
            throw new IllegalArgumentException("Otopark en az bir kat içermelidir.");
        }
        this.floors = List.copyOf(floors);
        List<ParkingSlot> slots = new ArrayList<>();
        Set<String> ids = new HashSet<>();
        for (ParkingFloor floor : this.floors) {
            for (ParkingSlot slot : floor.slots()) {
                if (!ids.add(slot.id())) {
                    throw new IllegalArgumentException("Aynı park yeri iki kez tanımlanmış: " + slot.id());
                }
                slots.add(slot);
            }
        }
        this.allSlots = List.copyOf(slots);
    }

    /** Verilen numaralı kat. */
    public Optional<ParkingFloor> floor(int number) {
        return floors.stream().filter(f -> f.number() == number).findFirst();
    }

    /** Yeni bir kat için sıradaki numara (en büyük kat numarası + 1). */
    public int nextFloorNumber() {
        return floors.stream().mapToInt(ParkingFloor::number).max().orElse(0) + 1;
    }

    /** Aynı numaralı kat varsa onu değiştirir, yoksa ekler. Katlar numara sırasında tutulur. */
    public ParkingLot withFloor(ParkingFloor floor) {
        List<ParkingFloor> result = new ArrayList<>();
        for (ParkingFloor f : floors) {
            if (f.number() != floor.number()) {
                result.add(f);
            }
        }
        result.add(floor);
        result.sort(Comparator.comparingInt(ParkingFloor::number));
        return new ParkingLot(result);
    }

    /** Verilen katı çıkarır; diğer katların numaraları değişmez. Son kat çıkarılamaz. */
    public ParkingLot withoutFloor(int number) {
        List<ParkingFloor> result = new ArrayList<>(floors);
        if (!result.removeIf(f -> f.number() == number)) {
            throw new IllegalArgumentException("Kat " + number + " yok.");
        }
        return new ParkingLot(result); // boş kalırsa kurucu reddeder
    }

    public List<ParkingFloor> floors() {
        return floors;
    }

    /** Tüm park yerleri, sabit liste sırasıyla. */
    public List<ParkingSlot> allSlots() {
        return allSlots;
    }

    /**
     * Ortak uygunluk kuralı: boş olan ve aracın sığdığı yerler, sabit liste sırasıyla.
     * Tüm tahsis yöntemleri aynı aday listesinden seçer.
     */
    public List<ParkingSlot> eligibleSlots(VehicleSize vehicleSize, Set<String> occupiedSlotIds) {
        List<ParkingSlot> result = new ArrayList<>();
        for (ParkingSlot slot : allSlots) {
            if (!occupiedSlotIds.contains(slot.id()) && slot.fits(vehicleSize)) {
                result.add(slot);
            }
        }
        return List.copyOf(result);
    }
}
