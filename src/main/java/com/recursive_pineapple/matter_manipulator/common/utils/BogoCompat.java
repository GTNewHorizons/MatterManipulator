package com.recursive_pineapple.matter_manipulator.common.utils;

import net.minecraft.client.Minecraft;
import net.minecraft.client.settings.GameSettings;
import net.minecraft.item.ItemStack;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

import com.cleanroommc.bogosorter.api.BeforeSortEvent;
import com.recursive_pineapple.matter_manipulator.common.items.manipulator.ItemMatterManipulator;

public class BogoCompat {

    public static final int MOUSE_LEFT = -100;
    public static final int MOUSE_RIGHT = -99;
    public static final int KEY_NONE = 0;

    public static boolean shouldCancelSort(
        boolean isFromKeybind,
        boolean isInGui,
        int sortKeyCode,
        int pickBlockKeyCode,
        int attackKeyCode,
        boolean canAddCableCorner
    ) {
        if (!isFromKeybind || sortKeyCode == KEY_NONE) return false;
        if (isInGui) {
            return pickBlockKeyCode != KEY_NONE &&
                pickBlockKeyCode != MOUSE_LEFT &&
                pickBlockKeyCode != MOUSE_RIGHT &&
                sortKeyCode == pickBlockKeyCode;
        }
        if (pickBlockKeyCode != KEY_NONE && sortKeyCode == pickBlockKeyCode) return true;
        return canAddCableCorner && attackKeyCode != KEY_NONE && sortKeyCode == attackKeyCode;
    }

    @SubscribeEvent
    @SideOnly(Side.CLIENT)
    public void onBeforeSortInGui(final BeforeSortEvent event) {
        // Cancel Bogo inventory sort if MM is picked-up/held and the sort key overlaps an MM action.
        if (!event.isFromKeybind()) return;

        final boolean isInGui = event.isInGui();
        final ItemStack item = isInGui ? event.getPlayer().inventory.getItemStack() : event.getPlayer().getHeldItem();
        if (item == null || !(item.getItem() instanceof ItemMatterManipulator)) return;

        final GameSettings gameSettings = Minecraft.getMinecraft().gameSettings;
        final int pickBlockKeyCode = gameSettings.keyBindPickBlock.getKeyCode();
        final int attackKeyCode = gameSettings.keyBindAttack.getKeyCode();
        final int sortKeyCode = event.getSortKeyCode();
        final boolean canAddCableCorner = !isInGui &&
            attackKeyCode != KEY_NONE &&
            sortKeyCode == attackKeyCode &&
            ItemMatterManipulator.canAddCableCorner(ItemMatterManipulator.getState(item));

        if (shouldCancelSort(true, isInGui, sortKeyCode, pickBlockKeyCode, attackKeyCode, canAddCableCorner)) {
            event.setCanceled(true);
        }
    }
}
