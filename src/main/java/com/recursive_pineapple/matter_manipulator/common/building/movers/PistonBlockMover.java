package com.recursive_pineapple.matter_manipulator.common.building.movers;

import net.minecraft.block.Block;
import net.minecraft.block.BlockPistonBase;
import net.minecraft.tileentity.TileEntityPiston;
import net.minecraft.util.Facing;
import net.minecraft.world.World;

public class PistonBlockMover extends StandardBlockMover {

    public static final PistonBlockMover INSTANCE = new PistonBlockMover();

    @Override
    public boolean canMove(World world, int x, int y, int z) {
        return world.getBlock(x, y, z) instanceof BlockPistonBase;
    }

    @Override
    public StandardBlock snapshot(MoveApplyContext ctx, World world, int x, int y, int z) {
        Block block = world.getBlock(x, y, z);
        int meta = world.getBlockMetadata(x, y, z);

        if (BlockPistonBase.isExtended(meta)) {
            meta &= ~8;

            int side = BlockPistonBase.getPistonOrientation(meta);

            // Retract the piston immediately (without doing sticky retraction)
            if (
                world.getTileEntity(
                    x + Facing.offsetsXForSide[side],
                    y + Facing.offsetsYForSide[side],
                    z + Facing.offsetsZForSide[side]
                ) instanceof TileEntityPiston piston
            ) {
                piston.clearPistonTileEntity();
            }
        }

        return new StandardBlock(block, meta, null);
    }
}
