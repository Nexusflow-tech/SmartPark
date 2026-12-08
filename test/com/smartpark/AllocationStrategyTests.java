package com.smartpark;

import com.smartpark.application.ParkingService;
import com.smartpark.domain.HourlyTariff;
import com.smartpark.domain.ParkingException.Reason;
import com.smartpark.domain.ParkingLot;
import com.smartpark.domain.ParkingSlot;
import com.smartpark.domain.VehicleSize;
import com.smartpark.domain.allocation.FirstFitStrategy;
import com.smartpark.domain.allocation.SlotAllocationStrategy;
import com.smartpark.domain.allocation.SmallestFitStrategy;
import com.smartpark.infrastructure.DemoLayouts;
import com.smartpark.infrastructure.InMemoryParkingSessionRepository;
import com.smartpark.infrastructure.ManualClock;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import static com.smartpark.Check.equal;
import static com.smartpark.Check.fails;
import static com.smartpark.Check.isTrue;
import static com.smartpark.Check.test;
import static com.smartpark.domain.VehicleSize.LARGE;
import static com.smartpark.domain.VehicleSize.SMALL;
import static com.smartpark.domain.VehicleSize.STANDARD;

/** Tahsis stratejileri ve ortak uygunluk kuralı (refactor sonrası eklenen kontroller). */
public final class AllocationStrategyTests {

    private static ParkingService service(ParkingLot lot, SlotAllocationStrategy strategy) {
        return TestServices.service(lot, new InMemoryParkingSessionRepository(), HourlyTariff.sample(),
                ManualClock.at("2026-12-15T09:00:00"), strategy);
    }

    public static void run() {
        System.out.println("AllocationStrategyTests");
        ParkingSlot large1 = new ParkingSlot(1, 1, LARGE);
        ParkingSlot std2 = new ParkingSlot(1, 2, STANDARD);
        ParkingSlot std3 = new ParkingSlot(1, 3, STANDARD);
        List<ParkingSlot> candidates = List.of(large1, std2, std3);

        test("First Fit listedeki ilk adayı seçer", () ->
                equal(Optional.of(large1), new FirstFitStrategy().choose(SMALL, candidates), "seçim"));
        test("Smallest Fit en küçük uygun yeri seçer", () ->
                equal(Optional.of(std2), new SmallestFitStrategy().choose(SMALL, candidates), "seçim"));
        test("Smallest Fit eşitlikte sabit liste sırasını kullanır (1-02, 1-03 değil)", () ->
                equal("1-02", new SmallestFitStrategy().choose(SMALL, candidates).orElseThrow().id(), "seçim"));
        test("aday yoksa iki strateji de boş döner", () -> {
            equal(Optional.empty(), new FirstFitStrategy().choose(SMALL, List.of()), "first");
            equal(Optional.empty(), new SmallestFitStrategy().choose(SMALL, List.of()), "smallest");
        });

        test("ortak uygunluk: dolu ve sığmayan yerler aday olmaz, liste değiştirilemez", () -> {
            ParkingLot lot = DemoLayouts.standardLot();
            List<ParkingSlot> eligible = lot.eligibleSlots(STANDARD, Set.of("1-02"));
            equal(List.of("1-03", "1-04", "2-03", "2-04"), eligible.stream().map(ParkingSlot::id).toList(), "adaylar");
            try {
                eligible.add(large1);
                throw new AssertionError("aday listesi değiştirilebilmemeli");
            } catch (UnsupportedOperationException expected) {
                // strateji servisin durumunu değiştiremez
            }
        });

        test("servis, aday dışı yer döndüren stratejiyi kabul etmez", () -> {
            SlotAllocationStrategy rogue = new SlotAllocationStrategy() {
                public String name() { return "Hatalı"; }
                public Optional<ParkingSlot> choose(VehicleSize v, List<ParkingSlot> c) {
                    return Optional.of(new ParkingSlot(1, 1, SMALL)); // 1-01 büyük araca uygun değil
                }
            };
            ParkingService s = service(DemoLayouts.standardLot(), rogue);
            try {
                s.checkIn("06LL01", LARGE);
                throw new AssertionError("hata bekleniyordu");
            } catch (IllegalStateException expected) {
                equal(0, s.occupancy().totalOccupied(), "kayıt yapılmamalı");
            }
        });

        test("karşılaştırma demosu: First Fit 1/2 kabul", () -> {
            ParkingService s = service(DemoLayouts.strategyComparisonLot(), new FirstFitStrategy());
            equal("1-01", s.checkIn("34KUC01", SMALL).slot().id(), "küçük araç büyük yeri alır");
            fails(Reason.NO_SUITABLE_SLOT, () -> s.checkIn("34BUY01", LARGE));
            equal(1, s.occupancy().totalOccupied(), "kabul sayısı");
        });

        test("karşılaştırma demosu: Smallest Fit 2/2 kabul", () -> {
            ParkingService s = service(DemoLayouts.strategyComparisonLot(), new SmallestFitStrategy());
            equal("1-02", s.checkIn("34KUC01", SMALL).slot().id(), "küçük araç küçük yeri alır");
            equal("1-01", s.checkIn("34BUY01", LARGE).slot().id(), "büyük yer korunmuş");
            equal(2, s.occupancy().totalOccupied(), "kabul sayısı");
        });

        test("iki strateji de temel kuralları korur (Smallest Fit ile tekrar giriş reddi)", () -> {
            ParkingService s = service(DemoLayouts.standardLot(), new SmallestFitStrategy());
            isTrue(s.checkIn("34ABC123", SMALL).slot().size() == SMALL, "küçük yer");
            fails(Reason.ALREADY_PARKED, () -> s.checkIn("34ABC123", SMALL));
        });
    }
}
