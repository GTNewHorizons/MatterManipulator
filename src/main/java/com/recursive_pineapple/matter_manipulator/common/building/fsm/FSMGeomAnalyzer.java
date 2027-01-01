package com.recursive_pineapple.matter_manipulator.common.building.fsm;

import java.util.Iterator;
import java.util.List;
import java.util.Random;

import net.minecraft.world.World;

import com.gtnewhorizon.structurelib.util.XSTR;
import com.recursive_pineapple.matter_manipulator.common.building.BlockSpec;
import com.recursive_pineapple.matter_manipulator.common.building.ImmutableBlockSpec;
import com.recursive_pineapple.matter_manipulator.common.building.PendingBlock;
import com.recursive_pineapple.matter_manipulator.common.items.manipulator.Location;
import com.recursive_pineapple.matter_manipulator.common.items.manipulator.MMConfig;
import com.recursive_pineapple.matter_manipulator.common.items.manipulator.MMState;
import com.recursive_pineapple.matter_manipulator.common.utils.scheduler.FSM;
import com.recursive_pineapple.matter_manipulator.common.utils.voxels.CubeIterator;
import com.recursive_pineapple.matter_manipulator.common.utils.voxels.CylinderIterator;
import com.recursive_pineapple.matter_manipulator.common.utils.voxels.LineIterator;
import com.recursive_pineapple.matter_manipulator.common.utils.voxels.ShapeIterator;
import com.recursive_pineapple.matter_manipulator.common.utils.voxels.SphereIterator;

import org.joml.Vector3i;

public class FSMGeomAnalyzer extends FSM<FSMGeomAnalyzer.State, FSMGeomAnalyzer> {

    public enum State {

        CHECK_VALIDITY,
        INIT_RANDOM,
        INIT_VOXELS,
        PROCESS_VOXEL,
        INIT_BLOCK_ITERATOR,
        PROCESS_BLOCK,
        FINISH;

        public static class NAMES {

            public static final String CHECK_VALIDITY = "CHECK_VALIDITY";
            public static final String INIT_RANDOM = "INIT_RANDOM";
            public static final String INIT_VOXELS = "INIT_VOXELS";
            public static final String PROCESS_VOXEL = "PROCESS_VOXEL";
            public static final String INIT_BLOCK_ITERATOR = "INIT_BLOCK_ITERATOR";
            public static final String PROCESS_BLOCK = "PROCESS_BLOCK";
            public static final String FINISH = "FINISH";
        }
    }

    public final MMState state;
    public final World world;
    public final List<PendingBlock> blocks;

    protected XSTR rng;
    protected Iterator<Vector3i> voxelIterator;
    protected Iterator<PendingBlock> blockIterator;

    public FSMGeomAnalyzer(MMState state, World world, List<PendingBlock> blocks) {
        super(State.CHECK_VALIDITY, State.FINISH);

        this.state = state;
        this.world = world;
        this.blocks = blocks;
    }

    @FSM.Transition(from = State.NAMES.CHECK_VALIDITY, to = State.NAMES.FINISH)
    protected boolean invalidCoordinates() {
        if (!Location.areCompatible(state.config.coordA, state.config.coordB) || !state.config.coordA.isInWorld(world)) return true;
        if (state.config.shape.requiresD() && !Location.areCompatible(state.config.coordA, state.config.coordD)) return true;
        return state.config.shape.requiresC() && (!Location.areCompatible(state.config.coordA, state.config.coordC) || !state.config.coordA.isInWorld(world));
    }

    @FSM.Transition(from = State.NAMES.CHECK_VALIDITY, to = State.NAMES.INIT_RANDOM)
    protected boolean validCoordinates() {
        return !invalidCoordinates();
    }

    @FSM.Event(State.NAMES.INIT_RANDOM)
    protected boolean initRandom() {
        rng = new XSTR(state.config.hashCode());
        return true;
    }

    @FSM.Transition(from = State.NAMES.INIT_RANDOM, to = State.NAMES.INIT_VOXELS)
    protected boolean randomInitialized() {
        return rng != null;
    }

    @FSM.Event(State.NAMES.INIT_VOXELS)
    protected boolean initVoxels() {
        int x1 = state.config.coordA.x;
        int y1 = state.config.coordA.y;
        int z1 = state.config.coordA.z;
        int x2 = state.config.coordB.x;
        int y2 = state.config.coordB.y;
        int z2 = state.config.coordB.z;

        int minX = Math.min(x1, x2);
        int minY = Math.min(y1, y2);
        int minZ = Math.min(z1, z2);
        int maxX = Math.max(x1, x2);
        int maxY = Math.max(y1, y2);
        int maxZ = Math.max(z1, z2);

        voxelIterator = switch (state.config.shape) {
            case LINE -> new LineIterator(x1, y1, z1, x2, y2, z2);
            case CUBE -> new CubeIterator(minX, minY, minZ, maxX, maxY, maxZ);
            case SPHERE -> new SphereIterator(minX, minY, minZ, maxX, maxY, maxZ);
            case CYLINDER -> new CylinderIterator(
                state.config.coordA.toVec(),
                state.config.coordB.toVec(),
                state.config.coordC.toVec()
            );
            case CONE, PYRAMID, TORUS, POLYGON_TUBE, PLANE, TRIANGLE, TETRAHEDRON -> createShapeIterator(state.config);
        };

        return true;
    }

