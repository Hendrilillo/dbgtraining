package com.hendrilillo.dbgtraining.item;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import java.util.List;

/** Held in the main hand for the dumbbell exercise; its weight adds to difficulty and reward. */
public class DumbbellItem extends Item {

    private final double kilograms;

    public DumbbellItem(double kilograms, Properties properties) {
        super(properties);
        this.kilograms = kilograms;
    }

    public double kilograms() {
        return kilograms;
    }

    @Override
    public void appendHoverText(ItemStack stack, Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("item.dbgtraining.dumbbell.weight", (int) kilograms).withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("item.dbgtraining.dumbbell.hint").withStyle(ChatFormatting.DARK_GRAY));
        tooltip.add(Component.translatable("item.dbgtraining.dumbbell.carried").withStyle(ChatFormatting.DARK_GRAY));
    }
}
