package com.hendrilillo.dbgtraining.item;

import com.blockyfy.dbgalactic.capability.KiPlayer;
import com.hendrilillo.dbgtraining.DbgTraining;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Weighs the dumbbells each player carries (anywhere in the inventory, hands included) and
 * hands the total to Dragon Block Galactic's weight. Runs on both sides so the client's own
 * view (HUD, flight animation) agrees with the server.
 */
@Mod.EventBusSubscriber(modid = DbgTraining.MOD_ID)
public final class CarriedWeight {

    /** Added to KiPlayer by KiPlayerWeightMixin. */
    public interface Holder {
        void dbgtraining$setCarriedKg(double kg);

        double dbgtraining$carriedKg();
    }

    private CarriedWeight() { }

    public static double carriedKg(Player player) {
        Inventory inv = player.getInventory();
        double kg = 0;
        for (ItemStack stack : inv.items) {
            kg += kg(stack);
        }
        for (ItemStack stack : inv.offhand) {
            kg += kg(stack);
        }
        return kg;
    }

    private static double kg(ItemStack stack) {
        return stack.getItem() instanceof DumbbellItem d ? d.kilograms() * stack.getCount() : 0;
    }

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || event.player.tickCount % 5 != 0) {
            return;
        }
        Player player = event.player;
        KiPlayer.get(player).ifPresent(ki -> {
            if (ki instanceof Holder h) {
                h.dbgtraining$setCarriedKg(carriedKg(player));
            }
        });
    }
}
