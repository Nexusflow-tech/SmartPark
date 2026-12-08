package com.smartpark.presentation.swing;

import com.smartpark.application.ParkingService;
import com.smartpark.domain.VehicleSize;

import javax.imageio.ImageIO;
import javax.swing.JComponent;
import java.awt.Component;
import java.awt.Container;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.File;
import java.math.BigDecimal;
import java.time.Duration;

/**
 * Ayarlanabilir yerleşimin ekran görüntüleri (pencere açmadan): 30 yerli üçüncü kat eklenmiş görevli ekranı ve
 * ayarlar paneli. Kullanım: java -cp out com.smartpark.presentation.swing.SettingsSnapshot docs/images
 */
public final class SettingsSnapshot {

    public static void main(String[] args) throws Exception {
        System.setProperty("java.awt.headless", "true");
        File dir = new File(args.length > 0 ? args[0] : "docs/images");

        ParkingDeskPanel desk = SwingDeskTests.newPanel();
        ParkingService service = deskService(desk);
        enter(desk, "34ABC123", VehicleSize.STANDARD);           // eski tarifeyle (25 TL/saat) girer
        service.changeTariff(new BigDecimal("10.00"), new BigDecimal("30.00"));
        service.addFloor(10, 15, 5);                              // Kat 3: 30 yer
        enter(desk, "06XYZ06", VehicleSize.LARGE);
        enter(desk, "35KLM35", VehicleSize.SMALL);
        desk.refresh();
        SwingDeskTests.clockForSnapshot().advance(Duration.ofMinutes(61));
        desk.exitPlate.setText("34ABC123");
        desk.exitButton.doClick();
        render(desk, new File(dir, "swing-desk-3-floors.png"));

        SettingsPanel settings = new SettingsPanel(service, () -> { });
        settings.selectFloor(1);
        settings.onRemoveFloor(); // Kat 1'de araç var -> anlaşılır hata
        render(settings, new File(dir, "swing-settings.png"));
    }

    private static ParkingService deskService(ParkingDeskPanel desk) throws Exception {
        var field = ParkingDeskPanel.class.getDeclaredField("service");
        field.setAccessible(true);
        return (ParkingService) field.get(desk);
    }

    private static void enter(ParkingDeskPanel p, String plate, VehicleSize size) {
        p.entryPlate.setText(plate);
        p.entrySize.setSelectedItem(size);
        p.entryButton.doClick();
    }

    private static void render(JComponent c, File target) throws Exception {
        c.setSize(c.getPreferredSize());
        layout(c);
        BufferedImage image = new BufferedImage(c.getWidth(), c.getHeight(), BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        c.printAll(g);
        g.dispose();
        target.getParentFile().mkdirs();
        ImageIO.write(image, "png", target);
        System.out.println("Kaydedildi: " + target + " (" + c.getWidth() + "x" + c.getHeight() + ")");
    }

    private static void layout(Component c) {
        if (c instanceof Container container) {
            container.doLayout();
            for (Component child : container.getComponents()) {
                layout(child);
            }
        }
    }
}
