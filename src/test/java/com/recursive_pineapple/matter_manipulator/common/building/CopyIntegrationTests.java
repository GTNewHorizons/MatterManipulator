package com.recursive_pineapple.matter_manipulator.common.building;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.net.URL;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.entity.Entity;
import net.minecraft.init.Blocks;
import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.launchwrapper.LaunchClassLoader;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.profiler.Profiler;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.tileentity.TileEntityChest;
import net.minecraft.util.IChatComponent;
import net.minecraft.util.ChunkCoordinates;
import net.minecraft.world.World;
import net.minecraft.world.WorldProvider;
import net.minecraft.world.WorldProviderSurface;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.WorldType;
import net.minecraft.world.chunk.IChunkProvider;

import net.minecraftforge.common.util.ForgeDirection;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTankInfo;
import net.minecraftforge.fluids.IFluidHandler;

import com.recursive_pineapple.matter_manipulator.common.building.BlockAnalyzer.IBlockApplyContext;
import com.recursive_pineapple.matter_manipulator.common.building.fsm.FSMBuild;
import com.mojang.authlib.GameProfile;
import com.recursive_pineapple.matter_manipulator.common.items.manipulator.Location;
import com.recursive_pineapple.matter_manipulator.common.items.manipulator.ItemMatterManipulator;
import com.recursive_pineapple.matter_manipulator.common.items.manipulator.ItemMatterManipulator.ManipulatorTier;
import com.recursive_pineapple.matter_manipulator.common.items.manipulator.MMConfig;
import com.recursive_pineapple.matter_manipulator.common.items.manipulator.MMState;
import com.recursive_pineapple.matter_manipulator.common.items.manipulator.Transform;
import com.recursive_pineapple.matter_manipulator.common.utils.BigFluidStack;
import com.recursive_pineapple.matter_manipulator.common.utils.BigItemStack;
import com.recursive_pineapple.matter_manipulator.common.utils.ItemId;

import org.junit.jupiter.api.Test;

import codechicken.translocator.TileItemTranslocator;
import codechicken.translocator.TileLiquidTranslocator;
import codechicken.translocator.TileTranslocator;
import codechicken.translocator.GTCompat;
import codechicken.translocator.Translocator;
import codechicken.translocator.BlockTranslocator;
import codechicken.translocator.ItemTranslocator;
import crazypants.enderio.EnderIO;
import crazypants.enderio.conduit.ConnectionMode;
import crazypants.enderio.conduit.TileConduitBundle;
import crazypants.enderio.conduit.liquid.ItemLiquidConduit;
import crazypants.enderio.conduit.liquid.LiquidConduit;
import crazypants.enderio.conduit.liquid.LiquidConduitNetwork;
import cpw.mods.fml.common.Loader;
import cpw.mods.fml.common.LoadController;
import cpw.mods.fml.common.DummyModContainer;
import cpw.mods.fml.common.ModContainer;
import cpw.mods.fml.common.ModMetadata;
import cpw.mods.fml.common.registry.GameRegistry;
import it.unimi.dsi.fastutil.booleans.BooleanObjectImmutablePair;

class CopyIntegrationTests {

    @Test
    void partialWithdrawalDoesNotPayForAPaste() {
        Item base = new Item();
        Item modifier = new Item();
        TranslocatorAnalysisResult source = translocatorWithTwoAttachments(base, modifier);
        RecordingContext context = new RecordingContext() {

            @Override
            public BooleanObjectImmutablePair<List<BigItemStack>> tryConsumeItems(List<BigItemStack> items, int flags) {
                BigItemStack withdrawn = items.stream().filter(stack -> stack.item == base).findFirst().get();
                return BooleanObjectImmutablePair.of(true, Collections.singletonList(withdrawn));
            }
        };
        assertFalse(source.reserveForPlacement(context));
        assertTrue(source.finishPlacement(context));
        assertEquals(1, context.refunded.size());
        assertEquals(base, context.refunded.get(0).item);
        assertEquals(1, context.refunded.get(0).stackSize);
    }

    @Test
    void conduitCopyRotatesSettingsAndNeverCopiesResourcesOrOwnership() {
        NBTTagCompound source = new NBTTagCompound();
        source.setInteger("energyStoredRF", 160);
        source.setInteger("playerID", 23);
        source.setIntArray("connections", new int[] { ForgeDirection.EAST.ordinal() });
        source.setByteArray("conModes", new byte[] { 0, 1, 2, 3, 4, 5 });
        source.setInteger("priority.EAST", 10);
        source.setInteger("roundRobin", ForgeDirection.EAST.flag);
        source.setBoolean("fluidLocked", true);
        NBTTagCompound tank = new NBTTagCompound();
        tank.setString("FluidName", "water");
        tank.setInteger("Amount", 500);
        source.setTag("tank", tank);

        NBTTagCompound settings = EnderIOAnalysisResult.copySettings(source);
        Transform mirror = new Transform();
        mirror.flipX = true;
        settings = EnderIOAnalysisResult.transformSettings(settings, mirror);
        assertFalse(settings.hasKey("energyStoredRF"));
        assertFalse(settings.hasKey("playerID"));
        assertFalse(settings.hasKey("connections"));
        assertEquals(10, settings.getInteger("priority.WEST"));
        assertEquals(ForgeDirection.WEST.flag, settings.getInteger("roundRobin"));
        assertArrayEquals(new byte[] { 0, 1, 2, 3, 5, 4 }, settings.getByteArray("conModes"));
        assertEquals(0, settings.getCompoundTag("tank").getInteger("Amount"));
        assertEquals("water", settings.getCompoundTag("tank").getString("FluidName"));
        assertEquals(500, tank.getInteger("Amount"));
    }

    @Test
    void conduitPasteKeepsDestinationGasButRejectsIncompatibleLockedFluid() {
        NBTTagCompound destination = new NBTTagCompound();
        NBTTagCompound tank = new NBTTagCompound();
        tank.setInteger("amount", 200);
        destination.setTag("tank", tank);
        NBTTagCompound settings = new NBTTagCompound();
        assertTrue(EnderIOAnalysisResult.retainBuffer(destination, settings));
        assertEquals(200, settings.getCompoundTag("tank").getInteger("amount"));

        tank.removeTag("amount");
        tank.setString("FluidName", "lava");
        tank.setInteger("Amount", 200);
        NBTTagCompound copiedLock = new NBTTagCompound();
        copiedLock.setString("FluidName", "water");
        settings.setTag("tank", copiedLock);
        settings.setBoolean("fluidLocked", true);
        assertFalse(EnderIOAnalysisResult.retainBuffer(destination, settings));
        assertEquals("water", settings.getCompoundTag("tank").getString("FluidName"));
    }

    @Test
    void basicFluidPastePreservesEmptyTankTypeAndUpdatesTheNetworkLock() throws Throwable {
        runEnderIOScenario("preservesEmptyTankTypeAndUpdatesTheNetworkLock");
    }

    @Test
    void basicFluidPasteConnectsNewlyCompatibleNeighbor() throws Throwable {
        runEnderIOScenario("connectsNewlyCompatibleNeighbor");
    }

