package leo.memory;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import leo.model.Debris;
import org.junit.jupiter.api.Test;
import org.joml.Vector3d;

class EntityPoolTest {
    @Test
    void acquireAndReleaseUsesPoolCapacity() {
        EntityPool pool = new EntityPool(2);

        Debris first = pool.acquire();
        Debris second = pool.acquire();

        assertNotNull(first);
        assertNotNull(second);
        assertNotSame(first, second);
        assertTrue(first.isActive());
        assertTrue(second.isActive());
        assertNull(pool.acquire());

        pool.release(first);
        assertFalse(first.isActive());
        assertEquals(1, pool.getAvailableCount());
        pool.release(second);
        assertEquals(2, pool.getAvailableCount());
    }

    @Test
    void releaseRejectsInvalidEntities() {
        EntityPool pool = new EntityPool(1);
        Debris debris = pool.acquire();
        pool.release(debris);

        assertThrows(IllegalStateException.class, () -> pool.release(debris));
        assertThrows(IllegalArgumentException.class, () -> pool.release(null));
        assertThrows(IllegalArgumentException.class, () -> pool.release(
                new Debris("OTHER", new Vector3d(), new Vector3d())
        ));
    }

    @Test
    void concurrentAcquireAndReleaseKeepsPoolConsistent() throws Exception {
        int capacity = 32;
        int workerCount = 8;
        EntityPool pool = new EntityPool(capacity);
        Set<Debris> inUse = ConcurrentHashMap.newKeySet();
        CountDownLatch ready = new CountDownLatch(workerCount);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(workerCount);
        List<Future<?>> futures = new ArrayList<>();

        try {
            for (int i = 0; i < workerCount; i++) {
                futures.add(executor.submit(() -> {
                    ready.countDown();
                    start.await();
                    for (int j = 0; j < 1000; j++) {
                        Debris debris = pool.acquire();
                        while (debris == null) {
                            Thread.yield();
                            debris = pool.acquire();
                        }
                        assertTrue(inUse.add(debris));
                        Thread.yield();
                        assertTrue(inUse.remove(debris));
                        pool.release(debris);
                    }
                    return null;
                }));
            }

            assertTrue(ready.await(5, TimeUnit.SECONDS));
            start.countDown();
            for (Future<?> future : futures) {
                future.get(10, TimeUnit.SECONDS);
            }
        } finally {
            executor.shutdownNow();
        }

        assertTrue(inUse.isEmpty());
        assertEquals(capacity, pool.getAvailableCount());

        Set<String> ids = ConcurrentHashMap.newKeySet();
        for (int i = 0; i < capacity; i++) {
            Debris debris = pool.acquire();
            assertNotNull(debris);
            ids.add(debris.getId());
        }
        assertEquals(capacity, ids.size());
        assertNull(pool.acquire());
    }
}
