package com.hendrilillo.dbgtraining.block;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/** No data: only here so PullUpBarRenderer can draw the floor posts, which may reach several blocks down. */
public class PullUpBarBlockEntity extends BlockEntity {

    public PullUpBarBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlocks.PULL_UP_BAR_BE.get(), pos, state);
    }

    @Override
    public AABB getRenderBoundingBox() {
        return new AABB(worldPosition.offset(-1, -5, -1), worldPosition.offset(2, 2, 2));
    }
}
