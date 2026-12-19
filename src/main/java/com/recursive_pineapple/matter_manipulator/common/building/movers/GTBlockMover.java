package com.recursive_pineapple.matter_manipulator.common.building.movers;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.world.World;

import net.minecraftforge.common.util.ForgeDirection;

import gregtech.api.covers.CoverRegistry;
import gregtech.api.enums.GTValues;
import gregtech.api.interfaces.metatileentity.IConnectable;
import gregtech.api.interfaces.metatileentity.IMetaTileEntity;
import gregtech.api.interfaces.tileentity.IGregTechTileEntity;
import gregtech.api.interfaces.tileentity.IIC2Enet;
import gregtech.api.metatileentity.BaseMetaTileEntity;
import gregtech.api.metatileentity.CoverableTileEntity;
import gregtech.api.metatileentity.implementations.MTEBasicMachine;
import gregtech.api.metatileentity.implementations.MTEEnhancedMultiBlockBase;
import gregtech.api.metatileentity.implementations.MTEFluidPipe;
import gregtech.api.metatileentity.implementations.MTEHatchMaintenance;
import gregtech.common.covers.Cover;
import gregtech.common.tileentities.machines.MTEHatchCraftingInputME;
import gregtech.common.tileentities.machines.MTEHatchCraftingInputSlave;

import com.gtnewhorizon.gtnhlib.util.CoordinatePacker;
import com.gtnewhorizon.structurelib.alignment.IAlignment;
import com.gtnewhorizon.structurelib.alignment.IAlignmentProvider;
import com.gtnewhorizon.structurelib.alignment.enumerable.ExtendedFacing;
import com.gtnewhorizon.structurelib.alignment.enumerable.Flip;
import com.recursive_pineapple.matter_manipulator.common.items.manipulator.Transform;
import com.recursive_pineapple.matter_manipulator.common.utils.MMUtils;

