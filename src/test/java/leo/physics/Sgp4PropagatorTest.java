package leo.physics;

import leo.db.OrbitalRecord;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class Sgp4PropagatorTest {

    @Test
    void propagatesLeoObjectToValidPositionAndVelocity() {
        LocalDateTime epoch = LocalDateTime.of(2026, 12, 16, 0, 0, 0);
        OrbitalRecord iss = new OrbitalRecord(
                25544L,
                "ISS (ZARYA)",
                "PAYLOAD",
                false,
                epoch,
                15.50,
                0.0005,
                51.64,
                120.0,
                90.0,
                45.0,
                0.0001
        );

        Sgp4Propagator.State atEpoch = Sgp4Propagator.propagate(iss, epoch);
        double radiusKm = atEpoch.position().length() / 1000.0;
        double speedKmS = atEpoch.velocity().length() / 1000.0;

        assertTrue(radiusKm > 6600 && radiusKm < 7000, "Expected LEO radius in km, got: " + radiusKm);
        assertTrue(speedKmS > 7.4 && speedKmS < 7.9, "Expected LEO speed in km/s, got: " + speedKmS);

        Sgp4Propagator.State later = Sgp4Propagator.propagate(iss, epoch.plusMinutes(10));
        assertNotEquals(atEpoch.position(), later.position(), "Position should change after 10 minutes");
    }
}
