package com.recursive_pineapple.matter_manipulator.common.building;

import java.util.Arrays;
import java.util.List;
import java.util.function.IntPredicate;

import net.minecraft.block.Block;
import net.minecraft.block.material.MaterialLiquid;
import net.minecraft.block.material.MaterialTransparent;
import net.minecraft.init.Blocks;
import net.minecraft.world.World;

import net.minecraftforge.common.util.ForgeDirection;
import net.minecraftforge.oredict.OreDictionary;

import gregtech.api.GregTechAPI;

import com.gtnewhorizon.gtnhlib.util.data.IMod;
import com.gtnewhorizon.gtnhlib.util.data.LazyBlock;
import com.recursive_pineapple.matter_manipulator.asm.Optional;
import com.recursive_pineapple.matter_manipulator.common.utils.LazyBlockSpec;
import com.recursive_pineapple.matter_manipulator.common.utils.MMValues;
import com.recursive_pineapple.matter_manipulator.common.utils.Mods;
import com.recursive_pineapple.matter_manipulator.common.utils.Mods.Names;

/**
 * Various constants or static methods used for interop.
 */
public class InteropConstants {

    private InteropConstants() {}

    public static final LazyBlock BRIGHT_AIR = new LazyBlock(Mods.GalacticraftCore, "tile.brightAir", OreDictionary.WILDCARD_VALUE);
    public static final LazyBlock ARCANE_LAMP_LIGHT = new LazyBlock(Mods.Thaumcraft, "blockAiry", 2);
    public static final LazyBlock WIRELESS_CONNECTOR = new LazyBlock(Mods.AppliedEnergistics2, "tile.BlockWirelessConnector");
    public static final LazyBlock WIRELESS_HUB = new LazyBlock(Mods.AppliedEnergistics2, "tile.BlockWirelessHub");
    public static final LazyBlockSpec AE_BLOCK_CABLE = LazyBlockSpec.ofBlock(Mods.AppliedEnergistics2, "tile.BlockCableBus", 0);
    public static final LazyBlock FMP_BLOCK = new LazyBlock(Mods.ForgeMultipart, "block");
    public static final LazyBlock OC_CABLE = new LazyBlock(Mods.OpenComputers, "cable");
    public static final LazyBlockSpec OC_TRANSPOSER = LazyBlockSpec.ofBlock(Mods.OpenComputers, "transposer", MMValues.W);
    public static final LazyBlockSpec OC_MICROCONTROLLER = LazyBlockSpec.ofBlock(Mods.OpenComputers, "microcontroller", MMValues.W);
    public static final LazyBlockSpec ENDER_STORAGE = LazyBlockSpec.ofBlock(Mods.EnderStorage, "enderChest", MMValues.W);

    public static boolean isWirelessConnector(Block block, int meta) {
        return WIRELESS_CONNECTOR.matches(block, meta) || WIRELESS_HUB.matches(block, meta);
    }

    public static boolean isAir(Block block, int meta) {
        if (block.getMaterial() instanceof MaterialTransparent) return true;

        return false;
    }

    public static boolean skipWhenCopying(Block block, int meta) {
        if (block.getMaterial() instanceof MaterialLiquid) return true;

        if (Mods.GregTech.isModLoaded() && isGTRenderer(block)) return true;
        if (BRIGHT_AIR.matches(block, meta)) return true;
        if (ARCANE_LAMP_LIGHT.matches(block, meta)) return true;

        return false;
    }

    public static boolean shouldDropItem(Block block, int meta) {
        if (Mods.GregTech.isModLoaded() && isGTRenderer(block)) return false;

        // Don't check for MaterialTransparent because it could include things like nitor
        if (BRIGHT_AIR.matches(block, meta)) return false;
        if (ARCANE_LAMP_LIGHT.matches(block, meta)) return false;

        return true;
    }

    private enum Support {
        FACING,
        OPPOSITE,
        // only has to be moved after neighbours
        UNKNOWN
    }

