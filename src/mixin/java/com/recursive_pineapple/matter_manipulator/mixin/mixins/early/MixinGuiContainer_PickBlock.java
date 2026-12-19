package com.recursive_pineapple.matter_manipulator.mixin.mixins.early;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import org.lwjgl.input.Keyboard;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.gen.Invoker;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import codechicken.nei.NEIClientConfig;
import codechicken.nei.guihook.GuiContainerManager;

import com.recursive_pineapple.matter_manipulator.MMMod;
import com.recursive_pineapple.matter_manipulator.common.items.manipulator.ItemMatterManipulator;
import com.recursive_pineapple.matter_manipulator.common.items.manipulator.MMState;
import com.recursive_pineapple.matter_manipulator.common.networking.Messages;
import com.recursive_pineapple.matter_manipulator.common.utils.Mods;

@Mixin(GuiContainer.class)
public abstract class MixinGuiContainer_PickBlock {

    @Shadow
    private Slot theSlot;

    @Shadow
    private boolean field_146995_H;

    // Pick-block click on an item with the MM picked up switches to that block.
    @Inject(method = "mouseClicked(III)V", at = @At("HEAD"), cancellable = true)
    private void mm$onMouseClicked(int mouseX, int mouseY, int mouseButton, CallbackInfo ci) {
        final int pickBlockKeyCode = Minecraft.getMinecraft().gameSettings.keyBindPickBlock.getKeyCode();
        if (!ItemMatterManipulator.EventHandler.isGuiPickBlockMouseButton(mouseButton, pickBlockKeyCode)) {
            return;
        }

        EntityPlayer player = Minecraft.getMinecraft().thePlayer;
        if (player == null) {
            return;
        }

        ItemStack cursorStack = player.inventory.getItemStack();
        if (cursorStack == null || !(cursorStack.getItem() instanceof ItemMatterManipulator)) {
            return;
        }

        ci.cancel();
        this.field_146995_H = true;

        Slot hoveredSlot = null;
        try {
            hoveredSlot = mm$invokeGetSlotAtPosition(mouseX, mouseY);
        } catch (Exception e) {
            MMMod.LOG.error("Error while resolving hovered slot in GUI", e);
        }
        mm$handleGuiPickBlock(player, cursorStack, hoveredSlot);
    }

    // Pick-block key press on an item with the MM picked up switches to that block.
    @Inject(method = "keyTyped(CI)V", at = @At("HEAD"), cancellable = true)
    private void mm$onKeyTyped(char typedChar, int keyCode, CallbackInfo ci) {
        final int pickBlockKeyCode = Minecraft.getMinecraft().gameSettings.keyBindPickBlock.getKeyCode();
        if (!ItemMatterManipulator.EventHandler.isGuiPickBlockKey(keyCode, pickBlockKeyCode)) {
            return;
        }

        EntityPlayer player = Minecraft.getMinecraft().thePlayer;
        if (player == null) {
            return;
        }

        ItemStack cursorStack = player.inventory.getItemStack();
        if (cursorStack == null || !(cursorStack.getItem() instanceof ItemMatterManipulator)) {
            return;
        }

        ci.cancel();
        if (Keyboard.isRepeatEvent()) {
            return;
        }

        mm$handleGuiPickBlock(player, cursorStack, this.theSlot);
    }

    private void mm$handleGuiPickBlock(EntityPlayer player, ItemStack cursorStack, Slot hoveredSlot) {
        ItemStack hoveredStack = null;
        try {
            if (hoveredSlot != null) {
                hoveredStack = hoveredSlot.getStack();
            }

            // try NEI
            if (hoveredStack == null && Mods.NotEnoughItems.isModLoaded() && !NEIClientConfig.isHidden()) {
                hoveredStack = GuiContainerManager.getStackMouseOver((GuiContainer) (Object) this);
            }
        } catch (Exception e) {
            MMMod.LOG.error("Error while handling pick block in GUI", e);
        }
        final boolean isSneak = Keyboard.isKeyDown(Minecraft.getMinecraft().gameSettings.keyBindSneak.getKeyCode());
        // in creative, the cursor item stack is gone so we send the server the stack just so it can forward the notification
        final ItemStack creativeCursorCopy = player.capabilities.isCreativeMode ? cursorStack.copy() : null;

        // call onMMBPressed on the client and the server
        MMState state = ItemMatterManipulator.getState(cursorStack);
        ItemMatterManipulator.onMMBPressedInGUI(player, cursorStack, state, isSneak, hoveredStack);
        ItemMatterManipulator.setState(cursorStack, state);

        Messages.MMBPressedInGUI.sendToServer(
            new Messages.CursorItemStackData(hoveredStack, isSneak, creativeCursorCopy)
        );
    }

    @Invoker("getSlotAtPosition")
    protected abstract Slot mm$invokeGetSlotAtPosition(int x, int y);
}
