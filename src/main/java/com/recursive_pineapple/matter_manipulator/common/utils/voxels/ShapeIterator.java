package com.recursive_pineapple.matter_manipulator.common.utils.voxels;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Random;
import java.util.Set;
import java.util.function.Supplier;

import com.gtnewhorizon.gtnhlib.util.CoordinatePacker;
import com.recursive_pineapple.matter_manipulator.common.building.ImmutableBlockSpec;
import com.recursive_pineapple.matter_manipulator.common.building.PendingBlock;
import com.recursive_pineapple.matter_manipulator.common.items.manipulator.MMConfig;

import org.joml.Vector3i;

import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;

public abstract class ShapeIterator implements Iterator<Vector3i> {

    protected final Vector3i min = new Vector3i(Integer.MAX_VALUE);
    protected final Vector3i max = new Vector3i(Integer.MIN_VALUE);
    protected final LongOpenHashSet edgeBlocks = new LongOpenHashSet();
    protected final Set<Vector3i> corners = new HashSet<>();
    protected final LongArrayList drawnBlocks = new LongArrayList();
    // drawn one by one as next() gets there: a big face drawn at once freezes the server
    protected final Deque<Supplier<LongArrayList>> rowsToDraw = new ArrayDeque<>();

    protected int x;
    protected int y;
    protected int z;
    protected int rowEnd;
    protected Vector3i next;
    private boolean isNextFromScan;
    protected boolean isCurrentFromScan;

    public static ShapeIterator create(MMConfig config) {
        return switch (config.shape) {
            case CONE, PYRAMID, TORUS, POLYGON_TUBE -> new AxialShapeIterator(config);
            case PLANE, TRIANGLE, TETRAHEDRON -> new FlatFaceIterator(config);
            default -> throw new IllegalArgumentException("Not a ShapeIterator shape: " + config.shape);
        };
    }

    /**
     * @param voxel the block {@link #next()} returned last
     * @return like the cube: 0 corner, 1 edge, 2 face, 3 volume
     */
    public abstract int getOrder(Vector3i voxel);

    /** @param voxel the block {@link #next()} returned last */
    public PendingBlock getBlock(Vector3i voxel, MMConfig config, Random rng) {
        int order = getOrder(voxel);
        ImmutableBlockSpec spec = switch (order) {
            case 0 -> config.corners.get(rng);
            case 1 -> config.edges.get(rng);
            case 2 -> config.faces.get(rng);
            default -> config.volumes.get(rng);
        };
        boolean isCornerOrEdge = order <= 1;
        int renderOrder = isCornerOrEdge ? 1 : 2;
        int buildOrder = isCornerOrEdge ? 1 : 0;

        return spec.instantiate(config.coordA.worldId, voxel.x, voxel.y, voxel.z).setOrders(renderOrder, buildOrder);
    }

    protected abstract boolean isFoundByScan(int x, int y, int z);

    protected void startScan(Vector3i... points) {
        for (Vector3i point : points) {
            min.min(point);
            max.max(point);
        }

        x = min.x;
        y = min.y;
        startRow();
    }

    protected void startRow() {
        z = min.z;
        rowEnd = max.z;
    }

    protected LongOpenHashSet addLine(Vector3i from, Vector3i to) {
        LongOpenHashSet line = getLine(from, to);
        edgeBlocks.addAll(line);
        corners.add(from);
        corners.add(to);

        return line;
    }

    // LineIterator breaks ties by direction, so start at the higher end: mirrored lines then come out mirrored
    private static LongOpenHashSet getLine(Vector3i from, Vector3i to) {
        LongOpenHashSet line = new LongOpenHashSet();

        boolean isLevel = from.y == to.y;
        if (isLevel) {
            // no higher end to start at: draw it as one row of the wall that stands on it
            line.add(pack(from));
            line.add(pack(to));
            Vector3i above = new Vector3i(from).add(0, 1, 0);
            /*
             * TODO (minor)
             * Fails above y 2047, where a packed y wraps. Consider a fix if this ever bothers players
             */
            if (!from.equals(to)) line.addAll(new FlatFace(from, to, above, line).getBlocks(from.y));
            return line;
        }

        Vector3i higher = from.y > to.y ? from : to;
        Vector3i lower = higher == from ? to : from;
        new LineIterator(higher.x, higher.y, higher.z, lower.x, lower.y, lower.z).forEachRemaining(block -> line.add(pack(block)));

        return line;
    }

    protected static long pack(Vector3i block) {
        return CoordinatePacker.pack(block.x, block.y, block.z);
    }

    protected static boolean isInLine(Vector3i a, Vector3i b, Vector3i c) {
        return FlatFace.getNormal(a, b, c).equals(0, 0, 0);
    }

    protected boolean isEdge(int x, int y, int z) {
        return edgeBlocks.contains(CoordinatePacker.pack(x, y, z));
    }

    private void findNext() {
        if (next != null) return;

        findNextDrawn();
        if (next == null) findNextByScan();
    }

    private void findNextDrawn() {
        while (drawnBlocks.isEmpty() && !rowsToDraw.isEmpty()) {
            drawnBlocks.addAll(rowsToDraw.removeFirst().get());
        }
        if (drawnBlocks.isEmpty()) return;

        long packed = drawnBlocks.popLong();
        next = new Vector3i(CoordinatePacker.unpackX(packed), CoordinatePacker.unpackY(packed), CoordinatePacker.unpackZ(packed));
        isNextFromScan = false;
    }

    private void findNextByScan() {
        while (next == null && x <= max.x) {
            if (z <= rowEnd && isFoundByScan(x, y, z)) {
                next = new Vector3i(x, y, z);
                isNextFromScan = true;
            }
            moveToNextBlock();
        }
    }

    private void moveToNextBlock() {
        if (z < rowEnd) {
            z++;
            return;
        }

        if (y < max.y) {
            y++;
        } else {
            y = min.y;
            x++;
        }

        startRow();
    }

    @Override
    public boolean hasNext() {
        findNext();
        return next != null;
    }

    @Override
    public Vector3i next() {
        if (!hasNext()) return null;

        Vector3i voxel = this.next;
        this.next = null;
        isCurrentFromScan = isNextFromScan;

        return voxel;
    }
}
