package com.recursive_pineapple.matter_manipulator.common.building;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import net.minecraft.block.Block;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.IChatComponent;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;

import net.minecraftforge.common.util.ForgeDirection;

import appeng.api.parts.IPart;
import appeng.api.parts.IPartHost;
import appeng.parts.automation.PartSharedItemBus;
import appeng.parts.misc.PartStorageBus;
import appeng.util.Platform;

import com.gtnewhorizon.gtnhlib.chat.customcomponents.ChatComponentItemName;
import com.gtnewhorizon.gtnhlib.util.CoordinatePacker;
import com.recursive_pineapple.matter_manipulator.MMMod;
import com.recursive_pineapple.matter_manipulator.asm.Optional;
import com.recursive_pineapple.matter_manipulator.common.building.BlockAnalyzer.IBlockApplyContext;
import com.recursive_pineapple.matter_manipulator.common.building.providers.IItemProvider;
import com.recursive_pineapple.matter_manipulator.common.compat.BlockProperty;
import com.recursive_pineapple.matter_manipulator.common.compat.BlockPropertyRegistry;
import com.recursive_pineapple.matter_manipulator.common.compat.Orientation;
import com.recursive_pineapple.matter_manipulator.common.items.manipulator.Location;
import com.recursive_pineapple.matter_manipulator.common.items.manipulator.Transform;
import com.recursive_pineapple.matter_manipulator.common.utils.MMUtils;
import com.recursive_pineapple.matter_manipulator.common.utils.Mods;
import com.recursive_pineapple.matter_manipulator.common.utils.Mods.Names;
import com.recursive_pineapple.matter_manipulator.mixin.BlockCaptureDrops;

import org.jetbrains.annotations.NotNull;
import org.joml.Vector3f;

import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;

/**
 * This represents a block in the world.
 * It stores everything the building algorithm needs to know to place a block.
 */
public class PendingBlock extends Location {

    public ImmutableBlockSpec spec;

    public ITileAnalysisIntegration gt;
    public ITileAnalysisIntegration ae;
    public ITileAnalysisIntegration arch;
    public ITileAnalysisIntegration mp;
    public ITileAnalysisIntegration cb;
    public ITileAnalysisIntegration translocator;
    public ITileAnalysisIntegration enderIO;
    public transient SmartCopyIntegration smartCopy;

    public InventoryAnalysis inventory = null;

    public int renderOrder, buildOrder;

    public PendingBlock(int worldId, int x, int y, int z, @NotNull ImmutableBlockSpec spec) {
        super(worldId, x, y, z);
        this.spec = spec;
    }

    private PendingBlock() {}

    /**
     * Clears this block's info but not its position.
     */
    public PendingBlock reset() {
        this.spec = null;
        this.gt = null;
        this.ae = null;
        this.arch = null;
        this.mp = null;
        this.cb = null;
        this.translocator = null;
        this.enderIO = null;
        this.smartCopy = null;
        this.inventory = null;
        this.renderOrder = 0;
        this.buildOrder = 0;

        return this;
    }

    public PendingBlock setBlock(ImmutableBlockSpec spec) {
        reset();

        this.spec = spec;

        return this;
    }

    public PendingBlock setBlock(Block block, int metadata) {
        reset();

        this.spec = new BlockSpec().setObject(block, metadata);

        return this;
    }

    public PendingBlock setBlock(ItemStack stack) {
        reset();

        this.spec = new BlockSpec().setObject(stack);

        return this;
    }

    public PendingBlock setOrders(int renderOrder, int buildOrder) {
        this.renderOrder = renderOrder;
        this.buildOrder = buildOrder;

        return this;
    }

    public Block getBlock() {
        return spec.getBlock();
    }

    public Block getPreviewBlock() {
        for (var integration : getIntegrations()) {
            Block preview = integration.getPreviewBlock();
            if (preview != null) return preview;
        }
        return null;
    }

    public int getPreviewMeta() {
        for (var integration : getIntegrations()) {
            if (integration.getPreviewBlock() != null) return integration.getPreviewMeta();
        }
        return 0;
    }

