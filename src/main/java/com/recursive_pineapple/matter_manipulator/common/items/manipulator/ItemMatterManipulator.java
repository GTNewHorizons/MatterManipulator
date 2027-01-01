package com.recursive_pineapple.matter_manipulator.common.items.manipulator;

import static com.gtnewhorizon.gtnhlib.util.numberformatting.NumberFormatUtil.formatNumber;
import static com.recursive_pineapple.matter_manipulator.common.utils.MMUtils.BLUE;
import static com.recursive_pineapple.matter_manipulator.common.utils.MMUtils.GREEN;
import static com.recursive_pineapple.matter_manipulator.common.utils.MMUtils.RED;
import static com.recursive_pineapple.matter_manipulator.common.utils.MMUtils.sendErrorToPlayer;
import static com.recursive_pineapple.matter_manipulator.common.utils.MMUtils.sendInfoToPlayer;
import static com.recursive_pineapple.matter_manipulator.common.utils.MMValues.V;
import static com.recursive_pineapple.matter_manipulator.common.utils.Mods.AppliedEnergistics2;
import static net.minecraftforge.common.util.ForgeDirection.EAST;
import static net.minecraftforge.common.util.ForgeDirection.SOUTH;
import static net.minecraftforge.common.util.ForgeDirection.UP;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.SortedSet;
import java.util.TreeSet;
import java.util.function.BiPredicate;
import java.util.function.Function;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;
import java.util.function.Supplier;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.resources.I18n;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.item.EnumAction;
import net.minecraft.item.EnumRarity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.MathHelper;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.StatCollector;
import net.minecraft.world.World;

import net.minecraftforge.client.event.MouseEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.ForgeDirection;
import net.minecraftforge.event.entity.living.LivingDeathEvent;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Optional.Interface;
import cpw.mods.fml.common.Optional.InterfaceList;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.PlayerEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.common.gameevent.TickEvent.PlayerTickEvent;
import cpw.mods.fml.common.registry.GameRegistry;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

import appeng.api.features.INetworkEncodable;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.MapMaker;
import com.gtnewhorizon.gtnhlib.chat.customcomponents.ChatComponentNumber;
import com.gtnewhorizons.modularui.api.UIInfos;
import com.gtnewhorizons.modularui.api.drawable.AdaptableUITexture;
import com.gtnewhorizons.modularui.api.drawable.IDrawable;
import com.gtnewhorizons.modularui.api.drawable.Text;
import com.gtnewhorizons.modularui.api.drawable.shapes.Rectangle;
import com.gtnewhorizons.modularui.api.math.Alignment;
import com.gtnewhorizons.modularui.api.math.Color;
import com.gtnewhorizons.modularui.api.math.CrossAxisAlignment;
import com.gtnewhorizons.modularui.api.math.MainAxisAlignment;
import com.gtnewhorizons.modularui.api.math.Pos2d;
import com.gtnewhorizons.modularui.api.math.Size;
import com.gtnewhorizons.modularui.api.screen.ModularUIContext;
import com.gtnewhorizons.modularui.api.screen.ModularWindow;
import com.gtnewhorizons.modularui.api.screen.UIBuildContext;
import com.gtnewhorizons.modularui.api.widget.Widget;
import com.gtnewhorizons.modularui.common.internal.network.NetworkUtils;
import com.gtnewhorizons.modularui.common.internal.wrapper.ModularGui;
import com.gtnewhorizons.modularui.common.internal.wrapper.ModularUIContainer;
import com.gtnewhorizons.modularui.common.widget.Column;
import com.gtnewhorizons.modularui.common.widget.DynamicTextWidget;
import com.gtnewhorizons.modularui.common.widget.MultiChildWidget;
import com.gtnewhorizons.modularui.common.widget.Row;
import com.gtnewhorizons.modularui.common.widget.TextWidget;
import com.gtnewhorizons.modularui.common.widget.VanillaButtonWidget;
import com.gtnewhorizons.modularui.common.widget.textfield.NumericWidget;
import com.recursive_pineapple.matter_manipulator.GlobalMMConfig;
import com.recursive_pineapple.matter_manipulator.MMMod;
import com.recursive_pineapple.matter_manipulator.client.gui.DirectionDrawable;
import com.recursive_pineapple.matter_manipulator.client.gui.RadialMenuBuilder;
import com.recursive_pineapple.matter_manipulator.common.building.BlockSpec;
import com.recursive_pineapple.matter_manipulator.common.building.IBuildable;
import com.recursive_pineapple.matter_manipulator.common.building.InteropConstants;
import com.recursive_pineapple.matter_manipulator.common.building.PendingBlock;
import com.recursive_pineapple.matter_manipulator.common.building.PendingBuild;
import com.recursive_pineapple.matter_manipulator.common.building.PendingMove;
import com.recursive_pineapple.matter_manipulator.common.building.fsm.FSMBuild;
import com.recursive_pineapple.matter_manipulator.common.building.fsm.FSMMove;
import com.recursive_pineapple.matter_manipulator.common.data.WeightedSpecList;
import com.recursive_pineapple.matter_manipulator.common.hooks.MMTickHandler;
import com.recursive_pineapple.matter_manipulator.common.items.MMItemList;
import com.recursive_pineapple.matter_manipulator.common.items.MMUpgrades;
import com.recursive_pineapple.matter_manipulator.common.items.manipulator.MMConfig.VoxelAABB;
import com.recursive_pineapple.matter_manipulator.common.items.manipulator.MMState.BlockRemoveMode;
import com.recursive_pineapple.matter_manipulator.common.items.manipulator.MMState.BlockSelectMode;
import com.recursive_pineapple.matter_manipulator.common.items.manipulator.MMState.InterfaceCopyMode;
import com.recursive_pineapple.matter_manipulator.common.items.manipulator.MMState.P2PInterfaceCopyMode;
import com.recursive_pineapple.matter_manipulator.common.items.manipulator.MMState.PendingAction;
import com.recursive_pineapple.matter_manipulator.common.items.manipulator.MMState.PlaceMode;
import com.recursive_pineapple.matter_manipulator.common.items.manipulator.MMState.Shape;
import com.recursive_pineapple.matter_manipulator.common.networking.Messages;
import com.recursive_pineapple.matter_manipulator.common.utils.MMUtils;
import com.recursive_pineapple.matter_manipulator.common.utils.Mods;
import com.recursive_pineapple.matter_manipulator.common.utils.Mods.Names;
import com.recursive_pineapple.matter_manipulator.common.utils.scheduler.ISchedulable;

import org.jetbrains.annotations.NotNull;
import org.joml.Vector3i;
import org.joml.Vector3ic;

import ic2.api.item.IElectricItemManager;
import ic2.api.item.ISpecialElectricItem;
import it.unimi.dsi.fastutil.objects.ObjectOpenHashSet;

@InterfaceList({
    @Interface(modid = Names.APPLIED_ENERGISTICS2, iface = "appeng.api.features.INetworkEncodable", striprefs = true),
    @Interface(modid = Names.INDUSTRIAL_CRAFT2, iface = "ic2.api.item.ISpecialElectricItem"),
    @Interface(modid = Names.INDUSTRIAL_CRAFT2, iface = "ic2.api.item.IElectricItemManager", striprefs = true),
})
public class ItemMatterManipulator extends Item implements ISpecialElectricItem, IElectricItemManager, INetworkEncodable {

    public final ManipulatorTier tier;

    public ItemMatterManipulator(ManipulatorTier tier) {
        String name = "itemMatterManipulator" + tier.tier;

        this.setCreativeTab(CreativeTabs.tabTools);
        this.setUnlocalizedName(name);
        this.setMaxStackSize(1);
        this.setTextureName("matter-manipulator" + ":" + name);

        this.tier = tier;

        EventHandler handler = new EventHandler();
        GameRegistry.registerItem(this, name);
        MinecraftForge.EVENT_BUS.register(handler);
        FMLCommonHandler.instance()
            .bus()
            .register(handler);
    }

    public static final BiPredicate<ISchedulable, Throwable> SCHEDULER_ERROR_HANDLER = ItemMatterManipulator::handleSchedulerError;
    private static int counter = 0;
    public static final int CONNECTS_TO_AE = 0b1 << counter++;
    public static final int CONNECTS_TO_UPLINK = 0b1 << counter++;
    public static final int ALLOW_REMOVING = 0b1 << counter++;
    public static final int ALLOW_GEOMETRY = 0b1 << counter++;
    public static final int ALLOW_CONFIGURING = 0b1 << counter++;
    public static final int ALLOW_COPYING = 0b1 << counter++;
    public static final int ALLOW_EXCHANGING = 0b1 << counter++;
    public static final int ALLOW_MOVING = 0b1 << counter++;
    public static final int ALLOW_CABLES = 0b1 << counter++;
    public static final int ALLOW_SMART_COPY = 0b1 << counter++;

    public static final int ALL_MODES = ALLOW_GEOMETRY | ALLOW_COPYING | ALLOW_EXCHANGING | ALLOW_MOVING | ALLOW_CABLES;

    public enum ManipulatorTier {

        // spotless:off
        Tier0(
            32,
            16, 20,
            3,
            10_000_000L,
            ALLOW_GEOMETRY,
            ImmutableList.of(MMUpgrades.Mining, MMUpgrades.Speed, MMUpgrades.PowerEff),
            MMItemList.MK0
        ),
        Tier1(
            64,
            32, 10,
            5,
            100_000_000L,
            ALLOW_GEOMETRY | CONNECTS_TO_AE | ALLOW_REMOVING | ALLOW_EXCHANGING | ALLOW_CONFIGURING | ALLOW_CABLES,
            ImmutableList.of(MMUpgrades.Speed, MMUpgrades.PowerEff),
            MMItemList.MK1
        ),
        Tier2(
            128,
            64, 5,
            6,
            1_000_000_000L,
            ALLOW_GEOMETRY | CONNECTS_TO_AE | ALLOW_REMOVING | ALLOW_EXCHANGING | ALLOW_CONFIGURING | ALLOW_CABLES | ALLOW_COPYING | ALLOW_MOVING,
            ImmutableList.of(MMUpgrades.Speed, MMUpgrades.PowerEff),
            MMItemList.MK2
        ),
        Tier3(
            -1,
            GlobalMMConfig.BuildingConfig.mk3BlocksPerPlace, 5,
            7,
            10_000_000_000L,
            ALLOW_GEOMETRY | CONNECTS_TO_AE | ALLOW_REMOVING | ALLOW_EXCHANGING | ALLOW_CONFIGURING | ALLOW_CABLES | ALLOW_COPYING | ALLOW_MOVING | CONNECTS_TO_UPLINK | ALLOW_SMART_COPY,
            ImmutableList.of(MMUpgrades.PowerEff, MMUpgrades.PowerP2P),
            MMItemList.MK3
        );
        // spotless:on

        public final int tier = ordinal();
        public final int maxRange;
        public final int placeSpeed, placeTicks;
        public final int voltageTier;
        public final long maxCharge;
        public final int capabilities;
        public final Set<MMUpgrades> allowedUpgrades;
        public final MMItemList container;

        ManipulatorTier(
            int maxRange,
            int placeSpeed,
            int placeTicks,
            int voltageTier,
            long maxCharge,
            int capabilities,
            List<MMUpgrades> allowedUpgrades,
            MMItemList container
        ) {
            this.maxRange = maxRange;
            this.placeSpeed = placeSpeed;
            this.placeTicks = placeTicks;
            this.voltageTier = voltageTier;
            this.maxCharge = maxCharge;
            this.capabilities = capabilities;
            this.allowedUpgrades = Collections.unmodifiableSet(new ObjectOpenHashSet<>(allowedUpgrades));
            this.container = container;
        }
    }

    // #region Energy

    @Override
    public Item getEmptyItem(ItemStack itemStack) {
        return this;
    }

    @Override
    public boolean canProvideEnergy(ItemStack itemStack) {
        return false;
    }

    @Override
    public double getMaxCharge(ItemStack itemStack) {
        return tier.maxCharge;
    }

    @Override
    public int getTier(ItemStack itemStack) {
        return tier.voltageTier;
    }

    @Override
    public double getTransferLimit(ItemStack itemStack) {
        return V[tier.voltageTier] * 16;
    }

    @Override
    public Item getChargedItem(ItemStack itemStack) {
        return this;
    }

    @Override
    public IElectricItemManager getManager(ItemStack arg0) {
        return this;
    }

    @Override
    public final double charge(
        ItemStack stack,
        double toCharge,
        int voltageTier,
        boolean ignoreTransferLimit,
        boolean simulate
    ) {
        NBTTagCompound tag = getOrCreateNbtData(stack);

        double maxTransfer = ignoreTransferLimit ? toCharge : Math.min(toCharge, getTransferLimit(stack));
        double currentCharge = tag.getDouble("charge");
        double remainingSpace = tier.maxCharge - currentCharge;

        double toConsume = Math.min(maxTransfer, remainingSpace);

        if (!simulate) tag.setDouble("charge", currentCharge + toConsume);

        return toConsume;
    }

    @Override
    public final double discharge(
        ItemStack stack,
        double toDischarge,
        int voltageTier,
        boolean ignoreTransferLimit,
        boolean batteryLike,
        boolean simulate
    ) {
        if (voltageTier != Integer.MAX_VALUE && voltageTier > tier.voltageTier) { return 0; }

        NBTTagCompound tag = getOrCreateNbtData(stack);

        double maxTransfer = ignoreTransferLimit ? toDischarge : Math.min(toDischarge, getTransferLimit(stack));
        double currentCharge = tag.getDouble("charge");

        double toConsume = Math.min(maxTransfer, currentCharge);

        if (!simulate) tag.setDouble("charge", currentCharge - toConsume);

        return toConsume;
    }

    @Override
    public final double getCharge(ItemStack stack) {
        NBTTagCompound tag = getOrCreateNbtData(stack);

        return tag.getDouble("charge");
    }

    @Override
    public final boolean canUse(ItemStack stack, double amount) {
        return getCharge(stack) >= amount;
    }

    @Override
    public final boolean use(ItemStack stack, double toDischarge, EntityLivingBase holder) {
        if (holder instanceof EntityPlayer player && player.capabilities.isCreativeMode) return true;
        double toTransfer = discharge(stack, toDischarge, Integer.MAX_VALUE, true, false, true);
        if (Math.abs(toTransfer - toDischarge) < .0000001) {
            discharge(stack, toDischarge, Integer.MAX_VALUE, true, false, false);
            return true;
        }
        discharge(stack, toDischarge, Integer.MAX_VALUE, true, false, false);
        return false;
    }

    @Override
    public final void chargeFromArmor(ItemStack heldStack, EntityLivingBase holder) {
        // do nothing, there's no point in charging from armour because manipulator buffers are huge
    }

    @Override
    public final String getToolTip(ItemStack aStack) {
        return null;
    }

    @Override
    public boolean showDurabilityBar(ItemStack stack) {
        return true;
    }

    @Override
    public double getDurabilityForDisplay(ItemStack stack) {
        return 1d - getCharge(stack) / tier.maxCharge;
    }

    public void refillPower(ItemStack stack, MMState state) {
        if (!state.hasUpgrade(MMUpgrades.PowerP2P)) return;
        if (!state.connectToUplink()) return;

        ItemMatterManipulator manipulator = (ItemMatterManipulator) stack.getItem();

        assert manipulator != null;

        double toFill = manipulator.getMaxCharge(stack) - manipulator.getCharge(stack);

        double drained = state.uplink.drainPower(toFill);

        manipulator.charge(stack, drained, 0, true, false);
    }

    @Override
    public void onUpdate(ItemStack stack, World worldIn, Entity entityIn, int p_77663_4_, boolean p_77663_5_) {
        if (worldIn.isRemote) return;
        if (worldIn.getTotalWorldTime() % 100 == 0) {
            MMState state = getState(stack);

            refillPower(stack, state);
        }
    }

    // #endregion

    @Override
    public void getSubItems(Item item, CreativeTabs creativeTab, List<ItemStack> subItems) {
        final ItemStack stack = new ItemStack(this, 1);
        stack.setTagCompound(new MMState().save());
        subItems.add(stack.copy());
        this.charge(stack, tier.maxCharge, tier.voltageTier, true, false);
        subItems.add(stack);
    }

