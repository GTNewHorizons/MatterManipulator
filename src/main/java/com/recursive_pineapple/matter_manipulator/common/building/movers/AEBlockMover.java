package com.recursive_pineapple.matter_manipulator.common.building.movers;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.minecraft.block.Block;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.world.World;

import net.minecraftforge.common.util.ForgeDirection;

import appeng.api.networking.IGridHost;
import appeng.api.parts.IFacadeContainer;
import appeng.api.parts.IFacadePart;
import appeng.api.parts.IPart;
import appeng.api.parts.IPartHost;
import appeng.api.parts.PartItemStack;
import appeng.api.util.DimensionalCoord;
import appeng.items.parts.ItemFacade;
import appeng.me.cluster.implementations.CraftingCPUCluster;
import appeng.tile.AEBaseTile;
import appeng.tile.crafting.TileCraftingTile;
import appeng.tile.networking.TileWirelessBase;

import com.glodblock.github.common.item.ItemFluidPacket;
import com.gtnewhorizon.gtnhlib.chat.customcomponents.ChatComponentItemName;
import com.recursive_pineapple.matter_manipulator.common.building.PortableItemStack;
import com.recursive_pineapple.matter_manipulator.common.items.manipulator.Transform;
import com.recursive_pineapple.matter_manipulator.common.utils.BigFluidStack;
import com.recursive_pineapple.matter_manipulator.common.utils.MMUtils;
import com.recursive_pineapple.matter_manipulator.mixin.interfaces.TileWirelessBaseExt;

public class AEBlockMover implements BlockMover<AEBlock> {

    public static final AEBlockMover INSTANCE = new AEBlockMover();

    @Override
    public boolean canMove(World world, int x, int y, int z) {
        return world.getTileEntity(x, y, z) instanceof AEBaseTile;
    }

    @Override
    public AEBlock snapshot(MoveApplyContext ctx, World world, int x, int y, int z) {
        Block block = world.getBlock(x, y, z);
        int meta = world.getBlockMetadata(x, y, z);

        TileEntity te = world.getTileEntity(x, y, z);
        AEBaseTile tile = (AEBaseTile) te;

        if (tile instanceof TileCraftingTile tileCrafting && tileCrafting.getCluster() instanceof CraftingCPUCluster cpu) {
            // Preserve the crafting cluster
            for (Iterator<IGridHost> it = cpu.getTiles(); it.hasNext();) {
                IGridHost host = it.next();
                if (host instanceof TileCraftingTile core && core.isCoreBlock()) {
                    if (!ctx.isInSourceRegion(core.xCoord, core.yCoord, core.zCoord)) break;

                    if (!ctx.getMoverState().containsKey(core)) {
                        NBTTagCompound tag = new NBTTagCompound();
                        core.writeToNBT_TileCraftingTile(tag);

                        ctx.getMoverState().put(core, tag);
                        cpu.getInventory().resetStatus();
                        cpu.cancel();
                    }

                    break;
                }
            }
        }

        if (tile instanceof TileWirelessBase wireless) {
            Set<TileWirelessBase> others = (Set<TileWirelessBase>) ctx.getMoverState().computeIfAbsent(wireless, k -> new HashSet<>());

            for (DimensionalCoord link : wireless.getConnectedCoords()) {
                if (!(world.getTileEntity(link.x, link.y, link.z) instanceof TileWirelessBase other)) continue;

                others.add(other);

                if (ctx.isPendingForMove(other.xCoord, other.yCoord, other.zCoord)) {
                    Set<TileWirelessBase> otherOthers = (Set<TileWirelessBase>) ctx.getMoverState().computeIfAbsent(other, k -> new HashSet<>());
                    otherOthers.add(wireless);
                }
            }
        }

        NBTTagCompound tag = new NBTTagCompound();
        te.writeToNBT(tag);

        return new AEBlock(block, meta, tile, tag);
    }

    @Override
    public void place(MoveApplyContext ctx, World world, int x, int y, int z, AEBlock aeBlock) {
        world.setBlock(x, y, z, aeBlock.block(), aeBlock.meta(), 3);

        aeBlock.tile().readFromNBT(aeBlock.tag());
        aeBlock.tile().xCoord = x;
        aeBlock.tile().yCoord = y;
        aeBlock.tile().zCoord = z;
        aeBlock.tile().validate();

        world.setTileEntity(x, y, z, aeBlock.tile());

        if (ctx.getConfig().transform != null) {
            transform(ctx, ctx.getConfig().transform, aeBlock);
        }

        if (aeBlock.tile() instanceof TileWirelessBase wireless) {
            wireless.unlinkAll();

            DimensionalCoord location = new DimensionalCoord(wireless);

            Set<TileWirelessBase> others = (Set<TileWirelessBase>) ctx.getMoverState().remove(wireless);
            if (others != null) for (TileWirelessBase other : others) {
                other.unlink(wireless);

                wireless.addLinkedTarget(other.getLocation());
                other.addLinkedTarget(location);
            }

            if (wireless instanceof TileWirelessBaseExt wirelessExt) {
                wirelessExt.mm$resetLocation();
            }
        }

        aeBlock.tile().markForUpdate();

        if (aeBlock.tile() instanceof IPartHost partHost) {
            partHost.partChanged();
        }
    }

