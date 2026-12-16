package leo.engine;

import leo.event.CollisionEventManager;
import leo.event.CollisionWarningEvent;
import leo.event.ManeuverEvent;
import leo.event.TerminalDashboard;
import leo.model.Satellite;
import leo.model.SpaceEntity;
import leo.physics.GravityCalculator;
import leo.physics.ManeuverPlanner;
import leo.spatial.VoxelGrid;
import org.joml.Vector3d;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.BrokenBarrierException;
import java.util.concurrent.CyclicBarrier;

public class SimulationMaster {

    private record ManeuverProposal(Satellite satellite, SpaceEntity threat) {}

    private final List<SpaceEntity> entities;
    private final VoxelGrid voxelGrid;
    private final CollisionEventManager eventManager;
    private final TerminalDashboard dashboard;
    private final SimulationConfig config;
    private final int satelliteCount;
    private final int realCount;
    private final int syntheticCount;

    private volatile boolean running = false;
    private long tick = 0;
    private long lastTickNanos = System.nanoTime();

    public SimulationMaster(List<SpaceEntity> entities, VoxelGrid voxelGrid,
                            CollisionEventManager eventManager, TerminalDashboard dashboard) {
        this(entities, voxelGrid, eventManager, dashboard, new SimulationConfig(), entities.size(), 0);
    }

    public SimulationMaster(List<SpaceEntity> entities, VoxelGrid voxelGrid,
                            CollisionEventManager eventManager, TerminalDashboard dashboard,
                            SimulationConfig config) {
        this(entities, voxelGrid, eventManager, dashboard, config, entities.size(), 0);
    }

    public SimulationMaster(List<SpaceEntity> entities, VoxelGrid voxelGrid,
                            CollisionEventManager eventManager, TerminalDashboard dashboard,
                            SimulationConfig config, int realCount, int syntheticCount) {
        this.entities = entities;
        this.voxelGrid = voxelGrid;
        this.eventManager = eventManager;
        this.dashboard = dashboard;
        this.config = config;
        this.realCount = realCount;
        this.syntheticCount = syntheticCount;

        if (dashboard != null && eventManager != null) {
            eventManager.addListener(dashboard);
        }

        int sats = 0;
        for (SpaceEntity e : entities) {
            if (e instanceof Satellite) {
                sats++;
            }
        }
        this.satelliteCount = sats;
    }

    public void runTicks(int numTicks) {
        int threads = Math.max(1, config.threadCount());
        running = true;
        lastTickNanos = System.nanoTime();

        List<List<ManeuverProposal>> proposals = new ArrayList<>(threads);
        for (int i = 0; i < threads; i++) {
            proposals.add(new ArrayList<>());
        }

        CyclicBarrier phaseBarrier = new CyclicBarrier(threads, this::swapAndRebuildGrid);
        CyclicBarrier tickEndBarrier = new CyclicBarrier(threads, () -> resolveAndAdvance(proposals));

        List<Thread> workers = new ArrayList<>(threads);
        int chunk = (entities.size() + threads - 1) / threads;

        for (int w = 0; w < threads; w++) {
            int start = Math.min(w * chunk, entities.size());
            int end = Math.min(start + chunk, entities.size());
            List<ManeuverProposal> localProposals = proposals.get(w);

            Thread worker = new Thread(() -> {
                try {
                    for (int step = 0; (numTicks < 0 || step < numTicks) && running; step++) {
                        for (int i = start; i < end; i++) {
                            SpaceEntity entity = entities.get(i);
                            if (entity.isActive()) {
                                GravityCalculator.applyPhysics(entity, config.timeStepDt());
                            }
                        }

                        phaseBarrier.await();

                        for (int i = start; i < end; i++) {
                            SpaceEntity entity = entities.get(i);
                            if (entity.isActive()) {
                                scanNeighbors(entity, localProposals);
                            }
                        }

                        tickEndBarrier.await();
                    }
                } catch (InterruptedException | BrokenBarrierException e) {
                    running = false;
                    Thread.currentThread().interrupt();
                }
            }, "worker-" + w);

            workers.add(worker);
            worker.start();
        }

        for (Thread worker : workers) {
            try {
                worker.join();
            } catch (InterruptedException e) {
                running = false;
                Thread.currentThread().interrupt();
            }
        }
    }

