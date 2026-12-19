package com.smartpark.presentation.swing;

import com.smartpark.TestServices;
import com.smartpark.application.ParkingService;
import com.smartpark.domain.HourlyTariff;
import com.smartpark.domain.VehicleSize;
import com.smartpark.domain.allocation.SmallestFitStrategy;
import com.smartpark.infrastructure.DemoLayouts;
import com.smartpark.infrastructure.InMemoryParkingSessionRepository;
import com.smartpark.infrastructure.ManualClock;

import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.time.Duration;
import java.util.Arrays;

import static com.smartpark.Check.equal;
import static com.smartpark.Check.isTrue;
import static com.smartpark.Check.test;

/**
 * Swing ekranının uçtan uca kontrolü. Pencere açılmaz (headless): bileşenler oluşturulur,
 * alanlar doldurulur ve düğmelere programla basılır. Böylece ekran ile servis arasındaki
 * bağlantı otomatik olarak doğrulanır.
 */
public final class SwingDeskTests {

    private static ManualClock clock;

    static ParkingDeskPanel newPanel() {
        clock = ManualClock.at("2026-12-15T09:00:00");
        ParkingService service = TestServices.service(DemoLayouts.standardLot(), new InMemoryParkingSessionRepository(),
                HourlyTariff.sample(), clock, new SmallestFitStrategy());
        return new ParkingDeskPanel(service);
    }

    static ManualClock clockForSnapshot() {
        return clock;
    }

    private static String text(javax.swing.JLabel label) {
        return label.getText().replaceAll("<[^>]+>", "");
    }

    private static int[] bayPixels(ParkingDeskPanel desk) {
        var tile = desk.floorMap.tileFor("1-02");
        tile.setSize(180, 138);
        var image = new BufferedImage(180, 138, BufferedImage.TYPE_INT_RGB);
        var g = image.createGraphics();
        try {
            tile.printAll(g);
        } finally {
            g.dispose();
        }
        // Durum ışığı ve plaka dışındaki araç çizim alanını karşılaştır.
        return image.getRGB(30, 35, 120, 48, null, 0, 120);
    }

