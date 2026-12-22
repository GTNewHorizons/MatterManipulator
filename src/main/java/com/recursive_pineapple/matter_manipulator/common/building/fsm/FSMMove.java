package com.recursive_pineapple.matter_manipulator.common.building.fsm;

import static com.recursive_pineapple.matter_manipulator.common.utils.MMUtils.sendErrorToPlayer;
import static com.recursive_pineapple.matter_manipulator.common.utils.MMUtils.sendInfoToPlayer;
import static com.recursive_pineapple.matter_manipulator.common.utils.MMUtils.sendWarningToPlayer;

import java.io.File;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.block.Block;
import net.minecraft.block.BlockBasePressurePlate;
import net.minecraft.block.BlockBed;
import net.minecraft.block.BlockButton;
import net.minecraft.block.BlockDirectional;
import net.minecraft.block.BlockDoor;
import net.minecraft.block.BlockDoublePlant;
import net.minecraft.block.BlockLadder;
import net.minecraft.block.BlockLever;
import net.minecraft.block.BlockPistonBase;
import net.minecraft.block.BlockPistonExtension;
import net.minecraft.block.BlockSign;
import net.minecraft.block.BlockTorch;
import net.minecraft.block.BlockTrapDoor;
import net.minecraft.block.BlockTripWireHook;
import net.minecraft.block.material.Material;
import net.minecraft.entity.Entity;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.profiler.Profiler;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.Facing;
import net.minecraft.util.IChatComponent;
import net.minecraft.world.IWorldAccess;
import net.minecraft.world.World;
import net.minecraft.world.WorldProvider;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.biome.BiomeGenBase;
import net.minecraft.world.chunk.IChunkProvider;
import net.minecraft.world.chunk.storage.IChunkLoader;
import net.minecraft.world.storage.IPlayerFileData;
import net.minecraft.world.storage.ISaveHandler;
import net.minecraft.world.storage.WorldInfo;

import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.ForgeDirection;

import com.gtnewhorizon.gtnhlib.chat.customcomponents.ChatComponentNumber;
import com.gtnewhorizon.gtnhlib.util.CoordinatePacker;
import com.gtnewhorizon.structurelib.util.XSTR;
import com.recursive_pineapple.matter_manipulator.MMMod;
import com.recursive_pineapple.matter_manipulator.asm.Optional;
import com.recursive_pineapple.matter_manipulator.common.building.AbstractBuildable;
import com.recursive_pineapple.matter_manipulator.common.building.BlockSpec;
import com.recursive_pineapple.matter_manipulator.common.building.CopyableProperty;
import com.recursive_pineapple.matter_manipulator.common.building.InteropConstants;
import com.recursive_pineapple.matter_manipulator.common.building.MultipartAnalysisResult;
import com.recursive_pineapple.matter_manipulator.common.building.PendingBlock;
import com.recursive_pineapple.matter_manipulator.common.building.ProxiedWorld;
import com.recursive_pineapple.matter_manipulator.common.building.movers.AEBlockMover;
import com.recursive_pineapple.matter_manipulator.common.building.movers.ArcaneFurnaceBlockMover;
import com.recursive_pineapple.matter_manipulator.common.building.movers.BlockMover;
import com.recursive_pineapple.matter_manipulator.common.building.movers.BlockMovers;
import com.recursive_pineapple.matter_manipulator.common.building.movers.FMPBlock;
import com.recursive_pineapple.matter_manipulator.common.building.movers.FMPBlockMover;
import com.recursive_pineapple.matter_manipulator.common.building.movers.MoveApplyContext;
import com.recursive_pineapple.matter_manipulator.common.compat.BlockProperty;
import com.recursive_pineapple.matter_manipulator.common.compat.BlockPropertyRegistry;
import com.recursive_pineapple.matter_manipulator.common.items.manipulator.ItemMatterManipulator;
import com.recursive_pineapple.matter_manipulator.common.items.manipulator.Location;
import com.recursive_pineapple.matter_manipulator.common.items.manipulator.MMConfig;
import com.recursive_pineapple.matter_manipulator.common.items.manipulator.MMState;
import com.recursive_pineapple.matter_manipulator.common.networking.SoundResource;
import com.recursive_pineapple.matter_manipulator.common.utils.BigFluidStack;
import com.recursive_pineapple.matter_manipulator.common.utils.BigItemStack;
import com.recursive_pineapple.matter_manipulator.common.utils.FluidId;
import com.recursive_pineapple.matter_manipulator.common.utils.ItemId;
import com.recursive_pineapple.matter_manipulator.common.utils.MMUtils;
import com.recursive_pineapple.matter_manipulator.common.utils.Mods;
import com.recursive_pineapple.matter_manipulator.common.utils.scheduler.FSM;
import com.recursive_pineapple.matter_manipulator.common.utils.voxels.BoundingBoxIterator;
import com.recursive_pineapple.matter_manipulator.mixin.BlockCaptureDrops;
import com.recursive_pineapple.matter_manipulator.mixin.ChestNotificationDeferral;

import org.joml.Vector3i;

import WayofTime.alchemicalWizardry.api.event.TeleposeEvent;
import codechicken.multipart.BlockMultipart;
import it.unimi.dsi.fastutil.booleans.BooleanObjectImmutablePair;
import it.unimi.dsi.fastutil.longs.Long2LongMap;
import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayFIFOQueue;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongIterator;
import it.unimi.dsi.fastutil.longs.LongList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import it.unimi.dsi.fastutil.objects.Object2LongMap;
import it.unimi.dsi.fastutil.objects.Object2LongOpenHashMap;
import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;

/**
 * Handles all moving logic incrementally.
 */
public class FSMMove extends FSM<FSMMove.State, FSMMove> {

    public enum State {

        INIT_VOXELS,
        INIT_MOVES,
        PREPARE_FOR_MOVE,
        INIT_TO_MOVE,
        GET_TO_MOVE,
        COLLECT_OVERLAPS,
        CHECK_OVERLAP_SUPPORT,
        COMMIT_OVERLAPS,
        MOVE_BLOCK,
        POST_MOVE,
        COMPLETE,
        FINISH;

        public static class NAMES {

            public static final String INIT_VOXELS = "INIT_VOXELS";
            public static final String INIT_MOVES = "INIT_MOVES";
            public static final String PREPARE_FOR_MOVE = "PREPARE_FOR_MOVE";
            public static final String INIT_TO_MOVE = "INIT_TO_MOVE";
            public static final String GET_TO_MOVE = "GET_TO_MOVE";
            public static final String COLLECT_OVERLAPS = "COLLECT_OVERLAPS";
            public static final String CHECK_OVERLAP_SUPPORT = "CHECK_OVERLAP_SUPPORT";
            public static final String COMMIT_OVERLAPS = "COMMIT_OVERLAPS";
            public static final String MOVE_BLOCK = "MOVE_BLOCK";
            public static final String POST_MOVE = "POST_MOVE";
            public static final String COMPLETE = "COMPLETE";
            public static final String FINISH = "FINISH";
        }
    }

    public static final int OVERLAP_CHECK_BATCH = 64;

    public final MMState state;
    public final EntityPlayer player;
    public final World world;
    public final ItemStack stack;
    public final ItemMatterManipulator.ManipulatorTier tier;

    protected BoundingBoxIterator voxelIterator;
    protected Deque<Move> moves;
    protected Long2ObjectMap<Move> movesTable;
    protected Long2LongMap movesDestTable;
    protected AbstractBuildable buildable;
    protected FSMMoveApplyContext moveContext;
    protected InterceptedWorld interceptedWorldS;
    protected InterceptedWorld interceptedWorldD;

    protected boolean firstPass = true;
    protected boolean secondPass;
    protected boolean hasOverlap;
    protected int firstPassRemaining;
    protected int secondPassRemaining;
    protected ProxiedMoveWorld proxiedWorld;
    protected BlockSpec source;
    protected BlockSpec target;
    protected int movesBudget;
    protected int movedAmount;
    protected boolean finished;
    protected long lastPostMessageTick;

    protected Deque<Move> toMove;
    protected int toMoveAmount;
    protected int moveOperation = -1;
    protected int shuffledWithoutProgress;
    protected int shuffledMoveWithoutProgress;

    protected OverlapCheck overlapCheck;
    protected boolean moveOnOverlapping;
    protected LongSet allowedOverlaps;
    protected LongSet blockedOverlaps;

    protected int moveOffsetX, moveOffsetY, moveOffsetZ;
    protected int srcMinX, srcMinY, srcMinZ, srcMaxX, srcMaxY, srcMaxZ;

    /** State that block movers carry from remove() to place(), keyed by the removed block's state object. */
    protected Map<Object, Object> moverState;

    public FSMMove(MMState state, EntityPlayer player, ItemStack stack, ItemMatterManipulator.ManipulatorTier tier) {
        super(State.INIT_VOXELS, State.FINISH);

        this.state = state;
        this.player = player;
        this.world = player.worldObj;
        this.stack = stack;
        this.tier = tier;
    }

    public void resetBudget() {
        movesBudget = tier.placeSpeed;
    }

    public int getMovedAmount() {
        return movedAmount;
    }

    public int getRemainingAmount() {
        if (moves == null) return 0;
        int moveAmount = moves.size();
        int toMoveAmount = toMove != null ? toMove.size() : 0;
        return moveAmount + toMoveAmount;
    }

    public void finishMove() {
        if (finished) return;
        if (buildable != null) {
            if (Mods.AppliedEnergistics2.isModLoaded()) {
                AEBlockMover.updateCraftingClusters(getMoverState());
            }
            if (Mods.Thaumcraft.isModLoaded()) {
                ArcaneFurnaceBlockMover.finishArcaneFurnaces(getMoverState(), buildable);
            }

            // Refund drops from blocks that were lost
            for (Move move : movesTable.values()) {
                tryRefundMove(move);
            }

            buildable.actuallyGivePlayerStuff();
            if (!buildable.pendingItems.isEmpty() || !buildable.pendingFluids.isEmpty()) {
                MMMod.LOG.error("Move stopped without delivering all items! There's a bug somewhere!");
            }
        }
        if (state.config.transform != null) {
            state.config.transform.uncacheRotation();
        }
        overlapCheck = null;
        clearOverlapCaches();
        finished = true;
    }

