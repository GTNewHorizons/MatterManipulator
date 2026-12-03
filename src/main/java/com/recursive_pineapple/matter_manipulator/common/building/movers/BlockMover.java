package com.recursive_pineapple.matter_manipulator.common.building.movers;

import net.minecraft.world.World;

public interface BlockMover<State> {

    /**
     * Used to determine the valid block mover in {@link BlockMovers}
     */
    boolean canMove(World world, int x, int y, int z);

    State snapshot(MoveApplyContext ctx, World world, int x, int y, int z);

    void place(MoveApplyContext ctx, World world, int x, int y, int z, State state);

}
