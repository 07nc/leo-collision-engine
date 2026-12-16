package leo.db;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

public final class SpaceObjectDao {

    private static final String SELECT_COLUMNS = """
            SELECT so.norad_id, so.object_name, so.object_type, so.is_synthetic,
                   gp.epoch, gp.mean_motion, gp.eccentricity, gp.inclination,
                   gp.raan, gp.arg_perigee, gp.mean_anomaly, gp.bstar
            FROM space_objects so
            JOIN gp_elements gp ON gp.norad_id = so.norad_id
            """;

    /** Connection/Constructor */ 
    private final DataSource dataSource; 

    public SpaceObjectDao(DataSource dataSource) {
        this.dataSource = Objects.requireNonNull(dataSource, "dataSource cannot be null");
    }

    /** Returns non-synthetic objects of the requested SATCAT type, up to the given limit. */
    public List<OrbitalRecord> fetchByObjectType(String objectType, int limit) throws SQLException {
        if (objectType == null || objectType.isBlank()) {
            throw new IllegalArgumentException("objectType cannot be blank");
        }
        validateLimit(limit);

        String sql = SELECT_COLUMNS + """
                WHERE so.object_type = ? AND so.is_synthetic = FALSE
                ORDER BY so.norad_id
                LIMIT ?
                """;

        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, objectType);
            statement.setInt(2, limit);
            return readRecords(statement);
        }
    }

    /** Returns non-synthetic objects that have both catalog and GP data, up to the limit. */
    public List<OrbitalRecord> fetchRealObjects(int limit) throws SQLException {
        validateLimit(limit);
        String sql = SELECT_COLUMNS + """
                WHERE so.is_synthetic = FALSE
                ORDER BY so.norad_id
                LIMIT ?
                """;

        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, limit);
            return readRecords(statement);
        }
    }

    private static List<OrbitalRecord> readRecords(PreparedStatement statement) throws SQLException {
        List<OrbitalRecord> records = new ArrayList<>();
        try (ResultSet rows = statement.executeQuery()) {
            while (rows.next()) {
                Timestamp epoch = rows.getTimestamp("epoch");
                records.add(new OrbitalRecord(
                        rows.getLong("norad_id"),
                        rows.getString("object_name"),
                        rows.getString("object_type"),
                        rows.getBoolean("is_synthetic"),
                        epoch == null ? null : epoch.toLocalDateTime(),
                        rows.getDouble("mean_motion"),
                        rows.getDouble("eccentricity"),
                        rows.getDouble("inclination"),
                        rows.getDouble("raan"),
                        rows.getDouble("arg_perigee"),
                        rows.getDouble("mean_anomaly"),
                        nullableDouble(rows, "bstar")));
            }
        }
        return List.copyOf(records);
    }

    private static Double nullableDouble(ResultSet rows, String column) throws SQLException {
        double value = rows.getDouble(column);
        return rows.wasNull() ? null : value;
    }

    private static void validateLimit(int limit) {
        if (limit <= 0) {
            throw new IllegalArgumentException("limit must be positive");
        }
    }
}