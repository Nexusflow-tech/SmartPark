package com.smartpark;

import com.smartpark.application.ExitResult;
import com.smartpark.application.ParkingService;
import com.smartpark.application.ParkingSettings;
import com.smartpark.application.ParkingSettingsRepository;
import com.smartpark.application.StorageException;
import com.smartpark.bootstrap.SmartParkApp;
import com.smartpark.bootstrap.SmartParkSetup;
import com.smartpark.domain.HourlyTariff;
import com.smartpark.domain.ParkingException;
import com.smartpark.domain.ParkingException.Reason;
import com.smartpark.domain.ParkingFloor;
import com.smartpark.domain.ParkingSession;
import com.smartpark.domain.allocation.SmallestFitStrategy;
import com.smartpark.infrastructure.DemoLayouts;
import com.smartpark.infrastructure.InMemoryParkingSessionRepository;
import com.smartpark.infrastructure.InMemoryParkingSettingsRepository;
import com.smartpark.infrastructure.ManualClock;
import com.smartpark.infrastructure.SqliteParkingSessionRepository;
import com.smartpark.infrastructure.SqliteParkingSettingsRepository;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import java.time.Duration;

import static com.smartpark.Check.equal;
import static com.smartpark.Check.fails;
import static com.smartpark.Check.isTrue;
import static com.smartpark.Check.test;
import static com.smartpark.domain.VehicleSize.LARGE;
import static com.smartpark.domain.VehicleSize.SMALL;
import static com.smartpark.domain.VehicleSize.STANDARD;

/**
 * Görevlinin ayarlayabildiği yerleşim (kat ekle/güncelle/sil, kat başına boyut adedi) ve tarife
 * (giriş ücreti + saatlik ücret; içerideki araç girişteki tarifeyle öder).
 */
public final class SettingsTests {

    private static final ParkingSettings DEFAULTS = new ParkingSettings(DemoLayouts.standardLot(), HourlyTariff.sample());

    private static BigDecimal tl(String amount) {
        return new BigDecimal(amount);
    }

    private static ParkingService memory(ManualClock clock) {
        return new ParkingService(new InMemoryParkingSettingsRepository(DEFAULTS), new InMemoryParkingSessionRepository(),
                clock, new SmallestFitStrategy());
    }

    /** Aynı dosyayı yeniden açmak = uygulamayı kapatıp açmak. */
    private static ParkingService sqlite(Path db, ManualClock clock) {
        return new ParkingService(new SqliteParkingSettingsRepository(db, DEFAULTS), new SqliteParkingSessionRepository(db),
                clock, new SmallestFitStrategy());
    }

