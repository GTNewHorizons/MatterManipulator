package com.recursive_pineapple.matter_manipulator.common.building.movers;

import java.util.Map;

import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;

import net.minecraftforge.common.util.ForgeDirection;

import com.gtnewhorizon.gtnhlib.util.CoordinatePacker;
import com.gtnewhorizon.gtnhlib.util.data.ImmutableBlockMeta;
import com.recursive_pineapple.matter_manipulator.common.building.AbstractBuildable;
import com.recursive_pineapple.matter_manipulator.common.building.BlockSpec;
import com.recursive_pineapple.matter_manipulator.common.building.InteropConstants;
import com.recursive_pineapple.matter_manipulator.common.items.manipulator.Transform;

import org.joml.Vector3i;

import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongList;
import thaumcraft.common.config.ConfigBlocks;
import thaumcraft.common.tiles.TileArcaneFurnace;
import thaumcraft.common.tiles.TileArcaneFurnaceNozzle;

public class ArcaneFurnaceBlockMover extends StructurePartBlockMover {

    public static final ArcaneFurnaceBlockMover INSTANCE = new ArcaneFurnaceBlockMover();

    private static final Object ARCANE_FURNACES_KEY = new Object();
    private static final Object SNAPSHOTTED_FURNACE_BLOCKS_KEY = new Object();
    private static final String OLD_POS_TAG = "mm_old_pos";

    @Override
    public boolean canMove(World world, int x, int y, int z) {
        return world.getBlock(x, y, z) == ConfigBlocks.blockArcaneFurnace;
    }

    @Override
    public StandardBlock snapshot(MoveApplyContext ctx, World world, int x, int y, int z) {
        long oldPos = CoordinatePacker.pack(x, y, z);
        MemberRef memberRef = getMemberRef(ctx, oldPos);

        if (memberRef == null) {
            memberRef = trySnapshotFurnace(ctx, world, x, y, z, oldPos);
        }

        if (memberRef != null) {
            int meta = world.getBlockMetadata(x, y, z);
            // Swap to part with temp meta 1: 1.7.10 writes new meta before breakBlock(), and Thaumcraft
            // checks world.getBlockMetadata == 0 instead of oldMeta (which would trigger restoreBlocks()).
            ImmutableBlockMeta part = InteropConstants.getPart(ConfigBlocks.blockArcaneFurnace, meta);
            world.setBlock(x, y, z, part.getBlock(), 1, 2);
            world.setBlockMetadataWithNotify(x, y, z, part.getBlockMeta(), 2);

            NBTTagCompound marker = new NBTTagCompound();
            marker.setLong(OLD_POS_TAG, oldPos);
            return new StandardBlock(ConfigBlocks.blockArcaneFurnace, meta, marker);
        }

        // Partial selection or no core found: empty any adjacent core and unform as parts.
        for (int dx = -1; dx <= 1; dx++) {
            for (int dy = -1; dy <= 1; dy++) {
                for (int dz = -1; dz <= 1; dz++) {
                    int cx = x + dx;
                    int cy = y + dy;
                    int cz = z + dz;
                    if (world.getTileEntity(cx, cy, cz) instanceof TileArcaneFurnace core) {
                        emptyCore(ctx, core);
                        if (ctx.isInSourceRegion(cx, cy, cz)) {
                            // Clear with temp meta 1 to skip Blaze spawn and restoreBlocks().
                            world.removeTileEntity(cx, cy, cz);
                            world.setBlockMetadataWithNotify(cx, cy, cz, 1, 2);
                            world.setBlock(cx, cy, cz, Blocks.air, 1, 2);
                            world.setBlockMetadataWithNotify(cx, cy, cz, 0, 2);
                        }
                    }
                }
            }
        }

        return super.snapshot(ctx, world, x, y, z);
    }

    @Override
    public void place(MoveApplyContext ctx, World world, int x, int y, int z, StandardBlock state) {
        if (state.block() == ConfigBlocks.blockArcaneFurnace) {
            world.setBlock(x, y, z, state.block(), state.meta(), 2);

            NBTTagCompound marker = state.tileData();
            if (marker != null && marker.hasKey(OLD_POS_TAG)) {
                MemberRef memberRef = getMemberRef(ctx, marker.getLong(OLD_POS_TAG));
                if (memberRef != null) {
                    PendingArcaneFurnace furnace = memberRef.furnace;
                    Vector3i rel = new Vector3i(memberRef.relX, memberRef.relY, memberRef.relZ);
                    Transform transform = ctx.getConfig().transform;
                    if (transform != null) {
                        transform.apply(rel);
                    }
                    furnace.recordPlacedShell(
                        ctx.getWorld(),
                        x - rel.x,
                        y - rel.y,
                        z - rel.z,
                        x,
                        y,
                        z
                    );
                }
            }
            return;
        }

        super.place(ctx, world, x, y, z, state);
    }

