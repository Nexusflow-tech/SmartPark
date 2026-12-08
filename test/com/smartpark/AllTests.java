package com.smartpark;

/** Tüm kontrolleri çalıştırır. Hata varsa çıkış kodu 1 olur. */
public final class AllTests {

    public static void main(String[] args) {
        HourlyTariffTests.run();
        ParkingServiceBehaviorTests.run();
        AllocationStrategyTests.run();
        System.out.println();
        System.out.println("Sonuç: " + Check.passed() + " başarılı, " + Check.failed() + " başarısız");
        if (Check.failed() > 0) {
            System.exit(1);
        }
    }
}
