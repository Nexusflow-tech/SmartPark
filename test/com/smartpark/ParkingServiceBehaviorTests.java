package com.smartpark;

import com.smartpark.application.EntryResult;
import com.smartpark.application.ExitResult;
import com.smartpark.application.OccupancyReport;
import com.smartpark.application.ParkingService;
import com.smartpark.application.ParkingSessionRepository;
import com.smartpark.domain.HourlyTariff;
import com.smartpark.domain.ParkingException;
import com.smartpark.domain.ParkingException.Reason;
import com.smartpark.domain.ParkingLot;
import com.smartpark.domain.allocation.FirstFitStrategy;
import com.smartpark.infrastructure.DemoLayouts;
import com.smartpark.infrastructure.InMemoryParkingSessionRepository;
import com.smartpark.infrastructure.ManualClock;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.HashSet;
import java.util.Set;
import java.util.function.Function;

import static com.smartpark.Check.equal;
import static com.smartpark.Check.fails;
import static com.smartpark.Check.isTrue;
import static com.smartpark.Check.test;
import static com.smartpark.domain.VehicleSize.LARGE;
import static com.smartpark.domain.VehicleSize.SMALL;
import static com.smartpark.domain.VehicleSize.STANDARD;

/**
 * Temel giriş–çıkış davranışı. Bu kontroller SOLID refactor'ından ÖNCE ve SONRA
 * aynen çalıştırılır; refactor davranışı değiştirmemelidir.
 */
public final class ParkingServiceBehaviorTests {

    private static ManualClock clock;
    private static Function<ParkingLot, ParkingSessionRepository> repositories;

    /** Test düzeneği: servisin nasıl kurulduğu yalnızca burada yazılır. */
    static ParkingService newService(ParkingLot lot) {
        clock = ManualClock.at("2026-12-15T09:00:00");
        return TestServices.service(lot, repositories.apply(lot), HourlyTariff.sample(), clock,
                new FirstFitStrategy());
    }

    /** Bellek içi depo ile çalıştırır. */
    public static void run() {
        run("bellek", lot -> new InMemoryParkingSessionRepository());
    }

