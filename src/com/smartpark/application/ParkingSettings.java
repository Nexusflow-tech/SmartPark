package com.smartpark.application;

import com.smartpark.domain.HourlyTariff;
import com.smartpark.domain.ParkingLot;

import java.util.Objects;

/** Görevlinin ayarlayabildiği her şey: kat/yer yerleşimi ve yeni girişlere uygulanacak tarife. */
public record ParkingSettings(ParkingLot lot, HourlyTariff tariff) {

    public ParkingSettings {
        Objects.requireNonNull(lot, "Yerleşim boş olamaz.");
        Objects.requireNonNull(tariff, "Tarife boş olamaz.");
    }
}