    @Override
    public EnumRarity getRarity(ItemStack p_77613_1_) {
        return switch (tier) {
            case Tier0 -> EnumRarity.common;
            case Tier1 -> EnumRarity.uncommon;
            case Tier2 -> EnumRarity.rare;
            case Tier3 -> EnumRarity.epic;
        };
    }

    public static MMState getState(ItemStack itemStack) {
        MMState state = MMState.load(getOrCreateNbtData(itemStack));

        state.manipulator = (ItemMatterManipulator) itemStack.getItem();

        return state;
    }

    public static void setState(ItemStack itemStack, MMState state) {

        // Reads the NBT Tags of already existing Manipulator
        NBTTagCompound existingTags;
        existingTags = getOrCreateNbtData(itemStack);
        // Gets tags for the state change
        NBTTagCompound newTags;
        newTags = state.save();

        // Manually set each tag
        existingTags.setInteger("jv", newTags.getInteger("jv"));
        existingTags.setInteger("dv", newTags.getInteger("dv"));
        existingTags.setTag("config", newTags.getTag("config"));
        existingTags.setTag("installedUpgrades", newTags.getTag("installedUpgrades"));
        existingTags.setDouble("charge", newTags.getDouble("charge"));

        // needs to get rid of null if it exists otherwise gets omitted, GSON behaviour
        if (newTags.hasKey("encKey")) {
            existingTags.setTag("encKey", newTags.getTag("encKey"));
        } else {
            existingTags.removeTag("encKey");
        }

        if (newTags.hasKey("uplinkAddress")) {
            existingTags.setTag("uplinkAddress", newTags.getTag("uplinkAddress"));
        } else {
            existingTags.removeTag("uplinkAddress");
        }

    }

    public static NBTTagCompound getOrCreateNbtData(ItemStack itemStack) {
        NBTTagCompound ret = itemStack.getTagCompound();
        if (ret == null) {
            ret = new NBTTagCompound();
            itemStack.setTagCompound(ret);
        }
        return ret;
    }

    // this is super cursed but doing it properly would take a ton of effort for no real gain
    private static boolean ttAEWorks, ttUplinkWorks;

    public static void onTooltipResponse(int state) {
        ttAEWorks = (state & MMUtils.TOOLTIP_AE_WORKS) != 0;
        ttUplinkWorks = (state & MMUtils.TOOLTIP_UPLINK_WORKS) != 0;
    }

    private long lastTooltipQueryMS;

    @Override
    @SideOnly(Side.CLIENT)
    public void addInformation(
        ItemStack itemStack,
        EntityPlayer player,
        List<String> desc,
        boolean advancedItemTooltips
    ) {
        MMState state = getState(itemStack);

        // spotless:off
        if (!GuiScreen.isShiftKeyDown()) {
            desc.add(StatCollector.translateToLocal("mm.tooltip.hold_shift"));
        } else {
            if (state.hasCap(CONNECTS_TO_AE) || state.hasCap(CONNECTS_TO_UPLINK)) {
                long time = System.currentTimeMillis();

                if ((time - lastTooltipQueryMS) > 1000) {
                    lastTooltipQueryMS = time;

                    int slot = -1;
                    Container c = player.openContainer;

                    for (int i = 0; i < c.inventorySlots.size(); i++) {
                        if (c.getSlot(i).getStack() == itemStack) {
                            slot = i;
                            break;
                        }
                    }

                    if (slot != -1) {
                        Messages.TooltipQuery.sendToServer(slot);
                    }
                }
            }

            if (state.hasCap(CONNECTS_TO_AE)) {
                if (state.encKey != null) {
                    if (ttAEWorks) {
                        desc.add(StatCollector.translateToLocal("mm.tooltip.me_conn.can_interact"));
                    } else {
                        desc.add(StatCollector.translateToLocal("mm.tooltip.me_conn.cannot_interact"));
                    }
                } else {
                    desc.add(StatCollector.translateToLocal("mm.tooltip.me_conn.no_conn"));
                }
            }

            if (state.hasCap(CONNECTS_TO_UPLINK)) {
                if (state.uplinkAddress != null) {
                    if (ttUplinkWorks) {
                        desc.add(StatCollector.translateToLocal("mm.tooltip.uplink_conn.can_interact"));
                    } else {
                        desc.add(StatCollector.translateToLocal("mm.tooltip.uplink_conn.cannot_interact"));
                    }
                    addInfoLine(desc, "mm.tooltip.uplink_conn.address", state.uplinkAddress, Long::toHexString);
                } else {
                    desc.add(StatCollector.translateToLocal("mm.tooltip.uplink_conn.no_conn"));
                }
            }

            if (state.config.action != null) {
                addInfoLine(desc, "mm.tooltip.pending_action", StatCollector.translateToLocal(switch (state.config.action) {
                    case MOVING_COORDS -> "mm.tooltip.pending_action.moving_coords";
                    case GEOM_SELECTING_BLOCK -> "mm.tooltip.pending_action.geom_selecting_block";
                    case MARK_COPY_A -> "mm.tooltip.pending_action.mark_copy_a";
                    case MARK_COPY_B -> "mm.tooltip.pending_action.mark_copy_b";
                    case MARK_CUT_A -> "mm.tooltip.pending_action.mark_cut_a";
                    case MARK_CUT_B -> "mm.tooltip.pending_action.mark_cut_b";
                    case MARK_PASTE -> "mm.tooltip.pending_action.mark_paste";
                    case EXCH_ADD_REPLACE -> "mm.tooltip.pending_action.exch_add_replace";
                    case EXCH_SET_REPLACE -> "mm.tooltip.pending_action.exch_set_replace";
                    case EXCH_SET_TARGET -> "mm.tooltip.pending_action.exch_set_target";
                    case PICK_CABLE -> "mm.tooltip.pending_action.pick_cable";
                    case MARK_ARRAY -> "mm.tooltip.pending_action.mark_array";
                    case MARK_EXCLUDE_A -> "mm.tooltip.pending_action.mark_exclude_a";
                    case MARK_EXCLUDE_B -> "mm.tooltip.pending_action.mark_exclude_b";
                    case MARK_INCLUDE_A -> "mm.tooltip.pending_action.mark_include_a";
                    case MARK_INCLUDE_B -> "mm.tooltip.pending_action.mark_include_b";
                }));
            }

            if (Integer.bitCount(tier.capabilities & ALL_MODES) > 1) {
                addInfoLine(desc, "mm.tooltip.mode", StatCollector.translateToLocal(switch (state.config.placeMode) {
                    case GEOMETRY -> "mm.tooltip.mode.geometry";
                    case MOVING -> "mm.tooltip.mode.moving";
                    case COPYING -> "mm.tooltip.mode.copying";
                    case EXCHANGING -> "mm.tooltip.mode.exchanging";
                    case CABLES -> "mm.tooltip.mode.cables";
                }));
            }

            if (state.hasCap(ALLOW_REMOVING)) {
                addInfoLine(desc, "mm.tooltip.removing", StatCollector.translateToLocal(switch (state.config.removeMode) {
                    case ALL -> "mm.tooltip.removing.all";
                    case REPLACEABLE -> "mm.tooltip.removing.replaceable";
                    case NONE -> "mm.tooltip.removing.none";
                    case CONFLICTING -> "mm.tooltip.removing.conflicting";
                }));
            }

            if (state.config.placeMode == PlaceMode.GEOMETRY) {
                addInfoLine(desc, "mm.tooltip.shape", StatCollector.translateToLocal(switch (state.config.shape) {
                    case LINE -> "mm.tooltip.shape.line";
                    case CUBE -> "mm.tooltip.shape.cube";
                    case SPHERE -> "mm.tooltip.shape.sphere";
                    case CYLINDER -> "mm.tooltip.shape.cylinder";
                    case CONE -> "mm.tooltip.shape.cone";
                    case PYRAMID -> "mm.tooltip.shape.pyramid";
                    case TORUS -> "mm.tooltip.shape.torus";
                    case POLYGON_TUBE -> "mm.tooltip.shape.polygon_tube";
                    case PLANE -> "mm.tooltip.shape.plane";
                    case TRIANGLE -> "mm.tooltip.shape.triangle";
                    case TETRAHEDRON -> "mm.tooltip.shape.tetrahedron";
                }));

                addInfoLine(desc, "mm.tooltip.coord_a", state.config.coordA);
                addInfoLine(desc, "mm.tooltip.coord_b", state.config.coordB);

                addInfoLine(desc, "mm.tooltip.corner_block", state.config.corners);
                addInfoLine(desc, "mm.tooltip.edge_block", state.config.edges);
                addInfoLine(desc, "mm.tooltip.face_block", state.config.faces);
                addInfoLine(desc, "mm.tooltip.volume_block", state.config.volumes);
            }

            if (state.config.placeMode == PlaceMode.COPYING) {
                addInfoLine(desc, "mm.tooltip.copying.copy_a", state.config.coordA);
                addInfoLine(desc, "mm.tooltip.copying.copy_b", state.config.coordB);

                addInfoLine(desc, "mm.tooltip.paste", state.config.coordC);

                addInfoLine(desc,
                    "mm.tooltip.copying.stack",
                    state.config.arraySpan,
                    span -> String.format(
                        "X: %dx, Y: %dx, Z: %dx",
                        span.x + (span.x < 0 ? -1 : 1),
                        span.y + (span.y < 0 ? -1 : 1),
                        span.z + (span.z < 0 ? -1 : 1)));

                addInfoLine(desc, "mm.tooltip.copying.wireless_link", state.config.linkExternalHubs,
                    on -> StatCollector.translateToLocal(on ? "mm.gui.smart_copy.on" : "mm.gui.smart_copy.off"));

                if (state.hasCap(ALLOW_SMART_COPY)) {
                    addInfoLine(desc, "mm.tooltip.copying.auto_proxy_cribs", state.config.replaceCribsWithProxies,
                        on -> StatCollector.translateToLocal(on ? "mm.gui.smart_copy.on" : "mm.gui.smart_copy.off"));
                }

                addInfoLine(desc, "mm.tooltip.copying.interface_mode", state.config.interfaceCopyMode,
                    ItemMatterManipulator::getInterfaceCopyModeName);

                addInfoLine(desc, "mm.tooltip.copying.p2p_interface_mode", state.config.p2pInterfaceCopyMode,
                    ItemMatterManipulator::getP2PInterfaceCopyModeName);

                addInfoLine(desc, "mm.tooltip.copying.copy_ae_patterns", state.config.shouldCopyAEPatterns,
                    on -> StatCollector.translateToLocal(on ? "mm.gui.smart_copy.on" : "mm.gui.smart_copy.off"));
            }

            if (state.config.placeMode == PlaceMode.MOVING) {
                addInfoLine(desc, "mm.tooltip.moving.cut_a", state.config.coordA);
                addInfoLine(desc, "mm.tooltip.moving.cut_b", state.config.coordB);

                addInfoLine(desc, "mm.tooltip.paste", state.config.coordC);
            }

            if (state.config.placeMode == PlaceMode.EXCHANGING) {
                addInfoLine(desc, "mm.tooltip.exchanging.removable", state.config.replaceWhitelist);
                addInfoLine(desc, "mm.tooltip.exchanging.replacing", state.config.replaceWith);
            }

            if (state.config.placeMode == PlaceMode.CABLES) {
                addInfoLine(desc, "mm.tooltip.coord_a", state.config.coordA);
                addInfoLine(desc, "mm.tooltip.coord_b", state.config.coordB);

                addInfoLine(desc, "mm.tooltip.cable", state.config.cables, BlockSpec::toDisplayString);
            }

            List<MMUpgrades> upgrades = new ArrayList<>(state.getInstalledUpgrades());
            upgrades.sort(Comparator.comparingInt(Enum::ordinal));

            if (!upgrades.isEmpty()) {
                desc.add(StatCollector.translateToLocal("mm.tooltip.installed_upgrades"));

                for (MMUpgrades upgrade : upgrades) {
                    desc.add("- " + upgrade.getStack().getDisplayName());
                }
            }
        }

        desc.add(
            EnumChatFormatting.AQUA
                + I18n.format(
                    "mm.tooltip.voltage",
                    formatNumber(MMUtils.clamp(Math.round(state.charge), 0, tier.maxCharge)),
                    formatNumber(tier.maxCharge),
                    formatNumber(V[tier.voltageTier]))
                + EnumChatFormatting.GRAY);

        // spotless:on
    }

    private static String getInterfaceCopyModeName(InterfaceCopyMode mode) {
        return StatCollector.translateToLocal("mm.gui.smart_copy.interface_mode." + mode.name().toLowerCase(Locale.ROOT));
    }

    private static String getP2PInterfaceCopyModeName(P2PInterfaceCopyMode mode) {
        return StatCollector.translateToLocal("mm.gui.smart_copy.p2p_interface_mode." + mode.name().toLowerCase(Locale.ROOT));
    }

    private <T> void addInfoLine(List<String> desc, String formatKey, T value) {
        addInfoLine(desc, formatKey, value, T::toString);
    }

    private <T> void addInfoLine(List<String> desc, String formatKey, T value, Function<T, String> toString) {
        if (value != null) {
            desc.add(
                StatCollector.translateToLocalFormatted(
                    formatKey,
                    EnumChatFormatting.BLUE + toString.apply(value) + EnumChatFormatting.RESET
                )
            );
        } else {
            desc.add(
                StatCollector.translateToLocalFormatted(
                    formatKey,
                    EnumChatFormatting.GRAY + StatCollector.translateToLocal("mm.tooltip.none") + EnumChatFormatting.RESET
                )
            );
        }
    }

    @Override
    public ItemStack onItemRightClick(ItemStack stack, World world, EntityPlayer player) {
        if (player.isUsingItem()) return stack;

        MMState state = getState(stack);

        if (state.config.action != null) {
            MovingObjectPosition hit = MMUtils.getHitResult(player, true);

            if (handleAction(stack, world, player, state, hit)) {
                setState(stack, state);

                return stack;
            }
        }

        MovingObjectPosition hit = MMUtils.getHitResult(player, false);

        if (hit != null) {
            Location location = new Location(world, hit.blockX, hit.blockY, hit.blockZ);

            if (!player.isSneaking()) {
                location.offset(ForgeDirection.getOrientation(hit.sideHit));
            }

            if (state.config.placeMode == PlaceMode.GEOMETRY || state.config.placeMode == PlaceMode.EXCHANGING || state.config.placeMode == PlaceMode.CABLES) {
                state.config.coordA = location;
                state.config.coordB = null;
                state.config.coordC = null;
                state.config.coordD = null;
                state.config.coordBOffset = new Vector3i();
                state.config.cableCorners = null;
                state.config.cableHatchA = getClickedCableHatch(player, hit);
                state.config.cableHatchB = null;
                state.config.exclusions = null;
                state.config.action = PendingAction.MOVING_COORDS;
            }

            setState(stack, state);

            return stack;
        } else {
            if (player.isSneaking()) {
                player.setItemInUse(stack, Integer.MAX_VALUE);
            } else if (world.isRemote) {
                UIInfos.openClientUI(player, this::createWindow);
            }

            return stack;
        }
    }