    /** Aynı kontrolleri verilen depo türüyle çalıştırır (ör. her test için yeni bir SQLite dosyası). */
    public static void run(String storageLabel, Function<ParkingLot, ParkingSessionRepository> repositoryFactory) {
        repositories = repositoryFactory;
        System.out.println("ParkingServiceBehaviorTests [" + storageLabel + "]");

        test("giriş: uygun yer seçilir, kat ve yer numarası döner", () -> {
            ParkingService s = newService(DemoLayouts.standardLot());
            EntryResult r = s.checkIn("34 abc 123", STANDARD);
            equal("34ABC123", r.session().vehicle().plate(), "normalize plaka");
            equal(1, r.floorNumber(), "kat");
            equal(2, r.slotNumber(), "yer (ilk standart yer 1-02)");
        });

        test("aktif araç tekrar giriş yapamaz (farklı yazımla da)", () -> {
            ParkingService s = newService(DemoLayouts.standardLot());
            s.checkIn("34ABC123", STANDARD);
            ParkingException e = fails(Reason.ALREADY_PARKED, () -> s.checkIn("34 abc123", SMALL));
            isTrue(e.getMessage().contains("zaten otoparkta"), "mesaj anlaşılır olmalı");
            equal(1, s.occupancy().totalOccupied(), "başarısız giriş doluluğu değiştirmez");
        });

        test("saat geri alınırsa kayıt açık kalır, saat düzeldiğinde çıkış yapılabilir", () -> {
            ParkingService s = newService(DemoLayouts.standardLot());
            EntryResult entry = s.checkIn("34ABC123", STANDARD);
            clock.advance(Duration.ofSeconds(-1));
            ParkingException e = fails(Reason.EXIT_BEFORE_ENTRY, () -> s.checkOut("34ABC123"));
            isTrue(e.getMessage().contains("Sistem saati"), "görevliye nedeni bildir");
            equal(1, s.occupancy().totalOccupied(), "yer dolu kalmalı");
            equal(entry.session().id(), s.activeSessions().getFirst().id(), "aynı oturum korunmalı");
            clock.advance(Duration.ofSeconds(3601));
            equal(new BigDecimal("25.00"), s.checkOut("34ABC123").fee(), "ilk girişten tam bir saat");
            equal(0, s.occupancy().totalOccupied(), "başarılı çıkış yeri boşaltmalı");
        });

        test("bir yer aynı anda iki araca verilmez", () -> {
            ParkingService s = newService(DemoLayouts.standardLot());
            Set<String> given = new HashSet<>();
            String[] plates = {"01AA01", "01AA02", "01AA03", "01AA04", "01AA05", "01AA06", "01AA07", "01AA08"};
            for (String p : plates) {
                isTrue(given.add(s.checkIn(p, SMALL).slot().id()), "yer tekrar verildi: " + p);
            }
            equal(8, s.occupancy().totalOccupied(), "tüm yerler dolu");
            ParkingException e = fails(Reason.NO_SUITABLE_SLOT, () -> s.checkIn("01AA09", SMALL));
            isTrue(e.getMessage().contains("tamamen dolu"), "dolu otopark mesajı");
        });

        test("uygunsuz boyut: boş yer olsa bile sebep açıklanır", () -> {
            ParkingService s = newService(DemoLayouts.standardLot());
            s.checkIn("06LL01", LARGE);
            s.checkIn("06LL02", LARGE);
            ParkingException e = fails(Reason.NO_SUITABLE_SLOT, () -> s.checkIn("06LL03", LARGE));
            isTrue(e.getMessage().contains("Boş yerler:"), "boş yerler listelenmeli: " + e.getMessage());
            isTrue(e.getMessage().contains("yalnızca Büyük"), "kural açıklanmalı: " + e.getMessage());
            equal(2, s.occupancy().totalOccupied(), "doluluk değişmez");
        });

        test("çıkış: süre, ücret ve yerin boşalması", () -> {
            ParkingService s = newService(DemoLayouts.standardLot());
            String slotId = s.checkIn("34ABC123", STANDARD).slot().id();
            clock.advance(Duration.ofMinutes(61));
            ExitResult r = s.checkOut("34 abc 123");
            equal(Duration.ofMinutes(61), r.parkedTime(), "süre");
            equal(2L, r.billedHours(), "saat");
            equal(new BigDecimal("50.00"), r.fee(), "ücret");
            equal(0, s.occupancy().totalOccupied(), "yer boşaldı");
            equal(slotId, s.checkIn("35XYZ35", STANDARD).slot().id(), "boşalan yer yeniden verilebilir");
        });

        test("çıkış: tam saat sınırı (60 dk) 1 saat ücretlenir", () -> {
            ParkingService s = newService(DemoLayouts.standardLot());
            s.checkIn("34ABC123", SMALL);
            clock.advance(Duration.ofMinutes(60));
            equal(new BigDecimal("25.00"), s.checkOut("34ABC123").fee(), "ücret");
        });

        test("bilinmeyen araç çıkışı açıklayıcı hata verir", () -> {
            ParkingService s = newService(DemoLayouts.standardLot());
            ParkingException e = fails(Reason.NO_ACTIVE_SESSION, () -> s.checkOut("99ZZZ99"));
            isTrue(e.getMessage().contains("bulunamadı"), e.getMessage());
        });

        test("daha önce çıkmış araç tekrar çıkamaz, mesaj çıkış zamanını söyler", () -> {
            ParkingService s = newService(DemoLayouts.standardLot());
            s.checkIn("34ABC123", SMALL);
            s.checkOut("34ABC123");
            ParkingException e = fails(Reason.NO_ACTIVE_SESSION, () -> s.checkOut("34ABC123"));
            isTrue(e.getMessage().contains("çıkış yapmış"), e.getMessage());
        });

        test("çıkıştan sonra aynı araç yeniden giriş yapabilir", () -> {
            ParkingService s = newService(DemoLayouts.standardLot());
            s.checkIn("34ABC123", SMALL);
            s.checkOut("34ABC123");
            s.checkIn("34ABC123", SMALL);
            equal(1, s.occupancy().totalOccupied(), "doluluk");
        });

        test("kat bazında ve toplam doluluk güncellenir", () -> {
            ParkingService s = newService(DemoLayouts.standardLot());
            s.checkIn("01AA01", LARGE);  // 1-04
            s.checkIn("01AA02", LARGE);  // 2-04
            s.checkIn("01AA03", STANDARD); // 1-02
            OccupancyReport r = s.occupancy();
            equal(2, r.floor(1).occupied(), "kat 1");
            equal(1, r.floor(2).occupied(), "kat 2");
            equal(3, r.totalOccupied(), "toplam");
            equal(8, r.totalCapacity(), "kapasite");
            s.checkOut("01AA01");
            equal(1, s.occupancy().floor(1).occupied(), "çıkış sonrası kat 1");
        });

        test("geçersiz plaka reddedilir", () -> {
            ParkingService s = newService(DemoLayouts.standardLot());
            fails(Reason.INVALID_INPUT, () -> s.checkIn("  ", SMALL));
            fails(Reason.INVALID_INPUT, () -> s.checkIn("34-ABC-123", SMALL));
            equal(0, s.occupancy().totalOccupied(), "doluluk");
        });
    }
}
