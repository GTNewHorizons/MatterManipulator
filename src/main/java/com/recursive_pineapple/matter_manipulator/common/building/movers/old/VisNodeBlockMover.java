package com.recursive_pineapple.matter_manipulator.common.building.movers.old;

import net.minecraft.world.World;

import com.recursive_pineapple.matter_manipulator.common.building.PendingMove;

import thaumcraft.api.visnet.TileVisNode;

/**
 * Vis relays and other vis nodes keep their links to the vis network only in memory.
 */
public class VisNodeBlockMover extends StandardBlockMover {

    public static final VisNodeBlockMover INSTANCE = new VisNodeBlockMover();

    @Override
    public boolean canMove(World world, int x, int y, int z) {
        return world.getTileEntity(x, y, z) instanceof TileVisNode;
    }

    @Override
    public StandardBlock remove(PendingMove pendingMove, World world, int x, int y, int z) {
        if (world.getTileEntity(x, y, z) instanceof TileVisNode node) node.removeThisNode();

        return super.remove(pendingMove, world, x, y, z);
    }

    @Override
    public void place(PendingMove pendingMove, World world, int x, int y, int z, StandardBlock standardBlock) {
        super.place(pendingMove, world, x, y, z, standardBlock);

        if (!(world.getTileEntity(x, y, z) instanceof TileVisNode node)) return;

        node.nodeRefresh = true;
        world.markBlockForUpdate(x, y, z);
    }
}
