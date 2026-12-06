package com.recursive_pineapple.matter_manipulator.common.building.movers;

import java.util.Iterator;
import java.util.Map;
import java.util.function.Consumer;

import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.world.World;

import net.minecraftforge.common.util.ForgeDirection;

import appeng.api.implementations.tiles.ISegmentedInventory;
import appeng.api.networking.IGridHost;
import appeng.api.parts.IFacadeContainer;
import appeng.api.parts.IFacadePart;
import appeng.api.parts.IPart;
import appeng.api.parts.IPartHost;
import appeng.api.util.DimensionalCoord;
import appeng.items.parts.ItemFacade;
import appeng.me.cluster.implementations.CraftingCPUCluster;
import appeng.tile.AEBaseTile;
import appeng.tile.crafting.TileCraftingTile;
import appeng.tile.networking.TileWirelessBase;

import com.gtnewhorizon.gtnhlib.chat.customcomponents.ChatComponentItemName;
import com.gtnewhorizon.gtnhlib.util.CoordinatePacker;
import com.recursive_pineapple.matter_manipulator.common.building.AEPartData;
import com.recursive_pineapple.matter_manipulator.common.building.InventoryAnalysis;
import com.recursive_pineapple.matter_manipulator.common.building.PortableItemStack;
import com.recursive_pineapple.matter_manipulator.common.building.providers.IItemProvider;
import com.recursive_pineapple.matter_manipulator.common.items.manipulator.Transform;
import com.recursive_pineapple.matter_manipulator.common.utils.MMUtils;

import it.unimi.dsi.fastutil.longs.Long2LongMap;
import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongIterator;
import it.unimi.dsi.fastutil.longs.LongList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;

public class AEBlockMover extends StandardBlockMover {

    public static final AEBlockMover INSTANCE = new AEBlockMover();

    private static final Object CRAFTING_CORE_TAGS_KEY = new Object();
    private static final Object SNAPSHOTTED_CLUSTER_TILES_KEY = new Object();
    private static final Object WIRELESS_TRACKER_KEY = new Object();

    @Override
    public boolean canMove(World world, int x, int y, int z) {
        return world.getTileEntity(x, y, z) instanceof AEBaseTile;
    }

    @Override
    public StandardBlock snapshot(MoveApplyContext ctx, World world, int x, int y, int z) {
        TileEntity te = world.getTileEntity(x, y, z);
        if (te instanceof TileCraftingTile tileCrafting) {
            snapshotCraftingCluster(ctx, tileCrafting);
        }

        StandardBlock aeBlock = super.snapshot(ctx, world, x, y, z);

        if (!(te instanceof AEBaseTile tile)) return aeBlock;

        if (tile instanceof TileWirelessBase wireless) {
            getWirelessTracker(ctx)
                .onSnapshot(CoordinatePacker.pack(x, y, z), getWirelessPartnerPositions(wireless));

            for (DimensionalCoord link : wireless.getConnectedCoords()) {
                if (ctx.isPendingForMove(link.x, link.y, link.z)) continue;
                if (
                    link.getDimension() != world.provider.dimensionId ||
                        !world.blockExists(link.x, link.y, link.z)
                ) {
                    continue;
                }
                if (world.getTileEntity(link.x, link.y, link.z) instanceof TileWirelessBase partner) {
                    partner.unlink(wireless);
                }
            }
        }

        return aeBlock;
    }

    @Override
    public void place(MoveApplyContext ctx, World world, int x, int y, int z, StandardBlock aeBlock) {
        NBTTagCompound tag = aeBlock.tileData();
        if (tag == null) {
            super.place(ctx, world, x, y, z, aeBlock);
            return;
        }

        long oldPos = CoordinatePacker.pack(tag.getInteger("x"), tag.getInteger("y"), tag.getInteger("z"));

        if (tag.hasKey("connectedTargets")) {
            tag.removeTag("connectedTargets");
        }
        if (isSnapshottedClusterTile(ctx, oldPos)) {
            tag.setBoolean("core", false);
        }

        super.place(ctx, world, x, y, z, aeBlock);

        if (!(world.getTileEntity(x, y, z) instanceof AEBaseTile tile)) return;

        if (ctx.getConfig().transform != null) {
            transform(ctx, ctx.getConfig().transform, tile);
        }

        long newPos = CoordinatePacker.pack(x, y, z);

        if (tile instanceof TileCraftingTile newCore) {
            restoreCraftingCore(ctx, newCore, oldPos);
        }

        if (tile instanceof TileWirelessBase newWireless) {
            getWirelessTracker(ctx).onPlaced(
                oldPos,
                newPos,
                ctx::isPendingForMove,
                (sx, sy, sz, px, py, pz) -> {
                    if (world.getTileEntity(px, py, pz) instanceof TileWirelessBase partner) {
                        newWireless.addLinkedTarget(partner.getLocation());
                        partner.addLinkedTarget(newWireless.getLocation());
                    }
                }
            );
        }

        tile.markForUpdate();

        if (tile instanceof IPartHost partHost) {
            partHost.partChanged();
        }
    }

