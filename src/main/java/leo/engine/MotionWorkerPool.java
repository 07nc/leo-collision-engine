package leo.engine;

import leo.model.SpaceEntity;
import leo.physics.GravityCalculator;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

public final class MotionWorkerPool {

    private final int workerCount;
    private final ExecutorService executor;

    public MotionWorkerPool(int workerCount) {
        if (workerCount <= 0) {
            throw new IllegalArgumentException("workerCount must be positive");
        }
        this.workerCount = workerCount;
        this.executor = Executors.newFixedThreadPool(workerCount);
    }

    public void updateAll(List<SpaceEntity> entities, double dt) {
        if (entities.isEmpty()) {
            return;
        }

        int total = entities.size();
        int chunkSize = Math.max(1, (total + workerCount - 1) / workerCount);
        List<Future<?>> futures = new ArrayList<>();

        for (int start = 0; start < total; start += chunkSize) {
            int end = Math.min(start + chunkSize, total);
            List<SpaceEntity> chunk = entities.subList(start, end);

            futures.add(executor.submit(() -> {
                for (SpaceEntity entity : chunk) {
                    if (entity.isActive()) {
                        GravityCalculator.applyPhysics(entity, dt);
                    }
                }
            }));
        }

        for (Future<?> future : futures) {
            try {
                future.get();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new RuntimeException("Worker interrupted during motion update", e);
            } catch (ExecutionException e) {
                throw new RuntimeException("Worker failed during motion update", e.getCause());
            }
        }
    }

    public void shutdown() {
        executor.shutdown();
    }
}
