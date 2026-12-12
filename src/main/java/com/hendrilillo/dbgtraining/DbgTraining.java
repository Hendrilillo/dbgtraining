package com.hendrilillo.dbgtraining;

import com.hendrilillo.dbgtraining.item.ModItems;
import com.hendrilillo.dbgtraining.network.Net;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import org.slf4j.Logger;
import com.mojang.logging.LogUtils;

/**
 * DBG Training & Physique — a standalone addon for Dragon Block Galactic 0.2.0.
 * It never edits the base mod's data except through its public API (growth through
 * TrainingRewards, stamina/ki, the Build/Muscle sliders); the only Mixin adds this
 * addon's exercise poses to the base mod's animation picker.
 */
@Mod(DbgTraining.MOD_ID)
public final class DbgTraining {

    public static final String MOD_ID = "dbgtraining";
    public static final Logger LOGGER = LogUtils.getLogger();

    public DbgTraining() {
        IEventBus modBus = FMLJavaModLoadingContext.get().getModEventBus();
        ModLoadingContext.get().registerConfig(ModConfig.Type.COMMON, TrainingConfig.SPEC);
        com.hendrilillo.dbgtraining.block.ModBlocks.register(modBus);
        ModItems.register(modBus);
        AddonsTab.register(modBus);
        modBus.addListener(this::commonSetup);
    }

    private void commonSetup(FMLCommonSetupEvent event) {
        event.enqueueWork(Net::register);
    }
}
