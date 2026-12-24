package com.recursive_pineapple.matter_manipulator.common.utils.voxels;

import com.gtnewhorizon.gtnhlib.util.CoordinatePacker;
import com.recursive_pineapple.matter_manipulator.common.items.manipulator.MMConfig;

import org.joml.Vector2i;
import org.joml.Vector3i;

import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;

/** Lines and faces are drawn, not scanned for: the scan only finds a tetrahedron's volume. */
public class FlatFaceIterator extends ShapeIterator {

    private Tetrahedron tetrahedron;
    private final LongOpenHashSet tetrahedronShell = new LongOpenHashSet();
    private int deepStart;
    private int deepEnd;

    public FlatFaceIterator(MMConfig config) {
        Vector3i a = config.coordA.toVec();
        Vector3i b = config.coordB.toVec();
        Vector3i c = config.coordC.toVec();

        switch (config.shape) {
            case PLANE -> drawPlane(a, b, c);
            case TRIANGLE -> drawTriangle(a, b, c);
            case TETRAHEDRON -> drawTetrahedron(a, b, c, config.coordD.toVec());
            default -> throw new IllegalArgumentException("Not a shape with flat faces: " + config.shape);
        }

        drawnBlocks.addAll(edgeBlocks);
    }

    private void drawPlane(Vector3i a, Vector3i b, Vector3i c) {
        Vector3i cornerOppositeA = new Vector3i(b).add(c).sub(a);
        addLine(a, b);
        addLine(a, c);
        addLine(b, cornerOppositeA);
        addLine(c, cornerOppositeA);
        drawFlatFace(a, b, c);
    }

    private void drawTriangle(Vector3i a, Vector3i b, Vector3i c) {
        addLine(a, b);
        addLine(b, c);
        addLine(a, c);
        drawFlatFace(a, b, c);
    }

    private void drawTetrahedron(Vector3i a, Vector3i b, Vector3i c, Vector3i d) {
        LongOpenHashSet ab = addLine(a, b);
        LongOpenHashSet ac = addLine(a, c);
        LongOpenHashSet ad = addLine(a, d);
        LongOpenHashSet bc = addLine(b, c);
        LongOpenHashSet bd = addLine(b, d);
        LongOpenHashSet cd = addLine(c, d);
        tetrahedron = new Tetrahedron(a, b, c, d);

        if (tetrahedron.flat) {
            if (!isInLine(a, b, c)) {
                drawFlatFace(a, b, c);
            } else if (!isInLine(a, b, d)) {
                drawFlatFace(a, b, d);
            } else {
                drawFlatFace(a, c, d);
            }
            return;
        }

        tetrahedronShell.addAll(edgeBlocks);
        addRowsToDraw(new FlatFace(a, b, c, join(ab, bc, ac)));
        addRowsToDraw(new FlatFace(a, b, d, join(ab, bd, ad)));
        addRowsToDraw(new FlatFace(a, c, d, join(ac, cd, ad)));
        addRowsToDraw(new FlatFace(b, c, d, join(bc, cd, bd)));
        startScan(a, b, c, d);
    }

    private static LongOpenHashSet join(LongOpenHashSet... lines) {
        LongOpenHashSet joined = new LongOpenHashSet();
        for (LongOpenHashSet line : lines) {
            joined.addAll(line);
        }

        return joined;
    }

    private void drawFlatFace(Vector3i a, Vector3i b, Vector3i c) {
        if (!isInLine(a, b, c)) addRowsToDraw(new FlatFace(a, b, c, edgeBlocks));
    }

    private void addRowsToDraw(FlatFace face) {
        for (int row : face.getRows()) {
            rowsToDraw.add(() -> drawRow(face, row));
        }
    }

    private LongArrayList drawRow(FlatFace face, int row) {
        LongArrayList blocks = face.getBlocks(row);
        boolean facesCanOverlap = tetrahedron != null && !tetrahedron.flat;

        if (facesCanOverlap) {
            blocks.removeAll(tetrahedronShell);
            tetrahedronShell.addAll(blocks);
        }

        return blocks;
    }

    @Override
    protected void startRow() {
        Vector2i row = tetrahedron.getRow(x, y, min.z, max.z, 0);
        Vector2i deepRow = tetrahedron.getRow(x, y, min.z, max.z, 1);
        z = row.x;
        rowEnd = row.y;
        deepStart = deepRow.x;
        deepEnd = deepRow.y;
    }

    @Override
    protected boolean isFoundByScan(int x, int y, int z) {
        // lines and faces don't reach this deep, so skip the lookup
        boolean isDeepInside = z >= deepStart && z <= deepEnd;
        if (isDeepInside) return true;

        return !tetrahedronShell.contains(CoordinatePacker.pack(x, y, z));
    }

    @Override
    public int getOrder(Vector3i voxel) {
        if (isCurrentFromScan) return 3;
        if (!isEdge(voxel.x, voxel.y, voxel.z)) return 2;

        return corners.contains(voxel) ? 0 : 1;
    }
}
