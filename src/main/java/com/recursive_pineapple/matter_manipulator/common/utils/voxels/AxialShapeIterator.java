package com.recursive_pineapple.matter_manipulator.common.utils.voxels;

import java.util.List;

import net.minecraftforge.common.util.ForgeDirection;

import com.gtnewhorizon.gtnhlib.util.CoordinatePacker;
import com.recursive_pineapple.matter_manipulator.common.items.manipulator.MMConfig;
import com.recursive_pineapple.matter_manipulator.common.items.manipulator.MMState.Shape;

import org.joml.Vector3i;

public class AxialShapeIterator extends ShapeIterator {

    protected final VoxelFilter shape;
    protected final VoxelFilter deepInside;
    protected final int capAxis;
    protected final boolean tipPositive;

    public AxialShapeIterator(MMConfig config) {
        Vector3i a = config.coordA.toVec();
        Vector3i b = config.coordB.toVec();
        Vector3i farCorner = AxialShapeFilters.getShapeFarCorner(a, b, config.coordC.toVec());
        int shapeAxis = AxialShapeFilters.getShapeAxis(a, b);
        int sides = config.shapeSides;
        int quarterTurns = config.shapeRotation;

        capAxis = config.shape == Shape.CONE ? shapeAxis : -1;
        tipPositive = farCorner.get(shapeAxis) >= a.get(shapeAxis);
        shape = makeFilter(config, shapeAxis, a, farCorner, 0);
        deepInside = makeFilter(config, shapeAxis, a, farCorner, 1);

        /*
         * TODO (minor)
         * Queue the edges in rowsToDraw too, they take up to 20 ms on a 1000x256x1000 pyramid with 64 sides
         */
        if (config.shape == Shape.PYRAMID) addPyramidEdges(shapeAxis, sides, quarterTurns, a, farCorner);
        if (config.shape == Shape.POLYGON_TUBE) addPolygonTubeEdges(shapeAxis, sides, quarterTurns, a, farCorner);
        findEdgeBlocksOutsideShape();
        startScan(a, farCorner);
    }

    private VoxelFilter makeFilter(MMConfig config, int shapeAxis, Vector3i a, Vector3i farCorner, int inset) {
        int sides = config.shapeSides;
        int quarterTurns = config.shapeRotation;

        return switch (config.shape) {
            case CONE -> AxialShapeFilters.makeConeFilter(shapeAxis, tipPositive, a, farCorner, inset);
            case PYRAMID -> AxialShapeFilters.makePyramidFilter(shapeAxis, tipPositive, sides, quarterTurns, a, farCorner, inset);
            case TORUS -> AxialShapeFilters.makeTorusFilter(shapeAxis, a, farCorner, inset);
            case POLYGON_TUBE -> AxialShapeFilters.makePolygonTubeFilter(shapeAxis, sides, quarterTurns, a, farCorner, inset);
            default -> throw new IllegalArgumentException("Not an axial shape: " + config.shape);
        };
    }

    private void addPyramidEdges(int shapeAxis, int sides, int quarterTurns, Vector3i baseCorner, Vector3i farCorner) {
        addPolygonEdges(AxialShapeFilters.getPolygonCorners(shapeAxis, sides, quarterTurns, baseCorner, farCorner));

        AxialBox box = new AxialBox(shapeAxis, baseCorner, farCorner);
        RegularPolygon base = new RegularPolygon(sides, quarterTurns);
        // steps of less than a block sideways, so the edges of a flat pyramid have no gaps
        int stepsPerLayer = 1 + Math.max(box.width, box.depth) / box.height;
        int steps = stepsPerLayer * box.height;

        for (int corner = 0; corner < base.cornerX.length; corner++) {
            Vector3i block = null;

            for (int step = 0; step < steps; step++) {
                double scale = 1 - (double) step / steps;
                int layer = step / stepsPerLayer;
                int alongAxis = baseCorner.get(shapeAxis) + (tipPositive ? layer : -layer);

                // just under half a block inwards: the outermost block whose centre is not past the corner
                block = AxialShapeFilters.getPolygonCorner(box, base, corner, scale, 0.499, alongAxis);
                boolean isInside = getOrder(block) == 3;
                if (isInside) block = AxialShapeFilters.getPolygonCorner(box, base, corner, scale, 0, alongAxis);
                edgeBlocks.add(pack(block));
            }

            corners.add(block);
        }
    }

    private void addPolygonTubeEdges(int shapeAxis, int sides, int quarterTurns, Vector3i baseCorner, Vector3i farCorner) {
        List<Vector3i> bottom = AxialShapeFilters.getPolygonCorners(shapeAxis, sides, quarterTurns, baseCorner, farCorner);
        List<Vector3i> top = AxialShapeFilters.getPolygonCorners(shapeAxis, sides, quarterTurns, farCorner, baseCorner);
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
    protected boolean isFoundByScan(int x, int y, int z) {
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

            boolean facesBase = alongAxis != 0 && (alongAxis > 0) != tipPositive;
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
