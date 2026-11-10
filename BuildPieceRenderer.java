package com.rustinv;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.AABB;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

/**
 * PLACEHOLDER look of a building piece: plain boxes with the spruce planks texture.
 * Replace this class (or only render()) when real models exist.
 */
public class BuildPieceRenderer extends EntityRenderer<BuildPieceEntity> {
    private static final ResourceLocation PLANKS = new ResourceLocation("minecraft", "block/spruce_planks");

    public BuildPieceRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
    }

    @Override
    public void render(BuildPieceEntity e, float yaw, float partial, PoseStack ps, MultiBufferSource buf, int light) {
        AABB b = e.localBox();
        if (b.maxX - b.minX <= 0.0D) {
            return;
        }
        TextureAtlasSprite sp = Minecraft.getInstance().getTextureAtlas(TextureAtlas.LOCATION_BLOCKS).apply(PLANKS);
        VertexConsumer vc = buf.getBuffer(RenderType.entityCutout(TextureAtlas.LOCATION_BLOCKS));
        PoseStack.Pose pose = ps.last();
        Matrix4f m = pose.pose();
        Matrix3f n = pose.normal();
        float x0 = (float) b.minX;
        float y0 = (float) b.minY;
        float z0 = (float) b.minZ;
        float x1 = (float) b.maxX;
        float y1 = (float) b.maxY;
        float z1 = (float) b.maxZ;
        // the light of the block next to the piece (a piece fills its own block position)
        int l = light;
        face(vc, m, n, sp, l, 0, -1, 0, x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1);
        face(vc, m, n, sp, l, 0, 1, 0, x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0);
        face(vc, m, n, sp, l, 0, 0, -1, x0, y0, z0, x0, y1, z0, x1, y1, z0, x1, y0, z0);
        face(vc, m, n, sp, l, 0, 0, 1, x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1);
        face(vc, m, n, sp, l, -1, 0, 0, x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0);
        face(vc, m, n, sp, l, 1, 0, 0, x1, y0, z0, x1, y1, z0, x1, y1, z1, x1, y0, z1);
    }

    private static void face(VertexConsumer vc, Matrix4f m, Matrix3f n, TextureAtlasSprite sp, int light, float nx,
            float ny, float nz, float ax, float ay, float az, float bx, float by, float bz, float cx, float cy,
            float cz, float dx, float dy, float dz) {
        // the whole planks texture is stretched over every face (placeholder)
        float u0 = sp.getU0();
        float u1 = sp.getU1();
        float v0 = sp.getV0();
        float v1 = sp.getV1();
        vert(vc, m, n, ax, ay, az, u0, v1, light, nx, ny, nz);
        vert(vc, m, n, bx, by, bz, u1, v1, light, nx, ny, nz);
        vert(vc, m, n, cx, cy, cz, u1, v0, light, nx, ny, nz);
        vert(vc, m, n, dx, dy, dz, u0, v0, light, nx, ny, nz);
    }

    private static void vert(VertexConsumer vc, Matrix4f m, Matrix3f n, float x, float y, float z, float u, float v,
            int light, float nx, float ny, float nz) {
        vc.vertex(m, x, y, z).color(255, 255, 255, 255).uv(u, v).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light)
                .normal(n, nx, ny, nz).endVertex();
    }

    @Override
    public ResourceLocation getTextureLocation(BuildPieceEntity e) {
        return TextureAtlas.LOCATION_BLOCKS;
    }
}