    public Item getItem() {
        return spec.getItem();
    }

    public List<ITileAnalysisIntegration> getIntegrations() {
        List<ITileAnalysisIntegration> list = new ArrayList<>();

        if (gt != null) list.add(gt);
        if (ae != null) list.add(ae);
        if (arch != null) list.add(arch);
        if (mp != null) list.add(mp);
        if (cb != null) list.add(cb);
        if (translocator != null) list.add(translocator);
        if (enderIO != null) list.add(enderIO);
        if (smartCopy != null) list.add(smartCopy);

        return list;
    }

    private IChatComponent getItemDetailsChat() {
        List<IChatComponent> details = new ArrayList<>(0);

        spec.getItemDetailsChat(details);

        for (var analysis : getIntegrations()) {
            analysis.getItemDetailsChat(details);
        }

        if (details.isEmpty()) { return new ChatComponentText(""); }

        IChatComponent out = details.get(0);
        for (int i = 1; i < details.size(); i++) {
            out.appendText(", ").appendSibling(details.get(i));
        }

        return new ChatComponentText(" (").appendSibling(out).appendText(")");
    }

    public ItemStack getStack() {
        ItemStack stack = spec.toStack(1);

        if (stack == null) return null;

        for (var analysis : getIntegrations()) {
            analysis.getItemTag(stack);
        }

        return stack;
    }

    /**
     * Get the required items for a block that exists in the world
     *
     * @return True when this result can be applied to the tile, false otherwise
     */
    public boolean getRequiredItemsForExistingBlock(IBlockApplyContext context) {
        TileEntity te = context.getTileEntity();

        for (var analysis : getIntegrations()) {
            if (!analysis.getRequiredItemsForExistingBlock(context)) return false;
        }

        if (this.inventory != null && te instanceof IInventory inventory) {
            this.inventory.apply(context, inventory, true, true);
        }

        return true;
    }

    /**
     * Get the required items for a block that doesn't exist
     *
     * @return True if this tile result is valid, false otherwise
     */
    public boolean getRequiredItemsForNewBlock(IBlockApplyContext context) {
        for (var analysis : getIntegrations()) {
            if (!analysis.getRequiredItemsForNewBlock(context)) return false;
        }

        if (this.inventory != null) {
            for (IItemProvider item : this.inventory.mItems) {
                if (item != null) {
                    item.getStack(context, true);
                }
            }
        }

        return true;
    }

    public IChatComponent getDisplayNameChat() {
        return new ChatComponentItemName(getStack()).appendSibling(getItemDetailsChat());
    }

    public boolean isFree() {
        return spec.isFree();
    }

    /**
     * Whether this block drops without the block it hangs on
     */
    public boolean needsSupport() {
        return translocator != null || mp != null || InteropConstants.needsSupport(spec);
    }

    /**
     * Whether the block this one hangs on is already there
     */
    public boolean hasSupport(World world) {
        if (translocator != null) return ((TranslocatorAnalysisResult) translocator).hasSupport(world, x, y, z);
        if (mp != null) return ((MultipartAnalysisResult) mp).hasSupport(world, x, y, z);

        return InteropConstants.hasSupport(world, spec, x, y, z);
    }

    public PendingBlock clone() {
        PendingBlock dup = new PendingBlock();

        dup.worldId = worldId;
        dup.x = x;
        dup.y = y;
        dup.z = z;
        dup.spec = spec;
        if (gt != null) dup.gt = gt.clone();
        if (ae != null) dup.ae = ae.clone();
        if (arch != null) dup.arch = arch.clone();
        if (mp != null) dup.mp = mp.clone();
        if (cb != null) dup.cb = cb.clone();
        if (translocator != null) dup.translocator = translocator.clone();
        if (enderIO != null) dup.enderIO = enderIO.clone();
        if (smartCopy != null) dup.smartCopy = smartCopy.clone();
        if (inventory != null) dup.inventory = inventory.clone();
        dup.renderOrder = renderOrder;
        dup.buildOrder = buildOrder;

        return dup;
    }

