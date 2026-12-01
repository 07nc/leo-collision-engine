package leo.engine;

import java.time.Instant;

public class SimulationConfig {

    private final int threadCount;
    private final double timeStepDt;
    private final double collisionThreshold;
    private final int targetTps;
    private final Instant simulationEpoch;
    private final int eventQueueCapacity;

    public SimulationConfig() {
        this.threadCount = Runtime.getRuntime().availableProcessors();
        this.timeStepDt = 1.0;
        this.collisionThreshold = 100.0;
        this.targetTps = 10;
        this.simulationEpoch = Instant.now();
        this.eventQueueCapacity = 10_000;
    }

    public SimulationConfig(int threadCount, double timeStepDt, double collisionThreshold,
                            int targetTps, Instant simulationEpoch, int eventQueueCapacity) {
        this.threadCount = threadCount;
        this.timeStepDt = timeStepDt;
        this.collisionThreshold = collisionThreshold;
        this.targetTps = targetTps;
        this.simulationEpoch = simulationEpoch;
        this.eventQueueCapacity = eventQueueCapacity;
    }

    public int threadCount() {
        return threadCount;
    }

    public double timeStepDt() {
        return timeStepDt;
    }

    public double collisionThreshold() {
        return collisionThreshold;
    }

    public int targetTps() {
        return targetTps;
    }

    public Instant simulationEpoch() {
        return simulationEpoch;
    }

    public int eventQueueCapacity() {
        return eventQueueCapacity;
    }
}
