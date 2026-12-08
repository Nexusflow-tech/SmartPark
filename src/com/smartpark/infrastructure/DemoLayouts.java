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

    /**
     * Ana demo otoparkı: 2 kat, kat başına 4 yer.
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