    @Test
    void copyModesKeepTheirBuildRules() throws Throwable {
        runEnderIOScenario("copyModesKeepTheirBuildRules");
    }

    @Test
    void translocatorUpgradesFollowEachSupportAcrossMoveBatches() throws Throwable {
        runEnderIOScenario("moveTranslocators");
    }

    @Test
    void thaumcraftSupportsAndFormedHalvesUseTheWorldBlock() throws Throwable {
        runEnderIOScenario("thaumcraftSupports");
    }

    private static void runEnderIOScenario(String method) throws Throwable {
        // Forge's fluid registry needs LaunchWrapper even without a game or mod loader.
        String[] classpath = System.getProperty("java.class.path").split(File.pathSeparator);
        URL[] urls = new URL[classpath.length];
        for (int i = 0; i < classpath.length; i++) urls[i] = new File(classpath[i]).toURI().toURL();
        try (LaunchClassLoader loader = new LaunchClassLoader(urls)) {
            loader.loadClass(FluidPasteScenario.class.getName()).getMethod(method).invoke(null);
        } catch (InvocationTargetException e) {
            throw e.getCause();
        }
    }

    public static class FluidPasteScenario {

        static {
            Loader.injectData("7", "10", "0", "1614", "1.7.10", "9.05", null, Collections.emptyList());
            Bootstrap.func_151354_b();
        }

        public static void preservesEmptyTankTypeAndUpdatesTheNetworkLock() throws ReflectiveOperationException {
            setField(Loader.class, Loader.instance(), "namedMods", Collections.emptyMap());
            LiquidConduit existing = new LiquidConduit();
            LiquidConduit neighbor = new LiquidConduit();
            existing.conduitConnectionAdded(ForgeDirection.EAST);
            neighbor.conduitConnectionAdded(ForgeDirection.WEST);
            LiquidConduitNetwork network = new LiquidConduitNetwork();
            RecordingContext allowed = new RecordingContext() {
                @Override
                public boolean canEditNetworkMember(TileEntity tile) { return true; }
            };
            for (LiquidConduit conduit : Arrays.asList(existing, neighbor)) {
                conduit.setBundle(new TileConduitBundle());
                conduit.connectionsChanged();
                assertTrue(conduit.setNetwork(network));
                network.getConduits().add(conduit);
            }
            network.setFluidType(new FluidStack(FluidRegistry.WATER, 0));
            neighbor.getTank().setAmount(250);

            LiquidConduit unlocked = new LiquidConduit();
            unlocked.setConnectionMode(ForgeDirection.EAST, ConnectionMode.IN_OUT);
            EnderIOAnalysisResult.applyBasicLiquidSettings(existing, unlocked);
            assertEquals(ConnectionMode.IN_OUT, existing.getConnectionMode(ForgeDirection.EAST));
            assertTrue(existing.containsConduitConnection(ForgeDirection.EAST));
            assertEquals(0, existing.getTank().getFluidAmount());
            assertEquals(FluidRegistry.WATER, existing.getTank().getFluid().getFluid());
            // Ender IO's balancing subtracts from one tank and adds to the other.
            neighbor.getTank().addAmount(-125);
            existing.getTank().addAmount(125);
            assertEquals(250, network.getTotalVolume());

            NBTTagCompound lock = new NBTTagCompound();
            lock.setBoolean("fluidLocked", true);
            LiquidConduit locked = new LiquidConduit();
            lock.setTag("tank", new FluidStack(FluidRegistry.LAVA, 0).writeToNBT(new NBTTagCompound()));
            locked.readFromNBT(lock, TileConduitBundle.NBT_VERSION);
            assertFalse(EnderIOAnalysisResult.canApplyBasicLiquidLock(allowed, existing, locked));

            lock.setTag("tank", new FluidStack(FluidRegistry.WATER, 0).writeToNBT(new NBTTagCompound()));
            locked.readFromNBT(lock, TileConduitBundle.NBT_VERSION);
            RecordingContext denied = new RecordingContext() {
                @Override
                public boolean canEditNetworkMember(TileEntity tile) { return tile == existing.getBundle().getEntity(); }
            };
            assertFalse(EnderIOAnalysisResult.canApplyBasicLiquidLock(denied, existing, locked));
            assertFalse(neighbor.isFluidTypeLocked());
            assertTrue(EnderIOAnalysisResult.canApplyBasicLiquidLock(allowed, existing, locked));
            EnderIOAnalysisResult.applyBasicLiquidSettings(existing, locked);
            assertEquals(250, network.getTotalVolume());
            assertTrue(neighbor.isFluidTypeLocked());
            existing.getTank().setAmount(0);
            neighbor.getTank().setAmount(0);
            for (int tick = 0; tick < 41; tick++) network.doNetworkTick();
            assertEquals(FluidRegistry.WATER, network.getFluidType().getFluid());

            neighbor.getTank().setAmount(125);
            EnderIOAnalysisResult.applyBasicLiquidSettings(existing, unlocked);
            assertFalse(neighbor.isFluidTypeLocked());
            assertFalse(existing.isFluidTypeLocked());
            assertEquals(125, network.getTotalVolume());
            assertEquals(FluidRegistry.WATER, existing.getTank().getFluid().getFluid());
            neighbor.getTank().setAmount(0);
            for (int tick = 0; tick < 41; tick++) network.doNetworkTick();
            assertNull(network.getFluidType());

            assertFalse(EnderIOAnalysisResult.canApplyBasicLiquidLock(denied, existing, locked));
            assertTrue(EnderIOAnalysisResult.canApplyBasicLiquidLock(allowed, existing, locked));
            EnderIOAnalysisResult.applyBasicLiquidSettings(existing, locked);
            assertEquals(FluidRegistry.WATER, neighbor.getTank().getFluid().getFluid());
            assertEquals(0, network.getTotalVolume());
        }

        public static void connectsNewlyCompatibleNeighbor() throws ReflectiveOperationException {
            // Ender IO checks optional mods, but this fixture skips Forge's mod discovery.
            Field namedMods = Loader.class.getDeclaredField("namedMods");
            namedMods.setAccessible(true);
            namedMods.set(Loader.instance(), Collections.emptyMap());
            EnderIO.itemLiquidConduit = ItemLiquidConduit.create();
            Map<Integer, TileConduitBundle> bundles = new HashMap<>();
            World world = new TestWorld() {

                @Override
                public TileEntity getTileEntity(int x, int y, int z) { return y == 0 && z == 0 ? bundles.get(x) : null; }

                @Override
                public boolean blockExists(int x, int y, int z) { return getTileEntity(x, y, z) != null; }

                @Override
                public void markBlockForUpdate(int x, int y, int z) {}
            };
            TileConduitBundle destination = addLockedConduit(world, bundles, 0, FluidRegistry.LAVA);
            TileConduitBundle neighbor = addLockedConduit(world, bundles, 1, FluidRegistry.WATER);
            TileConduitBundle source = addLockedConduit(world, bundles, 3, FluidRegistry.WATER);
            addLockedConduit(world, bundles, 4, FluidRegistry.WATER);
            assertTrue(source.getConduit(LiquidConduit.class).containsConduitConnection(ForgeDirection.EAST));
            assertFalse(destination.getConduit(LiquidConduit.class).containsConduitConnection(ForgeDirection.EAST));

            RecordingContext context = new RecordingContext();
            context.tile = destination;
            assertTrue(EnderIOAnalysisResult.analyze(source).apply(context));
            LiquidConduit pasted = destination.getConduit(LiquidConduit.class);
            assertTrue(pasted.containsConduitConnection(ForgeDirection.EAST));
            assertTrue(neighbor.getConduit(LiquidConduit.class).containsConduitConnection(ForgeDirection.WEST));
            assertEquals(FluidRegistry.WATER, pasted.getFluidType().getFluid());
            assertTrue(pasted.isFluidTypeLocked());
        }