    public long getLastPostMessageTick() {
        return lastPostMessageTick;
    }

    public void postMessage() {
        sendInfoToPlayer(
            player,
            "mm.info.process_move",
            new ChatComponentNumber(movedAmount),
            new ChatComponentNumber(getRemainingAmount())
        );
        movedAmount = 0;
        lastPostMessageTick = getLastWorkingTick();
    }

    public int getMoveOffsetX() {
        return moveOffsetX;
    }

    public int getMoveOffsetY() {
        return moveOffsetY;
    }

    public int getMoveOffsetZ() {
        return moveOffsetZ;
    }

    public int getSrcMinX() {
        return srcMinX;
    }

    public int getSrcMinY() {
        return srcMinY;
    }

    public int getSrcMinZ() {
        return srcMinZ;
    }

    public int getSrcMaxX() {
        return srcMaxX;
    }

    public int getSrcMaxY() {
        return srcMaxY;
    }

    public int getSrcMaxZ() {
        return srcMaxZ;
    }

    public boolean isInSourceRegion(int x, int y, int z) {
        return x >= srcMinX && x <= srcMaxX && y >= srcMinY && y <= srcMaxY && z >= srcMinZ && z <= srcMaxZ;
    }

    public Map<Object, Object> getMoverState() {
        return moverState;
    }

    protected boolean isConfigValid() {
        if (state.config.coordC == null) return false;
        if (state.config.coordA.getWorld() != state.config.coordC.getWorld()) return false;
        return true;
    }

    @FSM.Event(State.NAMES.INIT_VOXELS)
    protected boolean initVoxelIterator() {
        Location startA = state.config.coordA;
        Location startB = state.config.coordB;
        Location dest = state.config.coordC;

        if (dest == null) return false;

        int x1 = startA.x;
        int y1 = startA.y;
        int z1 = startA.z;
        int x2 = startB.x;
        int y2 = startB.y;
        int z2 = startB.z;

        int minX = Math.min(x1, x2);
        int minY = Math.min(y1, y2);
        int minZ = Math.min(z1, z2);
        int maxX = Math.max(x1, x2);
        int maxY = Math.max(y1, y2);
        int maxZ = Math.max(z1, z2);

        moveOffsetX = dest.x - startA.x;
        moveOffsetY = dest.y - startA.y;
        moveOffsetZ = dest.z - startA.z;
        srcMinX = minX;
        srcMinY = minY;
        srcMinZ = minZ;
        srcMaxX = maxX;
        srcMaxY = maxY;
        srcMaxZ = maxZ;

        Vector3i deltas = MMUtils.getRegionDeltas(startA, startB);
        voxelIterator = new BoundingBoxIterator(startA, deltas);

        moves = new ArrayDeque<>();
        movesTable = new Long2ObjectOpenHashMap<>();
        movesDestTable = new Long2LongOpenHashMap();
        moverState = new IdentityHashMap<>();

        if (state.config.transform != null) {
            state.config.transform.cacheRotation();
        }

        return true;
    }

    @FSM.Transition(from = State.NAMES.INIT_VOXELS, to = State.NAMES.INIT_MOVES)
    protected boolean voxelIteratorInitialized() {
        return voxelIterator != null && isConfigValid();
    }

    @FSM.Transition(from = State.NAMES.INIT_VOXELS, to = State.NAMES.FINISH)
    protected boolean crossdimNotAllowed() {
        return !isConfigValid();
    }

    @FSM.Event(State.NAMES.INIT_MOVES)
    protected boolean initMoves() {
        if (!voxelIterator.hasNext()) return true;

        Vector3i voxelSrc = voxelIterator.next();
        Vector3i voxelDest = new Vector3i(voxelSrc.x, voxelSrc.y, voxelSrc.z);

        voxelDest.sub(state.config.coordA.toVec());

        if (state.config.transform != null) {
            state.config.transform.apply(voxelDest);
        }

        voxelDest.add(state.config.coordC.toVec());

        Location src = new Location(state.config.coordA.getWorld(), voxelSrc);
        Location dest = new Location(state.config.coordC.getWorld(), voxelDest);
        Move move = new Move(src, dest);

        moves.addLast(move);
        movesTable.put(move.pack, move);
        movesDestTable.put(move.destPack, move.pack);

        return true;
    }

    @FSM.Transition(from = State.NAMES.INIT_MOVES, to = State.NAMES.PREPARE_FOR_MOVE)
    protected boolean movesInitialized() {
        return !voxelIterator.hasNext();
    }

    @FSM.Event(State.NAMES.PREPARE_FOR_MOVE)
    protected boolean prepareForMove() {
        buildable = new AbstractBuildable(player, state, tier);
        moveContext = new FSMMoveApplyContext(this, movesTable, buildable, null);
        firstPassRemaining = moves.size();
        source = new BlockSpec();
        target = new BlockSpec();
        lastPostMessageTick = getLastWorkingTick();
        proxiedWorld = new ProxiedMoveWorld(state.config.coordC.getWorld());

        interceptedWorldS = new InterceptedWorld(state.config.coordA.getWorld());
        interceptedWorldD = new InterceptedWorld(state.config.coordC.getWorld());

        resetBudget();

        return true;
    }

    @FSM.Transition(from = State.NAMES.PREPARE_FOR_MOVE, to = State.NAMES.INIT_TO_MOVE)
    protected boolean preparedForMove() {
        return source != null;
    }

    @FSM.Event(State.NAMES.INIT_TO_MOVE)
    protected boolean initToMove() {
        if (toMove == null) toMove = new ArrayDeque<>();

        movedAmount = 0;
        toMoveAmount = toMove.size();
        moveOperation = 0;
        firstPass = firstPassRemaining > 0;
        secondPass = hasOverlap && !firstPass && secondPassRemaining > 0;

        buildable.refillPower(stack);
        buildable.resetWarnings();

        return true;
    }

    @FSM.Transition(from = State.NAMES.INIT_TO_MOVE, to = State.NAMES.GET_TO_MOVE)
    protected boolean toMoveInitialized() {
        return toMove != null && toMove.size() == toMoveAmount && moveOperation == 0;
    }

    @FSM.Event(State.NAMES.GET_TO_MOVE)
    protected boolean getToMove() {
        if (movesBudget == 0) return true;
        if (moves.isEmpty()) return true;

        Move move = moves.removeFirst();

        if (!movesTable.containsKey(move.pack)) { return true; }

        Location s = move.src;
        Location d = move.dest;

        if (firstPass) firstPassRemaining--;
        if (secondPass) secondPassRemaining--;

        if (!move.snapshotted() && s.getWorld().isAirBlock(s.x, s.y, s.z)) {
            movesTable.remove(move.pack);
            movesDestTable.remove(move.destPack);
            shuffledWithoutProgress = 0;
            return true;
        }

        if (move.snapshotted() && move.spec.isAir()) {
            movesTable.remove(move.pack);
            movesDestTable.remove(move.destPack);
            shuffledWithoutProgress = 0;
            return true;
        }

        long packedCoord = CoordinatePacker.pack(d.toVec());

        if (s.getWorld() == d.getWorld() && movesTable.containsKey(packedCoord)) {
            if (firstPass) {
                // if the destination overlaps with source, delay this move
                moves.addLast(move);
                hasOverlap = true;
                shuffledWithoutProgress = 0;
                return true;
            }

            if (secondPass && isAttached(move)) {
                moves.addLast(move);
                shuffledWithoutProgress = 0;
                return true;
            }
        }

        // torches, wires and the like go last, so that their support is already in place at the destination
        if (firstPass && isAttached(move)) {
            moves.addLast(move);
            shuffledWithoutProgress = 0;
            return true;
        }

        BlockSpec source = move.snapshotted() ? move.spec : BlockSpec.fromBlock(this.source, s.getWorld(), s.x, s.y, s.z);

        // if either block is protected, ignore them completely and print a warning
        if (!buildable.isEditable(s.getWorld(), s.x, s.y, s.z, false) || !buildable.isEditable(d.getWorld(), d.x, d.y, d.z, true)) {
            sendErrorToPlayer(
                player,
                "mm.info.error.could_not_move_protected_block.new",
                s.x,
                s.y,
                s.z,
                source.getChatComponent()
            );
            shuffledWithoutProgress = 0;
            tryRefundMove(move);
            movesTable.remove(move.pack);
            movesDestTable.remove(move.destPack);
            movesBudget--;
            return true;
        }

        Block sourceBlock = move.snapshotted() ? move.block : s.getWorld().getBlock(s.x, s.y, s.z);
        if (sourceBlock.getBlockHardness(s.getWorld(), s.x, s.y, s.z) < 0) {
            sendErrorToPlayer(
                player,
                "mm.info.error.could_not_move_invulnerable_block.new",
                s.x,
                s.y,
                s.z,
                source.getChatComponent()
            );
            shuffledWithoutProgress = 0;
            tryRefundMove(move);
            movesTable.remove(move.pack);
            movesDestTable.remove(move.destPack);
            movesBudget--;
            return true;
        }

        move.validated = true;

        BlockSpec.fromBlock(target, d.getWorld(), d.x, d.y, d.z);

        // check if we can remove the existing target block
        boolean canPlace = switch (state.config.removeMode) {
            case NONE -> target.getBlock().isAir(d.getWorld(), d.x, d.y, d.z);
            case REPLACEABLE -> target.getBlock().isReplaceable(d.getWorld(), d.x, d.y, d.z);
            case ALL -> true;
        };

        if (!canPlace && s.getWorld() == d.getWorld()) {
            Move waiting = movesTable.get(packedCoord);

            if (waiting != null && !waiting.snapshotted()) {
                if (!moveOnOverlapping) {
                    moves.addLast(move);
                    shuffledWithoutProgress++;
                    return true;
                }

                if (allowedOverlaps != null && allowedOverlaps.contains(move.pack)) {
                    canPlace = true;
                } else if (blockedOverlaps != null && blockedOverlaps.contains(move.pack)) {
                    moves.addLast(move);
                    shuffledWithoutProgress++;
                    return true;
                } else {
                    moves.addFirst(move);
                    overlapCheck = new OverlapCheck(move.pack);
                    return true;
                }
            }
        }

        canPlace &= target.getBlock().getBlockHardness(d.getWorld(), d.x, d.y, d.z) >= 0;

        if (!canPlace) {
            sendErrorToPlayer(
                player,
                "mm.info.error.could_not_move_blocked_block.new",
                d.x,
                d.y,
                d.z,
                source.getChatComponent()
            );
            shuffledWithoutProgress = 0;
            tryRefundMove(move);
            movesTable.remove(move.pack);
            movesDestTable.remove(move.destPack);
            movesBudget--;
            return true;
        }

        shuffledWithoutProgress = 0;
        movesBudget--;
        toMove.addLast(move);
        toMoveAmount++;

        return true;
    }

