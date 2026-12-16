package leo.db;

import com.mysql.cj.jdbc.MysqlDataSource;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

import java.sql.SQLException;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SpaceObjectDaoTest {

    @Test
    void fetchRealObjectsAndByTypeFromDatabase() throws SQLException {
        String url = System.getenv("DB_URL");
        String user = System.getenv("DB_USER");
        String password = System.getenv("DB_PASSWORD");

        Assumptions.assumeTrue(
                url != null && !url.isBlank() && user != null && !user.isBlank() && password != null,
                "Skipping live DB test: DB_URL, DB_USER, and DB_PASSWORD must be set"
        );

        MysqlDataSource dataSource = new MysqlDataSource();
        dataSource.setURL(url);
        dataSource.setUser(user);
        dataSource.setPassword(password);

        SpaceObjectDao dao = new SpaceObjectDao(dataSource);

        List<OrbitalRecord> realObjects = dao.fetchRealObjects(5);
        assertFalse(realObjects.isEmpty(), "Expected at least one real object in database");
        for (OrbitalRecord record : realObjects) {
            assertFalse(record.synthetic(), "fetchRealObjects should only return non-synthetic objects");
            assertNotNull(record.epochUtc(), "epochUtc should not be null");
            assertTrue(record.meanMotion() > 0, "meanMotion should be positive");
        }

        String sampleType = realObjects.stream()
                .map(OrbitalRecord::objectType)
                .filter(type -> type != null && !type.isBlank())
                .findFirst()
                .orElse("PAY");

        List<OrbitalRecord> byType = dao.fetchByObjectType(sampleType, 5);
        assertFalse(byType.isEmpty(), "Expected at least one object of type " + sampleType + " in database");
        for (OrbitalRecord record : byType) {
            assertFalse(record.synthetic(), "fetchByObjectType should only return non-synthetic objects");
            assertNotNull(record.epochUtc(), "epochUtc should not be null");
        }
    }
}
