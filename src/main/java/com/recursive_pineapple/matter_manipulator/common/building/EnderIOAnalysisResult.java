package com.recursive_pineapple.matter_manipulator.common.building;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.IChatComponent;
import net.minecraft.world.World;

import net.minecraftforge.common.util.ForgeDirection;
import net.minecraftforge.fluids.FluidContainerRegistry;
import net.minecraftforge.fluids.FluidStack;

import com.recursive_pineapple.matter_manipulator.asm.Optional;
import com.recursive_pineapple.matter_manipulator.common.building.BlockAnalyzer.IBlockApplyContext;
import com.recursive_pineapple.matter_manipulator.common.items.manipulator.Transform;
import com.recursive_pineapple.matter_manipulator.common.utils.Mods;
import com.recursive_pineapple.matter_manipulator.common.utils.Mods.Names;

import crazypants.enderio.EnderIO;
import crazypants.enderio.conduit.ConduitUtil;
import crazypants.enderio.conduit.ConnectionMode;
import crazypants.enderio.conduit.IConduit;
import crazypants.enderio.conduit.IConduitBundle;
import crazypants.enderio.conduit.IConduitItem;
import crazypants.enderio.conduit.TileConduitBundle;
import crazypants.enderio.conduit.facade.ItemConduitFacade.FacadeType;
import crazypants.enderio.conduit.item.FilterRegister;
import crazypants.enderio.conduit.liquid.AbstractTankConduit;
import crazypants.enderio.conduit.liquid.LiquidConduit;
import crazypants.enderio.conduit.me.IMEConduit;
import crazypants.enderio.machine.painter.PainterUtil;
import lombok.EqualsAndHashCode;

@EqualsAndHashCode(onlyExplicitlyIncluded = true)
public class EnderIOAnalysisResult implements ITileAnalysisIntegration {

    private static final String DISCONNECTED_FACES = "mmDisconnected";

    @EqualsAndHashCode.Include
    private final List<ConduitSettings> conduits = new ArrayList<>();
    @EqualsAndHashCode.Include
    private PortableItemStack facade;

    private transient List<ItemStack> reserved;
    private transient List<IConduit> prepared;

    @EqualsAndHashCode
    private static class ConduitSettings {

        final PortableItemStack item;
        NBTTagCompound settings;

        ConduitSettings(PortableItemStack item, NBTTagCompound settings) {
            this.item = item;
            this.settings = settings;
        }
    }

    public static EnderIOAnalysisResult analyze(TileEntity tile) {
        if (!(tile instanceof IConduitBundle bundle)) return null;
        EnderIOAnalysisResult result = new EnderIOAnalysisResult();
        for (IConduit conduit : bundle.getConduits()) {
            NBTTagCompound settings = copySettings(snapshot(conduit));
            int disconnected = 0;
            for (ForgeDirection side : ForgeDirection.VALID_DIRECTIONS) {
                if (conduit.containsConduitConnection(side)) continue;
                IConduit neighbor = getLoadedNeighbor(bundle, conduit, side);
                if (
                    neighbor != null && conduit.canConnectToConduit(side, neighbor) &&
                        neighbor.canConnectToConduit(side.getOpposite(), conduit)
                ) disconnected |= side.flag;
            }
            if (disconnected != 0) settings.setInteger(DISCONNECTED_FACES, disconnected);
            result.conduits.add(new ConduitSettings(PortableItemStack.withNBT(conduit.createItem()), settings));
        }
        ItemStack paintedFacade = getFacade(bundle);
        if (paintedFacade != null) result.facade = PortableItemStack.withNBT(paintedFacade);
        return result.conduits.isEmpty() && result.facade == null ? null : result;
    }

    private static NBTTagCompound snapshot(IConduit conduit) {
        NBTTagCompound tag = new NBTTagCompound();
        conduit.writeToNBT(tag);
        return tag;
    }

