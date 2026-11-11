package com.rustinv;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

/**
 * Look of a building piece. Wooden and stone walls use the 3D models (models/build/wall_wood.json, wall_stone.json,
 * one 1x1 tile each, repeated 3x3). Everything else is still a plain box with a block texture per tier
 * (placeholder until more models exist): wood = spruce planks, stone = cobblestone, metal = iron block.
 */
public class BuildPieceRenderer extends EntityRenderer<BuildPieceEntity> {
    public static final ResourceLocation WALL_WOOD = new ResourceLocation(RustInventoryMod.MODID, "build/wall_wood");
    public static final ResourceLocation WALL_STONE = new ResourceLocation(RustInventoryMod.MODID, "build/wall_stone");
    private static final ResourceLocation[] TIER_TEX = {
            new ResourceLocation("minecraft", "block/spruce_planks"),
            new ResourceLocation("minecraft", "block/cobblestone"),
            new ResourceLocation("minecraft", "block/iron_block")};

    public BuildPieceRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
    }

    public static TextureAtlasSprite sprite(ResourceLocation rl) {
        return Minecraft.getInstance().getTextureAtlas(TextureAtlas.LOCATION_BLOCKS).apply(rl);
    }

    @Override
    public void render(BuildPieceEntity e, float yaw, float partial, PoseStack ps, MultiBufferSource buf, int light) {
        AABB b = e.localBox();
        if (b.maxX - b.minX <= 0.0D) {
            return;
        }
        int tier = Math.max(0, Math.min(2, e.tier()));
        if (e.kind() == BuildPiece.WALL && tier < 2) {
            BakedModel bm = Minecraft.getInstance().getModelManager().getModel(tier == 0 ? WALL_WOOD : WALL_STONE);
            if (bm != null && bm != Minecraft.getInstance().getModelManager().getMissingModel()) {
                VertexConsumer vc = buf.getBuffer(RenderType.entityCutoutNoCull(TextureAtlas.LOCATION_BLOCKS));
                // the entity stands at the bottom centre of the wall; the wall is 3 wide and 3 high
                ps.pushPose();
                ps.mulPose(Axis.YP.rotationDegrees(90.0F * e.rot()));
                for (int i = 0; i < 3; i++) {
                    for (int j = 0; j < 3; j++) {
                        ps.pushPose();
                        ps.translate(-1.5D + i, j, -0.5D);
                        Minecraft.getInstance().getItemRenderer().renderModelLists(bm, ItemStack.EMPTY, light,
                                OverlayTexture.NO_OVERLAY, ps, vc);
                        ps.popPose();
                    }
                }
                ps.popPose();
                return;
            }
        }
        VertexConsumer vc = buf.getBuffer(RenderType.entityCutout(TextureAtlas.LOCATION_BLOCKS));
        boxQuads(vc, ps.last(), b, sprite(TIER_TEX[tier]), 255, 255, 255, 255, light);
    }

    /** the six faces of a box; the whole sprite is stretched over every face (placeholder look) */
    public static void boxQuads(VertexConsumer vc, PoseStack.Pose pose, AABB b, TextureAtlasSprite sp, int r, int g,
            int bl, int a, int light) {
        Matrix4f m = pose.pose();
        Matrix3f n = pose.normal();
        float x0 = (float) b.minX;
        float y0 = (float) b.minY;
        float z0 = (float) b.minZ;
        float x1 = (float) b.maxX;
        float y1 = (float) b.maxY;
        float z1 = (float) b.maxZ;
        face(vc, m, n, sp, r, g, bl, a, light, 0, -1, 0, x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1);
        face(vc, m, n, sp, r, g, bl, a, light, 0, 1, 0, x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0);
        face(vc, m, n, sp, r, g, bl, a, light, 0, 0, -1, x0, y0, z0, x0, y1, z0, x1, y1, z0, x1, y0, z0);
        face(vc, m, n, sp, r, g, bl, a, light, 0, 0, 1, x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1);
        face(vc, m, n, sp, r, g, bl, a, light, -1, 0, 0, x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0);
        face(vc, m, n, sp, r, g, bl, a, light, 1, 0, 0, x1, y0, z0, x1, y1, z0, x1, y1, z1, x1, y0, z1);
    }

    private static void face(VertexConsumer vc, Matrix4f m, Matrix3f n, TextureAtlasSprite sp, int r, int g, int b,
            int a, int light, float nx, float ny, float nz, float ax, float ay, float az, float bx, float by,
            float bz, float cx, float cy, float cz, float dx, float dy, float dz) {
        float u0 = sp.getU0();
        float u1 = sp.getU1();
        float v0 = sp.getV0();
        float v1 = sp.getV1();
        vert(vc, m, n, ax, ay, az, u0, v1, r, g, b, a, light, nx, ny, nz);
        vert(vc, m, n, bx, by, bz, u1, v1, r, g, b, a, light, nx, ny, nz);
        vert(vc, m, n, cx, cy, cz, u1, v0, r, g, b, a, light, nx, ny, nz);
        vert(vc, m, n, dx, dy, dz, u0, v0, r, g, b, a, light, nx, ny, nz);
    }

    private static void vert(VertexConsumer vc, Matrix4f m, Matrix3f n, float x, float y, float z, float u, float v,
            int r, int g, int b, int a, int light, float nx, float ny, float nz) {
        vc.vertex(m, x, y, z).color(r, g, b, a).uv(u, v).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light)
                .normal(n, nx, ny, nz).endVertex();
    }

    @Override
    public ResourceLocation getTextureLocation(BuildPieceEntity e) {
        return TextureAtlas.LOCATION_BLOCKS;
    }
}
