package com.smartpark.presentation.swing;

import com.smartpark.domain.VehicleSize;

import javax.imageio.ImageIO;
import java.awt.Component;
import java.awt.Container;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.File;
import java.time.Duration;

/**
 * Ekranın görüntüsünü pencere açmadan PNG olarak kaydeder (rapor ve README için).
 * Kullanım: java -Djava.awt.headless=true ... SwingSnapshot docs/images/swing-desk.png
 */
public final class SwingSnapshot {

    public static void main(String[] args) throws Exception {
        System.setProperty("java.awt.headless", "true");
        File target = new File(args.length > 0 ? args[0] : "docs/images/swing-desk.png");

        ParkingDeskPanel p = SwingDeskTests.newPanel();
        enter(p, "34ABC123", VehicleSize.STANDARD);
        enter(p, "06XYZ06", VehicleSize.LARGE);
        enter(p, "35KLM35", VehicleSize.SMALL);
        enter(p, "16BUS16", VehicleSize.LARGE);
        enter(p, "34DEN44", VehicleSize.STANDARD);
        SwingDeskTests.clockForSnapshot().advance(Duration.ofMinutes(61));
        p.exitPlate.setText("34ABC123");
        p.exitButton.doClick();

        if (args.length >= 3) {
            p.addClock(new DemoClockBar(SwingDeskTests.clockForSnapshot()));
            p.setSize(Integer.parseInt(args[1]), Integer.parseInt(args[2]));
        } else {
            p.setSize(p.getPreferredSize());
        }
        layout(p);
        BufferedImage image = new BufferedImage(p.getWidth(), p.getHeight(), BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        p.printAll(g);
        g.dispose();
        target.getParentFile().mkdirs();
        ImageIO.write(image, "png", target);
        System.out.println("Kaydedildi: " + target + " (" + p.getWidth() + "x" + p.getHeight() + ")");
    }

    private static void enter(ParkingDeskPanel p, String plate, VehicleSize size) {
        p.entryPlate.setText(plate);
        p.entrySize.setSelectedItem(size);
        p.entryButton.doClick();
    }

    static void layout(Component c) {
        if (c instanceof Container container) {
            container.doLayout();
            for (Component child : container.getComponents()) {
                layout(child);
            }
        }
    }
}
