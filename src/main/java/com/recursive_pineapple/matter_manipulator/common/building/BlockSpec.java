package com.recursive_pineapple.matter_manipulator.common.building;

import static com.recursive_pineapple.matter_manipulator.common.utils.Mods.ArchitectureCraft;
import static com.recursive_pineapple.matter_manipulator.common.utils.Mods.CarpentersBlocks;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

import javax.annotation.Nullable;

import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.IChatComponent;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.MovingObjectPosition.MovingObjectType;
import net.minecraft.world.World;

import cpw.mods.fml.common.registry.GameRegistry;
import cpw.mods.fml.common.registry.GameRegistry.UniqueIdentifier;

import com.google.gson.JsonElement;
import com.google.gson.annotations.SerializedName;
import com.gtnewhorizon.gtnhlib.chat.customcomponents.ChatComponentItemName;
import com.gtnewhorizon.gtnhlib.util.data.ImmutableBlockMeta;
import com.recursive_pineapple.matter_manipulator.MMMod;
import com.recursive_pineapple.matter_manipulator.common.compat.BlockProperty;
import com.recursive_pineapple.matter_manipulator.common.compat.BlockPropertyRegistry;
import com.recursive_pineapple.matter_manipulator.common.compat.IntrinsicProperty;
import com.recursive_pineapple.matter_manipulator.common.utils.ItemId;
import com.recursive_pineapple.matter_manipulator.common.utils.MMUtils;
import com.recursive_pineapple.matter_manipulator.common.utils.Mods;
import com.recursive_pineapple.matter_manipulator.common.utils.Mods.Names;

import org.jetbrains.annotations.NotNull;

import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;

public class BlockSpec implements ImmutableBlockSpec {

    public static final UniqueIdentifier AIR_ID = new UniqueIdentifier("minecraft:air");

    @SerializedName("b")
    private boolean isBlock;
    @SerializedName("id")
    private UniqueIdentifier objectId;

    /**
     * The item metadata.
     * Block => item: {@link Block#damageDropped(int)}
     * Item => block: {@link Item#getMetadata(int)}
     */
    @SerializedName("m")
    private int metadata;

    @SerializedName("p")
    public Map<CopyableProperty, String> properties;

    @com.recursive_pineapple.matter_manipulator.asm.Optional(Names.ARCHITECTURE_CRAFT)
    @SerializedName("a")
    public ArchitectureCraftAnalysisResult arch;

    @com.recursive_pineapple.matter_manipulator.asm.Optional(Names.CARPENTERS_BLOCKS)
    @SerializedName("c")
    public CarpentersBlocksAnalysisResult cb;

    @SerializedName("i")
    @Nullable
    public Map<String, JsonElement> intrinsicProperties;

    private transient Block block;
    private transient Optional<Item> item;
    private transient Optional<ItemId> itemId;
    private transient Optional<ItemStack> stack;

    public BlockSpec() {
        reset();
    }

    private BlockSpec reset() {
        isBlock = true;
        objectId = AIR_ID;
        metadata = 0;
        properties = null;
        block = null;
        item = null;
        itemId = null;
        stack = null;
        intrinsicProperties = null;
        if (ArchitectureCraft.isModLoaded()) arch = null;
        if (CarpentersBlocks.isModLoaded()) cb = null;

        return this;
    }

    public BlockSpec setObject(Block block, int meta) {
        reset();
        this.isBlock = true;
        this.objectId = GameRegistry.findUniqueIdentifierFor(block);
        this.metadata = block.damageDropped(meta);
        this.block = block;

        return this;
    }

    public BlockSpec setObject(ItemStack stack) {
        reset();
        this.isBlock = false;
        this.objectId = GameRegistry.findUniqueIdentifierFor(stack.getItem());

        return setStackData(stack);
    }

    private BlockSpec setStackData(ItemStack stack) {
        this.metadata = stack.itemDamage;

        List<IntrinsicProperty> props = new ArrayList<>();

        BlockPropertyRegistry.getIntrinsicProperties(stack, props);

        if (!props.isEmpty()) {
            this.intrinsicProperties = new Object2ObjectOpenHashMap<>();

            for (IntrinsicProperty prop : props) {
                JsonElement value = prop.getValue(stack);

                if (value != null) {
                    intrinsicProperties.put(prop.getName(), value);
                }
            }
        }

        return this;
    }