    /**
     * Handles the pending action. Responsible for clearing the action afterwards.
     *
     * @return True when the action was successfully handled. Treated as a no-op when false.
     */
    public boolean handleAction(
        ItemStack itemStack,
        World world,
        EntityPlayer player,
        MMState state,
        MovingObjectPosition hit
    ) {
        switch (state.config.action) {
            case MOVING_COORDS: {
                Vector3i lookingAt = MMUtils.getLookingAtLocation(player);

                Location movedA = state.config.getCoordA(world, lookingAt);

                moveExclusionsWithRegion(state, movedA);

                if (state.config.placeMode == PlaceMode.CABLES) {
                    moveCableCornersWithCoordA(state, movedA);

                    if (state.config.coordAOffset != null && state.config.coordBOffset == null) {
                        state.config.cableHatchA = getClickedCableHatch(player, hit);
                    }

                    if (state.config.coordAOffset == null && state.config.coordBOffset != null) {
                        state.config.cableHatchB = getClickedCableHatch(player, hit);
                    }
                }

                if (
                    state.config.placeMode == PlaceMode.GEOMETRY && state.config.coordAOffset == null &&
                        state.config.coordBOffset != null &&
                        state.config.coordCOffset == null &&
                        state.config.shape.requiresC()
                ) {
                    state.config.coordA = movedA;
                    state.config.coordB = state.config.getCoordB(world, lookingAt);
                    state.config.coordC = null;
                    state.config.coordD = null;
                    state.config.coordAOffset = null;
                    state.config.coordBOffset = null;
                    state.config.coordCOffset = new Vector3i();
                } else if (
                    state.config.placeMode == PlaceMode.GEOMETRY && state.config.coordAOffset == null &&
                        state.config.coordBOffset == null &&
                        state.config.coordCOffset != null &&
                        state.config.shape.requiresD()
                ) {
                    state.config.coordC = state.config.getCoordC(world, lookingAt);
                    state.config.coordCOffset = null;
                    state.config.coordDOffset = new Vector3i();
                } else {
                    state.config.coordA = movedA;
                    state.config.coordB = state.config.getCoordB(world, lookingAt);
                    state.config.coordC = state.config.getCoordC(world, lookingAt);
                    state.config.coordD = state.config.getCoordD(world, lookingAt);
                    state.config.coordAOffset = null;
                    state.config.coordBOffset = null;
                    state.config.coordCOffset = null;
                    state.config.coordDOffset = null;
                    state.config.action = null;
                }

                return true;
            }
            case GEOM_SELECTING_BLOCK: {
                state.config.action = null;

                onPickBlock(world, player, itemStack, state, hit, player.isSneaking(), null);

                return true;
            }
            case MARK_COPY_A: {
                state.config.coordA = new Location(world, MMUtils.getLookingAtLocation(player));
                state.config.action = PendingAction.MARK_COPY_B;
                return true;
            }
            case MARK_COPY_B: {
                state.config.coordB = new Location(world, MMUtils.getLookingAtLocation(player));
                state.config.action = null;
                return true;
            }
            case MARK_CUT_A: {
                state.config.coordA = new Location(world, MMUtils.getLookingAtLocation(player));
                state.config.action = PendingAction.MARK_CUT_B;
                return true;
            }
            case MARK_CUT_B: {
                state.config.coordB = new Location(world, MMUtils.getLookingAtLocation(player));
                state.config.action = null;
                return true;
            }
            case MARK_PASTE: {
                state.config.coordC = new Location(world, MMUtils.getLookingAtLocation(player));
                state.config.action = null;
                return true;
            }
            case EXCH_SET_TARGET: {
                onExchangeSetTarget(world, player, itemStack, state, hit, null);
                state.config.action = null;
                return true;
            }
            case EXCH_ADD_REPLACE: {
                onExchangeAddWhitelist(world, player, itemStack, state, hit);
                state.config.action = null;
                return true;
            }
            case EXCH_SET_REPLACE: {
                onExchangeSetWhitelist(world, player, itemStack, state, hit, null);
                state.config.action = null;
                return true;
            }
            case PICK_CABLE: {
                onPickCable(world, player, itemStack, state, hit, null);
                state.config.action = null;
                return true;
            }
            case MARK_ARRAY: {
                onMarkArray(world, player, itemStack, state);
                state.config.action = null;
                return true;
            }
            case MARK_EXCLUDE_A: {
                state.config.exclusionCorner = MMUtils.getLookingAtLocation(player);
                state.config.action = PendingAction.MARK_EXCLUDE_B;
                return true;
            }
            case MARK_EXCLUDE_B: {
                addExclusion(player, state, false);
                state.config.action = null;
                return true;
            }
            case MARK_INCLUDE_A: {
                state.config.exclusionCorner = MMUtils.getLookingAtLocation(player);
                state.config.action = PendingAction.MARK_INCLUDE_B;
                return true;
            }
            case MARK_INCLUDE_B: {
                addExclusion(player, state, true);
                state.config.action = null;
                return true;
            }
        }

        return false;
    }

    /**
     * @return The block that was clicked to place a cable path's end, which might be a laser hatch.
     */
    private static Vector3i getClickedCableHatch(EntityPlayer player, MovingObjectPosition hit) {
        if (hit == null || player.isSneaking()) return null;

        return new Vector3i(hit.blockX, hit.blockY, hit.blockZ);
    }

    /**
     * @return true when the player is picking the end of a cable path, which is when left clicking adds a corner.
     */
    public static boolean canAddCableCorner(MMState state) {
        return state.config.placeMode == PlaceMode.CABLES && state.config.action == PendingAction.MOVING_COORDS &&
            state.config.coordA != null &&
            state.config.coordAOffset == null &&
            state.config.coordBOffset != null &&
            state.config.coordCOffset == null;
    }

    /**
     * Adds a corner to the cable path, pinned to the axes of the previous point.
     *
     * @return True if the corner was added, false if it can't be added or wouldn't move from the previous point.
     */
    public static boolean addCableCorner(MMState state, Vector3i point) {
        if (!canAddCableCorner(state)) return false;

        List<Vector3i> points = MMState.getCablePoints(state.config.coordA.toVec(), state.config.cableCorners, null);
        Vector3i last = points.get(points.size() - 1);

        Vector3i corner = MMState.pinToAxes(last, point);

        if (corner.equals(last)) return false;

        if (state.config.cableCorners == null) state.config.cableCorners = new ArrayList<>();

        state.config.cableCorners.add(corner);

        return true;
    }

    /**
     * Removes the last corner from the cable path.
     *
     * @return True if a corner was removed, false if no corner can be removed.
     */
    public static boolean removeLastCableCorner(MMState state) {
        if (!canAddCableCorner(state)) return false;
        if (state.config.cableCorners == null || state.config.cableCorners.isEmpty()) return false;

        state.config.cableCorners.remove(state.config.cableCorners.size() - 1);

        if (state.config.cableCorners.isEmpty()) {
            state.config.cableCorners = null;
        }

        return true;
    }

    /**
     * Moves every cable corner by an offset.
     * Bent cable paths keep their shape.
     */
    public static void moveCableCorners(MMState state, Vector3i offset) {
        if (state.config.cableCorners == null) return;

        for (Vector3i corner : state.config.cableCorners) {
            corner.add(offset);
        }
    }

    /**
     * Keeps a bent cable path together while coord A is being moved.
     * When every coord is moving, the corners move along with them.
     * When only coord A is moving, it's pinned to the axes of the first corner.
     */
    public static void moveCableCornersWithCoordA(MMState state, Location movedA) {
        MMConfig config = state.config;

        if (config.cableCorners == null || config.cableCorners.isEmpty()) return;
        if (movedA == null || config.coordAOffset == null) return;

        if (config.coordBOffset != null) {
            if (config.coordA == null) return;

            moveCableCorners(state, movedA.toVec().sub(config.coordA.toVec()));
        } else {
            Vector3i pinned = MMState.pinToAxes(config.cableCorners.get(0), movedA.toVec());

            movedA.x = pinned.x;
            movedA.y = pinned.y;
            movedA.z = pinned.z;
        }
    }

    private static void addExclusion(EntityPlayer player, MMState state, boolean include) {
        MMConfig config = state.config;

        if (config.exclusionCorner == null) return;

        if (config.exclusions == null) config.exclusions = new ArrayList<>();

        config.exclusions.add(new Exclusion(config.exclusionCorner, MMUtils.getLookingAtLocation(player), include));
    }

    public static void moveExclusions(MMState state, Vector3i offset) {
        if (state.config.exclusions == null) return;

        for (Exclusion exclusion : state.config.exclusions) {
            exclusion.a.add(offset);
            exclusion.b.add(offset);
        }
    }

    public static void moveExclusionsWithRegion(MMState state, Location movedA) {
        MMConfig config = state.config;

        boolean wholeRegionMoves = config.coordAOffset != null && config.coordBOffset != null;

        if (!wholeRegionMoves || config.coordA == null) return;

        moveExclusions(state, movedA.toVec().sub(config.coordA.toVec()));
    }

    public void onMMBPressed(EntityPlayer player, ItemStack stack, MMState state) {
        if (state.config.placeMode == PlaceMode.GEOMETRY) {
            onPickBlock(player.getEntityWorld(), player, stack, state, MMUtils.getHitResult(player, true), player.isSneaking(), null);
        }
        if (state.config.placeMode == PlaceMode.EXCHANGING) {
            if (player.isSneaking()) {
                onExchangeSetWhitelist(player.worldObj, player, stack, state, MMUtils.getHitResult(player, true), null);
            } else {
                onExchangeSetTarget(player.worldObj, player, stack, state, MMUtils.getHitResult(player, true), null);
            }
        }
        if (state.config.placeMode == PlaceMode.CABLES) {
            onPickCable(player.getEntityWorld(), player, stack, state, MMUtils.getHitResult(player, true), null);
        }
    }

    static public void onMMBPressedInGUI(EntityPlayer player, ItemStack stack, MMState state, final boolean isSneaking, ItemStack hoveredStack) {
        BlockSpec block = BlockSpec.fromStack(null, hoveredStack);

        if (state.config.placeMode == PlaceMode.GEOMETRY) {
            onPickBlock(player.getEntityWorld(), player, stack, state, null, isSneaking, block);
        }
        if (state.config.placeMode == PlaceMode.EXCHANGING) {
            if (isSneaking) {
                onExchangeSetWhitelist(player.worldObj, player, stack, state, null, block);
            } else {
                onExchangeSetTarget(player.worldObj, player, stack, state, null, block);
            }
        }
        if (state.config.placeMode == PlaceMode.CABLES) {
            onPickCable(player.getEntityWorld(), player, stack, state, null, block);
        }
    }

    static private void onPickBlock(
        World world,
        EntityPlayer player,
        ItemStack stack,
        MMState state,
        MovingObjectPosition hit,
        final boolean add,
        BlockSpec block
    ) {

        if (block == null) block = BlockSpec.fromPickBlock(world, player, hit);

        String whatKey = null;

        switch (state.config.blockSelectMode) {
            case CORNERS: {
                if (state.config.corners == null || !add) state.config.corners = new WeightedSpecList();
                state.config.corners.add(block);
                whatKey = "mm.enum.what.corners";
                break;
            }
            case EDGES: {
                if (state.config.edges == null || !add) state.config.edges = new WeightedSpecList();
                state.config.edges.add(block);
                whatKey = "mm.enum.what.edges";
                break;
            }
            case FACES: {
                if (state.config.faces == null || !add) state.config.faces = new WeightedSpecList();
                state.config.faces.add(block);
                whatKey = "mm.enum.what.faces";
                break;
            }
            case VOLUMES: {
                if (state.config.volumes == null || !add) state.config.volumes = new WeightedSpecList();
                state.config.volumes.add(block);
                whatKey = "mm.enum.what.volumes";
                break;
            }
            case ALL: {
                if (state.config.corners == null || !add) state.config.corners = new WeightedSpecList();
                if (state.config.edges == null || !add) state.config.edges = new WeightedSpecList();
                if (state.config.faces == null || !add) state.config.faces = new WeightedSpecList();
                if (state.config.volumes == null || !add) state.config.volumes = new WeightedSpecList();
                state.config.corners.add(block);
                state.config.edges.add(block);
                state.config.faces.add(block);
                state.config.volumes.add(block);
                whatKey = "mm.enum.what.all";
                break;
            }
        }

        if (add) {
            sendInfoToPlayer(
                player,
                "mm.info.added",
                block.getChatComponent(),
                new ChatComponentTranslation(whatKey)
            );
        } else {
            sendInfoToPlayer(
                player,
                "mm.info.set",
                new ChatComponentTranslation(whatKey),
                block.getChatComponent()
            );
        }
    }

    static private void onExchangeSetTarget(
        World world,
        EntityPlayer player,
        ItemStack stack,
        MMState state,
        MovingObjectPosition hit,
        BlockSpec block
    ) {
        if (block == null) block = BlockSpec.fromPickBlock(player.worldObj, player, hit);

        if (hit != null) checkForAECables(state, block, world, hit.blockX, hit.blockY, hit.blockZ);

        state.config.replaceWith = new WeightedSpecList();
        state.config.replaceWith.add(block);

        sendInfoToPlayer(
            player,
            "mm.info.set_block_to_replace_with",
            block.getChatComponent()
        );
    }

    private void onExchangeAddWhitelist(
        World world,
        EntityPlayer player,
        ItemStack stack,
        MMState state,
        MovingObjectPosition hit
    ) {

        BlockSpec block = BlockSpec.fromPickBlock(player.worldObj, player, hit);

        if (hit != null) checkForAECables(state, block, world, hit.blockX, hit.blockY, hit.blockZ);

        if (state.config.replaceWhitelist == null) {
            state.config.replaceWhitelist = new WeightedSpecList();
        }

        state.config.replaceWhitelist.add(block);

        sendInfoToPlayer(
            player,
            "mm.info.added_block_to_exchange_whitelist",
            block.getChatComponent()
        );
    }

    static private void onExchangeSetWhitelist(World world, EntityPlayer player, ItemStack stack, MMState state, MovingObjectPosition hit, BlockSpec block) {
        if (block == null) block = BlockSpec.fromPickBlock(player.worldObj, player, hit);

        if (hit != null) checkForAECables(state, block, world, hit.blockX, hit.blockY, hit.blockZ);

        state.config.replaceWhitelist = new WeightedSpecList();
        state.config.replaceWhitelist.add(block);

        sendInfoToPlayer(
            player,
            "mm.info.set_exchange_whitelist_to_only_contain",
            block.getChatComponent()
        );
    }

    static private void onPickCable(World world, EntityPlayer player, ItemStack stack, MMState state, MovingObjectPosition hit, BlockSpec cable) {
        if (cable == null) cable = new BlockSpec();

        byte colour = -1;

        if (hit != null) {
            if (Mods.GregTech.isModLoaded()) {
                if (MMUtils.getGTCable(cable, world, hit.blockX, hit.blockY, hit.blockZ)) {
                    colour = MMUtils.getGTCableColour(world, hit.blockX, hit.blockY, hit.blockZ);
                }
            }

            if (cable.isAir() && Mods.AppliedEnergistics2.isModLoaded()) {
                MMUtils.getAECable(cable, world, hit.blockX, hit.blockY, hit.blockZ);
            }

            if (cable.isAir() && Mods.OpenComputers.isModLoaded()) {
                MMUtils.getOCCable(cable, world, hit.blockX, hit.blockY, hit.blockZ);
            }
        }

        state.config.cables = cable.isAir() ? null : cable;
        state.config.cableColour = colour;

        sendInfoToPlayer(
            player,
            "mm.info.set_cable",
            cable.getChatComponent()
        );
    }

    static private void checkForAECables(MMState state, BlockSpec spec, World world, int x, int y, int z) {
        if (state.hasCap(ALLOW_CABLES) && AppliedEnergistics2.isModLoaded()) {
            if (InteropConstants.AE_BLOCK_CABLE.matches(spec)) {
                MMUtils.getAECable(spec, world, x, y, z);
            }
        }
    }

    private void onMarkArray(World world, EntityPlayer player, ItemStack stack, MMState state) {
        Vector3i lookingAt = MMUtils.getLookingAtLocation(player);

        if (!Location.areCompatible(state.config.coordA, state.config.coordB)) {
            sendErrorToPlayer(player, "mm.info.error.cannot_mark_copy");
            state.config.arraySpan = null;
            return;
        }

        if (state.config.coordC == null || !state.config.coordC.isInWorld(world)) {
            sendErrorToPlayer(player, "mm.info.error.cannot_mark_paste");
            state.config.arraySpan = null;
            return;
        }

        state.config.arraySpan = state.config
            .getArrayMult(world, state.config.coordA, state.config.coordB, state.config.coordC, lookingAt);
    }

    /**
     * A weak-keyed map containing every pending build.
     * Entries are added when the player starts holding shift+right click.
     * Entries are removed once the player stops holding shift+right click.
     */
    @Deprecated
    static final Map<EntityPlayer, IBuildable> PENDING_BUILDS = new MapMaker().weakKeys()
        .makeMap();