    static NBTTagCompound copySettings(NBTTagCompound source) {
        NBTTagCompound settings = new NBTTagCompound();
        for (String key : new String[] {
            "conModes", "forcedConnections", "signalColors", "signalStrengths", "switchOn", "roundRobin", "fluidLocked"
        }) {
            if (source.hasKey(key)) settings.setTag(key, source.getTag(key).copy());
        }
        for (ForgeDirection side : ForgeDirection.VALID_DIRECTIONS) {
            for (String prefix : new String[] {
                "inFilts",
                "outFilts",
                "speedUpgrades",
                "functionUpgrades",
                "inputFilterUpgrades",
                "outputFilterUpgrades",
                "pRsMode",
                "pRsCol",
                "extRM",
                "extSC",
                "selfFeed",
                "roundRobin",
                "priority",
                "inSC",
                "outSC"
            }) {
                String key = prefix + "." + side.name();
                if (source.hasKey(key)) settings.setTag(key, source.getTag(key).copy());
            }
        }
        if (source.getBoolean("fluidLocked") && source.hasKey("tank")) {
            NBTTagCompound fluid = (NBTTagCompound) source.getCompoundTag("tank").copy();
            fluid.setInteger("Amount", 0);
            settings.setTag("tank", fluid);
        }
        return settings;
    }

    private static ItemStack getFacade(IConduitBundle bundle) {
        if (!bundle.hasFacade()) return null;
        ItemStack stack = new ItemStack(EnderIO.itemConduitFacade, 1, bundle.getFacadeType().ordinal());
        PainterUtil.setSourceBlock(stack, bundle.getFacadeId(), bundle.getFacadeMetadata());
        return stack;
    }

    private static void addMaterials(List<ItemStack> items, ItemStack conduit, NBTTagCompound settings, boolean forPayment) {
        items.add(conduit);
        for (ForgeDirection side : ForgeDirection.VALID_DIRECTIONS) {
            for (String prefix : new String[] {
                "speedUpgrades", "functionUpgrades", "inputFilterUpgrades", "outputFilterUpgrades"
            }) {
                String key = prefix + "." + side.name();
                if (!settings.hasKey(key)) continue;
                ItemStack upgrade = ItemStack.loadItemStackFromNBT(settings.getCompoundTag(key));
                items.add(forPayment && upgrade != null ? paymentItem(upgrade) : upgrade);
            }
        }
    }

    private List<ItemStack> getRequiredItems() {
        List<ItemStack> items = new ArrayList<>();
        for (ConduitSettings data : conduits)
            addMaterials(items, data.item.toStack(), data.settings, true);
        if (facade != null) items.add(facade.toStack());
        return items;
    }

    private static List<ItemStack> getInstalledItems(IConduitBundle bundle) {
        List<ItemStack> items = new ArrayList<>();
        for (IConduit conduit : bundle.getConduits())
            addMaterials(items, conduit.createItem(), snapshot(conduit), false);
        ItemStack paintedFacade = getFacade(bundle);
        if (paintedFacade != null) items.add(paintedFacade);
        return items;
    }

    @Override
    public boolean reserveForPlacement(IBlockApplyContext context) {
        List<IConduit> replacements = createReplacements(context, null);
        if (replacements == null) return false;
        List<ItemStack> items = getRequiredItems();
        if (!context.tryReplaceItems(items, Collections.emptyList())) return false;
        reserved = items;
        prepared = replacements;
        return true;
    }

    @Override
    public boolean finishPlacement(IBlockApplyContext context) {
        if (reserved == null) return true;
        List<ItemStack> items = reserved;
        reserved = null;
        prepared = null;
        context.givePlayerItems(items.toArray(new ItemStack[0]));
        return false;
    }

    @Override
    public boolean apply(IBlockApplyContext context) {
        return configure(context, false);
    }

    @Override
    public boolean getRequiredItemsForExistingBlock(IBlockApplyContext context) {
        return configure(context, true);
    }

