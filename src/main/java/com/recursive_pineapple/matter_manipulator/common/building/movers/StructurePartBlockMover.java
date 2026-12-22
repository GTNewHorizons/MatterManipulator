package com.recursive_pineapple.matter_manipulator.common.building.movers;

import net.minecraft.world.World;

import com.gtnewhorizon.gtnhlib.util.data.ImmutableBlockMeta;
import com.recursive_pineapple.matter_manipulator.common.building.InteropConstants;

/**
 * Moving a formed structure like infernal furnace as is leaves it in a corrupted state
 * So it moves as the blocks it was built from.
 * TODO: keeping it formed requires a dedicated mover that moves the whole structure at once
 */
public class StructurePartBlockMover extends StandardBlockMover {

    public static final StructurePartBlockMover INSTANCE = new StructurePartBlockMover();

    @Override
    public boolean canMove(World world, int x, int y, int z) {
        return InteropConstants.movesAsParts(world.getBlock(x, y, z), world.getBlockMetadata(x, y, z));
    }

    @Override
    public StandardBlock snapshot(MoveApplyContext ctx, World world, int x, int y, int z) {
        ImmutableBlockMeta part = InteropConstants.getPart(world.getBlock(x, y, z), world.getBlockMetadata(x, y, z));

        return new StandardBlock(part.getBlock(), part.getBlockMeta(), null);
    }
}
