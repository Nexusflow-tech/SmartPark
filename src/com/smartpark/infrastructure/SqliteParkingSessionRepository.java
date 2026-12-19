package com.smartpark.infrastructure;

import com.smartpark.application.ParkingSessionRepository;
import com.smartpark.application.StorageException;
import com.smartpark.domain.HourlyTariff;
import com.smartpark.domain.ParkingSession;
import com.smartpark.domain.ParkingSlot;
import com.smartpark.domain.Vehicle;
import com.smartpark.domain.VehicleSize;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Park oturumlarını yerel bir SQLite dosyasında saklar.
 *
 * <p><b>Tutarlılık:</b> Uygulama kuralları zaten servis tarafından kontrol edilir; veritabanı ikinci
 * savunma hattıdır. İki kısmi benzersiz indeks, "aynı plakanın iki aktif oturumu" ve
 * "aynı yerin iki aktif oturumu" durumlarını dosya düzeyinde imkânsız kılar.</p>
 *
 * <p><b>Kalıcılık:</b> Giriş tek bir INSERT, çıkış tek bir UPDATE'tir; her biri kendi başına
 * otomatik commit edilir. İşlem ekranda "başarılı" görünmeden önce dosyaya yazılmıştır.</p>
 *
 * <p>Her oturum, yerin kimliği ve boyutunu ve <b>girişteki tarifeyi</b> kendisiyle birlikte saklar. Böylece
 * yerleşim sonradan değişse (kat silinse) veya tarife değişse bile eski kayıtlar aynen okunur ve içerideki araç
 * girişteki tarifeyle öder. Yerleşim ve güncel tarife {@link SqliteParkingSettingsRepository} tablolarındadır.</p>
 *
 * <p><b>Eski dosyalar:</b> Bu sütunlar eklenmeden önce oluşturulmuş bir {@code smartpark.db} açıldığında eksik
 * sütunlar eklenir ve eski kayıtlar doldurulur (bkz. {@link #migrateLegacyRows}).</p>
 */
public final class SqliteParkingSessionRepository implements ParkingSessionRepository {

    private static final String SCHEMA = """
            CREATE TABLE IF NOT EXISTS parking_session (
                id           TEXT PRIMARY KEY,
                plate        TEXT NOT NULL,
                vehicle_size TEXT NOT NULL CHECK (vehicle_size IN ('SMALL','STANDARD','LARGE')),
                slot_id      TEXT NOT NULL,
                slot_size    TEXT CHECK (slot_size IN ('SMALL','STANDARD','LARGE')),
                entry_fee    TEXT,
                hourly_rate  TEXT,
                entry_time   TEXT NOT NULL,
                exit_time    TEXT,
                fee          TEXT,
                surcharge    TEXT NOT NULL DEFAULT '0.00',
                CHECK ((exit_time IS NULL) = (fee IS NULL))
            );
            CREATE UNIQUE INDEX IF NOT EXISTS ux_active_plate ON parking_session(plate)   WHERE exit_time IS NULL;
            CREATE UNIQUE INDEX IF NOT EXISTS ux_active_slot  ON parking_session(slot_id) WHERE exit_time IS NULL;
            CREATE INDEX IF NOT EXISTS ix_active_sessions ON parking_session(exit_time) WHERE exit_time IS NULL;
            """;
    // ix_active_sessions (M10): findAllActive her tıklamada birkaç kez çalışır. Bu indeks olmadan tüm tablo
    // taranıyordu ve yanıt süresi geçmiş kayıt sayısıyla doğrusal büyüyordu (docs/quality/M10-response-time.md).

    /** findAllActive sorgusu; testler sorgu planını bununla kontrol eder. */
    static final String FIND_ALL_ACTIVE_SQL =
            "SELECT id, plate, vehicle_size, slot_id, slot_size, entry_fee, hourly_rate, entry_time, exit_time, fee, surcharge"
                    + " FROM parking_session WHERE exit_time IS NULL ORDER BY rowid";

    /** Zamanlar sabit biçimde, saniyeli ISO metin olarak saklanır; böylece metin sıralaması zaman sırasıdır. */
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss");

    private static final String COLUMNS =
            "id, plate, vehicle_size, slot_id, slot_size, entry_fee, hourly_rate, entry_time, exit_time, fee, surcharge";

    /** Bu sürümden önce tek tarife vardı ve kodda sabitti: giriş ücreti yok, başlayan her saat 25,00 TL. */
    static final HourlyTariff LEGACY_TARIFF = HourlyTariff.sample();

    private final String url;

    /**
     * Dosyayı açar (yoksa oluşturur), tabloyu hazırlar ve eski biçimdeki kayıtları yeni sütunlara taşır.
     * Kayıtlı aktif oturumların yerleşimle uyumu {@code ParkingService} açılırken kontrol edilir.
     */
    public SqliteParkingSessionRepository(Path databaseFile) {
        this.url = "jdbc:sqlite:" + databaseFile.toAbsolutePath();
        try (Connection c = connect(); Statement st = c.createStatement()) {
            c.setAutoCommit(false);
            for (String sql : SCHEMA.split(";")) {
                if (!sql.isBlank() && !sql.contains("INDEX")) {
                    st.execute(sql);
                }
            }
            migrateLegacyRows(c, st);
            for (String sql : SCHEMA.split(";")) {
                if (sql.contains("INDEX")) {
                    st.execute(sql);
                }
            }
            c.commit();
        } catch (SQLException e) {
            throw new StorageException("Veritabanı açılamadı: " + databaseFile.toAbsolutePath(), e);
        }
    }

    /**
     * Eski dosyalar için: eksik sütunları ekler ve eski kayıtları doldurur.
     * <ul>
     *   <li>Tarife: o zamanki tek tarife ({@link #LEGACY_TARIFF}).</li>
     *   <li>Yer boyutu: aynı dosyadaki yerleşim tablosundan ({@code parking_slot}). Eski dosyada bu tablo,
     *       ayarlar deposu açılırken o zamanki sabit yerleşimle oluşturulur; bu yüzden kurulumda önce ayarlar açılır.</li>
     * </ul>
     */
    private static void migrateLegacyRows(Connection c, Statement st) throws SQLException {
        Set<String> columns = new HashSet<>();
        try (ResultSet rs = st.executeQuery("PRAGMA table_info(parking_session)")) {
            while (rs.next()) {
                columns.add(rs.getString("name"));
            }
        }
        // Eski oturumlar girişte geçerli olmayan ek ücretten etkilenmez.
        if (!columns.contains("surcharge")) {
            st.execute("ALTER TABLE parking_session ADD COLUMN surcharge TEXT NOT NULL DEFAULT '0.00'");
        }
        for (String column : List.of("slot_size", "entry_fee", "hourly_rate")) {
            if (!columns.contains(column)) {
                st.execute("ALTER TABLE parking_session ADD COLUMN " + column + " TEXT");
            }
        }
        try (PreparedStatement ps = c.prepareStatement(
                "UPDATE parking_session SET entry_fee = ?, hourly_rate = ? WHERE hourly_rate IS NULL")) {
            ps.setString(1, LEGACY_TARIFF.entryFee().toPlainString());
            ps.setString(2, LEGACY_TARIFF.hourlyRate().toPlainString());
            ps.executeUpdate();
        }
        boolean hasLayout;
        try (ResultSet rs = st.executeQuery(
                "SELECT 1 FROM sqlite_master WHERE type = 'table' AND name = 'parking_slot'")) {
            hasLayout = rs.next();
        }
        if (hasLayout) {
            st.execute("UPDATE parking_session SET slot_size = (SELECT p.size FROM parking_slot p"
                    + " WHERE printf('%d-%02d', p.floor, p.number) = parking_session.slot_id)"
                    + " WHERE slot_size IS NULL");
        }
    }

    @Override
    public Optional<ParkingSession> findActiveByPlate(String plate) {
        List<ParkingSession> found = query("SELECT " + COLUMNS
                + " FROM parking_session WHERE plate = ? AND exit_time IS NULL", plate);
        return found.stream().findFirst();
    }

    @Override
    public Optional<ParkingSession> findLatestByPlate(String plate) {
        List<ParkingSession> found = query("SELECT " + COLUMNS
                + " FROM parking_session WHERE plate = ? ORDER BY entry_time DESC, rowid DESC LIMIT 1", plate);
        return found.stream().findFirst();
    }

    @Override
    public List<ParkingSession> findAllActive() {
        return query(FIND_ALL_ACTIVE_SQL);
    }

    @Override
    public void save(ParkingSession s) {
        String sql = "INSERT INTO parking_session (" + COLUMNS + ") VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?) "
                + "ON CONFLICT(id) DO UPDATE SET exit_time = excluded.exit_time, fee = excluded.fee";
        try (Connection c = connect(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, s.id());
            ps.setString(2, s.vehicle().plate());
            ps.setString(3, s.vehicle().size().name());
            ps.setString(4, s.slot().id());
            ps.setString(5, s.slot().size().name());
            ps.setString(6, s.tariff().entryFee().toPlainString());
            ps.setString(7, s.tariff().hourlyRate().toPlainString());
            ps.setString(8, TIME.format(s.entryTime()));
            ps.setString(9, s.exitTime() == null ? null : TIME.format(s.exitTime()));
            ps.setString(10, s.fee() == null ? null : s.fee().toPlainString());
            ps.setString(11, s.surcharge().toPlainString());
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new StorageException("Park kaydı yazılamadı (" + s.vehicle().plate() + ", "
                    + s.slot().id() + "): " + e.getMessage(), e);
        }
    }

    // --- yardımcılar ---

    private Connection connect() throws SQLException {
        return DriverManager.getConnection(url);
    }

    private List<ParkingSession> query(String sql, String... params) {
        try (Connection c = connect(); PreparedStatement ps = c.prepareStatement(sql)) {
            for (int i = 0; i < params.length; i++) {
                ps.setString(i + 1, params[i]);
            }
            List<ParkingSession> result = new ArrayList<>();
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    result.add(map(rs));
                }
            }
            return result;
        } catch (SQLException e) {
            throw new StorageException("Park kayıtları okunamadı: " + e.getMessage(), e);
        }
    }

    private ParkingSession map(ResultSet rs) throws SQLException {
        String slotId = rs.getString("slot_id");
        String slotSize = rs.getString("slot_size");
        String[] parts = slotId.split("-");
        if (slotSize == null || parts.length != 2) {
            throw new StorageException("Veritabanındaki " + slotId + " yerinin boyutu bilinmiyor; bu yer otopark "
                    + "yerleşiminde yok. Veritabanı dosyasını kontrol edin.", null);
        }
        ParkingSlot slot = new ParkingSlot(Integer.parseInt(parts[0]), Integer.parseInt(parts[1]),
                VehicleSize.valueOf(slotSize));
        HourlyTariff tariff = new HourlyTariff(new BigDecimal(rs.getString("entry_fee")),
                new BigDecimal(rs.getString("hourly_rate")));
        String exit = rs.getString("exit_time");
        String fee = rs.getString("fee");
        return new ParkingSession(
                rs.getString("id"),
                new Vehicle(rs.getString("plate"), VehicleSize.valueOf(rs.getString("vehicle_size"))),
                slot,
                tariff,
                LocalDateTime.parse(rs.getString("entry_time"), TIME),
                exit == null ? null : LocalDateTime.parse(exit, TIME),
                fee == null ? null : new BigDecimal(fee), new BigDecimal(rs.getString("surcharge")));
    }
}
