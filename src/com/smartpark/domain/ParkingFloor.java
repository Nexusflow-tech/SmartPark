package com.smartpark.domain;

import java.util.List;

/** Bir kat ve o kattaki park yerleri (tanımlandıkları sırayla). */
public record ParkingFloor(int number, List<ParkingSlot> slots) {

    public ParkingFloor {
        slots = List.copyOf(slots);
        if (slots.isEmpty()) {
            throw new IllegalArgumentException("Kat " + number + " en az bir park yeri içermelidir.");
        }
        for (ParkingSlot slot : slots) {
            if (slot.floorNumber() != number) {
                throw new IllegalArgumentException(slot.id() + " yeri kat " + number + " içinde tanımlanamaz.");
            }
        }
    }
}