    public void transform(Transform transform) {
        EnumMap<CopyableProperty, String> p = new EnumMap<>(CopyableProperty.class);

        for (CopyableProperty property : CopyableProperty.VALUES) {
            String value = spec.getProperty(property);
            if (value != null && !value.isEmpty()) p.put(property, value);
        }

        transform(p, CopyableProperty.FACING, transform);
        transform(p, CopyableProperty.FORWARD, transform);
        transform(p, CopyableProperty.UP, transform);
        transform(p, CopyableProperty.LEFT, transform);

        if (p.containsKey(CopyableProperty.TOP) && transform.apply(ForgeDirection.UP) == ForgeDirection.DOWN) {
            String value = p.get(CopyableProperty.TOP);
            p.put(CopyableProperty.TOP, "true".equals(value) ? "false" : "true");
        }

        if (p.containsKey(CopyableProperty.ROTATION)) {
            try {
                int rotation = Integer.parseInt(p.get(CopyableProperty.ROTATION));

                Vector3f v = new Vector3f(0, 0, 1)
                    .rotateAxis(rotation * (float) Math.PI * 2f / 360f, 0, 1, 0)
                    .mulTransposeDirection(transform.getRotation());

                rotation = MathHelper.floor_double(Math.atan2(v.x, v.z) * 360d / Math.PI / 2d + 0.5);
                rotation = (rotation % 360 + 360) % 360;

                p.put(CopyableProperty.ROTATION, Integer.toString(rotation));
            } catch (NumberFormatException e) {
                MMMod.LOG.error("could not transform rotation", e);
            }
        }

        if (p.containsKey(CopyableProperty.ORIENTATION)) {
            try {
                Orientation o = Orientation.valueOf(p.get(CopyableProperty.ORIENTATION).toUpperCase());

                ForgeDirection forward = o.b;

                if (transform.isMirrored() && arch != null && ((ArchitectureCraftAnalysisResult) arch).mirrorsDiagonally()) {
                    forward = MMUtils.cross(o.a, o.b);
                }

                o = Orientation.getOrientation(
                    transform.apply(o.a),
                    transform.apply(forward)
                );

                p.put(CopyableProperty.ORIENTATION, o.name().toLowerCase());
            } catch (Exception e) {
                MMMod.LOG.error("could not transform orientation", e);
            }
        }

        spec = spec.withProperties(p.isEmpty() ? null : p);

        for (var analysis : getIntegrations()) {
            analysis.transform(transform);
        }
    }

    private void transform(EnumMap<CopyableProperty, String> p, CopyableProperty prop, Transform transform) {
        String value = p.get(prop);

        if (value == null || value.isEmpty()) return;

        ForgeDirection dir;

        try {
            dir = ForgeDirection.valueOf(value.toUpperCase());
        } catch (Exception e) {
            MMMod.LOG.error("could not transform " + prop, e);
            return;
        }

        dir = transform.apply(dir);

        p.put(prop, dir.name().toLowerCase());
    }

    public ITileAnalysisIntegration getPlacementIntegration() {
        return translocator != null ? translocator : enderIO;
    }

    public boolean canBatchWith(PendingBlock other) {
        // A translocator's extra attachments use the same item as its base.
        return translocator == null && other.translocator == null && spec.isEquivalent(other.spec);
    }

    public boolean reservePlacementComponents(IBlockApplyContext context) {
        if (translocator != null && !checkTranslocatorSupport(context)) return false;
        if (enderIO == null && InteropConstants.EIO_CONDUIT.matches(getBlock(), spec.getBlockMeta())) return false;

        ITileAnalysisIntegration placement = getPlacementIntegration();
        if (placement == null || placement.reserveForPlacement(context)) return true;
        context.missingComponents();
        return false;
    }

    @Optional(Names.TRANSLOCATORS)
    private boolean checkTranslocatorSupport(IBlockApplyContext context) {
        TranslocatorAnalysisResult analysis = (TranslocatorAnalysisResult) translocator;
        if (analysis.hasSupport(context.getWorld(), x, y, z)) return true;
        context.warn(new ChatComponentTranslation(analysis.supportWarning()));
        return false;
    }

