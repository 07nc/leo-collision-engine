package leo.event;

import java.util.List;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

public class CollisionEventManager {

    public interface Listener {
        void onCollisionWarning(CollisionWarningEvent event);
        void onManeuver(ManeuverEvent event);
    }

    private static final int DEFAULT_QUEUE_CAPACITY = 10_000;

    private final List<Listener> listeners = new CopyOnWriteArrayList<>();
    private final BlockingQueue<Object> eventQueue;
    private final AtomicLong droppedEvents = new AtomicLong(0);
    private final Thread consumerThread;
    private volatile boolean running = true;

    public CollisionEventManager() {
        this(DEFAULT_QUEUE_CAPACITY);
    }

    public CollisionEventManager(int queueCapacity) {
        this.eventQueue = new ArrayBlockingQueue<>(queueCapacity);
        this.consumerThread = new Thread(this::consumeLoop, "event-consumer");
        this.consumerThread.setDaemon(true);
        this.consumerThread.start();
    }

    public void addListener(Listener listener) {
        if (listener != null) {
            listeners.add(listener);
        }
    }

    public void fireEvent(Object event) {
        if (event == null || !running) {
            return;
        }
        if (!eventQueue.offer(event)) {
            droppedEvents.incrementAndGet();
        }
    }

    public long getDroppedEventCount() {
        return droppedEvents.get();
    }

    private void consumeLoop() {
        while (running || !eventQueue.isEmpty()) {
            try {
                Object event = eventQueue.poll(50, TimeUnit.MILLISECONDS);
                if (event != null) {
                    dispatch(event);
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
        }
    }

    private void dispatch(Object event) {
        for (Listener listener : listeners) {
            if (event instanceof CollisionWarningEvent warning) {
                listener.onCollisionWarning(warning);
            } else if (event instanceof ManeuverEvent maneuver) {
                listener.onManeuver(maneuver);
            }
        }
    }

    public void shutdown() {
        running = false;
        try {
            consumerThread.join(5000);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}