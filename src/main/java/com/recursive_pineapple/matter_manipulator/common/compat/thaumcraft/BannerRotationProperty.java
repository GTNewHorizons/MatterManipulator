package com.recursive_pineapple.matter_manipulator.common.compat.thaumcraft;

import net.minecraft.world.World;

import com.recursive_pineapple.matter_manipulator.common.building.CopyableProperty;
import com.recursive_pineapple.matter_manipulator.common.compat.IntegerProperty;

import thaumcraft.common.tiles.TileBanner;

/**
 * Standing banner only, 16 steps like a sign
 */
public class BannerRotationProperty implements IntegerProperty {

    @Override
    public String getName() {
        return CopyableProperty.ROTATION.toString();
    }

    @Override
    public int getInt(World world, int x, int y, int z) {
        if (!(world.getTileEntity(x, y, z) instanceof TileBanner banner)) return 0;

        return Math.round(banner.getFacing() * 360f / 16f);
    }

    @Override
    public void setInt(World world, int x, int y, int z, int value) {
        if (!(world.getTileEntity(x, y, z) instanceof TileBanner banner)) return;
        if (banner.getWall()) return;

        banner.setFacing((byte) (Math.round(value * 16f / 360f) & 15));
        world.markBlockForUpdate(x, y, z);
    }
}