    @FSM.Transition(from = State.NAMES.GET_TO_MOVE, to = State.NAMES.COLLECT_OVERLAPS)
    protected boolean shouldCheckOverlaps() {
        return overlapCheck != null;
    }

    @FSM.Event(State.NAMES.COLLECT_OVERLAPS)
    protected boolean collectOverlaps() {
        if (overlapCheck == null) return true;

        int budget = OVERLAP_CHECK_BATCH;

        if (!overlapCheck.expandQueue.isEmpty()) {
            while (budget > 0 && !overlapCheck.expandQueue.isEmpty()) {
                expandOverlapMove(overlapCheck.expandQueue.dequeueLong());
                budget--;
            }
            if (overlapCheck.expandQueue.isEmpty() && !overlapCheck.candidates.isEmpty()) {
                overlapCheck.iter = overlapCheck.candidates.iterator();
            }
        }

        if (overlapCheck.iter != null) {
            while (budget > 0 && overlapCheck.iter.hasNext()) {
                long pack = overlapCheck.iter.nextLong();
                Move m = movesTable.get(pack);
                if (!canDestinationClear(m, overlapCheck.candidates) || !hasOtherHalfIn(m, overlapCheck.candidates)) {
                    overlapCheck.toRemove.add(pack);
                }
                budget--;
            }
            if (!overlapCheck.iter.hasNext()) {
                overlapCheck.iter = null;
            }
        }

        if (overlapCheck.expandQueue.isEmpty() && overlapCheck.iter == null) {
            while (budget > 0 && !overlapCheck.toRemove.isEmpty()) {
                long removed = overlapCheck.toRemove.popLong();
                budget--;
                if (!overlapCheck.candidates.remove(removed)) continue;

                if (movesDestTable.containsKey(removed)) {
                    long pred = movesDestTable.get(removed);
                    if (overlapCheck.candidates.contains(pred) && !canPlaceDirectly(movesTable.get(pred).dest)) {
                        overlapCheck.toRemove.add(pred);
                    }
                }

                Move removedMove = movesTable.get(removed);
                Move otherHalf = removedMove != null ? getOtherHalf(removedMove) : null;
                if (otherHalf != null && overlapCheck.candidates.contains(otherHalf.pack)) {
                    overlapCheck.toRemove.add(otherHalf.pack);
                }
            }
        }

        return true;
    }

    @FSM.Transition(from = State.NAMES.COLLECT_OVERLAPS, to = State.NAMES.CHECK_OVERLAP_SUPPORT)
    protected boolean overlapCandidatesReady() {
        if (
            overlapCheck != null &&
                overlapCheck.expandQueue.isEmpty() &&
                overlapCheck.iter == null &&
                overlapCheck.toRemove.isEmpty() &&
                !overlapCheck.candidates.isEmpty()
        ) {
            overlapCheck.placedByDest.clear();
            overlapCheck.remaining.clear();
            overlapCheck.nextRemaining.clear();
            overlapCheck.waveProgressed = false;
            overlapCheck.iter = overlapCheck.candidates.iterator();
            return true;
        }
        return false;
    }

    @FSM.Transition(from = State.NAMES.COLLECT_OVERLAPS, to = State.NAMES.COMMIT_OVERLAPS)
    protected boolean overlapCandidatesEmpty() {
        if (
            overlapCheck != null &&
                overlapCheck.expandQueue.isEmpty() &&
                overlapCheck.iter == null &&
                overlapCheck.toRemove.isEmpty() &&
                overlapCheck.candidates.isEmpty()
        ) {
            overlapCheck.iter = overlapCheck.seen.iterator();
            return true;
        }
        return false;
    }

    @FSM.Event(State.NAMES.CHECK_OVERLAP_SUPPORT)
    protected boolean checkOverlapSupport() {
        if (overlapCheck == null || overlapCheck.iter == null) return true;

        int budget = OVERLAP_CHECK_BATCH;

        proxiedWorld.virtualAir = overlapCheck.candidates;
        proxiedWorld.virtualPlaced = overlapCheck.placedByDest;
        proxiedWorld.seenMoves = overlapCheck.seen;
        proxiedWorld.discoveredMoves = overlapCheck.expandQueue;

        try {
            while (budget > 0 && overlapCheck.iter != null) {
                while (budget > 0 && overlapCheck.iter.hasNext()) {
                    long pack = overlapCheck.iter.nextLong();
                    Move m = movesTable.get(pack);
                    MovePreview preview = overlapCheck.previews.get(pack);
                    proxiedWorld.airX = m.dest.x;
                    proxiedWorld.airY = m.dest.y;
                    proxiedWorld.airZ = m.dest.z;

                    if (hasSupportAtDest(proxiedWorld, m, preview)) {
                        overlapCheck.placedByDest.put(m.destPack, preview);
                        overlapCheck.waveProgressed = true;
                    } else {
                        overlapCheck.nextRemaining.add(pack);
                    }
                    budget--;
                }

                if (!overlapCheck.iter.hasNext()) {
                    if (overlapCheck.waveProgressed && !overlapCheck.nextRemaining.isEmpty()) {
                        LongArrayList tmp = overlapCheck.remaining;
                        overlapCheck.remaining = overlapCheck.nextRemaining;
                        overlapCheck.nextRemaining = tmp;
                        overlapCheck.nextRemaining.clear();
                        overlapCheck.iter = overlapCheck.remaining.iterator();
                        overlapCheck.waveProgressed = false;
                    } else {
                        overlapCheck.iter = null;
                    }
                }
            }
        } finally {
            proxiedWorld.virtualAir = null;
            proxiedWorld.virtualPlaced = null;
            proxiedWorld.seenMoves = null;
            proxiedWorld.discoveredMoves = null;
        }

        return true;
    }

    @FSM.Transition(from = State.NAMES.CHECK_OVERLAP_SUPPORT, to = State.NAMES.COLLECT_OVERLAPS)
    protected boolean overlapSupportNeedsRecollect() {
        if (
            overlapCheck != null &&
                overlapCheck.iter == null &&
                (!overlapCheck.expandQueue.isEmpty() || !overlapCheck.nextRemaining.isEmpty())
        ) {
            if (overlapCheck.expandQueue.isEmpty()) {
                LongArrayList tmp = overlapCheck.toRemove;
                overlapCheck.toRemove = overlapCheck.nextRemaining;
                overlapCheck.nextRemaining = tmp;
                overlapCheck.nextRemaining.clear();
            }
            return true;
        }
        return false;
    }

    @FSM.Transition(from = State.NAMES.CHECK_OVERLAP_SUPPORT, to = State.NAMES.COMMIT_OVERLAPS)
    protected boolean overlapSupportReady() {
        if (
            overlapCheck != null &&
                overlapCheck.iter == null &&
                overlapCheck.expandQueue.isEmpty() &&
                overlapCheck.nextRemaining.isEmpty()
        ) {
            overlapCheck.iter = overlapCheck.seen.iterator();
            return true;
        }
        return false;
    }

    @FSM.Event(State.NAMES.COMMIT_OVERLAPS)
    protected boolean commitOverlaps() {
        if (overlapCheck == null || overlapCheck.iter == null) return true;

        if (allowedOverlaps == null) allowedOverlaps = new LongOpenHashSet();
        if (blockedOverlaps == null) blockedOverlaps = new LongOpenHashSet();

        int budget = OVERLAP_CHECK_BATCH;
        while (budget > 0 && overlapCheck.iter.hasNext()) {
            long pack = overlapCheck.iter.nextLong();
            if (overlapCheck.candidates.contains(pack)) {
                allowedOverlaps.add(pack);
            } else {
                blockedOverlaps.add(pack);
            }
            budget--;
        }

        return true;
    }

    @FSM.Transition(from = State.NAMES.COMMIT_OVERLAPS, to = State.NAMES.GET_TO_MOVE)
    protected boolean overlapsCommitted() {
        if (overlapCheck == null || overlapCheck.iter == null || !overlapCheck.iter.hasNext()) {
            overlapCheck = null;
            return true;
        }
        return false;
    }

    @FSM.Transition(from = State.NAMES.GET_TO_MOVE, to = State.NAMES.MOVE_BLOCK)
    protected boolean timeToMove() {
        if (overlapCheck != null) return false;
        if (
            movesBudget == 0 ||
                moves.isEmpty() ||
                (firstPass && firstPassRemaining == 0) ||
                (secondPass && secondPassRemaining == 0) ||
                shuffledWithoutProgress >= moves.size()
        ) {
            if (!firstPass && !secondPass && !moves.isEmpty() && toMove.isEmpty() && shuffledWithoutProgress >= moves.size()) {
                shuffledWithoutProgress = 0;
                if (!moveOnOverlapping) {
                    moveOnOverlapping = true;
                } else {
                    clearOverlapCaches();
                    sendErrorToPlayer(
                        player,
                        "mm.info.error.could_not_move",
                        new ChatComponentNumber(moves.size())
                    );
                }
            }

            movesBudget = 0;
            return true;
        }
        return false;
    }