    public boolean apply(IBlockApplyContext context, World world) {
        class RefCell {

            public boolean didSomething = false;
        }

        RefCell ref = new RefCell();

        Map<String, BlockProperty<?>> properties = new Object2ObjectOpenHashMap<>();
        BlockPropertyRegistry.getProperties(world, x, y, z, properties);

        for (CopyableProperty property : CopyableProperty.VALUES) {
            String value = spec.getProperty(property);

            if (value == null) continue;

            BlockProperty<?> prop = properties.get(property.toString());

            if (prop == null) continue;

            String existing = prop.getValueAsString(world, x, y, z);

            if (!existing.equals(value)) {
                ref.didSomething = true;

                try {
                    prop.setValueFromText(world, x, y, z, value);
                } catch (Exception e) {
                    context.error(
                        new ChatComponentTranslation(
                            "mm.info.error.could_not_apply_property",
                            new ChatComponentTranslation(property.getUnlocalizedName()),
                            e.getMessage()
                        )
                    );
                }
            }
        }

        BlockCaptureDrops.captureDrops(world);

        boolean success = true;

        try {
            for (var analysis : getIntegrations()) {
                if (!analysis.apply(context)) {
                    success = false;
                    break;
                }
            }

            if (success && context.getTileEntity() instanceof IInventory inventory && this.inventory != null) {
                if (!this.inventory.apply(context, inventory, true, false)) {
                    success = false;
                }
            }
        } finally {
            context.givePlayerItems(BlockCaptureDrops.stopCapturingDrops(world).toArray(new ItemStack[0]));

            Block block = world.getBlock(x, y, z);
            world.notifyBlockOfNeighborChange(x, y, z, block);

            if (Mods.AppliedEnergistics2.isModLoaded()) {
                notifyAE2Neighbors(world, x, y, z);
            }
        }

        if (success) context.madeProgress();
        return success ? ref.didSomething : false;
    }

    @Optional(Names.APPLIED_ENERGISTICS2)
    private static void notifyAE2Neighbors(World world, int x, int y, int z) {
        initAE2ReflectionFields();

        for (ForgeDirection dir : ForgeDirection.VALID_DIRECTIONS) {
            TileEntity te = world.getTileEntity(x + dir.offsetX, y + dir.offsetY, z + dir.offsetZ);

            if (te instanceof IPartHost partHost) {
                IPart part = partHost.getPart(dir.getOpposite());

                if (part != null) {
                    resetAE2PartCache(part);
                }
            }
        }

        Platform.notifyBlocksOfNeighbors(world, x, y, z);
    }

    private static boolean ae2FieldsInitialized = false;
    private static Field storageBusHandlerHash;
    private static Field sharedBusCachedAdaptorHash;

    @Optional(Names.APPLIED_ENERGISTICS2)
    private static void initAE2ReflectionFields() {
        if (ae2FieldsInitialized) return;
        ae2FieldsInitialized = true;

        try {
            storageBusHandlerHash = PartStorageBus.class.getDeclaredField("handlerHash");
            storageBusHandlerHash.setAccessible(true);
        } catch (Exception e) {
            MMMod.LOG.warn("Could not find PartStorageBus.handlerHash", e);
        }

        try {
            sharedBusCachedAdaptorHash = PartSharedItemBus.class.getDeclaredField("cachedAdaptorHash");
            sharedBusCachedAdaptorHash.setAccessible(true);
        } catch (Exception e) {
            MMMod.LOG.warn("Could not find PartSharedItemBus.cachedAdaptorHash", e);
        }
    }

    @Optional(Names.APPLIED_ENERGISTICS2)
    private static void resetAE2PartCache(IPart part) {
        try {
            if (part instanceof PartStorageBus && storageBusHandlerHash != null) {
                storageBusHandlerHash.setInt(part, 0);
            }

            if (part instanceof PartSharedItemBus && sharedBusCachedAdaptorHash != null) {
                sharedBusCachedAdaptorHash.setInt(part, 0);
            }
        } catch (Exception e) {
            MMMod.LOG.warn("Failed to reset AE2 part cache", e);
        }
    }