    static final Map<EntityPlayer, FSMBuild> SCHEDULED_BUILDS = new MapMaker().weakKeys().makeMap();
    static final Map<EntityPlayer, FSMMove> SCHEDULED_MOVES = new MapMaker().weakKeys().makeMap();

    @Override
    public EnumAction getItemUseAction(ItemStack stack) {
        return EnumAction.bow;
    }

    @Override
    public int getMaxItemUseDuration(ItemStack p_77626_1_) {
        return Integer.MAX_VALUE;
    }

    @Deprecated
    private static void stopBuildable(EntityPlayer player) {
        if (!player.worldObj.isRemote) {
            IBuildable buildable = PENDING_BUILDS.remove(player);

            if (buildable != null) buildable.onStopped();
        }
    }

    private static void stopSchedulable(EntityPlayer player) {
        if (!player.worldObj.isRemote) {
            FSMBuild build = SCHEDULED_BUILDS.remove(player);

            if (build != null) {
                MMTickHandler.getScheduler().removeWork(build);
                build.finishBuild();
            }

            FSMMove move = SCHEDULED_MOVES.remove(player);

            if (move != null) {
                MMTickHandler.getScheduler().removeWork(move);
                move.finishMove();
            }
        }
    }

    @Override
    public void onPlayerStoppedUsing(ItemStack stack, World world, EntityPlayer player, int itemUseCount) {
        stopBuildable(player);
        stopSchedulable(player);

    }

    @Override
    public void onUsingTick(ItemStack stack, EntityPlayer player, int count) {
        if (!player.worldObj.isRemote) {
            if (GlobalMMConfig.BuildingConfig.useWorkScheduler) {
                onUsingTickScheduled(stack, player, count);
            } else {
                onUsingTickDirect(stack, player, count);
            }
        }
    }

    private void onUsingTickScheduled(ItemStack stack, EntityPlayer player, int count) {
        // Clean up direct method's data
        if (!PENDING_BUILDS.isEmpty()) {
            PENDING_BUILDS.values()
                .iterator()
                .forEachRemaining(IBuildable::onStopped);
            PENDING_BUILDS.clear();
        }

        int ticksUsed = Integer.MAX_VALUE - count;

        MMState state = getState(stack);

        int placeTicks = tier.placeTicks;

        if (state.hasUpgrade(MMUpgrades.Speed)) {
            placeTicks = placeTicks / 2;
        }

        switch (state.config.placeMode) {
            case GEOMETRY:
            case COPYING:
            case EXCHANGING:
            case CABLES: {
                tickScheduledBuild(stack, player, ticksUsed, state, placeTicks);
                break;
            }
            case MOVING: {
                tickScheduledMove(stack, player, ticksUsed, state, placeTicks);
                break;
            }
        }
    }

    private void tickScheduledBuild(ItemStack stack, EntityPlayer player, int ticksUsed, MMState state, int placeTicks) {
        if (ticksUsed < 10) return;
        if (ticksUsed == 10) {
            if (state.config.placeMode == PlaceMode.CABLES && Mods.GregTech.isModLoaded()) {
                Byte sprayColour = MMUtils.getOffhandSprayColour(player);

                if (sprayColour != null) {
                    state.config.cableColour = sprayColour;

                    if (AppliedEnergistics2.isModLoaded()) MMUtils.recolourAECable(state.config.cables, sprayColour);
                }
            }

            FSMBuild build = new FSMBuild(state, player, stack, tier);
            build.onStateChange(b -> {
                if (b.getPreviousState() == FSMBuild.State.WAIT_FOR_ANALYZER) {
                    sendInfoToPlayer(b.player, "mm.info.analyzed", new ChatComponentNumber(b.getRemainingAmount()));
                }

                if (b.getCurrentState() == FSMBuild.State.FINISH) {
                    SCHEDULED_BUILDS.remove(player);
                }
            });

            stopSchedulable(player);
            SCHEDULED_BUILDS.put(player, build);
            MMTickHandler.getScheduler().scheduleWork(build);

            return;
        }

        FSMBuild build = SCHEDULED_BUILDS.get(player);

        if (build == null) return;

        if (ticksUsed % placeTicks == 0) {
            if (MMTickHandler.getScheduler().getLastTick() - build.getLastWorkingTick() > placeTicks) {
                sendInfoToPlayer(player, "mm.info.work_pending");
                return;
            }

            if (build.getCurrentState() == FSMBuild.State.WAIT_FOR_ANALYZER) {
                sendInfoToPlayer(player, "mm.info.analyzed", new ChatComponentNumber(build.getAnalyzedAmount()));
                return;
            }

            if (
                build.getCurrentState() == FSMBuild.State.GET_TO_PLACE &&
                    MMTickHandler.getScheduler().getLastTick() - build.getLastPostMessageTick() > placeTicks
            ) {
                build.postMessage();
            }

            build.resetBudget();
        }
    }

    private void tickScheduledMove(ItemStack stack, EntityPlayer player, int ticksUsed, MMState state, int placeTicks) {
        if (ticksUsed < 10) return;
        if (ticksUsed == 10) {
            FSMMove move = new FSMMove(state, player, stack, tier);
            move.onStateChange(m -> {
                if (m.getPreviousState() == FSMMove.State.INIT_MOVES) {
                    sendInfoToPlayer(m.player, "mm.info.analyzed", new ChatComponentNumber(m.getRemainingAmount()));
                }

                if (m.getCurrentState() == FSMMove.State.FINISH) {
                    SCHEDULED_MOVES.remove(player);
                }
            });

            stopSchedulable(player);
            SCHEDULED_MOVES.put(player, move);
            MMTickHandler.getScheduler().scheduleWork(move);

            return;
        }

        FSMMove move = SCHEDULED_MOVES.get(player);

        if (move == null) return;

        if (ticksUsed % placeTicks == 0) {
            if (MMTickHandler.getScheduler().getLastTick() - move.getLastWorkingTick() > placeTicks) {
                sendInfoToPlayer(player, "mm.info.work_pending");
                return;
            }

            if (
                move.getCurrentState() == FSMMove.State.GET_TO_MOVE &&
                    MMTickHandler.getScheduler().getLastTick() - move.getLastPostMessageTick() > placeTicks
            ) {
                move.postMessage();
            }

            move.resetBudget();
        }
    }

    @Deprecated
    private void onUsingTickDirect(ItemStack stack, EntityPlayer player, int count) {
        // Cleanup scheduler method's data
        if (!SCHEDULED_BUILDS.isEmpty() || !SCHEDULED_MOVES.isEmpty()) {
            SCHEDULED_BUILDS.values()
                .iterator()
                .forEachRemaining(FSMBuild::finishBuild);
            SCHEDULED_MOVES.values()
                .iterator()
                .forEachRemaining(FSMMove::finishMove);

            SCHEDULED_BUILDS.clear();
            SCHEDULED_MOVES.clear();

            MMTickHandler.getScheduler()
                .iterator()
                .forEachRemaining(MMTickHandler.getScheduler()::removeWork);
        }

        int ticksUsed = Integer.MAX_VALUE - count;

        MMState state = getState(stack);

        if (ticksUsed == 1) {
            switch (state.config.placeMode) {
                case GEOMETRY:
                case COPYING:
                case EXCHANGING:
                case CABLES: {
                    PENDING_BUILDS.put(player, getPendingBuild(player, stack, state));
                    break;
                }
                case MOVING: {
                    PENDING_BUILDS.put(player, getPendingMove(player, stack, state));
                    break;
                }
            }
        }

        int placeTicks = tier.placeTicks;

        if (state.hasUpgrade(MMUpgrades.Speed)) {
            placeTicks = placeTicks / 2;
        }

        if (ticksUsed >= 10 && (ticksUsed % placeTicks) == 0) {
            try {
                IBuildable buildable = PENDING_BUILDS.get(player);

                if (buildable != null) buildable.tryPlaceBlocks(stack, player);
            } catch (Throwable t) {
                MMMod.LOG.error("Could not place blocks", t);
                sendErrorToPlayer(
                    player,
                    "mm.info.error.could_not_place_blocks"
                );
            }
        }
    }

    private static boolean handleSchedulerError(ISchedulable schedulable, Throwable e) {
        if (schedulable instanceof FSMBuild build) {
            MMMod.LOG.error("Could not place blocks", e);
            sendErrorToPlayer(build.player, "mm.info.error.could_not_place_blocks");
            stopSchedulable(build.player);
            return true;
        }

        if (schedulable instanceof FSMMove move) {
            MMMod.LOG.error("Could not move blocks", e);
            sendErrorToPlayer(move.player, "mm.info.error.could_not_place_blocks");
            stopSchedulable(move.player);
            return true;
        }

        return false;
    }

    private IBuildable getPendingBuild(EntityPlayer player, ItemStack stack, MMState state) {
        // the color from the offhand spray can isn't saved intentionally
        if (state.config.placeMode == PlaceMode.CABLES && Mods.GregTech.isModLoaded()) {
            Byte sprayColour = MMUtils.getOffhandSprayColour(player);

            if (sprayColour != null) {
                state.config.cableColour = sprayColour;

                if (AppliedEnergistics2.isModLoaded()) MMUtils.recolourAECable(state.config.cables, sprayColour);
            }
        }

        List<PendingBlock> blocks = state.getPendingBlocks(tier, player.getEntityWorld());

        if (tier.maxRange != -1) {
            int maxRange2 = tier.maxRange * tier.maxRange;

            Location playerLocation = new Location(
                player.getEntityWorld(),
                MathHelper.floor_double(player.posX),
                MathHelper.floor_double(player.posY),
                MathHelper.floor_double(player.posZ)
            );

            blocks.removeIf(block -> block.distanceTo2(playerLocation) > maxRange2);
        }

        for (var block : blocks) {
            // Caches the sort key
            block.generateSortKey();
        }

        blocks.sort((a, b) -> a.sortKey.compareTo(b.sortKey));

        return new PendingBuild(player, state, tier, blocks);
    }

    private IBuildable getPendingMove(EntityPlayer player, ItemStack stack, MMState state) {
        return new PendingMove(player, state, tier);
    }

    @Override
    public String getEncryptionKey(ItemStack item) {
        MMState state = getState(item);
        if (state.hasCap(CONNECTS_TO_AE)) {
            return state.encKey != null ? Long.toHexString(state.encKey) : null;
        } else {
            return null;
        }
    }

    @Override
    public void setEncryptionKey(ItemStack item, String encKey, String name) {
        MMState state = getState(item);

        if (state.hasCap(CONNECTS_TO_AE)) {
            try {
                state.encKey = Long.parseLong(encKey);
            } catch (NumberFormatException e) {
                state.encKey = null;
            }
        } else {
            state.encKey = null;
        }

        setState(item, state);
    }

    public void setUplinkAddress(ItemStack stack, Long address) {
        MMState state = getState(stack);

        if (state.hasCap(CONNECTS_TO_UPLINK)) {
            state.uplinkAddress = address;

            setState(stack, state);
        }
    }

    // #region UI

    public ModularWindow createWindow(UIBuildContext buildContext) {
        buildContext.setShowNEI(false);

        ModularWindow.Builder builder = ModularWindow.builder(new Size(176, 272));

        builder.widget(getMenuOptions(buildContext).build());

        return builder.build();
    }

    // spotless:off
    /**
     * Builds the radial menu. Pretty please don't enable spotless, it'll mangle these builders.
     */
    private RadialMenuBuilder getMenuOptions(UIBuildContext buildContext) {
        ItemStack heldStack = buildContext.getPlayer().getHeldItem();
        MMState initialState = getState(heldStack);

        return new RadialMenuBuilder(buildContext)
            .innerIcon(new ItemStack(this))
            .pipe(builder -> {
                addCommonOptions(builder, buildContext, initialState);
            })
            .pipe(builder -> {
                switch (initialState.config.placeMode) {
                    case GEOMETRY -> addGeometryOptions(builder, buildContext, heldStack, initialState);
                    case COPYING -> addCopyingOptions(builder, buildContext, heldStack, initialState);
                    case MOVING -> addMovingOptions(builder, buildContext, heldStack, initialState);
                    case EXCHANGING -> addExchangingOptions(builder, buildContext, heldStack, initialState);
                    case CABLES -> addCableOptions(builder, buildContext, heldStack);
                }
            });
    }

    private void addCommonOptions(RadialMenuBuilder builder, UIBuildContext buildContext, MMState state) {
        builder
            .branch()
                .label(StatCollector.translateToLocal("mm.gui.set_mode"))
                .hidden(tier == ManipulatorTier.Tier0)
                .branch()
                    .label(StatCollector.translateToLocal("mm.gui.set_remove_mode"))
                    .hidden(!state.hasCap(ALLOW_REMOVING))
                    .option()
                        .label(StatCollector.translateToLocal("mm.gui.remove_none"))
                        .onClicked(() -> {
                            Messages.SetRemoveMode.sendToServer(BlockRemoveMode.NONE);
                        })
                    .done()
                    .option()
                        .label(StatCollector.translateToLocal("mm.gui.remove_replaceable"))
                        .onClicked(() -> {
                            Messages.SetRemoveMode.sendToServer(BlockRemoveMode.REPLACEABLE);
                        })
                    .done()
                    .option()
                        .label(StatCollector.translateToLocal("mm.gui.remove_all"))
                        .onClicked(() -> {
                            Messages.SetRemoveMode.sendToServer(BlockRemoveMode.ALL);
                        })
                    .done()
                    .option()
                        .label(StatCollector.translateToLocal("mm.gui.remove_conflicting"))
                        .onClicked(() -> {
                            Messages.SetRemoveMode.sendToServer(BlockRemoveMode.CONFLICTING);
                        })
                    .done()
                .done()
                .option()
                    .label(StatCollector.translateToLocal("mm.gui.geometry"))
                    .onClicked(() -> {
                        Messages.SetPlaceMode.sendToServer(PlaceMode.GEOMETRY);
                    })
                .done()
                .option()
                    .label(StatCollector.translateToLocal("mm.gui.moving"))
                    .hidden(!state.hasCap(ALLOW_MOVING))
                    .onClicked(() -> {
                        Messages.SetPlaceMode.sendToServer(PlaceMode.MOVING);
                    })
                .done()
                .option()
                    .label(StatCollector.translateToLocal("mm.gui.copying"))
                    .hidden(!state.hasCap(ALLOW_COPYING))
                    .onClicked(() -> {
                        Messages.SetPlaceMode.sendToServer(PlaceMode.COPYING);
                    })
                .done()
                .option()
                    .label(StatCollector.translateToLocal("mm.gui.exchanging"))
                    .hidden(!state.hasCap(ALLOW_EXCHANGING))
                    .onClicked(() -> {
                        Messages.SetPlaceMode.sendToServer(PlaceMode.EXCHANGING);
                    })
                .done()
                .option()
                    .label(StatCollector.translateToLocal("mm.gui.cables"))
                    .hidden(!state.hasCap(ALLOW_CABLES))
                    .onClicked(() -> {
                        Messages.SetPlaceMode.sendToServer(PlaceMode.CABLES);
                    })
                .done()
            .done()
            .branch()
                .label(StatCollector.translateToLocal("mm.gui.set_remove_mode"))
                .hidden(tier != ManipulatorTier.Tier0 || !state.hasCap(ALLOW_REMOVING))
                .option()
                    .label(StatCollector.translateToLocal("mm.gui.remove_none"))
                    .onClicked(() -> {
                        Messages.SetRemoveMode.sendToServer(BlockRemoveMode.NONE);
                    })
                .done()
                .option()
                    .label(StatCollector.translateToLocal("mm.gui.remove_replaceable"))
                    .onClicked(() -> {
                        Messages.SetRemoveMode.sendToServer(BlockRemoveMode.REPLACEABLE);
                    })
                .done()
                .option()
                    .label(StatCollector.translateToLocal("mm.gui.remove_all"))
                    .onClicked(() -> {
                        Messages.SetRemoveMode.sendToServer(BlockRemoveMode.ALL);
                    })
                .done()
                .option()
                    .label(StatCollector.translateToLocal("mm.gui.remove_conflicting"))
                    .onClicked(() -> {
                        Messages.SetRemoveMode.sendToServer(BlockRemoveMode.CONFLICTING);
                    })
                .done()
            .done()
            .option()
                .label(StatCollector.translateToLocal("mm.gui.edit_transform"))
                .onClicked((menu, option, mouseButton, doubleClicked) -> {
                    UIBuildContext buildContext2 = new UIBuildContext(buildContext.getPlayer());
                    TransformWindow transformWindow = new TransformWindow(buildContext2);

                    if (state.config.placeMode != PlaceMode.COPYING) {
                        transformWindow.buildDirectionWidget();
                    }

                    transformWindow.withShapeInputs = state.config.placeMode == PlaceMode.GEOMETRY &&
                        (state.config.shape == Shape.POLYGON_TUBE || state.config.shape == Shape.PYRAMID);

                    switch (state.config.placeMode) {
                        case CABLES -> transformWindow.buildCableMode();
                        case EXCHANGING -> transformWindow.buildExchangeMode();
                        case MOVING -> transformWindow.buildMoveMode();
                        case COPYING -> transformWindow.buildCopyMode();
                        case GEOMETRY -> transformWindow.buildGeomMode();
                    }

                    transformWindow.open();
                })
            .done();
    }

