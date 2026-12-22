package com.recursive_pineapple.matter_manipulator.common.building.movers.old;

import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

import com.recursive_pineapple.matter_manipulator.common.building.PendingMove;

import thaumcraft.common.config.ConfigBlocks;
import thaumcraft.common.tiles.TileArcaneFurnace;

public class ArcaneFurnaceBlockMover extends StructurePartBlockMover {

    public static final ArcaneFurnaceBlockMover INSTANCE = new ArcaneFurnaceBlockMover();

    @Override
    public boolean canMove(World world, int x, int y, int z) {
        return world.getBlock(x, y, z) == ConfigBlocks.blockArcaneFurnace;
    }

    @Override
    public StandardBlock remove(PendingMove pendingMove, World world, int x, int y, int z) {
        for (int dx = -1; dx <= 1; dx++) {
            for (int dy = -1; dy <= 1; dy++) {
                for (int dz = -1; dz <= 1; dz++) {
                    if (world.getTileEntity(x + dx, y + dy, z + dz) instanceof TileArcaneFurnace core) {
                        emptyCore(pendingMove, core);
                    }
                }
            }
        }

        return super.remove(pendingMove, world, x, y, z);
    }

    private static void emptyCore(PendingMove pendingMove, TileArcaneFurnace core) {
        for (int slot = 0; slot < core.getSizeInventory(); slot++) {
            ItemStack stack = core.getStackInSlot(slot);

            if (stack == null) continue;

            core.setInventorySlotContents(slot, null);
            pendingMove.givePlayerItems(stack);
        }
    }
}
