package com.smartpark.application;

import java.util.List;

/** Kat bazında ve toplam doluluk. */
public record OccupancyReport(List<FloorOccupancy> floors) {

    public record FloorOccupancy(int floorNumber, int occupied, int capacity) {
        public int free() {
            return capacity - occupied;
        }
    }

    public OccupancyReport {
        floors = List.copyOf(floors);
    }

    public int totalOccupied() {
        return floors.stream().mapToInt(FloorOccupancy::occupied).sum();
    }

    public int totalCapacity() {
        return floors.stream().mapToInt(FloorOccupancy::capacity).sum();
    }

    public FloorOccupancy floor(int floorNumber) {
        return floors.stream().filter(f -> f.floorNumber() == floorNumber).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Kat bulunamadı: " + floorNumber));
    }
}