    /** Adopted from {@link com.recursive_pineapple.matter_manipulator.common.building.AEAnalysisResult} */
    protected void transform(MoveApplyContext ctx, Transform transform, AEBlock aeBlock) {
        ForgeDirection up = MMUtils.nullIfUnknown(aeBlock.tile().getUp());
        ForgeDirection forward = MMUtils.nullIfUnknown(aeBlock.tile().getForward());

        if (up != null && forward != null) {
            up = transform.apply(up);
            forward = transform.apply(forward);

            aeBlock.tile().setOrientation(forward, up);
        }

        if (aeBlock.tile() instanceof IPartHost partHost) {
            IFacadeContainer facadeContainer = partHost.getFacadeContainer();

            ItemStack[] aePartsStack = new ItemStack[ForgeDirection.VALID_DIRECTIONS.length];
            NBTTagCompound[] aePartsNBT = new NBTTagCompound[ForgeDirection.VALID_DIRECTIONS.length];
            List<ItemStack>[] aePartsDrops = new List[ForgeDirection.VALID_DIRECTIONS.length];
            ForgeDirection[] aePartsDir = new ForgeDirection[ForgeDirection.VALID_DIRECTIONS.length];

            PortableItemStack[] aeFacades = new PortableItemStack[ForgeDirection.VALID_DIRECTIONS.length];
            ForgeDirection[] aeFacadesDir = new ForgeDirection[ForgeDirection.VALID_DIRECTIONS.length];

            for (ForgeDirection dir : ForgeDirection.VALID_DIRECTIONS) {
                IPart part = partHost.getPart(dir);

                if (part != null) {
                    ForgeDirection newDir = transform.apply(dir);

                    aePartsDir[dir.ordinal()] = newDir;

                    if (dir != newDir) {
                        aePartsStack[newDir.ordinal()] = part.getItemStack(PartItemStack.Network);

                        NBTTagCompound nbt = new NBTTagCompound();
                        part.writeToNBT(nbt);
                        aePartsNBT[newDir.ordinal()] = nbt;

                        List<ItemStack> drops = new ArrayList<>();
                        part.getDrops(drops, true);
                        aePartsDrops[newDir.ordinal()] = drops;

                        partHost.removePart(dir, true);
                    }
                }
            }

            for (ForgeDirection dir : ForgeDirection.VALID_DIRECTIONS) {
                IFacadePart facadePart = facadeContainer.getFacade(dir);

                if (facadePart != null) {
                    ForgeDirection newDir = transform.apply(dir);

                    aeFacadesDir[dir.ordinal()] = newDir;
                    aeFacades[newDir.ordinal()] = PortableItemStack.withNBT(facadePart.getItemStack());

                    if (dir != newDir) {
                        facadeContainer.removeFacade(partHost, dir);
                    }
                }
            }

            for (ForgeDirection dir : ForgeDirection.VALID_DIRECTIONS) {
                if (aePartsDir[dir.ordinal()] == dir) continue;

                ItemStack partStack = aePartsStack[dir.ordinal()];
                if (partStack == null) continue;

                List<ItemStack> drops = aePartsDrops[dir.ordinal()];

                if (!partHost.canAddPart(partStack, dir)) {
                    ctx.givePlayerItems(partStack);
                    refundDrops(ctx, drops);
                    ctx.error(
                        new ChatComponentTranslation(
                            "mm.info.error.invalid_location",
                            new ChatComponentTranslation(MMUtils.getDirectionUnlocalizedName(dir, true)),
                            new ChatComponentItemName(partStack)
                        )
                    );
                    continue;
                }

                if (partHost.addPart(partStack, dir, ctx.getRealPlayer()) == null) {
                    ctx.givePlayerItems(partStack);
                    refundDrops(ctx, drops);
                    continue;
                }

                IPart part = partHost.getPart(dir);
                part.readFromNBT(aePartsNBT[dir.ordinal()]);
            }

            for (ForgeDirection dir : ForgeDirection.VALID_DIRECTIONS) {
                if (aeFacadesDir[dir.ordinal()] == dir) continue;

                PortableItemStack facade = aeFacades[dir.ordinal()];
                if (facade == null) continue;
                if (!(facade.getItem() instanceof ItemFacade itemFacade)) continue;

                facadeContainer.removeFacade(partHost, dir);

                IFacadePart facadePart = itemFacade.createPartFromItemStack(facade.toStack(), dir);

                if (facadePart == null) continue;

                if (!facadeContainer.addFacade(facadePart)) {
                    ctx.givePlayerItems(facade.toStack());
                }
            }
        }
    }

    protected void refundDrops(MoveApplyContext ctx, List<ItemStack> drops) {
        for (ItemStack is : drops) {
            if (is.getItem() instanceof ItemFluidPacket) {
                BigFluidStack bfs = BigFluidStack.create(ItemFluidPacket.getFluidAEStack(is));
                ctx.givePlayerFluids(Collections.singletonList(bfs));
            } else {
                ctx.givePlayerItems(is);
            }
        }
    }

    public static void updateCraftingClusters(Map<Object, Object> states) {
        Iterator<Object> iterator = states.keySet().iterator();

        while (iterator.hasNext()) {
            Object key = iterator.next();
            if (!(key instanceof TileCraftingTile tileCrafting)) continue;

            NBTTagCompound state = (NBTTagCompound) states.get(key);
            tileCrafting.readFromNBT_TileCraftingTile(state);

            iterator.remove();
        }
    }
}
