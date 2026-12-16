package leo.db;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Types;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;

public class SatcatImporter {
    private static final int BATCH_SIZE = 500;
    private static final String INSERT_SQL =
            "INSERT INTO space_objects (norad_id, object_name, object_type, is_synthetic) "
                    + "VALUES (?, ?, ?, FALSE) ON DUPLICATE KEY UPDATE "
                    + "object_name = VALUES(object_name), object_type = VALUES(object_type)";

    public void importCsv(Path csvPath) throws IOException, SQLException {
        CSVFormat format = CSVFormat.DEFAULT.builder()
                .setHeader()
                .setSkipHeaderRecord(true)
                .get();

        try (CSVParser parser = CSVParser.parse(csvPath, StandardCharsets.UTF_8, format);
             Connection connection = DatabaseConfig.getConnection()) {
            connection.setAutoCommit(false);
            try (PreparedStatement statement = connection.prepareStatement(INSERT_SQL)) {
                int batchCount = 0;
                for (CSVRecord record : parser) {
                    addRecord(record, statement);
                    batchCount++;
                    if (batchCount == BATCH_SIZE) {
                        statement.executeBatch();
                        batchCount = 0;
                    }
                }
                if (batchCount > 0) {
                    statement.executeBatch();
                }
                connection.commit();
            } catch (SQLException | RuntimeException e) {
                connection.rollback();
                throw e;
            }
        }
    }

    private void addRecord(CSVRecord record, PreparedStatement statement) throws SQLException {
        long noradId = Long.parseLong(record.get("NORAD_CAT_ID").trim());
        String objectName = record.get("OBJECT_NAME").trim();
        String objectType = record.get("OBJECT_TYPE").trim();

        statement.setLong(1, noradId);
        if (objectName.isEmpty()) {
            statement.setNull(2, Types.VARCHAR);
        } else {
            statement.setString(2, objectName);
        }
        if (objectType.isEmpty()) {
            statement.setNull(3, Types.VARCHAR);
        } else {
            statement.setString(3, objectType);
        }
        statement.addBatch();
    }

    public static void main(String[] args) throws IOException, SQLException {
        Path csvPath = Path.of(args.length > 0 ? args[0] : "data/celestrak_satcat.csv");
        new SatcatImporter().importCsv(csvPath);
        System.out.println("Imported SATCAT data from " + csvPath);
    }
}
