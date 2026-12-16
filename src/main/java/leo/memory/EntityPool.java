package leo.memory;

import java.util.HashSet;
import java.util.Queue;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import leo.model.Debris;
import org.joml.Vector3d;

public class EntityPool {
    private final Queue<Debris> pool;
    private final Set<Debris> ownedEntities;
    private final Set<Debris> acquiredEntities;
    private final int capacity;

    public EntityPool(int capacity) {
        if (capacity <= 0) {
            throw new IllegalArgumentException("Capacity must be positive");
        }
        this.capacity = capacity;
        this.pool = new ConcurrentLinkedQueue<>();
        this.ownedEntities = new HashSet<>();
        this.acquiredEntities = ConcurrentHashMap.newKeySet();
        for (int i = 0; i < capacity; i++) {
            Debris debris = new Debris("POOL-" + i, new Vector3d(), new Vector3d());
            debris.setActive(false);
            pool.offer(debris);
            ownedEntities.add(debris);
        }
    }

    public Debris acquire() {
        Debris debris = pool.poll();
        if (debris != null) {
            acquiredEntities.add(debris);
            debris.setActive(true);
        }
        return debris;
    }

    public void release(Debris debris) {
        if (debris == null) {
            throw new IllegalArgumentException("Debris cannot be null");
        }
        if (!ownedEntities.contains(debris)) {
            throw new IllegalArgumentException("Debris does not belong to this pool");
        }
        if (!acquiredEntities.remove(debris)) {
            throw new IllegalStateException("Debris is not currently acquired");
        }
        debris.setActive(false);
        pool.offer(debris);
    }

    public int getCapacity() {
        return capacity;
    }

    public int getAvailableCount() {
        return pool.size();
    }
}
