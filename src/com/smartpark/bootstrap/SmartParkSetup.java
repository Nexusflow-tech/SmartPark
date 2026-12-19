package com.smartpark.bootstrap;

import com.smartpark.application.ParkingService;
import com.smartpark.application.ParkingSessionRepository;
import com.smartpark.application.ParkingSettings;
import com.smartpark.application.ParkingSettingsRepository;
import com.smartpark.domain.HourlyTariff;
import com.smartpark.domain.ParkingLot;
import com.smartpark.domain.allocation.FirstFitStrategy;
import com.smartpark.domain.allocation.SlotAllocationStrategy;
import com.smartpark.domain.allocation.SmallestFitStrategy;
import com.smartpark.infrastructure.DemoLayouts;
import com.smartpark.infrastructure.InMemoryParkingSessionRepository;
import com.smartpark.infrastructure.InMemoryParkingSettingsRepository;
import com.smartpark.infrastructure.ManualClock;
import com.smartpark.infrastructure.SqliteParkingSessionRepository;
import com.smartpark.infrastructure.SqliteParkingSettingsRepository;

import java.nio.file.Path;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import com.smartpark.infrastructure.DatabaseLease;
import java.util.Optional;

/**
 * Uygulamayı kuran Builder. Konsol, Swing ve demolar servisi aynı yoldan kurar.
 *
 * <p>Neden Builder: kurulumun birbirinden bağımsız, varsayılanı olan birkaç seçeneği var
 * (yerleşim, strateji, tarife, saat, kayıt yeri) ve bazı birleşimler geçersiz. Seçenekler adıyla
 * verilir; geçerlilik {@link #build()} içinde tek yerde kontrol edilir.</p>
 *
 * <p>Varsayılanlar: üç katta 30 yer, Smallest Fit, otopark tarifesi, sistem saati, <b>bellek içi</b> kayıt.
 * Yerleşim ve tarife <b>başlangıç</b> değerleridir: kalıcı kayıtta dosyada ayar varsa (görevli değiştirmişse)
 * dosyadaki ayarlar kullanılır.
 * Komut satırından kurulumda ({@link #fromArgs}) varsayılan kayıt yeri {@value #DEFAULT_DB_FILE} dosyasıdır.</p>
 */
public final class SmartParkSetup {

    public static final String DEFAULT_DB_FILE = "smartpark.db";
    public static final LocalDateTime DEMO_START = LocalDateTime.parse("2026-12-15T09:00:00");
    private static final ZoneId ZONE = ZoneId.of("Europe/Istanbul");

    private ParkingLot layout = DemoLayouts.threeFloorLot();
    private SlotAllocationStrategy strategy = new SmallestFitStrategy();
    private HourlyTariff tariff = HourlyTariff.parkingDefault();
    private LocalDateTime demoStart;   // null: sistem saati
    private Path databaseFile;         // null: bellek içi

    private SmartParkSetup() {
    }

    public static SmartParkSetup defaults() {
        return new SmartParkSetup();
    }

    /**
     * Komut satırı seçenekleri:
     * {@code --demo} (demo saati + bellek içi kayıt), {@code --first-fit}, {@code --memory}, {@code --db=<dosya>}.
     * Hiçbiri verilmezse kayıtlar {@value #DEFAULT_DB_FILE} dosyasında tutulur.
     */
    public static SmartParkSetup fromArgs(String... args) {
        SmartParkSetup setup = defaults().sqlite(Path.of(DEFAULT_DB_FILE));
        for (String arg : args) {
            if (arg.equals("--demo")) {
                setup.demoClockStartingAt(DEMO_START).inMemory();
            } else if (arg.equals("--first-fit")) {
                setup.strategy(new FirstFitStrategy());
            } else if (arg.equals("--memory")) {
                setup.inMemory();
            } else if (arg.startsWith("--db=") && arg.length() > 5) {
                setup.sqlite(Path.of(arg.substring(5)));
            } else {
                throw new IllegalArgumentException("Bilinmeyen seçenek: " + arg
                        + " (geçerli: --demo, --first-fit, --memory, --db=<dosya>)");
            }
        }
        return setup;
    }

    public SmartParkSetup layout(ParkingLot layout) {
        this.layout = layout;
        return this;
    }

    public SmartParkSetup strategy(SlotAllocationStrategy strategy) {
        this.strategy = strategy;
        return this;
    }

    public SmartParkSetup tariff(HourlyTariff tariff) {
        this.tariff = tariff;
        return this;
    }

    /** Saat verilen andan başlar ve yalnızca elle ilerler (sunum/test). */
    public SmartParkSetup demoClockStartingAt(LocalDateTime start) {
        this.demoStart = start;
        return this;
    }

    public SmartParkSetup systemClock() {
        this.demoStart = null;
        return this;
    }

    public SmartParkSetup sqlite(Path file) {
        this.databaseFile = file;
        return this;
    }

    public SmartParkSetup inMemory() {
        this.databaseFile = null;
        return this;
    }

    /** Seçenekleri doğrular ve uygulamayı kurar. */
    public SmartParkApp build() {
        if (layout == null || strategy == null || tariff == null) {
            throw new IllegalStateException("Yerleşim, strateji ve tarife boş olamaz.");
        }
        if (demoStart != null && databaseFile != null) {
            throw new IllegalStateException("Demo saati kalıcı kayıtla birlikte kullanılamaz: her açılışta saat "
                    + "geriye döner ve kayıtlı oturumlarda çıkış, girişten önce görünebilir. "
                    + "Demo için bellek içi kayıt kullanın.");
        }
        var lease = Optional.ofNullable(databaseFile).map(DatabaseLease::acquire);
        try {
            return assemble(lease);
        } catch (RuntimeException | Error ex) {
            lease.ifPresent(DatabaseLease::close);
            throw ex;
        }
    }

    private SmartParkApp assemble(Optional<DatabaseLease> lease) {
        ManualClock manual = demoStart == null ? null : new ManualClock(demoStart, ZONE);
        Clock clock = manual != null ? manual : Clock.systemDefaultZone();

        ParkingSettings defaults = new ParkingSettings(layout, tariff);
        ParkingSettingsRepository settings;
        ParkingSessionRepository repository;
        String storage;
        if (databaseFile == null) {
            settings = new InMemoryParkingSettingsRepository(defaults);
            repository = new InMemoryParkingSessionRepository();
            storage = "Bellek (uygulama kapanınca kayıtlar silinir)";
        } else {
            // Sıra önemli: ayarlar önce açılır; eski bir dosyada yerleşim tablosu oluşur ve oturum deposu
            // eski kayıtların yer boyutlarını bu tablodan doldurur.
            settings = new SqliteParkingSettingsRepository(databaseFile, defaults);
            repository = new SqliteParkingSessionRepository(databaseFile);
            storage = "SQLite: " + databaseFile.toAbsolutePath().normalize();
        }
        ParkingService service = new ParkingService(settings, repository, clock, strategy);
        return new SmartParkApp(service, Optional.ofNullable(manual), storage, lease);
    }
}
