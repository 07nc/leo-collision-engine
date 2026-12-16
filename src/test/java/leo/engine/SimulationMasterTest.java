package leo.engine;

import leo.event.CollisionEventManager;
import leo.event.CollisionWarningEvent;
import leo.event.ManeuverEvent;
import leo.model.Debris;
import leo.model.Satellite;
import leo.model.SpaceEntity;
import leo.spatial.VoxelGrid;
import org.joml.Vector3d;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SimulationMasterTest {

    @Test
    void completesFixedTicksWithoutDeadlock() {
        double r = 6_871_000.0;
        List<SpaceEntity> entities = List.of(
                new Satellite("SAT-1", "ISS", new Vector3d(r, 0, 0), new Vector3d(0, 7610, 0)),
                new Debris("DEB-1", new Vector3d(0, r, 0), new Vector3d(-7610, 0, 0)),
                new Debris("DEB-2", new Vector3d(-r, 0, 0), new Vector3d(0, -7610, 0)),
                new Debris("DEB-3", new Vector3d(0, -r, 0), new Vector3d(7610, 0, 0))
        );

        SimulationConfig config = new SimulationConfig(4, 1.0, 100.0, 0, Instant.now(), 1000);
        CollisionEventManager eventManager = new CollisionEventManager(1000);
        VoxelGrid grid = new VoxelGrid(100.0, 1024);

        SimulationMaster master = new SimulationMaster(entities, grid, eventManager, null, config);
        master.runTicks(5);
        eventManager.shutdown();

        assertEquals(5, master.getTick());
        assertNotEquals(r, entities.get(0).getCurrentPosition().x);
    }

    @Test
    void burnsSatelliteAtMostOncePerTick() {
        double r = 6_871_000.0;
        Satellite sat = new Satellite("SAT-1", "ISS", new Vector3d(r, 0, 0), new Vector3d(0, 7610, 0));
        Debris d1 = new Debris("DEB-1", new Vector3d(r + 10, 0, 0), new Vector3d(0, 7610, 0));
        Debris d2 = new Debris("DEB-2", new Vector3d(r - 10, 0, 0), new Vector3d(0, 7610, 0));
        List<SpaceEntity> entities = List.of(sat, d1, d2);

        List<CollisionWarningEvent> warnings = new ArrayList<>();
        List<ManeuverEvent> maneuvers = new ArrayList<>();

        CollisionEventManager eventManager = new CollisionEventManager(1000);
        eventManager.addListener(new CollisionEventManager.Listener() {
            @Override
            public void onCollisionWarning(CollisionWarningEvent event) {
                warnings.add(event);
            }

            @Override
            public void onManeuver(ManeuverEvent event) {
                maneuvers.add(event);
            }
        });

        SimulationConfig config = new SimulationConfig(2, 1.0, 100.0, 0, Instant.now(), 1000);
        VoxelGrid grid = new VoxelGrid(100.0, 1024);

        SimulationMaster master = new SimulationMaster(entities, grid, eventManager, null, config);
        master.runTicks(1);
        eventManager.shutdown();

        assertTrue(warnings.size() >= 2);
        assertEquals(1, maneuvers.size());
    }
}