    private void addGeometryOptions(RadialMenuBuilder builder, UIBuildContext buildContext, ItemStack heldStack, MMState state) {
        builder
            .branch()
                .label(StatCollector.translateToLocal("mm.gui.select_blocks"))
                .option()
                    .label(StatCollector.translateToLocal("mm.gui.set_corners"))
                    .onClicked(() -> {
                        Messages.SetBlockSelectMode.sendToServer(BlockSelectMode.CORNERS);
                        Messages.SetPendingAction.sendToServer(PendingAction.GEOM_SELECTING_BLOCK);
                    })
                .done()
                .option()
                    .label(StatCollector.translateToLocal("mm.gui.set_edges"))
                    .onClicked(() -> {
                        Messages.SetBlockSelectMode.sendToServer(BlockSelectMode.EDGES);
                        Messages.SetPendingAction.sendToServer(PendingAction.GEOM_SELECTING_BLOCK);
                    })
                .done()
                .option()
                    .label(StatCollector.translateToLocal("mm.gui.set_faces"))
                    .onClicked(() -> {
                        Messages.SetBlockSelectMode.sendToServer(BlockSelectMode.FACES);
                        Messages.SetPendingAction.sendToServer(PendingAction.GEOM_SELECTING_BLOCK);
                    })
                .done()
                .option()
                    .label(StatCollector.translateToLocal("mm.gui.set_volumes"))
                    .onClicked(() -> {
                        Messages.SetBlockSelectMode.sendToServer(BlockSelectMode.VOLUMES);
                        Messages.SetPendingAction.sendToServer(PendingAction.GEOM_SELECTING_BLOCK);
                    })
                .done()
                .option()
                    .label(StatCollector.translateToLocal("mm.gui.set_all"))
                    .onClicked(() -> {
                        Messages.SetBlockSelectMode.sendToServer(BlockSelectMode.ALL);
                        Messages.SetPendingAction.sendToServer(PendingAction.GEOM_SELECTING_BLOCK);
                    })
                .done()
                .option()
                    .label(StatCollector.translateToLocal("mm.gui.clear_all"))
                    .onClicked(() -> {
                        Messages.ClearBlocks.sendToServer();
                    })
                .done()
            .done()
            .branch()
                .label(StatCollector.translateToLocal("mm.gui.set_shape"))
                .option()
                    .label(StatCollector.translateToLocal("mm.gui.line"))
                    .onClicked(() -> {
                        Messages.SetShape.sendToServer(Shape.LINE);
                    })
                .done()
                .option()
                    .label(StatCollector.translateToLocal("mm.gui.cube"))
                    .onClicked(() -> {
                        Messages.SetShape.sendToServer(Shape.CUBE);
                    })
                .done()
                .option()
                    .label(StatCollector.translateToLocal("mm.gui.sphere"))
                    .onClicked(() -> {
                        Messages.SetShape.sendToServer(Shape.SPHERE);
                    })
                .done()
                .option()
                    .label(StatCollector.translateToLocal("mm.gui.cylinder"))
                    .onClicked(() -> {
                        Messages.SetShape.sendToServer(Shape.CYLINDER);
                    })
                .done()
                .option()
                    .label(StatCollector.translateToLocal("mm.gui.cone"))
                    .onClicked(() -> {
                        Messages.SetShape.sendToServer(Shape.CONE);
                    })
                .done()
                .option()
                    .label(StatCollector.translateToLocal("mm.gui.pyramid"))
                    .onClicked(() -> {
                        Messages.SetShape.sendToServer(Shape.PYRAMID);
                    })
                .done()
                .option()
                    .label(StatCollector.translateToLocal("mm.gui.torus"))
                    .onClicked(() -> {
                        Messages.SetShape.sendToServer(Shape.TORUS);
                    })
                .done()
                .option()
                    .label(StatCollector.translateToLocal("mm.gui.polygon_tube"))
                    .onClicked(() -> {
                        Messages.SetShape.sendToServer(Shape.POLYGON_TUBE);
                    })
                .done()
                .option()
                    .label(StatCollector.translateToLocal("mm.gui.plane"))
                    .onClicked(() -> {
                        Messages.SetShape.sendToServer(Shape.PLANE);
                    })
                .done()
                .option()
                    .label(StatCollector.translateToLocal("mm.gui.triangle"))
                    .onClicked(() -> {
                        Messages.SetShape.sendToServer(Shape.TRIANGLE);
                    })
                .done()
                .option()
                    .label(StatCollector.translateToLocal("mm.gui.tetrahedron"))
                    .onClicked(() -> {
                        Messages.SetShape.sendToServer(Shape.TETRAHEDRON);
                    })
                .done()
            .done()
            .branch()
                .label(StatCollector.translateToLocal("mm.gui.move_coords"))
                .option()
                    .label(StatCollector.translateToLocal("mm.gui.move_coord_a"))
                    .onClicked(() -> {
                        Messages.MoveA.sendToServer();
                    })
                .done()
                .option()
                    .label(StatCollector.translateToLocal("mm.gui.move_all"))
                    .onClicked(() -> {
                        Messages.MoveAll.sendToServer();
                    })
                .done()
                .option()
                    .label(StatCollector.translateToLocal("mm.gui.move_coord_b"))
                    .onClicked(() -> {
                        Messages.MoveB.sendToServer();
                    })
                .done()
                .option()
                    .label(StatCollector.translateToLocal("mm.gui.move_here"))
                    .onClicked(() -> {
                        Messages.MoveHere.sendToServer();
                    })
                .done()
            .done();
    }

    private void addCopyingOptions(RadialMenuBuilder builder, UIBuildContext buildContext, ItemStack heldStack, MMState initialState) {
        builder
            .option()
                .label(StatCollector.translateToLocal("mm.gui.mark_copy"))
                .onClicked(() -> {
                    Messages.MarkCopy.sendToServer();
                })
            .done()
            .pipe(menu -> addExclusionOptions(menu, initialState))
            .branch()
                .label(StatCollector.translateToLocal("mm.gui.edit_stack"))
                .option()
                    .label(StatCollector.translateToLocal("mm.gui.reset"))
                    .onClicked(() -> {
                        Messages.ResetArray.sendToServer();
                    })
                .done()
                .option()
                    .label(StatCollector.translateToLocal("mm.gui.mark"))
                    .onClicked(() -> {
                        Messages.SetPendingAction.sendToServer(PendingAction.MARK_ARRAY);
                    })
                .done()
            .done()
            .branch()
                .label(StatCollector.translateToLocal("mm.gui.planning"))
                .option()
                    .label(StatCollector.translateToLocal("mm.gui.cancel_auto_plans"))
                    .onClicked(() -> {
                        Messages.CancelAutoPlans.sendToServer();
                    })
                .done()
                .option()
                    .label(StatCollector.translateToLocal("mm.gui.plan_all_auto"))
                    .onClicked(() -> {
                        Messages.GetRequiredItems.sendToServer(MMUtils.PLAN_ALL | MMUtils.PLAN_AUTO_SUBMIT);
                    })
                .done()
                .option()
                    .label(StatCollector.translateToLocal("mm.gui.plan_all_manual"))
                    .onClicked(() -> {
                        Messages.GetRequiredItems.sendToServer(MMUtils.PLAN_ALL);
                    })
                .done()
                .option()
                    .label(StatCollector.translateToLocal("mm.gui.clear_manual_plans"))
                    .onClicked(() -> {
                        Messages.ClearManualPlans.sendToServer();
                    })
                .done()
                .option()
                    .label(StatCollector.translateToLocal("mm.gui.plan_missing_manual"))
                    .onClicked(() -> {
                        Messages.GetRequiredItems.sendToServer(0);
                    })
                .done()
                .option()
                    .label(StatCollector.translateToLocal("mm.gui.plan_missing_auto"))
                    .onClicked(() -> {
                        Messages.GetRequiredItems.sendToServer(MMUtils.PLAN_AUTO_SUBMIT);
                    })
                .done()
            .done()
            .option()
                .label(StatCollector.translateToLocal("mm.gui.mark_paste"))
                .onClicked(() -> {
                    Messages.MarkPaste.sendToServer();
                })
            .done()
            .branch()
                .label(StatCollector.translateToLocal("mm.gui.advanced_options"))
                .option()
                    .label(() -> StatCollector.translateToLocalFormatted(
                        "mm.gui.wireless_link_hub",
                        StatCollector.translateToLocal(initialState.config.linkExternalHubs ? "mm.gui.smart_copy.on" : "mm.gui.smart_copy.off")))
                    .onClicked(() -> {
                        Messages.SetLinkExternalHubs.sendToServer();
                    })
                .done()
                .option()
                    .hidden(!initialState.hasCap(ALLOW_SMART_COPY))
                    .label(() -> StatCollector.translateToLocalFormatted(
                        "mm.gui.smart_copy.cribs_to_proxies",
                        StatCollector.translateToLocal(initialState.config.replaceCribsWithProxies ? "mm.gui.smart_copy.on" : "mm.gui.smart_copy.off")))
                    .onClicked(() -> {
                        Messages.SetReplaceCribs.sendToServer();
                    })
                .done()
                .option()
                    .label(() -> StatCollector.translateToLocalFormatted(
                        "mm.gui.smart_copy.interface_mode",
                        getInterfaceCopyModeName(initialState.config.interfaceCopyMode)))
                    .onClicked(() -> {
                        Messages.SetInterfaceCopyMode.sendToServer();
                    })
                .done()
                .option()
                    .label(() -> StatCollector.translateToLocalFormatted(
                        "mm.gui.smart_copy.p2p_interface_mode",
                        getP2PInterfaceCopyModeName(initialState.config.p2pInterfaceCopyMode)))
                    .onClicked(() -> {
                        Messages.SetP2PInterfaceCopyMode.sendToServer();
                    })
                .done()
                .option()
                    .label(() -> StatCollector.translateToLocalFormatted(
                        "mm.gui.smart_copy.copy_ae_patterns",
                        StatCollector.translateToLocal(initialState.config.shouldCopyAEPatterns ? "mm.gui.smart_copy.on" : "mm.gui.smart_copy.off")))
                    .onClicked(() -> Messages.SetCopyAEPatterns.sendToServer())
                .done()
            .done();
    }

    @SideOnly(Side.CLIENT)
    private static class TransparentModularGui extends ModularGui {
        public TransparentModularGui(ModularUIContainer container) {
            super(container);
        }

        public void drawDefaultBackground() {}

        // ModularUI saves a typed number after the click, which is too late for the button that was clicked
        @Override
        protected void mouseClicked(int mouseX, int mouseY, int mouseButton) {
            Widget field = getCursor().getFocused();

            if (field != null && !field.isHovering()) field.removeFocus();

            super.mouseClicked(mouseX, mouseY, mouseButton);
        }
    }

    private void addMovingOptions(RadialMenuBuilder builder, UIBuildContext buildContext, ItemStack heldStack, MMState initialState) {
        builder
            .option()
                .label(StatCollector.translateToLocal("mm.gui.mark_cut"))
                .onClicked(() -> {
                    Messages.MarkCut.sendToServer();
                })
            .done()
            .pipe(menu -> addExclusionOptions(menu, initialState))
            .option()
                .label(StatCollector.translateToLocal("mm.gui.mark_paste"))
                .onClicked(() -> {
                    Messages.MarkPaste.sendToServer();
                })
            .done();
    }

    private void addExchangingOptions(RadialMenuBuilder builder, UIBuildContext buildContext, ItemStack heldStack, MMState initialState) {
        builder
            .branch()
                .label(StatCollector.translateToLocal("mm.gui.edit_replace_whitelist"))
                .option()
                    .label(StatCollector.translateToLocal("mm.gui.clear"))
                    .onClicked(() -> {
                        Messages.ClearWhitelist.sendToServer();
                    })
                .done()
                .option()
                    .label(StatCollector.translateToLocal("mm.gui.add_block"))
                    .onClicked(() -> {
                        Messages.SetPendingAction.sendToServer(PendingAction.EXCH_ADD_REPLACE);
                    })
                .done()
                .option()
                    .label(StatCollector.translateToLocal("mm.gui.set_block"))
                    .onClicked(() -> {
                        Messages.SetPendingAction.sendToServer(PendingAction.EXCH_SET_REPLACE);
                    })
                .done()
            .done()
            .option()
                .label(StatCollector.translateToLocal("mm.gui.set_block_to_replace_with"))
                .onClicked(() -> {
                    Messages.SetPendingAction.sendToServer(PendingAction.EXCH_SET_TARGET);
                })
            .done()
            .pipe(menu -> addExclusionOptions(menu, initialState))
            .branch()
                .label(StatCollector.translateToLocal("mm.gui.move_coords"))
                .option()
                    .label(StatCollector.translateToLocal("mm.gui.move_coord_a"))
                    .onClicked(() -> {
                        Messages.MoveA.sendToServer();
                    })
                .done()
                .option()
                    .label(StatCollector.translateToLocal("mm.gui.move_all"))
                    .onClicked(() -> {
                        Messages.MoveAll.sendToServer();
                    })
                .done()
                .option()
                    .label(StatCollector.translateToLocal("mm.gui.move_coord_b"))
                    .onClicked(() -> {
                        Messages.MoveB.sendToServer();
                    })
                .done()
                .option()
                    .label(StatCollector.translateToLocal("mm.gui.move_here"))
                    .onClicked(() -> {
                        Messages.MoveHere.sendToServer();
                    })
                .done()
            .done();
    }

    private void addExclusionOptions(RadialMenuBuilder builder, MMState initialState) {
        List<Exclusion> exclusions = initialState.config.exclusions;
        boolean hasExclusions = exclusions != null && !exclusions.isEmpty();

        builder
            .branch()
                .label(StatCollector.translateToLocal("mm.gui.exclusions"))
                .option()
                    .label(StatCollector.translateToLocal("mm.gui.add_exclusion"))
                    .onClicked(() -> {
                        Messages.SetPendingAction.sendToServer(PendingAction.MARK_EXCLUDE_A);
                    })
                .done()
                .option()
                    .label(StatCollector.translateToLocal("mm.gui.add_inclusion"))
                    .onClicked(() -> {
                        Messages.SetPendingAction.sendToServer(PendingAction.MARK_INCLUDE_A);
                    })
                .done()
                .option()
                    .label(StatCollector.translateToLocal("mm.gui.edit_exclusions"))
                    .hidden(!hasExclusions)
                    .onClicked((menu, option, mouseButton, doubleClicked) -> {
                        openExclusionEditor(builder.buildContext.getPlayer());
                    })
                .done()
                .option()
                    .label(StatCollector.translateToLocal("mm.gui.remove_last_exclusion"))
                    .hidden(!hasExclusions)
                    .onClicked(() -> {
                        Messages.RemoveLastExclusion.sendToServer();
                    })
                .done()
                .option()
                    .label(StatCollector.translateToLocal("mm.gui.clear_exclusions"))
                    .hidden(!hasExclusions)
                    .onClicked(() -> {
                        Messages.ClearExclusions.sendToServer();
                    })
                .done()
            .done();
    }

