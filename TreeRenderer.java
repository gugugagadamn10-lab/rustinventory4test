package com.rustinv;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.ModelEvent;
import net.minecraftforge.client.model.data.ModelData;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;

/**
 * Draws a tree: all the blocks of its model as one cached list of quads (the crown is only a picture), the fall
 * animation (the whole tree turns around its base) and the X marker on the trunk where a hit gives double wood.
 */
public class TreeRenderer extends EntityRenderer<TreeEntity> {
    private static final ResourceLocation MARK = new ResourceLocation(RustInventoryMod.MODID,
            "textures/misc/tree_mark.png");

    private static final class Q {
        final BakedQuad quad;
        final int pal;
        final float shade;

        Q(BakedQuad quad, int pal, float shade) {
            this.quad = quad;
            this.pal = pal;
            this.shade = shade;
        }
    }

    private static final Map<Integer, Q[]> BAKED = new HashMap<>();

    public TreeRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        this.shadowRadius = 0.0F;
    }

    @Override
    public ResourceLocation getTextureLocation(TreeEntity e) {
        return TextureAtlas.LOCATION_BLOCKS;
    }

    @Override
    public boolean shouldRender(TreeEntity e, Frustum f, double x, double y, double z) {
        return e.isTreeActive() && super.shouldRender(e, f, x, y, z);
    }

    // ------------------------------------------------------------------------------------------ baking
    private static long key(int x, int y, int z) {
        return BlockPos.asLong(x, y, z);
    }

    private static float shadeOf(BakedQuad q) {
        if (!q.isShade()) {
            return 1.0F;
        }
        return switch (q.getDirection()) {
            case DOWN -> 0.5F;
            case UP -> 1.0F;
            case NORTH, SOUTH -> 0.8F;
            default -> 0.6F;
        };
    }

    private static BakedQuad shift(BakedQuad q, float dx, float dy, float dz) {
        int[] v = q.getVertices().clone();
        for (int i = 0; i < 4; i++) {
            int o = i * 8;
            v[o] = Float.floatToRawIntBits(Float.intBitsToFloat(v[o]) + dx);
            v[o + 1] = Float.floatToRawIntBits(Float.intBitsToFloat(v[o + 1]) + dy);
            v[o + 2] = Float.floatToRawIntBits(Float.intBitsToFloat(v[o + 2]) + dz);
        }
        return new BakedQuad(v, q.getTintIndex(), q.getDirection(), q.getSprite(), q.isShade());
    }

    private static Q[] bake(int variant) {
        TreeTypes.Type t = TreeTypes.get(variant);
        if (t == null) {
            return new Q[0];
        }
        BlockRenderDispatcher d = Minecraft.getInstance().getBlockRenderer();
        RandomSource rnd = RandomSource.create(42L);
        int[] b = t.blocks;
        Map<Long, Integer> occ = new HashMap<>();
        for (int i = 0; i < b.length; i += 4) {
            occ.put(key(b[i], b[i + 1], b[i + 2]), b[i + 3]);
        }
        Direction[] dirs = {null, Direction.DOWN, Direction.UP, Direction.NORTH, Direction.SOUTH, Direction.WEST,
                Direction.EAST};
        List<Q> out = new ArrayList<>();
        for (int i = 0; i < b.length; i += 4) {
            int x = b[i];
            int y = b[i + 1];
            int z = b[i + 2];
            int p = b[i + 3];
            BlockState st = t.palette[p];
            if (st == null) {
                continue;
            }
            BakedModel m = d.getBlockModel(st);
            for (Direction dir : dirs) {
                if (dir != null) {
                    Integer np = occ.get(key(x + dir.getStepX(), y + dir.getStepY(), z + dir.getStepZ()));
                    if (np != null && t.palette[np] != null
                            && t.palette[np].isSolidRender(EmptyBlockGetter.INSTANCE, BlockPos.ZERO)) {
                        continue; // hidden by a full block
                    }
                }
                rnd.setSeed(42L);
                for (BakedQuad q : m.getQuads(st, dir, rnd, ModelData.EMPTY, null)) {
                    out.add(new Q(shift(q, x - t.cx, y, z - t.cz), p, shadeOf(q)));
                }
            }
        }
        return out.toArray(new Q[0]);
    }

    private static int[] tints(TreeEntity e, TreeTypes.Type t) {
        Minecraft mc = Minecraft.getInstance();
        int[] c = new int[t.palette.length];
        BlockPos pos = e.blockPosition();
        for (int i = 0; i < c.length; i++) {
            BlockState s = t.palette[i];
            c[i] = s == null || mc.level == null ? -1 : mc.getBlockColors().getColor(s, mc.level, pos, 0);
        }
        return c;
    }

    // ------------------------------------------------------------------------------------------ drawing
    @Override
    public void render(TreeEntity e, float yaw, float partial, PoseStack ps, MultiBufferSource buf, int light) {
        if (!e.isTreeActive()) {
            return;
        }
        TreeTypes.Type t = e.type();
        Minecraft mc = Minecraft.getInstance();
        if (t == null || mc.level == null) {
            return;
        }
        Q[] qs = BAKED.computeIfAbsent(e.variant(), TreeRenderer::bake);
        if (e.tintRgb == null || e.tintRgb.length != t.palette.length) {
            e.tintRgb = tints(e, t);
        }
        int[] tint = e.tintRgb;
        // the crown is far above the entity: use the light of the middle of the tree
        int lt = light;
        BlockPos mid = BlockPos.containing(e.getX(), e.getY() + Math.min(t.h, 6), e.getZ());
        int mixed = LightTexture.pack(mc.level.getBrightness(net.minecraft.world.level.LightLayer.BLOCK, mid),
                mc.level.getBrightness(net.minecraft.world.level.LightLayer.SKY, mid));
        lt = Math.max(LightTexture.block(light), LightTexture.block(mixed)) << 4
                | Math.max(LightTexture.sky(light), LightTexture.sky(mixed)) << 20;

        ps.pushPose();
        long fs = e.fallStart();
        if (fs >= 0L) {
            float age = (mc.level.getGameTime() - fs) + partial;
            float f = Mth.clamp(age / TreeEntity.FALL_TICKS, 0.0F, 1.0F);
            float ang = 90.0F * f * f;
            float rad = e.fallYaw() * Mth.DEG_TO_RAD;
            ps.translate(0.0F, 0.45F * f * f, 0.0F);
            ps.mulPose(new Quaternionf().rotationAxis(ang * Mth.DEG_TO_RAD, Mth.sin(rad), 0.0F, -Mth.cos(rad)));
        }
        ps.mulPose(Axis.YP.rotationDegrees(e.rot() * 90.0F));
        VertexConsumer vc = buf.getBuffer(Sheets.cutoutBlockSheet());
        PoseStack.Pose pose = ps.last();
        for (Q q : qs) {
            float r = q.shade;
            float g = q.shade;
            float bl = q.shade;
            int c = tint[q.pal];
            if (q.quad.getTintIndex() >= 0 && c != -1) {
                r *= ((c >> 16) & 255) / 255.0F;
                g *= ((c >> 8) & 255) / 255.0F;
                bl *= (c & 255) / 255.0F;
            }
            vc.putBulkData(pose, q.quad, r, g, bl, lt, OverlayTexture.NO_OVERLAY);
        }
        ps.popPose();

        if (e.standing()) {
            this.renderMark(e, t, ps, buf, mc);
        }
    }

    /** the X where a hit gives double wood: only while a tool is in the hand and close enough */
    private void renderMark(TreeEntity e, TreeTypes.Type t, PoseStack ps, MultiBufferSource buf, Minecraft mc) {
        if (mc.player == null || TreeSystem.toolOf(mc.player.getMainHandItem()) == null
                || mc.player.distanceToSqr(e) > 14.0D * 14.0D) {
            return;
        }
        Vec3 cam = this.entityRenderDispatcher.camera.getPosition();
        double dx = cam.x - e.getX();
        double dz = cam.z - e.getZ();
        double len = Math.sqrt(dx * dx + dz * dz);
        if (len < 1.0E-3D) {
            return;
        }
        float rad = t.trunkRadius() + 0.04F;
        float pulse = 1.0F + 0.08F * Mth.sin((mc.level.getGameTime() % 4000L) * 0.25F);
        float size = 0.34F * pulse;
        ps.pushPose();
        ps.translate((float) (dx / len * rad), e.markY(), (float) (dz / len * rad));
        ps.mulPose(this.entityRenderDispatcher.cameraOrientation());
        VertexConsumer vc = buf.getBuffer(RenderType.entityTranslucent(MARK));
        Matrix4f m = ps.last().pose();
        Matrix3f n = ps.last().normal();
        int full = 15728880;
        vc.vertex(m, -size, -size, 0.0F).color(255, 255, 255, 255).uv(0.0F, 1.0F)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(full).normal(n, 0.0F, 0.0F, 1.0F).endVertex();
        vc.vertex(m, size, -size, 0.0F).color(255, 255, 255, 255).uv(1.0F, 1.0F)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(full).normal(n, 0.0F, 0.0F, 1.0F).endVertex();
        vc.vertex(m, size, size, 0.0F).color(255, 255, 255, 255).uv(1.0F, 0.0F)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(full).normal(n, 0.0F, 0.0F, 1.0F).endVertex();
        vc.vertex(m, -size, size, 0.0F).color(255, 255, 255, 255).uv(0.0F, 0.0F)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(full).normal(n, 0.0F, 0.0F, 1.0F).endVertex();
        ps.popPose();
    }

    @Mod.EventBusSubscriber(modid = RustInventoryMod.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class Reg {
        @SubscribeEvent
        public static void renderers(EntityRenderersEvent.RegisterRenderers e) {
            e.registerEntityRenderer(TreeSystem.TREE.get(), TreeRenderer::new);
        }

        /** the atlas sprites change on a resource reload: bake the trees again */
        @SubscribeEvent
        public static void reload(ModelEvent.BakingCompleted e) {
            BAKED.clear();
        }
    }
}
