package com.smartpark.presentation.console;

import com.smartpark.application.ParkingService;
import com.smartpark.domain.HourlyTariff;
import com.smartpark.domain.ParkingException;
import com.smartpark.domain.VehicleSize;
import com.smartpark.domain.allocation.FirstFitStrategy;
import com.smartpark.domain.allocation.SlotAllocationStrategy;
import com.smartpark.domain.allocation.SmallestFitStrategy;
import com.smartpark.infrastructure.DemoLayouts;
import com.smartpark.infrastructure.InMemoryParkingSessionRepository;
import com.smartpark.infrastructure.ManualClock;

import java.io.PrintStream;
import java.util.List;

/**
 * İki tahsis yönteminin farkını gösteren küçük, tekrarlanabilir senaryo.
 * Yerleşim: Kat 1 / 01 Büyük, 02 Küçük. Geliş sırası: önce küçük, sonra büyük araç.
 * Beklenen: First Fit 1/2, Smallest Fit 2/2 kabul.
 */
public final class StrategyComparisonDemo {

    private final PrintStream out;

    public StrategyComparisonDemo(PrintStream out) {
        this.out = out;
    }

    public void run() {
        out.println("=== Strateji karşılaştırması: Kat 1 = [01 Büyük, 02 Küçük]; gelenler: küçük, sonra büyük ===");
        for (SlotAllocationStrategy strategy : List.of(new FirstFitStrategy(), new SmallestFitStrategy())) {
            ParkingService service = new ParkingService(DemoLayouts.strategyComparisonLot(),
                    new InMemoryParkingSessionRepository(), HourlyTariff.sample(),
                    ManualClock.at("2026-12-15T09:00:00"), strategy);
            int accepted = 0;
            out.println("-- " + strategy.name());
            for (String[] arrival : new String[][]{{"34KUC01", "SMALL"}, {"34BUY01", "LARGE"}}) {
                try {
                    out.println("   " + ConsoleFormat.entry(service.checkIn(arrival[0], VehicleSize.valueOf(arrival[1]))));
                    accepted++;
                } catch (ParkingException e) {
                    out.println("   HATA [" + e.reason() + "] " + e.getMessage());
                }
            }
            out.println("   Sonuç: " + accepted + "/2 kabul");
        }
    }
}
