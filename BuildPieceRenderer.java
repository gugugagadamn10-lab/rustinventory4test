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
 * Look of a building piece. Walls and doorways (all tiers), stone / metal foundations and all ceilings use the 3D models
 * (models/build/*.json, one 1x1 tile each, repeated 3x3). Everything else is still a plain box with a block texture per tier
 * (placeholder until more models exist): wood = spruce planks, stone = cobblestone, metal = iron block.
 */
public class BuildPieceRenderer extends EntityRenderer<BuildPieceEntity> {
    public static final ResourceLocation WALL_WOOD = new ResourceLocation(RustInventoryMod.MODID, "build/wall_wood");
    public static final ResourceLocation WALL_STONE = new ResourceLocation(RustInventoryMod.MODID, "build/wall_stone");
    public static final ResourceLocation FOUNDATION_STONE = new ResourceLocation(RustInventoryMod.MODID, "build/foundation_stone");
    public static final ResourceLocation FLOOR_WOOD = new ResourceLocation(RustInventoryMod.MODID, "build/floor_wood");
    public static final ResourceLocation FLOOR_STONE = new ResourceLocation(RustInventoryMod.MODID, "build/floor_stone");
    public static final ResourceLocation WALL_METAL = new ResourceLocation(RustInventoryMod.MODID, "build/wall_metal");
    public static final ResourceLocation FOUNDATION_METAL = new ResourceLocation(RustInventoryMod.MODID, "build/foundation_metal");
    public static final ResourceLocation FLOOR_METAL = new ResourceLocation(RustInventoryMod.MODID, "build/floor_metal");
    public static final ResourceLocation MVK_DOOR = new ResourceLocation(RustInventoryMod.MODID, "build/mvk_door");
    public static final ResourceLocation MVK_SHELL = new ResourceLocation(RustInventoryMod.MODID, "build/mvk_shell");
    public static final ResourceLocation DOOR = new ResourceLocation(RustInventoryMod.MODID, "build/metal_door");
    public static final ResourceLocation STRAW_WALL = new ResourceLocation(RustInventoryMod.MODID, "build/straw_wall");
    public static final ResourceLocation STRAW_FLOOR = new ResourceLocation(RustInventoryMod.MODID, "build/straw_floor");
    public static final ResourceLocation STRAW_FOUNDATION = new ResourceLocation(RustInventoryMod.MODID, "build/straw_foundation");
    public static final ResourceLocation WOODEN_DOOR = new ResourceLocation(RustInventoryMod.MODID, "build/wooden_door");
    public static final ResourceLocation CODE_LOCK = new ResourceLocation(RustInventoryMod.MODID, "build/code_lock");
    public static final ResourceLocation CHEST = new ResourceLocation(RustInventoryMod.MODID, "build/chest");
    public static final ResourceLocation FURNACE = new ResourceLocation(RustInventoryMod.MODID, "build/furnace");
    public static final ResourceLocation SLEEPING_BAG = new ResourceLocation(RustInventoryMod.MODID, "build/sleeping_bag");
    public static final ResourceLocation LADDER = new ResourceLocation(RustInventoryMod.MODID, "build/ladder");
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
        boolean straw = e.tier() < 0;
        if (e.kind().isDoor()) {
            renderDoor(e, ps, buf, light);
            return;
        }
        if (e.kind() == BuildPiece.CHEST) {
            renderChest(e, ps, buf, light);
            return;
        }
        if (e.kind() == BuildPiece.LADDER) {
            renderLadder(e, ps, buf, light);
            return;
        }
        if (e.kind() == BuildPiece.FURNACE) {
            renderFurnace(e, ps, buf, light);
            return;
        }
        if (e.kind() == BuildPiece.SLEEPING_BAG) {
            renderBag(e, ps, buf, light);
            return;
        }
        ResourceLocation modelId = null;
        BuildPiece k = e.kind();
        if (k == BuildPiece.FOUNDATION && e.tier() < 0) {
            renderStrawFoundation(e, ps, buf, light);
            return;
        }
        if (k.isWall()) {
            modelId = straw ? STRAW_WALL : (tier == 0 ? WALL_WOOD : (tier == 1 ? WALL_STONE : WALL_METAL));
        } else if (k == BuildPiece.FOUNDATION && tier >= 1) {
            modelId = tier == 1 ? FOUNDATION_STONE : FOUNDATION_METAL;
        } else if (k == BuildPiece.FLOOR || k == BuildPiece.STAIRS) {
            modelId = straw ? STRAW_FLOOR : (tier == 0 ? FLOOR_WOOD : (tier == 1 ? FLOOR_STONE : FLOOR_METAL));
        }
        if (modelId != null) {
            BakedModel bm = Minecraft.getInstance().getModelManager().getModel(modelId);
            if (bm != null && bm != Minecraft.getInstance().getModelManager().getMissingModel()) {
                VertexConsumer vc = buf.getBuffer(RenderType.entityCutoutNoCull(TextureAtlas.LOCATION_BLOCKS));
                ps.pushPose();
                if (k == BuildPiece.STAIRS) {
                    // one step: a ceiling plate stretched over the box (the box is the plate, 2 px thick)
                    double sw = b.maxX - b.minX;
                    double sd = b.maxZ - b.minZ;
                    int srot = e.rot();
                    if (srot % 2 == 1) {
                        double t = sw;
                        sw = sd;
                        sd = t;
                    }
                    ps.mulPose(Axis.YP.rotationDegrees(-90.0F * srot));
                    tile(bm, ps, vc, light, -sw / 2.0D, 0.0D, -sd / 2.0D, (float) sw, tier == 0 && !straw ? 2.0F : 1.0F,
                            (float) sd);
                } else if (k.isWall()) {
                    // this entity is one box of the piece: find it in the piece's own (unturned) frame and fill it
                    // with 1x1 wall tiles. A doorway is three such boxes (two sides and the lintel).
                    int rot = e.rot();
                    double rx = e.getX() - e.anchorX();
                    double rz = e.getZ() - e.anchorZ();
                    double[] c = BuildPiece.rotate(rx, rz, (4 - rot) % 4);
                    double hx = (b.maxX - b.minX) / 2.0D;
                    double hz = (b.maxZ - b.minZ) / 2.0D;
                    if (rot % 2 == 1) {
                        double t = hx;
                        hx = hz;
                        hz = t;
                    }
                    double ry = e.getY() - e.anchorY();
                    int c0 = (int) Math.floor(c[0] - hx + 1.5D + 0.01D);
                    int c1 = (int) Math.ceil(c[0] + hx + 1.5D - 0.01D) - 1;
                    int r0 = (int) Math.floor(ry + 0.01D);
                    int r1 = (int) Math.ceil(ry + (b.maxY - b.minY) - 0.01D) - 1;
                    ps.mulPose(Axis.YP.rotationDegrees(-90.0F * rot));
                    // a box narrower than its cells (the posts of a double doorway are half a block) squeezes the tile
                    int n = Math.max(1, (int) Math.round(2.0D * hx));
                    float sx = (float) ((2.0D * hx) / n);
                    for (int i = 0; i < n; i++) {
                        if (k == BuildPiece.HALF_WALL) {
                            // the low wall: one row of tiles, stretched to the height of the box
                            tile(bm, ps, vc, light, -hx + i * sx, 0.0D - ry, -0.5D - c[1], sx,
                                    (float) (b.maxY - b.minY), 1.0F);
                            continue;
                        }
                        for (int j = r0; j <= r1; j++) {
                            tile(bm, ps, vc, light, -hx + i * sx, j - ry, -0.5D - c[1], sx, 1.0F, 1.0F);
                        }
                    }
                } else {
                    // foundation: the model is 18 px high, the top plate is sunk 2 px so the top is level with the
                    // collision box. wooden ceiling: 1 px thick model, stretched to the 2 px of the others.
                    double dy = k == BuildPiece.FOUNDATION ? -0.125D : 0.0D;
                    float sy = k == BuildPiece.FLOOR && tier == 0 && !straw ? 2.0F : 1.0F;
                    for (int i = 0; i < 3; i++) {
                        for (int j = 0; j < 3; j++) {
                            tile(bm, ps, vc, light, -1.5D + i, dy, -1.5D + j, sy);
                        }
                    }
                }
                ps.popPose();
                return;
            }
        }
        VertexConsumer vc = buf.getBuffer(RenderType.entityCutout(TextureAtlas.LOCATION_BLOCKS));
        boxQuads(vc, ps.last(), b, sprite(TIER_TEX[tier]), 255, 255, 255, 255, light);
    }

    /**
     * The door model is 16 wide (z) and 32 high with the 2 px thick leaf in the middle (x), the lock on the +z edge.
     * It is turned so that the width runs along the doorway; the hinge is on the opposite edge. Open: it swings
     * a quarter turn around the hinge.
     */
    /** the large box model is 2 blocks wide (x -1.5 .. 31.5 px) and the front is -z; its centre is at x 15 px, z 8 px */
    private static void renderChest(BuildPieceEntity e, PoseStack ps, MultiBufferSource buf, int light) {
        var mm = Minecraft.getInstance().getModelManager();
        BakedModel m = mm.getModel(CHEST);
        if (m == mm.getMissingModel()) {
            return;
        }
        VertexConsumer vc = buf.getBuffer(RenderType.entityCutoutNoCull(TextureAtlas.LOCATION_BLOCKS));
        ps.pushPose();
        ps.mulPose(Axis.YP.rotationDegrees(-90.0F * e.rot()));
        ps.translate(-15.0D / 16.0D, 0.0D, -0.5D);
        Minecraft.getInstance().getItemRenderer().renderModelLists(m, ItemStack.EMPTY, light,
                OverlayTexture.NO_OVERLAY, ps, vc);
        ps.popPose();
    }

    /**
     * the furnace model is 18.5 x 23 px (x -1.3 .. 17.3, z -1.8 .. 21.4 px, centre 8 / 9.84 px), 30 px tall, the mouth
     * on the -z side. While it burns it is drawn with full block light, so it glows.
     */
    private static void renderFurnace(BuildPieceEntity e, PoseStack ps, MultiBufferSource buf, int light) {
        var mm = Minecraft.getInstance().getModelManager();
        BakedModel m = mm.getModel(FURNACE);
        if (m == mm.getMissingModel()) {
            return;
        }
        int l = e.furnaceOn()
                ? net.minecraft.client.renderer.LightTexture.pack(15, net.minecraft.client.renderer.LightTexture.sky(light))
                : light;
        VertexConsumer vc = buf.getBuffer(RenderType.entityCutoutNoCull(TextureAtlas.LOCATION_BLOCKS));
        ps.pushPose();
        ps.mulPose(Axis.YP.rotationDegrees(-90.0F * e.rot()));
        ps.translate(-8.0D / 16.0D, 0.0D, -9.84D / 16.0D);
        Minecraft.getInstance().getItemRenderer().renderModelLists(m, ItemStack.EMPTY, l,
                OverlayTexture.NO_OVERLAY, ps, vc);
        ps.popPose();
    }

    /** the sleeping bag model is 17 x 34.6 px (x -0.5 .. 16.5, z -2.56 .. 32 px, centre 8 / 14.72 px), 3 px thick */
    private static void renderBag(BuildPieceEntity e, PoseStack ps, MultiBufferSource buf, int light) {
        var mm = Minecraft.getInstance().getModelManager();
        BakedModel m = mm.getModel(SLEEPING_BAG);
        if (m == mm.getMissingModel()) {
            return;
        }
        VertexConsumer vc = buf.getBuffer(RenderType.entityCutoutNoCull(TextureAtlas.LOCATION_BLOCKS));
        ps.pushPose();
        ps.mulPose(Axis.YP.rotationDegrees(-90.0F * e.rot()));
        ps.translate(-8.0D / 16.0D, 0.0D, -14.72D / 16.0D);
        Minecraft.getInstance().getItemRenderer().renderModelLists(m, ItemStack.EMPTY, light,
                OverlayTexture.NO_OVERLAY, ps, vc);
        ps.popPose();
    }

    /** the ladder model lies in the plane x = -3 px, rails along z 19.1 .. 30.1 px (centre 24.625), 2 blocks tall */
    private static void renderLadder(BuildPieceEntity e, PoseStack ps, MultiBufferSource buf, int light) {
        var mm = Minecraft.getInstance().getModelManager();
        BakedModel m = mm.getModel(LADDER);
        if (m == mm.getMissingModel()) {
            return;
        }
        VertexConsumer vc = buf.getBuffer(RenderType.entityCutoutNoCull(TextureAtlas.LOCATION_BLOCKS));
        ps.pushPose();
        ps.mulPose(Axis.YP.rotationDegrees(-90.0F * e.rot()));
        ps.translate(3.0D / 16.0D, 0.0D, -24.625D / 16.0D);
        Minecraft.getInstance().getItemRenderer().renderModelLists(m, ItemStack.EMPTY, light,
                OverlayTexture.NO_OVERLAY, ps, vc);
        ps.popPose();
    }

    /**
     * the straw foundation is one model for the whole 3 x 3 block base: the frame of beams (the missing beam of the south
     * and the east side is mirrored from the north and the west) and one ceiling plate stretched over all of it, 48 x 47.75
     * px, its top at 16 px (the collision box), centre x 8 / z 8.125 px
     */
    private static void renderStrawFoundation(BuildPieceEntity e, PoseStack ps, MultiBufferSource buf, int light) {
        var mm = Minecraft.getInstance().getModelManager();
        BakedModel m = mm.getModel(STRAW_FOUNDATION);
        VertexConsumer vc;
        if (m == mm.getMissingModel()) {
            vc = buf.getBuffer(RenderType.entityCutout(TextureAtlas.LOCATION_BLOCKS));
            boxQuads(vc, ps.last(), e.localBox(), sprite(new ResourceLocation("minecraft", "block/hay_block_side")), 255,
                    255, 255, 255, light);
            return;
        }
        vc = buf.getBuffer(RenderType.entityCutoutNoCull(TextureAtlas.LOCATION_BLOCKS));
        ps.pushPose();
        ps.mulPose(Axis.YP.rotationDegrees(-90.0F * e.rot()));
        ps.translate(-0.5D, 0.0D, -0.5078125D);
        Minecraft.getInstance().getItemRenderer().renderModelLists(m, ItemStack.EMPTY, light,
                OverlayTexture.NO_OVERLAY, ps, vc);
        ps.popPose();
    }

    private static void renderDoor(BuildPieceEntity e, PoseStack ps, MultiBufferSource buf, int light) {
        var mm = Minecraft.getInstance().getModelManager();
        boolean mvk = e.kind() == BuildPiece.MVK_DOOR;
        BakedModel door = mm.getModel(mvk ? MVK_DOOR : (e.kind() == BuildPiece.WOODEN_DOOR ? WOODEN_DOOR : DOOR));
        if (door == mm.getMissingModel()) {
            return;
        }
        VertexConsumer vc = buf.getBuffer(RenderType.entityCutoutNoCull(TextureAtlas.LOCATION_BLOCKS));
        ps.pushPose();
        // same turning direction as the collision boxes (BuildPiece.rotate)
        ps.mulPose(Axis.YP.rotationDegrees(-90.0F * e.rot()));
        if (e.isOpen()) {
            ps.translate(-0.5D, 0.0D, 0.0D);
            ps.mulPose(Axis.YP.rotationDegrees(-90.0F));
            ps.translate(0.5D, 0.0D, 0.0D);
        }
        ps.translate(-0.5D, 0.0D, 0.5D);
        ps.mulPose(Axis.YP.rotationDegrees(90.0F));
        Minecraft.getInstance().getItemRenderer().renderModelLists(door, ItemStack.EMPTY, light,
                OverlayTexture.NO_OVERLAY, ps, vc);
        if (mvk && !e.isWindowOpen()) {
            BakedModel shell = mm.getModel(MVK_SHELL);
            if (shell != mm.getMissingModel()) {
                Minecraft.getInstance().getItemRenderer().renderModelLists(shell, ItemStack.EMPTY, light,
                        OverlayTexture.NO_OVERLAY, ps, vc);
            }
        }
        if (e.hasLock()) {
            BakedModel lock = mm.getModel(CODE_LOCK);
            if (lock != mm.getMissingModel()) {
                Minecraft.getInstance().getItemRenderer().renderModelLists(lock, ItemStack.EMPTY, light,
                        OverlayTexture.NO_OVERLAY, ps, vc);
            }
        }
        ps.popPose();
    }

    private static void tile(BakedModel bm, PoseStack ps, VertexConsumer vc, int light, double x, double y, double z,
            float sy) {
        tile(bm, ps, vc, light, x, y, z, 1.0F, sy, 1.0F);
    }

    private static void tile(BakedModel bm, PoseStack ps, VertexConsumer vc, int light, double x, double y, double z,
            float sx, float sy, float sz) {
        ps.pushPose();
        ps.translate(x, y, z);
        if (sx != 1.0F || sy != 1.0F || sz != 1.0F) {
            ps.scale(sx, sy, sz);
        }
        Minecraft.getInstance().getItemRenderer().renderModelLists(bm, ItemStack.EMPTY, light,
                OverlayTexture.NO_OVERLAY, ps, vc);
        ps.popPose();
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
