package com.recursive_pineapple.matter_manipulator.client.rendering;

import java.util.Comparator;

import com.gtnewhorizon.gtnhlib.client.renderer.cel.model.quad.ModelQuadView;

import org.joml.Vector3d;

/**
 * Sorts QuadViews according to their distance from the player.
 * It's mostly copied from the vanilla comparator.
 * This can certainly be improved, but it works well enough so I haven't.
 */
public class QuadViewComparator implements Comparator<ModelQuadView> {

    private double pX, pY, pZ;

    public void setOrigin(double x, double y, double z) {
        pX = x;
        pY = y;
        pZ = z;
    }

    @Override
    public int compare(ModelQuadView q1, ModelQuadView q2) {
        Vector3d avg1 = new Vector3d();
        Vector3d avg2 = new Vector3d();

        for (int i = 0; i < 4; i++) {
            avg1.x += q1.getX(i) + pX;
            avg1.y += q1.getY(i) + pY;
            avg1.z += q1.getZ(i) + pZ;
            avg2.x += q2.getX(i) + pX;
            avg2.y += q2.getY(i) + pY;
            avg2.z += q2.getZ(i) + pZ;
        }

        avg1.mul(0.25f);
        avg2.mul(0.25f);

        // The centre of a box side is always either a block corner or its center.
        // Without rounding to that, float errors would
        // make sides with the same centre swap places while the player moves
        avg1.mul(2).round().div(2);
        avg2.mul(2).round().div(2);

        return Double.compare(avg2.distanceSquared(pX, pY, pZ), avg1.distanceSquared(pX, pY, pZ));
    }
}
