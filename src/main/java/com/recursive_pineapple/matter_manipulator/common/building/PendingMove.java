package com.recursive_pineapple.matter_manipulator.common.building;

import static com.recursive_pineapple.matter_manipulator.common.utils.MMUtils.sendErrorToPlayer;
import static com.recursive_pineapple.matter_manipulator.common.utils.MMUtils.sendInfoToPlayer;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.block.Block;
import net.minecraft.block.BlockBasePressurePlate;
import net.minecraft.block.BlockBed;
import net.minecraft.block.BlockDirectional;
import net.minecraft.block.BlockDoor;
import net.minecraft.block.BlockDoublePlant;
import net.minecraft.block.BlockSign;
import net.minecraft.block.BlockTrapDoor;
import net.minecraft.block.material.Material;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;
import net.minecraft.world.chunk.IChunkProvider;

import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.ForgeDirection;

import com.recursive_pineapple.matter_manipulator.GlobalMMConfig.BuildingConfig;
import com.recursive_pineapple.matter_manipulator.asm.Optional;
import com.recursive_pineapple.matter_manipulator.common.building.fsm.FSMMove;
import com.recursive_pineapple.matter_manipulator.common.building.movers.BlockMover;
import com.recursive_pineapple.matter_manipulator.common.building.movers.BlockMovers;
import com.recursive_pineapple.matter_manipulator.common.items.manipulator.ItemMatterManipulator.ManipulatorTier;
import com.recursive_pineapple.matter_manipulator.common.items.manipulator.Location;
import com.recursive_pineapple.matter_manipulator.common.items.manipulator.MMConfig;
import com.recursive_pineapple.matter_manipulator.common.items.manipulator.MMState;
import com.recursive_pineapple.matter_manipulator.common.networking.SoundResource;
import com.recursive_pineapple.matter_manipulator.common.utils.MMUtils;
import com.recursive_pineapple.matter_manipulator.common.utils.Mods;
import com.recursive_pineapple.matter_manipulator.common.utils.Mods.Names;
import com.recursive_pineapple.matter_manipulator.mixin.BlockCaptureDrops;

import WayofTime.alchemicalWizardry.api.event.TeleposeEvent;
import it.unimi.dsi.fastutil.Pair;

/**
 * Handles all moving logic.
 *
 * @Deprecated see {@link FSMMove}
 */
@Deprecated
public class PendingMove extends AbstractBuildable implements IBuildable {

    public Deque<Pair<Location, Location>> moves = null;
    private final long airFilterBudgetNanos;
    private int airFilterRemaining;
    /** How many moves haven't been looked at yet. Attached blocks wait until every other block went through. */
    private int firstPassRemaining = -1;

    private int moveOffsetX, moveOffsetY, moveOffsetZ;
    private int srcMinX, srcMinY, srcMinZ, srcMaxX, srcMaxY, srcMaxZ;

    /** State that block movers carry from remove() to place(), keyed by the removed block's state object. */
    private final Map<Object, Object> moverState = new IdentityHashMap<>();