    private boolean configure(IBlockApplyContext context, boolean planning) {
        if (!(context.getTileEntity() instanceof IConduitBundle bundle)) return false;
        if (equals(analyze(bundle.getEntity()))) {
            if (planning) return true;
            reserved = null;
            prepared = null;
            return true;
        }

        List<IConduit> originals = new ArrayList<>(bundle.getConduits());
        List<IConduit> replacements = planning || prepared == null ? createReplacements(context, bundle) : prepared;
        if (replacements == null) return false;
        Map<IConduit, LiquidConduit> liquidUpdates = new HashMap<>();
        for (int i = 0; i < replacements.size(); i++) {
            IConduit replacement = replacements.get(i);
            IConduit old = bundle.getConduit(replacement.getBaseConduitType());
            if (
                old instanceof LiquidConduit liquid && replacement instanceof LiquidConduit target &&
                    canKeepLiquidConnections(bundle, liquid, target, conduits.get(i).settings.getInteger(DISCONNECTED_FACES))
            ) {
                if (!canApplyBasicLiquidLock(context, liquid, target)) return bufferConflict(context);
                liquidUpdates.put(target, liquid);
                originals.remove(old);
            }
        }
        for (IConduit old : originals) {
            IConduit replacement = replacements.stream()
                .filter(conduit -> conduit.getBaseConduitType() == old.getBaseConduitType())
                .findFirst()
                .orElse(null);
            // shortcut: require a drained tank when rebuilding into a basic conduit until we can predict its capacity.
            if ((replacement == null || replacement instanceof LiquidConduit) && hasBuffer(snapshot(old))) return bufferConflict(context);
            if (!canDetachWithoutFluidLoss(bundle, old)) return bufferConflict(context);
            if (
                old instanceof IMEConduit && Mods.AppliedEnergistics2.isModLoaded() &&
                    bundle instanceof TileConduitBundle tile &&
                    !hasMENode(tile)
            ) {
                return bufferConflict(context);
            }
        }

        if ((planning || reserved == null) && !context.tryReplaceItems(getRequiredItems(), getInstalledItems(bundle), EnderIOAnalysisResult::paymentItem)) {
            if (!planning) context.missingComponents();
            return false;
        }
        if (planning) return true;

        ItemStack paintedFacade = facade == null ? null : facade.toStack();
        for (IConduit original : originals)
            bundle.removeConduit(original);
        for (int i = 0; i < replacements.size(); i++) {
            IConduit replacement = replacements.get(i);
            ConduitSettings data = conduits.get(i);
            LiquidConduit existingLiquid = liquidUpdates.get(replacement);
            if (existingLiquid != null) {
                applyBasicLiquidSettings(existingLiquid, (LiquidConduit) replacement);
                continue;
            }
            try {
                addConduit(bundle, replacement, data.settings.getInteger(DISCONNECTED_FACES));
            } finally {
                if (reserved != null && bundle.getConduits().contains(replacement)) {
                    List<ItemStack> installed = new ArrayList<>();
                    addMaterials(installed, data.item.toStack(), data.settings, true);
                    reserved.subList(0, installed.size()).clear();
                }
            }
        }
        bundle.setFacadeMetadata(paintedFacade == null ? 0 : PainterUtil.getSourceBlockMetadata(paintedFacade));
        bundle.setFacadeType(paintedFacade == null ? FacadeType.BASIC : FacadeType.VALUES[paintedFacade.getItemDamage()]);
        bundle.setFacadeId(paintedFacade == null ? null : PainterUtil.getSourceBlock(paintedFacade));
        reserved = null;
        prepared = null;
        bundle.dirty();
        TileEntity tile = bundle.getEntity();
        tile.markDirty();
        bundle.getWorld().markBlockForUpdate(tile.xCoord, tile.yCoord, tile.zCoord);
        return true;
    }

    private List<IConduit> createReplacements(IBlockApplyContext context, IConduitBundle bundle) {
        List<IConduit> replacements = new ArrayList<>(conduits.size());
        for (ConduitSettings data : conduits) {
            ItemStack stack = data.item.toStack();
            if (stack == null || !(stack.getItem() instanceof IConduitItem item)) return null;
            IConduit replacement = item.createConduit(stack, context.getRealPlayer());
            if (replacement == null) return null;
            NBTTagCompound settings = snapshot(replacement);
            settings.removeTag("connections");
            settings.removeTag("externalConnections");
            for (String key : data.settings.func_150296_c()) {
                if (!DISCONNECTED_FACES.equals(key)) settings.setTag(key, data.settings.getTag(key).copy());
            }

            IConduit old = bundle == null ? null : bundle.getConduit(replacement.getBaseConduitType());
            NBTTagCompound previous = old == null ? null : snapshot(old);
            if (previous != null && previous.hasKey("playerID")) settings.setInteger("playerID", previous.getInteger("playerID"));
            if (previous != null && !retainBuffer(previous, settings)) {
                bufferConflict(context);
                return null;
            }
            replacement.readFromNBT(settings, TileConduitBundle.NBT_VERSION);
            // A detached basic conduit has no capacity until connected. Check its buffer when choosing how to apply the paste.
            if (old != null && !(replacement instanceof LiquidConduit) && !preservesBuffer(settings, snapshot(replacement))) {
                bufferConflict(context);
                return null;
            }
            replacements.add(replacement);
        }
        return replacements;
    }