    public static void run() {
        System.out.println("SettingsTests (tarife)");
        HourlyTariff withEntry = new HourlyTariff(tl("10"), tl("25"));

        test("giriş 10 + saatlik 25: 0 dk -> 35.00, tam 60 dk -> 35.00, 61 dk -> 60.00", () -> {
            equal(tl("35.00"), withEntry.feeFor(Duration.ZERO), "0 dk");
            equal(tl("35.00"), withEntry.feeFor(Duration.ofMinutes(60)), "60 dk");
            equal(tl("60.00"), withEntry.feeFor(Duration.ofMinutes(61)), "61 dk");
        });
        test("giriş ücreti 0 ise eski tarifeyle aynı: 61 dk -> 50.00", () ->
                equal(tl("50.00"), new HourlyTariff(tl("0"), tl("25")).feeFor(Duration.ofMinutes(61)), "ücret"));
        test("geçersiz tarife reddedilir: negatif giriş, 0 saatlik, 3 ondalık, üst sınır", () -> {
            for (String[] bad : new String[][]{{"-1", "25"}, {"0", "0"}, {"0", "25.005"}, {"100000.01", "25"}}) {
                try {
                    new HourlyTariff(tl(bad[0]), tl(bad[1]));
                    throw new AssertionError("reddedilmeliydi: " + String.join(" / ", bad));
                } catch (IllegalArgumentException expected) {
                    // beklenen
                }
            }
        });
        test("açıklama giriş ücretini yalnızca varsa gösterir", () -> {
            isTrue(withEntry.describe().startsWith("giriş 10.00 TL + başlayan her saat 25.00 TL"), withEntry.describe());
            equal("başlayan her saat 25.00 TL (en az 1 saat)", HourlyTariff.sample().describe(), "açıklama");
        });

        System.out.println("SettingsTests (servis kuralları)");

        test("yeni tarife yalnızca yeni girişlere uygulanır; içerideki araç girişteki tarifeyle öder", () -> {
            ManualClock clock = ManualClock.at("2026-12-15T09:00:00");
            ParkingService s = memory(clock);
            s.checkIn("34OLD01", STANDARD);                 // 25 TL/saat, giriş ücretsiz
            s.changeTariff(tl("10"), tl("40"));
            s.checkIn("34NEW02", STANDARD);                 // giriş 10 + 40 TL/saat
            clock.advance(Duration.ofMinutes(61));
            equal(tl("50.00"), s.checkOut("34OLD01").fee(), "eski tarifeyle giren");
            equal(tl("90.00"), s.checkOut("34NEW02").fee(), "yeni tarifeyle giren");
        });
        test("geçersiz tarife girişi INVALID_INPUT verir ve tarife değişmez", () -> {
            ParkingService s = memory(ManualClock.at("2026-12-15T09:00:00"));
            fails(Reason.INVALID_INPUT, () -> s.changeTariff(tl("5"), tl("0")));
            equal(HourlyTariff.sample(), s.tariff(), "tarife");
        });
        test("kat ekleme: 10 K + 15 S + 5 B = 30 yer, Kat 3, küçükten büyüğe numaralı", () -> {
            ParkingService s = memory(ManualClock.at("2026-12-15T09:00:00"));
            ParkingFloor f = s.addFloor(10, 15, 5);
            equal(3, f.number(), "kat no");
            equal(30, f.slots().size(), "yer sayısı");
            equal("3-01", f.slots().get(0).id(), "ilk yer");
            equal("3-30", f.slots().get(29).id(), "son yer");
            equal(SMALL, f.slots().get(9).size(), "3-10");
            equal(STANDARD, f.slots().get(10).size(), "3-11");
            equal(LARGE, f.slots().get(25).size(), "3-26");
            equal(38, s.occupancy().totalCapacity(), "toplam kapasite");
        });
        test("içeride araç varken de kat eklenebilir ve yeni kat hemen kullanılır", () -> {
            ParkingService s = memory(ManualClock.at("2026-12-15T09:00:00"));
            s.checkIn("06BUY01", LARGE);
            s.checkIn("06BUY02", LARGE);                    // iki büyük yer doldu
            fails(Reason.NO_SUITABLE_SLOT, () -> s.checkIn("06BUY03", LARGE));
            s.addFloor(0, 0, 1);
            equal("3-01", s.checkIn("06BUY03", LARGE).slot().id(), "yeni kattaki yer");
        });
        test("dolu kat güncellenemez ve silinemez; yerleşim değişmez", () -> {
            ParkingService s = memory(ManualClock.at("2026-12-15T09:00:00"));
            s.checkIn("34ABC01", SMALL);                    // Smallest Fit -> 1-01
            ParkingException e = fails(Reason.LAYOUT_CHANGE_REJECTED, () -> s.updateFloor(1, 5, 5, 5));
            isTrue(e.getMessage().contains("boş değil") && e.getMessage().contains("1 araç"), e.getMessage());
            fails(Reason.LAYOUT_CHANGE_REJECTED, () -> s.removeFloor(1));
            equal(4, s.lot().floor(1).orElseThrow().slots().size(), "kat 1 aynı");
        });
        test("boş kat güncellenir ve silinir; diğer katların numarası değişmez", () -> {
            ParkingService s = memory(ManualClock.at("2026-12-15T09:00:00"));
            s.addFloor(1, 1, 1);                            // Kat 3
            s.checkIn("34KAT03", SMALL);                    // 1-01
            equal(12, s.updateFloor(2, 4, 4, 4).slots().size(), "kat 2 yeni yer sayısı");
            s.removeFloor(2);
            equal("[1, 3]", s.lot().floors().stream().map(ParkingFloor::number).toList().toString(), "kalan katlar");
            equal(4, s.lot().nextFloorNumber(), "sıradaki kat no");
        });
        test("son kat silinemez, olmayan kat için anlaşılır hata", () -> {
            ParkingService s = memory(ManualClock.at("2026-12-15T09:00:00"));
            s.removeFloor(2);
            fails(Reason.LAYOUT_CHANGE_REJECTED, () -> s.removeFloor(1));
            isTrue(fails(Reason.LAYOUT_CHANGE_REJECTED, () -> s.updateFloor(7, 1, 0, 0)).getMessage().contains("Kat 7 yok"), "mesaj");
        });
        test("geçersiz yer sayıları reddedilir: toplam 0, negatif, 200'den fazla", () -> {
            ParkingService s = memory(ManualClock.at("2026-12-15T09:00:00"));
            fails(Reason.INVALID_INPUT, () -> s.addFloor(0, 0, 0));
            fails(Reason.INVALID_INPUT, () -> s.addFloor(-1, 5, 0));
            fails(Reason.INVALID_INPUT, () -> s.addFloor(100, 100, 1));
            equal(2, s.lot().floors().size(), "kat sayısı aynı");
        });
        test("en fazla " + ParkingService.MAX_FLOORS + " kat", () -> {
            ParkingService s = memory(ManualClock.at("2026-12-15T09:00:00"));
            while (s.lot().floors().size() < ParkingService.MAX_FLOORS) {
                s.addFloor(1, 0, 0);
            }
            fails(Reason.LAYOUT_CHANGE_REJECTED, () -> s.addFloor(1, 0, 0));
        });
        test("ayar kaydı başarısızsa ekrandaki yerleşim ve tarife değişmez", () -> {
            ParkingSettingsRepository broken = new ParkingSettingsRepository() {
                @Override
                public ParkingSettings load() {
                    return DEFAULTS;
                }

                @Override
                public void save(ParkingSettings settings) {
                    throw new StorageException("disk dolu (test)", null);
                }
            };
            ParkingService s = new ParkingService(broken, new InMemoryParkingSessionRepository(),
                    ManualClock.at("2026-12-15T09:00:00"), new SmallestFitStrategy());
            try {
                s.addFloor(1, 1, 1);
                throw new AssertionError("StorageException bekleniyordu");
            } catch (StorageException expected) {
                // beklenen
            }
            try {
                s.changeTariff(tl("1"), tl("2"));
                throw new AssertionError("StorageException bekleniyordu");
            } catch (StorageException expected) {
                // beklenen
            }
            equal(2, s.lot().floors().size(), "kat sayısı");
            equal(HourlyTariff.sample(), s.tariff(), "tarife");
        });

        System.out.println("SettingsTests (SQLite)");

        test("yerleşim ve tarife yeniden açılışta aynen gelir", () -> {
            Path db = TempDatabases.newFile();
            ManualClock clock = ManualClock.at("2026-12-15T09:00:00");
            ParkingService first = sqlite(db, clock);
            first.addFloor(10, 15, 5);
            first.removeFloor(2);
            first.changeTariff(tl("10.50"), tl("30"));
            ParkingService reopened = sqlite(db, clock);
            equal("[1, 3]", reopened.lot().floors().stream().map(ParkingFloor::number).toList().toString(), "katlar");
            equal(15, reopened.lot().floor(3).orElseThrow().count(STANDARD), "kat 3 standart");
            equal(new HourlyTariff(tl("10.50"), tl("30.00")), reopened.tariff(), "tarife");
        });
        test("içerideki aracın girişteki tarifesi yeniden açılışta korunur", () -> {
            Path db = TempDatabases.newFile();
            ManualClock clock = ManualClock.at("2026-12-15T09:00:00");
            ParkingService first = sqlite(db, clock);
            first.checkIn("34TAR01", STANDARD);             // 25 TL/saat
            first.changeTariff(tl("10"), tl("40"));
            ParkingService reopened = sqlite(db, clock);
            clock.advance(Duration.ofMinutes(61));
            ExitResult r = reopened.checkOut("34TAR01");
            equal(tl("50.00"), r.fee(), "girişteki tarifeyle ücret");
            equal(HourlyTariff.sample(), r.session().tariff(), "oturumun tarifesi");
        });
        test("silinen kattaki eski kayıt okunur: aynı plakayla çıkış anlaşılır hata verir", () -> {
            Path db = TempDatabases.newFile();
            ManualClock clock = ManualClock.at("2026-12-15T09:00:00");
            ParkingService s = sqlite(db, clock);
            s.addFloor(0, 0, 1);
            s.checkIn("06BUY01", LARGE);
            s.checkIn("06BUY02", LARGE);
            s.checkIn("06BUY03", LARGE);                    // 3-01
            clock.advance(Duration.ofMinutes(30));
            s.checkOut("06BUY03");
            s.removeFloor(3);
            ParkingService reopened = sqlite(db, clock);
            ParkingException e = fails(Reason.NO_ACTIVE_SESSION, () -> reopened.checkOut("06BUY03"));
            isTrue(e.getMessage().contains("çıkış yapmış"), e.getMessage());
        });
        test("büyük araç farkı oturumda saklanır, büyük yere giren standart araç fark ödemez", () -> {
            Path db = TempDatabases.newFile();
            ManualClock clock = ManualClock.at("2026-12-15T09:00:00");
            ParkingService s = sqlite(db, clock);
            s.changeTariff(tl("175"), tl("25"));
            s.checkIn("34BUY01", LARGE);
            for (int i = 1; i <= 3; i++) s.checkIn("34STD0" + i, STANDARD);
            equal(LARGE, s.checkIn("34STD04", STANDARD).slot().size(), "büyük yere taşma");
            s.changeTariff(tl("0"), tl("10"));
            clock.advance(Duration.ofMinutes(60));
            ParkingService reopened = sqlite(db, clock);
            equal(tl("250.00"), reopened.checkOut("34BUY01").fee(), "büyük araç");
            equal(tl("200.00"), reopened.checkOut("34STD04").fee(), "standart araç");
        });
        test("eski biçimli smartpark.db (tarife/boyut sütunları yok) açılır ve doğru ücretlenir", () -> {
            Path db = TempDatabases.newFile();
            try (Connection c = DriverManager.getConnection("jdbc:sqlite:" + db.toAbsolutePath());
                 Statement st = c.createStatement()) {
                st.execute("CREATE TABLE parking_session (id TEXT PRIMARY KEY, plate TEXT NOT NULL,"
                        + " vehicle_size TEXT NOT NULL, slot_id TEXT NOT NULL, entry_time TEXT NOT NULL,"
                        + " exit_time TEXT, fee TEXT, CHECK ((exit_time IS NULL) = (fee IS NULL)))");
                st.execute("INSERT INTO parking_session VALUES ('a', '34ESK01', 'STANDARD', '1-02',"
                        + " '2026-12-15T09:00:00', NULL, NULL)");
                st.execute("INSERT INTO parking_session VALUES ('b', '06ESK02', 'LARGE', '1-04',"
                        + " '2026-12-14T09:00:00', '2026-12-14T10:00:00', '25.00')");
            }
            SmartParkApp app = SmartParkSetup.defaults().sqlite(db).build(); // gerçek kurulum sırası
            var previous = new SqliteParkingSessionRepository(db).findLatestByPlate("06ESK02").orElseThrow();
            equal(tl("0.00"), previous.surcharge(), "önceki büyük araç kaydı değişmez");
            equal(1, app.service().occupancy().totalOccupied(), "aktif eski kayıt");
            equal(8, app.service().occupancy().totalCapacity(), "o zamanki yerleşim");
            app.close();

            ManualClock clock = ManualClock.at("2026-12-15T10:01:00");
            ParkingService s = sqlite(db, clock);
            ParkingSession old = s.activeSessions().get(0);
            equal(STANDARD, old.slot().size(), "yer boyutu doldu");
            equal(HourlyTariff.sample(), old.tariff(), "o zamanki tarife");
            equal(tl("50.00"), s.checkOut("34ESK01").fee(), "61 dk eski tarifeyle");
            isTrue(fails(Reason.NO_ACTIVE_SESSION, () -> s.checkOut("06ESK02")).getMessage().contains("çıkış yapmış"),
                    "kapanmış eski kayıt okunur");
        });
    }
}