    /** Adopted from {@link com.recursive_pineapple.matter_manipulator.common.building.AEAnalysisResult} */
    protected void transform(MoveApplyContext ctx, Transform transform, AEBaseTile tile) {
        ForgeDirection up = MMUtils.nullIfUnknown(tile.getUp());
        ForgeDirection forward = MMUtils.nullIfUnknown(tile.getForward());

        if (up != null && forward != null) {
            up = transform.apply(up);
            forward = transform.apply(forward);

            tile.setOrientation(forward, up);
        }

        if (tile instanceof IPartHost partHost) {
            IFacadeContainer facadeContainer = partHost.getFacadeContainer();

            AEPartData[] aeParts = new AEPartData[ForgeDirection.VALID_DIRECTIONS.length];
            ForgeDirection[] aePartsDir = new ForgeDirection[ForgeDirection.VALID_DIRECTIONS.length];
            PortableItemStack[] aeFacades = new PortableItemStack[ForgeDirection.VALID_DIRECTIONS.length];
            ForgeDirection[] aeFacadesDir = new ForgeDirection[ForgeDirection.VALID_DIRECTIONS.length];

            for (ForgeDirection dir : ForgeDirection.VALID_DIRECTIONS) {
                IPart part = partHost.getPart(dir);

                if (part != null) {
                    ForgeDirection newDir = transform.apply(dir);

                    aePartsDir[dir.ordinal()] = newDir;
                    aeParts[newDir.ordinal()] = new AEPartData(part);

                    if (dir != newDir) {
                        partHost.removePart(dir, true);
                    }
                }
            }

            for (ForgeDirection dir : ForgeDirection.VALID_DIRECTIONS) {
                IFacadePart facadePart = facadeContainer.getFacade(dir);

                if (facadePart != null) {
                    ForgeDirection newDir = transform.apply(dir);

                    aeFacadesDir[dir.ordinal()] = newDir;
                    aeFacades[newDir.ordinal()] = PortableItemStack.withNBT(facadePart.getItemStack());

                    if (dir != newDir) {
                        facadeContainer.removeFacade(partHost, dir);
                    }
                }
            }

            for (ForgeDirection dir : ForgeDirection.VALID_DIRECTIONS) {
                if (aePartsDir[dir.ordinal()] == dir) continue;

                AEPartData data = aeParts[dir.ordinal()];
                ItemStack partStack = data != null ? data.mPart.toStack() : null;

                if (partStack == null) continue;

                if (!partHost.canAddPart(partStack, dir)) {
                    refundUpgrades(ctx, data.mAEUpgrades);
                    refundPatterns(ctx, data.mAEPatterns);
                    ctx.givePlayerItems(partStack);
                    ctx.error(
                        new ChatComponentTranslation(
                            "mm.info.error.invalid_location",
                            new ChatComponentTranslation(MMUtils.getDirectionUnlocalizedName(dir, true)),
                            new ChatComponentItemName(partStack)
                        )
                    );
                    continue;
                }

                if (partHost.addPart(partStack, dir, ctx.getRealPlayer()) == null) {
                    refundUpgrades(ctx, data.mAEUpgrades);
                    refundPatterns(ctx, data.mAEPatterns);
                    ctx.givePlayerItems(partStack);
                    continue;
                }

                IPart part = partHost.getPart(dir);

                if (part instanceof ISegmentedInventory inv) {
                    // Apply upgrades and patterns

                    if (data.mAEUpgrades != null) {
                        IInventory upgrades = inv.getInventoryByName("upgrades");

                        if (upgrades != null) {
                            for (int i = 0; i < upgrades.getSizeInventory(); i++) {
                                upgrades.setInventorySlotContents(i, null);
                            }

                            for (int i = 0; i < data.mAEUpgrades.length; i++) {
                                if (i >= upgrades.getSizeInventory()) break;

                                PortableItemStack ps = data.mAEUpgrades[i];
                                upgrades.setInventorySlotContents(i, ps.toStack());
                            }
                        } else {
                            refundUpgrades(ctx, data.mAEUpgrades);
                        }

                        data.mAEUpgrades = null;
                    }

                    if (data.mAEPatterns != null) {
                        IInventory patterns = inv.getInventoryByName("patterns");

                        if (patterns != null) {
                            for (int i = 0; i < patterns.getSizeInventory(); i++) {
                                patterns.setInventorySlotContents(i, null);
                            }

                            for (int i = 0; i < data.mAEPatterns.mItems.length; i++) {
                                if (i >= patterns.getSizeInventory()) break;

                                IItemProvider provider = data.mAEPatterns.mItems[i];
                                if (provider == null) continue;

                                ItemStack stack = provider.getStack(ctx, false);
                                patterns.setInventorySlotContents(i, stack);
                            }
                        } else {
                            refundPatterns(ctx, data.mAEPatterns);
                        }

                        data.mAEPatterns = null;
                    }
                }

                data.updatePart(ctx, partHost, dir);
            }

            for (ForgeDirection dir : ForgeDirection.VALID_DIRECTIONS) {
                if (aeFacadesDir[dir.ordinal()] == dir) continue;

                facadeContainer.removeFacade(partHost, dir);

                PortableItemStack facade = aeFacades[dir.ordinal()];

                if (facade == null) continue;

                if (!(facade.getItem() instanceof ItemFacade itemFacade)) continue;

                IFacadePart facadePart = itemFacade.createPartFromItemStack(facade.toStack(), dir);

                if (facadePart == null) continue;

                if (!facadeContainer.addFacade(facadePart)) {
                    ctx.givePlayerItems(facade.toStack());
                }
            }
        }
    }

