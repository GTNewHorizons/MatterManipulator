package com.recursive_pineapple.matter_manipulator.common.utils.voxels;

import com.recursive_pineapple.matter_manipulator.common.items.manipulator.MMConfig.VoxelAABB;

import org.joml.Vector3i;

class AxialBox {

    interface CrossSection {

        /** The width and depth positions go from -1 to 1, layer 0 is the base. */
        boolean keep(double acrossWidth, double acrossDepth, int layer);
    }

    final Vector3i min;
    final Vector3i max;
    final int axis;
    final int widthAxis;
    final int depthAxis;
    final int width;
    final int depth;
    final int height;
    final double blockSize;
    final double shrinkPerLayer;

    AxialBox(int axis, Vector3i corner, Vector3i oppositeCorner) {
        this.axis = axis;
        VoxelAABB bounds = new VoxelAABB(corner, oppositeCorner);
        // cached: VoxelAABB.min() and max() allocate on every call
        min = bounds.min();
        max = bounds.max();
        widthAxis = axis == 0 ? 1 : 0;
        depthAxis = axis == 2 ? 1 : 2;

        Vector3i size = bounds.size();
        width = size.get(widthAxis);
        depth = size.get(depthAxis);
        height = size.get(axis);
        // slightly more than one block of the -1 to 1 range, so rounding can't make an inset too small
        blockSize = 2.0 / Math.min(width, depth) + 1e-9;
        shrinkPerLayer = 1.0 / height + 1e-9;
    }

    VoxelFilter makeFilter(boolean tipPositive, int inset, CrossSection crossSection) {
        Vector3i first = new Vector3i(min).add(inset, inset, inset);
        Vector3i last = new Vector3i(max).sub(inset, inset, inset);

        return (x, y, z) -> {
            if (x < first.x || y < first.y || z < first.z || x > last.x || y > last.y || z > last.z) return false;

            Vector3i offset = new Vector3i(x, y, z).sub(min);
            double acrossWidth = centre(offset.get(widthAxis), width);
            double acrossDepth = centre(offset.get(depthAxis), depth);
            int layer = tipPositive ? offset.get(axis) : height - 1 - offset.get(axis);

            return crossSection.keep(acrossWidth, acrossDepth, layer);
        };
    }

    Vector3i getBlock(double acrossWidth, double acrossDepth, int alongAxis) {
        Vector3i block = new Vector3i();
        block.setComponent(widthAxis, min.get(widthAxis) + getOffset(acrossWidth, width));
        block.setComponent(depthAxis, min.get(depthAxis) + getOffset(acrossDepth, depth));
        block.setComponent(axis, alongAxis);
        return block;
    }

    static double centre(int offset, int size) {
        double halfSize = size / 2.0;
        double blockCentre = offset + 0.5;
        return (blockCentre - halfSize) / halfSize;
    }

    static int getOffset(double across, int size) {
        double position = (across + 1) / 2 * size;
        // on the border of two blocks, take the one nearer the middle instead of whichever rounding picks
        double towardsMiddle = across > 1e-9 ? -1e-9 : 1e-9;
        int offset = (int) Math.floor(position + towardsMiddle);
        return Math.max(0, Math.min(size - 1, offset));
    }
}
