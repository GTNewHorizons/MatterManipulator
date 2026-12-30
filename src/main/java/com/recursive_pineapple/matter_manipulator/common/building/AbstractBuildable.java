package com.recursive_pineapple.matter_manipulator.common.building;

import static com.recursive_pineapple.matter_manipulator.common.utils.MMUtils.sendWarningToPlayer;
import static com.recursive_pineapple.matter_manipulator.common.utils.Mods.AppliedEnergistics2;
import static com.recursive_pineapple.matter_manipulator.common.utils.Mods.GregTech;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import java.util.function.BooleanSupplier;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;

import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.BlockSnapshot;
import net.minecraftforge.common.util.ForgeDirection;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.event.world.BlockEvent;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.IFluidBlock;
import net.minecraftforge.fluids.IFluidHandler;
import net.minecraftforge.oredict.OreDictionary;

import gregtech.api.interfaces.tileentity.IColoredTileEntity;
import gregtech.api.interfaces.tileentity.ICoverable;
import gregtech.api.interfaces.tileentity.IGregTechTileEntity;
import gregtech.api.interfaces.tileentity.IRedstoneEmitter;
import gregtech.api.util.GTUtility;
import gregtech.common.tileentities.machines.outputme.MTEHatchOutputBusME;
import gregtech.common.tileentities.machines.outputme.MTEHatchOutputME;
import gregtech.common.tileentities.storage.MTEDigitalChestBase;

import appeng.api.config.Actionable;
import appeng.api.implementations.tiles.IColorableTile;
import appeng.api.implementations.tiles.ISegmentedInventory;
import appeng.api.parts.IFacadePart;
import appeng.api.parts.IPart;
import appeng.api.parts.IPartHost;
import appeng.api.parts.PartItemStack;
import appeng.api.storage.data.IAEFluidStack;
import appeng.api.storage.data.IAEItemStack;
import appeng.api.util.AEColor;
import appeng.helpers.ICustomNameObject;
import appeng.parts.AEBasePart;

import com.recursive_pineapple.matter_manipulator.GlobalMMConfig.BuildingConfig;
import com.recursive_pineapple.matter_manipulator.asm.Optional;
import com.recursive_pineapple.matter_manipulator.common.items.MMUpgrades;
import com.recursive_pineapple.matter_manipulator.common.items.manipulator.ItemMatterManipulator;
import com.recursive_pineapple.matter_manipulator.common.items.manipulator.ItemMatterManipulator.ManipulatorTier;
import com.recursive_pineapple.matter_manipulator.common.items.manipulator.Location;
import com.recursive_pineapple.matter_manipulator.common.items.manipulator.MMState;
import com.recursive_pineapple.matter_manipulator.common.networking.SoundResource;
import com.recursive_pineapple.matter_manipulator.common.utils.BigFluidStack;
import com.recursive_pineapple.matter_manipulator.common.utils.BigItemStack;
import com.recursive_pineapple.matter_manipulator.common.utils.MMUtils;
import com.recursive_pineapple.matter_manipulator.common.utils.Mods;
import com.recursive_pineapple.matter_manipulator.common.utils.Mods.Names;
import com.recursive_pineapple.matter_manipulator.mixin.BlockCaptureDrops;

import org.joml.Vector3d;

import crazypants.enderio.conduit.IConduit;
import crazypants.enderio.conduit.IConduitBundle;
import it.unimi.dsi.fastutil.Pair;

/**
 * Handles all generic manipulator building logic.
 */
public class AbstractBuildable extends MMInventory {

    private static final double[] SQUARE_ROOTS = new double[1000];

    static {
        for (int i = 0; i < SQUARE_ROOTS.length; i++) {
            SQUARE_ROOTS[i] = 1 + Math.sqrt(i);
        }
    }

    public AbstractBuildable(EntityPlayer player, MMState state, ManipulatorTier tier) {
        super(player, state, tier);
    }

    protected static final double EU_PER_BLOCK = 128.0, TE_PENALTY = 16.0, EU_DISTANCE_EXP = 1.25;