    private void refundUpgrades(MoveApplyContext ctx, PortableItemStack[] upgrades) {
        if (upgrades == null) return;

        for (PortableItemStack ps : upgrades) {
            ctx.givePlayerItems(ps.toStack());
        }
    }

    private void refundPatterns(MoveApplyContext ctx, InventoryAnalysis patterns) {
        if (patterns == null) return;

        for (IItemProvider provider : patterns.mItems) {
            if (provider == null) continue;

            ItemStack stack = provider.getStack(ctx, false);
            ctx.givePlayerItems(stack);
        }
    }

    public static void updateCraftingClusters(Map<Object, Object> states) {
        applyCraftingClusterUpdates(
            states,
            (world, x, y, z) -> {
                if (world == null) return null;
                TileEntity te = world.getTileEntity(x, y, z);
                return te instanceof TileCraftingTile core ? core : null;
            }
        );
    }

    private static WirelessLinkTracker getWirelessTracker(MoveApplyContext ctx) {
        return (WirelessLinkTracker) ctx.getMoverState()
            .computeIfAbsent(WIRELESS_TRACKER_KEY, k -> new WirelessLinkTracker());
    }

    private static LongList getWirelessPartnerPositions(TileWirelessBase wireless) {
        LongList positions = new LongArrayList();
        World world = wireless.getWorldObj();
        for (DimensionalCoord link : wireless.getConnectedCoords()) {
            if (world != null && link.getDimension() != world.provider.dimensionId) continue;
            positions.add(CoordinatePacker.pack(link.x, link.y, link.z));
        }
        return positions;
    }

    private static void snapshotCraftingCluster(MoveApplyContext ctx, TileCraftingTile tileCrafting) {
        if (ctx == null || tileCrafting == null) return;
        if (
            isSnapshottedClusterTile(
                ctx,
                CoordinatePacker.pack(tileCrafting.xCoord, tileCrafting.yCoord, tileCrafting.zCoord)
            )
        ) { return; }
        if (!(tileCrafting.getCluster() instanceof CraftingCPUCluster cpu)) return;

        LongList memberPositions = new LongArrayList();
        TileCraftingTile core = null;

        for (Iterator<IGridHost> it = cpu.getTiles(); it.hasNext();) {
            IGridHost host = it.next();
            if (host instanceof TileCraftingTile member) {
                memberPositions.add(CoordinatePacker.pack(member.xCoord, member.yCoord, member.zCoord));
                if (core == null && member.isCoreBlock()) {
                    core = member;
                }
            }
        }

        if (core == null || !ctx.isInSourceRegion(core.xCoord, core.yCoord, core.zCoord)) return;

        long oldCorePos = CoordinatePacker.pack(core.xCoord, core.yCoord, core.zCoord);
        snapshotCraftingCoreState(
            ctx.getMoverState(),
            oldCorePos,
            memberPositions,
            core.getWorldObj(),
            core::writeToNBT_TileCraftingTile,
            () -> {
                cpu.getInventory().resetStatus();
                cpu.cancel();
            }
        );
    }

