package com.smartpark;

import com.smartpark.bootstrap.SmartParkApp;
import com.smartpark.bootstrap.SmartParkSetup;
import com.smartpark.domain.VehicleSize;
import com.smartpark.domain.allocation.FirstFitStrategy;
import com.smartpark.infrastructure.DemoLayouts;

import java.nio.file.Path;

import static com.smartpark.Check.equal;
import static com.smartpark.Check.isTrue;
import static com.smartpark.Check.test;

/** Kurulum Builder'ı: varsayılanlar, seçenekler ve geçersiz birleşimler. */
public final class SetupBuilderTests {

    public static void run() {
        System.out.println("SetupBuilderTests");

        test("üç katta 30 yer dolar, SQLite yeniden açılır ve boşalan son yer kullanılır", () -> {
            String db = "--db=" + TempDatabases.newFile();
            try (var app = SmartParkSetup.fromArgs(db).build()) {
                var s = app.service();
                equal(3, s.lot().floors().size(), "kat sayısı");
                for (var floor : s.lot().floors()) {
                    equal(2, floor.count(VehicleSize.SMALL), "küçük");
                    equal(6, floor.count(VehicleSize.STANDARD), "standart");
                    equal(2, floor.count(VehicleSize.LARGE), "büyük");
                    for (var slot : floor.slots()) {
                        String plate = "P" + floor.number() + "X" + slot.number();
                        equal(slot.id(), s.checkIn(plate, slot.size()).slot().id(), "tahsis");
                    }
                }
            }
            try (var app = SmartParkSetup.fromArgs(db).build()) {
                var reopened = app.service();
                equal(30, reopened.occupancy().totalOccupied(), "yeniden açılış");
                Check.fails(com.smartpark.domain.ParkingException.Reason.NO_SUITABLE_SLOT,
                        () -> reopened.checkIn("34NEW01", VehicleSize.SMALL));
                reopened.checkOut("P3X10");
                equal("3-10", reopened.checkIn("34NEW01", VehicleSize.LARGE).slot().id(), "yeniden kullanım");
            }
        });

        test("ilk saat 200 TL, sonraki her başlayan saat 25 TL", () -> {
            var tariff = SmartParkSetup.fromArgs("--demo").build().service().tariff();
            for (long seconds : new long[]{0, 3600, 3659, 3660, 7200, 7260}) {
                String expected = seconds < 3660 ? "200.00" : seconds < 7260 ? "225.00" : "250.00";
                equal(expected, tariff.feeFor(java.time.Duration.ofSeconds(seconds)).toPlainString(), seconds + " sn");
            }
            var db = TempDatabases.newFile();
            try (var app = SmartParkSetup.fromArgs("--db=" + db).build()) {
                var service = app.service();
                equal(tariff, service.tariff(), "ilk kurulum");
                service.checkIn("34ABC123", VehicleSize.STANDARD);
                service.changeTariff(java.math.BigDecimal.ZERO, java.math.BigDecimal.TEN);
            }
            try (var app = SmartParkSetup.fromArgs("--db=" + db).build()) {
                var reopened = app.service();
                equal("200.00", reopened.checkOut("34ABC123").fee().toPlainString(), "girişteki ücret");
                equal("10.00", reopened.tariff().firstHour().toPlainString(), "kayıtlı özel tarife");
            }
        });

        test("varsayılan kurulum: Smallest Fit, sistem saati, bellek içi kayıt", () -> {
            SmartParkApp app = SmartParkSetup.defaults().build();
            equal("Smallest Fit", app.service().allocationStrategy().name(), "strateji");
            isTrue(app.demoClock().isEmpty(), "demo saati olmamalı");
            isTrue(app.storageDescription().startsWith("Bellek"), app.storageDescription());
        });

        test("--demo: demo saati 09:00'da başlar ve kayıt bellek içidir", () -> {
            SmartParkApp app = SmartParkSetup.fromArgs("--demo").build();
            isTrue(app.demoClock().isPresent(), "demo saati");
            equal("2026-12-15T09:00", java.time.LocalDateTime.now(app.demoClock().get()).toString(), "başlangıç");
            isTrue(app.storageDescription().startsWith("Bellek"), app.storageDescription());
        });

        test("--first-fit ve --db=<dosya> uygulanır", () -> {
            Path db = TempDatabases.newFile();
            SmartParkApp app = SmartParkSetup.fromArgs("--first-fit", "--db=" + db).build();
            equal("First Fit", app.service().allocationStrategy().name(), "strateji");
            isTrue(app.storageDescription().startsWith("SQLite"), app.storageDescription());
            app.service().checkIn("34ABC123", VehicleSize.SMALL);
            app.close();
            try (var reopened = SmartParkSetup.fromArgs("--db=" + db).build()) {
                equal(1, reopened.service().occupancy().totalOccupied(), "aynı dosyayla yeniden kurulum kaydı görür");
            }
        });

        test("aynı SQLite dosyasına ikinci kurulum engellenir", () -> {
            Path db = TempDatabases.newFile();
            try (var first = SmartParkSetup.defaults().sqlite(db).build()) {
                first.service().updateFloor(1, 0, 0, 1);
                try (var other = SmartParkSetup.defaults().sqlite(db).build()) {
                    throw new AssertionError(other.storageDescription());
                } catch (com.smartpark.application.StorageException expected) {
                    isTrue(expected.getMessage().contains("zaten açık"), expected.getMessage());
                }
            }
            try (var next = SmartParkSetup.defaults().sqlite(db).build()) {
                equal(21, next.service().occupancy().totalCapacity(), "kilit bırakıldı");
            }
        });

        test("demo saati + kalıcı kayıt birleşimi reddedilir", () -> {
            try {
                SmartParkSetup.fromArgs("--demo", "--db=" + TempDatabases.newFile()).build();
                throw new AssertionError("hata bekleniyordu");
            } catch (IllegalStateException expected) {
                isTrue(expected.getMessage().contains("Demo saati"), expected.getMessage());
            }
        });

        test("bilinmeyen komut satırı seçeneği reddedilir", () -> {
            try {
                SmartParkSetup.fromArgs("--fast");
                throw new AssertionError("hata bekleniyordu");
            } catch (IllegalArgumentException expected) {
                isTrue(expected.getMessage().contains("--fast"), expected.getMessage());
            }
        });

        test("yerleşim ve strateji adıyla verilebilir (karşılaştırma demosu)", () -> {
            SmartParkApp app = SmartParkSetup.defaults().layout(DemoLayouts.strategyComparisonLot())
                    .strategy(new FirstFitStrategy()).build();
            equal(2, app.service().occupancy().totalCapacity(), "kapasite");
        });
    }
}
