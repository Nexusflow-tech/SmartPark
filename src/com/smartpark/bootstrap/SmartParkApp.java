package com.smartpark.bootstrap;

import com.smartpark.application.ParkingService;
import com.smartpark.infrastructure.ManualClock;

import com.smartpark.infrastructure.DatabaseLease;
import java.util.Optional;

/**
 * Kurulmuş, kullanıma hazır uygulama: arayüzlerin ihtiyaç duyduğu servis, (demo modundaysa)
 * elle ilerletilen saat ve kayıtların nerede tutulduğunu anlatan kısa açıklama.
 */
public record SmartParkApp(ParkingService service, Optional<ManualClock> demoClock, String storageDescription,
                           Optional<DatabaseLease> lease) implements AutoCloseable {
    @Override public void close() {
        lease.ifPresent(DatabaseLease::close);
    }
}
