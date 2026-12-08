package com.smartpark.infrastructure;

import com.smartpark.application.ParkingSessionRepository;
import com.smartpark.application.StorageException;
import com.smartpark.domain.ParkingLot;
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
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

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
 * <p>Park yerleri kodda tanımlıdır ({@link ParkingLot}); tabloda yalnızca yer kimliği tutulur ve
 * okurken yerleşimdeki yere çevrilir.</p>
 */
public final class SqliteParkingSessionRepository implements ParkingSessionRepository {

    private static final String SCHEMA = """
            CREATE TABLE IF NOT EXISTS parking_session (
                id           TEXT PRIMARY KEY,
                plate        TEXT NOT NULL,
                vehicle_size TEXT NOT NULL CHECK (vehicle_size IN ('SMALL','STANDARD','LARGE')),
                slot_id      TEXT NOT NULL,
                entry_time   TEXT NOT NULL,
                exit_time    TEXT,
                fee          TEXT,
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
            "SELECT id, plate, vehicle_size, slot_id, entry_time, exit_time, fee"
                    + " FROM parking_session WHERE exit_time IS NULL ORDER BY rowid";

    /** Zamanlar sabit biçimde, saniyeli ISO metin olarak saklanır; böylece metin sıralaması zaman sırasıdır. */
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss");

    private static final String COLUMNS = "id, plate, vehicle_size, slot_id, entry_time, exit_time, fee";

    private final String url;
    private final Map<String, ParkingSlot> slotsById = new HashMap<>();

    /**
     * Dosyayı açar (yoksa oluşturur), tabloyu hazırlar ve kayıtlı aktif oturumların
     * yerleşimle uyumlu olduğunu kontrol eder.
     */
    public SqliteParkingSessionRepository(Path databaseFile, ParkingLot lot) {
        this.url = "jdbc:sqlite:" + databaseFile.toAbsolutePath();
        for (ParkingSlot slot : lot.allSlots()) {
            slotsById.put(slot.id(), slot);
        }
        try (Connection c = connect(); Statement st = c.createStatement()) {
            for (String sql : SCHEMA.split(";")) {
                if (!sql.isBlank()) {
                    st.execute(sql);
                }
            }
        } catch (SQLException e) {
            throw new StorageException("Veritabanı açılamadı: " + databaseFile.toAbsolutePath(), e);
        }
        findAllActive(); // yerleşimde olmayan bir yere ait aktif kayıt varsa burada açıkça hata verir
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
        String sql = "INSERT INTO parking_session (" + COLUMNS + ") VALUES (?, ?, ?, ?, ?, ?, ?) "
                + "ON CONFLICT(id) DO UPDATE SET exit_time = excluded.exit_time, fee = excluded.fee";
        try (Connection c = connect(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, s.id());
            ps.setString(2, s.vehicle().plate());
            ps.setString(3, s.vehicle().size().name());
            ps.setString(4, s.slot().id());
            ps.setString(5, TIME.format(s.entryTime()));
            ps.setString(6, s.exitTime() == null ? null : TIME.format(s.exitTime()));
            ps.setString(7, s.fee() == null ? null : s.fee().toPlainString());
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
        ParkingSlot slot = slotsById.get(slotId);
        if (slot == null) {
            throw new StorageException("Veritabanındaki " + slotId + " yeri otopark yerleşiminde yok. "
                    + "Yerleşim değişmiş olabilir; veritabanı dosyasını kontrol edin.", null);
        }
        String exit = rs.getString("exit_time");
        String fee = rs.getString("fee");
        return new ParkingSession(
                rs.getString("id"),
                new Vehicle(rs.getString("plate"), VehicleSize.valueOf(rs.getString("vehicle_size"))),
                slot,
                LocalDateTime.parse(rs.getString("entry_time"), TIME),
                exit == null ? null : LocalDateTime.parse(exit, TIME),
                fee == null ? null : new BigDecimal(fee));
    }
}
