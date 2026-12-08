package com.smartpark.application;

import com.smartpark.domain.ParkingSession;

import java.math.BigDecimal;
import java.time.Duration;

/** Başarılı çıkışın sonucu: kalış süresi, ücretlendirilen saat ve ücret. */
public record ExitResult(ParkingSession session, Duration parkedTime, long billedHours, BigDecimal fee) {
}
