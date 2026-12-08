package com.smartpark.domain;

import java.util.ArrayList;
import java.util.List;

/** Bir kat ve o kattaki park yerleri (tanımlandıkları sırayla). */
public record ParkingFloor(int number, List<ParkingSlot> slots) {

    /** Görevli ekranından tanımlanabilecek en fazla yer sayısı (bir katta). */
    public static final int MAX_SLOTS = 200;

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

    /**
     * Boyut adetleriyle kat oluşturur. Yerler küçükten büyüğe numaralanır:
     * önce Küçük, sonra Standart, sonra Büyük yerler (örn. 2 K + 1 S → 01 K, 02 K, 03 S).
     */
    public static ParkingFloor withCounts(int number, int small, int standard, int large) {
        if (small < 0 || standard < 0 || large < 0) {
            throw new IllegalArgumentException("Yer sayıları negatif olamaz.");
        }
        int total = small + standard + large;
        if (total < 1 || total > MAX_SLOTS) {
            throw new IllegalArgumentException("Bir katta 1 ile " + MAX_SLOTS + " arasında park yeri olmalıdır (girilen: "
                    + total + ").");
        }
        List<ParkingSlot> slots = new ArrayList<>(total);
        int next = 1;
        for (int i = 0; i < small; i++) {
            slots.add(new ParkingSlot(number, next++, VehicleSize.SMALL));
        }
        for (int i = 0; i < standard; i++) {
            slots.add(new ParkingSlot(number, next++, VehicleSize.STANDARD));
        }
        for (int i = 0; i < large; i++) {
            slots.add(new ParkingSlot(number, next++, VehicleSize.LARGE));
        }
        return new ParkingFloor(number, slots);
    }

    /** Bu kattaki verilen boyuttaki yer sayısı. */
    public int count(VehicleSize size) {
        return (int) slots.stream().filter(s -> s.size() == size).count();
    }
}