    @Override
    public int hashCode() {
        final int prime = 31;
        int result = super.hashCode();
        result = prime * result + ((spec == null) ? 0 : spec.hashCode());
        result = prime * result + ((gt == null) ? 0 : gt.hashCode());
        result = prime * result + ((ae == null) ? 0 : ae.hashCode());
        result = prime * result + ((arch == null) ? 0 : arch.hashCode());
        result = prime * result + ((mp == null) ? 0 : mp.hashCode());
        result = prime * result + ((cb == null) ? 0 : cb.hashCode());
        result = prime * result + java.util.Objects.hashCode(translocator);
        result = prime * result + java.util.Objects.hashCode(enderIO);
        result = prime * result + ((inventory == null) ? 0 : inventory.hashCode());
        result = prime * result + renderOrder;
        result = prime * result + buildOrder;
        return result;
    }

    @Override
    public boolean equals(Object obj) {
        if (this == obj) return true;
        if (!super.equals(obj)) return false;
        if (getClass() != obj.getClass()) return false;
        PendingBlock other = (PendingBlock) obj;
        if (spec == null) {
            if (other.spec != null) return false;
        } else if (!spec.equals(other.spec)) return false;
        if (gt == null) {
            if (other.gt != null) return false;
        } else if (!gt.equals(other.gt)) return false;
        if (ae == null) {
            if (other.ae != null) return false;
        } else if (!ae.equals(other.ae)) return false;
        if (arch == null) {
            if (other.arch != null) return false;
        } else if (!arch.equals(other.arch)) return false;
        if (mp == null) {
            if (other.mp != null) return false;
        } else if (!mp.equals(other.mp)) return false;
        if (cb == null) {
            if (other.cb != null) return false;
        } else if (!cb.equals(other.cb)) return false;
        if (!java.util.Objects.equals(translocator, other.translocator)) return false;
        if (!java.util.Objects.equals(enderIO, other.enderIO)) return false;
        if (inventory == null) {
            if (other.inventory != null) return false;
        } else if (!inventory.equals(other.inventory)) return false;
        if (renderOrder != other.renderOrder) return false;
        if (buildOrder != other.buildOrder) return false;
        return true;
    }

    /**
     * A comparator for sorting blocks prior to building.
     */
    public static Comparator<PendingBlock> getComparator() {
        return Comparator.comparingInt((PendingBlock b) -> b.buildOrder)
            .thenComparing(b -> b.spec, ImmutableBlockSpec.getComparator())
            .thenComparingInt(b -> b.x >> 4)
            .thenComparingInt(b -> b.z >> 4)
            .thenComparingLong(value -> CoordinatePacker.pack(value.x, value.y, value.z));
    }

    public PendingBlockSortKey sortKey;

    public void generateSortKey() {
        sortKey = new PendingBlockSortKey(this);
    }

    public static void sortInBuildOrder(List<PendingBlock> blocks) {
        blocks.forEach(PendingBlock::generateSortKey);
        blocks.sort(Comparator.comparing(block -> block.sortKey));
    }

    public static class PendingBlockSortKey implements Comparable<PendingBlockSortKey> {

        private final int buildOrder;
        private final ImmutableBlockSpec.BlockSpecSortKey blockSpecSortKey;
        private final int chunkX;
        private final int chunkZ;
        private final long packedCoord;

        public PendingBlockSortKey(PendingBlock b) {
            buildOrder = b.buildOrder;
            blockSpecSortKey = new ImmutableBlockSpec.BlockSpecSortKey(b.spec);
            chunkX = b.x >> 4;
            chunkZ = b.z >> 4;
            packedCoord = CoordinatePacker.pack(b.x, b.y, b.z);
        }

        @Override
        public int compareTo(@NotNull PendingBlock.PendingBlockSortKey other) {
            int result;

            result = Integer.compare(buildOrder, other.buildOrder);
            if (result != 0) return result;

            result = blockSpecSortKey.compareTo(other.blockSpecSortKey);
            if (result != 0) return result;

            result = Integer.compare(chunkX, other.chunkX);
            if (result != 0) return result;

            result = Integer.compare(chunkZ, other.chunkZ);
            if (result != 0) return result;

            return Long.compare(packedCoord, other.packedCoord);
        }
    }

