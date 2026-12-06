package com.recursive_pineapple.matter_manipulator.common.building;

import net.minecraft.block.Block;
import net.minecraft.block.material.MaterialLiquid;
import net.minecraft.block.material.MaterialTransparent;
import net.minecraft.init.Blocks;
import net.minecraft.tileentity.TileEntity;

import net.minecraftforge.oredict.OreDictionary;

import gregtech.api.GregTechAPI;

import com.gtnewhorizon.gtnhlib.util.data.LazyBlock;
import com.recursive_pineapple.matter_manipulator.asm.Optional;
import com.recursive_pineapple.matter_manipulator.common.utils.LazyBlockSpec;
import com.recursive_pineapple.matter_manipulator.common.utils.MMValues;
import com.recursive_pineapple.matter_manipulator.common.utils.Mods;
import com.recursive_pineapple.matter_manipulator.common.utils.Mods.Names;

import thaumcraft.common.tiles.TileArcaneBore;
import thaumcraft.common.tiles.TileArcaneLamp;
import thaumcraft.common.tiles.TileArcaneLampGrowth;
import thaumcraft.common.tiles.TileBrainbox;
import thaumcraft.common.tiles.TileCrystal;
import thaumcraft.common.tiles.TileMirror;
import thaumcraft.common.tiles.TileMirrorEssentia;
import thaumcraft.common.tiles.TileThaumatorium;
import thaumcraft.common.tiles.TileThaumatoriumTop;
import thaumcraft.common.tiles.TileVisRelay;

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

    /**
     * Thaumcraft blocks that pop off without the block they hang on
     */
    @Optional(Names.THAUMCRAFT)
    public static boolean isThaumcraftAttached(TileEntity te) {
        return te instanceof TileVisRelay || te instanceof TileCrystal ||
            te instanceof TileArcaneLamp ||
            te instanceof TileArcaneLampGrowth ||
            te instanceof TileBrainbox ||
            te instanceof TileThaumatorium ||
            te instanceof TileThaumatoriumTop ||
            te instanceof TileArcaneBore ||
            te instanceof TileMirror ||
            te instanceof TileMirrorEssentia;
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