    // Both withdrawing and returning items through an uplink cost plasma.
    public int affordablePlacements(ItemStack stack, World world, Collection<PendingBlock> batch) {
        if (player.capabilities.isCreativeMode) return batch.size();
        double remaining = ((ItemMatterManipulator) stack.getItem()).getCharge(stack);
        int count = 0;
        for (PendingBlock pending : batch) {
            double cost = placementCost(world, pending);
            if (cost > remaining) break;
            remaining -= cost;
            count++;
        }
        return count;
    }

    // A block gets one retry per pass, even when multiple placements have identical settings.
    private final Set<PendingBlock> waiting = Collections.newSetFromMap(new IdentityHashMap<>());

    public boolean retryComponents(PendingBlock block, Deque<PendingBlock> queue) {
        if (queue.isEmpty() || !waiting.add(block)) return false;
        queue.addLast(block);
        return true;
    }

    public void madeProgress() {
        waiting.clear();
    }

    static boolean inRange(EntityPlayer player, ManipulatorTier tier, int x, int y, int z) {
        if (tier.maxRange == -1) return true;
        double dx = x - Math.floor(player.posX), dy = y - Math.floor(player.posY), dz = z - Math.floor(player.posZ);
        return dx * dx + dy * dy + dz * dz <= tier.maxRange * tier.maxRange;
    }

    public boolean canEditNetworkMember(TileEntity tile) {
        if (tile == null) return false;
        World world = player.worldObj;
        int x = tile.xCoord, y = tile.yCoord, z = tile.zCoord;
        if (tile.getWorldObj() != world || tile.isInvalid() || !world.blockExists(x, y, z)) return false;
        return inRange(player, tier, x, y, z) && world.getTileEntity(x, y, z) == tile && isEditable(world, x, y, z, true);
    }

    public double placementCost(World world, PendingBlock pending) {
        int x = pending.x, y = pending.y, z = pending.z;
        Block existing = world.getBlock(x, y, z);
        double cost = existing.isAir(world, x, y, z) ? 0 : blockCost(world, x, y, z, existing, world.getBlockMetadata(x, y, z));
        if (!pending.spec.isAir()) cost += blockCost(world, x, y, z, pending.getBlock(), pending.spec.getBlockMeta());
        return powerCost(x, y, z, cost);
    }

    public boolean tryConsumePlacementPower(ItemStack stack, double cost) {
        if (player.capabilities.isCreativeMode) return true;
        ItemMatterManipulator tool = (ItemMatterManipulator) stack.getItem();
        return tool.canUse(stack, cost) && tool.use(stack, cost, player);
    }

    public boolean tryConsumePower(ItemStack stack, World world, int x, int y, int z, ImmutableBlockSpec spec) {
        return tryConsumePower(stack, x, y, z, blockCost(world, x, y, z, spec.getBlock(), spec.getBlockMeta()));
    }

    double moveCost(World world, Location pos, ImmutableBlockSpec spec) {
        return spec.isAir() ? 0 : powerCost(pos.x, pos.y, pos.z, blockCost(world, pos.x, pos.y, pos.z, spec.getBlock(), spec.getBlockMeta()));
    }

    private static double blockCost(World world, int x, int y, int z, Block block, int meta) {
        int hardness = (int) block.getBlockHardness(world, x, y, z);

        if (hardness < 0) hardness = 0;
        if (hardness > 999) hardness = 999;

        double euUsage = EU_PER_BLOCK * SQUARE_ROOTS[hardness];

        if (block.hasTileEntity(meta)) {
            euUsage *= TE_PENALTY;
        }

        return euUsage;
    }

    public boolean tryConsumePower(ItemStack stack, double x, double y, double z, double euUsage) {
        if (player.capabilities.isCreativeMode) return true;
        return ((ItemMatterManipulator) stack.getItem()).use(stack, powerCost(x, y, z, euUsage), player);
    }

    private double powerCost(double x, double y, double z, double euUsage) {
        euUsage *= Math.pow(player.getDistance(x, y, z), EU_DISTANCE_EXP);

        if (state.hasUpgrade(MMUpgrades.PowerEff)) {
            euUsage *= 0.5;
        }

        return euUsage;
    }

    public void refillPower(ItemStack stack) {
        ItemMatterManipulator manipulator = (ItemMatterManipulator) stack.getItem();

        assert manipulator != null;

        manipulator.refillPower(stack, state);
    }

