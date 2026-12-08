package com.smartpark.application;

import com.smartpark.domain.ParkingSession;
import com.smartpark.domain.ParkingSlot;

/** Başarılı girişin sonucu: görevliye hangi kat ve yerin verildiği gösterilir. */
public record EntryResult(ParkingSession session) {

    public ParkingSlot slot() {
        return session.slot();
    }

    public int floorNumber() {
        return session.slot().floorNumber();
    }

    public int slotNumber() {
        return session.slot().number();
    }
}