    private void openExclusionEditor(EntityPlayer player) {
        List<Exclusion> exclusions = getState(player.getHeldItem()).config.exclusions;

        // the server's reply to Clear Exclusions can arrive while the menu is open
        if (exclusions == null || exclusions.isEmpty()) {
            player.closeScreen();
            return;
        }

        ExclusionEditor.open(new TransformWindow(new UIBuildContext(player)), exclusions);
    }

    private void addCableOptions(RadialMenuBuilder builder, UIBuildContext buildContext, ItemStack heldStack) {
        builder
            .option()
                .label(StatCollector.translateToLocal("mm.gui.set_cable"))
                .onClicked(() -> {
                    Messages.SetPendingAction.sendToServer(PendingAction.PICK_CABLE);
                })
            .done()
            .branch()
                .label(StatCollector.translateToLocal("mm.gui.move_coords"))
                .option()
                    .label(StatCollector.translateToLocal("mm.gui.move_coord_a"))
                    .onClicked(() -> {
                        Messages.MoveA.sendToServer();
                    })
                .done()
                .option()
                    .label(StatCollector.translateToLocal("mm.gui.move_all"))
                    .onClicked(() -> {
                        Messages.MoveAll.sendToServer();
                    })
                .done()
                .option()
                    .label(StatCollector.translateToLocal("mm.gui.move_coord_b"))
                    .onClicked(() -> {
                        Messages.MoveB.sendToServer();
                    })
                .done()
                .option()
                    .label(StatCollector.translateToLocal("mm.gui.move_here"))
                    .onClicked(() -> {
                        Messages.MoveHere.sendToServer();
                    })
                .done()
            .done();
    }

    static final IDrawable LABEL_BACKGROUND = new Rectangle().setColor(0x80333333);

    static Widget padding(int width, int height) {
        return new Row().setSize(width, height);
    }

    static Widget makeHeader(String text) {
        return new MultiChildWidget()
            .addChild(
                new MultiChildWidget()
                    .addChild(
                        new TextWidget(new Text(text).shadow())
                            .setTextAlignment(Alignment.BottomCenter)
                            .setDefaultColor(Color.WHITE.dark(1))
                            .setSize(60, 13))
                    .setBackground(LABEL_BACKGROUND)
                    .setSize(60, 18)
                    .setPos((130 - 60) / 2, 0))
            .setSize(130, 18);
    }

    private static Vector3i getDefaultLocation(EntityPlayer player) {
        return MMUtils.getLookingAtLocation(player);
    }

    private static final AdaptableUITexture TEXT_FIELD_BACKGROUND = AdaptableUITexture
        .of("modularui2:gui/background/display_small", 18, 18, 1);

    enum Coord {
        Copy,
        CopyA,
        CopyB,
        Paste,
        PointD,
        Stack
    }

    enum CoordComponent {
        X,
        Y,
        Z;

        public int get(Vector3ic v) {
            return switch (this) {
                case X -> v.x();
                case Y -> v.y();
                case Z -> v.z();
            };
        }

        public void set(Vector3i v, int k) {
            switch (this) {
                case X -> v.x = k;
                case Y -> v.y = k;
                case Z -> v.z = k;
            };
        }
    }

    @SideOnly(Side.CLIENT)
    private Row makeCoordinateEditor(EntityPlayer player, Coord coord, CoordComponent component) {
        return makeCoordinateRow(
            coord,
            component,
            createGetter(player, coord, component),
            createSetter(player, coord, component),
            new SizeStorage(coord, component, () -> getRegionBox(player, coord)));
    }

    private static VoxelAABB getRegionBox(EntityPlayer player, Coord coord) {
        MMConfig config = getState(player.getHeldItem()).config;

        return coord == Coord.Paste ? config.getPasteVisualDeltas(null, false) : config.getCopyVisualDeltas(null);
    }

    @SideOnly(Side.CLIENT)
    static Row makeCoordinateRow(Coord coord, CoordComponent component, IntSupplier getter, IntConsumer setter, SizeStorage storage) {
        IntSupplier getterVisual = () -> {
            int k = getter.getAsInt();

            if (coord == Coord.Stack) {
                if (k >= 0) k++;
            }

            return k;
        };

        return new Row().widgets(
            new VanillaButtonWidget().setDisplayString(component.name() + " - 1")
                .setOnClick(
                    (t, u) -> {
                        int i = getter.getAsInt();

                        i -= storage.getOffset();

                        setter.accept(i);
                    })
                .setSynced(false, false)
                .setSize(40, 18)
                .setTicker(w -> {
                    ((VanillaButtonWidget) w).setDisplayString(component.name() + " - " + storage.getOffset());
                }),
            padding(5, 5),
            new MultiChildWidget()
                .addChild(coord != Coord.Copy ? (
                    new NumericWidget()
                        .setSynced(false, false)
                        .setIntegerOnly(true)
                        .setGetter(() -> getterVisual.getAsInt())
                        .setSetter(i -> {
                            setter.accept((int) i);
                        })
                        .setBounds(Integer.MIN_VALUE, Integer.MAX_VALUE)
                        .setScrollBar()
                        .setTextAlignment(Alignment.CenterLeft)
                        .setTextColor(Color.WHITE.normal)
                        .setSize(32, 18)
                        .setPos(4, 0)
                        .setTicker(w -> {
                            if (!w.isFocused()) {
                                ((NumericWidget) w).setValue(getterVisual.getAsInt());
                            }
                        })
                ) : (
                    new TextWidget(new Text("N/A").shadow())
                        .setDefaultColor(Color.WHITE.dark(1))
                        .setBackground(LABEL_BACKGROUND)
                        .setSize(40, 18)
                ))
                .setBackground(coord != Coord.Copy ? TEXT_FIELD_BACKGROUND : IDrawable.EMPTY)
                .setSize(40, 18),
            padding(5, 5),
            new VanillaButtonWidget().setDisplayString(component.name() + " + 1")
                .setOnClick(
                    (t, u) -> {
                        int i = getter.getAsInt();

                        i += storage.getOffset();

                        setter.accept(i);
                    })
                .setSynced(false, false)
                .setSize(40, 18)
                .setTicker(w -> {
                    ((VanillaButtonWidget) w).setDisplayString(component.name() + " + " + storage.getOffset());
                }));
    }

    private static @NotNull Vector3i getTransformLocation(EntityPlayer player, Coord coord, MMState currState) {
        Vector3i loc = switch (coord) {
            case Copy -> new Vector3i(0);
            case CopyA -> currState.config.coordA == null ? null : currState.config.coordA.toVec();
            case CopyB -> currState.config.coordB == null ? null : currState.config.coordB.toVec();
            case Paste -> currState.config.coordC == null ? null : currState.config.coordC.toVec();
            case PointD -> currState.config.coordD == null ? null : currState.config.coordD.toVec();
            case Stack -> currState.config.arraySpan;
        };

        if (loc == null) {
            if (coord == Coord.Stack) {
                loc = new Vector3i(0);
            } else {
                loc = getDefaultLocation(player);
            }
        }

        return loc;
    }

    private static @NotNull IntSupplier createGetter(EntityPlayer player, Coord coord, CoordComponent component) {
        return () -> {
            MMState currState = getState(player.getHeldItem());

            Vector3i loc = getTransformLocation(player, coord, currState);

            return component.get(loc);
        };
    }

    private static @NotNull IntConsumer createSetter(EntityPlayer player, Coord coord, CoordComponent component) {
        boolean pin = false;
        MMState state = getState(player.getHeldItem());

        if (state.config.placeMode == PlaceMode.GEOMETRY && state.config.shape.isAxial() && coord == Coord.CopyA) {
            Vector3i vecA = state.config.coordA.toVec();
            Vector3i vecB = MMState.pinToPlanes(vecA, state.config.coordB.toVec());

            switch (vecB.sub(vecA).minComponent()) {
                case 0 -> pin = component == CoordComponent.X;
                case 1 -> pin = component == CoordComponent.Y;
                case 2 -> pin = component == CoordComponent.Z;
            }
        }

        final boolean shouldPin = pin;
        return i -> {
            MMState currState = getState(player.getHeldItem());

            Vector3i loc = getTransformLocation(player, coord, currState);

            component.set(loc, i);

            if (coord == Coord.Copy) {
                moveCableCorners(currState, loc);
                moveExclusions(currState, loc);
            } else if (coord != Coord.Stack) {
                currState.config.cableCorners = null;
            }

            // Cylinder shape coords handling
            if (currState.config.placeMode == PlaceMode.GEOMETRY && currState.config.shape.requiresC()) {
                switch (coord) {
                    case Copy -> {
                        if (currState.config.coordA != null) {
                            currState.config.coordA = new Location(player.worldObj, currState.config.coordA.toVec().add(loc));
                        }
                        if (currState.config.coordB != null) {
                            currState.config.coordB = new Location(player.worldObj, currState.config.coordB.toVec().add(loc));
                        }
                        if (currState.config.coordC != null) {
                            currState.config.coordC = new Location(player.worldObj, currState.config.coordC.toVec().add(loc));
                        }
                        if (currState.config.coordD != null) {
                            currState.config.coordD = new Location(player.worldObj, currState.config.coordD.toVec().add(loc));
                        }
                    }
                    case CopyA -> {
                        if (!currState.config.shape.isAxial()) {
                            currState.config.coordA = new Location(player.worldObj, loc);
                            break;
                        }

                        Vector3i vecA = currState.config.coordA.toVec();
                        Vector3i vecB = currState.config.coordB.toVec();
                        Vector3i vecC = currState.config.coordC.toVec();

                        if (shouldPin) {
                            component.set(vecB, i);
                            component.set(vecC, component.get(vecC) - component.get(vecA) + i);
                        } else {
                            component.set(vecC, i);

                            if (Math.abs(component.get(loc) - component.get(vecB)) < 1) break;
                        }

                        currState.config.coordA = new Location(player.worldObj, loc);
                        currState.config.coordB = new Location(player.worldObj, vecB);
                        currState.config.coordC = new Location(player.worldObj, vecC);
                    }
                    case CopyB -> {
                        Vector3i vecA = currState.config.coordA.toVec();

                        if (currState.config.shape.isAxial() && Math.abs(component.get(loc) - component.get(vecA)) < 1) break;

                        currState.config.coordB = new Location(player.worldObj, loc);
                    }
                    case Paste -> currState.config.coordC = new Location(player.worldObj, loc);
                    case PointD -> currState.config.coordD = new Location(player.worldObj, loc);
                }

                ItemMatterManipulator.setState(player.getHeldItem(), currState);

                switch (coord) {
                    case Copy:
                    case CopyA: {
                        if (currState.config.coordA != null) {
                            Messages.SetA.sendToServer(currState.config.coordA.toVec());
                        }
                        if (currState.config.coordB != null) {
                            Messages.SetB.sendToServer(currState.config.coordB.toVec());
                        }
                        if (currState.config.coordC != null) {
                            Messages.SetC.sendToServer(currState.config.coordC.toVec());
                        }
                        if (currState.config.coordD != null) {
                            Messages.SetD.sendToServer(currState.config.coordD.toVec());
                        }
                        break;
                    }
                    case CopyB: {
                        Messages.SetB.sendToServer(currState.config.coordB.toVec());
                        break;
                    }
                    case Paste: {
                        Messages.SetC.sendToServer(currState.config.coordC.toVec());
                        break;
                    }
                    case PointD: {
                        Messages.SetD.sendToServer(currState.config.coordD.toVec());
                        break;
                    }
                }
            } else {
                switch (coord) {
                    case Copy -> {
                        if (currState.config.coordA != null) {
                            currState.config.coordA = new Location(player.worldObj, currState.config.coordA.toVec().add(loc));
                        }

                        if (currState.config.coordB != null) {
                            currState.config.coordB = new Location(player.worldObj, currState.config.coordB.toVec().add(loc));
                        }
                    }
                    case CopyA -> currState.config.coordA = new Location(player.worldObj, loc);
                    case CopyB -> currState.config.coordB = new Location(player.worldObj, loc);
                    case Paste -> currState.config.coordC = new Location(player.worldObj, loc);
                    case Stack -> currState.config.arraySpan = loc;
                }

                ItemMatterManipulator.setState(player.getHeldItem(), currState);

                switch (coord) {
                    case Copy -> {
                        Messages.MoveRegion.sendToServer(loc);
                    }
                    case CopyA -> {
                        Messages.SetA.sendToServer(loc);
                    }
                    case CopyB -> {
                        Messages.SetB.sendToServer(loc);
                    }
                    case Paste -> {
                        Messages.SetC.sendToServer(loc);
                    }
                    case Stack -> {
                        Messages.SetArray.sendToServer(loc);
                    }
                }
            }
        };
    }

    static class SizeStorage {

        private final Coord coord;
        private final CoordComponent component;
        private final Supplier<VoxelAABB> box;
        public int x, y, z;
        public boolean present;

        SizeStorage(Coord coord, CoordComponent component, Supplier<VoxelAABB> box) {
            this.coord = coord;
            this.component = component;
            this.box = box;
            present = false;
        }

        public Vector3i get() {
            if (!present && GuiScreen.isCtrlKeyDown()) {
                VoxelAABB deltas = box.get();

                Vector3i size = deltas == null ? new Vector3i(1, 1, 1) : deltas.size();

                x = size.x;
                y = size.y;
                z = size.z;
                present = true;
            }

            if (!GuiScreen.isCtrlKeyDown()) {
                present = false;
            }

            return present ? new Vector3i(x, y, z) : new Vector3i(1);
        }

        public int getOffset() {
            int offset = 1;

            if (GuiScreen.isShiftKeyDown()) {
                offset = 10;
            } else if (coord != Coord.Stack && GuiScreen.isCtrlKeyDown()) {
                Vector3i size = get();

                offset = component.get(size);
            } else {
                present = false;
            }

            return offset;
        }
    }

    class TransformWindow {
        final UIBuildContext buildContext;
        final ModularWindow.Builder builder;

        public TransformWindow(UIBuildContext buildContext) {
            this.buildContext = buildContext;

            buildContext.setShowNEI(false);
            builder = ModularWindow.builderFullScreen();
            builder.bindPlayerInventory(buildContext.getPlayer(), 0, -9001);
        }

        public void buildDirectionWidget() {
            Widget widget = new MultiChildWidget()
                .addChild(
                    new DirectionDrawable()
                        .asWidget()
                        .setSize(30, 30)
                        .setPos(3, 3))
                .addChild(
                    new TextWidget(new Text(RED + "X+ " + GREEN + "Y+ " + BLUE + "Z+").shadow())
                        .setSize(50, 20)
                        .setPos(34, 6))
                .setBackground(LABEL_BACKGROUND)
                .setSize(88, 30);

            builder.widget(
                new Row().widgets(
                    padding(10, 10),
                    new Column()
                        .setAlignment(MainAxisAlignment.CENTER, CrossAxisAlignment.START)
                        .widgets(widget)).fillParent());
        }

        public boolean withShapeInputs;

        private Widget[] makeShapeInputs() {
            if (!withShapeInputs) return new Widget[0];

            MMConfig config = getState(getStack()).config;

            IntSupplier sides = () -> config.shapeSides;
            IntConsumer setSides = i -> {
                config.shapeSides = Math.max(3, Math.min(64, i));
                Messages.SetShapeSides.sendToServer(config.shapeSides);
            };

            IntSupplier degrees = () -> config.shapeRotation * 90;
            IntConsumer setDegrees = i -> {
                config.shapeRotation = Math.floorMod(Math.round(i / 90f), 4);
                Messages.SetShapeRotation.sendToServer(config.shapeRotation);
            };

            return new Widget[] {
                padding(10, 2),
                makeHeader(StatCollector.translateToLocal("mm.gui.tube_sides")),
                padding(2, 2),
                makeStepper(sides, setSides, 1, 3, 64),
                padding(10, 2),
                makeHeader(StatCollector.translateToLocal("mm.gui.shape_rotation")),
                padding(2, 2),
                makeStepper(degrees, setDegrees, 90, 0, 270),
            };
        }

