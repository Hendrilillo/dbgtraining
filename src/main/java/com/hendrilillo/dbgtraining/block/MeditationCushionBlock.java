package com.hendrilillo.dbgtraining.block;

import com.hendrilillo.dbgtraining.network.Packets;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** A meditation cushion: using it sits you on it and opens mental training. */
public class MeditationCushionBlock extends Block {

    private static final VoxelShape SHAPE = Block.box(2, 0, 2, 14, 4, 14);

    public MeditationCushionBlock(Properties props) {
        super(props);
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return SHAPE;
    }

    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (hand != InteractionHand.MAIN_HAND) {
            return InteractionResult.PASS;
        }
        if (player instanceof ServerPlayer sp && sp.position().distanceToSqr(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5) < 9.0) {
            sp.connection.teleport(pos.getX() + 0.5, pos.getY() + 0.25, pos.getZ() + 0.5, sp.getYRot(), 0f);
            Packets.sendMentalRoster(sp);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
