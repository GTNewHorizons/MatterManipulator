package com.recursive_pineapple.matter_manipulator.common.utils.voxels;

import java.util.ArrayList;
import java.util.List;

import com.recursive_pineapple.matter_manipulator.common.items.manipulator.MMState;

import org.joml.Vector3i;

/** A filter with an {@code inset} of 1 only keeps blocks whose 6 neighbours are all in the shape. */
public final class AxialShapeFilters {

    private static final double ROUNDING_MARGIN = 1e-9;

    private AxialShapeFilters() {}

    public static VoxelFilter makeConeFilter(int axis, boolean tipPositive, Vector3i corner, Vector3i oppositeCorner, int inset) {
        AxialBox box = new AxialBox(axis, corner, oppositeCorner);
        double baseRadius = 1 - inset * Math.max(box.blockSize, box.shrinkPerLayer);

        // an even base has its axis between blocks: the exact tip lies a bit higher, so the last layer still reaches them
        double middleAcrossWidth = AxialBox.centre(box.width / 2, box.width);
        double middleAcrossDepth = AxialBox.centre(box.depth / 2, box.depth);
        double middleBlockDistance = Math.hypot(middleAcrossWidth, middleAcrossDepth) + ROUNDING_MARGIN;
        double tipHeight = Math.max(box.height, (box.height - 1) / (1 - middleBlockDistance));

        return box.makeFilter(tipPositive, inset, (acrossWidth, acrossDepth, layer) -> {
            double distanceFromAxis = Math.sqrt(Math.pow(acrossWidth, 2) + Math.pow(acrossDepth, 2));
            double radiusAtLayer = baseRadius - layer / tipHeight;
            return distanceFromAxis <= radiusAtLayer;
        });
    }

    public static VoxelFilter makePyramidFilter(
        int axis,
        boolean tipPositive,
        int sides,
        int quarterTurns,
        Vector3i corner,
        Vector3i oppositeCorner,
        int inset
    ) {
        AxialBox box = new AxialBox(axis, corner, oppositeCorner);
        RegularPolygon base = new RegularPolygon(sides, quarterTurns);
        double baseScale = 1 - inset * Math.max(box.blockSize / base.sideMiddleDistance, box.shrinkPerLayer);

        return box.makeFilter(tipPositive, inset, (acrossWidth, acrossDepth, layer) -> {
            double scaleAtLayer = baseScale - (double) layer / box.height;
            return base.contains(acrossWidth, acrossDepth, scaleAtLayer);
        });
    }

    public static VoxelFilter makeTorusFilter(int axis, Vector3i corner, Vector3i oppositeCorner, int inset) {
        AxialBox box = new AxialBox(axis, corner, oppositeCorner);
        double tubeRadius = Math.min(0.5, (double) box.height / Math.min(box.width, box.depth));
        double ringRadius = 1 - tubeRadius;
        double tubeScale = 1 - inset * box.blockSize / tubeRadius;

        return box.makeFilter(true, inset, (acrossWidth, acrossDepth, layer) -> {
            double distanceFromAxis = Math.sqrt(Math.pow(acrossWidth, 2) + Math.pow(acrossDepth, 2));
            double fromRing = (distanceFromAxis - ringRadius) / tubeRadius;
            double fromMiddle = AxialBox.centre(layer, box.height);
            return tubeScale > 0 && Math.pow(fromRing, 2) + Math.pow(fromMiddle, 2) <= tubeScale * tubeScale;
        });
    }

    public static VoxelFilter makePolygonTubeFilter(int axis, int sides, int quarterTurns, Vector3i corner, Vector3i oppositeCorner, int inset) {
        AxialBox box = new AxialBox(axis, corner, oppositeCorner);
        RegularPolygon crossSection = new RegularPolygon(sides, quarterTurns);
        double scale = 1 - inset * box.blockSize / crossSection.sideMiddleDistance;

        return box.makeFilter(true, inset, (acrossWidth, acrossDepth, layer) -> crossSection.contains(acrossWidth, acrossDepth, scale));
    }

    public static List<Vector3i> getPolygonCorners(int axis, int sides, int quarterTurns, Vector3i layerCorner, Vector3i oppositeCorner) {
        AxialBox box = new AxialBox(axis, layerCorner, oppositeCorner);
        RegularPolygon polygon = new RegularPolygon(sides, quarterTurns);
        List<Vector3i> corners = new ArrayList<>();

        for (int corner = 0; corner < polygon.cornerX.length; corner++) {
            corners.add(getPolygonCorner(box, polygon, corner, 1, 0, layerCorner.get(axis)));
        }

        return corners;
    }

    static Vector3i getPolygonCorner(AxialBox box, RegularPolygon polygon, int corner, double scale, double blocksInwards, int alongAxis) {
        double x = moveInwards(polygon.cornerX[corner] * scale, blocksInwards * (polygon.right - polygon.left) / box.width);
        double y = moveInwards(polygon.cornerY[corner] * scale, blocksInwards * (polygon.top - polygon.bottom) / box.depth);

        return box.getBlock(polygon.getAcrossWidth(x), polygon.getAcrossDepth(y), alongAxis);
    }

    // stops just short of the centre: with an even size it lies between two blocks, and each corner must keep to its side
    private static double moveInwards(double position, double distance) {
        double fromCentre = Math.abs(position);
        return Math.copySign(Math.max(fromCentre - distance, fromCentre * 0.01), position);
    }

    public static Vector3i getShapeFarCorner(Vector3i a, Vector3i b, Vector3i heightPoint) {
        Vector3i base = MMState.pinToPlanes(a, b);
        Vector3i height = MMState.pinToLine(a, base, heightPoint).sub(a);

        return base.add(height);
    }

    public static int getShapeAxis(Vector3i a, Vector3i b) {
        return MMState.pinToPlanes(a, b).sub(a).minComponent();
    }
}
