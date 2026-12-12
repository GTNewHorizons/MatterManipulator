package com.recursive_pineapple.matter_manipulator.mixin.mixins.late;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.recursive_pineapple.matter_manipulator.mixin.interfaces.CommonBaseMetaTileEntityExt;
import gregtech.api.metatileentity.CommonBaseMetaTileEntity;
import net.minecraft.nbt.NBTTagCompound;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(CommonBaseMetaTileEntity.class)
public abstract class MixinCommonBaseMetaTileEntity implements CommonBaseMetaTileEntityExt {

    @Unique
    private boolean mm$shouldKeepMTE;

    @Override
    public void mm$keepMTEOnLoad() {
        mm$shouldKeepMTE = true;
    }

    @Shadow(remap = false)
    protected abstract boolean hasValidMetaTileEntity();

    @WrapOperation(
        method = "loadMetaTileNBT",
        at = @At(
            value = "INVOKE",
            target = "Lgregtech/api/metatileentity/CommonBaseMetaTileEntity;createNewMetatileEntity(S)Z",
            remap = false
        ),
        remap = false
    )
    private boolean isCreatedMetaTileEntityValid(
        CommonBaseMetaTileEntity baseMTE,
        short mID,
        Operation<Boolean> createNewMTE,
        NBTTagCompound aNBT
    ) {
        if (mm$shouldKeepMTE) {
            mm$shouldKeepMTE = false;
            if (this.hasValidMetaTileEntity()) return true;
        }

        return createNewMTE.call(baseMTE, mID);
    }
}
