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
        ParkingService service = TestServices.service(DemoLayouts.threeFloorLot(), new InMemoryParkingSessionRepository(),
                HourlyTariff.parkingDefault(), clock, new SmallestFitStrategy());
        return new ParkingDeskPanel(service);
    }

    static ManualClock clockForSnapshot() {
        return clock;
    }

    private static String text(javax.swing.JLabel label) {
        return label.getText().replaceAll("<[^>]+>", "");
    }

    private static int[] bayPixels(ParkingDeskPanel desk) {
        var tile = desk.floorMap.tileFor("1-03");
        tile.setSize(180, 124);
        var image = new BufferedImage(180, 124, BufferedImage.TYPE_INT_RGB);
        var g = image.createGraphics();
        try {
            tile.printAll(g);
        } finally {
            g.dispose();
        }
        // Durum ışığı ve plaka dışındaki araç çizim alanını karşılaştır.
        return image.getRGB(30, 25, 120, 65, null, 0, 120);
    }

    public static void run() {
        System.out.println("SwingDeskTests (headless)");

        test("kayıt başarılı, sonraki okuma hatalıysa görevliye tekrar giriş önerilmez", () -> {
            var repo = new InMemoryParkingSessionRepository() {
                @Override public java.util.List<com.smartpark.domain.ParkingSession> findAllActive() {
                    var active = super.findAllActive();
                    if (!active.isEmpty()) throw new com.smartpark.application.StorageException("okuma", null);
                    return active;
                }
            };
            var desk = new ParkingDeskPanel(TestServices.service(DemoLayouts.threeFloorLot(), repo,
                    HourlyTariff.parkingDefault(), ManualClock.at("2026-12-15T09:00:00"), new SmallestFitStrategy()));
            desk.entryPlate.setText("34TEST");
            desk.onEntry();
            isTrue(text(desk.message).contains("kaydedildi"), text(desk.message));
            isTrue(repo.findLatestByPlate("34TEST").isPresent(), "araç kayıtlı");
        });

        test("ölçüm aracı mevcut dosyanın üzerine yazmaz", () -> {
            var path = com.smartpark.TempDatabases.newFile();
            java.nio.file.Files.writeString(path, "koru");
            try {
                ResponseTimeBenchmark.main(new String[]{"--db=" + path});
                throw new AssertionError("mevcut dosya reddedilmeliydi");
            } catch (java.nio.file.FileAlreadyExistsException expected) {
                equal("koru", java.nio.file.Files.readString(path), "içerik");
            }
        });

        test("sunum boyutunda iki sıra, işlem sonucu ve çıkış düğmesi görünür", () -> {
            var desk = newPanel();
            desk.addClock(new DemoClockBar(clock));
            for (int height : new int[]{640, 796, 680}) {
                desk.setSize(1024, height);
                SwingSnapshot.layout(desk);
                for (var item : java.util.List.of(desk.floorMap.tileFor("1-01"), desk.floorMap.tileFor("1-10"),
                        desk.exitButton, desk.message)) {
                    var bounds = javax.swing.SwingUtilities.convertRectangle(item.getParent(), item.getBounds(), desk);
                    isTrue(bounds.height > 0 && desk.getBounds().contains(bounds), bounds.toString());
                    isTrue(item.getVisibleRect().height == bounds.height, "görünürlük " + bounds);
                }
            }
        });

        test("balon geçen süreyi ve girişteki büyük araç tarifesini gösterir", () -> {
            var desk = newPanel();
            desk.entrySize.setSelectedItem(VehicleSize.LARGE);
            desk.entryPlate.setText("34BUS");
            desk.onEntry();
            var bay = desk.floorMap.tileFor("1-09");
            isTrue(bay.getToolTipText(null).contains("250.00 TL"), "ilk saat");
            clock.advance(Duration.ofMinutes(75));
            String hint = bay.getToolTipText(null);
            isTrue(hint.contains("1 sa 15 dk") && hint.contains("275.00 TL"), hint);
        });

        test("sunum provası 200, 275 ve 40 TL ile dolu kat korumasını doğrular", () -> {
            var manual = ManualClock.at("2026-12-15T09:00:00");
            var service = TestServices.service(DemoLayouts.threeFloorLot(), new InMemoryParkingSessionRepository(),
                    HourlyTariff.parkingDefault(), manual, new SmallestFitStrategy());
            var desk = new ParkingDeskPanel(service);
            desk.entryPlate.setText("34ABC123");
            desk.onEntry();
            desk.entryPlate.setText("34ABC123");
            desk.onEntry();
            isTrue(text(desk.message).contains("zaten"), text(desk.message));
            desk.entrySize.setSelectedItem(VehicleSize.LARGE);
            for (int i = 1; i <= 7; i++) {
                desk.entryPlate.setText("B" + i);
                desk.onEntry();
            }
            equal(7, service.occupancy().totalOccupied(), "yedinci büyük araç reddedilir");
            manual.advance(Duration.ofHours(1));
            desk.floorMap.selectFloor(1);
            desk.exitPlate.setText("34ABC123");
            desk.onExit();
            isTrue(text(desk.message).contains("200.00 TL"), text(desk.message));
            manual.advance(Duration.ofMinutes(15));
            desk.exitPlate.setText("B1");
            desk.onExit();
            isTrue(text(desk.message).contains("275.00 TL"), text(desk.message));
            var settings = new SettingsPanel(service, desk::refresh);
            settings.entryFee.setText("10");
            settings.hourlyRate.setText("30");
            settings.onSaveTariff();
            settings.small.setValue(10);
            settings.standard.setValue(15);
            settings.large.setValue(5);
            settings.onAddFloor();
            equal(60, service.occupancy().totalCapacity(), "yeni kat");
            desk.entrySize.setSelectedItem(VehicleSize.STANDARD);
            desk.entryPlate.setText("06YENI");
            desk.onEntry();
            manual.advance(Duration.ofHours(1));
            desk.exitPlate.setText("06YENI");
            desk.onExit();
            isTrue(text(desk.message).contains("40.00 TL"), text(desk.message));
            desk.floorMap.selectFloor(1);
            String previous = desk.floorMap.tileFor("1-10").getToolTipText(null);
            isTrue(previous.contains("B2") && previous.contains("300.00 TL"), previous);
            settings.selectFloor(1);
            settings.onRemoveFloor();
            isTrue(text(settings.message).contains("boş değil"), text(settings.message));
        });

        test("ayar kaydından sonra ana ekran okunamazsa başarı bilgisi korunur", () -> {
            var service = TestServices.service(DemoLayouts.threeFloorLot(), new InMemoryParkingSessionRepository(),
                    HourlyTariff.parkingDefault(), ManualClock.at("2026-12-15T09:00:00"), new SmallestFitStrategy());
            var settings = new SettingsPanel(service, () -> {
                throw new com.smartpark.application.StorageException("okuma", null);
            });
            settings.hourlyRate.setText("30");
            settings.onSaveTariff();
            equal("30.00", service.tariff().hourlyRate().toPlainString(), "kayıt");
            isTrue(text(settings.message).contains("kaydedildi"), text(settings.message));
        });

        test("araç soldan yaklaşır, yerine döner, geri çıkar ve sağdan ayrılır", () -> {
            for (int x : new int[]{90, 270, 450, 630, 810}) {
                var in = new ParkingMotion.Route(x, 180, 330, 900, true, false);
                var out = new ParkingMotion.Route(x, 180, 330, 900, false, false);
                var lowerIn = new ParkingMotion.Route(x, 180, 330, 900, true, true);
                var lowerOut = new ParkingMotion.Route(x, 180, 330, 900, false, true);
                equal(in.laneY(), lowerIn.laneY(), "ortak yol");
                equal(Math.PI / 2, lowerIn.at(lowerIn.durationMs()).angle(), "alt sıranın yönü");
                equal(lowerIn.at(lowerIn.durationMs()), lowerOut.at(0), "alt sıra çıkış başlangıcı");
                equal(out.at(out.durationMs()), lowerOut.at(lowerOut.durationMs()), "ortak çıkış");
                isTrue(in.at(0).x() < 0, "soldan giriş");
                var parked = in.at(in.durationMs());
                equal((double) x, parked.x(), "yer merkezi");
                equal((double) ParkingMotion.parkedY(ParkingMotion.bayHeight(330), false), parked.y(), "park derinliği");
                equal(-Math.PI / 2, parked.angle(), "park yönü");
                equal(parked, out.at(0), "park ve çıkış aynı konumda birleşmeli");
                double before = in.at(in.driveMs()).x() - in.at(in.driveMs()-1).x();
                double after = in.at(in.driveMs()+1).x() - in.at(in.driveMs()).x();
                isTrue(before > 0.05 && Math.abs(before-after) < 0.01, "dönüşte hız sürekliliği");
                for (int t = 0; t <= ParkingMotion.TURN_MS; t += 15) {
                    var pose = in.at(in.driveMs() + t);
                    var reverse = out.at(t);
                    isTrue(lowerIn.at(lowerIn.driveMs() + t).y() >= in.laneY(), "alt sıraya dönüş");
                    isTrue(lowerOut.at(t).y() >= in.laneY(), "alt sıradan çıkış");
                    isTrue(reverse.x() <= x && reverse.x() >= out.junction(), "geri manevra sınırı");
                    isTrue(reverse.y() >= parked.y() && reverse.y() <= out.laneY(), "geri dönüş şeridi");
                    isTrue(pose.y() <= in.laneY() && pose.y() >= parked.y(), "şerit sınırı");
                }
                equal(out.at(ParkingMotion.TURN_MS), out.at(ParkingMotion.TURN_MS + 100), "vites geçişi");
                isTrue(out.at(out.durationMs()).x() > 900, "sağdan çıkış");
            }
        });

        test("ikinci kata giriş ve çıkış doğru katı açar, sekmeler arasında geçiş yapılır", () -> {
            ParkingDeskPanel p = newPanel();
            p.entrySize.setSelectedItem(VehicleSize.LARGE);
            for (String plate : new String[]{"34ABC11", "34ABC12", "34ABC22"}) {
                p.entryPlate.setText(plate);
                p.onEntry();
            }
            equal(FloorMapPanel.OCCUPIED, p.floorMap.tileFor("2-09").getBackground(), "ikinci kat");
            ((javax.swing.JButton) p.floorMap.tabs.getComponent(0)).doClick();
            isTrue(p.floorMap.tileFor("1-04") != null, "birinci kat");
            equal(FloorMapPanel.OCCUPIED, p.floorMap.tileFor("1-10").getBackground(), "ikinci sıra");
            p.exitPlate.setText("34ABC22");
            p.onExit();
            equal(FloorMapPanel.FREE, p.floorMap.tileFor("2-09").getBackground(), "çıkış katı");
        });

        test("ekran açılışta boş otoparkı gösterir", () -> {
            ParkingDeskPanel p = newPanel();
            isTrue(text(p.occupancy).contains("Toplam 0/30"), p.occupancy.getText());
            equal(3, p.floorMap.tabs.getComponentCount(), "kat sayısı");
            p.floorMap.setSize(850, 330);
            p.floorMap.doLayout();
            p.floorMap.getComponent(0).doLayout();
            for (int i = 1; i <= 5; i++) {
                var top = p.floorMap.tileFor("1-0" + i);
                var bottom = p.floorMap.tileFor("1-" + String.format("%02d", i + 5));
                equal(top.getX(), bottom.getX(), "karşılıklı yerler");
                isTrue(top.getWidth() > 0 && top.getHeight() < 165 && bottom.getY() > 165, "ortak şerit");
                isTrue(bottom.getY() + bottom.getHeight() <= 330, "alt sıra görünür");
            }
            isTrue(p.floorMap.tileFor("1-01") != null, "kutucuk var");
        });

        test("giriş formu: yer gösterilir, doluluk ve kat görünümü güncellenir", () -> {
            ParkingDeskPanel p = newPanel();
            p.entryPlate.setText("34 abc 123");
            p.entrySize.setSelectedItem(VehicleSize.STANDARD);
            p.entryButton.doClick();
            isTrue(text(p.message).contains("34ABC123") && text(p.message).contains("Kat 1 / Yer 03"), text(p.message));
            equal(ParkingDeskPanel.OK_COLOR, p.message.getForeground(), "başarı rengi");
            isTrue(text(p.occupancy).contains("Toplam 1/30"), p.occupancy.getText());
            equal("Kat 1   1/10", ((javax.swing.JButton) p.floorMap.tabs.getComponent(0)).getText(), "kat sekmesi");
            equal(FloorMapPanel.OCCUPIED, p.floorMap.tileFor("1-03").getBackground(), "1-03 dolu renk");
            equal("30", p.capacity.getText(), "toplam kapasite");
            equal("29", p.available.getText(), "boş yer");
            equal("1", p.taken.getText(), "dolu yer");
            equal("%3,33", p.percent.getText(), "doluluk oranı");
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
            isTrue(text(p.occupancy).contains("Toplam 1/30"), p.occupancy.getText());
            equal("34ABC123", p.entryPlate.getText(), "hatalı girdi düzeltmek için kalır");
        });

        test("uygun yer yoksa sebep ekranda görünür", () -> {
            ParkingDeskPanel p = newPanel();
            for (String plate : new String[]{"06LL01", "06LL02", "06LL03", "06LL04", "06LL05", "06LL06", "06LL07"}) {
                p.entryPlate.setText(plate);
                p.entrySize.setSelectedItem(VehicleSize.LARGE);
                p.entryButton.doClick();
            }
            isTrue(text(p.message).contains("Boş yerler:") && text(p.message).contains("yalnızca Büyük"), text(p.message));
        });

        test("çıkış formu: 61 dk sonra 2 saat ve 225.00 TL gösterilir, yer boşalır", () -> {
            ParkingDeskPanel p = newPanel();
            int[] empty = bayPixels(p);
            p.entryPlate.setText("34ABC123");
            p.entryButton.doClick();
            isTrue(!Arrays.equals(empty, bayPixels(p)), "araç girdiğinde park çizimi değişmeli");
            clock.advance(Duration.ofMinutes(61));
            p.exitPlate.setText("34abc123");
            p.exitButton.doClick();
            String m = text(p.message);
            isTrue(m.contains("2 saat") && m.contains("225.00 TL"), m);
            isTrue(text(p.occupancy).contains("Toplam 0/30"), p.occupancy.getText());
            equal(FloorMapPanel.FREE, p.floorMap.tileFor("1-03").getBackground(), "1-03 boş renk");
            equal("30", p.available.getText(), "çıkış sonrası boş yer");
            equal("%0", p.percent.getText(), "çıkış sonrası oran");
            isTrue(Arrays.equals(empty, bayPixels(p)), "çıkışta boş park çizimi geri gelmeli");
        });

        test("büyük araçta 75 dakika için 225 TL ve tek seferlik 50 TL", () -> {
            ParkingDeskPanel p = newPanel();
            p.entrySize.setSelectedItem(VehicleSize.LARGE);
            p.entryPlate.setText("34BUY50");
            p.onEntry();
            clock.advance(Duration.ofMinutes(75));
            p.exitPlate.setText("34BUY50");
            p.onExit();
            isTrue(text(p.message).contains("büyük araç 50.00 TL = 275.00 TL"), text(p.message));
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
            javax.swing.JPanel tile = p.floorMap.tileFor("1-03");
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