    @Optional(Names.APPLIED_ENERGISTICS2)
    private static boolean hasMENode(TileConduitBundle tile) {
        return tile.getGridNode(null) != null;
    }

    private static ItemStack paymentItem(ItemStack stack) {
        if (!FilterRegister.isItemFilter(stack) || !stack.hasTagCompound()) return stack;
        ItemStack plain = stack.copy();
        plain.getTagCompound().removeTag("filter");
        if (plain.getTagCompound().hasNoTags()) plain.setTagCompound(null);
        return plain;
    }

    private static boolean bufferConflict(IBlockApplyContext context) {
        context.warn(new ChatComponentTranslation("mm.info.warning.conduit_destination"));
        return false;
    }

    private static int tankAmount(NBTTagCompound tag) {
        NBTTagCompound tank = tag.getCompoundTag("tank");
        return tank.hasKey("Amount") ? tank.getInteger("Amount") : tank.getInteger("amount");
    }

    private static boolean hasBuffer(NBTTagCompound tag) {
        return tag.getInteger("energyStoredRF") > 0 || tankAmount(tag) > 0;
    }

    static boolean retainBuffer(NBTTagCompound old, NBTTagCompound target) {
        if (old.hasKey("energyStoredRF")) target.setInteger("energyStoredRF", old.getInteger("energyStoredRF"));
        if (tankAmount(old) > 0) {
            NBTTagCompound stored = old.getCompoundTag("tank");
            if (
                target.getBoolean("fluidLocked") && target.hasKey("tank") &&
                    (!Objects.equals(stored.getTag("FluidName"), target.getCompoundTag("tank").getTag("FluidName")) ||
                        !Objects.equals(stored.getTag("Tag"), target.getCompoundTag("tank").getTag("Tag")))
            ) return false;
            target.setTag("tank", stored.copy());
        }
        return true;
    }

    private static boolean preservesBuffer(NBTTagCompound expected, NBTTagCompound actual) {
        return expected.getInteger("energyStoredRF") == actual.getInteger("energyStoredRF") &&
            (tankAmount(expected) == 0 || expected.getCompoundTag("tank").equals(actual.getCompoundTag("tank")));
    }

    private static IConduit getLoadedNeighbor(IConduitBundle bundle, IConduit conduit, ForgeDirection side) {
        if (!isNeighborLoaded(bundle, side)) return null;
        return ConduitUtil.getConduit(bundle.getWorld(), bundle.getEntity(), side, conduit.getBaseConduitType());
    }

    private static boolean isNeighborLoaded(IConduitBundle bundle, ForgeDirection side) {
        World world = bundle.getWorld();
        TileEntity tile = bundle.getEntity();
        return world.blockExists(tile.xCoord + side.offsetX, tile.yCoord + side.offsetY, tile.zCoord + side.offsetZ);
    }