    /**
     * Removes a block and stores its items in this object. Items & fluids must delivered by calling
     * {@link #actuallyGivePlayerStuff()} or they will be deleted.
     */
    public void removeBlock(World world, int x, int y, int z, ImmutableBlockSpec existing) {
        removeBlock(world, x, y, z, existing, true);
    }

    /**
     * @param notifyNeighbors When false, neighbours are not told that the block is gone. Use this when another block
     *        is placed here right after (which notifies them), so things attached to this block (torches,
     *        wires, ...) don't pop off in between. The caller must notify them if nothing gets placed.
     */
    public void removeBlock(World world, int x, int y, int z, ImmutableBlockSpec existing, boolean notifyNeighbors) {
        int removeFlags = notifyNeighbors ? 3 : 2;

        Block block = existing.getBlock();
        int meta = existing.getBlockMeta();

        boolean voidDrops = !existing.shouldDropItem();

        if (!voidDrops) {
            if (GregTech.isModLoaded() && GTUtility.isOre(existing.getBlock(), existing.getBlockMeta())) {
                voidDrops = true;
            } else {
                for (int id : OreDictionary.getOreIDs(existing.toStack(1))) {
                    if (OreDictionary.getOreName(id).startsWith("ore")) {
                        voidDrops = true;
                        break;
                    }
                }
            }
        }

        if (voidDrops) {
            try {
                BlockCaptureDrops.captureDrops(world);
                // Because GT uses this to call MTE.onRemoval() :doom:
                block.getDrops(world, x, y, z, meta, 0);
                world.setBlock(x, y, z, Blocks.air, 0, removeFlags);
            } finally {
                BlockCaptureDrops.stopCapturingDrops(world);
            }

            return;
        }

        TileEntity te = world.getTileEntity(x, y, z);

        boolean ae = Mods.AppliedEnergistics2.isModLoaded();
        boolean gt = Mods.GregTech.isModLoaded();
        boolean eio = Mods.EnderIO.isModLoaded();

        if (ae && gt) emptySuperchest(te);
        if (ae && gt && BuildingConfig.meEmptying) emptyMEOutput(te);
        emptyTileInventory(te);
        emptyTank(te);
        if (gt) removeCovers(te);
        if (ae) resetAEMachine(te);
        if (gt) resetGTMachine(te);
        if (eio) resetConduitBundle(te);

        if (InteropConstants.isWirelessConnector(block, meta)) resetTileColour(te);

        if (block instanceof IFluidBlock fluidBlock && fluidBlock.canDrain(world, x, y, z)) {
            givePlayerFluids(fluidBlock.drain(world, x, y, z, true));
        } else if ((block.getMaterial() == Material.water || block.getMaterial() == Material.lava) && meta == 0) {
            givePlayerFluids(new FluidStack(block.getMaterial() == Material.water ? FluidRegistry.WATER : FluidRegistry.LAVA, 1000));
        } else {
            ArrayList<ItemStack> items = block.getDrops(world, x, y, z, meta, 0);
            if (Mods.Translocators.isModLoaded()) collectTranslocatorPumps(te, items);
            float chance = ForgeEventFactory.fireBlockHarvesting(items, world, block, x, y, z, meta, 0, 1, false, player);

            Iterator<ItemStack> iter = items.iterator();

            while (iter.hasNext()) {
                iter.next();
                if (world.rand.nextFloat() > chance) {
                    iter.remove();
                }
            }

            givePlayerItems(items.toArray(new ItemStack[0]));
        }

        try {
            BlockCaptureDrops.captureDrops(world);

            world.setBlock(x, y, z, Blocks.air, 0, removeFlags);
        } finally {
            givePlayerItems(BlockCaptureDrops.stopCapturingDrops(world).toArray(new ItemStack[0]));
        }
    }

    @Optional(Names.TRANSLOCATORS)
    private static void collectTranslocatorPumps(TileEntity tile, List<ItemStack> drops) {
        TranslocatorAnalysisResult.collectPumpDrops(tile, drops);
    }

    @Optional({
        Names.GREG_TECH_NH, Names.APPLIED_ENERGISTICS2
    })
    protected void emptySuperchest(TileEntity te) {
        if (te instanceof IGregTechTileEntity igte && igte.getMetaTileEntity() instanceof MTEDigitalChestBase dchest) {
            for (IAEItemStack stack : dchest.getStorageList()) {
                stack = dchest.extractItems(stack, Actionable.MODULATE, null);

                while (stack.getStackSize() > 0) {
                    ItemStack is = stack.getItemStack();
                    stack.decStackSize(is.stackSize);
                    givePlayerItems(is);
                }
            }
        }
    }

