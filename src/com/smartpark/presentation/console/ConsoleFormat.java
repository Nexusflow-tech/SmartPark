package com.smartpark.presentation.console;

import com.smartpark.application.EntryResult;
import com.smartpark.application.ExitResult;
import com.smartpark.application.OccupancyReport;

import java.time.Duration;
import java.time.format.DateTimeFormatter;

/** Servis sonuçlarını konsolda okunur metne çevirir (yalnızca sunum). */
final class ConsoleFormat {

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm");

    private ConsoleFormat() {
    }

    static String entry(EntryResult r) {
        return "GİRİŞ OK  " + r.session().vehicle() + " -> " + r.slot().describe()
                + "  [giriş " + TIME.format(r.session().entryTime()) + "]";
    }

    static String exit(ExitResult r) {
        return "ÇIKIŞ OK  " + r.session().vehicle().plate() + " <- " + r.session().slot().describe()
                + "  süre " + duration(r.parkedTime()) + ", " + r.billedHours() + " saat, ücret "
                + r.fee().toPlainString() + " TL" + (r.session().surcharge().signum() > 0
                ? " (büyük araç ek ücreti " + r.session().surcharge().toPlainString() + " TL dahil)" : "");
    }

    static String occupancy(OccupancyReport report) {
        StringBuilder sb = new StringBuilder("DOLULUK  ");
        for (OccupancyReport.FloorOccupancy f : report.floors()) {
            sb.append("Kat ").append(f.floorNumber()).append(": ")
                    .append(f.occupied()).append('/').append(f.capacity()).append("  ");
        }
        sb.append("| Toplam: ").append(report.totalOccupied()).append('/').append(report.totalCapacity());
        return sb.toString();
    }

    static String duration(Duration d) {
        return d.toHours() + " sa " + d.toMinutesPart() + " dk";
    }
}
