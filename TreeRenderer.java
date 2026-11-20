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
        // the tree itself is made of real blocks now; the entity only draws the X on the trunk
        Minecraft mc = Minecraft.getInstance();
        if (!e.isTreeActive() || mc.level == null || !e.standing()) {
            return;
        }
        this.renderMark(e, ps, buf, mc, partial);
    }

    /**
     * The X where a hit gives double wood: a flat picture on the side of the trunk the player looks at. It appears after
     * the first hit, jumps to another place after every hit and pops up when it appears.
     */
    private void renderMark(TreeEntity e, PoseStack ps, MultiBufferSource buf, Minecraft mc, float partial) {
        long ht = e.hitTime();
        if (ht < 0L || mc.player == null || mc.level == null || mc.player.distanceToSqr(e) > 16.0D * 16.0D) {
            return;
        }
        int face = e.markFace();
        int nx = TreeEntity.NX[face];
        int nz = TreeEntity.NZ[face];
        Vec3 mp = e.markPos().subtract(e.getX(), e.getY(), e.getZ());
        Vec3 cam = this.entityRenderDispatcher.camera.getPosition();
        // the picture is flat: only seen from the side it lies on
        if ((cam.x - e.getX() - mp.x) * nx + (cam.z - e.getZ() - mp.z) * nz <= 0.0D) {
            return;
        }
        float age = (mc.level.getGameTime() - ht) + partial;
        float pop = Mth.clamp(1.0F - age / 8.0F, 0.0F, 1.0F);
        float size = 0.27F * (1.0F + 0.7F * pop * pop);
        int alpha = Math.round(255.0F * Mth.clamp(0.35F + age / 5.0F, 0.0F, 1.0F));
        float rx = nz * size;
        float rz = -nx * size;
        float px = (float) mp.x;
        float py = (float) mp.y;
        float pz = (float) mp.z;
        VertexConsumer vc = buf.getBuffer(RenderType.entityTranslucent(MARK));
        Matrix4f m = ps.last().pose();
        Matrix3f n = ps.last().normal();
        int full = 15728880;
        // top left, top right, bottom right, bottom left (seen from outside the trunk)
        vc.vertex(m, px - rx, py + size, pz - rz).color(255, 255, 255, alpha).uv(0.0F, 0.0F)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(full).normal(n, nx, 0.0F, nz).endVertex();
        vc.vertex(m, px + rx, py + size, pz + rz).color(255, 255, 255, alpha).uv(1.0F, 0.0F)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(full).normal(n, nx, 0.0F, nz).endVertex();
        vc.vertex(m, px + rx, py - size, pz + rz).color(255, 255, 255, alpha).uv(1.0F, 1.0F)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(full).normal(n, nx, 0.0F, nz).endVertex();
        vc.vertex(m, px - rx, py - size, pz - rz).color(255, 255, 255, alpha).uv(0.0F, 1.0F)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(full).normal(n, nx, 0.0F, nz).endVertex();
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
