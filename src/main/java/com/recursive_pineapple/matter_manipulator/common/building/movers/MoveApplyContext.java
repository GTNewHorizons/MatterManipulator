package com.recursive_pineapple.matter_manipulator.common.building.movers;

import java.util.Map;

import com.recursive_pineapple.matter_manipulator.common.building.BlockAnalyzer;

public interface MoveApplyContext extends BlockAnalyzer.IBlockApplyContext {

    Map<Object, Object> getMoverState();

    boolean isInSourceRegion(int x, int y, int z);

    boolean isPendingForMove(int x, int y, int z);
}
