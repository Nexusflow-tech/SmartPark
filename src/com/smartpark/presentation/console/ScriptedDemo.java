package com.smartpark.presentation.console;

import com.smartpark.application.ParkingService;
import com.smartpark.domain.HourlyTariff;
import com.smartpark.domain.ParkingException;
import com.smartpark.domain.VehicleSize;
import com.smartpark.domain.allocation.SmallestFitStrategy;
import com.smartpark.infrastructure.DemoLayouts;
import com.smartpark.infrastructure.InMemoryParkingSessionRepository;
import com.smartpark.infrastructure.ManualClock;

import java.io.PrintStream;
import java.time.Duration;

/**
 * Tekrarlanabilir konsol demosu: sabit saat ve sabit yerleşimle her çalıştırmada aynı çıktıyı verir.
 * Sunumdaki demo sırası buradaki adımlarla aynıdır.
 */
public final class ScriptedDemo {

    private final PrintStream out;

    public ScriptedDemo(PrintStream out) {
        this.out = out;
    }

    public void run() {
        ManualClock clock = ManualClock.at("2026-12-15T09:00:00");
        ParkingService service = new ParkingService(DemoLayouts.standardLot(),
                new InMemoryParkingSessionRepository(), HourlyTariff.sample(), clock, new SmallestFitStrategy());

        out.println("=== SmartPark konsol demosu (tarife: başlayan saat " + service.tariff().hourlyRate()
                + " TL, tahsis: " + service.allocationStrategy().name() + ") ===");
        out.println(ConsoleFormat.occupancy(service.occupancy()));

        step(() -> out.println(ConsoleFormat.entry(service.checkIn("34 ABC 123", VehicleSize.STANDARD))));
        step(() -> out.println(ConsoleFormat.entry(service.checkIn("06XYZ06", VehicleSize.LARGE))));
        step(() -> out.println(ConsoleFormat.entry(service.checkIn("35KLM35", VehicleSize.LARGE))));
        out.println("-- aynı araç tekrar giriş yapmaya çalışıyor:");
        step(() -> service.checkIn("34abc123", VehicleSize.STANDARD));
        out.println("-- büyük yerler dolu, üçüncü büyük araç geliyor (boş küçük/standart yer var):");
        step(() -> service.checkIn("16BUS16", VehicleSize.LARGE));
        out.println(ConsoleFormat.occupancy(service.occupancy()));

        clock.advance(Duration.ofMinutes(60));
        out.println("-- 60 dakika sonra (tam saat sınırı):");
        step(() -> out.println(ConsoleFormat.exit(service.checkOut("34ABC123"))));
        clock.advance(Duration.ofMinutes(1));
        out.println("-- 1 dakika daha (toplam 61 dk):");
        step(() -> out.println(ConsoleFormat.exit(service.checkOut("06XYZ06"))));
        out.println(ConsoleFormat.occupancy(service.occupancy()));

        out.println("-- büyük yer boşaldı, bekleyen büyük araç tekrar deniyor:");
        step(() -> out.println(ConsoleFormat.entry(service.checkIn("16BUS16", VehicleSize.LARGE))));
        out.println("-- daha önce çıkmış araç ve bilinmeyen araç çıkış yapmaya çalışıyor:");
        step(() -> service.checkOut("34ABC123"));
        step(() -> service.checkOut("99ZZZ99"));
        out.println(ConsoleFormat.occupancy(service.occupancy()));
    }

    private void step(Runnable action) {
        try {
            action.run();
        } catch (ParkingException e) {
            out.println("HATA [" + e.reason() + "] " + e.getMessage());
        }
    }
}
