package com.smartpark.domain.allocation;

import com.smartpark.domain.ParkingSlot;
import com.smartpark.domain.VehicleSize;

import java.util.List;
import java.util.Optional;

/**
 * Smallest Fit: araca uygun en küçük yeri seçer, böylece büyük yerler büyük araçlara kalır.
 * Eşit boyutlu adaylarda sabit liste sırasındaki ilk yer seçilir.
 */
public final class SmallestFitStrategy implements SlotAllocationStrategy {

    @Override
    public String name() {
        return "Smallest Fit";
    }

    @Override
    public Optional<ParkingSlot> choose(VehicleSize vehicleSize, List<ParkingSlot> candidates) {
        ParkingSlot best = null;
        for (ParkingSlot slot : candidates) {
            // yalnızca kesin daha küçükse değiştir: eşitlikte önceki (listede önce gelen) kalır
            if (best == null || slot.size().compareTo(best.size()) < 0) {
                best = slot;
            }
        }
        return Optional.ofNullable(best);
    }
}