    public BlockSpec setObject(Item item, int meta) {
        reset();
        this.isBlock = false;
        this.objectId = GameRegistry.findUniqueIdentifierFor(item);
        this.metadata = meta;

        return this;
    }

    public void populate() {
        if (isBlock) {
            block = GameRegistry.findBlock(objectId.modId, objectId.name);
            item = Optional.ofNullable(MMUtils.getItemFromBlock(block, metadata));
        } else {
            item = Optional.ofNullable(GameRegistry.findItem(objectId.modId, objectId.name));

            Item item1 = item.orElse(null);

            block = MMUtils.getBlockFromItem(item1, item1 == null ? 0 : item1.getMetadata(metadata));
        }

        if (block == null) block = Blocks.air;
    }

    @Override
    public UniqueIdentifier getObjectId() {
        return objectId;
    }

    @Override
    public @NotNull Block getBlock() {
        if (block == null) populate();

        return block;
    }

    @Override
    public @NotNull Item getItem() {
        ItemStack stack = toStack(1);

        // noinspection DataFlowIssue
        return stack == null ? null : stack.getItem();
    }

    @Override
    public int getItemMeta() {
        ItemStack stack = toStack(1);

        return stack == null ? 0 : stack.itemDamage;
    }

    @Override
    public int getBlockMeta() {
        // noinspection ConstantValue
        return getItem() == null ? metadata : getItem().getMetadata(getItemMeta());
    }

    @Override
    public ItemStack toStack(int amount) {
        if (this.stack == null) {
            ItemStack stack = null;

            if (isBlock) {
                stack = getBlock().createStackedBlock(metadata);
                if (stack != null && Block.getBlockFromItem(stack.getItem()) == getBlock()) {
                    stack.stackSize = 1;
                }
            }

            if (stack == null || stack.getItem() == null) {
                if (this.item == null) populate();

                Item item = this.item.orElse(null);

                // noinspection ConstantValue
                if (item == null) {
                    this.stack = Optional.empty();
                    return null;
                }

                if (item.getHasSubtypes()) {
                    stack = new ItemStack(item, 1, metadata);
                } else {
                    stack = new ItemStack(item, 1, 0);
                }
            }

            // noinspection ConstantValue
            if (stack != null && stack.getItem() != null) {
                this.stack = Optional.of(stack);
            } else {
                this.stack = Optional.empty();
            }

            if (this.stack.isPresent()) {
                ItemStack stack2 = this.stack.get();

                stack2.setTagCompound(new NBTTagCompound());

                if (ArchitectureCraft.isModLoaded() && arch != null) arch.getItemTag(stack2);

                if (intrinsicProperties != null) {
                    Map<String, IntrinsicProperty> props = new Object2ObjectOpenHashMap<>();
                    BlockPropertyRegistry.getIntrinsicProperties(stack, props);

                    for (var e : intrinsicProperties.entrySet()) {
                        IntrinsicProperty prop = props.get(e.getKey());

                        if (prop == null) {
                            MMMod.LOG.warn(
                                "Tried to set intrinsic property '{}' on an item, but the property is not registered to that item. Value='{}' Item='{}'",
                                e.getKey(),
                                e.getValue(),
                                stack.toString(),
                                new Exception()
                            );
                            continue;
                        }

                        prop.setValue(stack, e.getValue());
                    }
                }

                NBTTagCompound tag = stack2.getTagCompound();

                if (tag != null && tag.hasNoTags()) stack2.setTagCompound(null);
            }
        }

        ItemStack out = ItemStack.copyItemStack(this.stack.orElse(null));
        if (out != null) out.stackSize *= amount;
        return out;
    }

    @Override
    public void getItemDetailsChat(List<IChatComponent> details) {
        Map<String, IntrinsicProperty> props = new Object2ObjectOpenHashMap<>();
        BlockPropertyRegistry.getIntrinsicProperties(toStack(1), props);

        if (intrinsicProperties != null) {
            for (var e : intrinsicProperties.entrySet()) {
                IntrinsicProperty prop = props.get(e.getKey());

                if (prop == null) continue;

                prop.getItemDetailsChat(details, e.getValue());
            }
        }
    }

    @Override
    public PendingBlock instantiate(int worldId, int x, int y, int z) {
        PendingBlock pendingBlock = new PendingBlock(worldId, x, y, z, this);

        if (ArchitectureCraft.isModLoaded() && arch != null) {
            pendingBlock.arch = arch.clone();
        }

        if (CarpentersBlocks.isModLoaded() && cb != null) {
            pendingBlock.cb = cb.clone();
        }

        return pendingBlock;
    }

