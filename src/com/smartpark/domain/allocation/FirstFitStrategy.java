package com.smartpark.domain.allocation;

import com.smartpark.domain.ParkingSlot;
import com.smartpark.domain.VehicleSize;

import java.util.List;
import java.util.Optional;

/** First Fit: sabit listedeki ilk uygun yeri seçer. */
public final class FirstFitStrategy implements SlotAllocationStrategy {

    @Override
    public String name() {
        return "First Fit";
    }

    @Override
    public Optional<ParkingSlot> choose(VehicleSize vehicleSize, List<ParkingSlot> candidates) {
        return candidates.isEmpty() ? Optional.empty() : Optional.of(candidates.get(0));
    }
}
