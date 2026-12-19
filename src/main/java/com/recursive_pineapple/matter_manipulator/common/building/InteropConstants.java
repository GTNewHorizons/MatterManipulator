package com.recursive_pineapple.matter_manipulator.common.building;

import java.util.Arrays;
import java.util.List;
import java.util.function.IntPredicate;

import javax.annotation.Nullable;

import net.minecraft.block.Block;
import net.minecraft.block.material.MaterialLiquid;
import net.minecraft.block.material.MaterialTransparent;
import net.minecraft.init.Blocks;
import net.minecraft.item.Item;
import net.minecraft.world.World;

import net.minecraftforge.common.util.ForgeDirection;
import net.minecraftforge.oredict.OreDictionary;

import gregtech.api.GregTechAPI;

import com.gtnewhorizon.gtnhlib.util.data.BlockMeta;
import com.gtnewhorizon.gtnhlib.util.data.IMod;
import com.gtnewhorizon.gtnhlib.util.data.ImmutableBlockMeta;
import com.gtnewhorizon.gtnhlib.util.data.LazyBlock;
import com.recursive_pineapple.matter_manipulator.asm.Optional;
import com.recursive_pineapple.matter_manipulator.common.utils.LazyBlockSpec;
import com.recursive_pineapple.matter_manipulator.common.utils.MMUtils;
import com.recursive_pineapple.matter_manipulator.common.utils.MMValues;
import com.recursive_pineapple.matter_manipulator.common.utils.Mods;
import com.recursive_pineapple.matter_manipulator.common.utils.Mods.Names;

/**
 * Various constants or static methods used for interop.
 */
public class InteropConstants {

    private InteropConstants() {}

    public static final LazyBlock BRIGHT_AIR = new LazyBlock(Mods.GalacticraftCore, "tile.brightAir", OreDictionary.WILDCARD_VALUE);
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

        return false;
    }

    public static boolean shouldDropItem(Block block, int meta) {
        if (Mods.GregTech.isModLoaded() && isGTRenderer(block)) return false;

        // Don't check for MaterialTransparent because it could include things like nitor
        if (BRIGHT_AIR.matches(block, meta)) return false;

        return true;
    }

    private enum Support {
        FACING,
        OPPOSITE,
        // only has to be moved after neighbours
        UNKNOWN
    }

    private static class ModBlock {

        final LazyBlock block;
        final IntPredicate meta;

        ModBlock(IMod mod, String blockName, IntPredicate meta) {
            this.block = new LazyBlock(mod, blockName, MMValues.W);
            this.meta = meta;
        }

        boolean matches(Block block, int meta) {
            return this.block.isPresent() && this.block.matches(block, MMValues.W) && this.meta.test(meta);
        }
    }

    private static final class AttachedBlock extends ModBlock {

        final Support support;

        AttachedBlock(IMod mod, String blockName, IntPredicate meta, Support support) {
            super(mod, blockName, meta);
            this.support = support;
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
        new AttachedBlock(Mods.Thaumcraft, "blockMetalDevice", meta -> meta == 12, Support.FACING),
        // arcane bore
        new AttachedBlock(Mods.Thaumcraft, "blockWoodenDevice", meta -> meta == 5, Support.OPPOSITE),
        // mirrors
        new AttachedBlock(Mods.Thaumcraft, "blockMirror", meta -> true, Support.UNKNOWN),

        new AttachedBlock(Mods.OpenComputers, "keyboard", meta -> true, Support.UNKNOWN)
    );

    /**
     * Forming costs vis so we need to transform structure parts into their respective blocks
     */
    private static final List<ModBlock> FORMED_BLOCKS = Arrays.asList(
        // infusion altar pillar
        new ModBlock(Mods.Thaumcraft, "blockStoneDevice", meta -> meta == 3 || meta == 4),
        // thaumatorium
        new ModBlock(Mods.Thaumcraft, "blockMetalDevice", meta -> meta == 10 || meta == 11),
        // infernal furnace
        new ModBlock(Mods.Thaumcraft, "blockArcaneFurnace", meta -> true),
        // advanced alchemical furnace
        new ModBlock(Mods.Thaumcraft, "blockAlchemyFurnace", meta -> true)
    );

    /**
     * @return the block to copy instead of original, air if it nothing, null to copy it as it is
     */
    @Nullable
    public static ImmutableBlockMeta copyAs(Block block, int meta) {
        for (ModBlock formed : FORMED_BLOCKS) {
            if (!formed.matches(block, meta)) continue;

            Item drop = MMUtils.getItemDropped(block, meta);
            Block dropBlock = drop == null ? null : Block.getBlockFromItem(drop);

            if (dropBlock == null || dropBlock == Blocks.air) return new BlockMeta(Blocks.air, 0);

            return new BlockMeta(dropBlock, block.damageDropped(meta));
        }

        return null;
    }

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
