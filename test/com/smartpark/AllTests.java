package com.smartpark;

/** Tüm kontrolleri çalıştırır. Hata varsa çıkış kodu 1 olur. */
public final class AllTests {

    public static void main(String[] args) {
        System.setProperty("java.awt.headless", "true"); // Swing testleri pencere açmadan çalışır
        HourlyTariffTests.run();
        ParkingServiceBehaviorTests.run();
        ParkingServiceBehaviorTests.run("SQLite", lot ->
                new com.smartpark.infrastructure.SqliteParkingSessionRepository(TempDatabases.newFile()));
        AllocationStrategyTests.run();
        FloorStatusTests.run();
        com.smartpark.presentation.swing.SwingDeskTests.run();
        SqlitePersistenceTests.run();
        com.smartpark.infrastructure.SqliteQueryPlanTests.run();
        SetupBuilderTests.run();
        SettingsTests.run();
        com.smartpark.presentation.swing.SettingsPanelTests.run();
        ArchitectureRulesTests.run();
        TempDatabases.deleteAll();
        System.out.println();
        System.out.println("Sonuç: " + Check.passed() + " başarılı, " + Check.failed() + " başarısız");
        if (Check.failed() > 0) {
            System.exit(1);
        }
    }
}
