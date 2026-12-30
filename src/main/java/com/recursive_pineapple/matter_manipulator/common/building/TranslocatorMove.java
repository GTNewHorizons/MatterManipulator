package com.recursive_pineapple.matter_manipulator.common.building;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.block.Block;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;

import net.minecraftforge.common.util.ForgeDirection;
import net.minecraftforge.fluids.IFluidHandler;

import com.recursive_pineapple.matter_manipulator.common.items.manipulator.Location;

import codechicken.translocator.BlockTranslocator;
import codechicken.translocator.TileLiquidTranslocator;
import codechicken.translocator.TileTranslocator;
import codechicken.translocator.Translocator;

/** Unlike multipart wires, translocators harvest unsupported faces on every server tick. */
final class TranslocatorMove {

    private final TileTranslocator source;
    private final Location from;
    private final Location dest;
    private final BlockSpec target;
    private final ForgeDirection supportSide;
    private TileTranslocator destination;
    private final NBTTagCompound[] faces = new NBTTagCompound[6];
    private final List<ItemStack> drops = new ArrayList<>();
    private boolean detached;
    final double cost;

    static boolean isTranslocator(Block block) {
        return block == Translocator.blockTranslocator;
    }

    private TranslocatorMove(
        TileTranslocator source,
        Location from,
        Location dest,
        BlockSpec target,
        TileTranslocator partial,
        ForgeDirection supportSide,
        double cost
    ) {
        this.source = source;
        this.from = from;
        this.dest = dest;
        this.target = target;
        this.destination = partial;
        this.supportSide = supportSide;
        this.cost = cost;
    }

    static boolean prepare(PendingMove move, World world, Location s, Location d, List<TranslocatorMove> moves) {
        TileEntity support = world.getTileEntity(s.x, s.y, s.z);
        if (support instanceof TileTranslocator tile) {
            // Only standalone translocators reach their own queue entry. Never overwrite a partially moved tile.
            for (ForgeDirection side : ForgeDirection.VALID_DIRECTIONS) {
                if (tile.attachments[side.ordinal()] == null) continue;
                if (inside(move, s, side) || !supported(world, d, side, tile)) return false;
            }
        }
        if (!(support instanceof IInventory || support instanceof IFluidHandler)) return true;
        Map<TileTranslocator, TranslocatorMove> planned = new IdentityHashMap<>();
        if (!collect(move, world, s, d, moves, planned)) return false;
        // A fluid translocator is itself a tank. Walk each dependent tile once, including branching chains.
        for (int i = 0; i < moves.size(); i++) {
            TranslocatorMove parent = moves.get(i);
            if (parent.source instanceof TileLiquidTranslocator && !collect(move, world, parent.from, parent.dest, moves, planned)) return false;
        }
        return true;
    }

    private static boolean collect(
        PendingMove move,
        World world,
        Location s,
        Location d,
        List<TranslocatorMove> moves,
        Map<TileTranslocator, TranslocatorMove> planned
    ) {
        for (ForgeDirection dir : ForgeDirection.VALID_DIRECTIONS) {
            if (!inside(move, s, dir)) continue;
            int x = s.x + dir.offsetX, y = s.y + dir.offsetY, z = s.z + dir.offsetZ;
            if (!world.blockExists(x, y, z) || !(world.getTileEntity(x, y, z) instanceof TileTranslocator tile)) continue;
            int face = dir.getOpposite().ordinal();
            if (tile.attachments[face] == null) continue;
            TranslocatorMove previous = planned.get(tile);
            if (previous != null) {
                if (!previous.addFace(face)) return false;
                continue;
            }
            Location from = new Location(world, x, y, z);
            Location to = d.clone().offset(dir);
            if (
                !AbstractBuildable.inRange(move.player, move.tier, x, y, z) ||
                    !AbstractBuildable.inRange(move.player, move.tier, to.x, to.y, to.z) ||
                    !world.blockExists(to.x, to.y, to.z) ||
                    !move.isEditable(world, from.x, from.y, from.z, false) ||
                    !move.isEditable(world, to.x, to.y, to.z, true)
            ) return false;

            BlockSpec source = BlockSpec.fromBlock(null, world, from.x, from.y, from.z);
            BlockSpec target = BlockSpec.fromBlock(null, world, to.x, to.y, to.z);
            if (source.getBlock().getBlockHardness(world, x, y, z) < 0) return false;
            // After a restart the destination faces, not a previous PendingMove, are the record of progress.
            TileEntity existing = world.getTileEntity(to.x, to.y, to.z);
            TileTranslocator partial = tile.getClass().isInstance(existing) ? (TileTranslocator) existing : null;
            if (partial == null ? !move.canReplace(world, to, target) : !isContinuation(move, world, from, to, partial)) return false;
            if (!PendingMove.canTelepose(world, from, source, to, target)) return false;

            double cost = partial == null ? move.moveCost(world, from, source) + move.moveCost(world, to, target) : 0;
            TranslocatorMove transfer = new TranslocatorMove(tile, from, to, target, partial, dir.getOpposite(), cost);
            // Other selected supports carry their own faces, possibly several ticks later.
            for (ForgeDirection side : ForgeDirection.VALID_DIRECTIONS) {
                int i = side.ordinal();
                if (tile.attachments[i] == null) continue;
                if (side != dir.getOpposite()) {
                    if (inside(move, from, side)) continue;
                    if (!supported(world, to, side, tile)) return false;
                }
                if (!transfer.addFace(i)) return false;
            }
            planned.put(tile, transfer);
            moves.add(transfer);
        }
        return true;
    }

