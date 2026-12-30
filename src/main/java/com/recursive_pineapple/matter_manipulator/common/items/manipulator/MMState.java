package com.recursive_pineapple.matter_manipulator.common.items.manipulator;

import static com.recursive_pineapple.matter_manipulator.common.utils.MMUtils.min;
import static com.recursive_pineapple.matter_manipulator.common.utils.MMUtils.signum;
import static com.recursive_pineapple.matter_manipulator.common.utils.Mods.AppliedEnergistics2;
import static com.recursive_pineapple.matter_manipulator.common.utils.Mods.GregTech;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

import javax.annotation.Nullable;

import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;

import net.minecraftforge.common.util.ForgeDirection;

import cpw.mods.fml.common.registry.GameRegistry.UniqueIdentifier;

import gregtech.api.GregTechAPI;
import gregtech.api.enums.ItemList;
import gregtech.api.interfaces.metatileentity.IMetaTileEntity;
import gregtech.api.interfaces.tileentity.IGregTechTileEntity;
import gregtech.common.blocks.BlockMachines;
import gregtech.common.tileentities.machines.MTEHatchCraftingInputME;

import appeng.api.AEApi;
import appeng.api.config.SecurityPermissions;
import appeng.api.features.ILocatable;
import appeng.api.implementations.parts.IPartCable;
import appeng.api.implementations.tiles.IWirelessAccessPoint;
import appeng.api.networking.IGrid;
import appeng.api.networking.IGridNode;
import appeng.api.networking.energy.IEnergyGrid;
import appeng.api.networking.security.IActionHost;
import appeng.api.networking.security.ISecurityGrid;
import appeng.api.networking.storage.IStorageGrid;
import appeng.api.parts.IPartItem;
import appeng.api.storage.IMEMonitor;
import appeng.api.storage.data.IAEItemStack;
import appeng.api.util.DimensionalCoord;
import appeng.parts.p2p.PartP2PInterface;
import appeng.tile.misc.TileSecurity;
import appeng.tile.networking.TileWireless;

import com.google.common.hash.Hashing;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.annotations.SerializedName;
import com.gtnewhorizon.structurelib.util.XSTR;
import com.recursive_pineapple.matter_manipulator.MMMod;
import com.recursive_pineapple.matter_manipulator.asm.Optional;
import com.recursive_pineapple.matter_manipulator.common.building.AEAnalysisResult;
import com.recursive_pineapple.matter_manipulator.common.building.AEPartData;
import com.recursive_pineapple.matter_manipulator.common.building.BlockAnalyzer;
import com.recursive_pineapple.matter_manipulator.common.building.BlockAnalyzer.RegionAnalysis;
import com.recursive_pineapple.matter_manipulator.common.building.BlockSpec;
import com.recursive_pineapple.matter_manipulator.common.building.GTAnalysisResult;
import com.recursive_pineapple.matter_manipulator.common.building.ImmutableBlockSpec;
import com.recursive_pineapple.matter_manipulator.common.building.InteropConstants;
import com.recursive_pineapple.matter_manipulator.common.building.PendingBlock;
import com.recursive_pineapple.matter_manipulator.common.building.PortableItemStack;
import com.recursive_pineapple.matter_manipulator.common.building.SmartCopyIntegration;
import com.recursive_pineapple.matter_manipulator.common.building.SmartCopyIntegration.SmartCopyAction;
import com.recursive_pineapple.matter_manipulator.common.building.fsm.FSMAnalysisAnalyzer;
import com.recursive_pineapple.matter_manipulator.common.building.fsm.FSMAnalyzer;
import com.recursive_pineapple.matter_manipulator.common.building.fsm.FSMCableAnalyzer;
import com.recursive_pineapple.matter_manipulator.common.building.fsm.FSMExchangeAnalyzer;
import com.recursive_pineapple.matter_manipulator.common.building.fsm.FSMGeomAnalyzer;
import com.recursive_pineapple.matter_manipulator.common.building.fsm.FSMSmartCopyApplyAnalyzer;
import com.recursive_pineapple.matter_manipulator.common.building.fsm.FSMSmartCopyPostAnalyzer;
import com.recursive_pineapple.matter_manipulator.common.data.WeightedSpecList;
import com.recursive_pineapple.matter_manipulator.common.items.MMUpgrades;
import com.recursive_pineapple.matter_manipulator.common.items.manipulator.ItemMatterManipulator.ManipulatorTier;
import com.recursive_pineapple.matter_manipulator.common.persist.BitSetJsonAdapter;
import com.recursive_pineapple.matter_manipulator.common.persist.NBTJsonAdapter;
import com.recursive_pineapple.matter_manipulator.common.persist.StaticEnumJsonAdapter;
import com.recursive_pineapple.matter_manipulator.common.persist.UIDJsonAdapter;
import com.recursive_pineapple.matter_manipulator.common.persist.WeightedListJsonAdapter;
import com.recursive_pineapple.matter_manipulator.common.uplink.IUplinkMulti;
import com.recursive_pineapple.matter_manipulator.common.utils.MMUtils;
import com.recursive_pineapple.matter_manipulator.common.utils.Mods;
import com.recursive_pineapple.matter_manipulator.common.utils.Mods.Names;
import com.recursive_pineapple.matter_manipulator.common.utils.voxels.ShapeIterator;

import org.joml.Vector3f;
import org.joml.Vector3i;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.objects.ObjectOpenHashSet;
import tectech.thing.CustomItemList;
import tectech.thing.metaTileEntity.hatch.MTEHatchDynamoTunnel;
import tectech.thing.metaTileEntity.hatch.MTEHatchEnergyTunnel;
import tectech.thing.metaTileEntity.pipe.MTEPipeLaser;
import tectech.thing.metaTileEntity.pipe.MTEPipeLaserMirror;

/**
 * The NBT state of a manipulator.
 */
public class MMState {

    static final Gson GSON = new GsonBuilder()
        .registerTypeAdapter(UniqueIdentifier.class, new UIDJsonAdapter())
        .registerTypeAdapter(NBTTagCompound.class, new NBTJsonAdapter())
        .registerTypeAdapter(ForgeDirection.class, new StaticEnumJsonAdapter<>(ForgeDirection.class))
        .registerTypeAdapter(WeightedSpecList.class, new WeightedListJsonAdapter())
        .registerTypeAdapter(BitSet.class, new BitSetJsonAdapter())
        .create();

    @SerializedName("jv")
    private int jsonVersion = LASTEST_JSON_VERSION;
    @SerializedName("dv")
    private int dataVersion = LASTEST_DATA_VERSION;

    public MMConfig config = new MMConfig();

    public Long encKey, uplinkAddress;
    public double charge;

    public BitSet installedUpgrades = new BitSet();
    public transient int upgradeProvidedCapabilities;

    public transient ItemMatterManipulator manipulator;

    @Optional(Names.APPLIED_ENERGISTICS2)
    public transient IActionHost actionHost;
    @Optional(Names.APPLIED_ENERGISTICS2)
    public transient IGridNode gridNode;
    @Optional(Names.APPLIED_ENERGISTICS2)
    public transient IGrid grid;
    @Optional(Names.APPLIED_ENERGISTICS2)
    public transient IStorageGrid storageGrid;
    @Optional(Names.APPLIED_ENERGISTICS2)
    public transient IMEMonitor<IAEItemStack> itemStorage;

    private static long lastP2PFrequency;

    public static MMState load(NBTTagCompound tag) {
        JsonObject obj = (JsonObject) MMUtils.toJsonObject(tag);

        migrateJson(obj);

        MMState state = GSON.fromJson(obj, MMState.class);

        if (state == null) state = new MMState();
        if (state.config == null) state.config = new MMConfig();
        // Gson loads an enum name it does not know as null
        if (state.config.interfaceCopyMode == null) state.config.interfaceCopyMode = InterfaceCopyMode.COPY;
        if (state.config.p2pInterfaceCopyMode == null) {
            state.config.p2pInterfaceCopyMode = P2PInterfaceCopyMode.COPY_PATTERNS;
        }

        state.migrate();
        state.onLoad();

        return state;
    }

    public NBTTagCompound save() {
        return (NBTTagCompound) MMUtils.toNbt(GSON.toJsonTree(this));
    }

    @SuppressWarnings("MethodDoesntCallSuperMethod")
    public MMState clone() {
        MMState copy = load(save());

        copy.manipulator = this.manipulator;

        return copy;
    }

    private static final int LASTEST_JSON_VERSION = 4;
    private static final int LASTEST_DATA_VERSION = 0;

