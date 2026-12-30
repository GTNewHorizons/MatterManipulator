package com.recursive_pineapple.matter_manipulator.common.building;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Predicate;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.IChatComponent;
import net.minecraft.world.World;

import net.minecraftforge.common.util.ForgeDirection;

import com.gtnewhorizon.gtnhlib.chat.customcomponents.ChatComponentItemName;
import com.recursive_pineapple.matter_manipulator.common.building.BlockAnalyzer.IBlockApplyContext;
import com.recursive_pineapple.matter_manipulator.common.items.manipulator.Transform;

import codechicken.translocator.GTCompat;
import codechicken.translocator.TileItemTranslocator;
import codechicken.translocator.TileLiquidTranslocator;
import codechicken.translocator.TileTranslocator;
import codechicken.translocator.TileTranslocator.Attachment;
import codechicken.translocator.Translocator;

public class TranslocatorAnalysisResult implements ITileAnalysisIntegration {

    private static final String PUMP_RATE = "custom_fluid_rate";

    public NBTTagCompound data;
    public List<PortableItemStack> materials = new ArrayList<>();
    public boolean liquid;
    private transient boolean reserved;

    public static TranslocatorAnalysisResult analyze(TileEntity te) {
        if (!(te instanceof TileItemTranslocator) && !(te instanceof TileLiquidTranslocator)) return null;
        TileTranslocator tile = (TileTranslocator) te;
        TranslocatorAnalysisResult result = new TranslocatorAnalysisResult();
        result.liquid = tile instanceof TileLiquidTranslocator;
        result.data = new NBTTagCompound();
        for (int side = 0; side < 6; side++) {
            if (tile.attachments[side] == null) continue;
            result.data.setTag("atmt" + side, copyAttachmentSettings(tile.attachments[side].write(new NBTTagCompound())));
        }
        for (ItemStack stack : getDrops(tile))
            result.materials.add(PortableItemStack.withNBT(stack));
        return result;
    }

    static NBTTagCompound copyAttachmentSettings(NBTTagCompound source) {
        NBTTagCompound settings = new NBTTagCompound();
        for (String key : new String[] {
            "invert_redstone", "redstone", "fast", "regulate", "signal", "filters", PUMP_RATE
        }) {
            if (source.hasKey(key)) settings.setTag(key, source.getTag(key).copy());
        }
        return settings;
    }

    private TileTranslocator createTile(IBlockApplyContext ctx) {
        TileTranslocator tile = liquid ? new TileLiquidTranslocator() : new TileItemTranslocator();
        tile.setWorldObj(ctx.getWorld());
        tile.xCoord = ctx.getX();
        tile.yCoord = ctx.getY();
        tile.zCoord = ctx.getZ();
        for (int side = 0; side < 6; side++) {
            if (!data.hasKey("atmt" + side)) continue;
            tile.createAttachment(side);
            tile.attachments[side].read(copyAttachmentSettings(data.getCompoundTag("atmt" + side)));
        }
        return tile;
    }

    private static List<ItemStack> getDrops(TileTranslocator tile) {
        List<ItemStack> drops = new ArrayList<>();
        for (Attachment attachment : tile.attachments) {
            if (attachment != null) drops.addAll(attachment.getDrops());
        }
        return drops;
    }

    void installPumps(IBlockApplyContext ctx, TileLiquidTranslocator existing, TileLiquidTranslocator replacement) {
        updatePumps(ctx, existing, replacement.custom_fluid_rates, false);
    }

    private void updatePumps(IBlockApplyContext ctx, TileLiquidTranslocator existing, int[] desired, boolean planning) {
        int[] available = new int[6];
        boolean[] unchanged = new boolean[6];
        for (int side = 0; side < 6; side++) {
            int oldRate = existing == null || existing.attachments[side] == null ? 0 : existing.custom_fluid_rates[side];
            unchanged[side] = oldRate == desired[side];
            if (!unchanged[side]) available[side] = oldRate;
        }
        for (int side = 0; side < 6; side++) {
            int rate = desired[side];
            if (rate == 0 || unchanged[side] || reusePump(available, rate)) continue;
            ItemStack pump = getPump(rate);
            if (
                pump != null && (planning ? ctx.tryConsumeItems(pump) : ctx.tryReplaceItems(Collections.singletonList(pump), Collections.emptyList()))
            ) continue;

            desired[side] = 0;
            if (!planning) {
                ctx.warn(
                    pump == null ?
                        new ChatComponentTranslation("mm.info.warning.translocator_unknown_pump", rate) :
                        new ChatComponentTranslation("mm.info.warning.could_not_find_item", new ChatComponentItemName(pump))
                );
            }
        }
        for (int rate : available) {
            ItemStack pump = getPump(rate);
            if (pump != null) ctx.givePlayerItems(pump.copy());
        }
    }

    private static boolean reusePump(int[] available, int rate) {
        for (int i = 0; i < available.length; i++) {
            if (available[i] != rate) continue;
            available[i] = 0;
            return true;
        }
        return false;
    }

    static void collectPumpDrops(TileEntity tile, List<ItemStack> drops) {
        if (!(tile instanceof TileLiquidTranslocator liquid)) return;
        for (int side = 0; side < 6; side++) {
            if (liquid.attachments[side] == null) continue;
            ItemStack pump = getPump(liquid.custom_fluid_rates[side]);
            if (pump != null) drops.add(pump.copy());
        }
    }

    static ItemStack getPump(int rate) {
        if (rate == 0 || !Boolean.TRUE.equals(Translocator.isGT5uNHLoaded) || GTCompat.pumpCoverRates == null) return null;
        return GTCompat.getItem(rate);
    }

