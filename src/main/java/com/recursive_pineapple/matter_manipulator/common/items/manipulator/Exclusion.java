package com.recursive_pineapple.matter_manipulator.common.items.manipulator;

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
}
