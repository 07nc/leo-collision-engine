package leo.event;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CollisionEventManagerTest {

    @Test
    void deliversEventsFromMultipleThreadsAndShutsDown() throws InterruptedException {
        CollisionEventManager manager = new CollisionEventManager(500);
        List<CollisionWarningEvent> warnings = new ArrayList<>();
        List<ManeuverEvent> maneuvers = new ArrayList<>();

        manager.addListener(new CollisionEventManager.Listener() {
            @Override
            public void onCollisionWarning(CollisionWarningEvent event) {
                warnings.add(event);
            }

            @Override
            public void onManeuver(ManeuverEvent event) {
                maneuvers.add(event);
            }
        });

        List<Thread> producers = new ArrayList<>();
        for (int t = 0; t < 4; t++) {
            int id = t;
            Thread producer = new Thread(() -> {
                for (int i = 0; i < 25; i++) {
                    manager.fireEvent(new CollisionWarningEvent("SAT-" + id, "DEB-" + i, 10.0, i));
                    manager.fireEvent(new ManeuverEvent("SAT-" + id, "DEB-" + i, 5.0, 95.0, i));
                }
            });
            producers.add(producer);
            producer.start();
        }

        for (Thread producer : producers) {
            producer.join();
        }

        manager.shutdown();

        assertEquals(0, manager.getDroppedEventCount());
        assertEquals(100, warnings.size());
        assertEquals(100, maneuvers.size());
    }

    @Test
    void dropsEventsWhenQueueIsFull() {
        CollisionEventManager manager = new CollisionEventManager(2);

        manager.addListener(new CollisionEventManager.Listener() {
            @Override
            public void onCollisionWarning(CollisionWarningEvent event) {
                try {
                    Thread.sleep(100);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }

            @Override
            public void onManeuver(ManeuverEvent event) {}
        });

        for (int i = 0; i < 20; i++) {
            manager.fireEvent(new CollisionWarningEvent("A", "B", 5.0, i));
        }

        assertTrue(manager.getDroppedEventCount() > 0);
        manager.shutdown();
    }
}