    private static void migrateJson(JsonObject obj) {
        int version = obj.has("jv") ? obj.get("jv").getAsInt() : LASTEST_JSON_VERSION;

        if (version == 0) {
            if (obj.get("config") instanceof JsonObject config) {
                config.remove("corners");
                config.remove("edges");
                config.remove("faces");
                config.remove("volumes");
                config.remove("cables");
                config.remove("replaceWhitelist");
                config.remove("replaceWith");
            }

            version = 1;
        }

        if (version == 1) {
            try {
                if (obj.get("installedUpgrades") != null && obj.get("installedUpgrades").isJsonArray()) {
                    // Load with the default encoder
                    BitSet bitSet = new Gson().fromJson(obj.get("installedUpgrades"), BitSet.class);

                    // Save with the new encoder
                    obj.add("installedUpgrades", GSON.toJsonTree(bitSet));
                }
            } catch (Throwable t) {
                MMMod.LOG.error("Could not migrate installedUpgrades: your MM upgrades may have been deleted.", t);
            }

            version = 2;
        }

        if (version == 2) {
            if (obj.get("config") instanceof JsonObject config && config.has("replaceInterfacesWithP2P")) {
                if (config.get("replaceInterfacesWithP2P").getAsBoolean()) {
                    config.addProperty("interfaceCopyMode", InterfaceCopyMode.CONVERT_TO_P2P.name());
                    config.addProperty("p2pInterfaceCopyMode", P2PInterfaceCopyMode.LINK_TO_ORIGINAL.name());
                }

                config.remove("replaceInterfacesWithP2P");
            }

            version = 3;
        }

        if (version == 3) {
            if (obj.get("config") instanceof JsonObject config && config.has("coordC")) {
                config.add("pastePoint", config.remove("coordC"));
            }

            version = 4;
        }

        obj.addProperty("jv", version);
    }

    private void migrate() {

    }

    private void onLoad() {
        for (MMUpgrades upgrade : getInstalledUpgrades()) {
            upgradeProvidedCapabilities |= upgrade.providesCaps;
        }
    }

    /**
     * True if the ME system could be connected to.
     */
    public boolean hasMEConnection() {
        if (!AppliedEnergistics2.isModLoaded()) return false;

        return encKey != null && actionHost != null && gridNode != null && grid != null && storageGrid != null && itemStorage != null;
    }

    /**
     * Tries to connect to an ME system, if possible.
     */
    @Optional(Names.APPLIED_ENERGISTICS2)
    public boolean connectToMESystem() {
        grid = null;
        storageGrid = null;
        itemStorage = null;

        if (encKey == null) return false;

        ILocatable grid = AEApi.instance()
            .registries()
            .locatable()
            .getLocatableBy(encKey);

        if (grid instanceof TileSecurity security) {
            this.actionHost = security;
            this.gridNode = security.getGridNode(ForgeDirection.UNKNOWN);
            if (this.gridNode != null) {
                this.grid = this.gridNode.getGrid();
                this.storageGrid = this.grid.getCache(IStorageGrid.class);
                if (this.storageGrid != null) {
                    this.itemStorage = this.storageGrid.getItemInventory();
                }
            }
        } else if (grid instanceof TileWireless wireless) {
            this.actionHost = wireless;
            this.gridNode = wireless.getGridNode(ForgeDirection.UNKNOWN);
            if (this.gridNode != null) {
                this.grid = this.gridNode.getGrid();
                this.storageGrid = this.grid.getCache(IStorageGrid.class);
                if (this.storageGrid != null) {
                    this.itemStorage = this.storageGrid.getItemInventory();
                }
            }
        }

        return hasMEConnection();
    }

    @Optional(Names.APPLIED_ENERGISTICS2)
    private transient IWirelessAccessPoint prevAccessPoint;

    /**
     * Checks if the player is currently within range of an access point and the access point is online.
     */
    public boolean canInteractWithAE(EntityPlayer player) {
        if (!AppliedEnergistics2.isModLoaded()) return false;

        if (grid == null) { return false; }

        IEnergyGrid eg = grid.getCache(IEnergyGrid.class);
        if (!eg.isNetworkPowered()) { return false; }

        ISecurityGrid sec = grid.getCache(ISecurityGrid.class);
        if (!sec.hasPermission(player, SecurityPermissions.EXTRACT) || !sec.hasPermission(player, SecurityPermissions.INJECT)) { return false; }

        if (checkAEDistance(player, prevAccessPoint)) { return true; }

        for (IGridNode node : grid.getMachines(TileWireless.class)) {
            if (checkAEDistance(player, (IWirelessAccessPoint) node.getMachine())) {
                prevAccessPoint = (IWirelessAccessPoint) node.getMachine();
                return true;
            }
        }

        prevAccessPoint = null;

        return false;
    }

    @Optional(Names.APPLIED_ENERGISTICS2)
    private boolean checkAEDistance(EntityPlayer player, IWirelessAccessPoint accessPoint) {
        if (accessPoint != null && accessPoint.getGrid() == grid && accessPoint.isActive()) {
            DimensionalCoord coord = accessPoint.getLocation();

            if (coord.getWorld().provider.dimensionId != player.worldObj.provider.dimensionId) { return false; }

            double distance = player.getDistanceSq(coord.x, coord.y, coord.z);

            return Math.pow(accessPoint.getRange(), 2) >= distance;
        } else {
            return false;
        }
    }

    public transient IUplinkMulti uplink;

    /**
     * Tries to connect to the uplink, if possible.
     */
    public boolean connectToUplink() {
        uplink = null;

        if (uplinkAddress != null && uplinkAddress != 0) {
            uplink = IUplinkMulti.getUplink(uplinkAddress);

            if (uplink != null) {
                if (!uplink.isActive()) {
                    uplink = null;
                }
            }
        }

        return hasUplinkConnection();
    }

    public boolean hasUplinkConnection() {
        return uplink != null;
    }

    public boolean hasCap(int cap) {
        return (manipulator.tier.capabilities & cap) == cap || (upgradeProvidedCapabilities & cap) == cap;
    }

    public Transform getTransform() {
        if (config.transform == null) config.transform = new Transform();
        return config.transform;
    }

    // #region Pending blocks

    /**
     * Gets the pending blocks for this manipulator.
     * Note: moving uses a special algorithm, so its value returned here should only be used for drawing the hints.
     *
     * @Deprecated See {@link FSMAnalyzer}
     */
    @Deprecated
    public List<PendingBlock> getPendingBlocks(ManipulatorTier tier, World world) {
        return getPendingBlocks(tier, world, null);
    }

    /**
     * @param filter Previews only: skips the blocks outside it.
     */
    public List<PendingBlock> getPendingBlocks(ManipulatorTier tier, World world, DistanceFilter filter) {
        return switch (config.placeMode) {
            case COPYING, MOVING -> getAnalysis(world, filter);
            case GEOMETRY -> getGeomPendingBlocks(world, filter);
            case EXCHANGING -> getExchangeBlocks(tier, world, filter);
            case CABLES -> getCableBlocks(world);
        };
    }

    /** Keeps the blocks within a distance of a point, and counts the ones it skips. */
    public static class DistanceFilter {

        private final int x, y, z, maxDistance;
        private final long maxDistance2;
        public long skipped;

        public DistanceFilter(int x, int y, int z, int maxDistance) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.maxDistance = maxDistance;
            this.maxDistance2 = (long) maxDistance * maxDistance;
        }