    @Override
    public BlockSpec clone() {
        BlockSpec dup = new BlockSpec();

        dup.isBlock = isBlock;
        dup.objectId = objectId;
        dup.metadata = metadata;
        dup.properties = properties;
        dup.block = block;
        dup.item = item;
        dup.itemId = itemId;
        dup.stack = stack;
        if (ArchitectureCraft.isModLoaded()) dup.arch = arch == null ? null : arch.clone();
        if (CarpentersBlocks.isModLoaded()) dup.cb = cb == null ? null : cb.clone();

        return dup;
    }

    @Override
    public String getProperty(CopyableProperty property) {
        if (properties == null) return null;

        return properties.get(property);
    }

    @Override
    public BlockSpec withProperties(Map<CopyableProperty, String> properties) {
        if (Objects.equals(properties, this.properties)) return this;

        BlockSpec spec = clone();

        spec.properties = properties == null || properties.isEmpty() ? null : new EnumMap<>(properties);

        return spec;
    }

    private String getItemDetails() {
        return getItemDetailsChat().getUnformattedTextForChat();
    }

    private IChatComponent getItemDetailsChat() {
        List<IChatComponent> details = new ArrayList<>(0);

        getItemDetailsChat(details);

        if (ArchitectureCraft.isModLoaded() && arch != null) arch.getItemDetailsChat(details);

        if (details.isEmpty()) { return new ChatComponentText(""); }
        IChatComponent out = details.get(0);

        for (int i = 1; i < details.size(); i++) {
            out.appendText(", ").appendSibling(details.get(i));
        }

        return new ChatComponentText(" (").appendSibling(out).appendText(")");
    }

    public String getDisplayName() {
        return (toStack(1) == null ? Blocks.air.getLocalizedName() : toStack(1).getDisplayName()) + getItemDetails();
    }

    public IChatComponent getChatComponent() {
        ItemStack stack = toStack(1);
        IChatComponent chatComponent;
        if (stack == null) {
            chatComponent = new ChatComponentTranslation(Blocks.air.getUnlocalizedName() + ".name");
        } else {
            chatComponent = new ChatComponentItemName(stack);
        }
        return chatComponent.appendSibling(getItemDetailsChat());
    }

    @Override
    public final boolean equals(Object o) {
        if (!(o instanceof BlockSpec blockSpec)) return false;
        return isBlock == blockSpec.isBlock && metadata == blockSpec.metadata &&
            getBlock() == blockSpec.getBlock() &&
            Objects.equals(objectId, blockSpec.objectId) &&
            MMUtils.areMapsEqual(properties, blockSpec.properties) &&
            (!Mods.ArchitectureCraft.isModLoaded() || Objects.equals(arch, blockSpec.arch)) &&
            MMUtils.areMapsEqual(intrinsicProperties, blockSpec.intrinsicProperties);
    }

    @Override
    public int hashCode() {
        int result = Boolean.hashCode(isBlock);
        result = 31 * result + objectId.hashCode();
        result = 31 * result + metadata;
        result = 31 * result + Objects.hashCode(properties);
        if (Mods.ArchitectureCraft.isModLoaded()) {
            result = 31 * result + Objects.hashCode(arch);
        }
        result = 31 * result + Objects.hashCode(intrinsicProperties);
        result = 31 * result + getBlock().hashCode();
        return result;
    }

    @Override
    public String toString() {
        return "BlockSpec [isBlock=" + isBlock
            + ", objectId="
            + objectId
            + ", metadata="
            + metadata
            + ", properties="
            + properties
            + (ArchitectureCraft.isModLoaded() ? ", arch=" + arch : "")
            + ", block="
            + block
            + ", item="
            + item
            + ", itemId="
            + itemId
            + ", stack="
            + stack
            + "]";
    }

    public String toDisplayString() {
        return toStack(1).getDisplayName();
    }

    public static BlockSpec fromPickBlock(World world, EntityPlayer player, MovingObjectPosition hit) {
        if (hit == null || hit.typeOfHit != MovingObjectType.BLOCK) return new BlockSpec();

        return fromBlock(null, world, hit.blockX, hit.blockY, hit.blockZ);
    }

    public static BlockSpec fromBlock(BlockSpec pooled, World world, int x, int y, int z) {
        return fromBlock(pooled, world, x, y, z, world.getBlock(x, y, z), world.getBlockMetadata(x, y, z));
    }