    private static final class AttachedBlock {

        final LazyBlock block;
        final IntPredicate meta;
        final Support support;

        AttachedBlock(IMod mod, String blockName, IntPredicate meta, Support support) {
            this.block = new LazyBlock(mod, blockName, MMValues.W);
            this.meta = meta;
            this.support = support;
        }

        boolean matches(Block block, int meta) {
            return this.block.isPresent() && this.block.matches(block, MMValues.W) && this.meta.test(meta);
        }
    }

    /**
     * Blocks that pop off without the block they hang on
     */
    private static final List<AttachedBlock> ATTACHED_BLOCKS = Arrays.asList(
        // vis relay
        new AttachedBlock(Mods.Thaumcraft, "blockMetalDevice", meta -> meta == 14, Support.OPPOSITE),
        // crystal clusters
        new AttachedBlock(Mods.Thaumcraft, "blockCrystal", meta -> meta <= 6, Support.OPPOSITE),
        // arcane lamp, lamp of growth
        new AttachedBlock(Mods.Thaumcraft, "blockMetalDevice", meta -> meta == 7 || meta == 8, Support.FACING),
        // thaumatorium
        new AttachedBlock(Mods.Thaumcraft, "blockMetalDevice", meta -> meta == 10 || meta == 11, Support.UNKNOWN),
        // mnemonic matrix
        new AttachedBlock(Mods.Thaumcraft, "blockMetalDevice", meta -> meta == 12, Support.UNKNOWN),
        // arcane bore
        new AttachedBlock(Mods.Thaumcraft, "blockWoodenDevice", meta -> meta == 5, Support.UNKNOWN),
        // mirrors
        new AttachedBlock(Mods.Thaumcraft, "blockMirror", meta -> true, Support.UNKNOWN),

        new AttachedBlock(Mods.OpenComputers, "keyboard", meta -> true, Support.UNKNOWN)
    );

    public static boolean isAttachedBlock(Block block, int meta) {
        for (AttachedBlock attached : ATTACHED_BLOCKS) {
            if (attached.matches(block, meta)) return true;
        }

        return false;
    }

    public static boolean needsSupport(ImmutableBlockSpec spec) {
        return getSupportSide(spec) != ForgeDirection.UNKNOWN;
    }

    public static boolean hasSupport(World world, ImmutableBlockSpec spec, int x, int y, int z) {
        ForgeDirection side = getSupportSide(spec);

        return side == ForgeDirection.UNKNOWN || !world.isAirBlock(x + side.offsetX, y + side.offsetY, z + side.offsetZ);
    }

    private static ForgeDirection getSupportSide(ImmutableBlockSpec spec) {
        for (AttachedBlock attached : ATTACHED_BLOCKS) {
            if (!attached.matches(spec.getBlock(), spec.getBlockMeta())) continue;

            return switch (attached.support) {
                case FACING -> getFacing(spec);
                case OPPOSITE -> getFacing(spec).getOpposite();
                case UNKNOWN -> ForgeDirection.UNKNOWN;
            };
        }

        return ForgeDirection.UNKNOWN;
    }

    private static ForgeDirection getFacing(ImmutableBlockSpec spec) {
        String facing = spec.getProperty(CopyableProperty.FACING);

        try {
            return facing == null ? ForgeDirection.UNKNOWN : ForgeDirection.valueOf(facing.toUpperCase());
        } catch (IllegalArgumentException e) {
            return ForgeDirection.UNKNOWN;
        }
    }

    @Optional(Names.GREG_TECH_NH)
    private static boolean isGTRenderer(Block block) {
        return GregTechAPI.isGTRenderer(block);
    }

    public static boolean isFree(Block block, int metadata) {
        if (block == Blocks.air) return true;

        if (FMP_BLOCK.matches(block, metadata)) return true;
        if (AE_BLOCK_CABLE.matches(block, metadata)) return true;

        return false;
    }
}
