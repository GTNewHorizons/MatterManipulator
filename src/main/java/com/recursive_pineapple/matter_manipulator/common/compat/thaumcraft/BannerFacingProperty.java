package com.recursive_pineapple.matter_manipulator.common.compat.thaumcraft;

import net.minecraft.world.World;

import net.minecraftforge.common.util.ForgeDirection;

import com.recursive_pineapple.matter_manipulator.common.compat.DirectionBlockProperty.AbstractDirectionBlockProperty;

import thaumcraft.common.tiles.TileBanner;

public class BannerFacingProperty extends AbstractDirectionBlockProperty {

    private static final ForgeDirection[] WALL = {
        ForgeDirection.SOUTH, ForgeDirection.WEST, ForgeDirection.NORTH, ForgeDirection.EAST
    };

    public BannerFacingProperty() {
        super("facing");
    }

    @Override
    public ForgeDirection getValue(World world, int x, int y, int z) {
        if (!(world.getTileEntity(x, y, z) instanceof TileBanner banner)) return ForgeDirection.UNKNOWN;

        return banner.getWall() ? WALL[(banner.getFacing() / 4) & 3] : ForgeDirection.UP;
    }

    @Override
    public void setValue(World world, int x, int y, int z, ForgeDirection value) {
        if (!(world.getTileEntity(x, y, z) instanceof TileBanner banner)) return;

        int wall = -1;

        for (int i = 0; i < WALL.length; i++) {
            if (WALL[i] == value) wall = i;
        }

        banner.setWall(wall != -1);
        if (wall != -1) banner.setFacing((byte) (wall * 4));

        world.markBlockForUpdate(x, y, z);
    }
}