    public static BlockSpec fromBlock(BlockSpec pooled, World world, int x, int y, int z, Block block, int blockMeta) {
        // invisible blocks that count as air like arcane lamp's light
        if (block != Blocks.air && block.isAir(world, x, y, z)) return BlockSpec.air();

        ImmutableBlockMeta copyAs = InteropConstants.copyAs(block, blockMeta);
        if (copyAs != null) {
            if (copyAs.getBlock() == Blocks.air) return BlockSpec.air();

            return fromStack(pooled, new ItemStack(copyAs.getBlock(), 1, copyAs.getBlockMeta()));
        }

        BlockSpec spec = pooled != null ? pooled.reset() : new BlockSpec();

        spec.isBlock = true;
        spec.objectId = GameRegistry.findUniqueIdentifierFor(block);
        spec.block = block;

        @Nullable
        Item item = MMUtils.getItemFromBlock(block, blockMeta);

        if (!InteropConstants.isFree(block, blockMeta)) {
            if (item == null) return BlockSpec.air();

            if (block != Blocks.wall_sign && block != Blocks.standing_sign) {
                block = MMUtils.getBlockFromItem(item, item.getMetadata(blockMeta));
            }
        }

        int itemMeta = InteropConstants.getItemMeta(world, x, y, z, block, blockMeta);

        spec.metadata = item == null ? blockMeta : itemMeta;
        spec.item = Optional.ofNullable(item);
        spec.itemId = item == null ? Optional.empty() : Optional.of(ItemId.create(item, itemMeta, null));

        if (Mods.ArchitectureCraft.isModLoaded()) {
            spec.arch = ArchitectureCraftAnalysisResult.analyze(world.getTileEntity(x, y, z));
        }

        if (CarpentersBlocks.isModLoaded()) {
            spec.cb = CarpentersBlocksAnalysisResult.analyze(world.getTileEntity(x, y, z));
        }

        Map<String, BlockProperty<?>> properties = new Object2ObjectOpenHashMap<>();
        BlockPropertyRegistry.getProperties(world, x, y, z, properties);

        if (!properties.isEmpty()) {
            EnumMap<CopyableProperty, String> values = new EnumMap<>(CopyableProperty.class);

            for (CopyableProperty name : CopyableProperty.VALUES) {
                BlockProperty<?> property = properties.get(name.toString());

                if (property == null) continue;

                values.put(name, property.getValueAsString(world, x, y, z));
            }

            if (!values.isEmpty()) spec.properties = values;
        }

        List<IntrinsicProperty> intrinsicProperties = new ArrayList<>();
        BlockPropertyRegistry.getIntrinsicProperties(world, x, y, z, intrinsicProperties);

        if (!intrinsicProperties.isEmpty()) {
            spec.intrinsicProperties = new Object2ObjectOpenHashMap<>();

            for (IntrinsicProperty prop : intrinsicProperties) {
                spec.intrinsicProperties.put(prop.getName(), prop.getValue(world, x, y, z));
            }
        }

        return spec;
    }

    public static BlockSpec fromStack(BlockSpec pooled, ItemStack stack) {
        // Convert a stack to a BlockSpec as obtained from an in-world pick.
        if (stack == null || stack.getItem() == null) return pooled != null ? pooled.reset() : air();

        BlockSpec spec = (pooled != null ? pooled : new BlockSpec()).setObject(stack);

        Item item = stack.getItem();
        int itemDamage = stack.itemDamage;

        // AE2 cables are placed as parts, not blocks: keep them item-based so that they stay
        // consistent with the world pick path (MMUtils#getAECable) and are recognized as cables.
        if (Mods.AppliedEnergistics2.isModLoaded() && MMUtils.isAECable(item, itemDamage)) return spec;

        Block block = MMUtils.getBlockFromItem(item, item.getMetadata(itemDamage));
        if (block == null) block = Blocks.air;

        spec.isBlock = true;
        spec.objectId = GameRegistry.findUniqueIdentifierFor(block);
        spec.block = block;

        return spec;
    }

    public static final ImmutableBlockSpec AIR = air();

    public static BlockSpec air() {
        BlockSpec spec = new BlockSpec();

        spec.block = Blocks.air;
        spec.item = Optional.empty();
        spec.itemId = Optional.empty();
        spec.stack = Optional.empty();

        return spec;
    }
}
