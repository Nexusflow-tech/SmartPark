package com.smartpark.presentation.swing;

import com.smartpark.bootstrap.SmartParkApp;
import com.smartpark.bootstrap.SmartParkSetup;

import javax.swing.JFrame;
import javax.swing.JOptionPane;
import javax.swing.JScrollPane;
import javax.swing.SwingUtilities;
import java.awt.Dimension;
import java.awt.GraphicsEnvironment;

/**
 * Swing giriş noktası. Seçenekler {@link SmartParkSetup#fromArgs} ile aynıdır:
 * <ul>
 *   <li>Argümansız: sistem saati, Smallest Fit, kayıtlar {@code smartpark.db} dosyasında.</li>
 *   <li>{@code --demo}: saat 15.12.2026 09:00'dan başlar, düğmelerle ileri alınır; kayıt bellek içidir.</li>
 *   <li>{@code --first-fit}, {@code --memory}, {@code --db=<dosya>}.</li>
 * </ul>
 */
public final class SmartParkSwingApp {

    private SmartParkSwingApp() {
    }

    public static void main(String[] args) {
        SmartParkApp app;
        try {
            app = SmartParkSetup.fromArgs(args).build();
        } catch (RuntimeException e) { // ör. veritabanı açılamadı, geçersiz seçenek
            System.err.println("SmartPark başlatılamadı: " + e.getMessage());
            if (!java.awt.GraphicsEnvironment.isHeadless()) {
                JOptionPane.showMessageDialog(null, e.getMessage(), "SmartPark başlatılamadı", JOptionPane.ERROR_MESSAGE);
            }
            System.exit(1);
            return;
        }
        Runtime.getRuntime().addShutdownHook(new Thread(app::close, "SmartPark-close"));
        SmartParkApp ready = app;
        SwingUtilities.invokeLater(() -> {
            JFrame frame = new JFrame("SmartPark — Görevli Ekranı");
            frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
            ParkingDeskPanel desk = new ParkingDeskPanel(ready.service(), ready.storageDescription());
            ready.demoClock().ifPresent(clock -> desk.addClock(new DemoClockBar(clock)));
            JScrollPane view = new JScrollPane(desk);
            view.setBorder(null);
            view.getVerticalScrollBar().setUnitIncrement(24);
            frame.setContentPane(view);
            frame.pack();
            var screen = GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds();
            frame.setSize(new Dimension(Math.min(frame.getWidth(), screen.width),
                    Math.min(frame.getHeight(), screen.height)));
            frame.setLocationRelativeTo(null);
            frame.setVisible(true);
            desk.entryPlate.requestFocusInWindow();
        });
    }
}
