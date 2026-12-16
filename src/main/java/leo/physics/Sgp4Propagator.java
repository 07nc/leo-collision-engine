package leo.physics;

import leo.db.OrbitalRecord;
import org.joml.Vector3d;

import java.time.Duration;
import java.time.LocalDateTime;

public final class Sgp4Propagator {

    private static final double MU = 3.986004418e14;
    private static final double EARTH_RADIUS_M = 6_378_137.0;
    private static final double J2 = 1.08262668e-3;
    private static final double TWO_PI = 2.0 * Math.PI;

    public record State(Vector3d position, Vector3d velocity) {
    }

    private Sgp4Propagator() {
    }

    public static State propagate(OrbitalRecord record, LocalDateTime targetTime) {
        double dtSeconds = Duration.between(record.epochUtc(), targetTime).toMillis() / 1000.0;
        double dtMinutes = dtSeconds / 60.0;

        double n0 = record.meanMotion() * TWO_PI / 86400.0;
        double e = Math.max(1e-7, Math.min(record.eccentricity(), 0.99));
        double i = Math.toRadians(record.inclination());
        double raan0 = Math.toRadians(record.raan());
        double argp0 = Math.toRadians(record.argPerigee());
        double m0 = Math.toRadians(record.meanAnomaly());
        double bstar = record.bstar() == null ? 0.0 : record.bstar();

        double a0 = Math.cbrt(MU / (n0 * n0));

        double p = a0 * (1.0 - e * e);
        double j2Factor = 1.5 * J2 * Math.pow(EARTH_RADIUS_M / p, 2) * n0;
        double raan = raan0 - j2Factor * Math.cos(i) * dtSeconds;
        double argp = argp0 + j2Factor * (2.0 - 2.5 * Math.sin(i) * Math.sin(i)) * dtSeconds;

        double dragFactor = 1.0 - bstar * 1e-4 * dtMinutes;
        double n = n0 / Math.max(0.5, dragFactor);
        double a = Math.cbrt(MU / (n * n));
        double meanAnomaly = normalizeAngle(m0 + n * dtSeconds);

        double eccentricAnomaly = solveKepler(meanAnomaly, e);

        double cosE = Math.cos(eccentricAnomaly);
        double sinE = Math.sin(eccentricAnomaly);
        double sqrtOneMinusESq = Math.sqrt(1.0 - e * e);
        double r = a * (1.0 - e * cosE);

        double xOrb = a * (cosE - e);
        double yOrb = a * sqrtOneMinusESq * sinE;

        double vFactor = Math.sqrt(MU * a) / r;
        double vxOrb = -vFactor * sinE;
        double vyOrb = vFactor * sqrtOneMinusESq * cosE;

        Vector3d position = rotateToEci(xOrb, yOrb, raan, i, argp);
        Vector3d velocity = rotateToEci(vxOrb, vyOrb, raan, i, argp);
        return new State(position, velocity);
    }

    private static double solveKepler(double meanAnomaly, double e) {
        double E = meanAnomaly;
        for (int iter = 0; iter < 8; iter++) {
            double f = E - e * Math.sin(E) - meanAnomaly;
            double fPrime = 1.0 - e * Math.cos(E);
            E -= f / fPrime;
        }
        return E;
    }

    private static Vector3d rotateToEci(double xOrb, double yOrb, double raan, double i, double argp) {
        double cosO = Math.cos(raan), sinO = Math.sin(raan);
        double cosW = Math.cos(argp), sinW = Math.sin(argp);
        double cosI = Math.cos(i), sinI = Math.sin(i);

        double x = (cosO * cosW - sinO * sinW * cosI) * xOrb + (-cosO * sinW - sinO * cosW * cosI) * yOrb;
        double y = (sinO * cosW + cosO * sinW * cosI) * xOrb + (-sinO * sinW + cosO * cosW * cosI) * yOrb;
        double z = (sinW * sinI) * xOrb + (cosW * sinI) * yOrb;
        return new Vector3d(x, y, z);
    }

    private static double normalizeAngle(double angle) {
        double result = angle % TWO_PI;
        return result < 0 ? result + TWO_PI : result;
    }
}
