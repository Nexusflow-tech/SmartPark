package com.smartpark.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;

/**
 * Örnek saatlik tarife.
 * <ul>
 *   <li>Kalış süresi önce tam dakikaya <b>aşağı</b> yuvarlanır (saniyeler dikkate alınmaz).</li>
 *   <li>Başlayan her saat tam ücretlendirilir (kısmi saat <b>yukarı</b> yuvarlanır).</li>
 *   <li>En az 1 saat ücretlendirilir.</li>
 * </ul>
 * Örnek: 60 dk = 1 saat, 61 dk = 2 saat, 0 dk = 1 saat.
 */
public final class HourlyTariff {

    private final BigDecimal hourlyRate;

    public HourlyTariff(BigDecimal hourlyRate) {
        if (hourlyRate == null || hourlyRate.signum() <= 0) {
            throw new IllegalArgumentException("Saatlik ücret pozitif olmalıdır.");
        }
        this.hourlyRate = hourlyRate.setScale(2, RoundingMode.HALF_UP);
    }

    /** Ders demosu için örnek tarife: başlayan her saat 25,00 TL. */
    public static HourlyTariff sample() {
        return new HourlyTariff(new BigDecimal("25.00"));
    }

    public BigDecimal hourlyRate() {
        return hourlyRate;
    }

    /** Ücretlendirilecek saat sayısı. */
    public long billableHours(Duration parkedTime) {
        if (parkedTime.isNegative()) {
            throw new IllegalArgumentException("Kalış süresi negatif olamaz.");
        }
        long minutes = parkedTime.toMinutes();
        long hours = (minutes + 59) / 60; // kısmi saati yukarı yuvarla
        return Math.max(1, hours);
    }

    public BigDecimal feeFor(Duration parkedTime) {
        return hourlyRate.multiply(BigDecimal.valueOf(billableHours(parkedTime)));
    }
}
