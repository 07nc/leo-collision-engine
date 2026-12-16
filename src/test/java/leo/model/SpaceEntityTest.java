package leo.model;

import leo.physics.GravityCalculator;
import leo.physics.ManeuverPlanner;
import org.joml.Vector3d;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

public class SpaceEntityTest {

    @Test
    public void testDebrisCreation() {
        Vector3d pos = new Vector3d(7000000.0, 0.0, 0.0);
        Vector3d vel = new Vector3d(0.0, 7500.0, 0.0);
        Debris debris = new Debris("DEBRIS-01", pos, vel);

        assertEquals("DEBRIS-01", debris.getId());
        assertEquals(7000000.0, debris.getCurrentPosition().x);
        assertEquals(7000000.0, debris.getNextPosition().x);
        assertEquals(7500.0, debris.getVelocity().y);
        assertTrue(debris.isActive());
        assertEquals(Debris.DEFAULT_HIT_RADIUS, debris.getHitRadius());
    }

    @Test
    public void testSatelliteCreationAndFuel() {
        Vector3d pos = new Vector3d(6800000.0, 0.0, 0.0);
        Vector3d vel = new Vector3d(0.0, 7600.0, 0.0);
        Satellite sat = new Satellite("SAT-01", "STARLINK-100", pos, vel, 5.0, 50.0);

        assertEquals("SAT-01", sat.getId());
        assertEquals("STARLINK-100", sat.getCallsign());
        assertEquals(50.0, sat.getFuelCapacity());
        assertEquals(50.0, sat.getFuelRemaining());
        assertTrue(sat.hasFuel());
    }

    @Test
    public void testSwapBuffers() {
        Vector3d pos = new Vector3d(100.0, 200.0, 300.0);
        Vector3d vel = new Vector3d(0.0, 0.0, 0.0);
        Debris debris = new Debris("D1", pos, vel);

        // Simulate physics writing to nextPosition during a tick
        debris.getNextPosition().set(400.0, 500.0, 600.0);

        // Before swap, currentPosition must remain unmodified
        assertEquals(100.0, debris.getCurrentPosition().x);
        assertEquals(200.0, debris.getCurrentPosition().y);
        assertEquals(300.0, debris.getCurrentPosition().z);

        // Perform buffer swap
        debris.swapBuffers();

        // After swap, currentPosition must now reflect nextPosition values
        assertEquals(400.0, debris.getCurrentPosition().x);
        assertEquals(500.0, debris.getCurrentPosition().y);
        assertEquals(600.0, debris.getCurrentPosition().z);
    }

    @Test
    public void testApplyThrustConsumesFuel() {
        Satellite sat = new Satellite("SAT-01", "TEST-SAT",
                new Vector3d(0, 0, 0), new Vector3d(100, 0, 0), 5.0, 10.0);

        // Thrust vector with magnitude 5.0 (3^2 + 4^2 = 5^2)
        Vector3d thrust = new Vector3d(3.0, 4.0, 0.0);
        sat.applyThrust(thrust);

        assertEquals(103.0, sat.getVelocity().x, 1e-4);
        assertEquals(4.0, sat.getVelocity().y, 1e-4);
        assertEquals(5.0, sat.getFuelRemaining(), 1e-4);
        assertTrue(sat.hasFuel());

        // Burn the remaining 5.0 units of fuel
        sat.applyThrust(new Vector3d(5.0, 0.0, 0.0));
        assertEquals(0.0, sat.getFuelRemaining(), 1e-4);
        assertFalse(sat.hasFuel());

        // Additional burns should fail to change velocity because fuel is exhausted
        sat.applyThrust(new Vector3d(10.0, 0.0, 0.0));
        assertEquals(108.0, sat.getVelocity().x, 1e-4); // unchanged
    }

    @Test
    public void testPartialThrustWhenFuelIsLow() {
        Satellite sat = new Satellite("SAT-02", "TEST-SAT-2",
                new Vector3d(0, 0, 0), new Vector3d(0, 0, 0), 5.0, 2.0);

        // Request a burn of 4.0 m/s when only 2.0 fuel is available (ratio = 0.5)
        sat.applyThrust(new Vector3d(4.0, 0.0, 0.0));

        assertEquals(2.0, sat.getVelocity().x, 1e-4);
        assertEquals(0.0, sat.getFuelRemaining(), 1e-4);
        assertFalse(sat.hasFuel());
    }

    @Test
    public void testGravityCalculatorEuler() {
        // Satellite at altitude ~429km (r = 6,800km) on x-axis
        Vector3d pos = new Vector3d(6800000.0, 0.0, 0.0);
        Vector3d vel = new Vector3d(0.0, 7654.0, 0.0); // orbital speed in +y direction
        Satellite sat = new Satellite("SAT-ORBIT", "ISS", pos, vel);

        double dt = 1.0; // 1-second tick
        GravityCalculator.applyEuler(sat, dt);

        // Gravitational pull accelerates satellite towards Earth's center (-x direction)
        assertTrue(sat.getVelocity().x < 0.0, "Velocity.x should become negative towards Earth center");
        assertTrue(sat.getNextPosition().y > 0.0, "Satellite moves along tangential velocity (+y)");
        // Distance check: nextPosition should be computed and non-zero
        assertTrue(sat.getNextPosition().length() > 6790000.0);
    }

    @Test
    public void testManeuverPlannerDodgeDirection() {
        Satellite sat = new Satellite("SAT-1", "ALPHA",
                new Vector3d(100.0, 0.0, 0.0), new Vector3d(0, 0, 0));
        Debris threat = new Debris("DEBRIS-1",
                new Vector3d(90.0, 0.0, 0.0), new Vector3d(0, 0, 0));

        // Threat is at x=90, satellite is at x=100 -> dodge should point away (+x direction)
        Vector3d dodge = ManeuverPlanner.calculateDodge(sat, threat, 5.0);

        assertEquals(5.0, dodge.x, 1e-4);
        assertEquals(0.0, dodge.y, 1e-4);
        assertEquals(0.0, dodge.z, 1e-4);
        assertEquals(5.0, dodge.length(), 1e-4);
    }

    @Test
    public void testManeuverPlannerCoLocatedSafety() {
        // Edge case: both entities at exactly same point
        Vector3d pos = new Vector3d(6800000.0, 0.0, 0.0);
        Satellite sat = new Satellite("SAT-1", "ALPHA", pos, new Vector3d(0, 0, 0));
        Debris threat = new Debris("DEBRIS-1", pos, new Vector3d(0, 0, 0));

        Vector3d dodge = ManeuverPlanner.calculateDodge(sat, threat, 5.0);

        // Should safely avoid NaN / division by zero and provide a 5.0 m/s burn along radial vector
        assertFalse(Double.isNaN(dodge.x));
        assertEquals(5.0, dodge.length(), 1e-4);
    }
}
