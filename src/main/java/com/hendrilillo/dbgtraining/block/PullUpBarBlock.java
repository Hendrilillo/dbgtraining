package com.hendrilillo.dbgtraining.block;

import com.hendrilillo.dbgtraining.training.TrainingManager;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * A 1x1 pull-up bar segment that joins up with its neighbours into a bar as long as you
 * like. Each end of the run is either a mounting plate (against a wall, so the bar sticks
 * out of it) or a free end; free ends with ground below get a post down to the floor
 * (drawn by PullUpBarRenderer, since it can reach several blocks down).
 *
 * Place it two blocks above the floor. Using it hangs you from the bar (no floor needed)
 * and starts pull-ups.
 */
public class PullUpBarBlock extends BaseEntityBlock {

    public enum End implements StringRepresentable {
        BAR, WALL, FREE;

        @Override
        public String getSerializedName() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    public static final EnumProperty<Direction.Axis> AXIS = BlockStateProperties.HORIZONTAL_AXIS;
    public static final EnumProperty<End> NEG = EnumProperty.create("neg", End.class);
    public static final EnumProperty<End> POS = EnumProperty.create("pos", End.class);

    private static final VoxelShape BAR_X = Block.box(0, 3.5, 6.5, 16, 6.5, 9.5);
    private static final VoxelShape BAR_Z = Block.box(6.5, 3.5, 0, 9.5, 6.5, 16);
    private static final VoxelShape PLATE_W = Block.box(0, 0.5, 4, 1.5, 9.5, 12);
    private static final VoxelShape PLATE_E = Block.box(14.5, 0.5, 4, 16, 9.5, 12);
    private static final VoxelShape PLATE_N = Block.box(4, 0.5, 0, 12, 9.5, 1.5);
    private static final VoxelShape PLATE_S = Block.box(4, 0.5, 14.5, 12, 9.5, 16);

    public PullUpBarBlock(Properties props) {
        super(props);
        registerDefaultState(stateDefinition.any().setValue(AXIS, Direction.Axis.X).setValue(NEG, End.FREE).setValue(POS, End.FREE));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(AXIS, NEG, POS);
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new PullUpBarBlockEntity(pos, state);
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        boolean x = state.getValue(AXIS) == Direction.Axis.X;
        VoxelShape shape = x ? BAR_X : BAR_Z;
        if (state.getValue(NEG) == End.WALL) {
            shape = Shapes.or(shape, x ? PLATE_W : PLATE_N);
        }
        if (state.getValue(POS) == End.WALL) {
            shape = Shapes.or(shape, x ? PLATE_E : PLATE_S);
        }
        return shape;
    }

    static Direction negDir(Direction.Axis axis) {
        return axis == Direction.Axis.X ? Direction.WEST : Direction.NORTH;
    }

    private static End endType(BlockGetter level, BlockPos pos, Direction.Axis axis, Direction dir) {
        BlockPos np = pos.relative(dir);
        BlockState n = level.getBlockState(np);
        if (n.getBlock() instanceof PullUpBarBlock && n.getValue(AXIS) == axis) {
            return End.BAR;
        }
        return n.isFaceSturdy(level, np, dir.getOpposite()) ? End.WALL : End.FREE;
    }

    private BlockState withEnds(BlockState state, BlockGetter level, BlockPos pos) {
        Direction.Axis axis = state.getValue(AXIS);
        Direction neg = negDir(axis);
        return state.setValue(NEG, endType(level, pos, axis, neg)).setValue(POS, endType(level, pos, axis, neg.getOpposite()));
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        Level level = ctx.getLevel();
        BlockPos pos = ctx.getClickedPos();
        Direction face = ctx.getClickedFace();
        Direction.Axis axis = null;
        // Carry on an existing bar first.
        for (Direction d : Direction.Plane.HORIZONTAL) {
            BlockState n = level.getBlockState(pos.relative(d));
            if (n.getBlock() instanceof PullUpBarBlock && n.getValue(AXIS) == d.getAxis()) {
                axis = d.getAxis();
                break;
            }
        }
        if (axis == null) {
            // Against a wall: the bar sticks straight out of it. Otherwise: across your view.
            axis = face.getAxis().isHorizontal() ? face.getAxis() : ctx.getHorizontalDirection().getClockWise().getAxis();
        }
        return withEnds(defaultBlockState().setValue(AXIS, axis), level, pos);
    }

    @Override
    public BlockState updateShape(BlockState state, Direction dir, BlockState neighbor, LevelAccessor level, BlockPos pos,
                                  BlockPos neighborPos) {
        if (dir.getAxis() == state.getValue(AXIS)) {
            return withEnds(state, level, pos);
        }
        return state;
    }

    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (hand != InteractionHand.MAIN_HAND) {
            return InteractionResult.PASS;
        }
        if (level.isClientSide) {
            return InteractionResult.SUCCESS;
        }
        if (!(player instanceof ServerPlayer sp)) {
            return InteractionResult.PASS;
        }
        Vec3 hang = new Vec3(pos.getX() + 0.5, pos.getY() - 1.75, pos.getZ() + 0.5);
        if (sp.position().distanceToSqr(hang) > 16.0) {
            return InteractionResult.PASS;
        }
        // Room to hang: the two blocks under the bar must be free.
        if (!level.getBlockState(pos.below()).getCollisionShape(level, pos.below()).isEmpty()
                || !level.getBlockState(pos.below(2)).getCollisionShape(level, pos.below(2)).isEmpty()) {
            sp.displayClientMessage(Component.translatable("refuse.dbgtraining.bar_space").withStyle(ChatFormatting.RED), true);
            return InteractionResult.CONSUME;
        }
        // One player per bar segment.
        if (TrainingManager.hangOccupied(sp, hang)) {
            sp.displayClientMessage(Component.translatable("refuse.dbgtraining.bar_taken").withStyle(ChatFormatting.RED), true);
            return InteractionResult.CONSUME;
        }
        float yaw = Direction.fromAxisAndDirection(state.getValue(AXIS) == Direction.Axis.X ? Direction.Axis.Z : Direction.Axis.X,
                Direction.AxisDirection.POSITIVE).toYRot();
        // Face the bar side the player is already on.
        Vec3 look = sp.getLookAngle();
        if (state.getValue(AXIS) == Direction.Axis.X ? look.z < 0 : look.x < 0) {
            yaw += 180f;
        }
        sp.setYRot(yaw);
        sp.setYHeadRot(yaw);
        TrainingManager.startHanging(sp, hang);
        return InteractionResult.CONSUME;
    }

    @Override
    public BlockState rotate(BlockState state, Rotation rotation) {
        if (rotation == Rotation.CLOCKWISE_90 || rotation == Rotation.COUNTERCLOCKWISE_90) {
            Direction.Axis axis = state.getValue(AXIS) == Direction.Axis.X ? Direction.Axis.Z : Direction.Axis.X;
            return state.setValue(AXIS, axis).setValue(NEG, state.getValue(POS)).setValue(POS, state.getValue(NEG));
        }
        return state;
    }
}
