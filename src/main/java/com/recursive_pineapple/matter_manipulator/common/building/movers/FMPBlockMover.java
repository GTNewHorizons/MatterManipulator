package com.recursive_pineapple.matter_manipulator.common.building.movers;

import static com.recursive_pineapple.matter_manipulator.common.building.MultipartAnalysisResult.PartData;
import static com.recursive_pineapple.matter_manipulator.common.building.MultipartAnalysisResult.capturePart;
import static com.recursive_pineapple.matter_manipulator.common.building.MultipartAnalysisResult.getPartOrder;
import static com.recursive_pineapple.matter_manipulator.common.building.MultipartAnalysisResult.hasSupportBlock;
import static com.recursive_pineapple.matter_manipulator.common.building.MultipartAnalysisResult.syncTileToClient;

import java.util.Arrays;
import java.util.List;

import net.minecraft.item.ItemStack;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.world.World;

import com.recursive_pineapple.matter_manipulator.common.building.FMPPartTransforms;
import com.recursive_pineapple.matter_manipulator.common.building.PortableItemStack;
import com.recursive_pineapple.matter_manipulator.common.items.manipulator.Transform;

import codechicken.lib.vec.BlockCoord;
import codechicken.multipart.MultiPartRegistry;
import codechicken.multipart.TMultiPart;
import codechicken.multipart.TileMultipart;

public class FMPBlockMover implements BlockMover<FMPBlock> {

    public static final FMPBlockMover INSTANCE = new FMPBlockMover();

    @Override
    public boolean canMove(World world, int x, int y, int z) {
        return world.getTileEntity(x, y, z) instanceof TileMultipart;
    }

    @Override
    public FMPBlock snapshot(MoveApplyContext ctx, World world, int x, int y, int z) {
        TileMultipart te = (TileMultipart) world.getTileEntity(x, y, z);

        List<TMultiPart> partList = te.jPartList();
        PartData[] parts = new PartData[partList.size()];

        for (int i = 0; i < partList.size(); i++) {
            parts[i] = capturePart(partList.get(i));
        }

        FMPBlock fmpBlock = new FMPBlock(parts);

        if (ctx.getConfig().transform != null) {
            transform(ctx, ctx.getConfig().transform, fmpBlock);
        }

        return fmpBlock;
    }

    @Override
    public void place(MoveApplyContext ctx, World world, int x, int y, int z, FMPBlock fmpBlock) {
        BlockCoord coord = new BlockCoord(x, y, z);

        PartData[] sortedParts = fmpBlock.parts().clone();
        Arrays.sort(sortedParts, (a, b) -> Integer.compare(getPartOrder(a), getPartOrder(b)));

        for (PartData data : sortedParts) {
            if (data == null) continue;

            if (!hasSupportBlock(world, data, x, y, z)) {
                refundParts(ctx, data);
                ctx.warn(new ChatComponentTranslation("mm.info.warning.fmp.could_not_place_no_support", data.typeId));
                continue;
            }

            TMultiPart part = MultiPartRegistry.loadPart(data.typeId, data.nbt);
            if (part == null) {
                refundParts(ctx, data);
                ctx.error(new ChatComponentTranslation("mm.info.error.fmp.could_not_create_part", data.typeId));
                continue;
            }

            part.load(data.nbt);

            try {
                TileMultipart tile = TileMultipart.addPart(world, coord, part);
                if (tile == null) {
                    refundParts(ctx, data);
                    ctx.warn(new ChatComponentTranslation("mm.info.warning.fmp.could_not_place", data.typeId));
                }
            } catch (Exception e) {
                refundParts(ctx, data);
                ctx.error(new ChatComponentTranslation("mm.info.error.fmp.failed_to_place", data.typeId));
            }
        }

        syncTileToClient(world, x, y, z);
    }

    protected void transform(MoveApplyContext ctx, Transform transform, FMPBlock fmpBlock) {
        for (PartData data : fmpBlock.parts()) {
            if (data == null || data.nbt == null) continue;

            FMPPartTransforms.transformSide(data.nbt, transform);
            FMPPartTransforms.transformOrient(data.nbt, transform);
            FMPPartTransforms.transformMicroblockShape(data.typeId, data.nbt, transform);
            FMPPartTransforms.clearConnMap(data.nbt);
        }
    }

    private static void refundParts(MoveApplyContext ctx, PartData data) {
        for (PortableItemStack drop : data.drops) {
            ItemStack refund = drop.toStack();
            if (refund != null) {
                ctx.givePlayerItems(refund);
            }
        }
    }
}
