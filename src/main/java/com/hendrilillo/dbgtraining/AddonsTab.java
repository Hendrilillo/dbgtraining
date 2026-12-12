package com.hendrilillo.dbgtraining;

import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

import java.util.List;

/**
 * One creative-inventory tab, "DBG Addons", for everything Hendrilillo's Dragon Block Galactic
 * addons add. Each addon registers the tab, but only one fills it (DBG Server Essentials when it
 * is installed, otherwise the first addon in the list below); the others stay empty, and an empty
 * tab is not shown, so the player sees a single tab whatever mix of addons they have.
 */
public final class AddonsTab {

    /** The addons that share the tab, in the order their items appear. The first installed one owns it. */
    private static final List<String> ADDONS = List.of("dbgessentials", "dbgtraining", "dbgcinematics", "dbgcanonaddon", "dbgvsbridge");

    public static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, "dbgtraining");

    public static final RegistryObject<CreativeModeTab> TAB = TABS.register("dbg_addons", () -> CreativeModeTab.builder()
            .title(Component.translatable("itemGroup.dbgtraining.dbg_addons"))
            .icon(AddonsTab::icon)
            .displayItems((params, out) -> {
                if (!owner()) {
                    return;
                }
                for (String addon : ADDONS) {
                    if (!ModList.get().isLoaded(addon)) {
                        continue;
                    }
                    for (Item item : ForgeRegistries.ITEMS) {
                        ResourceLocation id = ForgeRegistries.ITEMS.getKey(item);
                        if (id != null && addon.equals(id.getNamespace())) {
                            out.accept(new ItemStack(item));
                        }
                    }
                }
            })
            .build());

    private AddonsTab() { }

    public static void register(IEventBus modBus) {
        TABS.register(modBus);
    }

    /** True for the one installed addon that fills the shared tab. */
    private static boolean owner() {
        for (String addon : ADDONS) {
            if (ModList.get().isLoaded(addon)) {
                return addon.equals("dbgtraining");
            }
        }
        return false;
    }

    private static ItemStack icon() {
        for (String id : List.of("dbgtraining:legendary_dumbbell", "dbgessentials:tournament_board", "dbgessentials:community_terminal")) {
            Item item = ForgeRegistries.ITEMS.getValue(new ResourceLocation(id));
            if (item != null && item != Items.AIR) {
                return new ItemStack(item);
            }
        }
        return new ItemStack(Items.NETHER_STAR);
    }
}
