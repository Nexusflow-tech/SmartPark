package com.smartpark.infrastructure;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;

/**
 * Elle ilerletilen saat. Testler ve tekrarlanabilir demo, gerçek zamanı beklemeden
 * "2 saat 15 dakika geçti" diyebilsin diye kullanılır.
 */
public final class ManualClock extends Clock {

    private Instant now;
    private final ZoneId zone;

    public ManualClock(LocalDateTime start, ZoneId zone) {
        this.now = start.atZone(zone).toInstant();
        this.zone = zone;
    }

    public static ManualClock at(String isoLocalDateTime) {
        return new ManualClock(LocalDateTime.parse(isoLocalDateTime), ZoneId.of("Europe/Istanbul"));
    }

    public void advance(Duration duration) {
        now = now.plus(duration);
    }

    @Override
    public ZoneId getZone() {
        return zone;
    }

    @Override
    public Clock withZone(ZoneId newZone) {
        return new ManualClock(LocalDateTime.ofInstant(now, zone), newZone);
    }

    @Override
    public Instant instant() {
        return now;
    }
}
