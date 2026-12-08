package com.smartpark;

import com.smartpark.application.ExitResult;
import com.smartpark.application.ParkingService;
import com.smartpark.application.StorageException;
import com.smartpark.domain.HourlyTariff;
import com.smartpark.domain.ParkingException.Reason;
import com.smartpark.domain.ParkingLot;
import com.smartpark.domain.ParkingSession;
import com.smartpark.domain.Vehicle;
import com.smartpark.domain.allocation.SmallestFitStrategy;
import com.smartpark.infrastructure.DemoLayouts;
import com.smartpark.infrastructure.ManualClock;
import com.smartpark.infrastructure.SqliteParkingSessionRepository;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDateTime;

import static com.smartpark.Check.equal;
import static com.smartpark.Check.fails;
import static com.smartpark.Check.isTrue;
import static com.smartpark.Check.test;
import static com.smartpark.domain.VehicleSize.LARGE;
import static com.smartpark.domain.VehicleSize.SMALL;
import static com.smartpark.domain.VehicleSize.STANDARD;

/**
 * SQLite kalıcı kaydı: yeniden açılışta aktif oturumlar, para ve zamanın kayıpsız saklanması,
 * veritabanı düzeyindeki tutarlılık kuralları.
 */
public final class SqlitePersistenceTests {

    /** Aynı dosyayı açan yeni bir servis = "uygulamayı kapatıp yeniden açmak". */
    private static ParkingService open(Path db, ManualClock clock) {
        ParkingLot lot = DemoLayouts.standardLot();
        return TestServices.service(lot, new SqliteParkingSessionRepository(db), HourlyTariff.sample(), clock,
                new SmallestFitStrategy());
    }

    public static void run() {
        System.out.println("SqlitePersistenceTests");

        test("yeniden açılınca aktif oturumlar, doluluk ve yerler aynen bulunur", () -> {
            Path db = TempDatabases.newFile();
            ManualClock clock = ManualClock.at("2026-12-15T09:00:00");
            ParkingService first = open(db, clock);
            String slotA = first.checkIn("34ABC123", STANDARD).slot().id();
            first.checkIn("06XYZ06", LARGE);
            first.checkIn("35KLM35", SMALL);
            first.checkOut("35KLM35");

            ParkingService reopened = open(db, clock);
            equal(2, reopened.occupancy().totalOccupied(), "toplam doluluk");
            equal(2, reopened.activeSessions().size(), "aktif oturum");
            equal(slotA, reopened.floorStatus().get(0).slots().stream()
                    .filter(s -> s.plate().orElse("").equals("34ABC123")).findFirst().orElseThrow()
                    .slot().id(), "34ABC123 aynı yerde");
        });

        test("yeniden açılıştan sonra aktif araç tekrar giremez, yer başkasına verilmez", () -> {
            Path db = TempDatabases.newFile();
            ManualClock clock = ManualClock.at("2026-12-15T09:00:00");
            String slot = open(db, clock).checkIn("34ABC123", SMALL).slot().id();
            ParkingService reopened = open(db, clock);
            fails(Reason.ALREADY_PARKED, () -> reopened.checkIn("34ABC123", SMALL));
            isTrue(!reopened.checkIn("01AA01", SMALL).slot().id().equals(slot), "dolu yer tekrar verilmemeli");
        });

        test("yeniden açılıştan sonra çıkış, kayıtlı giriş saatine göre ücretlenir", () -> {
            Path db = TempDatabases.newFile();
            ManualClock clock = ManualClock.at("2026-12-15T09:00:00");
            open(db, clock).checkIn("34ABC123", SMALL);
            clock.advance(Duration.ofMinutes(61));
            ExitResult r = open(db, clock).checkOut("34ABC123");
            equal(Duration.ofMinutes(61), r.parkedTime(), "süre");
            equal(new BigDecimal("50.00"), r.fee(), "ücret");
            ParkingService again = open(db, clock);
            equal(0, again.occupancy().totalOccupied(), "yer boşalmış");
            ParkingSession saved = new SqliteParkingSessionRepository(db)
                    .findLatestByPlate("34ABC123").orElseThrow();
            equal(new BigDecimal("50.00"), saved.fee(), "kayıtlı ücret (BigDecimal, kayıpsız)");
            equal(LocalDateTime.parse("2026-12-15T10:01:00"), saved.exitTime(), "kayıtlı çıkış zamanı");
            fails(Reason.NO_ACTIVE_SESSION, () -> again.checkOut("34ABC123"));
        });

        test("veritabanı aynı yere ikinci aktif oturumu reddeder (servis atlansa bile)", () -> {
            Path db = TempDatabases.newFile();
            ParkingLot lot = DemoLayouts.standardLot();
            SqliteParkingSessionRepository repo = new SqliteParkingSessionRepository(db);
            LocalDateTime t = LocalDateTime.parse("2026-12-15T09:00:00");
            repo.save(ParkingSession.start("a", new Vehicle("34AAA01", SMALL), lot.allSlots().get(0), HourlyTariff.sample(), t));
            try {
                repo.save(ParkingSession.start("b", new Vehicle("34BBB02", SMALL), lot.allSlots().get(0), HourlyTariff.sample(), t));
                throw new AssertionError("ikinci aktif oturum kabul edilmemeli");
            } catch (StorageException expected) {
                equal(1, repo.findAllActive().size(), "tek aktif oturum");
            }
        });

        test("veritabanı aynı plakanın ikinci aktif oturumunu reddeder", () -> {
            Path db = TempDatabases.newFile();
            ParkingLot lot = DemoLayouts.standardLot();
            SqliteParkingSessionRepository repo = new SqliteParkingSessionRepository(db);
            LocalDateTime t = LocalDateTime.parse("2026-12-15T09:00:00");
            repo.save(ParkingSession.start("a", new Vehicle("34AAA01", SMALL), lot.allSlots().get(0), HourlyTariff.sample(), t));
            try {
                repo.save(ParkingSession.start("b", new Vehicle("34AAA01", SMALL), lot.allSlots().get(1), HourlyTariff.sample(), t));
                throw new AssertionError("aynı plaka iki kez aktif olmamalı");
            } catch (StorageException expected) {
                equal(1, repo.findAllActive().size(), "tek aktif oturum");
            }
        });

        test("kayıtlı yer yerleşimde yoksa açılışta anlaşılır hata verilir", () -> {
            Path db = TempDatabases.newFile();
            ManualClock clock = ManualClock.at("2026-12-15T09:00:00");
            open(db, clock).checkIn("06XYZ06", LARGE); // Smallest Fit -> 1-04 (Büyük)
            try {
                TestServices.service(DemoLayouts.strategyComparisonLot(), // 1-04 yok
                        new SqliteParkingSessionRepository(db), HourlyTariff.sample(), clock, new SmallestFitStrategy());
                throw new AssertionError("hata bekleniyordu");
            } catch (StorageException expected) {
                isTrue(expected.getMessage().contains("yerleşiminde yok"), expected.getMessage());
            }
        });
    }
}
