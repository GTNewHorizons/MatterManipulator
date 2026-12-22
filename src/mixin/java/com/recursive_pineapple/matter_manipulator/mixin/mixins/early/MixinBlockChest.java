package com.recursive_pineapple.matter_manipulator.mixin.mixins.early;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.recursive_pineapple.matter_manipulator.mixin.ChestNotificationDeferral;

import net.minecraft.block.BlockChest;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(BlockChest.class)
public abstract class MixinBlockChest {

    @WrapOperation(
        method = "func_149954_e",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/world/World;setBlockMetadataWithNotify(IIIII)Z"
        )
    )
    private boolean mm$deferNeighborNotification(
        World world,
        int x,
        int y,
        int z,
        int metadata,
        int flags,
        Operation<Boolean> setBlockMetadataWithNotify
    ) {
        if (!ChestNotificationDeferral.shouldDefer()) {
            return setBlockMetadataWithNotify.call(world, x, y, z, metadata, flags);
        }

        boolean changed = setBlockMetadataWithNotify.call(world, x, y, z, metadata, flags & ~1);
        if (changed && !world.isRemote && (flags & 1) != 0) {
            ChestNotificationDeferral.recordDeferred(x, y, z);
        }
        return changed;
    }
}
