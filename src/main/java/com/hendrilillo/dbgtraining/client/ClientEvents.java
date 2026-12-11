package com.hendrilillo.dbgtraining.client;

import com.hendrilillo.dbgtraining.DbgTraining;
import com.hendrilillo.dbgtraining.network.Net;
import com.hendrilillo.dbgtraining.network.Packets;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Client-only: the menu key, camera shake under heavy strain, and cleanup on leaving a world. */
@Mod.EventBusSubscriber(modid = DbgTraining.MOD_ID, value = Dist.CLIENT)
public final class ClientEvents {

    /** Default O — Dragon Block Galactic 0.2.0 doesn't use it. */
    public static final KeyMapping OPEN_MENU = new KeyMapping("key.dbgtraining.open_menu",
            InputConstants.KEY_O, "key.categories.dbgtraining");

    private ClientEvents() { }

    @Mod.EventBusSubscriber(modid = DbgTraining.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class ModBus {
        private ModBus() { }

        @SubscribeEvent
        public static void onKeys(RegisterKeyMappingsEvent event) {
            event.register(OPEN_MENU);
        }
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        var hang = ClientHooks.hangAnchor;
        var me = net.minecraft.client.Minecraft.getInstance().player;
        if (hang != null && me != null) {
            me.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
            me.fallDistance = 0f;
            me.setPos(hang);
        } else if (me == null) {
            ClientHooks.hangAnchor = null;
        }
        // Session dropped without an end message (death, server cleanup): give the camera back.
        if (me != null && !(net.minecraft.client.Minecraft.getInstance().screen instanceof TrainingMinigameScreen)
                && ClientAnimState.get(me.getUUID()) == null) {
            ClientHooks.hangAnchor = null;
            ClientHooks.restoreCamera();
        }
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        while (OPEN_MENU.consumeClick()) {
            if (mc.player != null && mc.screen == null) {
                Net.CHANNEL.sendToServer(new Packets.OpenMenuC2S());
            }
        }
    }

    /** A small tremor of the camera while you strain under heavy gravity/weight. */
    @SubscribeEvent
    public static void onCamera(ViewportEvent.ComputeCameraAngles event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || !(mc.screen instanceof TrainingMinigameScreen)) {
            return;
        }
        ClientAnimState.Entry e = ClientAnimState.get(mc.player.getUUID());
        if (e == null || e.strain < 0.25f) {
            return;
        }
        double t = (mc.player.tickCount + event.getPartialTick()) * 1.7;
        float amp = (e.strain - 0.25f) * 1.2f;
        event.setRoll(event.getRoll() + (float) Math.sin(t) * amp);
        event.setPitch(event.getPitch() + (float) Math.cos(t * 1.3) * amp * 0.5f);
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        ClientAnimState.clear();
        ClientHooks.lastStatus = null;
        ClientHooks.hangAnchor = null;
        ClientHooks.restoreCamera();
    }

    @SubscribeEvent
    public static void onRespawn(ClientPlayerNetworkEvent.Clone event) {
        ClientAnimState.clear();
        ClientHooks.hangAnchor = null;
        ClientHooks.restoreCamera();
    }
}