        private static ItemMatterManipulator registerMods(Block conduitBlock) throws ReflectiveOperationException {
            Map<String, ModContainer> mods = new HashMap<>();
            setField(Loader.class, Loader.instance(), "namedMods", mods);
            LoadController controller = new LoadController(Loader.instance());
            setField(Loader.class, Loader.instance(), "modController", controller);
            setField(LoadController.class, controller, "activeContainer", addMod(mods, "EnderIO"));
            EnderIO.itemLiquidConduit = ItemLiquidConduit.create();
            GameRegistry.registerBlock(conduitBlock, "blockConduitBundle");
            setField(LoadController.class, controller, "activeContainer", addMod(mods, "Translocator"));
            Translocator.blockTranslocator = new BlockTranslocator();
            GameRegistry.registerBlock(Translocator.blockTranslocator, ItemTranslocator.class, "translocator");
            GameRegistry.registerTileEntity(TestTank.class, "testTank");
            ItemMatterManipulator tool = new ItemMatterManipulator(ManipulatorTier.Tier2);
            setField(LoadController.class, controller, "activeContainer", null);
            ((LaunchClassLoader) FluidPasteScenario.class.getClassLoader())
                .registerTransformer("com.recursive_pineapple.matter_manipulator.asm.DeMemberator");
            return tool;
        }

        private static EntityPlayer player(World world) {
            return new EntityPlayer(world, new GameProfile(UUID.randomUUID(), "Planner")) {
                @Override
                public void addChatMessage(IChatComponent message) {}

                @Override
                public boolean canCommandSenderUseCommand(int permissionLevel, String command) { return false; }

                @Override
                public ChunkCoordinates getPlayerCoordinates() { return new ChunkCoordinates(0, 0, 0); }
            };
        }

        public static void thaumcraftSupports() throws ReflectiveOperationException {
            Map<String, ModContainer> mods = new HashMap<>();
            setField(Loader.class, Loader.instance(), "namedMods", mods);
            LoadController controller = new LoadController(Loader.instance());
            setField(Loader.class, Loader.instance(), "modController", controller);
            setField(LoadController.class, controller, "activeContainer", addMod(mods, "Thaumcraft"));
            Block pillar = new Block(Material.rock) {};
            Block mirror = new Block(Material.iron) {};
            GameRegistry.registerBlock(pillar, "blockStoneDevice");
            GameRegistry.registerBlock(mirror, "blockMirror");
            for (String name : Arrays.asList("blockMetalDevice", "blockCrystal", "blockWoodenDevice")) {
                GameRegistry.registerBlock(new Block(Material.rock) {}, name);
            }
            setField(LoadController.class, controller, "activeContainer", null);
            ((LaunchClassLoader) FluidPasteScenario.class.getClassLoader())
                .registerTransformer("com.recursive_pineapple.matter_manipulator.asm.DeMemberator");
            World world = new TestWorld(new WorldProviderSurface()) {
                @Override
                public Block getBlock(int x, int y, int z) {
                    if (x == 0) return pillar;
                    if (x == 1) return mirror;
                    return x == 10 && z == 1 ? Blocks.stone : Blocks.air;
                }

                @Override
                public int getBlockMetadata(int x, int y, int z) { return x == 0 ? 3 + y : 0; }
            };
            assertArrayEquals(new int[] { 0, 1, 0 }, PendingMove.getOtherHalf(world, 0, 0, 0));
            BlockSpec spec = new BlockSpec().setObject(mirror, 0).withProperties(Collections.singletonMap(CopyableProperty.FACING, "north"));
            Location from = new Location(world, 1, 0, 0);
            assertTrue(PendingMove.canStayAt(world, from, new Location(world, 10, 0, 0), spec));
            assertFalse(PendingMove.canStayAt(world, from, new Location(world, 11, 0, 0), spec));
        }

        public static void copyModesKeepTheirBuildRules() throws ReflectiveOperationException {
            Block conduitBlock = new Block(Material.iron) {};
            ItemMatterManipulator tool = registerMods(conduitBlock);

            Map<Integer, TileEntity> tiles = new HashMap<>();
            Map<Integer, TileEntity> supports = new HashMap<>();
            World world = new TestWorld(new WorldProviderSurface()) {

                @Override
                public IChunkProvider getChunkProvider() {
                    return (IChunkProvider) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] { IChunkProvider.class }, (proxy, method, args) -> {
                        if (method.getName().equals("chunkExists")) return true;
                        throw new AssertionError(method);
                    });
                }

                @Override
                public TileEntity getTileEntity(int x, int y, int z) {
                    if (y != 0) return null;
                    return z == -1 ? supports.get(x) : z == 0 ? tiles.get(x) : null;
                }

                @Override
                public void setTileEntity(int x, int y, int z, TileEntity tile) { tiles.put(x, tile); }

                @Override
                public boolean canPlaceEntityOnSide(Block block, int x, int y, int z, boolean ignore, int side, Entity entity, ItemStack stack) {
                    return !tiles.containsKey(x);
                }

                @Override
                public boolean setBlock(int x, int y, int z, Block block, int meta, int flags) {
                    assertEquals(Translocator.blockTranslocator, block);
                    setTileEntity(x, y, z, new TileItemTranslocator());
                    return true;
                }

                @Override
                public void markBlockForUpdate(int x, int y, int z) {}

                @Override
                public void notifyBlockOfNeighborChange(int x, int y, int z, Block block) {}

                @Override
                public boolean blockExists(int x, int y, int z) { return y == 0 && z == 0 || getTileEntity(x, y, z) != null; }

                @Override
                public Block getBlock(int x, int y, int z) {
                    TileEntity tile = getTileEntity(x, y, z);
                    if (tile == null) return Blocks.air;
                    if (tile instanceof TileEntityChest) return Blocks.chest;
                    return tile instanceof TileConduitBundle ? conduitBlock : Translocator.blockTranslocator;
                }

                @Override
                public int getBlockMetadata(int x, int y, int z) { return 0; }

                @Override
                public ChunkCoordinates getSpawnPoint() { return new ChunkCoordinates(0, 0, 0); }
            };

