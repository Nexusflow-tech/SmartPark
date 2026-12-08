package com.smartpark.application;

import com.smartpark.domain.ParkingSession;
import com.smartpark.domain.ParkingSlot;

import java.util.List;
import java.util.Optional;

/** Bir katın anlık görünümü: yerler ve doluysa içlerindeki aktif oturum. */
public record FloorStatus(int floorNumber, List<SlotStatus> slots) {

    public FloorStatus {
        slots = List.copyOf(slots);
    }

    /** Tek bir yerin durumu; {@code activeSession == null} ise yer boştur. */
    public record SlotStatus(ParkingSlot slot, ParkingSession activeSession) {

        public boolean isOccupied() {
            return activeSession != null;
        }

        public Optional<String> plate() {
            return isOccupied() ? Optional.of(activeSession.vehicle().plate()) : Optional.empty();
        }
    }

    public int occupied() {
        return (int) slots.stream().filter(SlotStatus::isOccupied).count();
    }

    public int capacity() {
        return slots.size();
    }
}
