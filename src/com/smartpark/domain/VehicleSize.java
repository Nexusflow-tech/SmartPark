package com.smartpark.domain;

/**
 * Araç ve park yeri boyutu. Sabitlerin sırası önemlidir: küçükten büyüğe.
 * Bir yer, kendi boyutundaki veya daha küçük bir aracı alabilir.
 */
public enum VehicleSize {
    SMALL("Küçük"),
    STANDARD("Standart"),
    LARGE("Büyük");

    private final String label;

    VehicleSize(String label) {
        this.label = label;
    }

    /** Görevliye gösterilen Türkçe ad. */
    public String label() {
        return label;
    }

    /** Bu boyuttaki bir park yeri, verilen boyuttaki aracı alabilir mi? */
    public boolean canHold(VehicleSize vehicleSize) {
        return this.compareTo(vehicleSize) >= 0;
    }
}
