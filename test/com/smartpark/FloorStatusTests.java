package com.smartpark;

import com.smartpark.application.FloorStatus;
import com.smartpark.application.ParkingService;
import com.smartpark.domain.HourlyTariff;
import com.smartpark.domain.allocation.SmallestFitStrategy;
import com.smartpark.infrastructure.DemoLayouts;
import com.smartpark.infrastructure.InMemoryParkingSessionRepository;
import com.smartpark.infrastructure.ManualClock;

import java.util.List;
import java.util.Optional;

import static com.smartpark.Check.equal;
import static com.smartpark.Check.test;
import static com.smartpark.domain.VehicleSize.LARGE;
import static com.smartpark.domain.VehicleSize.SMALL;

/** Kat görünümü sorgusu: ekranın gösterdiği yer durumları servisle tutarlı mı? */
public final class FloorStatusTests {

    public static void run() {
        System.out.println("FloorStatusTests");

        test("kat görünümü sabit sırayla tüm yerleri ve plakaları verir", () -> {
            ParkingService s = TestServices.service(DemoLayouts.standardLot(), new InMemoryParkingSessionRepository(),
                    HourlyTariff.sample(), ManualClock.at("2026-12-15T09:00:00"), new SmallestFitStrategy());
            s.checkIn("34ABC123", SMALL); // 1-01
            s.checkIn("06XYZ06", LARGE);  // 1-04
            List<FloorStatus> floors = s.floorStatus();
            equal(2, floors.size(), "kat sayısı");
            equal(List.of("1-01", "1-02", "1-03", "1-04"),
                    floors.get(0).slots().stream().map(x -> x.slot().id()).toList(), "kat 1 sırası");
            equal(Optional.of("34ABC123"), floors.get(0).slots().get(0).plate(), "1-01 plakası");
            equal(Optional.empty(), floors.get(0).slots().get(1).plate(), "1-02 boş");
            equal(2, floors.get(0).occupied(), "kat 1 dolu");
            equal(0, floors.get(1).occupied(), "kat 2 dolu");
        });

        test("kat görünümü ve doluluk raporu aynı sayıları verir", () -> {
            ParkingService s = TestServices.service(DemoLayouts.standardLot(), new InMemoryParkingSessionRepository(),
                    HourlyTariff.sample(), ManualClock.at("2026-12-15T09:00:00"), new SmallestFitStrategy());
            s.checkIn("34ABC123", SMALL);
            s.checkIn("34ABC124", SMALL);
            s.checkIn("34ABC125", SMALL);
            s.checkOut("34ABC124");
            for (FloorStatus f : s.floorStatus()) {
                equal(f.occupied(), s.occupancy().floor(f.floorNumber()).occupied(), "kat " + f.floorNumber());
            }
        });
    }
}