    public static void finishArcaneFurnaces(Map<Object, Object> states, AbstractBuildable buildable) {
        if (states == null) return;

        states.remove(SNAPSHOTTED_FURNACE_BLOCKS_KEY);
        Object obj = states.remove(ARCANE_FURNACES_KEY);
        if (!(obj instanceof Long2ObjectMap<?>)) return;

        @SuppressWarnings("unchecked")
        Long2ObjectMap<PendingArcaneFurnace> furnaces = (Long2ObjectMap<PendingArcaneFurnace>) obj;
        for (PendingArcaneFurnace furnace : furnaces.values()) {
            if (furnace.isComplete()) {
                World destWorld = furnace.destWorld;
                int dx = furnace.destCoreX;
                int dy = furnace.destCoreY;
                int dz = furnace.destCoreZ;

                if (!destWorld.isAirBlock(dx, dy, dz)) {
                    BlockSpec existing = BlockSpec.fromBlock(new BlockSpec(), destWorld, dx, dy, dz);
                    buildable.removeBlock(destWorld, dx, dy, dz, existing, false);
                }

                destWorld.setBlock(dx, dy, dz, ConfigBlocks.blockArcaneFurnace, 0, 2);
                NBTTagCompound tag = furnace.coreTag;
                tag.setInteger("x", dx);
                tag.setInteger("y", dy);
                tag.setInteger("z", dz);

                TileEntity te = TileEntity.createAndLoadEntity(tag);
                if (te != null) {
                    te.xCoord = dx;
                    te.yCoord = dy;
                    te.zCoord = dz;
                    destWorld.setTileEntity(dx, dy, dz, te);
                }
                destWorld.markBlockForUpdate(dx, dy, dz);

                // Recreate nozzles that may have ticked before the core (facing=null permanently).
                for (int i = 0; i < furnace.placedShellPositions.size(); i++) {
                    long pos = furnace.placedShellPositions.getLong(i);
                    int sx = CoordinatePacker.unpackX(pos);
                    int sy = CoordinatePacker.unpackY(pos);
                    int sz = CoordinatePacker.unpackZ(pos);
                    if (destWorld.getTileEntity(sx, sy, sz) instanceof TileArcaneFurnaceNozzle) {
                        destWorld.removeTileEntity(sx, sy, sz);
                        destWorld.setTileEntity(sx, sy, sz, new TileArcaneFurnaceNozzle());
                        destWorld.markBlockForUpdate(sx, sy, sz);
                    }
                }
            } else {
                refundCoreItems(buildable, furnace.coreTag);
            }
        }
    }

    private static MemberRef trySnapshotFurnace(MoveApplyContext ctx, World world, int x, int y, int z, long selfOldPos) {
        Transform transform = ctx.getConfig().transform;
        if (transform != null && transform.apply(ForgeDirection.UP) != ForgeDirection.UP) {
            return null;
        }

        int coreX = 0, coreY = 0, coreZ = 0;
        TileArcaneFurnace core = null;

        for (int dx = -1; dx <= 1 && core == null; dx++) {
            for (int dy = -1; dy <= 1 && core == null; dy++) {
                for (int dz = -1; dz <= 1 && core == null; dz++) {
                    if (world.getTileEntity(x + dx, y + dy, z + dz) instanceof TileArcaneFurnace found) {
                        core = found;
                        coreX = x + dx;
                        coreY = y + dy;
                        coreZ = z + dz;
                    }
                }
            }
        }

        if (core == null) return null;

        LongList shellPositions = new LongArrayList();
        for (int dx = -1; dx <= 1; dx++) {
            for (int dy = -1; dy <= 1; dy++) {
                for (int dz = -1; dz <= 1; dz++) {
                    int mx = coreX + dx;
                    int my = coreY + dy;
                    int mz = coreZ + dz;
                    if (world.getBlock(mx, my, mz) != ConfigBlocks.blockArcaneFurnace) continue;

                    if (!ctx.isInSourceRegion(mx, my, mz)) { return null; }

                    if (dx != 0 || dy != 0 || dz != 0) {
                        shellPositions.add(CoordinatePacker.pack(mx, my, mz));
                    }
                }
            }
        }

        if (shellPositions.isEmpty()) return null;

        NBTTagCompound coreTag = new NBTTagCompound();
        core.writeToNBT(coreTag);

        PendingArcaneFurnace furnace = new PendingArcaneFurnace(shellPositions.size(), coreTag);
        long oldCorePos = CoordinatePacker.pack(coreX, coreY, coreZ);
        getFurnaces(ctx).put(oldCorePos, furnace);

        Long2ObjectMap<MemberRef> members = getMembers(ctx);
        for (int i = 0; i < shellPositions.size(); i++) {
            long pos = shellPositions.getLong(i);
            int mx = CoordinatePacker.unpackX(pos);
            int my = CoordinatePacker.unpackY(pos);
            int mz = CoordinatePacker.unpackZ(pos);
            members.put(pos, new MemberRef(furnace, mx - coreX, my - coreY, mz - coreZ));
        }

        // Clear inv to avoid drops, remove TE + set old/new meta 1 to skip Blaze spawn and restoreBlocks().
        for (int slot = 0; slot < core.getSizeInventory(); slot++) {
            core.setInventorySlotContents(slot, null);
        }
        world.removeTileEntity(coreX, coreY, coreZ);
        world.setBlockMetadataWithNotify(coreX, coreY, coreZ, 1, 2);
        world.setBlock(coreX, coreY, coreZ, Blocks.air, 1, 2);
        world.setBlockMetadataWithNotify(coreX, coreY, coreZ, 0, 2);

        return members.get(selfOldPos);
    }

