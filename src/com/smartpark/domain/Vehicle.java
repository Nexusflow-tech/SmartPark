package com.smartpark.domain;

import java.util.Locale;
import java.util.Objects;

/**
 * Otoparka giren araç: plaka ve boyut. Plaka her zaman normalize edilmiş halde tutulur
 * (boşluksuz, büyük harf), böylece "34 abc 123" ile "34ABC123" aynı araç sayılır.
 */
public record Vehicle(String plate, VehicleSize size) {

    public Vehicle {
        plate = normalizePlate(plate);
        if (size == null) {
            throw new ParkingException(ParkingException.Reason.INVALID_INPUT, "Araç boyutu seçilmelidir.");
        }
    }

    /** Plakayı karşılaştırılabilir biçime getirir; geçersizse anlaşılır bir hata verir. */
    public static String normalizePlate(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new ParkingException(ParkingException.Reason.INVALID_INPUT, "Plaka boş olamaz.");
        }
        String plate = raw.replaceAll("\\s+", "").toUpperCase(Locale.ROOT);
        if (!plate.matches("[A-Z0-9]{2,10}")) {
            throw new ParkingException(ParkingException.Reason.INVALID_INPUT,
                    "Geçersiz plaka: \"" + raw.trim() + "\". Yalnızca harf ve rakam (2-10 karakter) kullanılabilir.");
        }
        return plate;
    }

    @Override
    public String toString() {
        return plate + " (" + Objects.requireNonNull(size).label() + ")";
    }
}
