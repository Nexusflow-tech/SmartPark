package com.smartpark.infrastructure;

import com.smartpark.TempDatabases;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;

import static com.smartpark.Check.isTrue;
import static com.smartpark.Check.test;

/**
 * M10 sonrası koruma: her tıklamada çalışan aktif oturum sorgusu tabloyu taramamalı.
 * İndeks silinirse veya sorgu değişip indeksi kullanamaz hale gelirse bu test başarısız olur.
 */
public final class SqliteQueryPlanTests {

    public static void run() {
        System.out.println("SqliteQueryPlanTests");

        test("aktif oturum sorgusu indeks kullanır (tam tablo taraması yok)", () -> {
            Path db = TempDatabases.newFile();
            new SqliteParkingSessionRepository(db, DemoLayouts.standardLot()); // şemayı kurar
            StringBuilder plan = new StringBuilder();
            try (Connection c = DriverManager.getConnection("jdbc:sqlite:" + db.toAbsolutePath());
                 Statement st = c.createStatement();
                 ResultSet rs = st.executeQuery("EXPLAIN QUERY PLAN "
                         + SqliteParkingSessionRepository.FIND_ALL_ACTIVE_SQL)) {
                while (rs.next()) {
                    plan.append(rs.getString("detail")).append(" | ");
                }
            }
            isTrue(plan.toString().contains("USING INDEX ix_active_sessions"), "plan: " + plan);
            isTrue(!plan.toString().startsWith("SCAN parking_session"), "plan: " + plan);
        });
    }
}
