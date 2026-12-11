package com.hendrilillo.dbgtraining.item;

import com.hendrilillo.dbgtraining.DbgTraining;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class ModItems {

    public static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, DbgTraining.MOD_ID);

    public static final RegistryObject<Item> LIGHT_DUMBBELL = ITEMS.register("light_dumbbell",
            () -> new DumbbellItem(10, new Item.Properties().stacksTo(1)));
    public static final RegistryObject<Item> MEDIUM_DUMBBELL = ITEMS.register("medium_dumbbell",
            () -> new DumbbellItem(25, new Item.Properties().stacksTo(1)));
    public static final RegistryObject<Item> HEAVY_DUMBBELL = ITEMS.register("heavy_dumbbell",
            () -> new DumbbellItem(60, new Item.Properties().stacksTo(1)));
    public static final RegistryObject<Item> LEGENDARY_DUMBBELL = ITEMS.register("legendary_dumbbell",
            () -> new DumbbellItem(250, new Item.Properties().stacksTo(1).rarity(Rarity.EPIC).fireResistant()));

    private ModItems() { }

    public static void register(IEventBus modBus) {
        ITEMS.register(modBus);
        modBus.addListener(ModItems::onCreativeTab);
    }

    private static void onCreativeTab(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.TOOLS_AND_UTILITIES) {
            event.accept(LIGHT_DUMBBELL);
            event.accept(MEDIUM_DUMBBELL);
            event.accept(HEAVY_DUMBBELL);
            event.accept(LEGENDARY_DUMBBELL);
        }
    }
}
