package com.recursive_pineapple.matter_manipulator.common.building.movers;

import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;

import net.minecraft.block.Block;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;

import appeng.api.networking.IGridHost;
import appeng.api.parts.IPartHost;
import appeng.api.util.DimensionalCoord;
import appeng.me.cluster.implementations.CraftingCPUCluster;
import appeng.tile.AEBaseTile;
import appeng.tile.crafting.TileCraftingTile;
import appeng.tile.networking.TileWirelessBase;

public class AEBlockMover implements BlockMover<AEBlock> {

    public static final AEBlockMover INSTANCE = new AEBlockMover();

    @Override
    public boolean canMove(World world, int x, int y, int z) {
        return world.getTileEntity(x, y, z) instanceof AEBaseTile;
    }

    @Override
    public AEBlock snapshot(MoveApplyContext ctx, World world, int x, int y, int z) {
        Block block = world.getBlock(x, y, z);
        int meta = world.getBlockMetadata(x, y, z);

        TileEntity te = world.getTileEntity(x, y, z);
        AEBaseTile tile = (AEBaseTile) te;

        if (tile instanceof TileCraftingTile tileCrafting && tileCrafting.getCluster() instanceof CraftingCPUCluster cpu) {
            // Preserve the crafting cluster
            for (Iterator<IGridHost> it = cpu.getTiles(); it.hasNext();) {
                IGridHost host = it.next();
                if (host instanceof TileCraftingTile core && core.isCoreBlock()) {
                    if (!ctx.isInSourceRegion(core.xCoord, core.yCoord, core.zCoord)) break;

                    if (!ctx.getMoverState().containsKey(core)) {
                        NBTTagCompound tag = new NBTTagCompound();
                        core.writeToNBT_TileCraftingTile(tag);

                        ctx.getMoverState().put(core, tag);
                        cpu.getInventory().resetStatus();
                        cpu.cancel();
                    }

                    break;
                }
            }
        }

        if (tile instanceof TileWirelessBase wireless) {
            Set<TileWirelessBase> others = (Set<TileWirelessBase>) ctx.getMoverState().computeIfAbsent(wireless, k -> new HashSet<>());

            for (DimensionalCoord link : wireless.getConnectedCoords()) {
                if (!(world.getTileEntity(link.x, link.y, link.z) instanceof TileWirelessBase other)) continue;

                others.add(other);

                if (ctx.isPendingForMove(other.xCoord, other.yCoord, other.zCoord)) {
                    Set<TileWirelessBase> otherOthers = (Set<TileWirelessBase>) ctx.getMoverState().computeIfAbsent(other, k -> new HashSet<>());
                    otherOthers.add(wireless);
                }
            }
        }

        NBTTagCompound tag = new NBTTagCompound();
        te.writeToNBT(tag);

        return new AEBlock(block, meta, tile, tag);
    }

    @Override
    public void place(MoveApplyContext ctx, World world, int x, int y, int z, AEBlock aeBlock) {
        world.setBlock(x, y, z, aeBlock.block(), aeBlock.meta(), 3);

        DimensionalCoord oldLocation = new DimensionalCoord(aeBlock.tile());

        aeBlock.tile().readFromNBT(aeBlock.tag());
        aeBlock.tile().xCoord = x;
        aeBlock.tile().yCoord = y;
        aeBlock.tile().zCoord = z;
        aeBlock.tile().validate();

        world.setTileEntity(x, y, z, aeBlock.tile());

        if (aeBlock.tile() instanceof TileWirelessBase wireless) {
            // temporarily set the location to old one
            // so that the old location properly gets unlinked
            wireless.xCoord = oldLocation.x;
            wireless.yCoord = oldLocation.y;
            wireless.zCoord = oldLocation.z;
            wireless.setWorldObj(oldLocation.getWorld());

            wireless.unlinkAll();

            wireless.xCoord = x;
            wireless.yCoord = y;
            wireless.zCoord = z;
            wireless.setWorldObj(ctx.getWorld());

            Set<TileWirelessBase> others = (Set<TileWirelessBase>) ctx.getMoverState().remove(wireless);
            if (others != null) {
                for (TileWirelessBase other : others) {
                    // temporarily set the location to old one
                    // so that the old location properly gets unlinked
                    wireless.xCoord = oldLocation.x;
                    wireless.yCoord = oldLocation.y;
                    wireless.zCoord = oldLocation.z;
                    wireless.setWorldObj(oldLocation.getWorld());

                    other.unlink(wireless);

                    wireless.xCoord = x;
                    wireless.yCoord = y;
                    wireless.zCoord = z;
                    wireless.setWorldObj(ctx.getWorld());

                    wireless.addLinkedTarget(other.getLocation());
                    other.addLinkedTarget(wireless.getLocation());
                }
            }
        }

        aeBlock.tile().markForUpdate();

        if (aeBlock.tile() instanceof IPartHost partHost) {
            partHost.partChanged();
        }
    }

    public static void updateCraftingClusters(Map<Object, Object> states) {
        Iterator<Object> iterator = states.keySet().iterator();

        while (iterator.hasNext()) {
            Object key = iterator.next();
            if (!(key instanceof TileCraftingTile tileCrafting)) continue;

            NBTTagCompound state = (NBTTagCompound) states.get(key);
            tileCrafting.readFromNBT_TileCraftingTile(state);

            iterator.remove();
        }
    }
}
