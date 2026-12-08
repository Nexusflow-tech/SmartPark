package com.smartpark;

import com.smartpark.application.ParkingService;
import com.smartpark.application.ParkingSessionRepository;
import com.smartpark.application.ParkingSettings;
import com.smartpark.domain.HourlyTariff;
import com.smartpark.domain.ParkingLot;
import com.smartpark.domain.allocation.SlotAllocationStrategy;
import com.smartpark.infrastructure.InMemoryParkingSettingsRepository;

import java.time.Clock;

/** Testlerde kısa kurulum: verilen yerleşim ve tarife bellekteki ayarlar olarak kullanılır. */
public final class TestServices {

    private TestServices() {
    }

    public static ParkingService service(ParkingLot lot, ParkingSessionRepository sessions, HourlyTariff tariff,
                                         Clock clock, SlotAllocationStrategy strategy) {
        return new ParkingService(new InMemoryParkingSettingsRepository(new ParkingSettings(lot, tariff)),
                sessions, clock, strategy);
    }
}
