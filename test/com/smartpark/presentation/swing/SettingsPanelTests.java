package com.smartpark.presentation.swing;

import com.smartpark.TestServices;
import com.smartpark.application.ParkingService;
import com.smartpark.domain.HourlyTariff;
import com.smartpark.domain.VehicleSize;
import com.smartpark.domain.allocation.SmallestFitStrategy;
import com.smartpark.infrastructure.DemoLayouts;
import com.smartpark.infrastructure.InMemoryParkingSessionRepository;
import com.smartpark.infrastructure.ManualClock;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;

import static com.smartpark.Check.equal;
import static com.smartpark.Check.isTrue;
import static com.smartpark.Check.test;

/** Ayarlar paneli ve ana ekranla bağlantısı (pencere açmadan). */
public final class SettingsPanelTests {

    private SettingsPanelTests() {
    }

    private static String text(javax.swing.JLabel label) {
        return label.getText().replaceAll("<[^>]+>", "").replace("&nbsp;", " ");
    }

    public static void run() {
        System.out.println("SettingsPanelTests (Swing, headless)");

        test("panel güncel tarifeyi ve katları gösterir", () -> {
            SettingsPanel p = new SettingsPanel(service(ManualClock.at("2026-12-15T09:00:00")), () -> { });
            equal("0.00", p.entryFee.getText(), "giriş ücreti alanı");
            equal("25.00", p.hourlyRate.getText(), "saatlik ücret alanı");
            equal(2, p.floorsModel.getRowCount(), "kat satırı");
            equal(4, p.floorsModel.getValueAt(0, 4), "kat 1 toplam yer");
        });

        test("spinner'larla yeni kat eklenir, ana ekran yenilenir", () -> {
            ParkingService s = service(ManualClock.at("2026-12-15T09:00:00"));
            AtomicInteger refreshed = new AtomicInteger();
            SettingsPanel p = new SettingsPanel(s, refreshed::incrementAndGet);
            p.small.setValue(10);
            p.standard.setValue(15);
            p.large.setValue(5);
            p.addFloor.doClick();
            equal(3, p.floorsModel.getRowCount(), "tablo satırı");
            equal(30, s.lot().floor(3).orElseThrow().slots().size(), "kat 3 yer sayısı");
            equal(1, refreshed.get(), "ana ekran yenileme çağrısı");
            isTrue(text(p.message).contains("Kat 3 eklendi: 30 yer"), p.message.getText());
            equal(ParkingDeskPanel.OK_COLOR, p.message.getForeground(), "yeşil mesaj");
        });

        test("tarife Türkçe virgülle girilebilir; geçersiz tutar kırmızı hata verir ve tarife değişmez", () -> {
            ParkingService s = service(ManualClock.at("2026-12-15T09:00:00"));
            SettingsPanel p = new SettingsPanel(s, () -> { });
            p.entryFee.setText("12,50");
            p.hourlyRate.setText("30");
            p.saveTariff.doClick();
            equal(new HourlyTariff(new BigDecimal("12.50"), new BigDecimal("30.00")), s.tariff(), "kaydedilen tarife");
            p.hourlyRate.setText("abc");
            p.saveTariff.doClick();
            equal(ParkingDeskPanel.ERROR_COLOR, p.message.getForeground(), "kırmızı mesaj");
            isTrue(text(p.message).contains("Saatlik ücret bir tutar olmalıdır"), p.message.getText());
            equal(new BigDecimal("30.00"), s.tariff().hourlyRate(), "tarife değişmedi");
            p.preset.doClick();
            equal(new BigDecimal("30.00"), s.tariff().hourlyRate(), "kaydetmeden değişmez");
            p.saveTariff.doClick();
            equal(HourlyTariff.parkingDefault(), s.tariff(), "otopark tarifesi");
        });

        test("dolu kat silinmek istenirse sebep gösterilir", () -> {
            ParkingService s = service(ManualClock.at("2026-12-15T09:00:00"));
            s.checkIn("34ABC01", VehicleSize.SMALL);
            SettingsPanel p = new SettingsPanel(s, () -> { });
            p.selectFloor(1);
            p.removeFloor.doClick();
            isTrue(text(p.message).contains("Kat 1 boş değil"), p.message.getText());
            equal(2, s.lot().floors().size(), "kat silinmedi");
        });

        test("kat seçilmeden güncelle/sil denenirse yönlendirici mesaj", () -> {
            SettingsPanel p = new SettingsPanel(service(ManualClock.at("2026-12-15T09:00:00")), () -> { });
            p.updateFloor.doClick();
            isTrue(text(p.message).contains("Önce tablodan bir kat seçin"), p.message.getText());
        });

        test("ana ekran: başlık yeni tarifeyi, çıkış mesajı girişteki tarifeyi gösterir", () -> {
            ManualClock clock = ManualClock.at("2026-12-15T09:00:00");
            ParkingService s = service(clock);
            ParkingDeskPanel desk = new ParkingDeskPanel(s);
            s.changeTariff(new BigDecimal("10"), new BigDecimal("25"));
            desk.refresh();
            isTrue(text(desk.tariffInfo).contains("İlk saat 35.00 TL · Sonraki her başlayan saat 25.00 TL"), desk.tariffInfo.getText());
            desk.entryPlate.setText("34GIR01");
            desk.entryButton.doClick();
            clock.advance(Duration.ofMinutes(61));
            desk.exitPlate.setText("34GIR01");
            desk.exitButton.doClick();
            isTrue(text(desk.message).contains("İlk saat 35.00 TL + 1 ek saat × 25.00 TL = 60.00 TL"), desk.message.getText());
        });
    }

    private static ParkingService service(ManualClock clock) {
        return TestServices.service(DemoLayouts.standardLot(), new InMemoryParkingSessionRepository(),
                HourlyTariff.sample(), clock, new SmallestFitStrategy());
    }
}
