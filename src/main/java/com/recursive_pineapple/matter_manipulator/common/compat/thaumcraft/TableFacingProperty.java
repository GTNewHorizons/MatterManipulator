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
        if (!(obj instanceof TileTable table)) return false;
        int meta = table.getBlockMetadata();
        return meta <= 9;
    }

    @Override
    public ForgeDirection getValue(World world, int x, int y, int z) {
        int meta = world.getBlockMetadata(x, y, z);
        if (meta <= 1) return meta == 1 ? ForgeDirection.EAST : ForgeDirection.NORTH;
        if (meta <= 5) return ForgeDirection.getOrientation(meta);
        if (meta <= 9) return ForgeDirection.getOrientation(meta - 4);
        return ForgeDirection.UNKNOWN;
    }

    @Override
    public void setValue(World world, int x, int y, int z, ForgeDirection value) {
        if (value == null || value.offsetY != 0 || value == ForgeDirection.UNKNOWN) return;
        int meta = world.getBlockMetadata(x, y, z);
        if (meta <= 1) {
            boolean alongX = value == ForgeDirection.EAST || value == ForgeDirection.WEST;
            world.setBlockMetadataWithNotify(x, y, z, alongX ? 1 : 0, 2);
        } else if (meta <= 5) {
            world.setBlockMetadataWithNotify(x, y, z, value.ordinal(), 2);
        } else if (meta <= 9) {
            world.setBlockMetadataWithNotify(x, y, z, value.ordinal() + 4, 2);
        }
    }
}