    private static void emptyCore(MoveApplyContext ctx, TileArcaneFurnace core) {
        for (int slot = 0; slot < core.getSizeInventory(); slot++) {
            ItemStack stack = core.getStackInSlot(slot);
            if (stack == null) continue;

            core.setInventorySlotContents(slot, null);
            ctx.givePlayerItems(stack);
        }
    }

    private static void refundCoreItems(AbstractBuildable buildable, NBTTagCompound coreTag) {
        if (coreTag == null || !coreTag.hasKey("Items")) return;
        NBTTagList items = coreTag.getTagList("Items", 10);
        for (int i = 0; i < items.tagCount(); i++) {
            ItemStack stack = ItemStack.loadItemStackFromNBT(items.getCompoundTagAt(i));
            if (stack != null) {
                buildable.givePlayerItems(stack);
            }
        }
    }

    @SuppressWarnings("unchecked")
    private static Long2ObjectMap<PendingArcaneFurnace> getFurnaces(MoveApplyContext ctx) {
        return (Long2ObjectMap<PendingArcaneFurnace>) ctx.getMoverState()
            .computeIfAbsent(ARCANE_FURNACES_KEY, k -> new Long2ObjectOpenHashMap<>());
    }

    @SuppressWarnings("unchecked")
    private static Long2ObjectMap<MemberRef> getMembers(MoveApplyContext ctx) {
        return (Long2ObjectMap<MemberRef>) ctx.getMoverState()
            .computeIfAbsent(SNAPSHOTTED_FURNACE_BLOCKS_KEY, k -> new Long2ObjectOpenHashMap<>());
    }

    private static MemberRef getMemberRef(MoveApplyContext ctx, long oldPos) {
        Object obj = ctx.getMoverState().get(SNAPSHOTTED_FURNACE_BLOCKS_KEY);
        if (obj instanceof Long2ObjectMap<?> map) { return (MemberRef) map.get(oldPos); }
        return null;
    }

    private static final class MemberRef {

        final PendingArcaneFurnace furnace;
        final int relX;
        final int relY;
        final int relZ;

        MemberRef(PendingArcaneFurnace furnace, int relX, int relY, int relZ) {
            this.furnace = furnace;
            this.relX = relX;
            this.relY = relY;
            this.relZ = relZ;
        }
    }

    private static final class PendingArcaneFurnace {

        final int expectedShellCount;
        final NBTTagCompound coreTag;
        final LongList placedShellPositions = new LongArrayList();

        World destWorld;
        int destCoreX;
        int destCoreY;
        int destCoreZ;

        PendingArcaneFurnace(int expectedShellCount, NBTTagCompound coreTag) {
            this.expectedShellCount = expectedShellCount;
            this.coreTag = coreTag;
        }

        void recordPlacedShell(World destWorld, int coreX, int coreY, int coreZ, int shellX, int shellY, int shellZ) {
            if (this.destWorld == null) {
                this.destWorld = destWorld;
                this.destCoreX = coreX;
                this.destCoreY = coreY;
                this.destCoreZ = coreZ;
            }
            placedShellPositions.add(CoordinatePacker.pack(shellX, shellY, shellZ));
        }

        boolean isComplete() {
            if (destWorld == null || placedShellPositions.size() != expectedShellCount) return false;

            for (int i = 0; i < placedShellPositions.size(); i++) {
                long pos = placedShellPositions.getLong(i);
                int sx = CoordinatePacker.unpackX(pos);
                int sy = CoordinatePacker.unpackY(pos);
                int sz = CoordinatePacker.unpackZ(pos);
                if (destWorld.getBlock(sx, sy, sz) != ConfigBlocks.blockArcaneFurnace) { return false; }
            }
            return true;
        }
    }
}
