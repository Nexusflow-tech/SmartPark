package com.smartpark.domain;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Otoparkın sabit yerleşimi: katlar ve park yerleri. Çalışma sırasında değişmez.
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