import gtnhlanth.common.beamline.MTEBeamlinePipe;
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
                getTracker(ctx).onMasterSnapshot(CoordinatePacker.pack(x, y, z), getProxyPositions(buffer));
            } else if (imte instanceof MTEHatchCraftingInputSlave) {
                getTracker(ctx).onProxySnapshot(CoordinatePacker.pack(x, y, z));
            }

            if (ctx.getConfig().transform != null) {
                transformNBT(ctx, ctx.getConfig().transform, igte, igte.getMetaTileEntity(), gtBlock.tileData());
            }
        }

        return gtBlock;
    }

    @Override
    public void place(MoveApplyContext ctx, World world, int x, int y, int z, StandardBlock gtBlock) {
        NBTTagCompound tag = gtBlock.tileData();
        if (tag == null) {
            super.place(ctx, world, x, y, z, gtBlock);
            return;
        }
        long oldPos = CoordinatePacker.pack(tag.getInteger("x"), tag.getInteger("y"), tag.getInteger("z"));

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

        if (imte instanceof MTEHatchCraftingInputME) {
            long newPos = CoordinatePacker.pack(x, y, z);
            getTracker(ctx).onMasterPlaced(
                oldPos,
                newPos,
                ctx::isPendingForMove,
                (px, py, pz, mx, my, mz) -> linkProxy(world, px, py, pz, mx, my, mz)
            );
        } else if (imte instanceof MTEHatchCraftingInputSlave proxy && tag.hasKey("master")) {
            NBTTagCompound masterTag = tag.getCompoundTag("master");
            int mx = masterTag.getInteger("x");
            int my = masterTag.getInteger("y");
            int mz = masterTag.getInteger("z");

            getTracker(ctx).onProxyPlaced(
                CoordinatePacker.pack(x, y, z),
                CoordinatePacker.pack(mx, my, mz),
                (px, py, pz, masterX, masterY, masterZ) -> linkProxy(world, px, py, pz, masterX, masterY, masterZ)
            );
        }
    }

    private static CraftingInputLinkTracker getTracker(MoveApplyContext ctx) {
        return (CraftingInputLinkTracker) ctx.getMoverState()
            .computeIfAbsent(
                LINK_TRACKER_KEY,
                k -> new CraftingInputLinkTracker()
            );
    }

    protected void transformNBT(MoveApplyContext ctx, Transform transform, IGregTechTileEntity igte, IMetaTileEntity imte, NBTTagCompound nbt) {
        ForgeDirection mMainFacing = null;
        ForgeDirection mFacing = null;
        ExtendedFacing extendedFacing = null;

        if (imte instanceof MTEBasicMachine bm) {
            mMainFacing = bm.mMainFacing;
        }

        if (imte instanceof IAlignmentProvider provider) {
            IAlignment alignment = provider.getAlignment();
            if (alignment != null) {
                extendedFacing = alignment.getExtendedFacing();
            }
        } else {
            mFacing = MMUtils.nullIfUnknown(igte.getFrontFacing());
        }

        if (imte instanceof MTEBasicMachine bm && mMainFacing != null) {
            mMainFacing = transform.apply(mMainFacing);

            if (mMainFacing == ForgeDirection.DOWN || mMainFacing == ForgeDirection.UP) return;

            nbt.setInteger("mMainFacing", mMainFacing.ordinal());
        }

        if (imte instanceof IAlignmentProvider provider) {
            IAlignment alignment = provider.getAlignment();
            if (alignment != null && extendedFacing != null) {
                extendedFacing = transform.apply(extendedFacing);

                // maintenance hatches can be rotated but not flipped
                if (!alignment.isNewExtendedFacingValid(extendedFacing)) {
                    extendedFacing = ExtendedFacing.of(extendedFacing.getDirection(), extendedFacing.getRotation(), Flip.NONE);
                }

                if (alignment.isNewExtendedFacingValid(extendedFacing)) {
                    nbt.setShort("mFacing", (short) extendedFacing.getDirection().ordinal());

                    if (imte instanceof MTEHatchMaintenance) {
                        nbt.setByte("mRotation", (byte) extendedFacing.getRotation().getIndex());
                    }

                    if (imte instanceof MTEEnhancedMultiBlockBase<?>) {
                        nbt.setByte("eRotation", (byte) extendedFacing.getRotation().getIndex());
                        nbt.setByte("eFlip", (byte) extendedFacing.getFlip().getIndex());
                    }
                } else {
                    ctx.error(
                        new ChatComponentTranslation(
                            "mm.info.error.could_not_set_direction_to",
                            new ChatComponentTranslation(MMUtils.getFacingUnlocalizedName(extendedFacing))
                        )
                    );
                    return;
                }
            }
        } else if (mFacing != null) {
            mFacing = transform.apply(mFacing);

            if (imte instanceof MTEBasicMachine ? mFacing == mMainFacing : !igte.isValidFacing(mFacing)) return;

            nbt.setShort("mFacing", (short) mFacing.ordinal());
        }

        // check for connections
        if (imte instanceof IConnectable connectable && shouldMutateConnections(connectable)) {
            byte mConnections = 0;

            for (ForgeDirection dir : ForgeDirection.VALID_DIRECTIONS) {
                if (connectable.isConnectedAtSide(dir)) {
                    mConnections |= dir.flag;
                }
            }

            mConnections = transform.applyBits(mConnections);
            mConnections = (byte) (mConnections | nbt.getByte("mConnections") & ~0x3f);

            nbt.setByte("mConnections", mConnections);
        }

        if (imte instanceof MTEFluidPipe fluidPipe) {
            byte mDisableInput = transform.applyBits(fluidPipe.mDisableInput);
            nbt.setByte("mDisableInput", mDisableInput);
        }

        if (igte instanceof CoverableTileEntity coverable) {
            NBTTagList coverList = new NBTTagList();
            byte[] oldRedstoneSided = nbt.getByteArray("mRedstoneSided");
            byte[] mRedstoneSided = new byte[6];
            byte mStrongRedstone = transform.applyBits(coverable.getStrongRedstone());

            for (ForgeDirection side : ForgeDirection.VALID_DIRECTIONS) {
                ForgeDirection newSide = transform.apply(side);

                mRedstoneSided[newSide.ordinal()] = oldRedstoneSided[side.ordinal()];

                Cover cover = coverable.getCoverAtSide(side);
                if (!cover.isValid()) continue;

                NBTTagCompound coverNbt = new NBTTagCompound();
                coverNbt.setByte("s", (byte) newSide.ordinal());
                CoverRegistry.writeCoverToNbt(cover, coverNbt);

                coverList.appendTag(coverNbt);
            }

            nbt.setTag(GTValues.NBT.COVERS, coverList);
            nbt.setByte("mStrongRedstone", mStrongRedstone);
            nbt.setByteArray("mRedstoneSided", mRedstoneSided);
        }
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

    private boolean shouldMutateConnections(IConnectable conn) {
        if (conn instanceof MTEPipeLaser) return false;
        if (conn instanceof MTEPipeData) return false;
        if (conn instanceof MTEBeamlinePipe) return false;

        return true;
    }
}
