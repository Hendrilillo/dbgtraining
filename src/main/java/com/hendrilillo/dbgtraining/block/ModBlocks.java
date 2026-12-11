package com.hendrilillo.dbgtraining.block;

import com.hendrilillo.dbgtraining.DbgTraining;
import com.hendrilillo.dbgtraining.item.ModItems;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/** The gym furniture: pull-up bar, dumbbell rack, training mat and meditation cushion. */
public final class ModBlocks {

    public static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(ForgeRegistries.BLOCKS, DbgTraining.MOD_ID);
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(ForgeRegistries.BLOCK_ENTITY_TYPES, DbgTraining.MOD_ID);

    private static BlockBehaviour.Properties metal() {
        return BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(2.5f, 6f).sound(SoundType.METAL)
                .noOcclusion().requiresCorrectToolForDrops();
    }

    private static BlockBehaviour.Properties cloth() {
        return BlockBehaviour.Properties.of().mapColor(MapColor.WOOL).strength(0.6f).sound(SoundType.WOOL).noOcclusion();
    }

    public static final RegistryObject<Block> PULL_UP_BAR = BLOCKS.register("pull_up_bar", () -> new PullUpBarBlock(metal()));
    public static final RegistryObject<Block> DUMBBELL_RACK = BLOCKS.register("dumbbell_rack", () -> new DumbbellRackBlock(metal()));
    public static final RegistryObject<Block> TRAINING_MAT = BLOCKS.register("training_mat", () -> new TrainingMatBlock(cloth()));
    public static final RegistryObject<Block> MEDITATION_CUSHION = BLOCKS.register("meditation_cushion",
            () -> new MeditationCushionBlock(cloth()));

    public static final RegistryObject<Item> PULL_UP_BAR_ITEM = ModItems.ITEMS.register("pull_up_bar",
            () -> new BlockItem(PULL_UP_BAR.get(), new Item.Properties()));
    public static final RegistryObject<Item> DUMBBELL_RACK_ITEM = ModItems.ITEMS.register("dumbbell_rack",
            () -> new BlockItem(DUMBBELL_RACK.get(), new Item.Properties()));
    public static final RegistryObject<Item> TRAINING_MAT_ITEM = ModItems.ITEMS.register("training_mat",
            () -> new BlockItem(TRAINING_MAT.get(), new Item.Properties()));
    public static final RegistryObject<Item> MEDITATION_CUSHION_ITEM = ModItems.ITEMS.register("meditation_cushion",
            () -> new BlockItem(MEDITATION_CUSHION.get(), new Item.Properties()));

    @SuppressWarnings("DataFlowIssue")
    public static final RegistryObject<BlockEntityType<PullUpBarBlockEntity>> PULL_UP_BAR_BE = BLOCK_ENTITIES.register(
            "pull_up_bar", () -> BlockEntityType.Builder.of(PullUpBarBlockEntity::new, PULL_UP_BAR.get()).build(null));

    @SuppressWarnings("DataFlowIssue")
    public static final RegistryObject<BlockEntityType<DumbbellRackBlockEntity>> DUMBBELL_RACK_BE = BLOCK_ENTITIES.register(
            "dumbbell_rack", () -> BlockEntityType.Builder.of(DumbbellRackBlockEntity::new, DUMBBELL_RACK.get()).build(null));

    private ModBlocks() { }

    public static void register(IEventBus modBus) {
        BLOCKS.register(modBus);
        BLOCK_ENTITIES.register(modBus);
        modBus.addListener(ModBlocks::onCreativeTab);
    }

    private static void onCreativeTab(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.FUNCTIONAL_BLOCKS) {
            event.accept(PULL_UP_BAR_ITEM);
            event.accept(DUMBBELL_RACK_ITEM);
            event.accept(TRAINING_MAT_ITEM);
            event.accept(MEDITATION_CUSHION_ITEM);
        }
    }
}