    @Optional({
        Names.GREG_TECH_NH, Names.APPLIED_ENERGISTICS2
    })
    protected void emptyMEOutput(TileEntity te) {
        if (te instanceof IGregTechTileEntity igte) {
            if (igte.getMetaTileEntity() instanceof MTEHatchOutputBusME bus) {
                var provider = bus.getProvider();

                for (IAEItemStack item : provider.getCacheList()) {
                    if (item.getStackSize() == 0) continue;

                    givePlayerItems(Arrays.asList(BigItemStack.create(item)));
                }
            }

            if (igte.getMetaTileEntity() instanceof MTEHatchOutputME hatch) {
                var provider = hatch.getProvider();

                for (IAEFluidStack fluid : provider.getCacheList()) {
                    if (fluid.getStackSize() == 0) continue;

                    givePlayerFluids(Arrays.asList(BigFluidStack.create(fluid)));
                }
            }
        }
    }

    protected void emptyTileInventory(TileEntity te) {
        if (te instanceof IInventory inv) {
            MMUtils.emptyInventory(this, inv);
        }
    }

    protected void emptyTank(TileEntity te) {
        if (te instanceof IFluidHandler handler) {
            if (GregTech.isModLoaded() && MMUtils.isStockingHatch(handler)) return;
            if (AppliedEnergistics2.isModLoaded() && MMUtils.isPartHost(handler)) return;

            int i = 0;
            FluidStack fluid;
            while ((fluid = handler.drain(ForgeDirection.UNKNOWN, Integer.MAX_VALUE, true)) != null && fluid.getFluid() != null && fluid.amount > 0) {
                givePlayerFluids(fluid);

                if (i++ > 1000) break;
            }
        }
    }

    @Optional(Names.GREG_TECH_NH)
    protected void removeCovers(TileEntity te) {
        if (te instanceof ICoverable coverable) {
            for (ForgeDirection side : ForgeDirection.VALID_DIRECTIONS) {
                if (coverable.hasCoverAtSide(side)) {
                    givePlayerItems(coverable.detachCover(side));
                }
            }
        }
    }

    @Optional(Names.APPLIED_ENERGISTICS2)
    protected void resetAEMachine(Object machine) {
        if (machine instanceof ISegmentedInventory segmentedInventory) {
            IInventory upgrades = segmentedInventory.getInventoryByName("upgrades");

            if (upgrades != null) {
                MMUtils.emptyInventory(this, upgrades);
            }

            IInventory cells = segmentedInventory.getInventoryByName("cells");

            if (cells != null) {
                MMUtils.emptyInventory(this, cells);
            }

            IInventory patterns = segmentedInventory.getInventoryByName("patterns");

            if (patterns != null) {
                MMUtils.emptyInventory(this, patterns);
            }
        }

        if (machine instanceof ICustomNameObject customName) {
            if (customName.hasCustomName()) {
                try {
                    customName.setCustomName(null);
                } catch (IllegalArgumentException e) {
                    // hack because AEBasePart's default setCustomName impl throws an IAE when the name is null
                    if (machine instanceof AEBasePart basePart) {
                        NBTTagCompound tag = basePart.getItemStack()
                            .getTagCompound();

                        if (tag != null) {
                            tag.removeTag("display");

                            if (tag.hasNoTags()) {
                                basePart.getItemStack()
                                    .setTagCompound(null);
                            }
                        }
                    }
                }
            }
        }

        if (machine instanceof IPartHost host) {
            // intentionally includes UNKNOWN to remove any cables
            for (ForgeDirection dir : ForgeDirection.values()) {
                IPart part = host.getPart(dir);

                if (part != null) {
                    resetAEMachine(part);

                    host.removePart(dir, false);

                    givePlayerItems(part.getItemStack(PartItemStack.Break));

                    ArrayList<ItemStack> drops = new ArrayList<>();
                    part.getDrops(drops, false);

                    if (!drops.isEmpty()) {
                        givePlayerItems(drops.toArray(new ItemStack[drops.size()]));
                    }
                }

                IFacadePart facadePart = host.getFacadeContainer()
                    .getFacade(dir);

                if (facadePart != null) {
                    host.getFacadeContainer().removeFacade(host, dir);
                    givePlayerItems(facadePart.getItemStack());
                }
            }
        }
    }

