package com.smartpark.presentation.swing;

import com.smartpark.TestServices;
import com.smartpark.application.ParkingService;
import com.smartpark.domain.HourlyTariff;
import com.smartpark.domain.ParkingLot;
import com.smartpark.domain.ParkingSlot;
import com.smartpark.domain.VehicleSize;
import com.smartpark.domain.allocation.SmallestFitStrategy;
import com.smartpark.infrastructure.DemoLayouts;
import com.smartpark.infrastructure.ManualClock;
import com.smartpark.infrastructure.SqliteParkingSessionRepository;

import javax.swing.JButton;
import javax.swing.SwingUtilities;
import java.io.PrintWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * M10 ölçüm aracı: Swing ekranında giriş/çıkış düğmesinin yanıt süresi.
 * Senaryo ve hedefler: docs/quality/M10-response-time.md (ölçümden önce yazıldı).
 *
 * <p>Kullanım:
 * {@code java -cp out;lib\sqlite-jdbc-3.54.1.0.jar com.smartpark.presentation.swing.ResponseTimeBenchmark
 * --history=36500 [--db=<yeni-dosya>] [--csv=<dosya>] [--label=<ad>]}</p>
 */
public final class ResponseTimeBenchmark {

    private static final int WARMUP_PER_TYPE = 10;   // ilk 10 giriş + ilk 10 çıkış = 20 ısınma işlemi
    private static final int MEASURED = 200;         // ölçülen giriş ve çıkış sayısı (her biri)
    private static final int PARKED_BEFORE_EXIT = 4;
    private static final DateTimeFormatter DB_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss");

    public static void main(String[] args) throws Exception {
        System.setProperty("java.awt.headless", "true");
        int history = 36_500;
        Path db = null;
        Path csv = null;
        String label = "olcum";
        for (String a : args) {
            if (a.startsWith("--history=")) history = Integer.parseInt(a.substring(10));
            else if (a.startsWith("--db=")) db = Path.of(a.substring(5));
            else if (a.startsWith("--csv=")) csv = Path.of(a.substring(6));
            else if (a.startsWith("--label=")) label = a.substring(8);
            else throw new IllegalArgumentException("Bilinmeyen seçenek: " + a);
        }
        if (db == null) {
            db = Files.createTempFile("smartpark-bench-", ".db");
            db.toFile().deleteOnExit();
        } else {
            Files.createFile(db); // Mevcut bir dosyayı asla değiştirme.
        }

        ParkingLot lot = DemoLayouts.threeFloorLot();
        long t0 = System.nanoTime();
        SqliteParkingSessionRepository repository = new SqliteParkingSessionRepository(db); // şemayı kurar
        fillHistory(db, lot, history);
        long fillMs = (System.nanoTime() - t0) / 1_000_000;

        ManualClock clock = ManualClock.at("2026-12-15T09:00:00");
        ParkingService service = TestServices.service(lot, repository, HourlyTariff.parkingDefault(), clock,
                new SmallestFitStrategy());
        ParkingDeskPanel[] holder = new ParkingDeskPanel[1];
        String storage = "SQLite: " + db;
        SwingUtilities.invokeAndWait(() -> holder[0] = new ParkingDeskPanel(service, storage));
        ParkingDeskPanel panel = holder[0];

        List<Long> entryNs = new ArrayList<>();
        List<Long> exitNs = new ArrayList<>();
        int failures = 0;
        List<String> csvLines = new ArrayList<>();
        csvLines.add("islem,arac_sira,sure_ms,olculdu");

        // Araç i giriş yapar; i >= 4 ise araç i-4 çıkış yapar. İlk 10 giriş ve ilk 10 çıkış ısınmadır.
        for (int i = 0; exitNs.size() < MEASURED; i++) {
            String plate = String.format("B%06d", i);
            long entry = click(panel, panel.entryButton, () -> {
                panel.entryPlate.setText(plate);
                panel.entrySize.setSelectedItem(VehicleSize.STANDARD);
            });
            failures += ok(panel) ? 0 : 1;
            boolean measuredEntry = i >= WARMUP_PER_TYPE && entryNs.size() < MEASURED;
            if (measuredEntry) entryNs.add(entry);
            csvLines.add("giris," + i + "," + ms(entry) + "," + measuredEntry);
            clock.advance(Duration.ofMinutes(1));

            int j = i - PARKED_BEFORE_EXIT;
            if (j >= 0) {
                String leaving = String.format("B%06d", j);
                long exit = click(panel, panel.exitButton, () -> panel.exitPlate.setText(leaving));
                failures += ok(panel) ? 0 : 1;
                boolean measuredExit = j >= WARMUP_PER_TYPE;
                if (measuredExit) exitNs.add(exit);
                csvLines.add("cikis," + j + "," + ms(exit) + "," + measuredExit);
                clock.advance(Duration.ofMinutes(1));
            }
        }

        System.out.println("=== M10 yanıt süresi ölçümü: " + label + " ===");
        System.out.println("Veritabanı: " + db.toAbsolutePath() + "  (geçmiş: " + history + " kapanmış oturum, "
                + "hazırlama " + fillMs + " ms)");
        System.out.println("JDK: " + System.getProperty("java.version") + "  OS: " + System.getProperty("os.name")
                + "  çekirdek: " + Runtime.getRuntime().availableProcessors());
        System.out.println("Isınma: " + (2 * WARMUP_PER_TYPE) + " işlem (hariç). Ölçülen: "
                + entryNs.size() + " giriş, " + exitNs.size() + " çıkış. Başarısız işlem: " + failures);
        report("Giriş", entryNs);
        report("Çıkış", exitNs);

        if (csv != null) {
            Files.createDirectories(csv.toAbsolutePath().getParent());
            try (PrintWriter w = new PrintWriter(Files.newBufferedWriter(csv, java.nio.file.StandardOpenOption.CREATE_NEW))) {
                csvLines.forEach(w::println);
            }
            System.out.println("Ham veriler: " + csv);
        }
        if (failures > 0) {
            System.exit(1);
        }
    }

