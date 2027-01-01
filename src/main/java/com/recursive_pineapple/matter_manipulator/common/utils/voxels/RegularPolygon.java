package com.recursive_pineapple.matter_manipulator.common.utils.voxels;

/** A regular polygon with a flat side at the bottom before its quarter turns, stretched to fill the -1 to 1 square. */
class RegularPolygon {

    final double[] sideNormalX;
    final double[] sideNormalY;
    final double[] cornerX;
    final double[] cornerY;
    final double sideMiddleDistance;
    final double left;
    final double right;
    final double bottom;
    final double top;

    RegularPolygon(int sides, int quarterTurns) {
        int sideCount = Math.min(64, Math.max(3, sides));
        double halfSector = Math.PI / sideCount;
        double sector = 2 * halfSector;
        double turnAngle = -Math.PI / 2 * Math.floorMod(quarterTurns, 4);

        sideNormalX = new double[sideCount];
        sideNormalY = new double[sideCount];
        for (int side = 0; side < sideCount; side++) {
            double angle = turnAngle - Math.PI / 2 + side * sector;
            sideNormalX[side] = Math.cos(angle);
            sideNormalY[side] = Math.sin(angle);
        }
        sideMiddleDistance = Math.cos(halfSector);

        cornerX = new double[sideCount];
        cornerY = new double[sideCount];
        double left = Double.MAX_VALUE;
        double right = -Double.MAX_VALUE;
        double bottom = Double.MAX_VALUE;
        double top = -Double.MAX_VALUE;
        for (int corner = 0; corner < sideCount; corner++) {
            double angle = turnAngle - Math.PI / 2 + halfSector + corner * sector;
            cornerX[corner] = Math.cos(angle);
            cornerY[corner] = Math.sin(angle);
            left = Math.min(left, cornerX[corner]);
            right = Math.max(right, cornerX[corner]);
            bottom = Math.min(bottom, cornerY[corner]);
            top = Math.max(top, cornerY[corner]);
        }
        this.left = left;
        this.right = right;
        this.bottom = bottom;
        this.top = top;
    }

    boolean contains(double acrossWidth, double acrossDepth, double scale) {
        if (scale <= 0) return false;

        double x = left + (acrossWidth + 1) / 2 * (right - left);
        double y = bottom + (acrossDepth + 1) / 2 * (top - bottom);
        // small epsilon so blocks exactly on an edge are kept
        double limit = sideMiddleDistance * scale + 1e-9;

        boolean isInInscribedCircle = x * x + y * y <= limit * limit;
        if (isInInscribedCircle) return true;

        for (int side = 0; side < sideNormalX.length; side++) {
            if (x * sideNormalX[side] + y * sideNormalY[side] > limit) return false;
        }

        return true;
    }

    double getAcrossWidth(double x) {
        return (x - left) / (right - left) * 2 - 1;
    }

    double getAcrossDepth(double y) {
        return (y - bottom) / (top - bottom) * 2 - 1;
    }
}
