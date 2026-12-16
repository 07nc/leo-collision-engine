package leo.db;

import java.time.LocalDateTime;

public record OrbitalRecord(
        long noradId,
        String objectName,
        String objectType,
        boolean synthetic,
        LocalDateTime epochUtc,
        double meanMotion,
        double eccentricity,
        double inclination,
        double raan,
        double argPerigee,
        double meanAnomaly,
        Double bstar) {
}
