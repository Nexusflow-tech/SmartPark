package com.smartpark.infrastructure;

import com.smartpark.domain.ParkingFloor;
import com.smartpark.domain.ParkingLot;
import com.smartpark.domain.ParkingSlot;
import com.smartpark.domain.VehicleSize;

import java.util.List;

import static com.smartpark.domain.VehicleSize.LARGE;
import static com.smartpark.domain.VehicleSize.SMALL;
import static com.smartpark.domain.VehicleSize.STANDARD;

/** Sentetik, sabit otopark yerleşimleri (demo ve testler için). */
public final class DemoLayouts {

    private DemoLayouts() {
    }

    /** Yeni kurulum ve sunum için her katta 2 küçük, 6 standart, 2 büyük yer. */
    public static ParkingLot threeFloorLot() {
        return new ParkingLot(List.of(
                ParkingFloor.withCounts(1, 2, 6, 2),
                ParkingFloor.withCounts(2, 2, 6, 2),
                ParkingFloor.withCounts(3, 2, 6, 2)));
    }

    /**
     * Önceki testler ve M10 karşılaştırmaları için 2 kat, kat başına 4 yer.
     * Kat 1: 01 Küçük, 02 Standart, 03 Standart, 04 Büyük
     * Kat 2: 01 Küçük, 02 Küçük, 03 Standart, 04 Büyük
     */
    public static ParkingLot standardLot() {
        return new ParkingLot(List.of(
                floor(1, SMALL, STANDARD, STANDARD, LARGE),
                floor(2, SMALL, SMALL, STANDARD, LARGE)));
    }

    /**
     * Strateji karşılaştırma otoparkı: büyük yer listede küçük yerden önce gelir.
     * Kat 1: 01 Büyük, 02 Küçük
     */
    public static ParkingLot strategyComparisonLot() {
        return new ParkingLot(List.of(floor(1, LARGE, SMALL)));
    }

    public static ParkingFloor floor(int number, VehicleSize... sizes) {
        ParkingSlot[] slots = new ParkingSlot[sizes.length];
        for (int i = 0; i < sizes.length; i++) {
            slots[i] = new ParkingSlot(number, i + 1, sizes[i]);
        }
        return new ParkingFloor(number, List.of(slots));
    }
}
