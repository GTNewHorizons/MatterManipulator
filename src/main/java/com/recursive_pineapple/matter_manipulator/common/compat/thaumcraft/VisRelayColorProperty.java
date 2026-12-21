package com.recursive_pineapple.matter_manipulator.common.compat.thaumcraft;

import net.minecraft.world.World;

import com.recursive_pineapple.matter_manipulator.common.building.CopyableProperty;
import com.recursive_pineapple.matter_manipulator.common.compat.IntegerProperty;

import thaumcraft.common.tiles.TileVisRelay;

/**
 * The primal a vis relay is attuned to with a wand
 */
public class VisRelayColorProperty implements IntegerProperty {

    @Override
    public String getName() {
        return CopyableProperty.COLOR.toString();
    }

    @Override
    public int getInt(World world, int x, int y, int z) {
        if (!(world.getTileEntity(x, y, z) instanceof TileVisRelay relay)) return -1;

        return relay.color;
    }

    @Override
    public void setInt(World world, int x, int y, int z, int value) {
        if (!(world.getTileEntity(x, y, z) instanceof TileVisRelay relay)) return;
        if (relay.color == value) return;

        relay.color = (byte) value;

        // drop the link if the color is changed
        relay.removeThisNode();

        // let it bind again
        relay.nodeRefresh = true;
        relay.markDirty();
        world.markBlockForUpdate(x, y, z);
    }
}
