package com.recursive_pineapple.matter_manipulator.common.building;

import static com.recursive_pineapple.matter_manipulator.common.utils.MMUtils.sendErrorToPlayer;
import static com.recursive_pineapple.matter_manipulator.common.utils.MMUtils.sendWarningToPlayer;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.IChatComponent;
import net.minecraft.world.World;

import com.recursive_pineapple.matter_manipulator.GlobalMMConfig.DebugConfig;
import com.recursive_pineapple.matter_manipulator.MMMod;
import com.recursive_pineapple.matter_manipulator.common.building.fsm.FSMRegionAnalyzer;
import com.recursive_pineapple.matter_manipulator.common.items.manipulator.Location;
import com.recursive_pineapple.matter_manipulator.common.items.manipulator.MMConfig;
import com.recursive_pineapple.matter_manipulator.common.items.manipulator.MMState;
import com.recursive_pineapple.matter_manipulator.common.utils.BigFluidStack;
import com.recursive_pineapple.matter_manipulator.common.utils.BigItemStack;
import com.recursive_pineapple.matter_manipulator.common.utils.FluidId;
import com.recursive_pineapple.matter_manipulator.common.utils.ItemId;
import com.recursive_pineapple.matter_manipulator.common.utils.MMUtils;

import org.joml.Vector3i;

import it.unimi.dsi.fastutil.booleans.BooleanObjectImmutablePair;
import it.unimi.dsi.fastutil.objects.Object2LongOpenHashMap;

public class BlockAnalyzer {

    private BlockAnalyzer() {}

    /**
     * Analyzes a region.
     * The returned PendingBlocks are relative to zero.
     * The calling code must add another location (for example coord C) to get the real positions.
     *
     * @Deprecated See {@link FSMRegionAnalyzer}
     */
    @Deprecated
    public static RegionAnalysis analyzeRegion(World world, Location a, Location b, boolean checkTiles) {
        return analyzeRegion(world, a, b, checkTiles, null, null, null);
    }

    /**
     * @param clipMin Optional, with clipMax: only this part of the region is looped over (world positions, inclusive)
     * @param keep Optional: only the source blocks it accepts (by world position) are read. Others are skipped.
     */
    public static RegionAnalysis analyzeRegion(
        World world,
        Location a,
        Location b,
        boolean checkTiles,
        Vector3i clipMin,
        Vector3i clipMax,
        Predicate<Vector3i> keep
    ) {
        if (a == null || b == null || world.provider.dimensionId != a.worldId || a.worldId != b.worldId) return null;

        long pre = System.nanoTime();

        RegionAnalysis analysis = new RegionAnalysis();

        Vector3i deltas = MMUtils.getRegionDeltas(a, b);
        analysis.deltas = deltas;

        analysis.blocks = new ArrayList<>();

        List<Vector3i> voxels;

        if (clipMin == null) {
            voxels = MMUtils.getBlocksInBB(a, deltas);
        } else if (clipMin.x > clipMax.x || clipMin.y > clipMax.y || clipMin.z > clipMax.z) {
            voxels = new ArrayList<>();
        } else {
            voxels = MMUtils.getBlocksInBB(new Location(a.worldId, clipMin.x, clipMin.y, clipMin.z), new Vector3i(clipMax).sub(clipMin));
        }

        for (Vector3i voxel : voxels) {
            if (keep != null && !keep.test(voxel)) continue;

            BlockSpec spec = BlockSpec.fromBlock(null, world, voxel.x, voxel.y, voxel.z);

            if (spec.skipWhenCopying()) {
                continue;
            }

            PendingBlock pending = spec.instantiate(world, voxel.x, voxel.y, voxel.z);

            if (checkTiles) {
                pending.analyze(world.getTileEntity(voxel.x, voxel.y, voxel.z), PendingBlock.ANALYZE_ALL & ~PendingBlock.ANALYZE_ARCH);
                if (pending.enderIO == null && InteropConstants.EIO_CONDUIT.matches(spec.getBlock(), spec.getBlockMeta())) continue;
            }

            // Wires, gates, vis relays and the like depend on adjacent blocks for support, so they must be
            // placed after regular blocks. Multiparts with only microblocks are solid and can be that support.
            if (PendingMove.isAttached(world, voxel.x, voxel.y, voxel.z)) {
                pending.buildOrder = Math.max(pending.buildOrder, 100);
            }

            pending.x -= a.x;
            pending.y -= a.y;
            pending.z -= a.z;

            analysis.blocks.add(pending);
        }

        long post = System.nanoTime();

        if (DebugConfig.debug) {
            MMMod.LOG.info("Analysis took " + (post - pre) / 1e6 + " ms");
        }

        return analysis;
    }

