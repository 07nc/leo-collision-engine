package leo.db;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Types;
import java.time.LocalDateTime;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;

public class CelesTrakImporter {
    private static final int BATCH_SIZE = 500;

    private static final String SPACE_OBJECT_SQL =
            "INSERT INTO space_objects (norad_id, object_name, is_synthetic) VALUES (?, ?, FALSE) "
                    + "ON DUPLICATE KEY UPDATE object_name = VALUES(object_name)";

    private static final String GP_ELEMENTS_SQL =
            "INSERT INTO gp_elements (norad_id, epoch, mean_motion, eccentricity, inclination, "
                    + "raan, arg_perigee, mean_anomaly, bstar) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?) "
                    + "ON DUPLICATE KEY UPDATE epoch = VALUES(epoch), mean_motion = VALUES(mean_motion), "
                    + "eccentricity = VALUES(eccentricity), inclination = VALUES(inclination), "
                    + "raan = VALUES(raan), arg_perigee = VALUES(arg_perigee), "
                    + "mean_anomaly = VALUES(mean_anomaly), bstar = VALUES(bstar)";

    public void importCsv(Path csvPath) throws IOException, SQLException {
        CSVFormat format = CSVFormat.DEFAULT.builder()
                .setHeader()
                .setSkipHeaderRecord(true)
                .get();

        try (CSVParser parser = CSVParser.parse(csvPath, StandardCharsets.UTF_8, format);
             Connection connection = DatabaseConfig.getConnection()) {
            connection.setAutoCommit(false);
            try (PreparedStatement spaceObjectStatement = connection.prepareStatement(SPACE_OBJECT_SQL);
                 PreparedStatement elementsStatement = connection.prepareStatement(GP_ELEMENTS_SQL)) {
                int batchCount = 0;
                for (CSVRecord record : parser) {
                    addRecord(record, spaceObjectStatement, elementsStatement);
                    batchCount++;
                    if (batchCount == BATCH_SIZE) {
                        executeBatch(spaceObjectStatement, elementsStatement);
                        batchCount = 0;
                    }
                }
                if (batchCount > 0) {
                    executeBatch(spaceObjectStatement, elementsStatement);
                }
                connection.commit();
            } catch (SQLException | RuntimeException e) {
                connection.rollback();
                throw e;
            }
        }
    }

    private void addRecord(CSVRecord record, PreparedStatement spaceObjectStatement,
                           PreparedStatement elementsStatement) throws SQLException {
        long noradId = Long.parseLong(record.get("NORAD_CAT_ID").trim());
        String objectName = record.get("OBJECT_NAME").trim();

        spaceObjectStatement.setLong(1, noradId);
        spaceObjectStatement.setString(2, objectName);
        spaceObjectStatement.addBatch();

        elementsStatement.setLong(1, noradId);
        elementsStatement.setObject(2, parseEpoch(record.get("EPOCH")));
        elementsStatement.setDouble(3, Double.parseDouble(record.get("MEAN_MOTION").trim()));
        elementsStatement.setDouble(4, Double.parseDouble(record.get("ECCENTRICITY").trim()));
        elementsStatement.setDouble(5, Double.parseDouble(record.get("INCLINATION").trim()));
        elementsStatement.setDouble(6, Double.parseDouble(record.get("RA_OF_ASC_NODE").trim()));
        elementsStatement.setDouble(7, Double.parseDouble(record.get("ARG_OF_PERICENTER").trim()));
        elementsStatement.setDouble(8, Double.parseDouble(record.get("MEAN_ANOMALY").trim()));

        String bstar = record.get("BSTAR").trim();
        if (bstar.isEmpty()) {
            elementsStatement.setNull(9, Types.DOUBLE);
        } else {
            elementsStatement.setDouble(9, Double.parseDouble(bstar));
        }
        elementsStatement.addBatch();
    }

    private LocalDateTime parseEpoch(String epoch) {
        // CelesTrak OMM CSV gives UTC epochs without a timezone suffix.
        return LocalDateTime.parse(epoch.trim());
    }

    private void executeBatch(PreparedStatement spaceObjectStatement,
                              PreparedStatement elementsStatement) throws SQLException {
        spaceObjectStatement.executeBatch();
        elementsStatement.executeBatch();
    }

    public static void main(String[] args) throws IOException, SQLException {
        Path csvPath = Path.of(args.length > 0 ? args[0] : "data/celestrak_gp.csv");
        new CelesTrakImporter().importCsv(csvPath);
        System.out.println("Imported CelesTrak GP data from " + csvPath);
    }
}
