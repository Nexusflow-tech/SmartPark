package com.smartpark.infrastructure;

import com.smartpark.application.ParkingSettings;
import com.smartpark.application.ParkingSettingsRepository;
import com.smartpark.application.StorageException;
import com.smartpark.domain.HourlyTariff;
import com.smartpark.domain.ParkingFloor;
import com.smartpark.domain.ParkingLot;
import com.smartpark.domain.ParkingSlot;
import com.smartpark.domain.VehicleSize;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Yerleşimi (katlar ve yerler) ve güncel tarifeyi park oturumlarıyla <b>aynı</b> SQLite dosyasında saklar.
 *
 * <p>Yeni dosyalara kurulum varsayılanları yazılır. Yer boyutu saklamayan ilk sürümün
 * oturumları ise o zamanki sekiz yerli plana göre okunur.</p>
 *
 * <p>Kayıt tek bir transaction içindedir: yerleşim ve tarife ya birlikte yazılır ya hiç yazılmaz.</p>
 */
public final class SqliteParkingSettingsRepository implements ParkingSettingsRepository {

    private static final String SCHEMA = """
            CREATE TABLE IF NOT EXISTS parking_slot (
                floor   INTEGER NOT NULL CHECK (floor >= 1),
                number  INTEGER NOT NULL CHECK (number >= 1),
                size    TEXT NOT NULL CHECK (size IN ('SMALL','STANDARD','LARGE')),
                PRIMARY KEY (floor, number)
            );
            CREATE TABLE IF NOT EXISTS tariff (
                id          INTEGER PRIMARY KEY CHECK (id = 1),
                entry_fee   TEXT NOT NULL,
                hourly_rate TEXT NOT NULL
            );
            """;

    private final String url;

    public SqliteParkingSettingsRepository(Path databaseFile, ParkingSettings defaults) {
        this.url = "jdbc:sqlite:" + databaseFile.toAbsolutePath();
        try (Connection c = connect(); Statement st = c.createStatement()) {
            c.setAutoCommit(false);
            for (String sql : SCHEMA.split(";")) {
                if (!sql.isBlank()) {
                    st.execute(sql);
                }
            }
            if (count(st, "parking_slot") == 0) {
                writeLayout(c, hasLegacySessions(st) ? DemoLayouts.standardLot() : defaults.lot());
            }
            if (count(st, "tariff") == 0) {
                writeTariff(c, defaults.tariff());
            }
            c.commit();
        } catch (SQLException e) {
            throw new StorageException("Veritabanı açılamadı: " + databaseFile.toAbsolutePath(), e);
        }
    }

    @Override
    public ParkingSettings load() {
        try (Connection c = connect(); Statement st = c.createStatement()) {
            Map<Integer, List<ParkingSlot>> byFloor = new LinkedHashMap<>();
            try (ResultSet rs = st.executeQuery("SELECT floor, number, size FROM parking_slot ORDER BY floor, number")) {
                while (rs.next()) {
                    int floor = rs.getInt("floor");
                    byFloor.computeIfAbsent(floor, k -> new ArrayList<>())
                            .add(new ParkingSlot(floor, rs.getInt("number"), VehicleSize.valueOf(rs.getString("size"))));
                }
            }
            List<ParkingFloor> floors = new ArrayList<>();
            byFloor.forEach((number, slots) -> floors.add(new ParkingFloor(number, slots)));

            HourlyTariff tariff;
            try (ResultSet rs = st.executeQuery("SELECT entry_fee, hourly_rate FROM tariff WHERE id = 1")) {
                if (!rs.next()) {
                    throw new StorageException("Veritabanında tarife kaydı yok.", null);
                }
                tariff = new HourlyTariff(new BigDecimal(rs.getString("entry_fee")),
                        new BigDecimal(rs.getString("hourly_rate")));
            }
            return new ParkingSettings(new ParkingLot(floors), tariff);
        } catch (SQLException e) {
            throw new StorageException("Ayarlar okunamadı: " + e.getMessage(), e);
        }
    }

    @Override
    public void save(ParkingSettings settings) {
        try (Connection c = connect()) {
            c.setAutoCommit(false);
            try {
                writeLayout(c, settings.lot());
                writeTariff(c, settings.tariff());
                c.commit();
            } catch (SQLException e) {
                c.rollback();
                throw e;
            }
        } catch (SQLException e) {
            throw new StorageException("Ayarlar kaydedilemedi, değişiklik yapılmadı: " + e.getMessage(), e);
        }
    }

    // --- yardımcılar ---

    private Connection connect() throws SQLException {
        return DriverManager.getConnection(url);
    }

    private static boolean hasLegacySessions(Statement st) throws SQLException {
        boolean tableExists = false;
        try (ResultSet rs = st.executeQuery("PRAGMA table_info(parking_session)")) {
            while (rs.next()) {
                tableExists = true;
                if ("slot_size".equalsIgnoreCase(rs.getString("name"))) return false;
            }
        }
        return tableExists;
    }

    private static int count(Statement st, String table) throws SQLException {
        try (ResultSet rs = st.executeQuery("SELECT COUNT(*) FROM " + table)) {
            return rs.next() ? rs.getInt(1) : 0;
        }
    }

    private static void writeLayout(Connection c, ParkingLot lot) throws SQLException {
        try (Statement st = c.createStatement()) {
            st.execute("DELETE FROM parking_slot");
        }
        try (PreparedStatement ps = c.prepareStatement("INSERT INTO parking_slot (floor, number, size) VALUES (?, ?, ?)")) {
            for (ParkingSlot slot : lot.allSlots()) {
                ps.setInt(1, slot.floorNumber());
                ps.setInt(2, slot.number());
                ps.setString(3, slot.size().name());
                ps.addBatch();
            }
            ps.executeBatch();
        }
    }

    private static void writeTariff(Connection c, HourlyTariff tariff) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(
                "INSERT INTO tariff (id, entry_fee, hourly_rate) VALUES (1, ?, ?) "
                        + "ON CONFLICT(id) DO UPDATE SET entry_fee = excluded.entry_fee, hourly_rate = excluded.hourly_rate")) {
            ps.setString(1, tariff.entryFee().toPlainString());
            ps.setString(2, tariff.hourlyRate().toPlainString());
            ps.executeUpdate();
        }
    }
}
