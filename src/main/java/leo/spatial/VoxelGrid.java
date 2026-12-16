package leo.spatial;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.locks.ReentrantReadWriteLock;
import leo.model.SpaceEntity;
import org.joml.Vector3d;

public class VoxelGrid {
    private final double cellSize;
    private final int bucketCount;
    private final ReentrantReadWriteLock lock = new ReentrantReadWriteLock();
    private List<VoxelBucket>[] readGrid;
    private List<VoxelBucket>[] writeGrid;
    private boolean writeGridReady;

    public VoxelGrid(double cellSize, int bucketCount) {
        if (cellSize <= 0 || !Double.isFinite(cellSize)) {
            throw new IllegalArgumentException("Invalid cell size");
        }
        if (bucketCount <= 0) {
            throw new IllegalArgumentException("Invalid bucket count");
        }
        this.cellSize = cellSize;
        this.bucketCount = bucketCount;
        this.readGrid = createGrid();
        this.writeGrid = createGrid();
    }

    public int[] getCellCoordinates(double x, double y, double z) {
        checkPosition(x, y, z);
        return new int[]{
                (int) Math.floor(x / cellSize),
                (int) Math.floor(y / cellSize),
                (int) Math.floor(z / cellSize)
        };
    }

    public int computeHash(int x, int y, int z) {
        int hash = (x * 73856093) ^ (y * 19349663) ^ (z * 83492791);
        return Math.floorMod(hash, bucketCount);
    }

    public void insert(SpaceEntity entity) {
        if (entity == null || entity.getCurrentPosition() == null) {
            throw new IllegalArgumentException("Entity and position cannot be null");
        }
        lock.writeLock().lock();
        try {
            addEntity(readGrid, entity, entity.getCurrentPosition());
        } finally {
            lock.writeLock().unlock();
        }
    }

    public void build(List<SpaceEntity> entities) {
        if (entities == null) {
            throw new IllegalArgumentException("Entities cannot be null");
        }
        lock.writeLock().lock();
        try {
            clearGrid(writeGrid);
            writeGridReady = false;
            for (SpaceEntity entity : entities) {
                if (entity != null && entity.isActive()) {
                    addEntity(writeGrid, entity, entity.getNextPosition());
                }
            }
            writeGridReady = true;
        } finally {
            lock.writeLock().unlock();
        }
    }

    public void swap() {
        lock.writeLock().lock();
        try {
            if (!writeGridReady) {
                throw new IllegalStateException("Build the write grid before swapping");
            }
            List<VoxelBucket>[] previousReadGrid = readGrid;
            readGrid = writeGrid;
            writeGrid = previousReadGrid;
            writeGridReady = false;
        } finally {
            lock.writeLock().unlock();
        }
    }

    public List<SpaceEntity> getNeighbors(Vector3d pos) {
        if (pos == null) {
            throw new IllegalArgumentException("Position cannot be null");
        }
        int[] coordinates = getCellCoordinates(pos.x, pos.y, pos.z);
        int centerX = coordinates[0];
        int centerY = coordinates[1];
        int centerZ = coordinates[2];
        List<SpaceEntity> neighbors = new ArrayList<>();
        lock.readLock().lock();
        try {
            for (int x = centerX - 1; x <= centerX + 1; x++) {
                for (int y = centerY - 1; y <= centerY + 1; y++) {
                    for (int z = centerZ - 1; z <= centerZ + 1; z++) {
                        List<VoxelBucket> bucketList = readGrid[computeHash(x, y, z)];
                        for (VoxelBucket bucket : bucketList) {
                            if (bucket.matches(x, y, z)) {
                                neighbors.addAll(bucket.getEntities());
                            }
                        }
                    }
                }
            }
        } finally {
            lock.readLock().unlock();
        }
        return neighbors;
    }

    public void clear() {
        lock.writeLock().lock();
        try {
            clearGrid(readGrid);
            clearGrid(writeGrid);
            writeGridReady = false;
        } finally {
            lock.writeLock().unlock();
        }
    }

    private void addEntity(List<VoxelBucket>[] grid, SpaceEntity entity, Vector3d position) {
        if (position == null) {
            throw new IllegalArgumentException("Position cannot be null");
        }
        int[] coordinates = getCellCoordinates(position.x, position.y, position.z);
        int x = coordinates[0];
        int y = coordinates[1];
        int z = coordinates[2];
        List<VoxelBucket> bucketList = grid[computeHash(x, y, z)];
        for (VoxelBucket bucket : bucketList) {
            if (bucket.matches(x, y, z)) {
                bucket.addEntity(entity);
                return;
            }
        }
        VoxelBucket bucket = new VoxelBucket(x, y, z);
        bucket.addEntity(entity);
        bucketList.add(bucket);
    }

    private void clearGrid(List<VoxelBucket>[] grid) {
        for (List<VoxelBucket> bucketList : grid) {
            bucketList.clear();
        }
    }

    private void checkPosition(double x, double y, double z) {
        if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z)) {
            throw new IllegalArgumentException("Position must contain finite coordinates");
        }
    }

    @SuppressWarnings("unchecked")
    private List<VoxelBucket>[] createGrid() {
        List<VoxelBucket>[] grid = (List<VoxelBucket>[]) new List<?>[bucketCount];
        for (int i = 0; i < bucketCount; i++) {
            grid[i] = new ArrayList<>();
        }
        return grid;
    }
}