    @FSM.Transition(from = State.NAMES.INIT_VOXELS, to = State.NAMES.PROCESS_VOXEL)
    protected boolean voxelsInitialized() {
        return voxelIterator != null;
    }

    @FSM.Event(State.NAMES.PROCESS_VOXEL)
    protected boolean processVoxel() {
        if (!voxelIterator.hasNext()) return true;

        Vector3i voxel = voxelIterator.next();

        if (voxelIterator instanceof LineIterator) {
            blocks.add(state.config.edges.get(rng).instantiate(state.config.coordA.worldId, voxel.x, voxel.y, voxel.z));
        } else if (voxelIterator instanceof CubeIterator cube) {
            int insideCount = cube.getInsideCount(voxel);

            ImmutableBlockSpec spec = switch (insideCount) {
                case 0 -> state.config.corners.get(rng);
                case 1 -> state.config.edges.get(rng);
                case 2 -> state.config.faces.get(rng);
                case 3 -> state.config.volumes.get(rng);
                default -> BlockSpec.AIR;
            };

            blocks.add(spec.instantiate(state.config.coordA.worldId, voxel.x, voxel.y, voxel.z).setOrders(insideCount, insideCount));
        } else if (voxelIterator instanceof SphereIterator sphere) {
            int order = sphere.getOrder(voxel);
            ImmutableBlockSpec spec = state.config.volumes.get(rng);

            blocks.add(spec.instantiate(state.config.coordA.worldId, voxel.x, voxel.y, voxel.z).setOrders(order, order));
        } else if (voxelIterator instanceof CylinderIterator cylinder) {
            int order = cylinder.getOrder(voxel);
            ImmutableBlockSpec spec = state.config.volumes.get(rng);
            int renderOrder = order == 2 ? 2 : order == 1 ? 1 : 0;
            int buildOrder = order == 2 ? 0 : order == 1 ? 1 : 2;

            blocks.add(spec.instantiate(state.config.coordA.worldId, voxel.x, voxel.y, voxel.z).setOrders(renderOrder, buildOrder));
        } else if (voxelIterator instanceof ShapeIterator shape) {
            blocks.add(getBlock(shape, voxel, state.config, rng));
        }

        return true;
    }

    @FSM.Transition(from = State.NAMES.PROCESS_VOXEL, to = State.NAMES.INIT_BLOCK_ITERATOR)
    protected boolean voxelsComplete() {
        return !voxelIterator.hasNext();
    }

    @FSM.Event(State.NAMES.INIT_BLOCK_ITERATOR)
    protected boolean initBlockIterator() {
        blockIterator = blocks.iterator();
        return true;
    }

    @FSM.Transition(from = State.NAMES.INIT_BLOCK_ITERATOR, to = State.NAMES.PROCESS_BLOCK)
    protected boolean initializedBlockIterator() {
        return blockIterator != null;
    }

    @FSM.Event(State.NAMES.PROCESS_BLOCK)
    protected boolean processBlock() {
        if (!blockIterator.hasNext()) return true;

        PendingBlock block = blockIterator.next();
        Vector3i voxel = new Vector3i(block.x, block.y, block.z);

        if (voxelIterator instanceof SphereIterator sphere) {
            int order = sphere.getOrder(voxel);
            if (order == 0) {
                block.spec = state.config.faces.get(rng);
            }
        } else if (voxelIterator instanceof CylinderIterator cylinder) {
            int order = cylinder.getOrder(voxel);

            ImmutableBlockSpec spec = switch (order) {
                case 0 -> state.config.faces.get(rng);
                case 1 -> state.config.edges.get(rng);
                case 2 -> null;
                default -> null;
            };

            if (spec != null) block.spec = spec;
        }

        return true;
    }

    @FSM.Transition(from = State.NAMES.PROCESS_BLOCK, to = State.NAMES.FINISH)
    protected boolean blocksComplete() {
        return !blockIterator.hasNext();
    }

    public static ShapeIterator createShapeIterator(MMConfig config) {
        return ShapeIterator.create(
            config.shape,
            config.coordA.toVec(),
            config.coordB.toVec(),
            config.coordC.toVec(),
            config.shape.requiresD() ? config.coordD.toVec() : null,
            config.shapeSides,
            config.shapeRotation
        );
    }

    /** @param voxel the block {@link ShapeIterator#next()} returned last */
    public static PendingBlock getBlock(ShapeIterator shape, Vector3i voxel, MMConfig config, Random rng) {
        int order = shape.getOrder(voxel);
        ImmutableBlockSpec spec = switch (order) {
            case 0 -> config.corners.get(rng);
            case 1 -> config.edges.get(rng);
            case 2 -> config.faces.get(rng);
            default -> config.volumes.get(rng);
        };
        boolean isCornerOrEdge = order <= 1;
        int renderOrder = isCornerOrEdge ? 1 : 2;
        int buildOrder = isCornerOrEdge ? 1 : 0;

        return spec.instantiate(config.coordA.worldId, voxel.x, voxel.y, voxel.z).setOrders(renderOrder, buildOrder);
    }
}
