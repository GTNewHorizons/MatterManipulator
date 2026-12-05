package com.recursive_pineapple.matter_manipulator.mixin.mixins.late;

import appeng.api.util.DimensionalCoord;
import appeng.tile.networking.TileWirelessBase;
import com.recursive_pineapple.matter_manipulator.mixin.interfaces.TileWirelessBaseExt;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(TileWirelessBase.class)
public abstract class MixinTileWirelessBase implements TileWirelessBaseExt {

    @Shadow(remap = false)
    private DimensionalCoord location;

    @Override
    public void mm$resetLocation() {
        location = null;
    }
}