    @Optional(Names.GREG_TECH_NH)
    protected void resetGTMachine(TileEntity te) {
        if (te instanceof IRedstoneEmitter emitter) {
            for (ForgeDirection side : ForgeDirection.VALID_DIRECTIONS) {
                emitter.setRedstoneOutputStrength(side, false);
            }
        }

        if (te instanceof IColoredTileEntity colored) {
            colored.setColorization((byte) -1);
        }
    }

    @Optional(Names.ENDER_I_O)
    protected void resetConduitBundle(TileEntity te) {
        if (te instanceof IConduitBundle bundle) {
            for (IConduit conduit : bundle.getConduits()) {
                givePlayerItems(conduit.getDrops().toArray(new ItemStack[0]));
                bundle.removeConduit(conduit);
            }
        }
    }

    @Optional(Names.APPLIED_ENERGISTICS2)
    protected void resetTileColour(TileEntity te) {
        if (te instanceof IColorableTile colorable) {
            colorable.recolourBlock(ForgeDirection.NORTH, AEColor.Transparent, player);
        }
    }

    private static class SoundInfo {

        private int eventCount;
        private double sumX, sumY, sumZ;
    }

    private final HashMap<Pair<SoundResource, World>, SoundInfo> pendingSounds = new HashMap<>();

    private boolean printedProtectedBlockWarning = false;

    /**
     * Queues a sound to be played at a specific spot.
     * This doesn't actually play anything, {@link #playSounds()} must be called to play all queued sounds.
     * This mechanism finds the centre point for all played sounds of the same type and makes a single sound event so
     * that several aren't played in the same tick.
     */
    public void playSound(World world, int x, int y, int z, SoundResource sound) {
        Pair<SoundResource, World> pair = Pair.of(sound, world);

        SoundInfo info = pendingSounds.computeIfAbsent(pair, ignored -> new SoundInfo());

        info.eventCount++;
        info.sumX += x;
        info.sumY += y;
        info.sumZ += z;
    }

    public void playSounds() {
        pendingSounds.forEach((pair, info) -> {
            int avgX = (int) (info.sumX / info.eventCount);
            int avgY = (int) (info.sumY / info.eventCount);
            int avgZ = (int) (info.sumZ / info.eventCount);

            float distance = (float) new Vector3d(player.posX - avgX, player.posY - avgY, player.posZ - avgZ).length();

            pair.left().sendPlayToAll(new Location(pair.right(), avgX, avgY, avgZ), (distance / 16f) + 1, -1);
        });
        pendingSounds.clear();
    }

    /**
     * Checks if a block can be edited.
     */
    public boolean isEditable(World world, int x, int y, int z, boolean isPlacement) {
        boolean isBlocked;
        if (isPlacement) {
            BooleanSupplier postPlaceEvent = () -> ForgeEventFactory.onPlayerBlockPlace(
                player,
                new BlockSnapshot(world, x, y, z, world.getBlock(x, y, z), world.getBlockMetadata(x, y, z)),
                ForgeDirection.UNKNOWN
            ).isCanceled();

            isBlocked = Mods.GregTech.isModLoaded() ? MMUtils.withoutOffhand(player, postPlaceEvent) : postPlaceEvent.getAsBoolean();
        } else {
            isBlocked = MinecraftForge.EVENT_BUS
                .post(new BlockEvent.BreakEvent(x, y, z, world, world.getBlock(x, y, z), world.getBlockMetadata(x, y, z), player));
        }
        // if this block is protected, ignore it completely and print a warning
        // spotless:off
        if (isBlocked || !world.canMineBlock(player, x, y, z) || MinecraftServer.getServer().isBlockProtected(world, x, y, z, player)) {
            // spotless:on
            if (!printedProtectedBlockWarning) {
                sendWarningToPlayer(
                    player,
                    "mm.info.warning.protected_area"
                );
                printedProtectedBlockWarning = true;
            }

            return false;
        } else {
            return true;
        }
    }
}