    private List<ItemStack> getRequiredItems() {
        List<ItemStack> items = new ArrayList<>();
        for (PortableItemStack material : materials)
            items.add(material.toStack());
        return items;
    }

    @Override
    public boolean apply(IBlockApplyContext ctx) {
        if (
            !(ctx.getTileEntity() instanceof TileTranslocator existing) ||
                liquid != (existing instanceof TileLiquidTranslocator)
        ) return false;
        if (!hasSupport(ctx.getWorld(), ctx.getX(), ctx.getY(), ctx.getZ())) {
            ctx.warn(new ChatComponentTranslation(supportWarning()));
            return false;
        }
        TileTranslocator replacement = createTile(ctx);
        if (!reserved && !ctx.tryReplaceItems(getRequiredItems(), getDrops(existing))) {
            ctx.missingComponents();
            return false;
        }
        if (liquid) installPumps(ctx, (TileLiquidTranslocator) existing, (TileLiquidTranslocator) replacement);
        ctx.getWorld().setTileEntity(ctx.getX(), ctx.getY(), ctx.getZ(), replacement);
        reserved = false;
        replacement.markDirty();
        ctx.getWorld().markBlockForUpdate(ctx.getX(), ctx.getY(), ctx.getZ());
        ctx.getWorld()
            .notifyBlocksOfNeighborChange(
                ctx.getX(),
                ctx.getY(),
                ctx.getZ(),
                ctx.getWorld().getBlock(ctx.getX(), ctx.getY(), ctx.getZ())
            );
        return true;
    }

    public boolean hasSupport(World world, int x, int y, int z) {
        return hasSupport(
            side -> world.blockExists(x + side.offsetX, y + side.offsetY, z + side.offsetZ) &&
                Translocator.blockTranslocator.canExistOnSide(world, x, y, z, side.ordinal(), liquid ? 1 : 0)
        );
    }

    String supportWarning() {
        return liquid ? "mm.info.warning.fluid_translocator_support" : "mm.info.warning.translocator_support";
    }

    boolean hasSupport(Predicate<ForgeDirection> supported) {
        for (ForgeDirection side : ForgeDirection.VALID_DIRECTIONS) {
            if (data.hasKey("atmt" + side.ordinal()) && !supported.test(side)) return false;
        }
        return true;
    }

    @Override
    public boolean getRequiredItemsForExistingBlock(IBlockApplyContext ctx) {
        if (
            !(ctx.getTileEntity() instanceof TileTranslocator existing) ||
                liquid != (existing instanceof TileLiquidTranslocator) ||
                !hasSupport(ctx.getWorld(), ctx.getX(), ctx.getY(), ctx.getZ()) ||
                !ctx.tryReplaceItems(getRequiredItems(), getDrops(existing))
        ) return false;
        if (liquid) updatePumps(ctx, (TileLiquidTranslocator) existing, getDesiredPumpRates(), true);
        return true;
    }

    @Override
    public boolean getRequiredItemsForNewBlock(IBlockApplyContext ctx) {
        if (!ctx.tryReplaceItems(getAdditionalItems(), Collections.emptyList())) return false;
        if (liquid) updatePumps(ctx, null, getDesiredPumpRates(), true);
        return true;
    }

    private int[] getDesiredPumpRates() {
        int[] rates = new int[6];
        for (int side = 0; side < 6; side++) {
            rates[side] = data.getCompoundTag("atmt" + side).getInteger(PUMP_RATE);
        }
        return rates;
    }

    private List<ItemStack> getAdditionalItems() {
        List<ItemStack> required = getRequiredItems();
        // The first drop is one base translocator, already charged by normal ItemBlock placement.
        if (!required.isEmpty()) required.remove(0);
        return required;
    }

    @Override
    public boolean reserveForPlacement(IBlockApplyContext ctx) {
        if (!ctx.tryReplaceItems(getAdditionalItems(), Collections.emptyList())) return false;
        reserved = true;
        return true;
    }

    @Override
    public boolean finishPlacement(IBlockApplyContext ctx) {
        if (!reserved) return true;
        reserved = false;
        if (ctx.getRealPlayer() == null || !ctx.getRealPlayer().capabilities.isCreativeMode) {
            ctx.givePlayerItems(getAdditionalItems().toArray(new ItemStack[0]));
        }
        return false;
    }

    @Override
    public void transform(Transform transform) {
        NBTTagCompound transformed = new NBTTagCompound();
        for (ForgeDirection side : ForgeDirection.VALID_DIRECTIONS) {
            String key = "atmt" + side.ordinal();
            if (data.hasKey(key)) transformed.setTag("atmt" + transform.apply(side).ordinal(), data.getTag(key).copy());
        }
        data = transformed;
    }

    @Override
    public TranslocatorAnalysisResult clone() {
        TranslocatorAnalysisResult copy = new TranslocatorAnalysisResult();
        copy.data = (NBTTagCompound) data.copy();
        copy.liquid = liquid;
        for (PortableItemStack material : materials)
            copy.materials.add(material.clone());
        return copy;
    }

    @Override
    public int hashCode() {
        return 31 * (31 * data.hashCode() + materials.hashCode()) + (liquid ? 1 : 0);
    }

    @Override
    public boolean equals(Object obj) {
        return obj instanceof TranslocatorAnalysisResult other && liquid == other.liquid && data.equals(other.data) && materials.equals(other.materials);
    }

    @Override
    public void getItemTag(ItemStack stack) {}

    @Override
    public void getItemDetailsChat(List<IChatComponent> details) {}

    @Override
    public void migrate() {}
}