        private Row makeStepper(IntSupplier getter, IntConsumer setter, int step, int min, int max) {
            return new Row().widgets(
                new VanillaButtonWidget().setDisplayString("-" + step)
                    .setOnClick((t, u) -> setter.accept(getter.getAsInt() - step))
                    .setSynced(false, false)
                    .setSize(40, 18),
                padding(5, 5),
                new MultiChildWidget()
                    .addChild(
                        new NumericWidget()
                            .setSynced(false, false)
                            .setIntegerOnly(true)
                            .setGetter(() -> getter.getAsInt())
                            .setSetter(i -> setter.accept((int) i))
                            .setBounds(min, max)
                            .setTextAlignment(Alignment.CenterLeft)
                            .setTextColor(Color.WHITE.normal)
                            .setSize(32, 18)
                            .setPos(4, 0)
                            .setTicker(w -> {
                                if (!w.isFocused()) ((NumericWidget) w).setValue(getter.getAsInt());
                            }))
                    .setBackground(TEXT_FIELD_BACKGROUND)
                    .setSize(40, 18),
                padding(5, 5),
                new VanillaButtonWidget().setDisplayString("+" + step)
                    .setOnClick((t, u) -> setter.accept(getter.getAsInt() + step))
                    .setSynced(false, false)
                    .setSize(40, 18));
        }

        public void buildCopyMode() {
            if (!isClient()) return;

            DynamicTextWidget rotationInfo = DynamicTextWidget.dynamicText(() -> {
                MMState currState = getState(
                    buildContext.getPlayer()
                        .getHeldItem());

                Transform t = currState.getTransform();

                ArrayList<String> flips = new ArrayList<>();

                if (t.flipX) flips.add("X");
                if (t.flipY) flips.add("Y");
                if (t.flipZ) flips.add("Z");

                return new Text(StatCollector.translateToLocalFormatted("mm.transform.info",
                    flips.isEmpty() ? "None" : String.join(", ", flips),
                    MMUtils.getDirectionDisplayName(t.up),
                    MMUtils.getDirectionDisplayName(t.forward)).replace("\\n", "\n")).shadow();
            });

            Widget[] left = {
                new Row().widgets(
                    new VanillaButtonWidget().setDisplayString(StatCollector.translateToLocal("mm.transform.button.rotate_x-"))
                        .setOnClick((t, u) -> { Transform.sendRotate(EAST, false); })
                        .setSynced(false, false)
                        .setSize(62, 18),
                    padding(6, 6),
                    new VanillaButtonWidget().setDisplayString(StatCollector.translateToLocal("mm.transform.button.rotate_x+"))
                        .setOnClick((t, u) -> { Transform.sendRotate(EAST, true); })
                        .setSynced(false, false)
                        .setSize(62, 18)),
                padding(10, 10),
                new Row().widgets(
                    new VanillaButtonWidget().setDisplayString(StatCollector.translateToLocal("mm.transform.button.rotate_y-"))
                        .setOnClick((t, u) -> { Transform.sendRotate(UP, false); })
                        .setSynced(false, false)
                        .setSize(62, 18),
                    padding(6, 6),
                    new VanillaButtonWidget().setDisplayString(StatCollector.translateToLocal("mm.transform.button.rotate_y+"))
                        .setOnClick((t, u) -> { Transform.sendRotate(UP, true); })
                        .setSynced(false, false)
                        .setSize(62, 18)),
                padding(10, 10),
                new Row().widgets(
                    new VanillaButtonWidget().setDisplayString(StatCollector.translateToLocal("mm.transform.button.rotate_z-"))
                        .setOnClick((t, u) -> { Transform.sendRotate(SOUTH, false); })
                        .setSynced(false, false)
                        .setSize(62, 18),
                    padding(6, 6),
                    new VanillaButtonWidget().setDisplayString(StatCollector.translateToLocal("mm.transform.button.rotate_z+"))
                        .setOnClick((t, u) -> { Transform.sendRotate(SOUTH, true); })
                        .setSynced(false, false)
                        .setSize(62, 18)),
                padding(10, 10),
                new Row().widgets(
                    new VanillaButtonWidget().setDisplayString(StatCollector.translateToLocal("mm.transform.button.flip_x"))
                        .setOnClick(
                            (t, u) -> { Messages.ToggleTransformFlip.sendToServer(Transform.FLIP_X); })
                        .setSynced(false, false)
                        .setSize(40, 18),
                    padding(5, 5),
                    new VanillaButtonWidget().setDisplayString(StatCollector.translateToLocal("mm.transform.button.flip_y"))
                        .setOnClick(
                            (t, u) -> { Messages.ToggleTransformFlip.sendToServer(Transform.FLIP_Y); })
                        .setSynced(false, false)
                        .setSize(40, 18),
                    padding(5, 5),
                    new VanillaButtonWidget().setDisplayString(StatCollector.translateToLocal("mm.transform.button.flip_z"))
                        .setOnClick(
                            (t, u) -> { Messages.ToggleTransformFlip.sendToServer(Transform.FLIP_Z); })
                        .setSynced(false, false)
                        .setSize(40, 18)),
                padding(10, 10),
                new Row().widgets(
                    new MultiChildWidget()
                        .addChild(
                            rotationInfo
                                .setSynced(false)
                                .setTextAlignment(Alignment.CenterLeft)
                                .setDefaultColor(Color.WHITE.dark(1))
                                .setSize(80, 36)
                                .setPos(3, 0))
                        .addChild(
                            new DirectionDrawable()
                                .asWidget()
                                .setSize(30, 30)
                                .setPos(3, 36))
                        .addChild(
                            new TextWidget(new Text(RED + "X+ " + GREEN + "Y+ " + BLUE + "Z+").shadow())
                                .setSize(50, 20)
                                .setPos(34, 39))
                        .setBackground(LABEL_BACKGROUND)
                        .setSize(88, 36 + 30),
                    padding(2, 2),
                    new Column()
                        .setAlignment(MainAxisAlignment.CENTER, CrossAxisAlignment.END)
                        .widget(new VanillaButtonWidget().setDisplayString(StatCollector.translateToLocal("mm.transform.button.reset"))
                            .setOnClick((t, u) -> { Messages.ResetTransform.sendToServer(); })
                            .setSynced(false, false)
                            .setSize(40, 18))
                        .setSize(40, 36 + 30))
            };

            Widget[] right, lessRight;

            if (Minecraft.getMinecraft().gameSettings.guiScale <= 2) {
                right = new Widget[] {
                    makeHeader(StatCollector.translateToLocal("mm.transform.header.copy")),
                    padding(2, 2),
                    makeCoordinateEditor(buildContext.getPlayer(), Coord.Copy, CoordComponent.X),
                    padding(2, 2),
                    makeCoordinateEditor(buildContext.getPlayer(), Coord.Copy, CoordComponent.Y),
                    padding(2, 2),
                    makeCoordinateEditor(buildContext.getPlayer(), Coord.Copy, CoordComponent.Z),
                    padding(2, 2),

                    makeHeader(StatCollector.translateToLocal("mm.transform.header.copy_a")),
                    padding(2, 2),
                    makeCoordinateEditor(buildContext.getPlayer(), Coord.CopyA, CoordComponent.X),
                    padding(2, 2),
                    makeCoordinateEditor(buildContext.getPlayer(), Coord.CopyA, CoordComponent.Y),
                    padding(2, 2),
                    makeCoordinateEditor(buildContext.getPlayer(), Coord.CopyA, CoordComponent.Z),
                    padding(10, 2),

                    makeHeader(StatCollector.translateToLocal("mm.transform.header.copy_b")),
                    padding(2, 2),
                    makeCoordinateEditor(buildContext.getPlayer(), Coord.CopyB, CoordComponent.X),
                    padding(2, 2),
                    makeCoordinateEditor(buildContext.getPlayer(), Coord.CopyB, CoordComponent.Y),
                    padding(2, 2),
                    makeCoordinateEditor(buildContext.getPlayer(), Coord.CopyB, CoordComponent.Z),
                    padding(10, 2),

                    makeHeader(StatCollector.translateToLocal("mm.transform.header.paste")),
                    padding(2, 2),
                    makeCoordinateEditor(buildContext.getPlayer(), Coord.Paste, CoordComponent.X),
                    padding(2, 2),
                    makeCoordinateEditor(buildContext.getPlayer(), Coord.Paste, CoordComponent.Y),
                    padding(2, 2),
                    makeCoordinateEditor(buildContext.getPlayer(), Coord.Paste, CoordComponent.Z),
                    padding(10, 2),

                    makeHeader(StatCollector.translateToLocal("mm.transform.header.stacking")),
                    padding(2, 2),
                    makeCoordinateEditor(buildContext.getPlayer(), Coord.Stack, CoordComponent.X),
                    padding(2, 2),
                    makeCoordinateEditor(buildContext.getPlayer(), Coord.Stack, CoordComponent.Y),
                    padding(2, 2),
                    makeCoordinateEditor(buildContext.getPlayer(), Coord.Stack, CoordComponent.Z),
                    padding(10, 2)
                };

                lessRight = new Widget[0];
            } else {
                right = new Widget[] {
                    makeHeader(StatCollector.translateToLocal("mm.transform.header.copy_a")),
                    padding(2, 2),
                    makeCoordinateEditor(buildContext.getPlayer(), Coord.CopyA, CoordComponent.X),
                    padding(2, 2),
                    makeCoordinateEditor(buildContext.getPlayer(), Coord.CopyA, CoordComponent.Y),
                    padding(2, 2),
                    makeCoordinateEditor(buildContext.getPlayer(), Coord.CopyA, CoordComponent.Z),
                    padding(10, 2),

                    makeHeader(StatCollector.translateToLocal("mm.transform.header.copy_b")),
                    padding(2, 2),
                    makeCoordinateEditor(buildContext.getPlayer(), Coord.CopyB, CoordComponent.X),
                    padding(2, 2),
                    makeCoordinateEditor(buildContext.getPlayer(), Coord.CopyB, CoordComponent.Y),
                    padding(2, 2),
                    makeCoordinateEditor(buildContext.getPlayer(), Coord.CopyB, CoordComponent.Z),
                    padding(10, 2),

                    makeHeader(StatCollector.translateToLocal("mm.transform.header.paste")),
                    padding(2, 2),
                    makeCoordinateEditor(buildContext.getPlayer(), Coord.Paste, CoordComponent.X),
                    padding(2, 2),
                    makeCoordinateEditor(buildContext.getPlayer(), Coord.Paste, CoordComponent.Y),
                    padding(2, 2),
                    makeCoordinateEditor(buildContext.getPlayer(), Coord.Paste, CoordComponent.Z),
                };

                lessRight = new Widget[] {
                    makeHeader(StatCollector.translateToLocal("mm.transform.header.copy")),
                    padding(2, 2),
                    makeCoordinateEditor(buildContext.getPlayer(), Coord.Copy, CoordComponent.X),
                    padding(2, 2),
                    makeCoordinateEditor(buildContext.getPlayer(), Coord.Copy, CoordComponent.Y),
                    padding(2, 2),
                    makeCoordinateEditor(buildContext.getPlayer(), Coord.Copy, CoordComponent.Z),
                    padding(2, 2),

                    makeHeader(StatCollector.translateToLocal("mm.transform.header.stacking")),
                    padding(2, 2),
                    makeCoordinateEditor(buildContext.getPlayer(), Coord.Stack, CoordComponent.X),
                    padding(2, 2),
                    makeCoordinateEditor(buildContext.getPlayer(), Coord.Stack, CoordComponent.Y),
                    padding(2, 2),
                    makeCoordinateEditor(buildContext.getPlayer(), Coord.Stack, CoordComponent.Z),
                };
            }

            builder.widget(
                new Row().widgets(
                    padding(10, 10),
                    new Column()
                        .setAlignment(MainAxisAlignment.CENTER, CrossAxisAlignment.START)
                        .widgets(left)).fillParent());

            Column columnRight, columnLessRight;

            builder.widget(
                (columnRight = new Column())
                    .setAlignment(MainAxisAlignment.CENTER, CrossAxisAlignment.END)
                    .widgets(right)
                    .setPosProvider((screenSize, window, parent) -> {
                        return new Pos2d(screenSize.width - columnRight.getSize().width - 10, 0);
                    }));

            builder.widget(
                (columnLessRight = new Column())
                    .setAlignment(MainAxisAlignment.CENTER, CrossAxisAlignment.END)
                    .widgets(lessRight)
                    .setPosProvider((screenSize, window, parent) -> {
                        return new Pos2d(screenSize.width - columnRight.getSize().width - columnLessRight.getSize().width - 20, 0);
                    }));
        }

        public void buildMoveMode() {
            if (!isClient()) return;

            Widget[] right, lessRight;

            if (Minecraft.getMinecraft().gameSettings.guiScale <= 2) {
                right = new Widget[]{
                    makeHeader(StatCollector.translateToLocal("mm.transform.header.copy_a")),
                    padding(2, 2),
                    makeCoordinateEditor(buildContext.getPlayer(), Coord.CopyA, CoordComponent.X),
                    padding(2, 2),
                    makeCoordinateEditor(buildContext.getPlayer(), Coord.CopyA, CoordComponent.Y),
                    padding(2, 2),
                    makeCoordinateEditor(buildContext.getPlayer(), Coord.CopyA, CoordComponent.Z),
                    padding(10, 2),

                    makeHeader(StatCollector.translateToLocal("mm.transform.header.copy_b")),
                    padding(2, 2),
                    makeCoordinateEditor(buildContext.getPlayer(), Coord.CopyB, CoordComponent.X),
                    padding(2, 2),
                    makeCoordinateEditor(buildContext.getPlayer(), Coord.CopyB, CoordComponent.Y),
                    padding(2, 2),
                    makeCoordinateEditor(buildContext.getPlayer(), Coord.CopyB, CoordComponent.Z),
                    padding(10, 2),

                    makeHeader(StatCollector.translateToLocal("mm.transform.header.copy")),
                    padding(2, 2),
                    makeCoordinateEditor(buildContext.getPlayer(), Coord.Copy, CoordComponent.X),
                    padding(2, 2),
                    makeCoordinateEditor(buildContext.getPlayer(), Coord.Copy, CoordComponent.Y),
                    padding(2, 2),
                    makeCoordinateEditor(buildContext.getPlayer(), Coord.Copy, CoordComponent.Z),
                    padding(10, 2),

                    new Row()
                        .widget(new VanillaButtonWidget().setDisplayString(StatCollector.translateToLocal("mm.transform.button.swap"))
                        .setOnClick((t, u) -> { Messages.SwapRegion.sendToServer(); })
                        .setSynced(false, false)
                        .setSize(130, 18)),
                    padding(10, 2),

                    makeHeader(StatCollector.translateToLocal("mm.transform.header.paste")),
                    padding(2, 2),
                    makeCoordinateEditor(buildContext.getPlayer(), Coord.Paste, CoordComponent.X),
                    padding(2, 2),
                    makeCoordinateEditor(buildContext.getPlayer(), Coord.Paste, CoordComponent.Y),
                    padding(10, 2),
                    makeCoordinateEditor(buildContext.getPlayer(), Coord.Paste, CoordComponent.Z),
                };

                lessRight = new Widget[0];
            } else {
                right = new Widget[]{
                    makeHeader(StatCollector.translateToLocal("mm.transform.header.copy")),
                    padding(2, 2),
                    makeCoordinateEditor(buildContext.getPlayer(), Coord.Copy, CoordComponent.X),
                    padding(2, 2),
                    makeCoordinateEditor(buildContext.getPlayer(), Coord.Copy, CoordComponent.Y),
                    padding(2, 2),
                    makeCoordinateEditor(buildContext.getPlayer(), Coord.Copy, CoordComponent.Z),
                    padding(10, 2),

                    new Row()
                        .widget(new VanillaButtonWidget().setDisplayString(StatCollector.translateToLocal("mm.transform.button.swap"))
                        .setOnClick((t, u) -> { Messages.SwapRegion.sendToServer(); })
                        .setSynced(false, false)
                        .setSize(130, 18)),
                    padding(10, 2),

                    makeHeader(StatCollector.translateToLocal("mm.transform.header.paste")),
                    padding(2, 2),
                    makeCoordinateEditor(buildContext.getPlayer(), Coord.Paste, CoordComponent.X),
                    padding(2, 2),
                    makeCoordinateEditor(buildContext.getPlayer(), Coord.Paste, CoordComponent.Y),
                    padding(10, 2),
                    makeCoordinateEditor(buildContext.getPlayer(), Coord.Paste, CoordComponent.Z),
                };

                lessRight = new Widget[]{
                    makeHeader(StatCollector.translateToLocal("mm.transform.header.copy_a")),
                    padding(2, 2),
                    makeCoordinateEditor(buildContext.getPlayer(), Coord.CopyA, CoordComponent.X),
                    padding(2, 2),
                    makeCoordinateEditor(buildContext.getPlayer(), Coord.CopyA, CoordComponent.Y),
                    padding(2, 2),
                    makeCoordinateEditor(buildContext.getPlayer(), Coord.CopyA, CoordComponent.Z),
                    padding(2, 2),

                    makeHeader(StatCollector.translateToLocal("mm.transform.header.copy_b")),
                    padding(2, 2),
                    makeCoordinateEditor(buildContext.getPlayer(), Coord.CopyB, CoordComponent.X),
                    padding(2, 2),
                    makeCoordinateEditor(buildContext.getPlayer(), Coord.CopyB, CoordComponent.Y),
                    padding(2, 2),
                    makeCoordinateEditor(buildContext.getPlayer(), Coord.CopyB, CoordComponent.Z)
                };
            }

            Column columnRight, columnLessRight;

            builder.widget(
                (columnRight = new Column())
                    .setAlignment(MainAxisAlignment.CENTER, CrossAxisAlignment.END)
                    .widgets(right)
                    .setPosProvider((screenSize, window, parent) -> {
                        return new Pos2d(screenSize.width - columnRight.getSize().width - 10, 0);
                    }));

            builder.widget(
                (columnLessRight = new Column())
                    .setAlignment(MainAxisAlignment.CENTER, CrossAxisAlignment.END)
                    .widgets(lessRight)
                    .setPosProvider((screenSize, window, parent) -> {
                        return new Pos2d(screenSize.width - columnRight.getSize().width - columnLessRight.getSize().width - 20, 0);
                    }));
        }

