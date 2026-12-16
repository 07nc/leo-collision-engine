package leo;

import com.mysql.cj.jdbc.MysqlDataSource;
import leo.db.OrbitalRecord;
import leo.db.SpaceObjectDao;
import leo.engine.SimulationConfig;
import leo.engine.SimulationMaster;
import leo.event.CollisionEventManager;
import leo.event.TerminalDashboard;
import leo.memory.EntityPool;
import leo.model.Debris;
import leo.model.Satellite;
import leo.model.SpaceEntity;
import leo.physics.GravityCalculator;
import leo.physics.Sgp4Propagator;
import leo.spatial.VoxelGrid;
import org.joml.Vector3d;

import java.sql.SQLException;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

public class Main {

    private static final int TOTAL_ENTITIES = 100_000;
    private static final int DEFAULT_SATELLITES = 100;

    public static void main(String[] args) {
        SimulationConfig config = new SimulationConfig();
        CollisionEventManager eventManager = new CollisionEventManager(config.eventQueueCapacity());
        TerminalDashboard dashboard = new TerminalDashboard();
        VoxelGrid voxelGrid = new VoxelGrid(100.0, 100_000);

        List<SpaceEntity> entities = new ArrayList<>(TOTAL_ENTITIES);
        int realCount = loadFromDatabase(entities, config);

        Random random = new Random(42);
        if (realCount == 0) {
            for (int i = 0; i < DEFAULT_SATELLITES; i++) {
                Vector3d pos = randomLeoPosition(random);
                Vector3d vel = tangentVelocity(pos);
                entities.add(new Satellite("SYN-SAT-" + i, "SIM-SAT-" + i, pos, vel));
            }
        }

        int syntheticDebrisCount = Math.max(0, TOTAL_ENTITIES - entities.size());
        if (syntheticDebrisCount > 0) {
            EntityPool pool = new EntityPool(syntheticDebrisCount);
            for (int i = 0; i < syntheticDebrisCount; i++) {
                Debris debris = pool.acquire();
                Vector3d pos = randomLeoPosition(random);
                Vector3d vel = tangentVelocity(pos);
                debris.getCurrentPosition().set(pos);
                debris.getNextPosition().set(pos);
                debris.getVelocity().set(vel);
                debris.setHitRadius(Debris.DEFAULT_HIT_RADIUS);
                entities.add(debris);
            }
        }

        int syntheticCount = entities.size() - realCount;
        SimulationMaster master = new SimulationMaster(
                entities,
                voxelGrid,
                eventManager,
                dashboard,
                config,
                realCount,
                syntheticCount
        );

        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            master.stop();
            eventManager.shutdown();
        }));

        master.start();
    }

    private static int loadFromDatabase(List<SpaceEntity> entities, SimulationConfig config) {
        String url = System.getenv("DB_URL");
        String user = System.getenv("DB_USER");
        String password = System.getenv("DB_PASSWORD");
        if (url == null || url.isBlank() || user == null || user.isBlank()) {
            return 0;
        }

        MysqlDataSource dataSource = new MysqlDataSource();
        dataSource.setURL(url);
        dataSource.setUser(user);
        dataSource.setPassword(password == null ? "" : password);

        SpaceObjectDao dao = new SpaceObjectDao(dataSource);
        LocalDateTime epoch = LocalDateTime.ofInstant(config.simulationEpoch(), ZoneOffset.UTC);

        try {
            List<OrbitalRecord> records = dao.fetchRealObjects(TOTAL_ENTITIES);
            for (OrbitalRecord record : records) {
                Sgp4Propagator.State state = Sgp4Propagator.propagate(record, epoch);
                String id = "NORAD-" + record.noradId();
                String name = record.objectName() != null ? record.objectName() : id;
                if ("PAY".equalsIgnoreCase(record.objectType()) || "PAYLOAD".equalsIgnoreCase(record.objectType())) {
                    entities.add(new Satellite(id, name, state.position(), state.velocity()));
                } else {
                    entities.add(new Debris(id, state.position(), state.velocity()));
                }
            }
            return records.size();
        } catch (SQLException e) {
            System.err.println("db load skipped: " + e.getMessage());
            return 0;
        }
    }

    private static Vector3d randomLeoPosition(Random random) {
        double altitude = 400_000.0 + random.nextDouble() * 600_000.0;
        double radius = GravityCalculator.EARTH_RADIUS + altitude;
        double theta = random.nextDouble() * 2.0 * Math.PI;
        double phi = Math.acos(2.0 * random.nextDouble() - 1.0);

        double x = radius * Math.sin(phi) * Math.cos(theta);
        double y = radius * Math.sin(phi) * Math.sin(theta);
        double z = radius * Math.cos(phi);
        return new Vector3d(x, y, z);
    }

    private static Vector3d tangentVelocity(Vector3d pos) {
        double r = pos.length();
        double speed = Math.sqrt(GravityCalculator.MU / r);
        Vector3d ref = Math.abs(pos.z) < r * 0.9 ? new Vector3d(0, 0, 1) : new Vector3d(1, 0, 0);
        return new Vector3d(pos).cross(ref).normalize().mul(speed);
    }
}
