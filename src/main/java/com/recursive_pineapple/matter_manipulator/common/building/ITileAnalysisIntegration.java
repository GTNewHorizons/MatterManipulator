package com.recursive_pineapple.matter_manipulator.common.building;

import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.item.ItemStack;
import net.minecraft.util.IChatComponent;

import com.recursive_pineapple.matter_manipulator.common.building.BlockAnalyzer.IBlockApplyContext;
import com.recursive_pineapple.matter_manipulator.common.items.manipulator.Transform;

public interface ITileAnalysisIntegration {

    boolean apply(IBlockApplyContext ctx);

    boolean getRequiredItemsForExistingBlock(IBlockApplyContext context);

    boolean getRequiredItemsForNewBlock(IBlockApplyContext context);

    default boolean reserveForPlacement(IBlockApplyContext context) {
        return true;
    }

    default boolean finishPlacement(IBlockApplyContext context) {
        return true;
    }

    void getItemTag(ItemStack stack);

    void getItemDetailsChat(List<IChatComponent> details);

    void transform(Transform transform);

    ITileAnalysisIntegration clone();

    void migrate();

    default Block getPreviewBlock() {
        return null;
    }

    default int getPreviewMeta() {
        return 0;
    }
}
