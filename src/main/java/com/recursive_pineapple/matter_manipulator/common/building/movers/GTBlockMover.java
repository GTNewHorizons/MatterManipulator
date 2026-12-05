package com.recursive_pineapple.matter_manipulator.common.building.movers;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;

import gregtech.api.interfaces.metatileentity.IMetaTileEntity;
import gregtech.api.interfaces.tileentity.IGregTechTileEntity;
import gregtech.api.interfaces.tileentity.IIC2Enet;
import gregtech.api.metatileentity.BaseMetaTileEntity;
import gregtech.common.tileentities.machines.MTEHatchCraftingInputME;
import gregtech.common.tileentities.machines.MTEHatchCraftingInputSlave;

import com.recursive_pineapple.matter_manipulator.mixin.interfaces.CommonBaseMetaTileEntityExt;

import tectech.thing.metaTileEntity.pipe.MTEPipeData;
import tectech.thing.metaTileEntity.pipe.MTEPipeLaser;

public class GTBlockMover implements BlockMover<GTBlock> {

    public static final GTBlockMover INSTANCE = new GTBlockMover();

    @Override
    public boolean canMove(World world, int x, int y, int z) {
        return world.getTileEntity(x, y, z) instanceof IGregTechTileEntity;
    }

    @Override
    public GTBlock snapshot(MoveApplyContext ctx, World world, int x, int y, int z) {
        List<MTEHatchCraftingInputSlave> proxies = getProxies(world.getTileEntity(x, y, z));

        Block block = world.getBlock(x, y, z);
        int meta = world.getBlockMetadata(x, y, z);

        TileEntity te = world.getTileEntity(x, y, z);
        IGregTechTileEntity igte = (IGregTechTileEntity) te;

        NBTTagCompound tag = new NBTTagCompound();
        te.writeToNBT(tag);

        GTBlock gtBlock = new GTBlock(block, meta, igte, igte.getMetaTileEntity(), tag);

        if (!proxies.isEmpty() && ctx != null) {
            ctx.getMoverState().put(gtBlock, proxies);
        }

        return gtBlock;
    }

    @Override
    public void place(MoveApplyContext ctx, World world, int x, int y, int z, GTBlock gtBlock) {
        world.setBlock(x, y, z, gtBlock.block(), gtBlock.meta(), 3);

        IGregTechTileEntity igte = gtBlock.igte();
        IMetaTileEntity imte = gtBlock.mte();

        if (imte == null) return;

        imte.setBaseMetaTileEntity(igte);

        if (igte instanceof TileEntity te) {
            if (igte instanceof CommonBaseMetaTileEntityExt ext) ext.mm$keepMTEOnLoad();
            te.readFromNBT(gtBlock.tag());

            te.xCoord = x;
            te.yCoord = y;
            te.zCoord = z;
            te.validate();

            world.setTileEntity(x, y, z, te);
        }

        if (igte instanceof BaseMetaTileEntity bmte) {
            bmte.setCableUpdateDelay(100);
        }

        if (imte instanceof MTEPipeLaser laserPipe) {
            laserPipe.updateNeighboringNetworks();
        }

        if (imte instanceof MTEPipeData dataPipe) {
            dataPipe.updateNeighboringNetworks();
        }

        if (imte instanceof MTEHatchCraftingInputSlave proxy) {
            linkToSavedMaster(proxy, gtBlock);
        }

        if (igte instanceof IIC2Enet enet) {
            enet.doEnetUpdate();
        }

        @SuppressWarnings("unchecked")
        List<MTEHatchCraftingInputSlave> proxies = (List<MTEHatchCraftingInputSlave>) ctx.getMoverState().remove(gtBlock);

        if (proxies != null) {
            for (MTEHatchCraftingInputSlave proxy : proxies) {
                IGregTechTileEntity proxyTE = proxy.getBaseMetaTileEntity();

                if (proxyTE == null || proxyTE.isDead()) continue;

                if (proxy.trySetMasterFromCoord(x, y, z) != null) {
                    proxyTE.markDirty();
                }
            }
        }
    }

    /**
     * The proxies that are linked to a buffer. They are relinked once the buffer has been placed, which also covers
     * proxies inside the moved area: one that was moved before the buffer has linked itself again from its new spot
     * (see linkToSavedMaster), one that is moved after it takes the new position along, and one that can't be moved
     * stays linked.
     */
    private static List<MTEHatchCraftingInputSlave> getProxies(TileEntity te) {
        if (!(te instanceof IGregTechTileEntity igte)) return new ArrayList<>();
        if (!(igte.getMetaTileEntity() instanceof MTEHatchCraftingInputME buffer)) return new ArrayList<>();

        // copy: relinking a proxy removes it from the old buffer's list
        return new ArrayList<>(buffer.getProxyHatches());
    }

    /**
     * A moved proxy links to its buffer at its saved position right away instead of on its next 100 tick retry, so a
     * buffer that is moved later in this move still takes it along. If the buffer doesn't get moved, it stays linked.
     */
    private static void linkToSavedMaster(MTEHatchCraftingInputSlave proxy, GTBlock gtBlock) {
        IMetaTileEntity imte = gtBlock.mte();
        if (!(imte instanceof MTEHatchCraftingInputSlave slave)) return;
        if (slave.getBaseMetaTileEntity() == null) return;

        MTEHatchCraftingInputME master = slave.getMaster();
        if (master == null || master.getBaseMetaTileEntity() == null) return;

        proxy.trySetMasterFromCoord(master.getTileEntity().xCoord, master.getTileEntity().yCoord, master.getTileEntity().zCoord);
    }
}