    @FSM.Event(State.NAMES.MOVE_BLOCK)
    protected boolean processMoveBlock() {
        if (toMove.isEmpty()) return true;
        if (moveOperation == toMoveAmount) return false;

        moveOperation++;

        Move move = toMove.removeFirst();

        if (!movesTable.containsKey(move.pack)) return true;

        Location s = move.src;
        Location d = move.dest;

        MovePreview preview = previewMove(move);
        if (preview == null) {
            movesTable.remove(move.pack);
            movesDestTable.remove(move.destPack);
            shuffledMoveWithoutProgress = 0;
            return true;
        }

        BlockSpec source = preview.spec;

        BlockSpec.fromBlock(target, d.getWorld(), d.x, d.y, d.z);

        proxiedWorld.airX = d.x;
        proxiedWorld.airY = d.y;
        proxiedWorld.airZ = d.z;

        Block sourceBlock = move.snapshotted() ? move.block : s.getWorld().getBlock(s.x, s.y, s.z);
        int sourceMeta = move.snapshotted() ? move.metadata : s.getWorld().getBlockMetadata(s.x, s.y, s.z);

        // if we can't move the source block then skip it for now
        if (!hasSupportAtDest(proxiedWorld, move, preview)) {
            toMove.addLast(move);
            shuffledMoveWithoutProgress++;
            return true;
        }

        // consume eu first before doing anything
        if (!target.getBlock().isAir(d.getWorld(), d.x, d.y, d.z) && !buildable.tryConsumePower(stack, d.getWorld(), d.x, d.y, d.z, target)) {
            sendErrorToPlayer(player, "mm.info.error.out_of_eu");
            toMove.addFirst(move);
            moveOperation = toMoveAmount;
            return false;
        }

        if (!buildable.tryConsumePower(stack, s.getWorld(), s.x, s.y, s.z, source)) {
            sendErrorToPlayer(player, "mm.info.error.out_of_eu");
            toMove.addFirst(move);
            moveOperation = toMoveAmount;
            return false;
        }

        // remove the existing block if needed
        if (!target.getBlock().isAir(d.getWorld(), d.x, d.y, d.z)) {
            // we're hot swapping block here, notify the neighbors after the new block is placed
            try {
                interceptedWorldD.setBlock(d.x, d.y, d.z, Blocks.air, 0, 2);
            } finally {
                for (EntityItem item : BlockCaptureDrops.stopCapturingDropEntities(d.getWorld())) {
                    storeDroppedItem(item);
                }
            }
        }

        // try to move the source block into the (now empty) target block
        boolean moved = moveBlock(move, sourceBlock, sourceMeta);

        if (!moved) {
            sendErrorToPlayer(
                player,
                "mm.info.error.could_not_move_block.new",
                s.x,
                s.y,
                s.z,
                source.getChatComponent()
            );

            try {
                interceptedWorldD.notifyBlocksOfNeighborChange(d.x, d.y, d.z, Blocks.air);
            } finally {
                for (EntityItem item : BlockCaptureDrops.stopCapturingDropEntities(d.getWorld())) {
                    storeDroppedItem(item);
                }
            }
        }

        buildable.playSound(s.getWorld(), s.x, s.y, s.z, SoundResource.MOB_ENDERMEN_PORTAL);
        buildable.playSound(d.getWorld(), d.x, d.y, d.z, SoundResource.MOB_ENDERMEN_PORTAL);

        shuffledMoveWithoutProgress = 0;
        movedAmount++;

        return true;
    }

    @FSM.Transition(from = State.NAMES.MOVE_BLOCK, to = State.NAMES.POST_MOVE)
    protected boolean blocksMoved() {
        return toMove.isEmpty() || movesBudget != 0 || moveOperation >= toMoveAmount || shuffledMoveWithoutProgress >= toMove.size();
    }

    @FSM.Event(State.NAMES.POST_MOVE)
    protected boolean postMove() {
        if (moveOperation == -1) return false;

        if (moves.isEmpty() && !toMove.isEmpty() && shuffledMoveWithoutProgress > toMove.size()) {
            shuffledMoveWithoutProgress = 0;
            sendErrorToPlayer(
                player,
                "mm.info.error.could_not_move",
                new ChatComponentNumber(toMove.size())
            );
        }

        if (
            !firstPass && !secondPass && !moves.isEmpty() && !toMove.isEmpty() && shuffledWithoutProgress + shuffledMoveWithoutProgress > getRemainingAmount()
        ) {
            shuffledMoveWithoutProgress = 0;
            shuffledWithoutProgress = 0;

            if (!moveOnOverlapping) {
                moveOnOverlapping = true;
            } else {
                clearOverlapCaches();
                sendErrorToPlayer(
                    player,
                    "mm.info.error.could_not_move",
                    new ChatComponentNumber(getRemainingAmount())
                );
            }
        }

        if (firstPass && hasOverlap) {
            secondPassRemaining = moves.size();
        }

        moveOperation = -1;

        buildable.actuallyGivePlayerStuff();
        buildable.playSounds();

        postMessage();

        return true;
    }

    @FSM.Transition(from = State.NAMES.POST_MOVE, to = State.NAMES.INIT_TO_MOVE)
    protected boolean moveAgain() {
        return moveOperation == -1 && getRemainingAmount() > 0 && movesBudget != 0;
    }

    @FSM.Transition(from = State.NAMES.POST_MOVE, to = State.NAMES.COMPLETE)
    protected boolean moveComplete() {
        return moveOperation == -1 && getRemainingAmount() == 0;
    }

    @FSM.Event(State.NAMES.COMPLETE)
    protected boolean completeMove() {
        finishMove();
        sendInfoToPlayer(player, "mm.info.finished_move");
        return true;
    }

    @FSM.Transition(from = State.NAMES.COMPLETE, to = State.NAMES.FINISH)
    protected boolean moveCompleted() {
        return finished;
    }

    protected boolean moveBlock(Move move, Block sourceBlock, int sourceMeta) {
        Location s = move.src;
        Location d = move.dest;

        if (Mods.BloodMagic.isModLoaded()) {
            if (!allowTelepose(s.getWorld(), d.getWorld(), s, sourceBlock, sourceMeta, d, Blocks.air, 0)) return false;
        }

        if (!move.snapshotted()) {
            try {
                interceptedWorldS.setBlockToAir(s.x, s.y, s.z);
            } finally {
                for (EntityItem item : BlockCaptureDrops.stopCapturingDropEntities(s.getWorld())) {
                    storeDroppedItem(item);
                }
            }
        }

        Move prevContextMove = moveContext.move;
        boolean prevContextFromSrc = moveContext.fromSrc;

        try {
            moveContext.move = move;
            moveContext.fromSrc = false;
            move.place(moveContext, interceptedWorldD);
            interceptedWorldD.flushDeferredChestNotifications(d.x, d.y, d.z);
        } finally {
            interceptedWorldD.deferredChestNotifications.clear();
            for (EntityItem item : BlockCaptureDrops.stopCapturingDropEntities(d.getWorld())) {
                storeDroppedItem(item);
            }

            moveContext.move = prevContextMove;
            moveContext.fromSrc = prevContextFromSrc;
        }

        movesTable.remove(move.pack);
        movesDestTable.remove(move.destPack);

        return true;
    }

    protected void expandOverlapMove(long pack) {
        if (!overlapCheck.seen.add(pack)) return;

        Move move = movesTable.get(pack);
        if (move == null) return;
        if (blockedOverlaps != null && blockedOverlaps.contains(pack)) return;

        MovePreview preview = previewMove(move);
        if (preview == null) return;
        if (!move.snapshotted() && preview.block.getBlockHardness(move.src.getWorld(), move.src.x, move.src.y, move.src.z) < 0) return;
        if (
            move.dest.getWorld()
                .getBlock(move.dest.x, move.dest.y, move.dest.z)
                .getBlockHardness(move.dest.getWorld(), move.dest.x, move.dest.y, move.dest.z) < 0
        ) return;
        if (
            !move.validated &&
                (!buildable.isEditable(move.src.getWorld(), move.src.x, move.src.y, move.src.z, false) ||
                    !buildable.isEditable(move.dest.getWorld(), move.dest.x, move.dest.y, move.dest.z, true))
        ) {
            return;
        }

        overlapCheck.candidates.add(pack);
        overlapCheck.previews.put(pack, preview);

        if (!canPlaceDirectly(move.dest) && move.src.getWorld() == move.dest.getWorld()) {
            Move waiting = movesTable.get(move.destPack);
            if (waiting != null && !waiting.snapshotted() && !overlapCheck.seen.contains(waiting.pack)) {
                overlapCheck.expandQueue.enqueue(waiting.pack);
            }
        }

        Move other = getOtherHalf(move);
        if (other != null && !overlapCheck.seen.contains(other.pack)) {
            overlapCheck.expandQueue.enqueue(other.pack);
        }
    }

    protected void storeDroppedItem(EntityItem item) {
        int x = (int) Math.floor(item.posX);
        int y = (int) Math.floor(item.posY);
        int z = (int) Math.floor(item.posZ);

        ItemStack stack = item.getEntityItem();
        long packedCoord = CoordinatePacker.pack(x, y, z);
        Move move = item.worldObj == state.config.coordA.getWorld() ? movesTable.get(packedCoord) : null;

        if (move != null && !move.snapshotted()) {
            ItemId itemId = ItemId.create(stack);
            if (move.items == null) move.items = new Object2LongOpenHashMap<>();
            move.items.merge(itemId, stack.stackSize, Long::sum);
        } else {
            buildable.givePlayerItems(stack);
        }
    }

    public static boolean isTwoHigh(Block block) {
        return block instanceof BlockDoor || block instanceof BlockDoublePlant;
    }