    private static boolean canKeepLiquidConnections(IConduitBundle bundle, LiquidConduit old, LiquidConduit target, int disconnected) {
        FluidStack lockedType = target.isFluidTypeLocked() ? target.getFluidType() : null;
        boolean changesFluidType = lockedType != null && !lockedType.isFluidEqual(old.getFluidType());
        // Ender IO's placement check needs the destination bundle to inspect microblock covers.
        if (changesFluidType) target.setBundle(bundle);

        for (ForgeDirection side : ForgeDirection.VALID_DIRECTIONS) {
            boolean disabled = target.getConnectionMode(side) == ConnectionMode.DISABLED || (disconnected & side.flag) != 0;
            if (old.containsConduitConnection(side)) {
                if (disabled) return false;
            } else if (!disabled && getLoadedNeighbor(bundle, old, side) instanceof LiquidConduit neighbor) {
                if (changesFluidType) {
                    if (neighbor.canConnectToConduit(side.getOpposite(), target)) return false;
                } else if (old.getConnectionMode(side) == ConnectionMode.DISABLED) {
                    if (neighbor.getConnectionMode(side.getOpposite()) != ConnectionMode.DISABLED) return false;
                } else if (old.canConnectToConduit(side, neighbor) && neighbor.canConnectToConduit(side.getOpposite(), old)) { return false; }
            }
        }
        return true;
    }

    static boolean canApplyBasicLiquidLock(IBlockApplyContext context, LiquidConduit existing, LiquidConduit target) {
        FluidStack lockedType = target.isFluidTypeLocked() ? target.getTank().getFluid() : null;
        var network = existing.getTankNetwork();
        if (network != null) {
            boolean changeType = lockedType != null && !lockedType.isFluidEqual(network.getFluidType());
            if (changeType && network.getTotalVolume() != 0) return false;
            if (!changeType && existing.isFluidTypeLocked() == target.isFluidTypeLocked()) return true;
            for (AbstractTankConduit member : network.getConduits()) {
                if (member.getBundle() == null || !context.canEditNetworkMember(member.getBundle().getEntity())) return false;
            }
            return true;
        }
        boolean changesType = lockedType != null && !lockedType.isFluidEqual(existing.getFluidType());
        // Connected tanks may still be waiting for Ender IO to form their network.
        if (!existing.getConduitConnections().isEmpty()) { return !changesType && existing.isFluidTypeLocked() == target.isFluidTypeLocked(); }
        return !changesType || existing.getTank().getFluidAmount() == 0;
    }

    static void applyBasicLiquidSettings(LiquidConduit existing, LiquidConduit target) {
        boolean locked = target.isFluidTypeLocked();
        FluidStack lockedType = locked ? target.getTank().getFluid() : null;
        var network = existing.getTankNetwork();
        if (network != null) {
            // A live network needs a typed tank even on conduits currently holding zero fluid.
            if (lockedType != null && !lockedType.isFluidEqual(network.getFluidType())) network.setFluidType(lockedType);
            if (existing.isFluidTypeLocked() != locked) network.setFluidTypeLocked(locked);
        } else if (existing.isFluidTypeLocked() != locked || (lockedType != null && !lockedType.isFluidEqual(existing.getFluidType()))) {
            NBTTagCompound settings = snapshot(existing);
            settings.setBoolean("fluidLocked", locked);
            if (lockedType != null && existing.getTank().getFluidAmount() == 0) {
                settings.setTag("tank", lockedType.writeToNBT(new NBTTagCompound()));
            }
            existing.readFromNBT(settings, TileConduitBundle.NBT_VERSION);
        }
        for (ForgeDirection side : ForgeDirection.VALID_DIRECTIONS) {
            restoreConnectionMode(existing, side, target.getConnectionMode(side));
            existing.setExtractionRedstoneMode(target.getExtractionRedstoneMode(side), side);
            existing.setExtractionSignalColor(side, target.getExtractionSignalColor(side));
        }
        existing.connectionsChanged();
    }

    private static boolean canDetachWithoutFluidLoss(IConduitBundle bundle, IConduit conduit) {
        if (!(conduit instanceof LiquidConduit)) return true;
        for (ForgeDirection side : conduit.getConduitConnections()) {
            if (!isNeighborLoaded(bundle, side)) return false;
            if (
                getLoadedNeighbor(bundle, conduit, side) instanceof LiquidConduit neighbor &&
                    neighbor.containsConduitConnection(side.getOpposite()) &&
                    !canLoseLiquidConnection(
                        neighbor.getConduitConnections().size() + neighbor.getExternalConnections().size(),
                        neighbor.getTank().getFluidAmount()
                    )
            ) return false;
        }
        return true;
    }

