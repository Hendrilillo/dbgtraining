package com.hendrilillo.dbgtraining.client;

import com.hendrilillo.dbgtraining.network.Packets;
import net.minecraft.client.Minecraft;

/** Client-side packet handling. Only ever loaded on the physical client. */
public final class ClientHooks {

    public static Packets.StatusS2C lastStatus;

    private ClientHooks() { }

    public static void onStatus(Packets.StatusS2C status) {
        lastStatus = status;
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof TrainingMenuScreen menu) {
            menu.refresh(status);
        } else if (status.openMenu() && !(mc.screen instanceof TrainingMinigameScreen)) {
            mc.setScreen(new TrainingMenuScreen(status));
        }
    }

    /** While hanging from a pull-up bar block: where the local player is held (no gravity). */
    public static net.minecraft.world.phys.Vec3 hangAnchor;

    /** The camera mode from before an exercise forced third person; null when not forced. */
    private static net.minecraft.client.CameraType savedCamera;

    public static void restoreCamera() {
        if (savedCamera != null) {
            Minecraft.getInstance().options.setCameraType(savedCamera);
            savedCamera = null;
        }
    }

    public static void onSession(Packets.SessionS2C session) {
        Minecraft mc = Minecraft.getInstance();
        if (session.kind() == 0) {
            var p = mc.player;
            hangAnchor = p != null && session.exercise() == com.hendrilillo.dbgtraining.training.Exercise.PULL_UPS.ordinal()
                    && p.level().getBlockState(p.blockPosition().above(2)).is(com.hendrilillo.dbgtraining.block.ModBlocks.PULL_UP_BAR.get())
                    ? p.position() : null;
            // Third person while the exercise animation plays, so you can see it.
            if (savedCamera == null) {
                savedCamera = mc.options.getCameraType();
            }
            mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK);
        } else if (session.kind() == 2) {
            hangAnchor = null;
            restoreCamera();
        }
        switch (session.kind()) {
            case 0 -> mc.setScreen(new TrainingMinigameScreen(session));
            case 1 -> {
                if (mc.screen instanceof TrainingMinigameScreen game) {
                    game.onUpdate(session);
                }
            }
            default -> {
                if (mc.screen instanceof TrainingMinigameScreen game) {
                    game.closeFromServer();
                }
            }
        }
    }

    public static void onAnim(Packets.AnimS2C anim) {
        ClientAnimState.update(anim.player(), anim.exercise(), anim.event(), anim.strain());
    }

    public static void onMentalRoster(Packets.MentalRosterS2C roster) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof MentalSelectScreen screen) {
            screen.refresh(roster);
        } else if (mc.screen == null || mc.screen instanceof TrainingMenuScreen) {
            mc.setScreen(new MentalSelectScreen(roster));
        }
    }
}
