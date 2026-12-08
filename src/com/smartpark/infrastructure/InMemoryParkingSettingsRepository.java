package com.smartpark.infrastructure;

import com.smartpark.application.ParkingSettings;
import com.smartpark.application.ParkingSettingsRepository;

import java.util.Objects;

/** Ayarları yalnızca bellekte tutar (testler, --demo ve --memory). Uygulama kapanınca kaybolur. */
public final class InMemoryParkingSettingsRepository implements ParkingSettingsRepository {

    private ParkingSettings current;

    public InMemoryParkingSettingsRepository(ParkingSettings initial) {
        this.current = Objects.requireNonNull(initial);
    }

    @Override
    public synchronized ParkingSettings load() {
        return current;
    }

    @Override
    public synchronized void save(ParkingSettings settings) {
        this.current = Objects.requireNonNull(settings);
    }
}
