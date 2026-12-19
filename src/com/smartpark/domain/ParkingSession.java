package com.smartpark.domain;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Objects;

/**
 * Bir aracın girişten çıkışa kadar olan park kaydı.
 * {@code exitTime == null} ise oturum aktiftir ve {@link #slot()} dolu sayılır.
 * Değişmezdir: çıkışta {@link #close} yeni, kapanmış bir oturum döndürür.
 */
public record ParkingSession(String id, Vehicle vehicle, ParkingSlot slot, HourlyTariff tariff,
                             LocalDateTime entryTime, LocalDateTime exitTime, BigDecimal fee, BigDecimal surcharge) {

    public ParkingSession {
        Objects.requireNonNull(id);
        Objects.requireNonNull(vehicle);
        Objects.requireNonNull(slot);
        Objects.requireNonNull(tariff);
        Objects.requireNonNull(entryTime);
        Objects.requireNonNull(surcharge);
        if (exitTime != null && exitTime.isBefore(entryTime)) {
            throw new IllegalArgumentException("Çıkış zamanı giriş zamanından önce olamaz.");
        }
    }

    /** Yeni oturum. Girişteki tarife oturumla birlikte saklanır; sonradan değişen tarife bu aracı etkilemez. */
    public static ParkingSession start(String id, Vehicle vehicle, ParkingSlot slot, HourlyTariff tariff,
                                       LocalDateTime entryTime) {
        if (!slot.fits(vehicle.size())) {
            throw new IllegalArgumentException(vehicle + " aracı " + slot.describe() + " yerine sığmaz.");
        }
        return new ParkingSession(id, vehicle, slot, tariff, entryTime, null, null, tariff.surchargeFor(vehicle.size()));
    }

    /** Girişte sabitlenen fiyatlarla hem önizleme hem de kesin çıkış tutarı. */
    public BigDecimal feeFor(java.time.Duration elapsed) {
        return tariff.feeFor(elapsed).add(surcharge);
    }

    public boolean isActive() {
        return exitTime == null;
    }

    public ParkingSession close(LocalDateTime exitTime, BigDecimal fee) {
        if (!isActive()) {
            throw new IllegalStateException("Oturum zaten kapanmış: " + id);
        }
        return new ParkingSession(id, vehicle, slot, tariff, entryTime, Objects.requireNonNull(exitTime),
                Objects.requireNonNull(fee), surcharge);
    }
}
