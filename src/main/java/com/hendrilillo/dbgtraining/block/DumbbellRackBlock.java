package com.hendrilillo.dbgtraining.block;

import com.hendrilillo.dbgtraining.item.DumbbellItem;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import java.util.List;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * A two-tier dumbbell rack. Starts empty; use a dumbbell on it to set it on the nearest free
 * spot, use it with an empty hand to take the dumbbell nearest to where you clicked.
 */
public class DumbbellRackBlock extends BaseEntityBlock {

    public static final DirectionProperty FACING = HorizontalDirectionalBlock.FACING;
    /** Joined to a rack facing the same way on its left / right (seen from the front): the frame there opens up. */
    public static final BooleanProperty LEFT = BooleanProperty.create("left");
    public static final BooleanProperty RIGHT = BooleanProperty.create("right");

    /** What sits in each slot, so the block model itself shows it (no block entity rendering needed). */
    public enum Held implements StringRepresentable {
        NONE, LIGHT, MEDIUM, HEAVY, LEGENDARY;

        @Override
        public String getSerializedName() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }

        public static Held of(ItemStack stack) {
            if (stack.isEmpty()) {
                return NONE;
            }
            if (stack.is(com.hendrilillo.dbgtraining.item.ModItems.LIGHT_DUMBBELL.get())) {
                return LIGHT;
            }
            if (stack.is(com.hendrilillo.dbgtraining.item.ModItems.MEDIUM_DUMBBELL.get())) {
                return MEDIUM;
            }
            if (stack.is(com.hendrilillo.dbgtraining.item.ModItems.HEAVY_DUMBBELL.get())) {
                return HEAVY;
            }
            return stack.is(com.hendrilillo.dbgtraining.item.ModItems.LEGENDARY_DUMBBELL.get()) ? LEGENDARY : NONE;
        }
    }

    public static final EnumProperty<Held> SLOT0 = EnumProperty.create("slot0", Held.class);
    public static final EnumProperty<Held> SLOT1 = EnumProperty.create("slot1", Held.class);
    public static final EnumProperty<Held> SLOT2 = EnumProperty.create("slot2", Held.class);
    public static final EnumProperty<Held> SLOT3 = EnumProperty.create("slot3", Held.class);
    public static final List<EnumProperty<Held>> SLOT_PROPS = List.of(SLOT0, SLOT1, SLOT2, SLOT3);
    private static final VoxelShape SHAPE_NS = Block.box(0, 0, 1, 16, 14, 15);
    private static final VoxelShape SHAPE_EW = Block.box(1, 0, 0, 15, 14, 16);

    /** Slot centres in the rack's own frame (facing north, x across, z depth), in block units. */
    public static final double[][] SLOT_POS = {
            {4.5 / 16, 6.5 / 16, 5.0 / 16}, {11.5 / 16, 6.5 / 16, 5.0 / 16},
            {4.5 / 16, 11.5 / 16, 11.0 / 16}, {11.5 / 16, 11.5 / 16, 11.0 / 16}};

    public DumbbellRackBlock(Properties props) {
        super(props);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(LEFT, false).setValue(RIGHT, false)
                .setValue(SLOT0, Held.NONE).setValue(SLOT1, Held.NONE).setValue(SLOT2, Held.NONE).setValue(SLOT3, Held.NONE));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, LEFT, RIGHT, SLOT0, SLOT1, SLOT2, SLOT3);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        BlockState state = defaultBlockState().setValue(FACING, ctx.getHorizontalDirection().getOpposite());
        return connect(state, ctx.getLevel(), ctx.getClickedPos());
    }

    /** The model's left side (its west side when facing north) is the facing turned counter-clockwise. */
    private static Direction leftOf(BlockState state) {
        return state.getValue(FACING).getCounterClockWise();
    }

    private static boolean joins(BlockState self, BlockState other) {
        return other.getBlock() instanceof DumbbellRackBlock && other.getValue(FACING) == self.getValue(FACING);
    }

    private static BlockState connect(BlockState state, LevelAccessor level, BlockPos pos) {
        Direction left = leftOf(state);
        return state.setValue(LEFT, joins(state, level.getBlockState(pos.relative(left))))
                .setValue(RIGHT, joins(state, level.getBlockState(pos.relative(left.getOpposite()))));
    }

    @Override
    public BlockState updateShape(BlockState state, Direction dir, BlockState neighbor, LevelAccessor level, BlockPos pos, BlockPos neighborPos) {
        if (dir.getAxis() == leftOf(state).getAxis()) {
            return connect(state, level, pos);
        }
        return state;
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return state.getValue(FACING).getAxis() == Direction.Axis.Z ? SHAPE_NS : SHAPE_EW;
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new DumbbellRackBlockEntity(pos, state);
    }

    /** Where a world point falls in the rack's own (north-facing) frame. */
    private static Vec3 local(BlockState state, BlockPos pos, Vec3 hit) {
        double x = hit.x - pos.getX();
        double z = hit.z - pos.getZ();
        return switch (state.getValue(FACING)) {
            case SOUTH -> new Vec3(1 - x, hit.y - pos.getY(), 1 - z);
            case WEST -> new Vec3(1 - z, hit.y - pos.getY(), x);
            case EAST -> new Vec3(z, hit.y - pos.getY(), 1 - x);
            default -> new Vec3(x, hit.y - pos.getY(), z);
        };
    }

    private static int nearestSlot(Vec3 local, DumbbellRackBlockEntity rack, boolean wantFilled) {
        int best = -1;
        double bestD = Double.MAX_VALUE;
        for (int i = 0; i < DumbbellRackBlockEntity.SLOTS; i++) {
            if (rack.get(i).isEmpty() == wantFilled) {
                continue;
            }
            double[] p = SLOT_POS[i];
            double d = local.distanceToSqr(p[0], p[1], p[2]);
            if (d < bestD) {
                bestD = d;
                best = i;
            }
        }
        return best;
    }

    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (!(level.getBlockEntity(pos) instanceof DumbbellRackBlockEntity rack)) {
            return InteractionResult.PASS;
        }
        ItemStack held = player.getItemInHand(hand);
        Vec3 local = local(state, pos, hit.getLocation());
        if (held.getItem() instanceof DumbbellItem) {
            int slot = nearestSlot(local, rack, false);
            if (slot < 0) {
                return InteractionResult.PASS;
            }
            if (!level.isClientSide) {
                rack.set(slot, held.split(1));
                level.playSound(null, pos, SoundEvents.CHAIN_PLACE, SoundSource.BLOCKS, 1f, 0.8f);
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        if (held.isEmpty() && hand == InteractionHand.MAIN_HAND) {
            int slot = nearestSlot(local, rack, true);
            if (slot < 0) {
                return InteractionResult.PASS;
            }
            if (!level.isClientSide) {
                player.setItemInHand(hand, rack.get(slot).copy());
                rack.set(slot, ItemStack.EMPTY);
                level.playSound(null, pos, SoundEvents.CHAIN_HIT, SoundSource.BLOCKS, 1f, 1.1f);
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        return InteractionResult.PASS;
    }

    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
        if (!state.is(newState.getBlock()) && level.getBlockEntity(pos) instanceof DumbbellRackBlockEntity rack) {
            Containers.dropContents(level, pos, rack.items());
        }
        super.onRemove(state, level, pos, newState, moved);
    }

    @Override
    public BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }


    @Override
    public BlockState mirror(BlockState state, Mirror mirror) {
        return state.rotate(mirror.getRotation(state.getValue(FACING)));
    }
}
