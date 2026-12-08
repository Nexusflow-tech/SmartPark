package com.smartpark.presentation.swing;

import com.smartpark.application.ParkingService;
import com.smartpark.domain.HourlyTariff;
import com.smartpark.domain.allocation.FirstFitStrategy;
import com.smartpark.domain.allocation.SlotAllocationStrategy;
import com.smartpark.domain.allocation.SmallestFitStrategy;
import com.smartpark.infrastructure.DemoLayouts;
import com.smartpark.infrastructure.InMemoryParkingSessionRepository;
import com.smartpark.infrastructure.ManualClock;

import javax.swing.JFrame;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import java.awt.BorderLayout;
import java.time.Clock;
import java.util.List;

/**
 * Swing giriş noktası.
 * <ul>
 *   <li>Argümansız: sistem saati, Smallest Fit.</li>
 *   <li>{@code --demo}: saat 15.12.2026 09:00'dan başlar ve ekrandaki düğmelerle ileri alınır.</li>
 *   <li>{@code --first-fit}: tahsis yöntemi First Fit olur.</li>
 * </ul>
 */
public final class SmartParkSwingApp {

    private SmartParkSwingApp() {
    }

    public static void main(String[] args) {
        List<String> options = List.of(args);
        boolean demo = options.contains("--demo");
        SlotAllocationStrategy strategy = options.contains("--first-fit")
                ? new FirstFitStrategy() : new SmallestFitStrategy();
        ManualClock demoClock = demo ? ManualClock.at("2026-12-15T09:00:00") : null;
        Clock clock = demo ? demoClock : Clock.systemDefaultZone();

        ParkingService service = new ParkingService(DemoLayouts.standardLot(),
                new InMemoryParkingSessionRepository(), HourlyTariff.sample(), clock, strategy);

        SwingUtilities.invokeLater(() -> {
            JFrame frame = new JFrame("SmartPark — Görevli Ekranı");
            frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
            JPanel root = new JPanel(new BorderLayout());
            if (demo) {
                root.add(new DemoClockBar(demoClock), BorderLayout.NORTH);
            }
            root.add(new ParkingDeskPanel(service), BorderLayout.CENTER);
            frame.setContentPane(root);
            frame.pack();
            frame.setLocationRelativeTo(null);
            frame.setVisible(true);
        });
    }
}