        public void buildExchangeMode() {
            buildCubeShape();
        }

        public void buildCableMode() {
            buildLineShape();
        }

        public void buildGeomMode() {
            MMState state = getState(getStack());

            switch (state.config.shape) {
                case CUBE -> buildCubeShape();
                case SPHERE -> buildCubeShape();
                case LINE -> buildCubeShape();
                case PLANE, TRIANGLE, TETRAHEDRON -> buildCubeShape();
                case CYLINDER, CONE, PYRAMID, TORUS, POLYGON_TUBE -> buildCylinderShape();
            }
        }

        public void buildCubeShape() {
            if (!isClient()) return;

            ArrayList<Widget> widgets = new ArrayList<>();
            MMState state = getState(getStack());

            if (state.config.coordA != null && state.config.coordB != null) {
                Collections.addAll(widgets,
                    makeHeader(StatCollector.translateToLocal("mm.transform.header.coord_a")),
                    padding(2, 2),
                    makeCoordinateEditor(buildContext.getPlayer(), Coord.CopyA, CoordComponent.X),
                    padding(2, 2),
                    makeCoordinateEditor(buildContext.getPlayer(), Coord.CopyA, CoordComponent.Y),
                    padding(2, 2),
                    makeCoordinateEditor(buildContext.getPlayer(), Coord.CopyA, CoordComponent.Z),
                    padding(10, 2),

                    makeHeader(StatCollector.translateToLocal("mm.transform.header.coord_b")),
                    padding(2, 2),
                    makeCoordinateEditor(buildContext.getPlayer(), Coord.CopyB, CoordComponent.X),
                    padding(2, 2),
                    makeCoordinateEditor(buildContext.getPlayer(), Coord.CopyB, CoordComponent.Y),
                    padding(2, 2),
                    makeCoordinateEditor(buildContext.getPlayer(), Coord.CopyB, CoordComponent.Z),
                    padding(10, 2));
            }

            if (state.config.placeMode == PlaceMode.GEOMETRY && state.config.shape.requiresC() && !state.config.shape.isAxial() && state.config.coordC != null) {
                Collections.addAll(widgets,
                    makeHeader(StatCollector.translateToLocal("mm.transform.header.coord_c")),
                    padding(2, 2),
                    makeCoordinateEditor(buildContext.getPlayer(), Coord.Paste, CoordComponent.X),
                    padding(2, 2),
                    makeCoordinateEditor(buildContext.getPlayer(), Coord.Paste, CoordComponent.Y),
                    padding(2, 2),
                    makeCoordinateEditor(buildContext.getPlayer(), Coord.Paste, CoordComponent.Z),
                    padding(10, 2));
            }

            if (state.config.placeMode == PlaceMode.GEOMETRY && state.config.shape.requiresD() && state.config.coordD != null) {
                Collections.addAll(widgets,
                    makeHeader(StatCollector.translateToLocal("mm.transform.header.coord_d")),
                    padding(2, 2),
                    makeCoordinateEditor(buildContext.getPlayer(), Coord.PointD, CoordComponent.X),
                    padding(2, 2),
                    makeCoordinateEditor(buildContext.getPlayer(), Coord.PointD, CoordComponent.Y),
                    padding(2, 2),
                    makeCoordinateEditor(buildContext.getPlayer(), Coord.PointD, CoordComponent.Z),
                    padding(10, 2));
            }

            Collections.addAll(widgets,
                makeHeader(StatCollector.translateToLocal("mm.transform.header.move")),
                padding(2, 2),
                makeCoordinateEditor(buildContext.getPlayer(), Coord.Copy, CoordComponent.X),
                padding(2, 2),
                makeCoordinateEditor(buildContext.getPlayer(), Coord.Copy, CoordComponent.Y),
                padding(2, 2),
                makeCoordinateEditor(buildContext.getPlayer(), Coord.Copy, CoordComponent.Z),
                padding(10, 2));

            Column column = new Column()
                .setAlignment(MainAxisAlignment.CENTER, CrossAxisAlignment.END)
                .widgets(widgets);
            column.setPosProvider((screenSize, window, parent) -> {
                return new Pos2d(screenSize.width - column.getSize().width - 10, 0);
            });

            builder.widget(column);
        }

        public void buildLineShape() {
            if (!isClient()) return;

            ArrayList<Widget> widgets = new ArrayList<>();
            MMState state = getState(getStack());

            if (state.config.coordA != null && state.config.coordB != null && state.config.cableCorners == null) {
                CoordComponent component;

                Location coordA = state.config.coordA;
                Vector3i vecB = MMState.pinToAxes(
                    coordA.toVec(), state.config.coordB.toVec());

                if (vecB.x != coordA.x) component = CoordComponent.X;
                else if (vecB.y != coordA.y) component = CoordComponent.Y;
                else component = CoordComponent.Z;

                // Ensure coordB
                state.config.coordB = new Location(buildContext.getPlayer().worldObj, vecB);
                ItemMatterManipulator.setState(getStack(), state);
                Messages.SetB.sendToServer(vecB);

                Collections.addAll(widgets,
                    makeHeader(StatCollector.translateToLocal("mm.transform.header.coord_a")),
                    makeCoordinateEditor(buildContext.getPlayer(), Coord.CopyA, component),
                    padding(10, 2),

                    makeHeader(StatCollector.translateToLocal("mm.transform.header.coord_b")),
                    makeCoordinateEditor(buildContext.getPlayer(), Coord.CopyB, component),
                    padding(10, 2));
            }

            Collections.addAll(widgets,
                makeHeader(StatCollector.translateToLocal("mm.transform.header.move")),
                padding(2, 2),
                makeCoordinateEditor(buildContext.getPlayer(), Coord.Copy, CoordComponent.X),
                padding(2, 2),
                makeCoordinateEditor(buildContext.getPlayer(), Coord.Copy, CoordComponent.Y),
                padding(2, 2),
                makeCoordinateEditor(buildContext.getPlayer(), Coord.Copy, CoordComponent.Z),
                padding(10, 2));

            Column column = new Column()
                .setAlignment(MainAxisAlignment.CENTER, CrossAxisAlignment.END)
                .widgets(widgets);
            column.setPosProvider((screenSize, window, parent) -> {
                return new Pos2d(screenSize.width - column.getSize().width - 10, 0);
            });

            builder.widget(column);
        }

        public void buildCylinderShape() {
            if (!isClient()) return;

            ArrayList<Widget> widgets = new ArrayList<>();
            MMState state = getState(getStack());

            if (state.config.coordA != null && state.config.coordB != null) {
                Location coordA = state.config.coordA;
                Vector3i vecB = MMState.pinToPlanes(
                    coordA.toVec(), state.config.coordB.toVec());

                SortedSet<CoordComponent> bComponentsSet = new TreeSet<>();
                bComponentsSet.add(CoordComponent.X);
                bComponentsSet.add(CoordComponent.Y);
                bComponentsSet.add(CoordComponent.Z);

                CoordComponent cComponent;

                if (vecB.x == coordA.x) {
                    bComponentsSet.remove(CoordComponent.X);
                    cComponent = CoordComponent.X;
                } else if (vecB.y == coordA.y) {
                    bComponentsSet.remove(CoordComponent.Y);
                    cComponent = CoordComponent.Y;
                } else {
                    bComponentsSet.remove(CoordComponent.Z);
                    cComponent = CoordComponent.Z;
                }

                CoordComponent[] bComponents = bComponentsSet.toArray(new CoordComponent[2]);

                Vector3i abDist = coordA.toVec().sub(vecB).absolute();
                boolean isValid = bComponents[0].get(abDist) >= 1 && bComponents[1].get(abDist) >= 1;

                if (isValid) {
                    Vector3i vecC;

                    if (state.config.coordC == null) {
                        vecC = coordA.toVec();
                        cComponent.set(vecC, cComponent.get(state.config.coordB.toVec()));
                    } else {
                        vecC = MMState.pinToLine(coordA.toVec(), vecB, state.config.coordC.toVec());
                    }

                    // Ensure coords
                    state.config.coordB = new Location(buildContext.getPlayer().worldObj, vecB);
                    state.config.coordC = new Location(buildContext.getPlayer().worldObj, vecC);
                    ItemMatterManipulator.setState(getStack(), state);
                    Messages.SetB.sendToServer(vecB);
                    Messages.SetC.sendToServer(vecC);

                    Collections.addAll(widgets,
                        makeHeader(StatCollector.translateToLocal("mm.transform.header.coord_a")),
                        padding(2, 2),
                        makeCoordinateEditor(buildContext.getPlayer(), Coord.CopyA, CoordComponent.X),
                        padding(2, 2),
                        makeCoordinateEditor(buildContext.getPlayer(), Coord.CopyA, CoordComponent.Y),
                        padding(2, 2),
                        makeCoordinateEditor(buildContext.getPlayer(), Coord.CopyA, CoordComponent.Z),
                        padding(10, 2),

                        makeHeader(StatCollector.translateToLocal("mm.transform.header.coord_b")),
                        padding(2, 2),
                        makeCoordinateEditor(buildContext.getPlayer(), Coord.CopyB, bComponents[0]),
                        padding(2, 2),
                        makeCoordinateEditor(buildContext.getPlayer(), Coord.CopyB, bComponents[1]),
                        padding(10, 2),

                        makeHeader(StatCollector.translateToLocal("mm.transform.header.coord_c")),
                        padding(2, 2),
                        makeCoordinateEditor(buildContext.getPlayer(), Coord.Paste, cComponent),
                        padding(10, 2));
                }

            }

            Collections.addAll(widgets,
                makeHeader(StatCollector.translateToLocal("mm.transform.header.move")),
                padding(2, 2),
                makeCoordinateEditor(buildContext.getPlayer(), Coord.Copy, CoordComponent.X),
                padding(2, 2),
                makeCoordinateEditor(buildContext.getPlayer(), Coord.Copy, CoordComponent.Y),
                padding(2, 2),
                makeCoordinateEditor(buildContext.getPlayer(), Coord.Copy, CoordComponent.Z),
                padding(10, 2));

            Collections.addAll(widgets, makeShapeInputs());

            Column column = new Column()
                .setAlignment(MainAxisAlignment.CENTER, CrossAxisAlignment.END)
                .widgets(widgets);
            column.setPosProvider((screenSize, window, parent) -> {
                return new Pos2d(screenSize.width - column.getSize().width - 10, 0);
            });

            builder.widget(column);
        }

        private static boolean isClient() {
            return NetworkUtils.isClient();
        }

        private ItemStack getStack() {
            return buildContext.getPlayer().getHeldItem();
        }

        public void open() {
            GuiScreen screen = new TransparentModularGui(
                new ModularUIContainer(new ModularUIContext(buildContext, null, true), builder.build()));
            FMLCommonHandler.instance().showGuiScreen(screen);
        }
    }
    // spotless:on

    // #endregion
    public class EventHandler {

        /**
         * This is used to prevent the client's held manipulator from wiggling around each time power is drawn.
         */
        @SubscribeEvent
        @SideOnly(Side.CLIENT)
        public void stopClientClearUsing(PlayerTickEvent event) {
            // spotless:off
            boolean isHandValid = event.player.getItemInUse() != null && event.player.getItemInUse().getItem() == ItemMatterManipulator.this;
            boolean isCurrentItemValid = event.player.inventory.getCurrentItem() != null && event.player.inventory.getCurrentItem().getItem() == ItemMatterManipulator.this;
            // spotless:on

            if (isHandValid && isCurrentItemValid) {
                NBTTagCompound inInventory = event.player.inventory.getCurrentItem()
                    .getTagCompound();
                NBTTagCompound using = (NBTTagCompound) event.player.getItemInUse()
                    .getTagCompound()
                    .copy();

                // we don't want to stop using the item if only the charge changes
                using.setDouble("charge", inInventory.getDouble("charge"));

                if (inInventory.equals(using)) {
                    event.player.setItemInUse(event.player.inventory.getCurrentItem(), event.player.getItemInUseCount());
                }
            }
        }

        /**
         * Used for detecting middle mouse button clicks.
         */
        @SubscribeEvent
        @SideOnly(Side.CLIENT)
        public void onMouseEvent(MouseEvent event) {
            final EntityPlayer player = Minecraft.getMinecraft().thePlayer;

            if (player == null || player.isDead) { return; }

            final ItemStack heldItem = player.getHeldItem();
            if (heldItem == null) { return; }

            if (event.button == 2 /* MMB */ && event.buttonstate && heldItem.getItem() == ItemMatterManipulator.this) {
                event.setCanceled(true);

                // call onMMBPressed on the client and the server
                MMState state = getState(heldItem);
                onMMBPressed(player, heldItem, state);
                setState(heldItem, state);

                Messages.MMBPressed.sendToServer();
            }

            if (
                event.button == 0 /* LMB */ && event.buttonstate &&
                    heldItem.getItem() == ItemMatterManipulator.this &&
                    Minecraft.getMinecraft().currentScreen == null
            ) {
                MMState state = getState(heldItem);

                if (!canAddCableCorner(state)) return;

                // don't attack or break blocks, especially important in creative mode
                event.setCanceled(true);

                Vector3i corner = new Vector3i(MMUtils.getLookingAtLocation(player)).add(state.config.coordBOffset);

                if (addCableCorner(state, corner)) {
                    setState(heldItem, state);

                    Messages.AddCableCorner.sendToServer(corner);
                }
            }
        }

        @SubscribeEvent
        public void onPlayerUpdate(TickEvent.PlayerTickEvent event) {
            EntityPlayer player = event.player;
            ItemStack currentStack = player.inventory.getCurrentItem();

            FSMBuild build = SCHEDULED_BUILDS.get(player);
            if (build != null && !build.stack.equals(currentStack)) stopSchedulable(player);

            FSMMove move = SCHEDULED_MOVES.get(player);
            if (move != null && !move.stack.equals(currentStack)) stopSchedulable(player);
        }

        @SubscribeEvent
        public void onPlayerLogout(PlayerEvent.PlayerLoggedOutEvent event) {
            stopBuildable(event.player);
            stopSchedulable(event.player);
        }

        @SubscribeEvent
        public void onPlayerKilled(LivingDeathEvent event) {
            if (event.entity instanceof EntityPlayer player) {
                stopBuildable(player);
                stopSchedulable(player);
            }
        }
    }
}