    private static void snapshotCraftingCoreState(
        Map<Object, Object> moverState,
        long oldCorePos,
        LongList memberPositions,
        World world,
        Consumer<NBTTagCompound> writeNbt,
        Runnable onFirstSnapshot
    ) {
        if (moverState == null) return;

        @SuppressWarnings("unchecked")
        LongSet snapshottedTiles = (LongSet) moverState
            .computeIfAbsent(SNAPSHOTTED_CLUSTER_TILES_KEY, k -> new LongOpenHashSet());
        if (memberPositions != null) {
            snapshottedTiles.addAll(memberPositions);
        }

        @SuppressWarnings("unchecked")
        Long2ObjectMap<PendingCraftingCore> coreTags = (Long2ObjectMap<PendingCraftingCore>) moverState
            .computeIfAbsent(CRAFTING_CORE_TAGS_KEY, k -> new Long2ObjectOpenHashMap<>());

        if (!coreTags.containsKey(oldCorePos)) {
            NBTTagCompound coreTag = new NBTTagCompound();
            writeNbt.accept(coreTag);

            coreTags.put(oldCorePos, new PendingCraftingCore(world, coreTag));
            onFirstSnapshot.run();
        }
    }

    private static boolean isSnapshottedClusterTile(MoveApplyContext ctx, long pos) {
        if (ctx == null) return false;
        Object obj = ctx.getMoverState().get(SNAPSHOTTED_CLUSTER_TILES_KEY);
        return obj instanceof LongSet tiles && tiles.contains(pos);
    }

    private static void restoreCraftingCore(MoveApplyContext ctx, TileCraftingTile newTile, long oldPos) {
        if (ctx == null || newTile == null) return;
        restoreCraftingCoreState(ctx.getMoverState(), newTile, oldPos);
    }

    private static void restoreCraftingCoreState(Map<Object, Object> moverState, Object newTile, long oldPos) {
        if (moverState == null || newTile == null) return;

        Object obj = moverState.get(CRAFTING_CORE_TAGS_KEY);
        if (!(obj instanceof Long2ObjectMap<?>)) return;

        @SuppressWarnings("unchecked")
        Long2ObjectMap<PendingCraftingCore> coreTags = (Long2ObjectMap<PendingCraftingCore>) obj;
        PendingCraftingCore pending = coreTags.remove(oldPos);
        if (pending != null) {
            moverState.put(newTile, pending.tag);
        }
    }

    private static void applyCraftingClusterUpdates(
        Map<Object, Object> states,
        CraftingCoreLookup coreLookup
    ) {
        if (states == null) return;

        Iterator<Object> iterator = states.keySet().iterator();

        while (iterator.hasNext()) {
            Object key = iterator.next();
            if (!(key instanceof TileCraftingTile craftingTile)) continue;

            NBTTagCompound state = (NBTTagCompound) states.get(key);
            restoreCraftingCoreCluster(craftingTile, state);

            iterator.remove();
        }

        states.remove(SNAPSHOTTED_CLUSTER_TILES_KEY);
        Object remainingObj = states.remove(CRAFTING_CORE_TAGS_KEY);
        if (remainingObj instanceof Long2ObjectMap<?>) {
            @SuppressWarnings("unchecked")
            Long2ObjectMap<PendingCraftingCore> remaining = (Long2ObjectMap<PendingCraftingCore>) remainingObj;
            for (Long2ObjectMap.Entry<PendingCraftingCore> entry : remaining.long2ObjectEntrySet()) {
                PendingCraftingCore pending = entry.getValue();
                if (pending == null) continue;

                long oldCorePos = entry.getLongKey();
                TileCraftingTile unmovedCore = coreLookup.find(
                    pending.world,
                    CoordinatePacker.unpackX(oldCorePos),
                    CoordinatePacker.unpackY(oldCorePos),
                    CoordinatePacker.unpackZ(oldCorePos)
                );
                restoreCraftingCoreCluster(unmovedCore, pending.tag);
            }
        }
    }

