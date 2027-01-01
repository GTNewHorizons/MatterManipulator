package com.recursive_pineapple.matter_manipulator.common.items.manipulator;

import java.util.List;

import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;

import com.recursive_pineapple.matter_manipulator.common.items.manipulator.MMConfig.VoxelAABB;

import org.joml.Vector3i;

import lombok.EqualsAndHashCode;

@EqualsAndHashCode
public class Exclusion {

    public Vector3i a;
    public Vector3i b;
    public boolean include;

    public Exclusion() {}

    public Exclusion(Vector3i a, Vector3i b, boolean include) {
        this.a = new Vector3i(a);
        this.b = new Vector3i(b);
        this.include = include;
    }

    public boolean contains(int x, int y, int z) {
        return x >= Math.min(a.x, b.x) &&
            x <= Math.max(a.x, b.x) &&
            y >= Math.min(a.y, b.y) &&
            y <= Math.max(a.y, b.y) &&
            z >= Math.min(a.z, b.z) &&
            z <= Math.max(a.z, b.z);
    }

    public boolean covers(Exclusion other) {
        return contains(other.a.x, other.a.y, other.a.z) &&
            contains(other.b.x, other.b.y, other.b.z);
    }

    public VoxelAABB getBox() {
        return new VoxelAABB(a, b);
    }

    public static boolean isCovered(List<Exclusion> exclusions, int index) {
        List<Exclusion> newerOnes = exclusions.subList(index + 1, exclusions.size());

        return newerOnes.stream().anyMatch(newer -> newer.covers(exclusions.get(index)));
    }

    public static int findNearestOnLine(List<Exclusion> exclusions, Vec3 start, Vec3 end) {
        int found = -1;
        double shortestDistance = Double.POSITIVE_INFINITY;

        for (int i = 0; i < exclusions.size(); i++) {
            if (isCovered(exclusions, i)) continue;

            // traced from end to start, because the line leaves a nearer or an inner area first
            MovingObjectPosition exit = exclusions.get(i).getBox().toBoundingBox().calculateIntercept(end, start);

            if (exit == null) continue;

            double distance = start.squareDistanceTo(exit.hitVec);

            if (distance <= shortestDistance) {
                shortestDistance = distance;
                found = i;
            }
        }

        return found;
    }
}