    /** Whether the source block can be at the destination. */
    protected static boolean canStayAt(World world, int x, int y, int z, Block block, int meta, BlockSpec spec) {
        // an upper half only fits on its lower half, which canPlaceBlockAt never accepts
        if (isTwoHigh(block)) {
            if ((meta & 8) != 0) return world.getBlock(x, y - 1, z) == block;
        }

        if (block instanceof BlockSign) {
            if (block == Blocks.standing_sign && !world.getBlock(x, y - 1, z).getMaterial().isSolid()) return false;
            if (block == Blocks.wall_sign) {
                String sideText = spec.getProperty(CopyableProperty.FACING);
                if (sideText == null) return false;
                ForgeDirection side = ForgeDirection.valueOf(sideText.toUpperCase());
                if (side.offsetY != 0 || side == ForgeDirection.UNKNOWN) return false;

                if (!world.getBlock(x - side.offsetX, y - side.offsetY, z - side.offsetZ).getMaterial().isSolid()) return false;
            }
        }

        if (block instanceof BlockLadder) {
            String sideText = spec.getProperty(CopyableProperty.FACING);
            if (sideText == null) return false;
            ForgeDirection side = ForgeDirection.valueOf(sideText.toUpperCase());
            if (side.offsetY != 0 || side == ForgeDirection.UNKNOWN) return false;
            if (!world.isSideSolid(x - side.offsetX, y, z - side.offsetZ, side)) return false;
        }

        if (block instanceof BlockTorch) {
            String sideText = spec.getProperty(CopyableProperty.FACING);
            if (sideText == null) return false;
            ForgeDirection side = ForgeDirection.valueOf(sideText.toUpperCase()).getOpposite();

            if (side == ForgeDirection.UP) {
                if (
                    !World.doesBlockHaveSolidTopSurface(world, x, y - 1, z) && !world.getBlock(x, y - 1, z).canPlaceTorchOnTop(world, x, y - 1, z)
                ) return false;
            } else {
                if (!world.isSideSolid(x - side.offsetX, y - side.offsetY, z - side.offsetZ, side)) return false;
            }
        }

        if (
            block instanceof BlockLever || block instanceof BlockButton ||
                block instanceof BlockTripWireHook ||
                block instanceof BlockTrapDoor
        ) {
            String sideText = spec.getProperty(CopyableProperty.FACING);
            if (sideText == null) return false;
            ForgeDirection side = ForgeDirection.valueOf(sideText.toUpperCase());
            if (!(block instanceof BlockTrapDoor)) side = side.getOpposite();
            if (!block.canPlaceBlockOnSide(world, x, y, z, side.ordinal())) return false;
        }

        return block.canPlaceBlockAt(world, x, y, z) && InteropConstants.hasMoveSupport(world, block, meta, spec, x, y, z);
    }

    /** Wires and gates drop themselves on the next block update when the block they sit on is missing. */
    protected static boolean hasMultipartSupport(World world, Location s, Location d, Move move) {
        if (!Mods.ForgeMultipart.isModLoaded()) return true;

        if (move.snapshotted()) {
            if (move.state instanceof FMPBlock fmp) {
                return MultipartAnalysisResult.hasSupportAt(fmp.parts(), world, d.x, d.y, d.z);
            } else {
                return true;
            }
        } else {
            return MultipartAnalysisResult.hasSupportAt(s.getWorld().getTileEntity(s.x, s.y, s.z), world, d.x, d.y, d.z);
        }
    }

    protected MovePreview previewMove(Move move) {
        if (move.snapshotted()) {
            if (move.spec == null || move.spec.isAir()) return null;

            Block block = move.spec.getBlock();
            int meta = proxiedWorld.getTransformedMeta(block, move.metadata, move.spec);
            MultipartAnalysisResult.PartData[] fmpParts = (Mods.ForgeMultipart.isModLoaded() && move.state instanceof FMPBlock fmp) ?
                fmp.parts() :
                null;
            return new MovePreview(block, meta, move.spec, fmpParts);
        }

        Location s = move.src;
        Location d = move.dest;
        World sw = s.getWorld();

        if (sw.isAirBlock(s.x, s.y, s.z)) return null;

        int rawMeta = sw.getBlockMetadata(s.x, s.y, s.z);
        BlockSpec spec = BlockSpec.fromBlock(new BlockSpec(), sw, s.x, s.y, s.z);
        if (spec.isAir()) return null;

        MultipartAnalysisResult.PartData[] fmpParts = null;
        int effectiveMeta = rawMeta;

        if (state.config.transform != null) {
            if (Mods.ForgeMultipart.isModLoaded() && BlockMovers.getBlockMover(sw, s.x, s.y, s.z) instanceof FMPBlockMover) {
                fmpParts = previewFmpParts(move);
            } else if (spec.properties != null && !spec.properties.isEmpty()) {
                PendingBlock pendingBlock = spec.instantiate(d.getWorld(), d.x, d.y, d.z);
                pendingBlock.transform(state.config.transform);
                spec = (BlockSpec) pendingBlock.spec;
                effectiveMeta = proxiedWorld.getTransformedMeta(spec.getBlock(), rawMeta, spec);
            }
        }

        return new MovePreview(spec.getBlock(), effectiveMeta, spec, fmpParts);
    }

    @Optional(Mods.Names.FORGE_MULTIPART)
    protected MultipartAnalysisResult.PartData[] previewFmpParts(Move move) {
        Move prevContextMove = moveContext.move;
        boolean prevContextFromSrc = moveContext.fromSrc;

        moveContext.move = move;
        moveContext.fromSrc = true;

        try {
            FMPBlock fmp = FMPBlockMover.INSTANCE.snapshot(moveContext, move.src.getWorld(), move.src.x, move.src.y, move.src.z);
            return fmp.parts();
        } finally {
            moveContext.move = prevContextMove;
            moveContext.fromSrc = prevContextFromSrc;
        }
    }

    protected boolean hasSupportAtDest(World checkWorld, Move move, MovePreview preview) {
        Location s = move.src;
        Location d = move.dest;

        if (!canStayAt(checkWorld, d.x, d.y, d.z, preview.block, preview.meta, preview.spec)) return false;
        if (!Mods.ForgeMultipart.isModLoaded()) return true;
        if (preview.fmpParts != null) { return MultipartAnalysisResult.hasSupportAt(preview.fmpParts, checkWorld, d.x, d.y, d.z); }

        return hasMultipartSupport(checkWorld, s, d, move);
    }

    protected boolean canDestinationClear(Move move, LongSet candidates) {
        if (canPlaceDirectly(move.dest)) return true;
        if (move.src.getWorld() != move.dest.getWorld()) return false;

        Move waiting = movesTable.get(move.destPack);

        return waiting != null && !waiting.snapshotted() && candidates.contains(waiting.pack);
    }

    protected boolean hasOtherHalfIn(Move move, LongSet candidates) {
        Move other = getOtherHalf(move);
        return other == null || candidates.contains(other.pack);
    }

    protected void clearOverlapCaches() {
        allowedOverlaps = null;
        blockedOverlaps = null;
    }

    protected boolean canPlaceDirectly(Location d) {
        World dw = d.getWorld();
        Block targetBlock = dw.getBlock(d.x, d.y, d.z);
        if (targetBlock.getBlockHardness(dw, d.x, d.y, d.z) < 0) return false;

        return switch (state.config.removeMode) {
            case NONE -> targetBlock.isAir(dw, d.x, d.y, d.z);
            case REPLACEABLE -> targetBlock.isReplaceable(dw, d.x, d.y, d.z);
            case ALL -> true;
        };
    }

    /**
     * Whether a block needs another block to stay in place. The blocks it's attached to are removed without telling
     * it, so it has to be moved after them.
     */
    protected static boolean isAttached(Move move) {
        World world = move.src.getWorld();
        int x = move.src.x;
        int y = move.src.y;
        int z = move.src.z;

        Block block = move.snapshotted() ? move.block : world.getBlock(x, y, z);
        int meta = move.snapshotted() ? move.metadata : world.getBlockMetadata(x, y, z);

        if (Mods.ForgeMultipart.isModLoaded()) {
            // only wires, gates and such are attached, microblocks are what they sit on
            if (move.snapshotted()) {
                if (move.state instanceof FMPBlock fmp) { return MultipartAnalysisResult.hasAttachedParts(fmp.parts()); }
            } else {
                TileEntity te = world.getTileEntity(x, y, z);
                if (MultipartAnalysisResult.isMultipart(te)) return MultipartAnalysisResult.hasAttachedParts(te);
            }
        }

        if (InteropConstants.isAttachedBlock(block, meta)) return true;

        Material material = block.getMaterial();

        if (!material.isSolid() && !material.isLiquid() && material != Material.air) return true;

        return block instanceof BlockDoor || block instanceof BlockSign ||
            block instanceof BlockTrapDoor ||
            block instanceof BlockBasePressurePlate ||
            block instanceof BlockBed;
    }

    /** Where the other half of a door, tall plant or bed is from the given half, or null if there's none. */
    protected Move getOtherHalf(Move move) {
        World world = move.src.getWorld();
        int x = move.src.x;
        int y = move.src.y;
        int z = move.src.z;

        Block block = move.snapshotted() ? move.block : world.getBlock(x, y, z);
        int meta = move.snapshotted() ? move.metadata : world.getBlockMetadata(x, y, z);

        int[] offset;

        if (isTwoHigh(block)) {
            offset = new int[] {
                0, (meta & 8) != 0 ? -1 : 1, 0
            };
        } else if (block instanceof BlockBed) {
            int[] toHead = BlockBed.field_149981_a[BlockDirectional.getDirection(meta)];
            int sign = BlockBed.isBlockHeadOfBed(meta) ? -1 : 1;

            offset = new int[] {
                sign * toHead[0], 0, sign * toHead[1]
            };
        } else {
            ForgeDirection half = InteropConstants.getOtherHalf(block, meta);

            if (half == ForgeDirection.UNKNOWN) return null;

            offset = new int[] {
                half.offsetX, half.offsetY, half.offsetZ
            };
        }

        Block otherHalfBlock;

        long otherHalfPackedCoord = CoordinatePacker.pack(x + offset[0], y + offset[1], z + offset[2]);
        Move otherHalfMove = movesTable.get(otherHalfPackedCoord);

        if (otherHalfMove == null) return null; // don't bother

        if (otherHalfMove.snapshotted()) {
            otherHalfBlock = otherHalfMove.block;
        } else {
            otherHalfBlock = world.getBlock(x + offset[0], y + offset[1], z + offset[2]);
        }

        return otherHalfBlock == block ? otherHalfMove : null;
    }

