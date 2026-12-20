package com.recursive_pineapple.matter_manipulator.common.utils.voxels;

import org.joml.Vector2i;
import org.joml.Vector3L;
import org.joml.Vector3i;

class Tetrahedron {

    final boolean flat;
    private final Vector3i a;
    // one per face, opposite A, B, C and D: a block's weight is 0 on the face and positive inside
    private final Vector3L[] inwardNormals = new Vector3L[4];
    private final long[] weightsAtA = new long[4];
    private final double[] weightPerBlock = new double[4];

    Tetrahedron(Vector3i a, Vector3i b, Vector3i c, Vector3i d) {
        this.a = a;
        Vector3L normalB = FlatFace.getNormal(a, c, d);
        long volume = (b.x - a.x) * normalB.x +
            (b.y - a.y) * normalB.y +
            (b.z - a.z) * normalB.z;
        long sign = Long.signum(volume);
        flat = sign == 0;

        inwardNormals[0] = FlatFace.getNormal(b, c, d).mul(-sign);
        inwardNormals[1] = normalB.mul(sign);
        inwardNormals[2] = FlatFace.getNormal(a, d, b).mul(sign);
        inwardNormals[3] = FlatFace.getNormal(a, b, c).mul(sign);
        weightsAtA[0] = sign * volume;

        // spotless:off
        for (int face = 0; face < 4; face++) {
            Vector3L normal = inwardNormals[face];
            weightPerBlock[face] = Math.sqrt(
                (double) normal.x * normal.x +
                (double) normal.y * normal.y +
                (double) normal.z * normal.z
            );
        }
        // spotless:on
    }

    /** The first and last z, within minZ to maxZ, of the blocks at x, y that are at least {@code depth} blocks inside. */
    Vector2i getRow(int x, int y, int minZ, int maxZ, int depth) {
        long first = minZ;
        long last = maxZ;

        for (int face = 0; face < 4; face++) {
            Vector3L normal = inwardNormals[face];
            long weightAtZ0 = weightsAtA[face] + (x - a.x) * normal.x + (y - a.y) * normal.y - a.z * normal.z;
            long weight = weightAtZ0 - (long) (depth * weightPerBlock[face]);

            if (normal.z > 0) {
                first = Math.max(first, -Math.floorDiv(weight, normal.z));
            } else if (normal.z < 0) {
                last = Math.min(last, Math.floorDiv(weight, -normal.z));
            } else if (weight < 0) {
                last = first - 1;
            }
        }

        // an empty row's ends can lie anywhere, even beyond int
        return first <= last ? new Vector2i((int) first, (int) last) : new Vector2i(minZ, minZ - 1);
    }
}