    static boolean canLoseLiquidConnection(int connections, int stored) {
        // Ender IO 2.10.49 gives a basic conduit a quarter bucket per connected face.
        int reducedCapacity = Math.max(0, connections - 1) * (FluidContainerRegistry.BUCKET_VOLUME / 4);
        return stored <= reducedCapacity;
    }

    private static void addConduit(IConduitBundle bundle, IConduit conduit, int disconnected) {
        ConnectionMode[] modes = new ConnectionMode[6];
        IConduit[] neighbors = new IConduit[6];
        ConnectionMode[] neighborModes = new ConnectionMode[6];
        for (ForgeDirection side : ForgeDirection.VALID_DIRECTIONS) {
            int i = side.ordinal();
            modes[i] = conduit.getConnectionMode(side);
            neighbors[i] = getLoadedNeighbor(bundle, conduit, side);
            if (neighbors[i] != null) neighborModes[i] = neighbors[i].getConnectionMode(side.getOpposite());
        }
        bundle.addConduit(conduit);
        for (ForgeDirection side : ForgeDirection.VALID_DIRECTIONS) {
            int i = side.ordinal();
            if (conduit instanceof IMEConduit && neighbors[i] != null) {
                restoreConnectionMode(neighbors[i], side.getOpposite(), neighborModes[i]);
            }
            restoreConnectionMode(conduit, side, modes[i]);
            if (
                conduit.containsConduitConnection(side) &&
                    ((disconnected & side.flag) != 0 || modes[i] == ConnectionMode.DISABLED || neighborModes[i] == ConnectionMode.DISABLED)
            ) {
                ConduitUtil.disconectConduits(conduit, side);
            }
        }
    }

    private static void restoreConnectionMode(IConduit conduit, ForgeDirection side, ConnectionMode mode) {
        // OC tries to disconnect its nodes on DISABLED, even before its new network has a node.
        if (conduit.getConnectionMode(side) != mode) conduit.setConnectionMode(side, mode);
    }

    @Override
    public boolean getRequiredItemsForNewBlock(IBlockApplyContext context) {
        return context.tryReplaceItems(getRequiredItems(), Collections.emptyList());
    }

    @Override
    public void transform(Transform transform) {
        for (ConduitSettings conduit : conduits)
            conduit.settings = transformSettings(conduit.settings, transform);
    }

    static NBTTagCompound transformSettings(NBTTagCompound settings, Transform transform) {
        NBTTagCompound result = (NBTTagCompound) settings.copy();
        for (String key : settings.func_150296_c()) {
            int delimiter = key.lastIndexOf('.');
            if (delimiter < 0) continue;
            result.removeTag(key);
        }
        for (ForgeDirection side : ForgeDirection.VALID_DIRECTIONS) {
            String suffix = "." + side.name();
            for (String key : settings.func_150296_c()) {
                if (!key.endsWith(suffix)) continue;
                result.setTag(key.substring(0, key.length() - suffix.length()) + "." + transform.apply(side).name(), settings.getTag(key).copy());
            }
        }
        for (String key : new String[] {
            "conModes", "forcedConnections", "signalColors", "signalStrengths"
        }) {
            byte[] values = settings.getByteArray(key);
            if (values.length != 6) continue;
            byte[] transformed = new byte[6];
            for (ForgeDirection side : ForgeDirection.VALID_DIRECTIONS)
                transformed[transform.apply(side).ordinal()] = values[side.ordinal()];
            result.setByteArray(key, transformed);
        }
        for (String key : new String[] {
            "roundRobin", DISCONNECTED_FACES
        }) {
            if (settings.hasKey(key)) result.setInteger(key, transform.applyBits(settings.getInteger(key)) & 0x3F);
        }
        return result;
    }

    @Override
    public EnderIOAnalysisResult clone() {
        EnderIOAnalysisResult clone = new EnderIOAnalysisResult();
        for (ConduitSettings data : conduits)
            clone.conduits.add(new ConduitSettings(data.item.clone(), (NBTTagCompound) data.settings.copy()));
        clone.facade = facade == null ? null : facade.clone();
        return clone;
    }

    @Override
    public void getItemTag(ItemStack stack) {}

    @Override
    public void getItemDetailsChat(List<IChatComponent> details) {}

    @Override
    public void migrate() {}
}