    private static void restoreCraftingCoreCluster(TileCraftingTile core, NBTTagCompound state) {
        if (core == null || state == null) return;
        core.disconnect(true);
        core.readFromNBT_TileCraftingTile(state);
        if (core.getProxy().isReady()) {
            core.updateMultiBlock();
        }
    }

    @FunctionalInterface
    private interface CraftingCoreLookup {

        TileCraftingTile find(World world, int x, int y, int z);
    }

    public static final class PendingCraftingCore {

        public final World world;
        public final NBTTagCompound tag;

        PendingCraftingCore(World world, NBTTagCompound tag) {
            this.world = world;
            this.tag = tag;
        }
    }

    /**
     * Tracks AE2 wireless connector coordinates across snapshot/place calls so links are restored
     * regardless of block move order, including overlapping moves and external partners.
     */
    public static class WirelessLinkTracker {

        @FunctionalInterface
        public interface LinkPairCallback {

            void linkPair(int selfX, int selfY, int selfZ, int partnerX, int partnerY, int partnerZ);
        }

        @FunctionalInterface
        public interface PendingMovePredicate {

            boolean isPending(int x, int y, int z);
        }

        private final Long2LongMap placedWireless = new Long2LongOpenHashMap();
        private final Long2ObjectMap<LongSet> knownPartners = new Long2ObjectOpenHashMap<>();
        private final LongSet movedOldPositions = new LongOpenHashSet();

        public void onSnapshot(long oldPos, LongList partnerPositions) {
            movedOldPositions.add(oldPos);
            if (partnerPositions == null || partnerPositions.isEmpty()) return;

            LongSet selfPartners = knownPartners.computeIfAbsent(oldPos, k -> new LongOpenHashSet());
            for (int i = 0; i < partnerPositions.size(); i++) {
                long oldPartnerPos = partnerPositions.getLong(i);
                selfPartners.add(oldPartnerPos);
                knownPartners.computeIfAbsent(oldPartnerPos, k -> new LongOpenHashSet()).add(oldPos);
            }
        }

        public void onPlaced(
            long oldPos,
            long newPos,
            PendingMovePredicate isPending,
            LinkPairCallback linkPair
        ) {
            placedWireless.put(oldPos, newPos);

            LongSet partners = knownPartners.remove(oldPos);
            if (partners == null) return;

            int newSelfX = CoordinatePacker.unpackX(newPos);
            int newSelfY = CoordinatePacker.unpackY(newPos);
            int newSelfZ = CoordinatePacker.unpackZ(newPos);

            for (LongIterator it = partners.iterator(); it.hasNext();) {
                long oldPartnerPos = it.nextLong();
                final long targetPartnerPos;
                if (placedWireless.containsKey(oldPartnerPos)) {
                    targetPartnerPos = placedWireless.get(oldPartnerPos);
                } else if (
                    !movedOldPositions.contains(oldPartnerPos) && (isPending == null || !isPending.isPending(
                        CoordinatePacker.unpackX(oldPartnerPos),
                        CoordinatePacker.unpackY(oldPartnerPos),
                        CoordinatePacker.unpackZ(oldPartnerPos)
                    ))
                ) {
                    targetPartnerPos = oldPartnerPos;
                } else {
                    continue;
                }

                removeReversePartner(oldPartnerPos, oldPos);

                int partnerX = CoordinatePacker.unpackX(targetPartnerPos);
                int partnerY = CoordinatePacker.unpackY(targetPartnerPos);
                int partnerZ = CoordinatePacker.unpackZ(targetPartnerPos);
                linkPair.linkPair(newSelfX, newSelfY, newSelfZ, partnerX, partnerY, partnerZ);
            }
        }

        private void removeReversePartner(long partnerPos, long selfPos) {
            LongSet partnerSet = knownPartners.get(partnerPos);
            if (partnerSet != null) {
                partnerSet.remove(selfPos);
                if (partnerSet.isEmpty()) {
                    knownPartners.remove(partnerPos);
                }
            }
        }
    }
}
