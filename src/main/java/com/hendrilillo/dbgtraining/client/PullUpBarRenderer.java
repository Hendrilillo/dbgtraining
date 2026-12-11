package com.hendrilillo.dbgtraining.client;

import com.hendrilillo.dbgtraining.DbgTraining;
import com.hendrilillo.dbgtraining.block.ModBlocks;
import com.hendrilillo.dbgtraining.block.PullUpBarBlock;
import com.hendrilillo.dbgtraining.block.PullUpBarBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;

/**
 * Draws the floor posts of a pull-up bar: at each free end with ground within four blocks
 * below, a metal post with a gold collar and a dark foot plate, down to the floor. Ends
 * with no ground below stay bare (a bar sticking out of a wall).
 */
public class PullUpBarRenderer implements BlockEntityRenderer<PullUpBarBlockEntity> {

    private static final ResourceLocation METAL = new ResourceLocation("dbgalactic", "block/fabricator_metal");
    private static final ResourceLocation DARK = new ResourceLocation("dbgalactic", "block/fabricator_metal_dark");
    private static final ResourceLocation GOLD = new ResourceLocation("dbgalactic", "block/fabricator_gold");
    private static final int MAX_DROP = 4;

    public PullUpBarRenderer(BlockEntityRendererProvider.Context ctx) { }

    @Override
    public boolean shouldRenderOffScreen(PullUpBarBlockEntity be) {
        return true;
    }

    @Override
    public void render(PullUpBarBlockEntity be, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        Level level = be.getLevel();
        BlockState state = be.getBlockState();
        if (level == null || !(state.getBlock() instanceof PullUpBarBlock)) {
            return;
        }
        Direction.Axis axis = state.getValue(PullUpBarBlock.AXIS);
        if (state.getValue(PullUpBarBlock.NEG) == PullUpBarBlock.End.FREE) {
            post(be.getBlockPos(), level, pose, buffers, axis, false);
        }
        if (state.getValue(PullUpBarBlock.POS) == PullUpBarBlock.End.FREE) {
            post(be.getBlockPos(), level, pose, buffers, axis, true);
        }
    }

    /** Height (relative to the bar block's bottom) of the floor below, or NaN if none close enough. */
    private static double floorBelow(Level level, BlockPos pos) {
        for (int d = 1; d <= MAX_DROP; d++) {
            BlockPos p = pos.below(d);
            VoxelShape shape = level.getBlockState(p).getCollisionShape(level, p);
            if (!shape.isEmpty()) {
                return -d + shape.max(Direction.Axis.Y);
            }
        }
        return Double.NaN;
    }