        public boolean keep(int bx, int by, int bz) {
            long dx = bx - x, dy = by - y, dz = bz - z;

            if (dx * dx + dy * dy + dz * dz <= maxDistance2) return true;

            skipped++;
            return false;
        }
    }

    /**
     * @Deprecated see {@link FSMAnalysisAnalyzer}
     */
    @Deprecated
    private List<PendingBlock> getAnalysis(World world, DistanceFilter filter) {
        Location coordA = config.coordA;
        Location coordB = config.coordB;
        Location pastePoint = config.pastePoint;

        if (!Location.areCompatible(coordA, coordB, pastePoint) || !coordA.isInWorld(world)) { return new ArrayList<>(); }

        Transform t = config.placeMode == PlaceMode.COPYING ? getTransform() : null;

        if (t != null) t.cacheRotation();

        Predicate<Vector3i> keepSource = voxel -> !config.isExcluded(voxel.x, voxel.y, voxel.z);
        Vector3i clipMin = null, clipMax = null;

        if (filter != null && (t == null || config.arraySpan == null)) {
            Vector3i dest = new Vector3i();

            keepSource = keepSource.and(voxel -> {
                dest.set(voxel).sub(coordA.x, coordA.y, coordA.z);
                if (t != null) t.apply(dest);

                return filter.keep(dest.x + pastePoint.x, dest.y + pastePoint.y, dest.z + pastePoint.z);
            });

            int r = filter.maxDistance;
            Vector3i c1 = toSource(filter.x - r - pastePoint.x, filter.y - r - pastePoint.y, filter.z - r - pastePoint.z, t);
            Vector3i c2 = toSource(filter.x + r - pastePoint.x, filter.y + r - pastePoint.y, filter.z + r - pastePoint.z, t);

            clipMin = new Vector3i(c1).min(c2)
                .add(coordA.x, coordA.y, coordA.z)
                .max(new Vector3i(coordA.x, coordA.y, coordA.z).min(new Vector3i(coordB.x, coordB.y, coordB.z)));
            clipMax = new Vector3i(c1).max(c2)
                .add(coordA.x, coordA.y, coordA.z)
                .min(new Vector3i(coordA.x, coordA.y, coordA.z).max(new Vector3i(coordB.x, coordB.y, coordB.z)));

            Vector3i size = MMUtils.getRegionDeltas(coordA, coordB).absolute().add(1, 1, 1);
            long looped = (long) Math.max(0, clipMax.x - clipMin.x + 1) * Math.max(0, clipMax.y - clipMin.y + 1) * Math.max(0, clipMax.z - clipMin.z + 1);

            filter.skipped += (long) size.x * size.y * size.z - looped;
        }

        // MOVING's result is only used visually since it has a special build algorithm
        RegionAnalysis analysis = BlockAnalyzer
            .analyzeRegion(world, coordA, coordB, config.placeMode == PlaceMode.COPYING, clipMin, clipMax, keepSource);

        if (config.placeMode == PlaceMode.COPYING) {
            applySmartCopySubstitutions(world, analysis.blocks, coordA);
        }

        if (config.placeMode == PlaceMode.COPYING) {
            // apply rotation
            for (PendingBlock block : analysis.blocks) {
                Vector3i v = t.apply(block.toVec());

                block.x = v.x;
                block.y = v.y;
                block.z = v.z;

                block.transform(t);
            }

            // offset to the correct location (needs to be after rotating)
            for (PendingBlock block : analysis.blocks) {
                block.x += pastePoint.x;
                block.y += pastePoint.y;
                block.z += pastePoint.z;
            }

            // copy the blocks (arraying)
            if (config.arraySpan != null) {
                List<PendingBlock> base = new ArrayList<>(analysis.blocks);
                analysis.blocks.clear();

                MMUtils.forEachArrayOffset(config.arraySpan, analysis.deltas, d -> {
                    t.apply(d);

                    List<PendingBlock> copy = new ArrayList<>(base.size());

                    for (PendingBlock original : base) {
                        if (filter != null && !filter.keep(original.x + d.x, original.y + d.y, original.z + d.z)) continue;

                        PendingBlock dup = original.clone();
                        dup.x += d.x;
                        dup.y += d.y;
                        dup.z += d.z;
                        copy.add(dup);
                    }

                    if (AppliedEnergistics2.isModLoaded()) giveCopiedP2PInputsNewFrequencies(copy, pastePoint, d);

                    analysis.blocks.addAll(copy);
                });
            } else if (AppliedEnergistics2.isModLoaded()) {
                giveCopiedP2PInputsNewFrequencies(analysis.blocks, pastePoint, new Vector3i());
            }

            analysis.deltas = t.apply(analysis.deltas);

            t.uncacheRotation();
        } else {
            for (PendingBlock block : analysis.blocks) {
                block.x += pastePoint.x;
                block.y += pastePoint.y;
                block.z += pastePoint.z;
            }
        }

        return analysis.blocks;
    }

    /**
     * @Deprecated see {@link FSMSmartCopyApplyAnalyzer}
     */
    @Deprecated
    private void applySmartCopySubstitutions(World world, List<PendingBlock> blocks, Location coordA) {
        if (GregTech.isModLoaded() && config.replaceCribsWithProxies && hasCap(ItemMatterManipulator.ALLOW_SMART_COPY)) {
            applySmartCopyCribs(world, blocks, coordA);
        }

        if (AppliedEnergistics2.isModLoaded()) {
            applyP2PInterfaceCopyMode(blocks);

            if (config.interfaceCopyMode == InterfaceCopyMode.CONVERT_TO_P2P) {
                applySmartCopyP2P(world, blocks, coordA);
            }
        }
    }

    /**
     * @Deprecated see
     *             {@link FSMSmartCopyApplyAnalyzer#applySmartCopyCrib(World, PendingBlock, Location, BlockSpec)}
     */
    @Deprecated
    @Optional(Names.GREG_TECH_NH)
    private void applySmartCopyCribs(World world, List<PendingBlock> blocks, Location coordA) {
        ItemStack proxyStack = ItemList.Hatch_CraftingInput_Bus_Slave.get(1L);
        if (proxyStack == null) return;

        ImmutableBlockSpec proxySpec = new BlockSpec().setObject(proxyStack);

        for (PendingBlock block : blocks) {
            int srcX = coordA.x + block.x;
            int srcY = coordA.y + block.y;
            int srcZ = coordA.z + block.z;

            TileEntity te = world.getTileEntity(srcX, srcY, srcZ);
            if (!(te instanceof IGregTechTileEntity igte)) continue;

            IMetaTileEntity mte = igte.getMetaTileEntity();
            if (!(mte instanceof MTEHatchCraftingInputME)) continue;

            block.spec = proxySpec;
            SmartCopyIntegration sc = new SmartCopyIntegration();
            sc.action = SmartCopyAction.CRIB_TO_PROXY;
            sc.sourceX = srcX;
            sc.sourceY = srcY;
            sc.sourceZ = srcZ;
            block.smartCopy = sc;

            NBTTagCompound proxyData = new NBTTagCompound();
            proxyData.setString("type", "craftingInputProxy");
            NBTTagCompound masterNBT = new NBTTagCompound();
            masterNBT.setInteger("x", srcX);
            masterNBT.setInteger("y", srcY);
            masterNBT.setInteger("z", srcZ);
            proxyData.setTag("master", masterNBT);

            GTAnalysisResult gtResult = block.gt instanceof GTAnalysisResult ? (GTAnalysisResult) block.gt : new GTAnalysisResult();
            gtResult.mGTData = MMUtils.toJsonObject(proxyData);
            gtResult.mGTGhostCircuit = 0;
            block.gt = gtResult;

            block.ae = null;
            block.inventory = null;
        }
    }

    /**
     * Replaces patterned ME Interface parts in the analyzed blocks with P2P ME Interface tunnels.
     * For each interface part that has patterns, this:
     * 1. Swaps the part in the analysis to a P2P tunnel (output side) with a unique frequency
     * 2. Records a P2PInfo so that PendingBuild can later place a matching P2P tunnel
     * (input side) at the original source location, preserving the patterns there
     * The result is that all pasted copies route patterns through P2P back to the single source interface.
     *
     * @Deprecated see
     *             {@link FSMSmartCopyApplyAnalyzer#applySmartCopyP2P(World, PendingBlock, Location, AEPartData[])}
     */
    @Deprecated
    @Optional(Names.APPLIED_ENERGISTICS2)
    private void applySmartCopyP2P(World world, List<PendingBlock> blocks, Location coordA) {
        ItemStack p2pIfaceStack = AEApi.instance().definitions().parts().p2PTunnelMEInterface().maybeStack(1).orNull();
        if (p2pIfaceStack == null) return;

        ItemStack p2pDualIfaceStack = null;
        if (Mods.AE2FluidCraft.isModLoaded()) {
            p2pDualIfaceStack = getFluidP2PInterfaceStack();
        }

        for (PendingBlock block : blocks) {
            if (!(block.ae instanceof AEAnalysisResult aeResult)) continue;
            if (aeResult.mAEParts == null) continue;

            int srcX = coordA.x + block.x;
            int srcY = coordA.y + block.y;
            int srcZ = coordA.z + block.z;

            for (int i = 0; i < aeResult.mAEParts.length; i++) {
                AEPartData partData = aeResult.mAEParts[i];
                if (partData == null) continue;
                if (partData.mAEPatterns == null) continue;
                if (partData.isP2P()) continue;

                boolean isDual = p2pDualIfaceStack != null && isFluidInterfaceStack(partData.mPart);
                ItemStack replacementStack = isDual ? p2pDualIfaceStack : p2pIfaceStack;

                ForgeDirection side = AEAnalysisResult.ALL_DIRECTIONS[i];
                long freq = nextP2PFrequency();
                PortableItemStack sourcePart = partData.mPart;

                // Replace the interface part with a P2P tunnel in the analysis
                partData.mPart = new PortableItemStack(replacementStack);
                partData.mP2POutput = true;
                partData.mP2PFreq = freq;
                partData.mAEPatterns = null;

                if (block.smartCopy == null) {
                    block.smartCopy = new SmartCopyIntegration();
                }
                block.smartCopy.action = SmartCopyAction.INTERFACE_TO_P2P;

                if (block.smartCopy.p2pActions == null) {
                    block.smartCopy.p2pActions = new ArrayList<>();
                }

                // Record info for the source-side P2P placement (done later by PendingBuild)
                SmartCopyIntegration.P2PInfo info = new SmartCopyIntegration.P2PInfo();
                info.freq = freq;
                info.srcX = srcX;
                info.srcY = srcY;
                info.srcZ = srcZ;
                info.srcSide = side;
                info.destSide = side;
                info.p2pItem = new PortableItemStack(replacementStack);
                info.sourcePart = sourcePart;
                block.smartCopy.p2pActions.add(info);
            }
        }
    }

    /**
     * @Deprecated see {@link FSMSmartCopyApplyAnalyzer#applyP2PInterfaceCopyMode(AEPartData[])}
     */
    @Deprecated
    @Optional(Names.APPLIED_ENERGISTICS2)
    private void applyP2PInterfaceCopyMode(List<PendingBlock> blocks) {
        if (config.p2pInterfaceCopyMode != P2PInterfaceCopyMode.LINK_TO_ORIGINAL) return;

        for (AEPartData partData : getBoundP2PInterfaces(blocks)) {
            partData.mP2POutput = true;
            partData.mAEPatterns = null;
        }
    }

    /**
     * AE allows one input per frequency. The new frequency depends only on the old one and the paste position, so
     * analysing the same paste again gives the same result.
     *
     * @Deprecated see
     *             {@link FSMSmartCopyPostAnalyzer#postP2pInputNewFrequency(AEPartData[], LongOpenHashSet, Location, Vector3i)}
     */
    @Deprecated
    @Optional(Names.APPLIED_ENERGISTICS2)
    private void giveCopiedP2PInputsNewFrequencies(List<PendingBlock> copy, Location dest, Vector3i arrayOffset) {
        if (config.p2pInterfaceCopyMode != P2PInterfaceCopyMode.COPY_PATTERNS) return;

        List<AEPartData> p2ps = getBoundP2PInterfaces(copy);

        Set<Long> copiedInputs = new HashSet<>();

        for (AEPartData partData : p2ps) {
            if (!partData.mP2POutput) copiedInputs.add(partData.mP2PFreq);
        }

        if (copiedInputs.isEmpty()) return;

        for (AEPartData partData : p2ps) {
            if (copiedInputs.contains(partData.mP2PFreq)) {
                partData.mP2PFreq = getCopiedFrequency(partData.mP2PFreq, dest, arrayOffset);
            }
        }
    }

    public static long getCopiedFrequency(long original, Location dest, Vector3i arrayOffset) {
        long freq = Hashing.murmur3_128()
            .newHasher()
            .putLong(original)
            .putInt(dest.worldId)
            .putInt(dest.x + arrayOffset.x)
            .putInt(dest.y + arrayOffset.y)
            .putInt(dest.z + arrayOffset.z)
            .hash()
            .asLong();

        return freq == 0 || freq == original ? freq + 1 : freq;
    }

    @Optional(Names.APPLIED_ENERGISTICS2)
    private static List<AEPartData> getBoundP2PInterfaces(List<PendingBlock> blocks) {
        List<AEPartData> out = new ArrayList<>();

        for (PendingBlock block : blocks) {
            if (!(block.ae instanceof AEAnalysisResult aeResult)) continue;
            if (aeResult.mAEParts == null) continue;

            for (AEPartData partData : aeResult.mAEParts) {
                if (partData == null || partData.mP2PFreq == 0) continue;
                if (!partData.isPartSubclassOf(PartP2PInterface.class)) continue;

                out.add(partData);
            }
        }

        return out;
    }

    public static synchronized long nextP2PFrequency() {
        lastP2PFrequency = Math.max(System.currentTimeMillis(), lastP2PFrequency + 1);
        return lastP2PFrequency;
    }

    @com.recursive_pineapple.matter_manipulator.asm.Optional(Names.AE2_FLUID_CRAFT)
    public static ItemStack getFluidP2PInterfaceStack() {
        var item = com.glodblock.github.loader.ItemAndBlockHolder.FLUID_INTERFACE_P2P;
        return item != null ? new ItemStack(item) : null;
    }

    @com.recursive_pineapple.matter_manipulator.asm.Optional(Names.AE2_FLUID_CRAFT)
    public static boolean isFluidInterfaceStack(PortableItemStack stack) {
        var item = com.glodblock.github.loader.ItemAndBlockHolder.FLUID_INTERFACE;
        return item != null && stack != null && stack.item != null && stack.getItem() == item;
    }

    /**
     * @Deprecated see {@link FSMExchangeAnalyzer}
     */
    @Deprecated
    private List<PendingBlock> getExchangeBlocks(ManipulatorTier tier, World world, DistanceFilter filter) {
        Location coordA = config.coordA;
        Location coordB = config.coordB;

        if (!Location.areCompatible(coordA, coordB) || !coordA.isInWorld(world)) { return new ArrayList<>(); }

        if (config.replaceWhitelist == null || config.replaceWhitelist.specs.isEmpty()) { return new ArrayList<>(); }

        if (config.replaceWith.specs.size() > 1) filter = null;

        Vector3i deltas = MMUtils.getRegionDeltas(coordA, coordB);

        ArrayList<PendingBlock> pending = new ArrayList<>();

        XSTR rng = new XSTR(config.hashCode());

        BlockSpec existing = new BlockSpec();

        boolean replacingAir = config.replaceWhitelist.contains(BlockSpec.air());

        for (Vector3i voxel : MMUtils.getBlocksInBB(coordA, deltas)) {
            int x = voxel.x;
            int y = voxel.y;
            int z = voxel.z;

            if (config.isExcluded(x, y, z)) continue;

            if (filter != null && !filter.keep(x, y, z)) continue;

            if (!replacingAir) {
                if (world.isAirBlock(x, y, z)) continue;
            }

            BlockSpec.fromBlock(existing, world, x, y, z);

            if (!replacingAir) {
                if (existing.isAir()) continue;
            }

            if (AppliedEnergistics2.isModLoaded()) {
                // get ae cable if possible
                MMUtils.getAECable(existing, world, x, y, z);
            }

            if (!config.replaceWhitelist.containsEquivalent(existing)) continue;

            ImmutableBlockSpec replacement = config.replaceWith.get(rng);
            ImmutableBlockSpec block = replacement;

            if (hasCap(ItemMatterManipulator.ALLOW_CABLES)) {
                if (AppliedEnergistics2.isModLoaded() && MMUtils.isAECable(replacement)) {
                    block = InteropConstants.AE_BLOCK_CABLE.toSpec();
                }
            }

            PendingBlock rep = block.instantiate(world, x, y, z);

            rep.analyze(world.getTileEntity(x, y, z), PendingBlock.ANALYZE_ALL);
            rep.migrate();

            if (hasCap(ItemMatterManipulator.ALLOW_CABLES)) {
                if (AppliedEnergistics2.isModLoaded() && MMUtils.isAECable(replacement)) {
                    placingAECable(rep, replacement);
                }
            }

            pending.add(rep);
        }

        return pending;
    }

    @Optional(Names.APPLIED_ENERGISTICS2)
    public void placingAECable(PendingBlock pendingBlock, ImmutableBlockSpec cable) {
        if (pendingBlock.ae == null) pendingBlock.ae = new AEAnalysisResult();

        AEAnalysisResult ae = (AEAnalysisResult) pendingBlock.ae;

        if (ae.mAEParts == null) ae.mAEParts = new AEPartData[7];

        ae.mAEParts[ForgeDirection.UNKNOWN.ordinal()] = new AEPartData(((IPartItem) cable.getItem()).createPartFromItemStack(cable.toStack(1)));
    }

    /**
     * @Deprecated see {@link FSMCableAnalyzer}
     */
    @Deprecated
    private List<PendingBlock> getCableBlocks(World world) {
        Location coordA = config.coordA;
        Location coordB = config.coordB;

        if (!Location.areCompatible(coordA, coordB) || !coordA.isInWorld(world)) { return new ArrayList<>(); }

        List<Vector3i> path = getCablePath(getCablePoints(coordA.toVec(), config.cableCorners, coordB.toVec()));
        Set<Vector3i> voxels = new LinkedHashSet<>(path);

        ArrayList<PendingBlock> out = new ArrayList<>();

        if (config.cables == null) {
            BlockSpec pooled = new BlockSpec();

            for (Vector3i voxel : voxels) {
                if (AppliedEnergistics2.isModLoaded()) {
                    if (MMUtils.getAECable(pooled, world, voxel.x, voxel.y, voxel.z)) {
                        PendingBlock pendingBlock = InteropConstants.AE_BLOCK_CABLE.toSpec().instantiate(world, voxel.x, voxel.y, voxel.z);

                        pendingBlock.analyze(world.getTileEntity(voxel.x, voxel.y, voxel.z), PendingBlock.ANALYZE_ALL);

                        clearAECable(pendingBlock);

                        out.add(pendingBlock);

                        continue;
                    }
                }

                out.add(BlockSpec.AIR.instantiate(world, voxel.x, voxel.y, voxel.z));
            }
        } else {
            Block block = Block.getBlockFromItem(config.cables.getItem());

            if (GregTech.isModLoaded()) {
                getGTCables(path, out, block, world, config.cables);
            }

            if (AppliedEnergistics2.isModLoaded()) {
                getAECables(voxels, out, block, world, config.cables);
            }

            if (Mods.OpenComputers.isModLoaded()) {
                getOCCables(voxels, out, block, world, config.cables);
            }
        }

        return out;
    }

    /**
     * Gets the points of a cable path: A, every corner inbetween A and B, then B.
     * Each point is pinned to the axes of the point before it, so that every segment is axis-aligned.
     */
    public static List<Vector3i> getCablePoints(Vector3i a, @Nullable List<Vector3i> corners, @Nullable Vector3i b) {
        List<Vector3i> points = new ArrayList<>();

        points.add(new Vector3i(a));

        if (corners != null) {
            for (Vector3i corner : corners) {
                addCablePoint(points, corner);
            }
        }

        if (b != null) addCablePoint(points, b);

        return points;
    }

    private static void addCablePoint(List<Vector3i> points, Vector3i point) {
        Vector3i last = points.get(points.size() - 1);
        Vector3i pinned = pinToAxes(last, point);

        if (!pinned.equals(last)) points.add(pinned);
    }

    /**
     * Gets every voxel along a cable path, in order. Each voxel is adjacent to the one before it. A voxel may appear
     * more than once if the path crosses itself.
     */
    public static List<Vector3i> getCablePath(List<Vector3i> points) {
        List<Vector3i> path = new ArrayList<>();

        path.add(points.get(0));

        for (int i = 1; i < points.size(); i++) {
            Vector3i start = points.get(i - 1), end = points.get(i);

            List<Vector3i> segment = getLineVoxels(start.x, start.y, start.z, end.x, end.y, end.z);

            // the first voxel is the previous segment's last voxel
            path.addAll(segment.subList(1, segment.size()));
        }

        return path;
    }

    /**
     * @Deprecated see {@link FSMCableAnalyzer#getOCCable(Vector3i, World, ImmutableBlockSpec)}
     */
    @Deprecated
    private void getOCCables(
        Set<Vector3i> voxels,
        List<PendingBlock> out,
        Block block,
        World world,
        ImmutableBlockSpec cable
    ) {
        if (InteropConstants.OC_CABLE.matches(block, 0)) {
            for (Vector3i voxel : voxels) {
                out.add(cable.instantiate(world, voxel.x, voxel.y, voxel.z));
            }
        }
    }

    /**
     * @Deprecated see {@link FSMCableAnalyzer#getGTCable(Vector3i, byte, byte, World, ImmutableBlockSpec)}
     */
    @Deprecated
    @Optional(Names.GREG_TECH_NH)
    private void getGTCables(List<Vector3i> path, List<PendingBlock> out, Block block, World world, ImmutableBlockSpec cable) {
        if (block instanceof BlockMachines) {
            // connect each voxel to the voxels before and after it in the path, so that corners connect both ways
            Map<Vector3i, Integer> connections = new LinkedHashMap<>();

            for (int i = 0; i < path.size(); i++) {
                Vector3i voxel = path.get(i);

                int flags = connections.getOrDefault(voxel, 0);

                // the voxels before and after this one
                for (int j = i - 1; j <= i + 1; j += 2) {
                    if (j < 0 || j >= path.size()) continue;

                    ForgeDirection dir = getAxisDirection(voxel, path.get(j));

                    // UNKNOWN's flag isn't a side, so it must not end up in the connections
                    if (dir != ForgeDirection.UNKNOWN) flags |= dir.flag;
                }

                connections.put(voxel, flags);
            }

            ImmutableBlockSpec mirror = isBendableLaserPipe(cable) ? getLaserMirrorSpec() : null;

            if (isLaserPipe(cable)) {
                addCableHatch(world, path.get(0), config.cableHatchA, connections, out);
                addCableHatch(world, path.get(path.size() - 1), config.cableHatchB, connections, out);
            }

            for (Map.Entry<Vector3i, Integer> entry : connections.entrySet()) {
                Vector3i voxel = entry.getKey();

                TileEntity te = world.getTileEntity(voxel.x, voxel.y, voxel.z);

                GTAnalysisResult gt = GTAnalysisResult.analyze(te);

                if (gt == null) gt = new GTAnalysisResult();

                gt.mGTColour = config.cableColour;

                gt.mConnections |= entry.getValue();

                ImmutableBlockSpec spec = mirror != null && isTurn(entry.getValue()) ? mirror : cable;

                PendingBlock pendingBlock = spec.instantiate(world, voxel.x, voxel.y, voxel.z);

                pendingBlock.gt = gt;

                out.add(pendingBlock);
            }
        }
    }

    /**
     * Connects the end of a laser path to the laser hatch that was clicked to place it, and paints the hatch with the
     * cable's colour. Lasers only travel in straight lines, so a hatch beside the path makes the end a mirror.
     * Does nothing unless the clicked block is a laser hatch facing the end of the path.
     */
    @Optional(Names.GREG_TECH_NH)
    public void addCableHatch(World world, Vector3i end, @Nullable Vector3i hatch, Map<Vector3i, Integer> connections, List<PendingBlock> out) {
        if (hatch == null) return;

        if (!(world.getTileEntity(hatch.x, hatch.y, hatch.z) instanceof IGregTechTileEntity igte)) return;

        IMetaTileEntity mte = igte.getMetaTileEntity();

        if (!(mte instanceof MTEHatchEnergyTunnel) && !(mte instanceof MTEHatchDynamoTunnel)) return;

        ForgeDirection front = igte.getFrontFacing();

        // the hatch has to face the end of the path, so it doesn't add hatches that aren't facing the cable
        if (hatch.x + front.offsetX != end.x || hatch.y + front.offsetY != end.y || hatch.z + front.offsetZ != end.z) return;

        connections.merge(end, front.getOpposite().flag, (a, b) -> a | b);

        if (config.cableColour == -1) return;

        GTAnalysisResult gt = new GTAnalysisResult(igte);
        gt.mGTColour = config.cableColour;

        PendingBlock pendingBlock = PendingBlock.fromBlock(world, hatch.x, hatch.y, hatch.z);
        pendingBlock.gt = gt;
        out.add(pendingBlock);
    }

    /**
     * @return True if the cable is a laser pipe, including mirrors.
     */
    @Optional(Names.GREG_TECH_NH)
    public static boolean isLaserPipe(ImmutableBlockSpec cable) {
        return MMUtils.getIndexSafe(GregTechAPI.METATILEENTITIES, cable.getItemMeta()) instanceof MTEPipeLaser;
    }

    /**
     * @return True if the cable is a laser pipe, which needs mirrors to bend.
     */
    @Optional(Names.GREG_TECH_NH)
    private static boolean isBendableLaserPipe(ImmutableBlockSpec cable) {
        IMetaTileEntity mte = MMUtils.getIndexSafe(GregTechAPI.METATILEENTITIES, cable.getItemMeta());

        return mte instanceof MTEPipeLaser && !(mte instanceof MTEPipeLaserMirror);
    }

    @Optional(Names.GREG_TECH_NH)
    public static ImmutableBlockSpec getLaserMirrorSpec() {
        ItemStack stack = CustomItemList.LASERpipeSmart.get(1);

        return new BlockSpec().setObject(stack.getItem(), stack.getItemDamage());
    }

    /**
     * @return True if the connection flags are perpendicular.
     */
    public static boolean isTurn(int flags) {
        if (Integer.bitCount(flags) != 2) return false;

        // straight lines connect to opposite sides: down/up, north/south, west/east
        return flags != (ForgeDirection.DOWN.flag | ForgeDirection.UP.flag) &&
            flags != (ForgeDirection.NORTH.flag | ForgeDirection.SOUTH.flag) &&
            flags != (ForgeDirection.WEST.flag | ForgeDirection.EAST.flag);
    }

    /**
     * @Deprecated see {@link FSMCableAnalyzer#getAECable(Vector3i, World, ImmutableBlockSpec)}
     */
    @Deprecated
    @Optional(Names.APPLIED_ENERGISTICS2)
    private void getAECables(Set<Vector3i> voxels, List<PendingBlock> out, Block block, World world, ImmutableBlockSpec cableSpec) {
        if (cableSpec.getItem() instanceof IPartItem partItem) {
            if (partItem.createPartFromItemStack(cableSpec.toStack(1)) instanceof IPartCable cable) {
                for (Vector3i voxel : voxels) {
                    int x = voxel.x, y = voxel.y, z = voxel.z;

                    AEAnalysisResult ae;

                    if (InteropConstants.AE_BLOCK_CABLE.matches(world.getBlock(x, y, z), 0)) {
                        ae = AEAnalysisResult.analyze(world.getTileEntity(voxel.x, voxel.y, voxel.z));
                    } else {
                        ae = new AEAnalysisResult();
                    }

                    if (ae.mAEParts == null) {
                        ae.mAEParts = new AEPartData[7];
                    }

                    ae.mAEParts[ForgeDirection.UNKNOWN.ordinal()] = new AEPartData(cable);

                    ae.mAEColour = cable.getCableColor();

                    PendingBlock pendingBlock = cableSpec.instantiate(world, x, y, z);

                    pendingBlock.ae = ae;

                    out.add(pendingBlock);
                }
            }
        }
    }

    @Optional(Names.APPLIED_ENERGISTICS2)
    public void clearAECable(PendingBlock pendingBlock) {
        if (pendingBlock.ae == null) return;

        AEAnalysisResult ae = (AEAnalysisResult) pendingBlock.ae;

        if (ae.mAEParts == null) return;

        ae.mAEParts[ForgeDirection.UNKNOWN.ordinal()] = null;
    }

    /**
     * @Deprecated see {@link FSMGeomAnalyzer}
     */
    @Deprecated
    private List<PendingBlock> getGeomPendingBlocks(World world, DistanceFilter filter) {
        Location coordA = config.coordA;
        Location coordB = config.coordB;
        Location coordC = config.coordC;

        if (!Location.areCompatible(coordA, coordB) || !coordA.isInWorld(world)) { return new ArrayList<>(); }

        if (config.shape.requiresC()) {
            if (!Location.areCompatible(coordA, coordC) || !coordA.isInWorld(world)) { return new ArrayList<>(); }
        }

        if (config.shape.requiresD() && !Location.areCompatible(coordA, config.coordD)) return new ArrayList<>();

        int x1 = config.coordA.x;
        int y1 = config.coordA.y;
        int z1 = config.coordA.z;
        int x2 = config.coordB.x;
        int y2 = config.coordB.y;
        int z2 = config.coordB.z;

        int minX = Math.min(x1, x2);
        int minY = Math.min(y1, y2);
        int minZ = Math.min(z1, z2);
        int maxX = Math.max(x1, x2);
        int maxY = Math.max(y1, y2);
        int maxZ = Math.max(z1, z2);

        ArrayList<PendingBlock> pending = new ArrayList<>();

        switch (config.shape) {
            case LINE: {
                iterateLine(pending, x1, y1, z1, x2, y2, z2);
                break;
            }
            case CUBE: {
                iterateCube(pending, minX, minY, minZ, maxX, maxY, maxZ, filter);
                break;
            }
            case SPHERE: {
                iterateSphere(pending, minX, minY, minZ, maxX, maxY, maxZ, filter);
                break;
            }
            case CYLINDER: {
                iterateCylinder(pending, coordA.toVec(), coordB.toVec(), coordC.toVec(), filter);
                break;
            }
            case CONE:
            case PYRAMID:
            case TORUS:
            case POLYGON_TUBE:
            case PLANE:
            case TRIANGLE:
            case TETRAHEDRON: {
                iterateShape(pending, filter);
                break;
            }
        }

        return pending;
    }

    /**
     * @Deprecated see {@link com.recursive_pineapple.matter_manipulator.common.utils.voxels.LineIterator}
     */
    @Deprecated
    private static List<Vector3i> getLineVoxels(int x1, int y1, int z1, int x2, int y2, int z2) {
        List<Vector3i> voxels = new ArrayList<>();

        int dx = Math.abs(x1 - x2), dy = Math.abs(y1 - y2), dz = Math.abs(z1 - z2);
        int sx = x1 < x2 ? 1 : -1, sy = y1 < y2 ? 1 : -1, sz = z1 < z2 ? 1 : -1;

        voxels.add(new Vector3i(x1, y1, z1));

        if (dx >= dy && dx >= dz) {
            int p1 = 2 * dy - dx;
            int p2 = 2 * dz - dx;

            while (x1 != x2) {
                x1 += sx;

                if (p1 >= 0) {
                    y1 += sy;
                    p1 -= 2 * dx;
                }
                if (p2 >= 0) {
                    z1 += sz;
                    p2 -= 2 * dx;
                }

                p1 += 2 * dy;
                p2 += 2 * dz;

                voxels.add(new Vector3i(x1, y1, z1));
            }
        } else if (dy >= dx && dy >= dz) {
            int p1 = 2 * dx - dy;
            int p2 = 2 * dz - dy;

            while (y1 != y2) {
                y1 += sy;

                if (p1 >= 0) {
                    x1 += sx;
                    p1 -= 2 * dy;
                }
                if (p2 >= 0) {
                    z1 += sz;
                    p2 -= 2 * dy;
                }

                p1 += 2 * dx;
                p2 += 2 * dz;

                voxels.add(new Vector3i(x1, y1, z1));
            }
        } else {
            int p1 = 2 * dy - dz;
            int p2 = 2 * dx - dz;

            while (z1 != z2) {
                z1 += sz;

                if (p1 >= 0) {
                    y1 += sy;
                    p1 -= 2 * dz;
                }
                if (p2 >= 0) {
                    x1 += sx;
                    p2 -= 2 * dz;
                }

                p1 += 2 * dy;
                p2 += 2 * dx;

                voxels.add(new Vector3i(x1, y1, z1));
            }
        }

        return voxels;
    }

    /**
     * @Deprecated see {@link com.recursive_pineapple.matter_manipulator.common.utils.voxels.LineIterator}
     */
    @Deprecated
    private void iterateLine(ArrayList<PendingBlock> pending, int x1, int y1, int z1, int x2, int y2, int z2) {
        XSTR rng = new XSTR(config.hashCode());

        for (Vector3i voxel : getLineVoxels(x1, y1, z1, x2, y2, z2)) {
            pending.add(config.edges.get(rng).instantiate(config.coordA.worldId, voxel.x, voxel.y, voxel.z));
        }
    }

    /**
     * @Deprecated see {@link com.recursive_pineapple.matter_manipulator.common.utils.voxels.CubeIterator}
     */
    @Deprecated
    private void iterateCube(
        ArrayList<PendingBlock> pending,
        int minX,
        int minY,
        int minZ,
        int maxX,
        int maxY,
        int maxZ,
        DistanceFilter filter
    ) {
        XSTR rng = new XSTR(config.hashCode());

        int x0 = minX, y0 = minY, z0 = minZ, x1 = maxX, y1 = maxY, z1 = maxZ;

        if (filter != null && hasOneSpecEach(config.corners, config.edges, config.faces, config.volumes)) {
            int r = filter.maxDistance;

            x0 = Math.max(minX, filter.x - r);
            y0 = Math.max(minY, filter.y - r);
            z0 = Math.max(minZ, filter.z - r);
            x1 = Math.min(maxX, filter.x + r);
            y1 = Math.min(maxY, filter.y + r);
            z1 = Math.min(maxZ, filter.z + r);

            long total = (long) (maxX - minX + 1) * (maxY - minY + 1) * (maxZ - minZ + 1);
            long looped = (long) Math.max(0, x1 - x0 + 1) * Math.max(0, y1 - y0 + 1) * Math.max(0, z1 - z0 + 1);

            filter.skipped += total - looped;
        }

        for (int x = x0; x <= x1; x++) {
            for (int y = y0; y <= y1; y++) {
                for (int z = z0; z <= z1; z++) {
                    int insideCount = 0;

                    if (x > minX && x < maxX) insideCount++;
                    if (y > minY && y < maxY) insideCount++;
                    if (z > minZ && z < maxZ) insideCount++;

                    ImmutableBlockSpec spec = switch (insideCount) {
                        case 0 -> config.corners.get(rng);
                        case 1 -> config.edges.get(rng);
                        case 2 -> config.faces.get(rng);
                        case 3 -> config.volumes.get(rng);
                        default -> BlockSpec.AIR;
                    };

                    if (filter != null && !filter.keep(x, y, z)) continue;

                    pending.add(spec.instantiate(config.coordA.worldId, x, y, z).setOrders(insideCount, insideCount));
                }
            }
        }
    }

    /** Undoes {@link Transform#apply(Vector3i)}: its matrix is orthogonal, so the inverse of M^T is M. */
    private static Vector3i toSource(int x, int y, int z, Transform t) {
        if (t == null) return new Vector3i(x, y, z);

        Vector3f v = new Vector3f(x, y, z).mulDirection(t.getRotation());

        return new Vector3i(Math.round(v.x), Math.round(v.y), Math.round(v.z));
    }

    private static boolean hasOneSpecEach(WeightedSpecList... lists) {
        for (WeightedSpecList list : lists) {
            if (list.specs.size() > 1) return false;
        }

        return true;
    }

    /**
     * @Deprecated see {@link com.recursive_pineapple.matter_manipulator.common.utils.voxels.SphereIterator}
     */
    @Deprecated
    private void iterateSphere(
        ArrayList<PendingBlock> pending,
        int minX,
        int minY,
        int minZ,
        int maxX,
        int maxY,
        int maxZ,
        DistanceFilter filter
    ) {
        XSTR rng = new XSTR(config.hashCode());

        int sx = maxX - minX + 1;
        int sy = maxY - minY + 1;
        int sz = maxZ - minZ + 1;

        double rx = sx / 2.0;
        double ry = sy / 2.0;
        double rz = sz / 2.0;

        boolean[][][] present = new boolean[sx + 2][sy + 2][sz + 2];

        for (int x = 0; x < sx; x++) {
            for (int y = 0; y < sy; y++) {
                for (int z = 0; z < sz; z++) {
                    // the ternaries here check whether the given axis is 1, in which case this is a circle and not a
                    // sphere
                    // spotless:off
                    double distance = Math.sqrt(
                        (rx > 1 ? Math.pow((x - rx + 0.5) / rx, 2.0) : 0) +
                            (ry > 1 ? Math.pow((y - ry + 0.5) / ry, 2.0) : 0) +
                            (rz > 1 ? Math.pow((z - rz + 0.5) / rz, 2.0) : 0)
                    );
                    // spotless:on

                    if (distance <= 1) {
                        ImmutableBlockSpec spec = config.volumes.get(rng);

                        present[x + 1][y + 1][z + 1] = true;

                        if (filter != null && !filter.keep(x + minX, y + minY, z + minZ)) continue;

                        pending.add(spec.instantiate(config.coordA.worldId, x + minX, y + minY, z + minZ).setOrders(1, 1));
                    }
                }
            }
        }

        ArrayList<ForgeDirection> directions = new ArrayList<>();

        if (rx > 1) {
            directions.add(ForgeDirection.EAST);
            directions.add(ForgeDirection.WEST);
        }

        if (ry > 1) {
            directions.add(ForgeDirection.UP);
            directions.add(ForgeDirection.DOWN);
        }

        if (rz > 1) {
            directions.add(ForgeDirection.NORTH);
            directions.add(ForgeDirection.SOUTH);
        }

        int next = 0;

        for (int x = 0; x < sx; x++) {
            for (int y = 0; y < sy; y++) {
                for (int z = 0; z < sz; z++) {
                    if (!present[x + 1][y + 1][z + 1]) continue;

                    PendingBlock block = null;

                    if (next < pending.size()) {
                        PendingBlock candidate = pending.get(next);

                        if (candidate.x == x + minX && candidate.y == y + minY && candidate.z == z + minZ) {
                            block = candidate;
                            next++;
                        }
                    }

                    for (ForgeDirection dir : directions) {
                        if (!present[x + 1 + dir.offsetX][y + 1 + dir.offsetY][z + 1 + dir.offsetZ]) {
                            ImmutableBlockSpec face = config.faces.get(rng);

                            if (block != null) {
                                block.setBlock(face);
                                block.buildOrder = 0;
                                block.renderOrder = 0;
                            }

                            break;
                        }
                    }
                }
            }
        }
    }

    private void iterateShape(ArrayList<PendingBlock> pending, DistanceFilter filter) {
        XSTR rng = new XSTR(config.hashCode());
        ShapeIterator shape = FSMGeomAnalyzer.createShapeIterator(config);
        boolean isMixed = !hasOneSpecEach(config.corners, config.edges, config.faces, config.volumes);

        while (shape.hasNext()) {
            Vector3i voxel = shape.next();
            boolean isFar = filter != null && !filter.keep(voxel.x, voxel.y, voxel.z);

            // far blocks of a mix still take their random pick, or the mix would change as the player moves
            if (isFar && !isMixed) continue;

            PendingBlock block = FSMGeomAnalyzer.getBlock(shape, voxel, config, rng);
            if (!isFar) pending.add(block);
        }
    }

    /**
     * @Deprecated see {@link com.recursive_pineapple.matter_manipulator.common.utils.voxels.CylinderIterator}
     */
    @Deprecated
    private void iterateCylinder(
        ArrayList<PendingBlock> pending,
        Vector3i coordA,
        Vector3i coordB,
        Vector3i coordC,
        DistanceFilter filter
    ) {
        XSTR rng = new XSTR(config.hashCode());

        Vector3i b2 = pinToPlanes(coordA, coordB);
        Vector3i height = pinToLine(coordA, b2, coordC).sub(coordA);

        Vector3i delta = new Vector3i(b2).sub(coordA);

        delta.x += signum(delta.x);
        delta.y += signum(delta.y);
        delta.z += signum(delta.z);

        // the deltas for each dimension (A/B/Height)
        int dA = 0, dB = 0, dH = 0;
        // used to determine the final block position
        Vector3i vecA, vecB, vecH;

        // calculate the delta vectors for each axis
        // this is kinda cursed and I don't really understand it anymore, so good luck changing it
        switch (delta.minComponent()) {
            case 0: {
                dA = delta.y;
                dB = delta.z;
                dH = height.x;
                vecA = new Vector3i(0, signum(delta.y), 0);
                vecB = new Vector3i(0, 0, signum(delta.z));
                vecH = new Vector3i(signum(height.x), 0, 0);
                break;
            }
            case 1: {
                dA = delta.x;
                dB = delta.z;
                dH = height.y;
                vecA = new Vector3i(signum(delta.x), 0, 0);
                vecB = new Vector3i(0, 0, signum(delta.z));
                vecH = new Vector3i(0, signum(height.y), 0);
                break;
            }
            case 2: {
                dA = delta.x;
                dB = delta.y;
                dH = height.z;
                vecA = new Vector3i(signum(delta.x), 0, 0);
                vecB = new Vector3i(0, signum(delta.y), 0);
                vecH = new Vector3i(0, 0, signum(height.z));
                break;
            }
            default: {
                throw new AssertionError();
            }
        }

        int absA = Math.abs(dA);
        int absB = Math.abs(dB);
        int absH = Math.abs(dH) + 1; // I have no idea why this +1 is needed

        float rA = absA / 2f;
        float rB = absB / 2f;

        boolean[][][] present = new boolean[absA + 2][absH + 2][absB + 2];

        // generate the blocks in A,B,H space
        // at this point, x=A, z=B, and y=H
        for (int a = 0; a < absA; a++) {
            for (int b = 0; b < absB; b++) {
                double distance = Math.pow((a - rA + 0.5) / rA, 2.0) + Math.pow((b - rB + 0.5) / rB, 2.0);

                if (distance <= 1) {
                    for (int h = 0; h < absH; h++) {
                        ImmutableBlockSpec spec = config.volumes.get(rng);

                        present[a + 1][h + 1][b + 1] = true;

                        // filtered by the final position (see the transform at the end)
                        if (
                            filter != null && !filter.keep(
                                a * vecA.x + b * vecB.x + h * vecH.x + coordA.x,
                                a * vecA.y + b * vecB.y + h * vecH.y + coordA.y,
                                a * vecA.z + b * vecB.z + h * vecH.z + coordA.z
                            )
                        ) continue;

                        pending.add(spec.instantiate(config.coordA.worldId, a, h, b).setOrders(2, 0));
                    }
                }
            }
        }

        // check the adjacent blocks for each block and determine whether the block should be a volume, edge, or face.
        int next = 0;

        for (int a = 0; a < absA; a++) {
            for (int b = 0; b < absB; b++) {
                for (int h = 0; h < absH; h++) {
                    if (!present[a + 1][h + 1][b + 1]) continue;

                    PendingBlock block = null;

                    if (next < pending.size()) {
                        PendingBlock candidate = pending.get(next);

                        if (candidate.x == a && candidate.y == h && candidate.z == b) {
                            block = candidate;
                            next++;
                        }
                    }

                    byte adj = 0;

                    for (ForgeDirection dir : ForgeDirection.VALID_DIRECTIONS) {
                        if (present[a + 1 + dir.offsetX][h + 1 + dir.offsetY][b + 1 + dir.offsetZ]) {
                            adj |= dir.flag;
                        }
                    }

                    // I know this looks :ConcerningRead: but this is just an easy way to check which blocks are adjacent
                    // to this one

                    // if this block is missing an adjacent block, it's not a volume
                    if (adj != 0b111111) {
                        // if this block is missing one of the N/S/E/W blocks, it's an edge (the surface)
                        if ((adj & 0b111100) == 0b111100) {
                            ImmutableBlockSpec edge = config.edges.get(rng);

                            if (block != null) {
                                block.setBlock(edge);
                                block.buildOrder = 1;
                                block.renderOrder = 1;
                            }
                        } else {
                            // otherwise, it's a face (top & bottom)
                            ImmutableBlockSpec face = config.faces.get(rng);

                            if (block != null) {
                                block.setBlock(face);
                                block.buildOrder = 2;
                                block.renderOrder = 0;
                            }
                        }
                    }
                }
            }
        }

        // transform the positions of each block from relative A,B,H space into absolute X,Y,Z space
        for (PendingBlock block : pending) {
            int a = block.x, b = block.z, h = block.y;

            // why, yes, that is an integer matrix
            block.x = a * vecA.x + b * vecB.x + h * vecH.x + coordA.x;
            block.y = a * vecA.y + b * vecB.y + h * vecH.y + coordA.y;
            block.z = a * vecA.z + b * vecB.z + h * vecH.z + coordA.z;
        }
    }

    // #endregion

    /**
     * Pins a point to the axis planes around an origin.
     *
     * @return The pinned point
     */
    public static Vector3i pinToPlanes(Vector3i origin, Vector3i point) {
        int dX = Math.abs(point.x - origin.x);
        int dY = Math.abs(point.y - origin.y);
        int dZ = Math.abs(point.z - origin.z);

        int shortest = min(dX, dY, dZ);

        if (shortest == dX) {
            return new Vector3i(origin.x, point.y, point.z);
        } else if (shortest == dY) {
            return new Vector3i(point.x, origin.y, point.z);
        } else {
            return new Vector3i(point.x, point.y, origin.z);
        }
    }

    /**
     * Pins a point to the normal of the axis plane described by origin,b.
     *
     * @param origin The origin
     * @param b A point on an axis plane of origin
     * @param point The point to pin
     * @return The pinned point on the normal
     */
    public static Vector3i pinToLine(Vector3i origin, Vector3i b, Vector3i point) {
        return switch (new Vector3i(b).sub(origin).minComponent()) {
            case 0 -> new Vector3i(point.x, origin.y, origin.z);
            case 1 -> new Vector3i(origin.x, point.y, origin.z);
            case 2 -> new Vector3i(origin.x, origin.y, point.z);
            default -> throw new AssertionError();
        };
    }

    /**
     * Pins a point to the cardinal axes.
     */
    public static Vector3i pinToAxes(Vector3i origin, Vector3i point) {
        return switch (new Vector3i(point).sub(origin).maxComponent()) {
            case 0 -> new Vector3i(point.x, origin.y, origin.z);
            case 1 -> new Vector3i(origin.x, point.y, origin.z);
            case 2 -> new Vector3i(origin.x, origin.y, point.z);
            default -> throw new AssertionError();
        };
    }

    /**
     * @return The direction from one point to another point on one of its axes, or UNKNOWN if the points are equal or
     *         not on a shared axis.
     */
    public static ForgeDirection getAxisDirection(Vector3i from, Vector3i to) {
        int dx = Integer.signum(to.x - from.x), dy = Integer.signum(to.y - from.y), dz = Integer.signum(to.z - from.z);

        for (ForgeDirection dir : ForgeDirection.VALID_DIRECTIONS) {
            if (dir.offsetX == dx && dir.offsetY == dy && dir.offsetZ == dz) return dir;
        }

        return ForgeDirection.UNKNOWN;
    }

    public boolean hasUpgrade(MMUpgrades upgrade) {
        return upgrade != null && installedUpgrades.get(upgrade.bit);
    }

    public boolean installUpgrade(MMUpgrades upgrade) {
        if (installedUpgrades.get(upgrade.bit)) return false;

        installedUpgrades.set(upgrade.bit);

        return true;
    }

    public boolean couldAcceptUpgrade(ManipulatorTier tier, MMUpgrades upgrade) {
        return tier.allowedUpgrades.contains(upgrade) && !installedUpgrades.get(upgrade.bit);
    }

    public Set<MMUpgrades> getInstalledUpgrades() {
        ObjectOpenHashSet<MMUpgrades> set = new ObjectOpenHashSet<>();

        for (MMUpgrades upgrade : MMUpgrades.values()) {
            if (hasUpgrade(upgrade)) set.add(upgrade);
        }

        return set;
    }

    public static enum Shape {

        LINE,
        CUBE,
        SPHERE,
        CYLINDER,
        CONE,
        PYRAMID,
        TORUS,
        POLYGON_TUBE,
        PLANE,
        TRIANGLE,
        TETRAHEDRON;

        public boolean requiresC() {
            return switch (this) {
                case LINE, CUBE, SPHERE -> false;
                case CYLINDER, CONE, PYRAMID, TORUS, POLYGON_TUBE, PLANE, TRIANGLE, TETRAHEDRON -> true;
            };
        }

        /** A and B are the base, C is the height */
        public boolean isAxial() {
            return switch (this) {
                case CYLINDER, CONE, PYRAMID, TORUS, POLYGON_TUBE -> true;
                case LINE, CUBE, SPHERE, PLANE, TRIANGLE, TETRAHEDRON -> false;
            };
        }

        public boolean requiresD() {
            return this == TETRAHEDRON;
        }
    }

    public static enum PendingAction {
        MOVING_COORDS,
        MARK_COPY_A,
        MARK_COPY_B,
        MARK_CUT_A,
        MARK_CUT_B,
        MARK_PASTE,
        GEOM_SELECTING_BLOCK,
        EXCH_SET_TARGET,
        EXCH_ADD_REPLACE,
        EXCH_SET_REPLACE,
        PICK_CABLE,
        MARK_ARRAY,
        MARK_EXCLUDE_A,
        MARK_EXCLUDE_B,
        MARK_INCLUDE_A,
        MARK_INCLUDE_B,
    }

    public static enum BlockSelectMode {
        CORNERS,
        EDGES,
        FACES,
        VOLUMES,
        ALL,
    }

    public static enum BlockRemoveMode {
        NONE,
        REPLACEABLE,
        ALL,
        CONFLICTING
    }

    public static enum InterfaceCopyMode {
        COPY,
        CONVERT_TO_P2P
    }

    public static enum P2PInterfaceCopyMode {
        LINK_TO_ORIGINAL,
        COPY_PATTERNS
    }

    public static enum PlaceMode {
        GEOMETRY,
        MOVING,
        COPYING,
        EXCHANGING,
        CABLES,
    }

}