            TileConduitBundle bundle = new TileConduitBundle();
            bundle.setWorldObj(world);
            tiles.put(0, bundle);
            bundle.addConduit(new LiquidConduit());
            BlockSpec stone = new BlockSpec().setObject(Blocks.stone, 0);
            PendingBlock exchanged = stone.instantiate(0, 0, 0, 0).analyze(bundle, PendingBlock.ANALYZE_ENDER_IO);
            assertNull(exchanged.getPlacementIntegration());
            RecordingContext noSpareComponents = new RecordingContext();
            noSpareComponents.succeed = false;
            assertTrue(exchanged.reservePlacementComponents(noSpareComponents));
            assertNotNull(PendingBlock.fromBlock(world, 0, 0, 0).analyze(bundle, PendingBlock.ANALYZE_ENDER_IO).getPlacementIntegration());
            Location origin = new Location(0, 0, 0, 0);
            assertEquals(1, BlockAnalyzer.analyzeRegion(world, origin, origin, false).blocks.size());

            TileItemTranslocator receiver = new TileItemTranslocator();
            TileItemTranslocator donor = new TileItemTranslocator();
            for (TileItemTranslocator tile : Arrays.asList(receiver, donor)) {
                tile.setWorldObj(world);
                tile.xCoord = tile == receiver ? 15 : 16;
                tiles.put(tile.xCoord, tile);
                tile.createAttachment(2);
            }
            donor.attachments[2].redstone = true;
            assertNull(stone.instantiate(0, 16, 0, 0).analyze(donor, PendingBlock.ANALYZE_TRANSLOCATOR).getPlacementIntegration());
            assertNull(
                new BlockSpec().setObject(Translocator.blockTranslocator, 1)
                    .instantiate(0, 16, 0, 0).analyze(donor, PendingBlock.ANALYZE_TRANSLOCATOR).getPlacementIntegration()
            );

            PendingBlock needsRedstone = PendingBlock.fromBlock(world, 16, 0, 0).analyze(donor, PendingBlock.ANALYZE_TRANSLOCATOR);
            PendingBlock returnsRedstone = PendingBlock.fromBlock(world, 15, 0, 0).analyze(receiver, PendingBlock.ANALYZE_TRANSLOCATOR);
            needsRedstone.x = 15;
            returnsRedstone.x = 16;
            assertNotNull(needsRedstone.translocator);
            assertFalse(needsRedstone.canBatchWith(returnsRedstone));

            EntityPlayer player = player(world);
            supports.put(15, new TileEntityChest());
            MMState state = new MMState();
            state.manipulator = tool;
            var plan = BlockAnalyzer.getRequiredItemsForBuild(player, state, Arrays.asList(returnsRedstone, needsRedstone), false);
            assertEquals(1L, plan.requiredItems.get(ItemId.create(new ItemStack(Items.redstone))));
            assertTrue(plan.storedItems.isEmpty());
            supports.put(16, new TileEntityChest());
            plan = BlockAnalyzer.getRequiredItemsForBuild(player, state, Arrays.asList(returnsRedstone, needsRedstone), false);
            assertEquals(0L, plan.requiredItems.getOrDefault(ItemId.create(new ItemStack(Items.redstone)), 0L));
            assertTrue(plan.storedItems.isEmpty());

            PendingBlock newBundle = PendingBlock.fromBlock(world, 0, 0, 0).analyze(bundle, PendingBlock.ANALYZE_ENDER_IO);
            newBundle.x = 1;
            PendingBlock oldBundle = newBundle.clone();
            oldBundle.x = 0;
            oldBundle.buildOrder++;
            oldBundle.enderIO = new EnderIOAnalysisResult();
            plan = BlockAnalyzer.getRequiredItemsForBuild(player, state, Arrays.asList(newBundle, oldBundle), false);
            ItemId conduit = ItemId.create(bundle.getConduit(LiquidConduit.class).createItem());
            assertEquals(0L, plan.requiredItems.getOrDefault(conduit, 0L));
            assertTrue(plan.storedItems.isEmpty());

            LiquidConduit filled = bundle.getConduit(LiquidConduit.class);
            filled.conduitConnectionAdded(ForgeDirection.DOWN);
            filled.connectionsChanged();
            filled.getTank().setLiquid(new FluidStack(FluidRegistry.WATER, 125));
            plan = BlockAnalyzer.getRequiredItemsForBuild(player, state, Arrays.asList(newBundle, oldBundle), false);
            assertEquals(1L, plan.requiredItems.get(conduit));
            assertTrue(plan.storedItems.isEmpty());
            assertEquals(125, filled.getTank().getFluidAmount());

            AbstractBuildable builder = new AbstractBuildable(player, state, tool.tier) {
                @Override
                public boolean isEditable(World w, int x, int y, int z, boolean placement) { return true; }

                @Override
                public void playSounds() {}
            };
            player.setPosition(0, 0, 0);
            TileEntity edge = new TileEntityChest();
            edge.setWorldObj(world);
            tiles.put(128, edge);
            edge.xCoord = 128;
            assertTrue(builder.canEditNetworkMember(edge));
            tiles.put(129, edge);
            edge.xCoord = 129;
            assertFalse(builder.canEditNetworkMember(edge));

