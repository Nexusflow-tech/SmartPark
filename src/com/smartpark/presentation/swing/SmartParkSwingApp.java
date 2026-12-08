package com.smartpark.presentation.swing;

import com.smartpark.bootstrap.SmartParkApp;
import com.smartpark.bootstrap.SmartParkSetup;

import javax.swing.JFrame;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import java.awt.BorderLayout;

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
        SmartParkApp ready = app;
        SwingUtilities.invokeLater(() -> {
            JFrame frame = new JFrame("SmartPark — Görevli Ekranı");
            frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
            JPanel root = new JPanel(new BorderLayout());
            ready.demoClock().ifPresent(clock -> root.add(new DemoClockBar(clock), BorderLayout.NORTH));
            root.add(new ParkingDeskPanel(ready.service(), ready.storageDescription()), BorderLayout.CENTER);
            frame.setContentPane(root);
            frame.pack();
            frame.setLocationRelativeTo(null);
            frame.setVisible(true);
        });
    }
}