    protected void tryRefundMove(Move move) {
        if (!move.snapshotted()) return;
        if (move.items != null) {
            for (Object2LongMap.Entry<ItemId> item : move.items.object2LongEntrySet()) {
                buildable.pendingItems.merge(item.getKey(), item.getLongValue(), Long::sum);
            }
            move.items.clear();
        }
        if (move.fluids != null) {
            for (Object2LongMap.Entry<FluidId> fluid : move.fluids.object2LongEntrySet()) {
                buildable.pendingFluids.merge(fluid.getKey(), fluid.getLongValue(), Long::sum);
            }
            move.fluids.clear();
        }
    }

    @Optional(Mods.Names.BLOOD_MAGIC)
    protected static boolean allowTelepose(World worldI, World worldF, Location s, Block block1, int meta1, Location d, Block block2, int meta2) {
        TeleposeEvent evt = new TeleposeEvent(
            worldI,
            s.x,
            s.y,
            s.z,
            block1,
            meta1,
            worldF,
            d.x,
            d.y,
            d.z,
            block2,
            meta2
        );
        return !MinecraftForge.EVENT_BUS.post(evt);
    }

    public static class Move {

        public final Location src;
        public final Location dest;
        public final long pack;
        public final long destPack;

        public Object2LongOpenHashMap<ItemId> items;
        public Object2LongOpenHashMap<FluidId> fluids;

        public BlockMover<Object> mover;
        public Object state;
        public Block block;
        public BlockSpec spec;
        public PendingBlock pending;
        public int metadata;
        public boolean validated;

        public Move(Location src, Location dest) {
            this.src = src;
            this.dest = dest;
            this.pack = CoordinatePacker.pack(src.toVec());
            this.destPack = CoordinatePacker.pack(dest.toVec());
        }

        public boolean snapshotted() {
            return mover != null && state != null && pending != null;
        }

        public void snapshot(MoveApplyContext ctx) {
            if (mover != null && state != null && pending != null) return;

            block = src.getWorld().getBlock(src.x, src.y, src.z);
            metadata = src.getWorld().getBlockMetadata(src.x, src.y, src.z);
            mover = (BlockMover<Object>) BlockMovers.getBlockMover(src.getWorld(), src.x, src.y, src.z);
            state = mover.snapshot(ctx, src.getWorld(), src.x, src.y, src.z);

            spec = BlockSpec.fromBlock(new BlockSpec(), src.getWorld(), src.x, src.y, src.z);
            pending = spec.instantiate(dest.getWorld(), dest.x, dest.y, dest.z);

            if (ctx.getConfig().transform != null) {
                pending.transform(ctx.getConfig().transform);
                spec = (BlockSpec) pending.spec;
            }
        }

        public void place(MoveApplyContext ctx, World world) {
            if (mover == null || state == null || pending == null) return;

            mover.place(ctx, world, dest.x, dest.y, dest.z, state);
        }

        public void clearSnapshot() {
            if (!snapshotted()) return;

            mover = null;
            state = null;
            spec = null;
            pending = null;
        }
    }

    public static class FSMMoveApplyContext implements MoveApplyContext {

        public FSMMove fsmMove;
        public Long2ObjectMap<Move> movesTable;
        public AbstractBuildable buildable;
        public Move move;
        public boolean fromSrc;

        public FSMMoveApplyContext(FSMMove fsmMove, Long2ObjectMap<Move> movesTable, AbstractBuildable buildable, Move move) {
            this.fsmMove = fsmMove;
            this.movesTable = movesTable;
            this.buildable = buildable;
            this.move = move;
        }

        @Override
        public World getWorld() {
            return fromSrc ? move.src.getWorld() : move.dest.getWorld();
        }

        @Override
        public int getX() {
            return fromSrc ? move.src.x : move.dest.x;
        }

        @Override
        public int getY() {
            return fromSrc ? move.src.y : move.dest.y;
        }

        @Override
        public int getZ() {
            return fromSrc ? move.src.z : move.dest.z;
        }

        @Override
        public TileEntity getTileEntity() {
            return getWorld().getTileEntity(getX(), getY(), getZ());
        }

        @Override
        public EntityPlayer getRealPlayer() {
            return buildable.player;
        }

        @Override
        public MMConfig getConfig() {
            return fsmMove.state.config;
        }

        @Override
        public boolean tryApplyAction(double complexity) {
            return false;
        }

        @Override
        public void warn(IChatComponent message) {
            if (move == null) return;
            if (move.spec != null) {
                IChatComponent blockNameComponent = move.spec.getChatComponent();
                sendWarningToPlayer(
                    getRealPlayer(),
                    "mm.info.warning.with_block",
                    getX(),
                    getY(),
                    getZ(),
                    blockNameComponent,
                    message
                );
            } else {
                sendWarningToPlayer(
                    getRealPlayer(),
                    "mm.info.warning.only_message",
                    getX(),
                    getY(),
                    getZ(),
                    message
                );
            }
        }

        @Override
        public void error(IChatComponent message) {
            if (move == null) return;
            if (move.spec != null) {
                IChatComponent blockNameComponent = move.spec.getChatComponent();
                sendErrorToPlayer(
                    getRealPlayer(),
                    "mm.info.error.with_block",
                    getX(),
                    getY(),
                    getZ(),
                    blockNameComponent,
                    message
                );
            } else {
                sendErrorToPlayer(
                    getRealPlayer(),
                    "mm.info.error.only_message",
                    getX(),
                    getY(),
                    getZ(),
                    message
                );
            }
        }

        @Override
        public BooleanObjectImmutablePair<List<BigItemStack>> tryConsumeItems(List<BigItemStack> items, int flags) {
            return buildable.tryConsumeItems(items, flags);
        }

        @Override
        public void givePlayerItems(List<BigItemStack> items) {
            buildable.givePlayerItems(items);
        }

        @Override
        public void givePlayerFluids(List<BigFluidStack> fluids) {
            buildable.givePlayerFluids(fluids);
        }

        @Override
        public Map<Object, Object> getMoverState() {
            return fsmMove.getMoverState();
        }

        @Override
        public boolean isInSourceRegion(int x, int y, int z) {
            return fsmMove.isInSourceRegion(x, y, z);
        }

        @Override
        public boolean isPendingForMove(int x, int y, int z) {
            long packedCoord = CoordinatePacker.pack(x, y, z);
            return movesTable.containsKey(packedCoord);
        }
    }

    protected static class MovePreview {

        public final Block block;
        public final int meta;
        public final BlockSpec spec;
        public final MultipartAnalysisResult.PartData[] fmpParts;

        public MovePreview(Block block, int meta, BlockSpec spec, MultipartAnalysisResult.PartData[] fmpParts) {
            this.block = block;
            this.meta = meta;
            this.spec = spec;
            this.fmpParts = fmpParts;
        }
    }

    protected static class OverlapCheck {

        protected final LongOpenHashSet seen = new LongOpenHashSet();
        protected final LongOpenHashSet candidates = new LongOpenHashSet();
        protected final Long2ObjectMap<MovePreview> previews = new Long2ObjectOpenHashMap<>();
        protected final LongArrayFIFOQueue expandQueue = new LongArrayFIFOQueue();
        protected LongArrayList toRemove = new LongArrayList();
        protected final Long2ObjectMap<MovePreview> placedByDest = new Long2ObjectOpenHashMap<>();
        protected LongArrayList remaining = new LongArrayList();
        protected LongArrayList nextRemaining = new LongArrayList();

        protected LongIterator iter;
        protected boolean waveProgressed;

        OverlapCheck(long startPack) {
            expandQueue.enqueue(startPack);
        }
    }

    protected class InterceptedWorld extends World {

        protected final World world;
        protected final LongList deferredChestNotifications = new LongArrayList();
        protected BlockSpec pooledSpec = new BlockSpec();
        protected AbstractBuildable worldBuildable = new AbstractBuildable(player, state, tier);
        protected FSMMoveApplyContext worldMoveContext = new FSMMoveApplyContext(FSMMove.this, movesTable, FSMMove.this.buildable, null);

        public InterceptedWorld(World world) {
            super(new ISaveHandler() {

                @Override
                public void saveWorldInfoWithPlayer(WorldInfo worldInfo, NBTTagCompound nbtTagCompound) {}

                @Override
                public void saveWorldInfo(WorldInfo worldInfo) {}

                @Override
                public WorldInfo loadWorldInfo() {
                    return null;
                }

                @Override
                public IPlayerFileData getSaveHandler() {
                    return null;
                }

                @Override
                public File getMapFileFromName(String mapName) {
                    return null;
                }

                @Override
                public IChunkLoader getChunkLoader(WorldProvider worldProvider) {
                    return null;
                }

                @Override
                public void flush() {}

                @Override
                public void checkSessionLock() {}

                @Override
                public String getWorldDirectoryName() {
                    return null;
                }

                @Override
                public File getWorldDirectory() {
                    return null;
                }
            }, "DUMMY_DIMENSION", world.provider, new WorldSettings(new WorldInfo(new NBTTagCompound())), new Profiler());

            this.rand = new XSTR();
            this.world = world;
            this.chunkProvider = world.getChunkProvider();
            this.worldAccesses = new ArrayList<>();
        }

        @Override
        protected IChunkProvider createChunkProvider() {
            return null;
        }

        /**
         * Intercept setBlock call to {@link AbstractBuildable#removeBlock} first
         * to snapshot blocks that lost their support
         **/
        @Override
        public boolean setBlock(int x, int y, int z, Block block, int meta, int flags) {
            return setBlockInternal(x, y, z, block, meta, flags, false);
        }

