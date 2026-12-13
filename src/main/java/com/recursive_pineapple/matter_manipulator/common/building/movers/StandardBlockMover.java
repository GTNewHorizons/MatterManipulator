package com.recursive_pineapple.matter_manipulator.common.building.movers;

import net.minecraft.block.Block;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;

public class StandardBlockMover implements BlockMover<StandardBlock> {

    public static final StandardBlockMover INSTANCE = new StandardBlockMover();

    @Override
    public boolean canMove(World world, int x, int y, int z) {
        return true;
    }

    @Override
    public StandardBlock snapshot(MoveApplyContext ctx, World world, int x, int y, int z) {
        Block block = world.getBlock(x, y, z);
        int meta = world.getBlockMetadata(x, y, z);
        NBTTagCompound tag = null;

        TileEntity te = world.getTileEntity(x, y, z);

        if (te != null) {
            tag = new NBTTagCompound();
            te.writeToNBT(tag);
        }

        return new StandardBlock(block, meta, tag);
    }

    @Override
    public void place(MoveApplyContext ctx, World world, int x, int y, int z, StandardBlock standardBlock) {
        world.setBlock(x, y, z, standardBlock.block(), standardBlock.meta(), 2);

        if (standardBlock.tileData() != null) {
            NBTTagCompound tag = standardBlock.tileData();
            tag.setInteger("x", x);
            tag.setInteger("y", y);
            tag.setInteger("z", z);

            TileEntity te = TileEntity.createAndLoadEntity(tag);

            if (te != null) {
                te.xCoord = x;
                te.yCoord = y;
                te.zCoord = z;
                te.validate();

                world.setTileEntity(x, y, z, te);
            }
        }

        world.notifyBlocksOfNeighborChange(x, y, z, standardBlock.block());
    }

}
