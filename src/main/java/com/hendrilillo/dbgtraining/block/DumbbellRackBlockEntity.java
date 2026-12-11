package com.hendrilillo.dbgtraining.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** Holds up to four dumbbells; synced to clients so the rack shows what's on it. */
public class DumbbellRackBlockEntity extends BlockEntity {

    public static final int SLOTS = 4;
    private final NonNullList<ItemStack> items = NonNullList.withSize(SLOTS, ItemStack.EMPTY);

    public DumbbellRackBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlocks.DUMBBELL_RACK_BE.get(), pos, state);
    }

    public ItemStack get(int slot) {
        return items.get(slot);
    }

    public NonNullList<ItemStack> items() {
        return items;
    }

    public void set(int slot, ItemStack stack) {
        items.set(slot, stack);
        setChanged();
        if (level != null && !level.isClientSide) {
            BlockState state = getBlockState();
            if (state.getBlock() instanceof DumbbellRackBlock) {
                // The block model shows the slot (so it can't vanish client-side).
                level.setBlock(worldPosition, state.setValue(DumbbellRackBlock.SLOT_PROPS.get(slot), DumbbellRackBlock.Held.of(stack)), 3);
            }
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        ContainerHelper.saveAllItems(tag, items, true);
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        for (int i = 0; i < SLOTS; i++) {
            items.set(i, ItemStack.EMPTY);
        }
        ContainerHelper.loadAllItems(tag, items);
    }

    @Override
    public CompoundTag getUpdateTag() {
        CompoundTag tag = new CompoundTag();
        ContainerHelper.saveAllItems(tag, items, true);
        return tag;
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