        private boolean setBlockInternal(int x, int y, int z, Block block, int meta, int flags, boolean forceMoveRemoval) {
            Move move = null;

            long packedCoord = CoordinatePacker.pack(x, y, z);

            if (world == state.config.coordA.getWorld()) {
                move = movesTable.get(packedCoord);

                // the block this move would have carried was broken mid move, so drop the move instead of
                // snapshotting air and skipping the block being placed here
                if (move != null && !move.snapshotted() && world.isAirBlock(x, y, z)) {
                    movesTable.remove(packedCoord);
                    movesDestTable.remove(move.destPack);
                    move = null;
                }
            }

            boolean isMoveSnapshotted = !forceMoveRemoval && move != null && move.snapshotted();

            if (move != null && !move.snapshotted()) {
                worldMoveContext.move = move;
                worldMoveContext.fromSrc = true;
                move.snapshot(worldMoveContext);
            }

            // Snapshot the other half before removing this block so partner-dependent properties
            // (such as BlockDoor upper half reading facing/open from y - 1) see the intact block.
            Move otherHalfMove = move != null ? getOtherHalf(move) : null;
            boolean shouldRemoveOtherHalf = otherHalfMove != null && !otherHalfMove.snapshotted();
            if (shouldRemoveOtherHalf) {
                worldMoveContext.move = otherHalfMove;
                worldMoveContext.fromSrc = true;
                otherHalfMove.snapshot(worldMoveContext);
            }

            boolean shouldRemoveBlock = (move != null && !isMoveSnapshotted) || block == null || block == Blocks.air;

            if (shouldRemoveBlock) {
                BlockSpec.fromBlock(pooledSpec, world, x, y, z);
            }

            for (EntityItem item : BlockCaptureDrops.stopCapturingDropEntities(world)) {
                // Voids previous dropped items on the same coord when removeBlock will handle the block's drops
                boolean sameCoord = (int) Math.floor(item.posX) == x && (int) Math.floor(item.posY) == y && (int) Math.floor(item.posZ) == z;
                // FMP already removed the part that was dropped once we we got here
                boolean storeItem = !shouldRemoveBlock || !sameCoord || (Mods.ForgeMultipart.isModLoaded() && pooledSpec.getBlock() instanceof BlockMultipart);

                if (storeItem) {
                    storeDroppedItem(item);
                }
            }

            if (shouldRemoveBlock) {
                if (pooledSpec.getBlock() instanceof BlockPistonExtension) onRemovePistonHead(x, y, z);
                worldBuildable.removeBlock(world, x, y, z, pooledSpec, false);

                if (move != null && !isMoveSnapshotted) {
                    for (Object2LongMap.Entry<ItemId> item : worldBuildable.pendingItems.object2LongEntrySet()) {
                        if (move.items == null) move.items = new Object2LongOpenHashMap<>();
                        move.items.merge(item.getKey(), item.getLongValue(), Long::sum);
                    }
                    for (Object2LongMap.Entry<FluidId> fluid : worldBuildable.pendingFluids.object2LongEntrySet()) {
                        if (move.fluids == null) move.fluids = new Object2LongOpenHashMap<>();
                        move.fluids.merge(fluid.getKey(), fluid.getLongValue(), Long::sum);
                    }
                } else {
                    for (Object2LongMap.Entry<ItemId> item : worldBuildable.pendingItems.object2LongEntrySet()) {
                        buildable.pendingItems.merge(item.getKey(), item.getLongValue(), Long::sum);
                    }
                    for (Object2LongMap.Entry<FluidId> fluid : worldBuildable.pendingFluids.object2LongEntrySet()) {
                        buildable.pendingFluids.merge(fluid.getKey(), fluid.getLongValue(), Long::sum);
                    }
                }

                worldBuildable.pendingItems.clear();
                worldBuildable.pendingFluids.clear();
            }

            if (block != null && block != Blocks.air && !(move != null && !isMoveSnapshotted)) {
                LongList prevDefer = ChestNotificationDeferral.pushDefer(deferredChestNotifications);
                boolean success;
                int placeMeta = meta;
                if (state.config.transform != null && world == state.config.coordC.getWorld() && movesDestTable.containsKey(packedCoord)) {
                    Move destMove = movesTable.get(movesDestTable.get(packedCoord));
                    if (destMove != null && destMove.snapshotted() && destMove.spec != null && destMove.spec.getBlock() == block) {
                        placeMeta = proxiedWorld.getTransformedMeta(block, meta, destMove.spec);
                    }
                }
                try {
                    success = world.setBlock(x, y, z, block, placeMeta, flags & ~1);
                } finally {
                    ChestNotificationDeferral.restoreDefer(prevDefer);
                }
                if (!success) {
                    // Keep capturing block drops
                    BlockCaptureDrops.captureDrops(world);
                    return false;
                }
            }

            // Remove the other-half
            if (shouldRemoveOtherHalf) {
                this.setBlockInternal(otherHalfMove.src.x, otherHalfMove.src.y, otherHalfMove.src.z, Blocks.air, 0, 3, true);
            }

            if (world == state.config.coordC.getWorld() && movesDestTable.containsKey(packedCoord)) {
                long moveCoord = movesDestTable.remove(packedCoord);
                Move destMove = movesTable.remove(moveCoord);

                if (destMove != null && destMove.snapshotted()) {
                    // This is the current placing move
                    // apply the PendingBlock properties here

                    Move prevContextMove = moveContext.move;
                    boolean prevContextFromSrc = moveContext.fromSrc;

                    moveContext.move = destMove;
                    moveContext.fromSrc = false;
                    destMove.pending.apply(moveContext, this, true);

                    moveContext.move = prevContextMove;
                    moveContext.fromSrc = prevContextFromSrc;
                }

                Move otherHalfDestMove = destMove != null ? getOtherHalf(destMove) : null;

                if (otherHalfDestMove != null && otherHalfDestMove.snapshotted() && otherHalfDestMove.block == block) {
                    toMove.addFirst(otherHalfDestMove);
                    toMoveAmount++;
                    processMoveBlock();
                }

                movesDestTable.put(packedCoord, moveCoord);
                if (destMove != null) movesTable.put(moveCoord, destMove);
            }

            if ((flags & 1) != 0) {
                this.notifyBlocksOfNeighborChange(x, y, z, block);
            }

            // Keep capturing block drops
            BlockCaptureDrops.captureDrops(world);

            return true;
        }

        @Override
        public void notifyBlockOfNeighborChange(int x, int y, int z, Block block) {
            long packedCoord = CoordinatePacker.pack(x, y, z);
            Move move = world == state.config.coordA.getWorld() ? movesTable.get(packedCoord) : null;

            boolean hasSupport = move == null || move.snapshotted() || hasMultipartSupport(this, move.src, move.src, move);

            if (hasSupport && move != null && !move.snapshotted()) {
                Block existingBlock = world.getBlock(x, y, z);
                int existingMeta = world.getBlockMetadata(x, y, z);
                BlockSpec.fromBlock(pooledSpec, world, x, y, z, existingBlock, existingMeta);
                hasSupport = InteropConstants.hasMoveSupport(this, existingBlock, existingMeta, pooledSpec, x, y, z);
            }

            if (!hasSupport) {
                // check if the player is actually permitted to do the move
                if (
                    !buildable.isEditable(move.src.getWorld(), move.src.x, move.src.y, move.src.z, false) ||
                        !buildable.isEditable(move.dest.getWorld(), move.dest.x, move.dest.y, move.dest.z, true)
                ) {
                    BlockSpec protectedSpec = move.snapshotted() ?
                        move.spec :
                        BlockSpec.fromBlock(pooledSpec, move.src.getWorld(), move.src.x, move.src.y, move.src.z);
                    sendErrorToPlayer(
                        player,
                        "mm.info.error.could_not_move_protected_block.new",
                        move.src.x,
                        move.src.y,
                        move.src.z,
                        protectedSpec.getChatComponent()
                    );
                    shuffledWithoutProgress = 0;
                    tryRefundMove(move);
                    movesTable.remove(move.pack);
                    movesDestTable.remove(move.destPack);
                    hasSupport = true;
                }
            }

            // if this block is missing support, snapshot it then remove it to avoid external disturbance
            if (!hasSupport) {
                this.setBlockToAir(x, y, z);
            } else {
                BlockCaptureDrops.captureDrops(world);

                Block existingBlock = world.getBlock(x, y, z);
                int existingMeta = world.getBlockMetadata(x, y, z);

                try {
                    super.notifyBlockOfNeighborChange(x, y, z, block);
                } finally {
                    for (EntityItem item : BlockCaptureDrops.stopCapturingDropEntities(world)) {
                        boolean coordSame = (int) Math.floor(item.posX) == x && (int) Math.floor(item.posY) == y && (int) Math.floor(item.posZ) == z;
                        // Block like door and bed drops their item after their respective block got removed
                        boolean isTwoHalfBlock = existingBlock instanceof BlockDoor || existingBlock instanceof BlockBed;

                        // somehow this half of a door also drops door on the other half of a door even though the other half is already removed
                        // ;)
                        boolean coordUnder = (int) Math.floor(item.posX) == x && (int) Math.floor(item.posY) == y - 1 && (int) Math.floor(item.posZ) == z;
                        boolean isDoorOtherHalf = existingBlock instanceof BlockDoor && (existingMeta & 8) != 0;

                        if (!(coordSame && isTwoHalfBlock) && !(coordUnder && isDoorOtherHalf)) storeDroppedItem(item);
                    }
                }
            }
        }

        @Override
        public float getSunBrightnessFactor(float p_72967_1_) {
            return world.getSunBrightnessFactor(p_72967_1_);
        }

        @Override
        public BiomeGenBase getBiomeGenForCoords(int aX, int aZ) {
            return world.getBiomeGenForCoords(aX, aZ);
        }

        @Override
        public int getFullBlockLightValue(int aX, int aY, int aZ) {
            return world.getFullBlockLightValue(aX, aY, aZ);
        }

        @Override
        public Block getBlock(int aX, int aY, int aZ) {
            return world.getBlock(aX, aY, aZ);
        }

        @Override
        public int getBlockMetadata(int aX, int aY, int aZ) {
            return world.getBlockMetadata(aX, aY, aZ);
        }

        @Override
        public TileEntity getTileEntity(int aX, int aY, int aZ) {
            return world.getTileEntity(aX, aY, aZ);
        }

        @Override
        public boolean canBlockSeeTheSky(int aX, int aY, int aZ) {
            return world.canBlockSeeTheSky(aX, aY, aZ);
        }

        @Override
        public boolean spawnEntityInWorld(Entity entity) {
            return world.spawnEntityInWorld(entity);
        }