    public static class RegionAnalysis {

        public Vector3i deltas;
        public List<PendingBlock> blocks;
    }

    /**
     * The context within which analysis results are applied.
     * Contains everything needed to apply a TileAnalysisResult.
     */

    public static interface IBlockApplyContext extends IPseudoInventory {

        public World getWorld();

        public int getX();

        public int getY();

        public int getZ();

        public TileEntity getTileEntity();

        public EntityPlayer getRealPlayer();

        public MMConfig getConfig();

        public boolean tryApplyAction(double complexity);

        default boolean canEditNetworkMember(TileEntity tile) {
            return false;
        }

        default void missingComponents() {
            warn(new ChatComponentTranslation("mm.info.warning.missing_components"));
        }

        default void madeProgress() {}

        public void warn(IChatComponent message);

        public void error(IChatComponent message);
    }

    /**
     * A fake apply context that tracks which items were consumed.
     */
    private static class BlockItemCheckContext implements IBlockApplyContext {

        public World world;
        public int x, y, z;
        public EntityPlayer player;
        public MMConfig config;
        private AbstractBuildable permissions;

        @Override
        public boolean canEditNetworkMember(TileEntity tile) {
            return permissions != null && permissions.canEditNetworkMember(tile);
        }

        private final List<PendingBlock> retryExisting = new ArrayList<>();
        private final List<PendingBlock> retryNew = new ArrayList<>();
        private boolean allowOrdering;
        private boolean missingComponents;

        void plan(PendingBlock block, boolean existing) {
            x = block.x;
            y = block.y;
            z = block.z;
            missingComponents = false;
            if (existing)
                block.getRequiredItemsForExistingBlock(this);
            else
                block.getRequiredItemsForNewBlock(this);
            if (missingComponents) (existing ? retryExisting : retryNew).add(block);
        }

        void planPlacements(List<PendingBlock> batch) {
            for (PendingBlock block : batch) {
                if (!block.isFree()) tryConsumeItems(block.getStack());
            }
            for (PendingBlock block : batch)
                plan(block, false);
            batch.clear();
        }

        public Object2LongOpenHashMap<ItemId> requiredItems = new Object2LongOpenHashMap<>();

        public Object2LongOpenHashMap<ItemId> storedItems = new Object2LongOpenHashMap<>();
        public Object2LongOpenHashMap<FluidId> storedFluids = new Object2LongOpenHashMap<>();

        @Override
        public World getWorld() {
            return world;
        }

        @Override
        public int getX() {
            return x;
        }

        @Override
        public int getY() {
            return y;
        }

        @Override
        public int getZ() {
            return z;
        }

        @Override
        public TileEntity getTileEntity() {
            return world.getTileEntity(x, y, z);
        }

        @Override
        public EntityPlayer getRealPlayer() {
            return player;
        }

        @Override
        public MMConfig getConfig() {
            return config;
        }

        @Override
        public boolean tryApplyAction(double complexity) {
            return true;
        }

        @Override
        public boolean tryConsumeAll(List<BigItemStack> requested) {
            // Builders can retry an unpaid component set after a later tile returns its upgrades.
            if (!allowOrdering) {
                for (BigItemStack item : requested) {
                    if (storedItems.getLong(item.getId()) < item.stackSize) {
                        missingComponents = true;
                        return false;
                    }
                }
            }
            return tryConsumeItems(requested, 0).leftBoolean();
        }

