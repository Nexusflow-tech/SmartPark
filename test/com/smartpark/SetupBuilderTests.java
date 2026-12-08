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
            equal(1, SmartParkSetup.fromArgs("--db=" + db).build().service().occupancy().totalOccupied(),
                    "aynı dosyayla yeniden kurulum kaydı görür");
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