        @Override
        public void setTileEntity(int x, int y, int z, TileEntity tileEntityIn) {
            world.setTileEntity(x, y, z, tileEntityIn);

            if (state.config.transform != null && world == state.config.coordC.getWorld()) {
                long packedCoord = CoordinatePacker.pack(x, y, z);
                if (movesDestTable.containsKey(packedCoord)) {
                    Move destMove = movesTable.get(movesDestTable.get(packedCoord));
                    if (destMove != null && destMove.snapshotted() && destMove.pending != null) {
                        Move prevContextMove = moveContext.move;
                        boolean prevContextFromSrc = moveContext.fromSrc;

                        moveContext.move = destMove;
                        moveContext.fromSrc = false;
                        destMove.pending.applyProperties(moveContext, this);

                        moveContext.move = prevContextMove;
                        moveContext.fromSrc = prevContextFromSrc;
                    }
                }
            }
        }

        @Override
        protected int func_152379_p() {
            return 0;
        }

        @Override
        public Entity getEntityByID(int p_73045_1_) {
            return world.getEntityByID(p_73045_1_);
        }

        @Override
        public void addWorldAccess(IWorldAccess p_72954_1_) {
            world.addWorldAccess(p_72954_1_);
        }

        @Override
        public void removeWorldAccess(IWorldAccess p_72848_1_) {
            world.removeWorldAccess(p_72848_1_);
        }

        @Override
        public void markBlockForUpdate(int p_147471_1_, int p_147471_2_, int p_147471_3_) {
            world.markBlockForUpdate(p_147471_1_, p_147471_2_, p_147471_3_);
        }

        @Override
        public void markBlockRangeForRenderUpdate(int x1, int y1, int z1, int x2, int y2, int z2) {
            world.markBlockRangeForRenderUpdate(x1, y1, z1, x2, y2, z2);
        }

        @Override
        public void func_147479_m(int x, int y, int z) {
            world.func_147479_m(x, y, z);
        }

        @Override
        public void playSoundAtEntity(Entity entity, String soundName, float volume, float pitch) {
            world.playSoundAtEntity(entity, soundName, volume, pitch);
        }

        @Override
        public void playSoundToNearExcept(EntityPlayer player, String soundName, float volume, float pitch) {
            world.playSoundToNearExcept(player, soundName, volume, pitch);
        }

        @Override
        public void playSoundEffect(double x, double y, double z, String soundName, float volume, float pitch) {
            world.playSoundEffect(x, y, z, soundName, volume, pitch);
        }

        @Override
        public void playRecord(String recordName, int x, int y, int z) {
            world.playRecord(recordName, x, y, z);
        }

        @Override
        public void spawnParticle(
            String particleName,
            double x,
            double y,
            double z,
            double velocityX,
            double velocityY,
            double velocityZ
        ) {
            world.spawnParticle(particleName, x, y, z, velocityX, velocityY, velocityZ);
        }

        @Override
        public void playBroadcastSound(int id, int x, int y, int z, int data) {
            world.playBroadcastSound(id, x, y, z, data);
        }

        @Override
        public void playAuxSFXAtEntity(EntityPlayer player, int id, int x, int y, int z, int data) {
            world.playAuxSFXAtEntity(player, id, x, y, z, data);
        }

        protected void flushDeferredChestNotifications(int placedX, int placedY, int placedZ) {
            if (deferredChestNotifications.isEmpty()) return;

            long[] coords = deferredChestNotifications.toLongArray();
            deferredChestNotifications.clear();

            for (long packed : coords) {
                int cx = CoordinatePacker.unpackX(packed);
                int cy = CoordinatePacker.unpackY(packed);
                int cz = CoordinatePacker.unpackZ(packed);
                Block b = this.getBlock(cx, cy, cz);

                if (cx != placedX || cy != placedY || cz != placedZ) {
                    this.notifyBlockChange(cx, cy, cz, b);
                }
                if (b.hasComparatorInputOverride()) {
                    this.func_147453_f(cx, cy, cz, b);
                }
            }
        }

        @Override
        public void scheduleBlockUpdate(int p_147464_1_, int p_147464_2_, int p_147464_3_, Block p_147464_4_, int p_147464_5_) {
            world.scheduleBlockUpdate(p_147464_1_, p_147464_2_, p_147464_3_, p_147464_4_, p_147464_5_);
        }

        @Override
        public boolean isBlockTickScheduledThisTick(int x, int y, int z, Block block) {
            return world.isBlockTickScheduledThisTick(x, y, z, block);
        }

        @Override
        public void scheduleBlockUpdateWithPriority(int x, int y, int z, Block block, int delay, int priority) {
            world.scheduleBlockUpdateWithPriority(x, y, z, block, delay, priority);
        }

        @Override
        public void func_147446_b(int x, int y, int z, Block block, int delay, int priority) {
            world.func_147446_b(x, y, z, block, delay, priority);
        }

        @Override
        public void addBlockEvent(int x, int y, int z, Block blockIn, int eventId, int eventParameter) {
            long packedCoord = CoordinatePacker.pack(x, y, z);
            Move move = world == state.config.coordA.getWorld() ? movesTable.get(packedCoord) : null;

            if (move != null && !move.snapshotted() && blockIn.getMaterial() == Material.piston) return;

            world.addBlockEvent(x, y, z, blockIn, eventId, eventParameter);
        }

        protected void onRemovePistonHead(int x, int y, int z) {
            int meta = getBlockMetadata(x, y, z);

            int i1 = Facing.oppositeSide[BlockPistonExtension.getDirectionMeta(meta)];
            x += Facing.offsetsXForSide[i1];
            y += Facing.offsetsYForSide[i1];
            z += Facing.offsetsZForSide[i1];

            Block block = getBlock(x, y, z);

            if (block == Blocks.piston || block == Blocks.sticky_piston) {
                meta = getBlockMetadata(x, y, z);

                if (BlockPistonBase.isExtended(meta)) {
                    setBlock(x, y, z, Blocks.air, 0, 2);
                }
            }
        }
    }

    /**
     * An extended version of ProxiedWorld where it would also return air block
     * if the target block is the destination of a pending move, or virtually placed/cleared
     * blocks during overlap checks and transformed-metadata probing.
     */
    protected class ProxiedMoveWorld extends ProxiedWorld {

        public LongSet virtualAir;
        public Long2ObjectMap<MovePreview> virtualPlaced;
        public LongSet seenMoves;
        public LongArrayFIFOQueue discoveredMoves;
        public boolean probingMeta;
        public Block probeBlock = Blocks.air;
        public int probeMeta;

        public ProxiedMoveWorld(World world) {
            super(world);
        }

        private void recordDiscovered(long srcPack) {
            if (discoveredMoves != null && seenMoves != null && !seenMoves.contains(srcPack)) {
                discoveredMoves.enqueue(srcPack);
            }
        }

        public int getTransformedMeta(Block block, int rawMeta, BlockSpec spec) {
            if (state.config.transform == null || spec.properties == null || spec.properties.isEmpty()) { return rawMeta; }

            probeBlock = block;
            probeMeta = rawMeta;
            probingMeta = true;

            try {
                Map<String, BlockProperty<?>> props = new Object2ObjectOpenHashMap<>();
                BlockPropertyRegistry.getProperties(this, 0, 0, 0, props);

                for (CopyableProperty property : CopyableProperty.VALUES) {
                    String value = spec.getProperty(property);
                    if (value == null) continue;

                    BlockProperty<?> prop = props.get(property.toString());
                    if (prop == null) continue;

                    try {
                        prop.setValueFromText(this, 0, 0, 0, value);
                    } catch (Exception ignored) {}
                }

                return probeMeta;
            } finally {
                probingMeta = false;
                probeBlock = Blocks.air;
            }
        }

        @Override
        public Block getBlock(int aX, int aY, int aZ) {
            if (probingMeta) { return (aX == 0 && aY == 0 && aZ == 0) ? probeBlock : Blocks.air; }

            if (aX == airX && aY == airY && aZ == airZ) { return Blocks.air; }

            if (this.world == state.config.coordA.getWorld()) {
                long packed = CoordinatePacker.pack(aX, aY, aZ);

                if (virtualPlaced != null) {
                    MovePreview placed = virtualPlaced.get(packed);
                    if (placed != null) return placed.block;
                }

                if (movesDestTable.containsKey(packed)) {
                    recordDiscovered(movesDestTable.get(packed));
                    return Blocks.air;
                }

                if (virtualAir != null) {
                    if (virtualAir.contains(packed)) return Blocks.air;
                    if (movesTable.containsKey(packed)) recordDiscovered(packed);
                }
            }

            return super.getBlock(aX, aY, aZ);
        }

        @Override
        public int getBlockMetadata(int aX, int aY, int aZ) {
            if (probingMeta) { return (aX == 0 && aY == 0 && aZ == 0) ? probeMeta : 0; }

            if (aX == airX && aY == airY && aZ == airZ) return 0;

            if (this.world == state.config.coordA.getWorld()) {
                long packed = CoordinatePacker.pack(aX, aY, aZ);

                if (virtualPlaced != null) {
                    MovePreview placed = virtualPlaced.get(packed);
                    if (placed != null) return placed.meta;
                }

                if (movesDestTable.containsKey(packed)) {
                    recordDiscovered(movesDestTable.get(packed));
                    return 0;
                }

                if (virtualAir != null) {
                    if (virtualAir.contains(packed)) return 0;
                    if (movesTable.containsKey(packed)) recordDiscovered(packed);
                }
            }

            return super.getBlockMetadata(aX, aY, aZ);
        }

        @Override
        public TileEntity getTileEntity(int aX, int aY, int aZ) {
            if (probingMeta) return null;
            if (aX == airX && aY == airY && aZ == airZ) return null;

            if (this.world == state.config.coordA.getWorld()) {
                long packed = CoordinatePacker.pack(aX, aY, aZ);

                if (virtualPlaced != null && virtualPlaced.containsKey(packed)) return null;
                if (movesDestTable.containsKey(packed)) return null;
                if (virtualAir != null && virtualAir.contains(packed)) return null;
            }

            return super.getTileEntity(aX, aY, aZ);
        }

        @Override
        public boolean setBlockMetadataWithNotify(int aX, int aY, int aZ, int aMeta, int aFlags) {
            if (probingMeta && aX == 0 && aY == 0 && aZ == 0) {
                probeMeta = aMeta;
                return true;
            }

            return false;
        }
    }
}