        @Override
        public BooleanObjectImmutablePair<List<BigItemStack>> tryConsumeItems(List<BigItemStack> items, int flags) {
            boolean simulate = (flags & CONSUME_SIMULATED) != 0;
            boolean fuzzy = (flags & CONSUME_FUZZY) != 0;

            if ((flags & CONSUME_REAL_ONLY) != 0) return BooleanObjectImmutablePair.of(false, new ArrayList<>());

            List<BigItemStack> extractedItems = new ArrayList<>();

            for (BigItemStack req : items) {
                if (req.getStackSize() == 0) {
                    continue;
                }

                if (!fuzzy) {
                    long amtInPending = storedItems.getLong(req.getId());

                    long toRemove = Math.min(amtInPending, req.getStackSize());

                    if (toRemove > 0) {
                        extractedItems.add(req.copy().setStackSize(toRemove));
                        amtInPending -= toRemove;
                        req.decStackSize(toRemove);

                        if (!simulate) {
                            if (amtInPending == 0) {
                                storedItems.removeLong(req.getId());
                            } else {
                                storedItems.put(req.getId(), amtInPending);
                            }
                        }
                    }
                } else {
                    var iter = storedItems.object2LongEntrySet()
                        .iterator();

                    while (iter.hasNext()) {
                        var e = iter.next();

                        if (e.getLongValue() == 0) {
                            continue;
                        }

                        ItemStack stack = e.getKey()
                            .getItemStack();

                        if (stack.getItem() != req.getItem()) {
                            continue;
                        }

                        if (stack.getHasSubtypes() && Items.feather.getDamage(stack) != req.getItemDamage()) {
                            continue;
                        }

                        long amtInPending = e.getLongValue();
                        long toRemove = Math.min(amtInPending, req.getStackSize());

                        if (toRemove > 0) {
                            extractedItems.add(req.copy().setStackSize(toRemove));
                            amtInPending -= toRemove;
                            req.decStackSize(toRemove);

                            if (!simulate) {
                                if (amtInPending == 0) {
                                    iter.remove();
                                } else {
                                    e.setValue(amtInPending);
                                }
                            }
                        }
                    }
                }

                ItemId id = ItemId.create(req.getItemStack());

                requiredItems.addTo(id, req.getStackSize());
            }

            return BooleanObjectImmutablePair.of(true, items);
        }

        @Override
        public void givePlayerItems(List<BigItemStack> items) {
            for (BigItemStack item : items) {
                storedItems.addTo(item.getId(), item.stackSize);
            }
        }

        @Override
        public void givePlayerFluids(List<BigFluidStack> fluids) {
            for (BigFluidStack fluid : fluids) {
                storedFluids.addTo(fluid.getId(), fluid.amount);
            }
        }

        @Override
        public void warn(IChatComponent message) {
            sendWarningToPlayer(
                player,
                "mm.info.warning.only_message",
                x,
                y,
                z,
                message
            );
        }

        @Override
        public void error(IChatComponent message) {
            sendErrorToPlayer(
                player,
                "mm.info.error.only_message",
                x,
                y,
                z,
                message
            );
        }
    }

    public static class RequiredItemAnalysis {

        public Map<ItemId, Long> requiredItems;
        public Map<ItemId, Long> storedItems;
        public Map<FluidId, Long> storedFluids;
    }

    /**
     * Gets the required items for a build
     *
     * @param fromScratch When true, existing blocks will be ignored.
     * @return
     */
    public static RequiredItemAnalysis getRequiredItemsForBuild(
        EntityPlayer player,
        MMState state,
        List<PendingBlock> blocks,
        boolean fromScratch
    ) {
        BlockItemCheckContext context = new BlockItemCheckContext();
        context.player = player;
        context.world = player.getEntityWorld();
        context.config = state.config;
        context.allowOrdering = fromScratch;

        BlockSpec pooled = new BlockSpec();

        List<PendingBlock> ordered = new ArrayList<>(blocks);
        PendingBlock.sortInBuildOrder(ordered);
        List<PendingBlock> batch = new ArrayList<>();
        var tier = state.manipulator == null ? null : state.manipulator.tier;
        if (!fromScratch && tier != null) context.permissions = new AbstractBuildable(player, state, tier);
        int speed = tier == null ? Integer.MAX_VALUE : tier.placeSpeed;
        int remaining = speed;
        for (PendingBlock block : ordered) {
            if (!block.isInWorld(context.world)) continue;
            if (
                !fromScratch && (tier != null && !AbstractBuildable.inRange(player, tier, block.x, block.y, block.z) ||
                    !context.world.blockExists(block.x, block.y, block.z))
            ) continue;
            if (remaining == 0 || !batch.isEmpty() && !block.canBatchWith(batch.get(0))) {
                context.planPlacements(batch);
                remaining = speed;
            }
            remaining--;
            // Builders configure existing tiles while collecting the batch, before withdrawing placement items.
            if (
                !fromScratch && !context.world.isAirBlock(block.x, block.y, block.z) &&
                    BlockSpec.fromBlock(pooled, context.world, block.x, block.y, block.z).isEquivalent(block.spec)
            ) {
                context.plan(block, true);
            } else {
                batch.add(block);
            }
        }
        context.planPlacements(batch);
        context.allowOrdering = true;
        for (PendingBlock block : context.retryExisting)
            context.plan(block, true);
        for (PendingBlock block : context.retryNew)
            context.plan(block, false);

        RequiredItemAnalysis analysis = new RequiredItemAnalysis();
        analysis.requiredItems = context.requiredItems;
        analysis.storedItems = context.storedItems;
        analysis.storedFluids = context.storedFluids;

        return analysis;
    }
}
