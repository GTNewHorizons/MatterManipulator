package com.recursive_pineapple.matter_manipulator.common.building.movers;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;

import net.minecraftforge.fluids.FluidStack;

import gregtech.api.interfaces.metatileentity.IMetaTileEntity;
import gregtech.api.interfaces.tileentity.IGregTechTileEntity;
import gregtech.api.interfaces.tileentity.IIC2Enet;
import gregtech.api.metatileentity.BaseMetaTileEntity;
import gregtech.api.util.GTUtility;
import gregtech.common.tileentities.machines.MTEHatchCraftingInputME;
import gregtech.common.tileentities.machines.MTEHatchCraftingInputSlave;

import com.gtnewhorizon.gtnhlib.util.CoordinatePacker;

import it.unimi.dsi.fastutil.longs.Long2LongMap;
import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import tectech.thing.metaTileEntity.pipe.MTEPipeData;
import tectech.thing.metaTileEntity.pipe.MTEPipeLaser;

public class GTBlockMover extends StandardBlockMover {

    public static final GTBlockMover INSTANCE = new GTBlockMover();
    private static final Object LINK_TRACKER_KEY = new Object();

    @Override
    public boolean canMove(World world, int x, int y, int z) {
        return world.getTileEntity(x, y, z) instanceof IGregTechTileEntity;
    }

    @Override
    public StandardBlock snapshot(MoveApplyContext ctx, World world, int x, int y, int z) {
        StandardBlock gtBlock = super.snapshot(ctx, world, x, y, z);

        if (world.getTileEntity(x, y, z) instanceof IGregTechTileEntity igte) {
            IMetaTileEntity imte = igte.getMetaTileEntity();

            if (imte instanceof MTEHatchCraftingInputME buffer) {
                if (ctx != null) {
                    getTracker(ctx).onMasterSnapshot(CoordinatePacker.pack(x, y, z), getProxyPositions(buffer));
                }

                // Snapshot always runs immediately before removal; clear buffered items/fluids so
                // onBlockDestroyed() -> refundAll(true) does not push duplicates back into AE2.
                voidCraftingInputBuffer(buffer);
            } else if (imte instanceof MTEHatchCraftingInputSlave && ctx != null) {
                getTracker(ctx).onProxySnapshot(CoordinatePacker.pack(x, y, z));
            }
        }

        return gtBlock;
    }

    @Override
    public void place(MoveApplyContext ctx, World world, int x, int y, int z, StandardBlock gtBlock) {
        super.place(ctx, world, x, y, z, gtBlock);

        TileEntity te = world.getTileEntity(x, y, z);
        if (!(te instanceof IGregTechTileEntity igte)) return;

        if (igte instanceof BaseMetaTileEntity bmte) {
            bmte.setCableUpdateDelay(100);
        }

        IMetaTileEntity imte = igte.getMetaTileEntity();

        if (imte instanceof MTEPipeLaser laserPipe) {
            laserPipe.updateNeighboringNetworks();
        }

        if (imte instanceof MTEPipeData dataPipe) {
            dataPipe.updateNeighboringNetworks();
        }

        if (igte instanceof IIC2Enet enet) {
            enet.doEnetUpdate();
        }

        NBTTagCompound tag = gtBlock.tileData();
        if (imte instanceof MTEHatchCraftingInputME && ctx != null && tag != null) {
            long oldMasterPos = CoordinatePacker.pack(tag.getInteger("x"), tag.getInteger("y"), tag.getInteger("z"));
            long newMasterPos = CoordinatePacker.pack(x, y, z);
            getTracker(ctx).onMasterPlaced(
                oldMasterPos,
                newMasterPos,
                ctx::isPendingForMove,
                (px, py, pz, mx, my, mz) -> linkProxy(world, px, py, pz, mx, my, mz)
            );
        } else if (imte instanceof MTEHatchCraftingInputSlave proxy && tag != null && tag.hasKey("master")) {
            NBTTagCompound masterTag = tag.getCompoundTag("master");
            int mx = masterTag.getInteger("x");
            int my = masterTag.getInteger("y");
            int mz = masterTag.getInteger("z");

            if (ctx != null) {
                getTracker(ctx).onProxyPlaced(
                    CoordinatePacker.pack(x, y, z),
                    CoordinatePacker.pack(mx, my, mz),
                    (px, py, pz, masterX, masterY, masterZ) -> linkProxy(world, px, py, pz, masterX, masterY, masterZ)
                );
            } else {
                proxy.trySetMasterFromCoord(mx, my, mz);
            }
        }
    }

    private static CraftingInputLinkTracker getTracker(MoveApplyContext ctx) {
        return (CraftingInputLinkTracker) ctx.getMoverState()
            .computeIfAbsent(
                LINK_TRACKER_KEY,
                k -> new CraftingInputLinkTracker()
            );
    }

    private static LongList getProxyPositions(MTEHatchCraftingInputME buffer) {
        LongList positions = new LongArrayList();
        for (MTEHatchCraftingInputSlave proxy : buffer.getProxyHatches()) {
            IGregTechTileEntity proxyTE = proxy.getBaseMetaTileEntity();
            if (proxyTE == null || proxyTE.isDead()) continue;
            positions.add(CoordinatePacker.pack(proxyTE.getXCoord(), proxyTE.getYCoord(), proxyTE.getZCoord()));
        }
        return positions;
    }

