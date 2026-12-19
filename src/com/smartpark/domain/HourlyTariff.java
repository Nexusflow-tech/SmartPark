package com.smartpark.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.util.Objects;

/**
 * Saatlik tarife: isteğe bağlı bir giriş ücreti + başlayan her saat için saatlik ücret.
 * <ul>
 *   <li>Kalış süresi önce tam dakikaya <b>aşağı</b> yuvarlanır (saniyeler dikkate alınmaz).</li>
 *   <li>Başlayan her saat tam ücretlendirilir (kısmi saat <b>yukarı</b> yuvarlanır).</li>
 *   <li>En az 1 saat ücretlendirilir.</li>
 *   <li>Ücret = giriş ücreti + ücretlenen saat × saatlik ücret.</li>
 * </ul>
 * Örnek (giriş 10,00 TL, saatlik 25,00 TL): 0 dk = 35,00 TL · 60 dk = 35,00 TL · 61 dk = 60,00 TL.
 * Giriş ücreti 0 ise ücret yalnızca saatlerden oluşur.
 *
 * <p>Değişmezdir. Tarife değiştirildiğinde yeni bir nesne oluşur; her park oturumu girişteki tarifeyi saklar.</p>
 */
public record HourlyTariff(BigDecimal entryFee, BigDecimal hourlyRate) {

    public static final BigDecimal LARGE_SURCHARGE = new BigDecimal("50.00");

    public BigDecimal surchargeFor(VehicleSize size) {
        return size == VehicleSize.LARGE ? LARGE_SURCHARGE : BigDecimal.ZERO.setScale(2);
    }

    /** Görevlinin yanlışlıkla çok büyük bir tutar girmesine karşı üst sınır. */
    public static final BigDecimal MAX_AMOUNT = new BigDecimal("100000.00");

    public HourlyTariff {
        entryFee = money(entryFee, "Giriş ücreti", false);
        hourlyRate = money(hourlyRate, "Saatlik ücret", true);
    }

    /** Giriş ücretsiz tarife. */
    public HourlyTariff(BigDecimal hourlyRate) {
        this(BigDecimal.ZERO, hourlyRate);
    }

    /** Eski kayıtlarla uyum ve düz saatlik tarife testleri için. */
    public static HourlyTariff sample() {
        return new HourlyTariff(new BigDecimal("25.00"));
    }

    /** İlk saat 200 TL, sonraki her başlayan saat 25 TL. */
    public static HourlyTariff parkingDefault() {
        return new HourlyTariff(new BigDecimal("175.00"), new BigDecimal("25.00"));
    }

    public BigDecimal firstHour() {
        return entryFee.add(hourlyRate);
    }

    public String priceSummary() {
        return "İlk saat " + firstHour().toPlainString() + " TL · Sonraki her başlayan saat "
                + hourlyRate.toPlainString() + " TL · Büyük araç +" + LARGE_SURCHARGE.toPlainString() + " TL (tek sefer)";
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
        return entryFee.add(hourlyRate.multiply(BigDecimal.valueOf(billableHours(parkedTime))));
    }

    public boolean hasEntryFee() {
        return entryFee.signum() > 0;
    }

    /** Görevliye gösterilen açıklama, örn. "giriş 10.00 TL + başlayan her saat 25.00 TL (en az 1 saat)". */
    public String describe() {
        String hourly = "başlayan her saat " + hourlyRate.toPlainString() + " TL (en az 1 saat)";
        return hasEntryFee() ? "giriş " + entryFee.toPlainString() + " TL + " + hourly : hourly;
    }

    private static BigDecimal money(BigDecimal value, String what, boolean mustBePositive) {
        Objects.requireNonNull(value, what + " belirtilmelidir.");
        if (mustBePositive ? value.signum() <= 0 : value.signum() < 0) {
            throw new IllegalArgumentException(what + (mustBePositive ? " 0'dan büyük olmalıdır." : " negatif olamaz."));
        }
        if (value.stripTrailingZeros().scale() > 2) {
            throw new IllegalArgumentException(what + " en fazla 2 ondalık basamak içerebilir (kuruş): " + value.toPlainString());
        }
        if (value.compareTo(MAX_AMOUNT) > 0) {
            throw new IllegalArgumentException(what + " en fazla " + MAX_AMOUNT.toPlainString() + " TL olabilir.");
        }
        return value.setScale(2, RoundingMode.UNNECESSARY);
    }
}
