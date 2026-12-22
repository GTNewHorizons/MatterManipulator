package com.recursive_pineapple.matter_manipulator.common.building.movers.old;

import net.minecraft.world.World;

import com.recursive_pineapple.matter_manipulator.asm.Optional;
import com.recursive_pineapple.matter_manipulator.common.utils.Mods.Names;

public enum BlockMovers {

    @Optional(Names.FORGE_MULTIPART)
    FMP(FMPBlockMover.INSTANCE),
    @Optional(Names.GREG_TECH_NH)
    GT(GTBlockMover.INSTANCE),
    @Optional(Names.APPLIED_ENERGISTICS2)
    Wireless(WirelessBlockMover.INSTANCE),
    @Optional(Names.THAUMCRAFT)
    VisNode(VisNodeBlockMover.INSTANCE),
    @Optional(Names.THAUMCRAFT)
    ArcaneFurnace(ArcaneFurnaceBlockMover.INSTANCE),
    StructurePart(StructurePartBlockMover.INSTANCE),
    Standard(StandardBlockMover.INSTANCE);

    public final BlockMover<?> blockMover;

    BlockMovers(BlockMover<?> blockMover) {
        this.blockMover = blockMover;
    }

    public static BlockMover<?> getBlockMover(World world, int x, int y, int z) {
        for (BlockMovers blockMover : BlockMovers.values()) {
            if (blockMover.blockMover.canMove(world, x, y, z)) return blockMover.blockMover;
        }

        throw new IllegalStateException();
    }
}
