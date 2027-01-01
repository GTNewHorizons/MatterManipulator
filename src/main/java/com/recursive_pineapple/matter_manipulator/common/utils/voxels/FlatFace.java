package com.recursive_pineapple.matter_manipulator.common.utils.voxels;

import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

import com.gtnewhorizon.gtnhlib.util.CoordinatePacker;

import org.joml.Vector3L;
import org.joml.Vector3i;

import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;

class FlatFace {

    private final Vector3i a;
    private final Vector3L normal;
    private final int heightAxis;
    private final int rowAxis;
    private final int columnAxis;
    private final LongOpenHashSet lineBlocks;
    private final Map<Integer, TreeSet<Integer>> lineColumnsByRow = new TreeMap<>();
    private int minHeight = Integer.MAX_VALUE;
    private int maxHeight = Integer.MIN_VALUE;

    FlatFace(Vector3i a, Vector3i b, Vector3i c, LongOpenHashSet lineBlocks) {
        this.a = a;
        this.lineBlocks = lineBlocks;
        normal = getNormal(a, b, c);
        // along any other axis the face would have gaps
        heightAxis = normal.maxComponent();
        rowAxis = heightAxis == 1 ? 2 : 1;
        columnAxis = heightAxis == 0 ? 2 : 0;

        for (long block : lineBlocks) {
            lineColumnsByRow.computeIfAbsent(getCoordinate(rowAxis, block), row -> new TreeSet<>())
                .add(getCoordinate(columnAxis, block));
            minHeight = Math.min(minHeight, getCoordinate(heightAxis, block));
            maxHeight = Math.max(maxHeight, getCoordinate(heightAxis, block));
        }
    }

    Set<Integer> getRows() {
        return lineColumnsByRow.keySet();
    }

    LongArrayList getBlocks(int row) {
        LongArrayList blocks = new LongArrayList();
        TreeSet<Integer> columns = lineColumnsByRow.get(row);
        int previousLine = columns.first();

        for (int line : columns) {
            for (int column = previousLine + 1; column < line; column++) {
                blocks.add(toBlock(row, column, getHeight(row, column)));
            }

            if (!isFilledByLine(row, line)) blocks.add(toBlock(row, line, getHeight(row, line)));
            previousLine = line;
        }

        return blocks;
    }

    // a line 1 block off the plane leaves a hole if a block next to it is 1 off on the other side
    private boolean isFilledByLine(int row, int column) {
        int height = getHeight(row, column);
        if (isLine(row, column, height)) return true;

        boolean filledFromAbove = isLine(row, column, height + 1) && !hasNeighbourAt(row, column, height - 1);
        boolean filledFromBelow = isLine(row, column, height - 1) && !hasNeighbourAt(row, column, height + 1);

        return filledFromAbove || filledFromBelow;
    }

    private boolean isLine(int row, int column, int height) {
        return lineBlocks.contains(toBlock(row, column, height));
    }

    private boolean hasNeighbourAt(int row, int column, int height) {
        return hasBlock(row + 1, column, height) ||
            hasBlock(row - 1, column, height) ||
            hasBlock(row, column + 1, height) ||
            hasBlock(row, column - 1, height);
    }

    private boolean hasBlock(int row, int column, int height) {
        TreeSet<Integer> columns = lineColumnsByRow.get(row);
        if (columns == null || column < columns.first() || column > columns.last()) return false;

        return height == getHeight(row, column) || isLine(row, column, height);
    }

    private int getHeight(int row, int column) {
        // whole numbers, so a tie is exact
        long run = normal.get(heightAxis);
        long rise = normal.get(rowAxis) * (a.get(rowAxis) - row) + normal.get(columnAxis) * (a.get(columnAxis) - column);

        int lower = a.get(heightAxis) + (int) Math.floorDiv(rise, run);
        int upper = lower + 1;
        long distanceToLower = Math.abs(Math.floorMod(rise, run));
        long distanceToUpper = Math.abs(run) - distanceToLower;

        if (distanceToLower == distanceToUpper) return takesUpper(upper) ? upper : lower;
        return distanceToLower < distanceToUpper ? lower : upper;
    }

    // breaks a tie between two equally near blocks: never favours +x or +z, so mirrored faces come out mirrored
    private boolean takesUpper(int upper) {
        boolean isWall = normal.y == 0;
        if (!isWall) {
            if (heightAxis == 1) return false;

            boolean goesDownTowardsUpper = Long.signum(normal.get(heightAxis)) == Long.signum(normal.y);
            return goesDownTowardsUpper;
        }

        int lower = upper - 1;
        int sideOfMiddle = Integer.compare(lower + upper, minHeight + maxHeight);

        return sideOfMiddle == 0 ? upper % 2 == 0 : sideOfMiddle > 0;
    }

    private long toBlock(int row, int column, int height) {
        return switch (heightAxis) {
            case 0 -> CoordinatePacker.pack(height, row, column);
            case 1 -> CoordinatePacker.pack(column, height, row);
            default -> CoordinatePacker.pack(column, row, height);
        };
    }

    private static int getCoordinate(int axis, long block) {
        return switch (axis) {
            case 0 -> CoordinatePacker.unpackX(block);
            case 1 -> CoordinatePacker.unpackY(block);
            default -> CoordinatePacker.unpackZ(block);
        };
    }

    static Vector3L getNormal(Vector3i a, Vector3i b, Vector3i c) {
        long bx = b.x - a.x;
        long by = b.y - a.y;
        long bz = b.z - a.z;

        long cx = c.x - a.x;
        long cy = c.y - a.y;
        long cz = c.z - a.z;

        // JOML 1.10.8 has no Vector3L(long, long, long) constructor
        return new Vector3L().set(
            by * cz - bz * cy,
            bz * cx - bx * cz,
            bx * cy - by * cx
        );
    }
}
