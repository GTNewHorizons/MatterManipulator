package com.recursive_pineapple.matter_manipulator.common.compat.thaumcraft;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.recursive_pineapple.matter_manipulator.common.compat.IntrinsicProperty;

import thaumcraft.api.aspects.Aspect;
import thaumcraft.common.tiles.TileBanner;

/**
 * Color and aspect, kept in the item so survival needs the right banner
 */
public class BannerDesignProperty implements IntrinsicProperty {

    private static final int BANNER_META = 8;

    @Override
    public String getName() {
        return "banner";
    }

    @Override
    public boolean hasValue(ItemStack stack) {
        return stack.getItemDamage() == BANNER_META;
    }

    @Override
    public boolean hasValue(IBlockAccess world, int x, int y, int z) {
        return getValue(world, x, y, z) != null;
    }

    @Override
    public JsonElement getValue(ItemStack stack) {
        NBTTagCompound tag = stack.getTagCompound();

        if (tag == null) return null;

        return toJson(tag.hasKey("color") ? tag.getByte("color") : -1, tag.getString("aspect"));
    }

    @Override
    public JsonElement getValue(IBlockAccess world, int x, int y, int z) {
        if (!(world.getTileEntity(x, y, z) instanceof TileBanner banner)) return null;

        return toJson(banner.getColor(), banner.getAspect() == null ? "" : banner.getAspect().getTag());
    }

    @Override
    public void setValue(ItemStack stack, JsonElement value) {
        JsonObject obj = value.getAsJsonObject();

        if (stack.getTagCompound() == null) stack.setTagCompound(new NBTTagCompound());

        NBTTagCompound tag = stack.getTagCompound();

        // same tag as getDrops in thaum, survival looks the item up by its exact NBT
        if (obj.has("aspect")) tag.setString("aspect", obj.get("aspect").getAsString());
        tag.setByte("color", obj.has("color") ? obj.get("color").getAsByte() : -1);
    }

    @Override
    public void setValue(IBlockAccess world, int x, int y, int z, JsonElement value) {
        if (!(world.getTileEntity(x, y, z) instanceof TileBanner banner)) return;

        JsonObject obj = value.getAsJsonObject();

        banner.setColor(obj.has("color") ? obj.get("color").getAsByte() : -1);
        banner.setAspect(obj.has("aspect") ? Aspect.getAspect(obj.get("aspect").getAsString()) : null);
        banner.markDirty();

        if (world instanceof World w) w.markBlockForUpdate(x, y, z);
    }

    private static JsonObject toJson(int color, String aspect) {
        if (color < 0 && aspect.isEmpty()) return null;

        JsonObject obj = new JsonObject();

        if (color >= 0) obj.addProperty("color", color);
        if (!aspect.isEmpty()) obj.addProperty("aspect", aspect);

        return obj;
    }
}
