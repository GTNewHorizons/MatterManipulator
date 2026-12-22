package com.recursive_pineapple.matter_manipulator.common.compat.thaumcraft;

import net.minecraft.world.World;

import net.minecraftforge.common.util.ForgeDirection;

import com.recursive_pineapple.matter_manipulator.common.compat.DirectionBlockProperty.AbstractDirectionBlockProperty;

import thaumcraft.common.tiles.TileTable;

public class TableFacingProperty extends AbstractDirectionBlockProperty {

    public TableFacingProperty() {
        super("facing");
    }

    @Override
    public boolean appliesTo(Object obj) {
        return obj instanceof TileTable table && table.getBlockMetadata() <= 1;
    }

    @Override
    public ForgeDirection getValue(World world, int x, int y, int z) {
        return world.getBlockMetadata(x, y, z) == 1 ? ForgeDirection.EAST : ForgeDirection.NORTH;
    }

    @Override
    public void setValue(World world, int x, int y, int z, ForgeDirection value) {
        boolean alongX = value == ForgeDirection.EAST || value == ForgeDirection.WEST;

        world.setBlockMetadataWithNotify(x, y, z, alongX ? 1 : 0, 2);
    }
}