    /** Ölçülmeyen hazırlık (alanları doldurma) + ölçülen düğme olayı; ikisi de Swing iş parçacığında. */
    private static long click(ParkingDeskPanel panel, JButton button, Runnable prepare) throws Exception {
        SwingUtilities.invokeAndWait(prepare);
        long[] elapsed = new long[1];
        SwingUtilities.invokeAndWait(() -> {
            long start = System.nanoTime();
            button.doClick(0);
            elapsed[0] = System.nanoTime() - start;
        });
        return elapsed[0];
    }

    private static boolean ok(ParkingDeskPanel panel) throws Exception {
        boolean[] result = new boolean[1];
        SwingUtilities.invokeAndWait(() -> result[0] = ParkingDeskPanel.OK_COLOR.equals(panel.message.getForeground()));
        return result[0];
    }

    private static void fillHistory(Path db, ParkingLot lot, int count) throws Exception {
        List<ParkingSlot> slots = lot.allSlots();
        LocalDateTime start = LocalDateTime.parse("2025-12-01T00:00:00");
        String sql = "INSERT INTO parking_session (id, plate, vehicle_size, slot_id, entry_time, exit_time, fee) "
                + "VALUES (?, ?, ?, ?, ?, ?, ?)";
        try (Connection c = DriverManager.getConnection("jdbc:sqlite:" + db.toAbsolutePath());
             PreparedStatement ps = c.prepareStatement(sql)) {
            c.setAutoCommit(false);
            for (int k = 0; k < count; k++) {
                ParkingSlot slot = slots.get(k % slots.size());
                LocalDateTime entry = start.plusMinutes(10L * k);
                ps.setString(1, "h" + k);
                ps.setString(2, String.format("H%06d", k));
                ps.setString(3, slot.size().name());
                ps.setString(4, slot.id());
                ps.setString(5, DB_TIME.format(entry));
                ps.setString(6, DB_TIME.format(entry.plusMinutes(70)));
                ps.setString(7, "50.00");
                ps.addBatch();
            }
            ps.executeBatch();
            c.commit();
        }
    }

    private static void report(String name, List<Long> samplesNs) {
        List<Long> sorted = new ArrayList<>(samplesNs);
        Collections.sort(sorted);
        System.out.printf("%s  n=%d  p50=%s ms  p95=%s ms  max=%s ms%n", name, sorted.size(),
                ms(percentile(sorted, 50)), ms(percentile(sorted, 95)), ms(sorted.get(sorted.size() - 1)));
    }

    /** En yakın sıra yöntemi: sıralı listede ceil(p/100 * n). eleman. */
    private static long percentile(List<Long> sorted, int p) {
        int rank = (int) Math.ceil(p / 100.0 * sorted.size());
        return sorted.get(Math.max(0, rank - 1));
    }

    private static String ms(long ns) {
        return String.format(java.util.Locale.ROOT, "%.2f", ns / 1_000_000.0);
    }
}
