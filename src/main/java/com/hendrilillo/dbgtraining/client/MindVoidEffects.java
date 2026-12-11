package com.hendrilillo.dbgtraining.client;

import com.hendrilillo.dbgtraining.DbgTraining;
import com.hendrilillo.dbgtraining.mental.MentalManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.DimensionSpecialEffects;
import net.minecraft.client.renderer.FogRenderer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterDimensionSpecialEffectsEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;

/**
 * The look of the mind void: black sky, black floor, and a faint band of light along the
 * horizon so you can still tell where the ground ends. Fog is pushed far out and kept
 * black so the floor fades into that line.
 */
public final class MindVoidEffects extends DimensionSpecialEffects {

    private static final float RADIUS = 100f;
    private static final int SEGMENTS = 64;

    public MindVoidEffects() {
        super(Float.NaN, false, SkyType.NONE, false, false);
    }

    @Override
    public Vec3 getBrightnessDependentFogColor(Vec3 color, float brightness) {
        return Vec3.ZERO;
    }

    @Override
    public boolean isFoggyAt(int x, int z) {
        return false;
    }

    @Override
    public boolean renderClouds(ClientLevel level, int ticks, float partialTick, PoseStack poseStack,
                                double camX, double camY, double camZ, Matrix4f projectionMatrix) {
        return true;
    }

    @Override
    public boolean renderSnowAndRain(ClientLevel level, int ticks, float partialTick, net.minecraft.client.renderer.LightTexture lightTexture,
                                     double camX, double camY, double camZ) {
        return true;
    }

    @Override
    public boolean tickRain(ClientLevel level, int ticks, Camera camera) {
        return true;
    }

    /** Black sky with a soft glowing band at eye level all the way round: the horizon. */
    @Override
    public boolean renderSky(ClientLevel level, int ticks, float partialTick, PoseStack poseStack, Camera camera,
                             Matrix4f projectionMatrix, boolean isFoggy, Runnable setupFog) {
        RenderSystem.depthMask(false);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        Matrix4f m = poseStack.last().pose();
        BufferBuilder buf = Tesselator.getInstance().getBuilder();
        buf.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        // Two strips: fading up from the line and fading down from it.
        band(buf, m, 0f, 9f, 0.55f, 0f);
        band(buf, m, -6f, 0f, 0f, 0.55f);
        band(buf, m, -0.6f, 0.6f, 0.9f, 0.9f);
        Tesselator.getInstance().end();
        RenderSystem.disableBlend();
        RenderSystem.depthMask(true);
        return true;
    }

    private static void band(BufferBuilder buf, Matrix4f m, float y0, float y1, float a0, float a1) {
        float r = 0.62f;
        float g = 0.70f;
        float b = 0.92f;
        for (int i = 0; i < SEGMENTS; i++) {
            double t0 = i * Math.PI * 2 / SEGMENTS;
            double t1 = (i + 1) * Math.PI * 2 / SEGMENTS;
            float x0 = (float) Math.cos(t0) * RADIUS;
            float z0 = (float) Math.sin(t0) * RADIUS;
            float x1 = (float) Math.cos(t1) * RADIUS;
            float z1 = (float) Math.sin(t1) * RADIUS;
            buf.vertex(m, x0, y0, z0).color(r, g, b, a0).endVertex();
            buf.vertex(m, x0, y1, z0).color(r, g, b, a1).endVertex();
            buf.vertex(m, x1, y1, z1).color(r, g, b, a1).endVertex();
            buf.vertex(m, x1, y0, z1).color(r, g, b, a0).endVertex();
        }
    }

    @Mod.EventBusSubscriber(modid = DbgTraining.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class Registration {
        private Registration() { }

        @SubscribeEvent
        public static void onRegister(RegisterDimensionSpecialEffectsEvent event) {
            event.register(new ResourceLocation(DbgTraining.MOD_ID, "mind_void"), new MindVoidEffects());
        }
    }

    @Mod.EventBusSubscriber(modid = DbgTraining.MOD_ID, value = Dist.CLIENT)
    public static final class Fog {
        private Fog() { }

        private static boolean inVoid() {
            Minecraft mc = Minecraft.getInstance();
            return mc.level != null && mc.level.dimension() == MentalManager.MIND_VOID;
        }

        @SubscribeEvent
        public static void onFogColor(ViewportEvent.ComputeFogColor event) {
            if (inVoid()) {
                event.setRed(0f);
                event.setGreen(0f);
                event.setBlue(0f);
            }
        }

        /** Far fog: the floor stays visible a long way and only melts into the black near the horizon. */
        @SubscribeEvent
        public static void onFog(ViewportEvent.RenderFog event) {
            if (inVoid() && event.getMode() == FogRenderer.FogMode.FOG_TERRAIN) {
                float far = event.getFarPlaneDistance();
                event.setNearPlaneDistance(far * 0.45f);
                event.setFarPlaneDistance(far);
                event.setCanceled(true);
            }
        }
    }
}