    private void post(BlockPos pos, Level level, PoseStack pose, MultiBufferSource buffers, Direction.Axis axis, boolean positive) {
        double floor = floorBelow(level, pos);
        if (Double.isNaN(floor)) {
            return;
        }
        var atlas = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS);
        VertexConsumer vc = buffers.getBuffer(RenderType.entityCutoutNoCull(InventoryMenu.BLOCK_ATLAS));
        // Post sits just inside the end of the block, centred on the bar.
        float a0 = positive ? 13.5f / 16 : 0.5f / 16;
        float a1 = a0 + 2f / 16;
        float c0 = 6.5f / 16;
        float c1 = 9.5f / 16;
        float top = 3.5f / 16;
        float bottom = (float) floor;
        int light = LevelRenderer.getLightColor(level, pos.below(Math.max(1, (int) Math.ceil(-floor) - 1)));
        pose.pushPose();
        box(pose, vc, atlas.apply(METAL), axis, a0, bottom + 1f / 16, c0, a1, top, c1, light);
        float fa0 = positive ? 13f / 16 : 0f;
        box(pose, vc, atlas.apply(GOLD), axis, fa0, top - 1.5f / 16, 6f / 16, fa0 + 3f / 16, top + 3.5f / 16, 10f / 16, light);
        box(pose, vc, atlas.apply(DARK), axis, fa0, bottom, 3f / 16, fa0 + 3f / 16, bottom + 1f / 16, 13f / 16, light);
        box(pose, vc, atlas.apply(GOLD), axis, a0 - 0.5f / 16, bottom + 1f / 16, c0 - 0.5f / 16, a1 + 0.5f / 16, bottom + 2.5f / 16,
                c1 + 0.5f / 16, light);
        pose.popPose();
    }

    /** A textured box; (a, c) are along / across the bar, so it works for either axis. */
    private static void box(PoseStack pose, VertexConsumer vc, TextureAtlasSprite sprite, Direction.Axis axis,
                            float a0, float y0, float c0, float a1, float y1, float c1, int light) {
        float x0 = axis == Direction.Axis.X ? a0 : c0;
        float x1 = axis == Direction.Axis.X ? a1 : c1;
        float z0 = axis == Direction.Axis.X ? c0 : a0;
        float z1 = axis == Direction.Axis.X ? c1 : a1;
        Matrix4f m = pose.last().pose();
        var n = pose.last().normal();
        float u0 = sprite.getU0();
        float u1 = sprite.getU1();
        float v0 = sprite.getV0();
        float v1 = sprite.getV1();
        // Repeat the texture along tall faces instead of stretching it.
        float vSpan = Math.min(1f, y1 - y0);
        float vb = sprite.getV(16 * vSpan);
        quad(vc, m, n, x0, y0, z0, x1, y0, z0, x1, y1, z0, x0, y1, z0, u0, v0, u1, vb, light, 0, 0, -1);
        quad(vc, m, n, x1, y0, z1, x0, y0, z1, x0, y1, z1, x1, y1, z1, u0, v0, u1, vb, light, 0, 0, 1);
        quad(vc, m, n, x0, y0, z1, x0, y0, z0, x0, y1, z0, x0, y1, z1, u0, v0, u1, vb, light, -1, 0, 0);
        quad(vc, m, n, x1, y0, z0, x1, y0, z1, x1, y1, z1, x1, y1, z0, u0, v0, u1, vb, light, 1, 0, 0);
        quad(vc, m, n, x0, y1, z0, x1, y1, z0, x1, y1, z1, x0, y1, z1, u0, v0, u1, v1, light, 0, 1, 0);
        quad(vc, m, n, x0, y0, z1, x1, y0, z1, x1, y0, z0, x0, y0, z0, u0, v0, u1, v1, light, 0, -1, 0);
    }

    private static void quad(VertexConsumer vc, Matrix4f m, org.joml.Matrix3f n,
                             float ax, float ay, float az, float bx, float by, float bz,
                             float cx, float cy, float cz, float dx, float dy, float dz,
                             float u0, float v0, float u1, float v1, int light, float nx, float ny, float nz) {
        // Corners are given bottom-left, bottom-right, top-right, top-left (seen from outside).
        vertex(vc, m, n, ax, ay, az, u0, v1, light, nx, ny, nz);
        vertex(vc, m, n, bx, by, bz, u1, v1, light, nx, ny, nz);
        vertex(vc, m, n, cx, cy, cz, u1, v0, light, nx, ny, nz);
        vertex(vc, m, n, dx, dy, dz, u0, v0, light, nx, ny, nz);
    }

    private static void vertex(VertexConsumer vc, Matrix4f m, org.joml.Matrix3f n, float x, float y, float z, float u, float v,
                               int light, float nx, float ny, float nz) {
        vc.vertex(m, x, y, z).color(255, 255, 255, 255).uv(u, v).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light)
                .normal(n, nx, ny, nz).endVertex();
    }

    @Mod.EventBusSubscriber(modid = DbgTraining.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class Registration {
        private Registration() { }

        @SubscribeEvent
        public static void onRegister(EntityRenderersEvent.RegisterRenderers event) {
            event.registerBlockEntityRenderer(ModBlocks.PULL_UP_BAR_BE.get(), PullUpBarRenderer::new);
        }
    }
}