    private static void voidCraftingInputBuffer(MTEHatchCraftingInputME buffer) {
        for (var it = buffer.inventories(); it.hasNext();) {
            var slot = it.next();
            for (ItemStack item : slot.getItemInputs()) {
                item.stackSize = 0;
            }
            for (FluidStack fluid : slot.getFluidInputs()) {
                GTUtility.setFluidAmount(fluid, 0);
            }
            slot.isEmpty();
        }
    }

    private static boolean linkProxy(World world, int px, int py, int pz, int mx, int my, int mz) {
        TileEntity te = world.getTileEntity(px, py, pz);
        if (!(te instanceof IGregTechTileEntity proxyTE) || proxyTE.isDead()) return false;
        if (!(proxyTE.getMetaTileEntity() instanceof MTEHatchCraftingInputSlave proxy)) return false;

        if (proxy.trySetMasterFromCoord(mx, my, mz) != null) {
            proxyTE.markDirty();
            return true;
        }
        return false;
    }

    /**
     * Tracks Crafting Input Buffer (master) and Crafting Input Proxy (slave) coordinates across
     * snapshot/place calls so links are restored immediately regardless of block move order,
     * including overlapping moves.
     */
    public static class CraftingInputLinkTracker {

        @FunctionalInterface
        public interface LinkCallback {

            boolean link(int proxyX, int proxyY, int proxyZ, int masterX, int masterY, int masterZ);
        }

        @FunctionalInterface
        public interface PendingMovePredicate {

            boolean isPending(int x, int y, int z);
        }

        private final Long2LongMap placedMasters = new Long2LongOpenHashMap();
        private final Long2ObjectMap<LongList> waitingProxies = new Long2ObjectOpenHashMap<>();
        private final Long2ObjectMap<LongList> masterKnownProxies = new Long2ObjectOpenHashMap<>();
        private final LongSet movedProxyOldPositions = new LongOpenHashSet();

        public void onMasterSnapshot(long oldMasterPos, LongList proxyPositions) {
            if (proxyPositions != null && !proxyPositions.isEmpty()) {
                masterKnownProxies.put(oldMasterPos, new LongArrayList(proxyPositions));
            }
        }

        public void onProxySnapshot(long oldProxyPos) {
            movedProxyOldPositions.add(oldProxyPos);
        }

        public void onMasterPlaced(
            long oldMasterPos,
            long newMasterPos,
            PendingMovePredicate isPending,
            LinkCallback callback
        ) {
            placedMasters.put(oldMasterPos, newMasterPos);

            int mx = CoordinatePacker.unpackX(newMasterPos);
            int my = CoordinatePacker.unpackY(newMasterPos);
            int mz = CoordinatePacker.unpackZ(newMasterPos);

            LongList waiting = waitingProxies.remove(oldMasterPos);
            if (waiting != null) {
                for (int i = 0; i < waiting.size(); i++) {
                    long proxyPos = waiting.getLong(i);
                    callback.link(
                        CoordinatePacker.unpackX(proxyPos),
                        CoordinatePacker.unpackY(proxyPos),
                        CoordinatePacker.unpackZ(proxyPos),
                        mx,
                        my,
                        mz
                    );
                }
            }

            LongList known = masterKnownProxies.remove(oldMasterPos);
            if (known != null) {
                for (int i = 0; i < known.size(); i++) {
                    long proxyPos = known.getLong(i);
                    if (movedProxyOldPositions.contains(proxyPos)) continue;

                    int px = CoordinatePacker.unpackX(proxyPos);
                    int py = CoordinatePacker.unpackY(proxyPos);
                    int pz = CoordinatePacker.unpackZ(proxyPos);
                    if (isPending != null && isPending.isPending(px, py, pz)) continue;

                    callback.link(px, py, pz, mx, my, mz);
                }
            }
        }

        public void onProxyPlaced(long newProxyPos, long oldMasterPos, LinkCallback callback) {
            int px = CoordinatePacker.unpackX(newProxyPos);
            int py = CoordinatePacker.unpackY(newProxyPos);
            int pz = CoordinatePacker.unpackZ(newProxyPos);

            if (placedMasters.containsKey(oldMasterPos)) {
                long newMasterPos = placedMasters.get(oldMasterPos);
                callback.link(
                    px,
                    py,
                    pz,
                    CoordinatePacker.unpackX(newMasterPos),
                    CoordinatePacker.unpackY(newMasterPos),
                    CoordinatePacker.unpackZ(newMasterPos)
                );
                return;
            }

            // Try linking to the saved position right away in case the master was not moved.
            callback.link(
                px,
                py,
                pz,
                CoordinatePacker.unpackX(oldMasterPos),
                CoordinatePacker.unpackY(oldMasterPos),
                CoordinatePacker.unpackZ(oldMasterPos)
            );
            waitingProxies.computeIfAbsent(oldMasterPos, k -> new LongArrayList()).add(newProxyPos);
        }
    }
}
