package leo.engine;

import leo.model.Debris;
import leo.model.Satellite;
import leo.model.SpaceEntity;
import org.joml.Vector3d;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertNotEquals;

class MotionWorkerPoolTest {

    @Test
    void updatesAllActiveEntitiesInParallel() {
        Vector3d initialPos = new Vector3d(6_778_000, 0, 0);
        Vector3d initialVel = new Vector3d(0, 7_670, 0);

        List<SpaceEntity> entities = List.of(
                new Satellite("SAT-1", "Sat 1", initialPos, initialVel),
                new Satellite("SAT-2", "Sat 2", initialPos, initialVel),
                new Debris("DEB-1", initialPos, initialVel, 5.0),
                new Debris("DEB-2", initialPos, initialVel, 5.0)
        );

        MotionWorkerPool pool = new MotionWorkerPool(2);
        try {
            pool.updateAll(entities, 1.0);
        } finally {
            pool.shutdown();
        }

        for (SpaceEntity entity : entities) {
            assertNotEquals(initialPos, entity.getNextPosition(),
                    "Entity " + entity.getId() + " should have updated its nextPosition");
        }
    }
}
