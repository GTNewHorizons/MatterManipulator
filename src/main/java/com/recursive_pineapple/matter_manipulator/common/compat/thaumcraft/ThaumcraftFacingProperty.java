package com.recursive_pineapple.matter_manipulator.common.compat.thaumcraft;

import static net.minecraftforge.common.util.ForgeDirection.UNKNOWN;

import java.util.Arrays;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.function.ObjIntConsumer;
import java.util.function.ToIntFunction;

import net.minecraft.block.Block;
import net.minecraft.init.Blocks;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;

import net.minecraftforge.common.util.ForgeDirection;

import com.recursive_pineapple.matter_manipulator.common.building.CopyableProperty;
import com.recursive_pineapple.matter_manipulator.common.compat.DirectionBlockProperty.AbstractDirectionBlockProperty;

import thaumcraft.common.tiles.TileAlembic;
import thaumcraft.common.tiles.TileArcaneBore;
import thaumcraft.common.tiles.TileArcaneBoreBase;
import thaumcraft.common.tiles.TileArcaneLamp;
import thaumcraft.common.tiles.TileArcaneLampFertility;
import thaumcraft.common.tiles.TileArcaneLampGrowth;
import thaumcraft.common.tiles.TileBellows;
import thaumcraft.common.tiles.TileBrainbox;
import thaumcraft.common.tiles.TileCentrifuge;
import thaumcraft.common.tiles.TileCrystal;
import thaumcraft.common.tiles.TileEssentiaCrystalizer;
import thaumcraft.common.tiles.TileEssentiaReservoir;
import thaumcraft.common.tiles.TileFluxScrubber;
import thaumcraft.common.tiles.TileJarFillable;
import thaumcraft.common.tiles.TileTube;
import thaumcraft.common.tiles.TileVisRelay;

/**
 * The side of a Thaumcraft block that keeps it in its TileEntity instead of the metadata
 */
public class ThaumcraftFacingProperty<T extends TileEntity> extends AbstractDirectionBlockProperty {

    public final Class<T> tileClass;
    private final Function<T, ForgeDirection> getter;
    private final BiConsumer<T, ForgeDirection> setter;

    private ThaumcraftFacingProperty(
        CopyableProperty name,
        Class<T> tileClass,
        Function<T, ForgeDirection> getter,
        BiConsumer<T, ForgeDirection> setter
    ) {
        super(name.toString());

        this.tileClass = tileClass;
        this.getter = getter;
        this.setter = setter;
    }

    public static List<ThaumcraftFacingProperty<?>> all() {
        return Arrays.asList(
            ofSideNum(TileVisRelay.class, t -> t.orientation, (t, side) -> t.orientation = (short) side),

            ofSideNum(TileCrystal.class, t -> t.orientation, (t, side) -> t.orientation = (short) side),
            ofSideNum(TileBellows.class, t -> t.orientation, ThaumcraftFacingProperty::setBellowsSide),
            ofSideNum(TileJarFillable.class, t -> t.facing, (t, side) -> t.facing = side),
            ofSideNum(TileAlembic.class, t -> t.facing, (t, side) -> t.facing = side),

            of(TileTube.class, t -> t.facing, (t, dir) -> t.facing = dir),
            of(TileEssentiaReservoir.class, t -> t.facing, (t, dir) -> t.facing = dir),
            of(TileFluxScrubber.class, t -> t.facing, (t, dir) -> t.facing = dir),
            of(TileEssentiaCrystalizer.class, t -> t.facing, (t, dir) -> t.facing = dir),
            of(TileCentrifuge.class, t -> t.facing, (t, dir) -> t.facing = dir),
            of(TileArcaneLamp.class, t -> t.facing, (t, dir) -> t.facing = dir),
            of(TileArcaneLampGrowth.class, t -> t.facing, (t, dir) -> t.facing = dir),
            of(TileArcaneLampFertility.class, t -> t.facing, (t, dir) -> t.facing = dir),
            of(TileBrainbox.class, t -> t.facing, (t, dir) -> t.facing = dir),

            of(TileArcaneBoreBase.class, t -> t.orientation, (t, dir) -> t.orientation = dir),
            of(TileArcaneBore.class, t -> t.baseOrientation, (t, dir) -> t.baseOrientation = dir),

            new ThaumcraftFacingProperty<>(
                CopyableProperty.FORWARD,
                TileArcaneBore.class,
                t -> t.orientation,
                (t, dir) -> t.setOrientation(dir, true)
            )
        );
    }

    private static <T extends TileEntity> ThaumcraftFacingProperty<T> of(
        Class<T> tileClass,
        Function<T, ForgeDirection> getter,
        BiConsumer<T, ForgeDirection> setter
    ) {
        return new ThaumcraftFacingProperty<>(CopyableProperty.FACING, tileClass, getter, setter);
    }

    private static <T extends TileEntity> ThaumcraftFacingProperty<T> ofSideNum(
        Class<T> tileClass,
        ToIntFunction<T> getter,
        ObjIntConsumer<T> setter
    ) {
        return of(
            tileClass,
            t -> ForgeDirection.getOrientation(getter.applyAsInt(t)),
            (t, dir) -> setter.accept(t, dir.ordinal())
        );
    }

    /**
     * From {@link thaumcraft.common.blocks.BlockWoodenDeviceItem#placeBlockAt}
     */
    private static void setBellowsSide(TileBellows bellows, int side) {
        ForgeDirection dir = ForgeDirection.getOrientation(side);
        bellows.orientation = (byte) dir.ordinal();

        int xx = bellows.xCoord + dir.offsetX;
        int yy = bellows.yCoord + dir.offsetY;
        int zz = bellows.zCoord + dir.offsetZ;
        Block block = bellows.getWorldObj().getBlock(xx, yy, zz);

        bellows.onVanillaFurnace = block == Blocks.furnace || block == Blocks.lit_furnace;

        bellows.getWorldObj()
            .notifyBlocksOfNeighborChange(bellows.xCoord, bellows.yCoord, bellows.zCoord, bellows.getBlockType());
    }

    @Override
    public ForgeDirection getValue(World world, int x, int y, int z) {
        TileEntity tile = world.getTileEntity(x, y, z);

        if (!tileClass.isInstance(tile)) return UNKNOWN;

        return getter.apply(tileClass.cast(tile));
    }

    @Override
    public void setValue(World world, int x, int y, int z, ForgeDirection dir) {
        if (dir == UNKNOWN) return;

        TileEntity tile = world.getTileEntity(x, y, z);

        if (!tileClass.isInstance(tile)) return;

        setter.accept(tileClass.cast(tile), dir);

        world.markBlockForUpdate(x, y, z);
    }
}