    public PendingMove(EntityPlayer player, MMState state, ManipulatorTier tier) {
        super(player, state, tier);
        this.airFilterBudgetNanos = BuildingConfig.airFilterBudgetMicros * 1_000L;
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

    @Override
    public void tryPlaceBlocks(ItemStack stack, EntityPlayer player) {
        resetWarnings();
        refillPower(stack);

        if (moves == null) {
            initMoves();
            airFilterRemaining = airFilterBudgetNanos > 0 ? moves.size() : 0;
        }

        World world = player.worldObj;
        filterSourceAir(world);
        if (airFilterRemaining > 0) {
            sendInfoToPlayer(player, "mm.info.process_move", 0, moves.size());
            return;
        }

        if (firstPassRemaining < 0) firstPassRemaining = moves.size();

        BlockSpec source = new BlockSpec();
        BlockSpec target = new BlockSpec();
        ProxiedWorld proxy = new ProxiedWorld(world);

        int ops = 0;
        for (int attempts = Math.min(tier.placeSpeed, moves.size()); attempts > 0; attempts--) {
            Pair<Location, Location> move = moves.getLast();

            Location s = move.left();
            Location d = move.right();

            boolean firstPass = firstPassRemaining > 0;
            if (firstPass) firstPassRemaining--;

            if (world.isAirBlock(s.x, s.y, s.z)) {
                moves.removeLast();
                continue;
            }

            // torches, wires and the like go last, so that their support is already in place at the destination
            if (firstPass && isAttached(world, s.x, s.y, s.z)) {
                moves.addFirst(moves.removeLast());
                continue;
            }

            // if either block is protected, ignore them completely and print a warning
            if (!isEditable(world, s.x, s.y, s.z, false) || !isEditable(world, d.x, d.y, d.z, true)) {
                sendErrorToPlayer(
                    player,
                    "mm.info.error.could_not_move_protected_block.new",
                    s.x,
                    s.y,
                    s.z,
                    source.getChatComponent()
                );
                moves.removeLast();
                continue;
            }

            source = BlockSpec.fromBlock(source, world, s.x, s.y, s.z);

            if (source.isAir()) {
                moves.removeLast();
                continue;
            }

            if (world.getBlock(s.x, s.y, s.z).getBlockHardness(world, s.x, s.y, s.z) < 0) {
                sendErrorToPlayer(
                    player,
                    "mm.info.error.could_not_move_invulnerable_block.new",
                    s.x,
                    s.y,
                    s.z,
                    source.getChatComponent()
                );
                moves.removeLast();
                continue;
            }

            target = BlockSpec.fromBlock(target, world, d.x, d.y, d.z);

            // check if we can remove the existing target block
            if (!canReplace(world, d, target)) {
                sendErrorToPlayer(
                    player,
                    "mm.info.error.could_not_move_blocked_block.new",
                    d.x,
                    d.y,
                    d.z,
                    source.getChatComponent()
                );
                moves.removeLast();
                continue;
            }

            int[] otherHalf = getOtherHalf(world, s.x, s.y, s.z);
            Block sourceBlock = world.getBlock(s.x, s.y, s.z);
            MoveResult result = tryMove(stack, world, proxy, s, source, d, target);
            if (result == MoveResult.WAIT) {
                moves.addFirst(moves.removeLast());
                continue;
            }
            if (result == MoveResult.NO_POWER) {
                sendErrorToPlayer(player, "mm.info.error.out_of_eu");
                if (firstPass) firstPassRemaining++;
                break;
            }

            boolean moved = result == MoveResult.MOVED;

            if (!moved) {
                sendErrorToPlayer(
                    player,
                    "mm.info.error.could_not_move_block.new",
                    s.x,
                    s.y,
                    s.z,
                    source.getChatComponent()
                );
            }

            playSound(world, s.x, s.y, s.z, SoundResource.MOB_ENDERMEN_PORTAL);
            playSound(world, d.x, d.y, d.z, SoundResource.MOB_ENDERMEN_PORTAL);

            moves.removeLast();
            ops++;

            // one half breaks on the next block update without the other, so the other one follows right away
            if (moved && otherHalf != null) {
                int ox = s.x + otherHalf[0], oy = s.y + otherHalf[1], oz = s.z + otherHalf[2];

                if (isInSourceRegion(ox, oy, oz) && world.getBlock(ox, oy, oz) == sourceBlock) {
                    moves.addLast(
                        Pair.of(
                            new Location(s.worldId, ox, oy, oz),
                            new Location(d.worldId, d.x + otherHalf[0], d.y + otherHalf[1], d.z + otherHalf[2])
                        )
                    );
                    attempts++;
                }
            }
        }

        playSounds();
        actuallyGivePlayerStuff();

        if (ops > 0 || !moves.isEmpty()) {
            sendInfoToPlayer(
                player,
                "mm.info.process_move",
                ops,
                moves.size()
            );
        } else if (moves.isEmpty()) {
            sendInfoToPlayer(
                player,
                "mm.info.finished_move"
            );
        }
    }

    @Override
    public void onStopped() {

    }

    /**
     * Whether a block needs another block to stay in place. The blocks it's attached to are removed without telling
     * it, so it has to be moved after them.
     */
    public static boolean isAttached(World world, int x, int y, int z) {
        Block block = world.getBlock(x, y, z);
        if (Mods.Translocators.isModLoaded() && TranslocatorMove.isTranslocator(block)) return true;

        if (Mods.ForgeMultipart.isModLoaded()) {
            TileEntity te = world.getTileEntity(x, y, z);

            // only wires, gates and such are attached, microblocks are what they sit on
            if (MultipartAnalysisResult.isMultipart(te)) return MultipartAnalysisResult.hasAttachedParts(te);
        }

        if (InteropConstants.isAttachedBlock(block, world.getBlockMetadata(x, y, z))) return true;

        Material material = block.getMaterial();

        if (!material.isSolid() && !material.isLiquid() && material != Material.air) return true;

        return block instanceof BlockDoor || block instanceof BlockSign ||
            block instanceof BlockTrapDoor ||
            block instanceof BlockBasePressurePlate ||
            block instanceof BlockBed;
    }

    private static boolean isTwoHigh(Block block) {
        return block instanceof BlockDoor || block instanceof BlockDoublePlant;
    }

    /** Where the other half of a door, tall plant or bed is from the given half, or null if there's none. */
    public static int[] getOtherHalf(World world, int x, int y, int z) {
        Block block = world.getBlock(x, y, z);
        int meta = world.getBlockMetadata(x, y, z);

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

        return world.getBlock(x + offset[0], y + offset[1], z + offset[2]) == block ? offset : null;
    }

    /** Whether the source block can be at the destination. */
    public static boolean canStayAt(World world, Location s, Location d, ImmutableBlockSpec source) {
        // the spec may be a copyAs substitute, the real block is in the world
        Block block = world.getBlock(s.x, s.y, s.z);

        // an upper half only fits on its lower half, which canPlaceBlockAt never accepts
        if (isTwoHigh(block) && (world.getBlockMetadata(s.x, s.y, s.z) & 8) != 0) { return world.getBlock(d.x, d.y - 1, d.z) == block; }

        return block.canPlaceBlockAt(world, d.x, d.y, d.z) && InteropConstants.hasSupport(world, source, d.x, d.y, d.z);
    }

    /** Wires and gates drop themselves on the next block update when the block they sit on is missing. */
    public static boolean hasMultipartSupport(World world, Location s, Location d) {
        if (!Mods.ForgeMultipart.isModLoaded()) return true;

        return MultipartAnalysisResult.hasSupportAt(world.getTileEntity(s.x, s.y, s.z), world, d.x, d.y, d.z);
    }

    /**
     * The movers remove blocks without block updates. Attached blocks in the source region are moved later and must
     * not notice that their support is gone, everything else gets its update here.
     */
    private static void notifyRemoval(PendingMove pendingMove, World world, int x, int y, int z, Block removed) {
        for (ForgeDirection dir : ForgeDirection.VALID_DIRECTIONS) {
            int nx = x + dir.offsetX, ny = y + dir.offsetY, nz = z + dir.offsetZ;

            if (pendingMove != null && pendingMove.isInSourceRegion(nx, ny, nz) && isAttached(world, nx, ny, nz)) continue;

            world.notifyBlockOfNeighborChange(nx, ny, nz, removed);
        }
    }

    private void filterSourceAir(World world) {
        if (airFilterRemaining == 0) return;

        IChunkProvider chunkProvider = world.getChunkProvider();
        long start = System.nanoTime();
        do {
            Pair<Location, Location> move = moves.getLast();
            Location source = move.left();
            boolean sourceAir = chunkProvider.chunkExists(source.x >> 4, source.z >> 4) &&
                world.isAirBlock(source.x, source.y, source.z);

            moves.removeLast();
            if (!sourceAir) moves.addFirst(move);
            airFilterRemaining--;
        } while (airFilterRemaining > 0 && System.nanoTime() - start < airFilterBudgetNanos);
    }

    public void initMoves() {
        moves = new ArrayDeque<>();

        Location startA = state.config.coordA;
        Location startB = state.config.coordB;
        Location dest = state.config.coordC;

        MMConfig.VoxelAABB cut = new MMConfig.VoxelAABB(startA.toVec(), startB.toVec());
        MMConfig.VoxelAABB paste = cut.clone().moveOrigin(dest.toVec());

        if (cut.toBoundingBox().intersectsWith(paste.toBoundingBox())) {
            MMUtils.sendErrorToPlayer(player, "mm.info.error.move_overlapping");
            return;
        }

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

        int worldId = startA.worldId;

        moveOffsetX = dest.x - startA.x;
        moveOffsetY = dest.y - startA.y;
        moveOffsetZ = dest.z - startA.z;
        srcMinX = minX;
        srcMinY = minY;
        srcMinZ = minZ;
        srcMaxX = maxX;
        srcMaxY = maxY;
        srcMaxZ = maxZ;

        for (int y = minY; y <= maxY; y++) {
            for (int x = minX; x <= maxX; x++) {
                for (int z = minZ; z <= maxZ; z++) {
                    int dX = x - x1;
                    int dY = y - y1;
                    int dZ = z - z1;

                    moves.add(
                        Pair.of(
                            new Location(worldId, x, y, z),
                            new Location(worldId, dest.x + dX, dest.y + dY, dest.z + dZ)
                        )
                    );
                }
            }
        }
    }

    public boolean canReplace(World world, Location d, BlockSpec target) {
        Block block = target.getBlock();
        if (block.getBlockHardness(world, d.x, d.y, d.z) < 0) return false;
        return switch (state.config.removeMode) {
            case NONE -> block.isAir(world, d.x, d.y, d.z);
            case REPLACEABLE -> block.isReplaceable(world, d.x, d.y, d.z);
            case ALL -> true;
        };
    }

    public enum MoveResult {
        MOVED,
        WAIT,
        NO_POWER,
        BLOCKED
    }

    public MoveResult tryMove(ItemStack stack, World world, ProxiedWorld proxy, Location s, BlockSpec source, Location d, BlockSpec target) {
        proxy.airX = d.x;
        proxy.airY = d.y;
        proxy.airZ = d.z;
        if (!inRange(player, tier, s.x, s.y, s.z) || !inRange(player, tier, d.x, d.y, d.z)) return MoveResult.BLOCKED;
        if (!canStayAt(proxy, s, d, source) || !hasMultipartSupport(proxy, s, d)) return MoveResult.WAIT;
        if (!canReplace(world, d, target)) return MoveResult.BLOCKED;
        List<TranslocatorMove> attachments = new ArrayList<>();
        if (Mods.Translocators.isModLoaded() && !TranslocatorMove.prepare(this, world, s, d, attachments)) return MoveResult.BLOCKED;
        if (!canTelepose(world, s, source, d, target)) return MoveResult.BLOCKED;

        double cost = moveCost(world, s, source) + moveCost(world, d, target);
        for (TranslocatorMove attachment : attachments)
            cost += attachment.cost;
        if (!tryConsumePlacementPower(stack, cost)) return MoveResult.NO_POWER;
        if (!target.isAir()) removeBlock(world, d.x, d.y, d.z, target);
        try {
            for (TranslocatorMove attachment : attachments)
                attachment.detach();
            for (TranslocatorMove attachment : attachments)
                attachment.removeEmpty(this, world);
            boolean moved = swapBlocks(this, world, s, d);
            // A face can depend on more than one branch of the same chain.
            for (TranslocatorMove attachment : attachments)
                attachment.placeBlock(world);
            for (TranslocatorMove attachment : attachments) {
                if (!attachment.installFaces(world)) moved = false;
            }
            return moved ? MoveResult.MOVED : MoveResult.BLOCKED;
        } finally {
            for (TranslocatorMove attachment : attachments)
                attachment.refund(this);
        }
    }

    // 'borrowed' from
    // https://github.com/GTNewHorizons/BloodMagic/blob/master/src/main/java/WayofTime/alchemicalWizardry/common/block/BlockTeleposer.java#L158
    public static boolean moveBlock(
        PendingMove pendingMove,
        World world,
        Location s,
        BlockSpec spec1,
        Location d,
        BlockSpec spec2
    ) {
        return canTelepose(world, s, spec1, d, spec2) && swapBlocks(pendingMove, world, s, d);
    }

    static boolean canTelepose(World world, Location s, BlockSpec source, Location d, BlockSpec target) {
        if (!Mods.BloodMagic.isModLoaded()) return true;
        World from = world.provider.dimensionId == s.worldId ? world : s.getWorld();
        World to = world.provider.dimensionId == d.worldId ? world : d.getWorld();
        return allowTelepose(from, to, s, source, d, target);
    }

    @SuppressWarnings("unchecked")
    private static boolean swapBlocks(PendingMove pendingMove, World world, Location s, Location d) {
        World worldS = world.provider.dimensionId == s.worldId ? world : s.getWorld();
        int sx = s.x;
        int sy = s.y;
        int sz = s.z;
        World worldD = world.provider.dimensionId == d.worldId ? world : d.getWorld();
        int dx = d.x;
        int dy = d.y;
        int dz = d.z;

        Block blockS = worldS.getBlock(sx, sy, sz);
        Block blockD = worldD.getBlock(dx, dy, dz);

        if (blockS.equals(Blocks.air) && blockD.equals(Blocks.air)) return false;

        BlockMover<Object> source = (BlockMover<Object>) BlockMovers.getBlockMover(worldS, sx, sy, sz);
        BlockMover<Object> dest = (BlockMover<Object>) BlockMovers.getBlockMover(worldD, dx, dy, dz);

        try {
            BlockCaptureDrops.captureDrops(worldS);
            if (worldS != worldD) BlockCaptureDrops.captureDrops(worldD);

            Object sourceState = source.remove(pendingMove, worldS, sx, sy, sz);
            Object destState = dest.remove(pendingMove, worldD, dx, dy, dz);

            source.place(pendingMove, worldD, dx, dy, dz, sourceState);
            dest.place(pendingMove, worldS, sx, sy, sz, destState);
        } finally {
            keepOtherDrops(worldS, BlockCaptureDrops.stopCapturingDropEntities(worldS), s, d);
            if (worldS != worldD) keepOtherDrops(worldD, BlockCaptureDrops.stopCapturingDropEntities(worldD), s, d);
        }

        // after the capture, so that whatever pops off outside the moved region drops normally
        if (worldS.isAirBlock(sx, sy, sz)) notifyRemoval(pendingMove, worldS, sx, sy, sz, blockS);

        return true;
    }

    /**
     * The moved blocks keep what they hold, so what they dropped while being removed is deleted. Anything else that
     * dropped, like a neighbour popping off, goes into the world.
     */
    private static void keepOtherDrops(World world, List<EntityItem> drops, Location s, Location d) {
        for (EntityItem drop : drops) {
            if (isInsideBlock(drop, s) || isInsideBlock(drop, d)) continue;

            world.spawnEntityInWorld(drop);
        }
    }

    private static boolean isInsideBlock(EntityItem drop, Location block) {
        double margin = 0.05;

        return drop.posX >= block.x - margin && drop.posX <= block.x + 1 + margin &&
            drop.posY >= block.y - margin &&
            drop.posY <= block.y + 1 + margin &&
            drop.posZ >= block.z - margin &&
            drop.posZ <= block.z + 1 + margin;
    }

    @Optional(Names.BLOOD_MAGIC)
    private static boolean allowTelepose(World worldI, World worldF, Location s, BlockSpec spec1, Location d, BlockSpec spec2) {
        TeleposeEvent evt = new TeleposeEvent(
            worldI,
            s.x,
            s.y,
            s.z,
            spec1.getBlock(),
            spec2.getBlockMeta(),
            worldF,
            d.x,
            d.y,
            d.z,
            spec2.getBlock(),
            spec2.getBlockMeta()
        );
        return !MinecraftForge.EVENT_BUS.post(evt);
    }
}