    private static boolean isContinuation(PendingMove move, World world, Location from, Location to, TileTranslocator partial) {
        for (ForgeDirection side : ForgeDirection.VALID_DIRECTIONS) {
            if (partial.attachments[side.ordinal()] == null || !inside(move, from, side)) continue;
            Location oldSupport = from.clone().offset(side);
            if (
                world.blockExists(oldSupport.x, oldSupport.y, oldSupport.z) && world.isAirBlock(oldSupport.x, oldSupport.y, oldSupport.z) &&
                    supported(world, to, side, partial)
            ) return true;
        }
        return false;
    }

    private boolean addFace(int side) {
        if (destination != null && destination.attachments[side] != null) return false;
        faces[side] = source.attachments[side].write(new NBTTagCompound());
        drops.addAll(source.attachments[side].getDrops());
        if (source instanceof TileLiquidTranslocator liquid) {
            ItemStack pump = TranslocatorAnalysisResult.getPump(liquid.custom_fluid_rates[side]);
            if (pump != null) drops.add(pump);
        }
        return true;
    }

    private static boolean inside(PendingMove move, Location pos, ForgeDirection side) {
        return move.isInSourceRegion(pos.x + side.offsetX, pos.y + side.offsetY, pos.z + side.offsetZ);
    }

    private static boolean supported(World world, Location pos, ForgeDirection side, TileTranslocator tile) {
        return world.blockExists(pos.x + side.offsetX, pos.y + side.offsetY, pos.z + side.offsetZ) &&
            BlockTranslocator.canExistOnSide(world, pos.x, pos.y, pos.z, side.ordinal(), tile instanceof TileLiquidTranslocator ? 1 : 0);
    }

    void detach() {
        // harvestPart removes the last face with a neighbor update. Detach the entire chain before sending any.
        for (int i = 0; i < faces.length; i++) {
            if (faces[i] == null) continue;
            if (source instanceof TileLiquidTranslocator liquid) liquid.custom_fluid_rates[i] = 0;
            source.attachments[i] = null;
        }
        detached = true;
    }

    void removeEmpty(PendingMove move, World world) {
        if (destination == null && !target.isAir()) move.removeBlock(world, dest.x, dest.y, dest.z, target);
        for (var face : source.attachments) {
            if (face == null) continue;
            source.markDirty();
            world.markBlockForUpdate(from.x, from.y, from.z);
            return;
        }
        world.setBlockToAir(from.x, from.y, from.z);
    }

    void placeBlock(World world) {
        if (destination != null || !supported(world, dest, supportSide, source)) return;
        int x = dest.x, y = dest.y, z = dest.z;
        int meta = source instanceof TileLiquidTranslocator ? 1 : 0;
        if (!world.isAirBlock(x, y, z) || !world.setBlock(x, y, z, Translocator.blockTranslocator, meta, 2)) return;
        if (world.getTileEntity(x, y, z) instanceof TileTranslocator tile) destination = tile;
    }

    boolean installFaces(World world) {
        int x = dest.x, y = dest.y, z = dest.z;
        if (destination == null || world.getTileEntity(x, y, z) != destination) return false;
        for (ForgeDirection side : ForgeDirection.VALID_DIRECTIONS) {
            if (faces[side.ordinal()] != null && !supported(world, dest, side, source)) return false;
        }
        for (int i = 0; i < faces.length; i++) {
            if (faces[i] == null) continue;
            destination.createAttachment(i);
            destination.attachments[i].read(faces[i]);
        }
        detached = false;
        destination.markDirty();
        world.markBlockForUpdate(x, y, z);
        world.notifyBlocksOfNeighborChange(x, y, z, Translocator.blockTranslocator);
        return true;
    }

    void refund(PendingMove move) {
        if (detached) move.givePlayerItems(drops.toArray(new ItemStack[0]));
    }
}
