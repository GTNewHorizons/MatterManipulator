package com.recursive_pineapple.matter_manipulator.common.utils.voxels;

import java.util.List;

import net.minecraftforge.common.util.ForgeDirection;

import com.gtnewhorizon.gtnhlib.util.CoordinatePacker;
import com.recursive_pineapple.matter_manipulator.common.items.manipulator.MMState.Shape;

import org.joml.Vector3i;

public class AxialShapeIterator extends ShapeIterator {

    protected final VoxelFilter shape;
    protected final VoxelFilter deepInside;
    protected final int capAxis;
    private final AxialBox box;

    public AxialShapeIterator(Shape type, Vector3i a, Vector3i b, Vector3i c, int sides, int quarterTurns) {
        Vector3i oppositeCorner = AxialShapeFilters.getOppositeCorner(a, b, c);
        int shapeAxis = AxialShapeFilters.getShapeAxis(a, b);

        capAxis = type == Shape.CONE ? shapeAxis : -1;
        box = new AxialBox(shapeAxis, a, oppositeCorner);
        shape = makeFilter(type, shapeAxis, sides, quarterTurns, a, oppositeCorner, 0);
        deepInside = makeFilter(type, shapeAxis, sides, quarterTurns, a, oppositeCorner, 1);

        /*
         * TODO (minor)
         * Queue the edges in rowsToDraw too, they take up to 20 ms on a 1000x256x1000 pyramid with 64 sides
         */
        if (type == Shape.PYRAMID) addPyramidEdges(shapeAxis, sides, quarterTurns, a, oppositeCorner);
        if (type == Shape.POLYGON_TUBE) addPolygonTubeEdges(shapeAxis, sides, quarterTurns, a, oppositeCorner);
        findEdgeBlocksOutsideShape();
        startScan(a, oppositeCorner);
    }

    private static VoxelFilter makeFilter(Shape type, int shapeAxis, int sides, int quarterTurns, Vector3i baseCorner, Vector3i oppositeCorner, int inset) {
        return switch (type) {
            case CONE -> AxialShapeFilters.makeConeFilter(shapeAxis, baseCorner, oppositeCorner, inset);
            case PYRAMID -> AxialShapeFilters.makePyramidFilter(shapeAxis, sides, quarterTurns, baseCorner, oppositeCorner, inset);
            case TORUS -> AxialShapeFilters.makeTorusFilter(shapeAxis, baseCorner, oppositeCorner, inset);
            case POLYGON_TUBE -> AxialShapeFilters.makePolygonTubeFilter(shapeAxis, sides, quarterTurns, baseCorner, oppositeCorner, inset);
            default -> throw new IllegalArgumentException("Not an axial shape: " + type);
        };
    }

    private void addPyramidEdges(int shapeAxis, int sides, int quarterTurns, Vector3i baseCorner, Vector3i oppositeCorner) {
        addPolygonEdges(AxialShapeFilters.getPolygonCorners(shapeAxis, sides, quarterTurns, baseCorner, oppositeCorner));

        RegularPolygon base = new RegularPolygon(sides, quarterTurns);
        // steps of less than a block sideways, so the edges of a flat pyramid have no gaps
        int stepsPerLayer = 1 + Math.max(box.width, box.depth) / box.height;
        int steps = stepsPerLayer * box.height;

        for (int corner = 0; corner < base.cornerX.length; corner++) {
            Vector3i block = null;

            for (int step = 0; step < steps; step++) {
                double scale = 1 - (double) step / steps;
                int layer = step / stepsPerLayer;
                int alongAxis = baseCorner.get(shapeAxis) + (box.isUpsideDown ? -layer : layer);

                // just under half a block inwards: the outermost block whose centre is not past the corner
                block = AxialShapeFilters.getPolygonCorner(box, base, corner, scale, 0.499, alongAxis);
                boolean isInside = getOrder(block) == 3;
                if (isInside) block = AxialShapeFilters.getPolygonCorner(box, base, corner, scale, 0, alongAxis);
                edgeBlocks.add(pack(block));
            }

            corners.add(block);
        }
    }

    private void addPolygonTubeEdges(int shapeAxis, int sides, int quarterTurns, Vector3i baseCorner, Vector3i oppositeCorner) {
        List<Vector3i> bottom = AxialShapeFilters.getPolygonCorners(shapeAxis, sides, quarterTurns, baseCorner, oppositeCorner);
        List<Vector3i> top = AxialShapeFilters.getPolygonCorners(shapeAxis, sides, quarterTurns, oppositeCorner, baseCorner);
        addPolygonEdges(bottom);
        addPolygonEdges(top);

        for (int corner = 0; corner < bottom.size(); corner++) {
            addLine(bottom.get(corner), top.get(corner));
        }
    }

    private void addPolygonEdges(List<Vector3i> polygonCorners) {
        Vector3i previous = polygonCorners.get(polygonCorners.size() - 1);

        for (Vector3i corner : polygonCorners) {
            addLine(previous, corner);
            previous = corner;
        }
    }

    private void findEdgeBlocksOutsideShape() {
        for (long packed : edgeBlocks) {
            Vector3i block = new Vector3i(CoordinatePacker.unpackX(packed), CoordinatePacker.unpackY(packed), CoordinatePacker.unpackZ(packed));
            if (!shape.keep(block.x, block.y, block.z)) drawnBlocks.add(packed);
        }
    }

    @Override
    protected boolean isInsideAndNotDrawn(int x, int y, int z) {
        return shape.keep(x, y, z);
    }

    @Override
    public int getOrder(Vector3i voxel) {
        if (deepInside.keep(voxel.x, voxel.y, voxel.z)) return 3;

        boolean sideMissing = false;
        boolean axialMissing = false;

        for (ForgeDirection dir : ForgeDirection.VALID_DIRECTIONS) {
            if (shape.keep(voxel.x + dir.offsetX, voxel.y + dir.offsetY, voxel.z + dir.offsetZ)) continue;

            int alongAxis = switch (capAxis) {
                case 0 -> dir.offsetX;
                case 1 -> dir.offsetY;
                case 2 -> dir.offsetZ;
                default -> 0;
            };

            boolean facesBase = box.isUpsideDown ? alongAxis > 0 : alongAxis < 0;
            // a step facing the tip is part of the cone's slope, so it counts as a side
            if (facesBase) {
                axialMissing = true;
            } else {
                sideMissing = true;
            }
        }

        if (!sideMissing && !axialMissing) return 3;
        if (isEdge(voxel.x, voxel.y, voxel.z)) return corners.contains(voxel) ? 0 : 1;

        return sideMissing ? 2 : 1;
    }
}