    public static PendingBlock fromBlock(World world, int x, int y, int z) {
        return BlockSpec.fromBlock(null, world, x, y, z).instantiate(world, x, y, z);
    }

    private static int counter = 0;
    public static final int ANALYZE_GT = 0b1 << counter++;
    public static final int ANALYZE_AE = 0b1 << counter++;
    public static final int ANALYZE_ARCH = 0b1 << counter++;
    public static final int ANALYZE_MP = 0b1 << counter++;
    public static final int ANALYZE_CB = 0b1 << counter++;
    public static final int ANALYZE_INV = 0b1 << counter++;
    public static final int ANALYZE_TRANSLOCATOR = 0b1 << counter++;
    public static final int ANALYZE_ENDER_IO = 0b1 << counter++;
    public static final int ANALYZE_ALL = -1;

    public PendingBlock analyze(TileEntity te, int flags) {
        if (te != null) {
            if ((flags & ANALYZE_GT) != 0 && Mods.GregTech.isModLoaded()) {
                this.gt = GTAnalysisResult.analyze(te);
            }

            if ((flags & ANALYZE_AE) != 0 && Mods.AppliedEnergistics2.isModLoaded()) {
                this.ae = AEAnalysisResult.analyze(te);
            }

            if ((flags & ANALYZE_ARCH) != 0 && Mods.ArchitectureCraft.isModLoaded()) {
                this.arch = ArchitectureCraftAnalysisResult.analyze(te);
            }

            if ((flags & ANALYZE_MP) != 0 && Mods.ForgeMultipart.isModLoaded()) {
                this.mp = MultipartAnalysisResult.analyze(te);
            }

            if ((flags & ANALYZE_CB) != 0 && Mods.CarpentersBlocks.isModLoaded()) {
                this.cb = CarpentersBlocksAnalysisResult.analyze(te);
            }

            if ((flags & ANALYZE_TRANSLOCATOR) != 0 && Mods.Translocators.isModLoaded()) {
                this.translocator = getBlock() == te.getBlockType() && spec.getBlockMeta() == te.getBlockMetadata() ?
                    analyzeTranslocator(te) :
                    null;
            }
            if ((flags & ANALYZE_ENDER_IO) != 0 && Mods.EnderIO.isModLoaded()) {
                this.enderIO = getBlock() == te.getBlockType() ? analyzeEnderIO(te) : null;
            }

            // Microcontroller parts are copied with the item (see MicrocontrollerCompat), not as an inventory
            if (
                (flags & ANALYZE_INV) != 0 && te instanceof IInventory inventory &&
                    !InteropConstants.OC_MICROCONTROLLER.matches(te.getBlockType(), te.getBlockMetadata())
            ) {
                this.inventory = InventoryAnalysis.fromInventory(inventory, false);
            }
        }

        return this;
    }

    @Optional(Names.TRANSLOCATORS)
    private ITileAnalysisIntegration analyzeTranslocator(TileEntity te) {
        ITileAnalysisIntegration analysis = TranslocatorAnalysisResult.analyze(te);
        if (analysis != null) buildOrder = Math.max(buildOrder, 100);
        return analysis;
    }

    @Optional(Names.ENDER_I_O)
    private static ITileAnalysisIntegration analyzeEnderIO(TileEntity te) {
        return EnderIOAnalysisResult.analyze(te);
    }

    public PendingBlock migrate() {
        if (gt != null) gt.migrate();
        if (ae != null) ae.migrate();
        if (arch != null) arch.migrate();
        if (mp != null) mp.migrate();
        if (cb != null) cb.migrate();
        if (translocator != null) translocator.migrate();
        if (enderIO != null) enderIO.migrate();

        return this;
    }

    public static boolean areEquivalent(PendingBlock a, PendingBlock b) {
        ItemStack sa = a.getStack();
        ItemStack sb = b.getStack();

        if (sa == null && sb == null) {
            return a.spec.equals(b.spec);
        } else {
            return ItemStack.areItemStacksEqual(sa, sb);
        }
    }
}