    private void swapAndRebuildGrid() {
        voxelGrid.build(entities);
        voxelGrid.swap();
        for (SpaceEntity entity : entities) {
            if (entity.isActive()) {
                entity.swapBuffers();
            }
        }
    }

    private void scanNeighbors(SpaceEntity entity, List<ManeuverProposal> localProposals) {
        List<SpaceEntity> neighbors = voxelGrid.getNeighbors(entity.getCurrentPosition());
        for (SpaceEntity neighbor : neighbors) {
            if (entity == neighbor || !neighbor.isActive()) {
                continue;
            }

            if (entity.getId().compareTo(neighbor.getId()) >= 0) {
                continue;
            }

            double distance = entity.getCurrentPosition().distance(neighbor.getCurrentPosition());
            double gap = distance - (entity.getHitRadius() + neighbor.getHitRadius());

            if (gap >= config.collisionThreshold()) {
                continue;
            }

            CollisionWarningEvent warning = new CollisionWarningEvent(
                    entity.getId(), neighbor.getId(), gap, tick + 1);
            if (eventManager != null) {
                eventManager.fireEvent(warning);
            }
            if (warning.severity == CollisionWarningEvent.Severity.CRITICAL) {
                if (entity instanceof Satellite sat && sat.hasFuel()) {
                    localProposals.add(new ManeuverProposal(sat, neighbor));
                } else if (neighbor instanceof Satellite satNeighbor && satNeighbor.hasFuel()) {
                    localProposals.add(new ManeuverProposal(satNeighbor, entity));
                }
            }
        }
    }

    private void resolveAndAdvance(List<List<ManeuverProposal>> proposals) {
        tick++;

        // make sure each satellite burns at most once per tick
        Set<String> burnedThisTick = new HashSet<>();
        for (List<ManeuverProposal> list : proposals) {
            for (ManeuverProposal proposal : list) {
                Satellite sat = proposal.satellite();
                if (sat.hasFuel() && burnedThisTick.add(sat.getId())) {
                    Vector3d thrust = ManeuverPlanner.calculateDodge(sat, proposal.threat());
                    sat.applyThrust(thrust);
                    if (eventManager != null) {
                        eventManager.fireEvent(new ManeuverEvent(
                                sat.getId(),
                                proposal.threat().getId(),
                                thrust.length(),
                                sat.getFuelPercentage(),
                                tick
                        ));
                    }
                }
            }
            list.clear();
        }

        long now = System.nanoTime();
        double elapsedSec = (now - lastTickNanos) / 1_000_000_000.0;
        double tps = elapsedSec > 0 ? 1.0 / elapsedSec : 0.0;
        lastTickNanos = now;

        if (dashboard != null) {
            dashboard.render(
                    tick,
                    satelliteCount,
                    entities.size() - satelliteCount,
                    realCount,
                    syntheticCount,
                    tps,
                    config.threadCount()
            );
        }

        if (config.targetTps() <= 0 || !running) {
            return;
        }

        long targetNanos = 1_000_000_000L / config.targetTps();
        long sleepMillis = (targetNanos - (System.nanoTime() - now)) / 1_000_000L;
        if (sleepMillis > 0) {
            try {
                Thread.sleep(sleepMillis);
            } catch (InterruptedException e) {
                running = false;
                Thread.currentThread().interrupt();
            }
        }
    }

    public void start() {
        runTicks(-1);
    }

    public void stop() {
        running = false;
    }

    public long getTick() {
        return tick;
    }
}