    public static void run() {
        System.out.println("SwingDeskTests (headless)");

        test("araç soldan yaklaşır, yerine döner, geri çıkar ve sağdan ayrılır", () -> {
            for (int x : new int[]{90, 270, 450, 630}) {
                var in = new ParkingMotion.Route(x, 180, 152, 720, true);
                var out = new ParkingMotion.Route(x, 180, 152, 720, false);
                isTrue(in.at(0).x() < 0, "soldan giriş");
                var parked = in.at(in.durationMs());
                equal((double) x, parked.x(), "yer merkezi");
                equal((double) ParkingMotion.parkedY(152), parked.y(), "park derinliği");
                equal(-Math.PI / 2, parked.angle(), "park yönü");
                equal(parked, out.at(0), "park ve çıkış aynı konumda birleşmeli");
                for (int t = 0; t <= ParkingMotion.TURN_MS; t += 15) {
                    var pose = in.at(in.driveMs() + t);
                    equal(pose, out.at(ParkingMotion.TURN_MS - t), "ters manevra");
                    isTrue(pose.y() <= in.laneY() && pose.y() >= parked.y(), "şerit sınırı");
                }
                equal(out.at(ParkingMotion.TURN_MS), out.at(ParkingMotion.TURN_MS + 100), "vites geçişi");
                isTrue(out.at(out.durationMs()).x() > 720, "sağdan çıkış");
            }
        });

        test("ekran açılışta boş otoparkı gösterir", () -> {
            ParkingDeskPanel p = newPanel();
            isTrue(text(p.occupancy).contains("Toplam 0/8"), p.occupancy.getText());
            isTrue(p.floorMap.tileFor("1-01") != null, "kutucuk var");
        });

        test("giriş formu: yer gösterilir, doluluk ve kat görünümü güncellenir", () -> {
            ParkingDeskPanel p = newPanel();
            p.entryPlate.setText("34 abc 123");
            p.entrySize.setSelectedItem(VehicleSize.STANDARD);
            p.entryButton.doClick();
            isTrue(text(p.message).contains("34ABC123") && text(p.message).contains("Kat 1 / Yer 02"), text(p.message));
            equal(ParkingDeskPanel.OK_COLOR, p.message.getForeground(), "başarı rengi");
            isTrue(text(p.occupancy).contains("Kat 1 1/4") && text(p.occupancy).contains("Toplam 1/8"), p.occupancy.getText());
            equal(FloorMapPanel.OCCUPIED, p.floorMap.tileFor("1-02").getBackground(), "1-02 dolu renk");
            equal("8", p.capacity.getText(), "toplam kapasite");
            equal("7", p.available.getText(), "boş yer");
            equal("1", p.taken.getText(), "dolu yer");
            equal("%12,5", p.percent.getText(), "doluluk oranı");
            equal("", p.entryPlate.getText(), "alan temizlendi");
            equal(1, p.log.size(), "işlem geçmişi");
        });

        test("tekrar giriş: hata kırmızı gösterilir, doluluk değişmez", () -> {
            ParkingDeskPanel p = newPanel();
            p.entryPlate.setText("34ABC123");
            p.entryButton.doClick();
            p.entryPlate.setText("34ABC123");
            p.entryButton.doClick();
            isTrue(text(p.message).contains("zaten otoparkta"), text(p.message));
            equal(ParkingDeskPanel.ERROR_COLOR, p.message.getForeground(), "hata rengi");
            isTrue(text(p.occupancy).contains("Toplam 1/8"), p.occupancy.getText());
            equal("34ABC123", p.entryPlate.getText(), "hatalı girdi düzeltmek için kalır");
        });

        test("uygun yer yoksa sebep ekranda görünür", () -> {
            ParkingDeskPanel p = newPanel();
            for (String plate : new String[]{"06LL01", "06LL02", "06LL03"}) {
                p.entryPlate.setText(plate);
                p.entrySize.setSelectedItem(VehicleSize.LARGE);
                p.entryButton.doClick();
            }
            isTrue(text(p.message).contains("Boş yerler:") && text(p.message).contains("yalnızca Büyük"), text(p.message));
        });

        test("çıkış formu: 61 dk sonra 2 saat ve 50.00 TL gösterilir, yer boşalır", () -> {
            ParkingDeskPanel p = newPanel();
            int[] empty = bayPixels(p);
            p.entryPlate.setText("34ABC123");
            p.entryButton.doClick();
            isTrue(!Arrays.equals(empty, bayPixels(p)), "araç girdiğinde park çizimi değişmeli");
            clock.advance(Duration.ofMinutes(61));
            p.exitPlate.setText("34abc123");
            p.exitButton.doClick();
            String m = text(p.message);
            isTrue(m.contains("2 saat") && m.contains("50.00 TL"), m);
            isTrue(text(p.occupancy).contains("Toplam 0/8"), p.occupancy.getText());
            equal(FloorMapPanel.FREE, p.floorMap.tileFor("1-02").getBackground(), "1-02 boş renk");
            equal("8", p.available.getText(), "çıkış sonrası boş yer");
            equal("%0", p.percent.getText(), "çıkış sonrası oran");
            isTrue(Arrays.equals(empty, bayPixels(p)), "çıkışta boş park çizimi geri gelmeli");
        });

        test("bilinmeyen plaka çıkışı açıklayıcı hata verir", () -> {
            ParkingDeskPanel p = newPanel();
            p.exitPlate.setText("99ZZZ99");
            p.exitButton.doClick();
            isTrue(text(p.message).contains("bulunamadı"), text(p.message));
            equal(ParkingDeskPanel.ERROR_COLOR, p.message.getForeground(), "hata rengi");
        });

        test("dolu yere tıklamak plakayı çıkış alanına yazar", () -> {
            ParkingDeskPanel p = newPanel();
            p.entryPlate.setText("34ABC123");
            p.entryButton.doClick();
            javax.swing.JPanel tile = p.floorMap.tileFor("1-02");
            tile.dispatchEvent(new MouseEvent(tile, MouseEvent.MOUSE_CLICKED, 0, 0, 5, 5, 1, false));
            equal("34ABC123", p.exitPlate.getText(), "çıkış alanı");
            p.exitPlate.setText("");
            Object binding = tile.getInputMap().get(javax.swing.KeyStroke.getKeyStroke("ENTER"));
            tile.getActionMap().get(binding).actionPerformed(null);
            equal("34ABC123", p.exitPlate.getText(), "klavyeden yer seçimi");
        });

        test("HTML/özel karakterli geçersiz girdi güvenle gösterilir", () -> {
            ParkingDeskPanel p = newPanel();
            p.entryPlate.setText("<b>x</b>");
            p.entryButton.doClick();
            isTrue(p.message.getText().contains("&lt;b&gt;"), p.message.getText());
        });
    }
}