            checkSurvivalPlacement(builder, tiles, supports, needsRedstone, returnsRedstone);
        }

        public static void moveTranslocators() throws ReflectiveOperationException {
            ItemMatterManipulator tool = registerMods(new Block(Material.iron) {});
            MoveScenario.checkMove(tool, false, false);
            MoveScenario.checkMove(tool, true, false);
            MoveScenario.checkMove(tool, true, true);
        }

        public static class TestTank extends TileEntityChest implements IFluidHandler {
            public int fill(ForgeDirection side, FluidStack fluid, boolean fill) { return 0; }
            public FluidStack drain(ForgeDirection side, FluidStack fluid, boolean drain) { return null; }
            public FluidStack drain(ForgeDirection side, int amount, boolean drain) { return null; }
            public boolean canFill(ForgeDirection side, Fluid fluid) { return false; }
            public boolean canDrain(ForgeDirection side, Fluid fluid) { return false; }
            public FluidTankInfo[] getTankInfo(ForgeDirection side) { return new FluidTankInfo[0]; }
        }

        private static class MoveScenario {
        private static void checkMove(ItemMatterManipulator tool, boolean fluid, boolean chain) {
            Map<Integer, TileEntity> tiles = new HashMap<>();
            World world = new TestWorld(new WorldProviderSurface()) {
                @Override
                public ChunkCoordinates getSpawnPoint() { return new ChunkCoordinates(0, 0, 0); }
                @Override
                public TileEntity getTileEntity(int x, int y, int z) { return y == 0 && z == 0 ? tiles.get(x) : null; }
                @Override
                public boolean blockExists(int x, int y, int z) { return y == 0 && z == 0; }
                @Override
                public Block getBlock(int x, int y, int z) {
                    TileEntity tile = getTileEntity(x, y, z);
                    return tile == null ? Blocks.air : tile instanceof TileTranslocator ? Translocator.blockTranslocator : Blocks.chest;
                }
                @Override
                public int getBlockMetadata(int x, int y, int z) { return getTileEntity(x, y, z) instanceof TileLiquidTranslocator ? 1 : 0; }
                @Override
                public void setTileEntity(int x, int y, int z, TileEntity tile) {
                    tile.setWorldObj(this);
                    tile.xCoord = x;
                    tiles.put(x, tile);
                }
                @Override
                public void removeTileEntity(int x, int y, int z) {
                    TileEntity old = tiles.remove(x);
                    if (old != null) old.invalidate();
                }
                @Override
                public boolean setBlock(int x, int y, int z, Block block, int meta, int flags) {
                    if (block == Blocks.air) removeTileEntity(x, y, z);
                    if (block == Translocator.blockTranslocator) {
                        assertNotNull(tiles.get(10), "The first support must already be installed");
                        setTileEntity(x, y, z, meta == 1 ? new TileLiquidTranslocator() : new TileItemTranslocator());
                    }
                    return true;
                }
                @Override
                public void markBlockForUpdate(int x, int y, int z) {}
                @Override
                public void notifyBlockOfNeighborChange(int x, int y, int z, Block block) {
                    if (getTileEntity(x, y, z) instanceof TileTranslocator) Translocator.blockTranslocator.onNeighborBlockChange(this, x, y, z, block);
                }
            };
            TileTranslocator source = fluid ? new TileLiquidTranslocator() : new TileItemTranslocator();
            world.setTileEntity(0, 0, 0, fluid ? new TestTank() : new TileEntityChest());
            world.setTileEntity(1, 0, 0, source);
            world.setTileEntity(2, 0, 0, chain ? new TileLiquidTranslocator() : fluid ? new TestTank() : new TileEntityChest());
            source.createAttachment(4);
            source.attachments[4].redstone = true;
            if (chain) {
                TileLiquidTranslocator child = (TileLiquidTranslocator) tiles.get(2);
                child.createAttachment(4);
                child.attachments[4].fast = true;
                child.custom_fluid_rates[4] = 512;
            } else {
                source.createAttachment(5);
                source.attachments[5].fast = true;
            }
            if (fluid) ((TileLiquidTranslocator) source).custom_fluid_rates[4] = 128;
            MMState state = new MMState();
            state.manipulator = tool;
            state.config.coordA = new Location(world, 0, 0, 0);
            state.config.coordB = new Location(world, 2, 0, 0);
            state.config.coordC = new Location(world, 10, 0, 0);
            class Move extends PendingMove {
                boolean protectedTarget;

                Move(EntityPlayer player, MMState config) {
                    super(player, config, tool.tier);
                    initMoves();
                }

                @Override
                public boolean isEditable(World w, int x, int y, int z, boolean placement) { return x != 11 || !protectedTarget; }
            }
            Move move = new Move(player(world), state);
            assertTrue(PendingMove.isAttached(world, 1, 0, 0));
            ItemStack stack = new ItemStack(state.manipulator);
            ProxiedWorld proxy = new ProxiedWorld(world);
            BlockSpec chest = BlockSpec.fromBlock(null, world, 0, 0, 0);
            assertEquals(PendingMove.MoveResult.NO_POWER, move.tryMove(stack, world, proxy, state.config.coordA, chest, state.config.coordC, BlockSpec.air()));
            assertTrue(source.attachments[4].redstone);
            state.manipulator.charge(stack, 1000000, Integer.MAX_VALUE, true, false);
            move.protectedTarget = true;
            assertEquals(PendingMove.MoveResult.BLOCKED, move.tryMove(stack, world, proxy, state.config.coordA, chest, state.config.coordC, BlockSpec.air()));
            assertTrue(source.attachments[4].redstone);
            assertEquals(1000000, tool.getCharge(stack));
            move.protectedTarget = false;
            move.player.setPosition(-118, 0, 0);
            assertEquals(PendingMove.MoveResult.BLOCKED, move.tryMove(stack, world, proxy, state.config.coordA, chest, state.config.coordC, BlockSpec.air()));
            assertEquals(1000000, tool.getCharge(stack));
            assertTrue(source.attachments[4].redstone);
            move.player.setPosition(0, 0, 0);
            for (int x : new int[] { 0, 2 }) {
                if (x == 2) move = new Move(move.player, state);
                ItemStack expected = stack.copy();
                if (x == 2) assertTrue(move.tryConsumePlacementPower(expected, move.moveCost(world, state.config.coordB, chest)));
                assertEquals(PendingMove.MoveResult.MOVED, move.tryMove(stack, world, proxy, new Location(world, x, 0, 0), chest,
                    new Location(world, x + 10, 0, 0), BlockSpec.air()));
                if (x == 2) assertEquals(tool.getCharge(expected), tool.getCharge(stack));
                world.notifyBlockOfNeighborChange(1, 0, 0, Blocks.air);
                world.notifyBlockOfNeighborChange(11, 0, 0, Blocks.air);
                TileTranslocator moved = (TileTranslocator) tiles.get(11);
                moved.updateEntity();
                if (x == 0 && !chain) source.updateEntity();
                assertTrue(moved.attachments[4].redstone);
                if (fluid) assertEquals(128, ((TileLiquidTranslocator) moved).custom_fluid_rates[4]);
                if (chain) {
                    TileLiquidTranslocator child = (TileLiquidTranslocator) tiles.get(12);
                    child.updateEntity();
                    assertTrue(child.attachments[4].fast);
                    assertEquals(512, child.custom_fluid_rates[4]);
                    assertNull(tiles.get(1));
                    assertNull(tiles.get(2));
                    assertTrue(move.pendingItems.isEmpty());
                    break;
                }
                if (x == 0) {
                    assertNull(moved.attachments[5]);
                    assertTrue(source.attachments[5].fast);
                    assertNull(source.attachments[4]);
                } else {
                    assertTrue(moved.attachments[5].fast);
                    assertNull(tiles.get(1));
                }
                assertTrue(move.pendingItems.isEmpty());
            }
        }

        }

        private static void checkSurvivalPlacement(AbstractBuildable builder, Map<Integer, TileEntity> tiles, Map<Integer, TileEntity> supports, PendingBlock needsRedstone,
            PendingBlock returnsRedstone) {
            MMState state = builder.state;
            EntityPlayer player = builder.player;
            World world = player.worldObj;
            ItemMatterManipulator tool = state.manipulator;
            TileEntity donor = tiles.get(16);
            ItemStack stack = new ItemStack(tool);
            BlockSpec stone = new BlockSpec().setObject(Blocks.stone, 0);
            PendingBlock support = stone.instantiate(0, 10, 0, 0);
            List<PendingBlock> batch = Arrays.asList(support, stone.instantiate(0, 11, 0, 0));
            assertEquals(0, builder.affordablePlacements(stack, world, batch));
            double cost = builder.placementCost(world, support);
            tool.charge(stack, cost, Integer.MAX_VALUE, true, false);
            assertEquals(1, builder.affordablePlacements(stack, world, batch));
            assertFalse(builder.tryConsumePlacementPower(stack, cost + 1));
            assertEquals(cost, tool.getCharge(stack));
            assertTrue(builder.tryConsumePlacementPower(stack, cost));
            assertEquals(0, tool.getCharge(stack));

            class Scheduled extends FSMBuild {
                Scheduled(AbstractBuildable build, ItemStack item, PendingBlock... blocks) {
                    super(build.state, build.player, item, build.tier);
                    buildable = build;
                    pendingBlocks = new ArrayDeque<>(Arrays.asList(blocks));
                    pooled = new BlockSpec();
                    proxiedWorld = new ProxiedWorld(world);
                    applyContext = new FSMBuildApplyContext(stack);
                    wirelessLinkFixer = new WirelessLinkFixer(state);
                }

                void runBatch() {
                    resetBudget();
                    initToPlace();
                    while (!timeToExtract()) getToPlace();
                    extractItems();
                    while (!toPlace.isEmpty()) assertTrue(placeBlock());
                    postPlace();
                }

                void checkPowerFailure() {
                    runBatch();
                    assertEquals(3, getRemainingAmount());
                    assertEquals(support, pendingBlocks.getFirst());
                    assertEquals(needsRedstone, pendingBlocks.getLast());
                }
            }
            Scheduled scheduled = new Scheduled(builder, stack, support, batch.get(1), needsRedstone);
            scheduled.checkPowerFailure();
            scheduled.checkPowerFailure();

            List<BigItemStack> withdrawals = new ArrayList<>();
            PendingBuild direct = new PendingBuild(player, state, tool.tier, Arrays.asList(support, batch.get(1), needsRedstone)) {
                @Override
                public boolean isEditable(World w, int x, int y, int z, boolean placement) {
                    assertTrue(x == 10 || x == 11, "Do not move a dependent attachment ahead of its support");
                    return true;
                }

                @Override
                public BooleanObjectImmutablePair<List<BigItemStack>> tryConsumeItems(List<BigItemStack> items, int flags) {
                    withdrawals.addAll(items);
                    return BooleanObjectImmutablePair.of(false, Collections.emptyList());
                }
            };
            direct.tryPlaceBlocks(stack, player);
            direct.tryPlaceBlocks(stack, player);
            assertTrue(withdrawals.isEmpty());
            tool.charge(stack, cost, Integer.MAX_VALUE, true, false);
            direct.tryPlaceBlocks(stack, player);
            assertEquals(1, withdrawals.size());
            assertEquals(1, withdrawals.get(0).stackSize);
            assertEquals(cost, tool.getCharge(stack));

            tiles.remove(15);
            var plan = BlockAnalyzer.getRequiredItemsForBuild(player, state, Arrays.asList(needsRedstone, returnsRedstone), false);
            assertEquals(0L, plan.requiredItems.getOrDefault(ItemId.create(new ItemStack(Items.redstone)), 0L));
            assertEquals(1L, plan.requiredItems.get(ItemId.create(needsRedstone.getStack())));
            player.inventory.mainInventory[0] = needsRedstone.getStack();
            tool.charge(stack, 1000000, Integer.MAX_VALUE, true, false);
            PendingBuild reuse = new PendingBuild(player, state, tool.tier, Arrays.asList(needsRedstone, returnsRedstone)) {
                @Override
                public boolean isEditable(World w, int x, int y, int z, boolean placement) { return true; }

                @Override
                public void playSounds() {}
            };
            double before = tool.getCharge(stack);
            reuse.tryPlaceBlocks(stack, player);
            assertNull(tiles.get(15));
            assertEquals(before, tool.getCharge(stack));
            reuse.tryPlaceBlocks(stack, player);
            assertFalse(((TileItemTranslocator) tiles.get(16)).attachments[2].redstone);
            assertTrue(((TileItemTranslocator) tiles.get(15)).attachments[2].redstone);
            assertTrue(tool.getCharge(stack) < before);

            tiles.remove(15);
            tiles.put(16, donor);
            player.inventory.mainInventory[0] = needsRedstone.getStack();
            Scheduled scheduledReuse = new Scheduled(builder, stack, needsRedstone, returnsRedstone);
            scheduledReuse.runBatch();
            scheduledReuse.runBatch();
            assertEquals(0, scheduledReuse.getRemainingAmount());
            assertFalse(((TileItemTranslocator) tiles.get(16)).attachments[2].redstone);
            assertTrue(((TileItemTranslocator) tiles.get(15)).attachments[2].redstone);

            tiles.remove(15);
            player.inventory.mainInventory[0] = needsRedstone.getStack();
            Scheduled shortage = new Scheduled(builder, stack, needsRedstone, returnsRedstone);
            shortage.runBatch();
            shortage.runBatch();
            assertEquals(0, shortage.getRemainingAmount());
            assertNull(tiles.get(15));

            PendingBlock attachment = returnsRedstone.clone();
            attachment.x = 15;
            PendingBlock chest = new BlockSpec().setObject(Blocks.chest, 0).instantiate(0, 15, 0, -1);
            supports.remove(15);
            player.inventory.mainInventory[0] = attachment.getStack();
            Scheduled delayed = new Scheduled(builder, stack, chest, attachment);
            delayed.runBatch();
            delayed.runBatch();
            assertEquals(2, delayed.getRemainingAmount());
            supports.put(15, new TileEntityChest());
            delayed.runBatch();
            assertNotNull(tiles.get(15));

            tiles.remove(15);
            supports.remove(15);
            player.inventory.mainInventory[0] = attachment.getStack();
            PendingBuild delayedDirect = new PendingBuild(player, state, tool.tier, Arrays.asList(chest, attachment)) {
                @Override
                public boolean isEditable(World w, int x, int y, int z, boolean placement) { return true; }

                @Override
                public void playSounds() {}
            };
            delayedDirect.tryPlaceBlocks(stack, player);
            delayedDirect.tryPlaceBlocks(stack, player);
            assertNull(tiles.get(15));
            supports.put(15, new TileEntityChest());
            delayedDirect.tryPlaceBlocks(stack, player);
            assertNotNull(tiles.get(15));
        }

        private static ModContainer addMod(Map<String, ModContainer> mods, String id) {
            ModMetadata metadata = new ModMetadata();
            metadata.modId = metadata.name = id;
            ModContainer mod = new DummyModContainer(metadata);
            mods.put(id, mod);
            return mod;
        }

        private static void setField(Class<?> type, Object instance, String name, Object value) throws ReflectiveOperationException {
            Field field = type.getDeclaredField(name);
            field.setAccessible(true);
            field.set(instance, value);
        }

        private static TileConduitBundle addLockedConduit(World world, Map<Integer, TileConduitBundle> bundles, int x, Fluid fluid) {
            TileConduitBundle bundle = new TileConduitBundle();
            bundle.xCoord = x;
            bundle.setWorldObj(world);
            bundles.put(x, bundle);
            LiquidConduit conduit = new LiquidConduit();
            NBTTagCompound lock = new NBTTagCompound();
            lock.setBoolean("fluidLocked", true);
            lock.setTag("tank", new FluidStack(fluid, 0).writeToNBT(new NBTTagCompound()));
            conduit.readFromNBT(lock, TileConduitBundle.NBT_VERSION);
            bundle.addConduit(conduit);
            return bundle;
        }
    }

    @Test
    void detachingABasicFluidConduitRequiresRoomInTheNeighbor() {
        assertFalse(EnderIOAnalysisResult.canLoseLiquidConnection(2, 400));
        assertTrue(EnderIOAnalysisResult.canLoseLiquidConnection(2, 250));
        assertFalse(EnderIOAnalysisResult.canLoseLiquidConnection(1, 1));
    }

    @Test
    void missingPumpLeavesFluidAttachmentWithoutUpgrade() {
        Map<ItemStack, Integer> previous = GTCompat.pumpCoverRates;
        Boolean wasLoaded = Translocator.isGT5uNHLoaded;
        try {
            GTCompat.pumpCoverRates = new HashMap<>();
            Item pump = new Item();
            GTCompat.pumpCoverRates.put(new ItemStack(pump), 128);
            Translocator.isGT5uNHLoaded = true;
            TileLiquidTranslocator existing = new TileLiquidTranslocator();
            TileLiquidTranslocator replacement = new TileLiquidTranslocator();
            replacement.createAttachment(2);
            replacement.custom_fluid_rates[2] = 128;
            RecordingContext context = new RecordingContext();
            context.succeed = false;
            new TranslocatorAnalysisResult().installPumps(context, existing, replacement);
            assertEquals(0, replacement.custom_fluid_rates[2]);
            assertEquals(1, context.warnings);
            assertTrue(context.refunded.isEmpty());

            replacement.custom_fluid_rates[2] = 128;
            context.succeed = true;
            new TranslocatorAnalysisResult().installPumps(context, existing, replacement);
            assertEquals(128, replacement.custom_fluid_rates[2]);

            existing.createAttachment(5);
            existing.custom_fluid_rates[5] = 128;
            context.succeed = false;
            new TranslocatorAnalysisResult().installPumps(context, existing, replacement);
            assertEquals(128, replacement.custom_fluid_rates[2]);
            assertEquals(1, context.warnings);
            assertTrue(context.refunded.isEmpty());

            List<ItemStack> drops = new ArrayList<>();
            TranslocatorAnalysisResult.collectPumpDrops(existing, drops);
            assertEquals(1, drops.size());
            assertEquals(pump, drops.get(0).getItem());

            TranslocatorAnalysisResult plan = new TranslocatorAnalysisResult();
            plan.liquid = true;
            plan.data = new NBTTagCompound();
            plan.data.setTag("atmt2", replacement.attachments[2].write(new NBTTagCompound()));
            context.succeed = true;
            assertTrue(plan.getRequiredItemsForNewBlock(context));
            assertEquals(1, requested(context, pump));
        } finally {
            GTCompat.pumpCoverRates = previous;
            Translocator.isGT5uNHLoaded = wasLoaded;
        }
    }

    @Test
    void fluidPasteInstallsTheAttachmentInTheWorldWithoutAMissingPump() {
        TestWorld world = new TestWorld();
        RecordingContext context = new RecordingContext() {

            @Override
            public TileEntity getTileEntity() { return world.destination; }

            @Override
            public World getWorld() { return world; }
        };
        TranslocatorAnalysisResult source = new TranslocatorAnalysisResult();
        source.liquid = true;
        source.data = new NBTTagCompound();
        NBTTagCompound north = new NBTTagCompound();
        north.setBoolean("invert_redstone", true);
        north.setInteger("custom_fluid_rate", 128);
        source.data.setTag("atmt2", north);

        assertTrue(source.reserveForPlacement(context));
        assertTrue(source.apply(context));
        assertTrue(source.finishPlacement(context));
        assertNotNull(world.destination.attachments[2]);
        assertTrue(world.destination.attachments[2].invert_redstone);
        assertEquals(0, world.destination.custom_fluid_rates[2]);
        assertEquals(1, context.warnings);
    }

    private static class TestWorld extends World {

        TileLiquidTranslocator destination = new TileLiquidTranslocator();
        final TileLiquidTranslocator tank = new TileLiquidTranslocator();

        TestWorld() {
            this(null);
        }

        TestWorld(WorldProvider provider) {
            super(null, "copy-test", provider, new WorldSettings(0, WorldSettings.GameType.SURVIVAL, false, false, WorldType.DEFAULT), new Profiler());
        }

        @Override
        protected IChunkProvider createChunkProvider() { throw new AssertionError("Test world should not load chunks"); }

        @Override
        protected int func_152379_p() { return 0; }

        @Override
        public Entity getEntityByID(int id) { return null; }

        @Override
        public boolean blockExists(int x, int y, int z) { return x == 0 && y == 0 && (z == 0 || z == -1); }

        @Override
        public Block getBlock(int x, int y, int z) { return Blocks.air; }

        @Override
        public int getBlockMetadata(int x, int y, int z) { return 1; }

        @Override
        public TileEntity getTileEntity(int x, int y, int z) { return z == -1 ? tank : destination; }

        @Override
        public void setTileEntity(int x, int y, int z, TileEntity tile) { destination = (TileLiquidTranslocator) tile; }

        @Override
        public void markTileEntityChunkModified(int x, int y, int z, TileEntity tile) {}

        @Override
        public void notifyBlocksOfNeighborChange(int x, int y, int z, Block block) {}
    }

    @Test
    void allCopiedAttachmentsRequireSupport() {
        TranslocatorAnalysisResult result = new TranslocatorAnalysisResult();
        result.data = new NBTTagCompound();
        result.data.setTag("atmt2", new NBTTagCompound());
        result.data.setTag("atmt5", new NBTTagCompound());
        assertFalse(result.hasSupport(side -> side != ForgeDirection.EAST));
        assertTrue(result.hasSupport(side -> side == ForgeDirection.NORTH || side == ForgeDirection.EAST));
    }

    @Test
    void missingComponentsAreNotReservedAndCancelledReservationIsRefundedOnce() {
        Item base = new Item();
        Item modifier = new Item();
        TranslocatorAnalysisResult source = translocatorWithTwoAttachments(base, modifier);
        RecordingContext context = new RecordingContext();
        context.succeed = false;
        assertFalse(source.reserveForPlacement(context));
        assertTrue(context.refunded.isEmpty());

        context.succeed = true;
        assertTrue(source.reserveForPlacement(context));
        assertFalse(source.finishPlacement(context));
        assertEquals(3, context.refunded.size());
        assertTrue(source.finishPlacement(context));
        assertEquals(3, context.refunded.size());
    }

    @Test
    void newTranslocatorPlanLeavesOneBaseItemToNormalBlockPlacement() {
        Item base = new Item();
        Item modifier = new Item();
        TranslocatorAnalysisResult source = translocatorWithTwoAttachments(base, modifier);
        RecordingContext context = new RecordingContext();

        assertTrue(source.getRequiredItemsForNewBlock(context));
        assertEquals(1, requested(context, base));
        assertEquals(2, requested(context, modifier));
        assertTrue(context.refunded.isEmpty());
        assertEquals(4, source.materials.size());

        context.succeed = false;
        assertFalse(source.getRequiredItemsForNewBlock(context));
        assertTrue(context.refunded.isEmpty());
    }

    @Test
    void existingTranslocatorPlanCreditsOnlyInstalledAttachments() {
        Item base = new Item();
        Item modifier = new Item();
        TranslocatorAnalysisResult source = translocatorWithTwoAttachments(base, modifier);
        RecordingContext context = new RecordingContext() {
            @Override
            public World getWorld() { return null; }
        };
        source.data = new NBTTagCompound();
        TileItemTranslocator tile = new TileItemTranslocator();
        context.tile = tile;

        assertTrue(source.getRequiredItemsForExistingBlock(context));
        assertEquals(2, requested(context, base));
        assertEquals(2, requested(context, modifier));

        tile.attachments[3] = tile.new ItemAttachment(3) {
            @Override
            public Collection<ItemStack> getDrops() {
                return Collections.singletonList(new ItemStack(base));
            }
        };
        assertTrue(source.getRequiredItemsForExistingBlock(context));
        assertEquals(1, requested(context, base));
        assertEquals(2, requested(context, modifier));
        assertTrue(context.refunded.isEmpty());
    }

    private static TranslocatorAnalysisResult translocatorWithTwoAttachments(Item base, Item modifier) {
        TranslocatorAnalysisResult result = new TranslocatorAnalysisResult();
        // Native attachment drops list the base translocator first, followed by its modifiers.
        for (Item item : new Item[] { base, modifier, base, modifier }) {
            PortableItemStack material = new PortableItemStack();
            material.itemStack = new ItemStack(item);
            result.materials.add(material);
        }
        return result;
    }

    private static long requested(RecordingInventory inventory, Item item) {
        return inventory.requested.stream().filter(stack -> stack.item == item).mapToLong(stack -> stack.stackSize).sum();
    }

    @Test
    void replacementReusesExistingComponentsAndCoalescesMissingRequests() {
        RecordingInventory inventory = new RecordingInventory();
        Item item = new Item();
        ItemStack existing = new ItemStack(item, 3);
        ItemStack required = new ItemStack(item, 2);
        assertTrue(inventory.tryReplaceItems(Arrays.asList(required, new ItemStack(item)), Arrays.asList(existing)));
        assertTrue(inventory.requested.isEmpty());
        assertTrue(inventory.refunded.isEmpty());
        assertEquals(3, existing.stackSize);
        assertEquals(2, required.stackSize);

        inventory.tryReplaceItems(
            Arrays.asList(new ItemStack(item), new ItemStack(item)),
            Collections.emptyList()
        );
        assertEquals(1, inventory.requested.size());
        assertEquals(2, inventory.requested.get(0).stackSize);
    }

    @Test
    void replacementDoesNotReuseDifferentNbtOrRefundWhenConsumptionFails() {
        RecordingInventory inventory = new RecordingInventory();
        Item item = new Item();
        ItemStack oldComponent = new ItemStack(item);
        NBTTagCompound oldTag = new NBTTagCompound();
        oldTag.setString("filter", "old");
        oldComponent.setTagCompound(oldTag);
        ItemStack required = new ItemStack(item);
        NBTTagCompound newTag = new NBTTagCompound();
        newTag.setString("filter", "new");
        required.setTagCompound(newTag);

        inventory.succeed = false;
        assertFalse(inventory.tryReplaceItems(Arrays.asList(required), Arrays.asList(oldComponent)));
        assertEquals(1, inventory.requested.size());
        assertTrue(ItemStack.areItemStackTagsEqual(required, inventory.requested.get(0).getItemStack()));
        assertTrue(inventory.refunded.isEmpty());
        assertEquals(1, oldComponent.stackSize);
    }

    @Test
    void translocatorMirrorKeepsFiltersAndDoesNotModifyTheOriginal() {
        TranslocatorAnalysisResult source = new TranslocatorAnalysisResult();
        source.data = new NBTTagCompound();
        NBTTagCompound attachment = new NBTTagCompound();
        attachment.setBoolean("fast", true);
        NBTTagCompound filters = new NBTTagCompound();
        filters.setString("item", "filter configuration");
        attachment.setTag("filters", filters);
        source.data.setTag("atmt5", attachment);
        TranslocatorAnalysisResult copy = source.clone();
        Transform mirror = new Transform();
        mirror.flipX = true;
        copy.transform(mirror);
        assertTrue(source.data.hasKey("atmt5"));
        assertFalse(copy.data.hasKey("atmt5"));
        assertEquals(attachment, copy.data.getCompoundTag("atmt4"));
        copy.data.getCompoundTag("atmt4").setBoolean("fast", false);
        assertTrue(attachment.getBoolean("fast"));
    }

    @Test
    void translocatorCopyKeepsSettingsAndIgnoresRuntimeOrUnknownTags() {
        NBTTagCompound source = new NBTTagCompound();
        source.setBoolean("fast", true);
        source.setBoolean("powering", true);
        source.setInteger("custom_fluid_rate", 128);
        source.setString("unknown", "not a setting");
        NBTTagCompound copied = TranslocatorAnalysisResult.copyAttachmentSettings(source);
        assertTrue(copied.getBoolean("fast"));
        assertEquals(128, copied.getInteger("custom_fluid_rate"));
        assertFalse(copied.hasKey("powering"));
        assertFalse(copied.hasKey("unknown"));
    }

    private static class RecordingInventory implements IPseudoInventory {

        boolean succeed = true;
        List<BigItemStack> requested = Collections.emptyList();
        List<BigItemStack> refunded = new ArrayList<>();

        @Override
        public BooleanObjectImmutablePair<List<BigItemStack>> tryConsumeItems(List<BigItemStack> items, int flags) {
            assertEquals(0, flags);
            requested = items;
            return BooleanObjectImmutablePair.of(succeed, succeed ? items : null);
        }

        @Override
        public void givePlayerItems(List<BigItemStack> items) {
            refunded.addAll(items);
        }

        @Override
        public void givePlayerFluids(List<BigFluidStack> fluids) {
            throw new AssertionError("No fluids should be involved in component accounting");
        }
    }

    private static class RecordingContext extends RecordingInventory implements IBlockApplyContext {

        TileEntity tile;
        int warnings;

        @Override
        public boolean tryConsumeItems(ItemStack... items) {
            requested = new ArrayList<>();
            for (ItemStack item : items) requested.add(record(item));
            return succeed;
        }

        @Override
        public void givePlayerItems(ItemStack... items) {
            for (ItemStack item : items) refunded.add(record(item));
        }

        private BigItemStack record(ItemStack item) {
            BigItemStack stack = new BigItemStack();
            stack.item = item.getItem();
            stack.stackSize = item.stackSize;
            return stack;
        }

        @Override
        public TileEntity getTileEntity() { return tile; }

        @Override
        public World getWorld() { throw new AssertionError("Material planning must not modify the world"); }

        @Override
        public int getX() { return 0; }

        @Override
        public int getY() { return 0; }

        @Override
        public int getZ() { return 0; }

        @Override
        public EntityPlayer getRealPlayer() { return null; }

        @Override
        public MMConfig getConfig() { return null; }

        @Override
        public boolean tryApplyAction(double complexity) { return true; }

        @Override
        public void warn(IChatComponent message) { warnings++; }

        @Override
        public void error(IChatComponent message) { throw new AssertionError(message); }
    }
}
