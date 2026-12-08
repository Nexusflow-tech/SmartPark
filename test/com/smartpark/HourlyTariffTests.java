package com.smartpark;

import com.smartpark.domain.HourlyTariff;

import java.math.BigDecimal;
import java.time.Duration;

import static com.smartpark.Check.equal;
import static com.smartpark.Check.test;

/** Tarife kuralı: dakikaya aşağı yuvarla, başlayan saati yukarı yuvarla, en az 1 saat. */
public final class HourlyTariffTests {

    public static void run() {
        System.out.println("HourlyTariffTests");
        HourlyTariff t = HourlyTariff.sample(); // 25.00 TL / saat

        test("0 dk -> en az 1 saat", () -> equal(1L, t.billableHours(Duration.ZERO), "saat"));
        test("59 dk -> 1 saat", () -> equal(1L, t.billableHours(Duration.ofMinutes(59)), "saat"));
        test("tam 60 dk sınırı -> 1 saat", () -> equal(1L, t.billableHours(Duration.ofMinutes(60)), "saat"));
        test("60 dk 59 sn -> 1 saat (saniye aşağı yuvarlanır)",
                () -> equal(1L, t.billableHours(Duration.ofSeconds(60 * 60 + 59)), "saat"));
        test("61 dk -> 2 saat", () -> equal(2L, t.billableHours(Duration.ofMinutes(61)), "saat"));
        test("tam 120 dk sınırı -> 2 saat", () -> equal(2L, t.billableHours(Duration.ofMinutes(120)), "saat"));
        test("121 dk -> 3 saat", () -> equal(3L, t.billableHours(Duration.ofMinutes(121)), "saat"));
        test("ücret BigDecimal ve 2 ondalık: 61 dk -> 50.00",
                () -> equal(new BigDecimal("50.00"), t.feeFor(Duration.ofMinutes(61)), "ücret"));
        test("negatif süre reddedilir", () -> {
            try {
                t.billableHours(Duration.ofMinutes(-1));
                throw new AssertionError("hata bekleniyordu");
            } catch (IllegalArgumentException expected) {
                // beklenen
            }
        });
    }
}
