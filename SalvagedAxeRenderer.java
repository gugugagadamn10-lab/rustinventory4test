package com.rustinv;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.List;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import software.bernie.geckolib.cache.GeckoLibCache;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.cache.object.GeoCube;
import software.bernie.geckolib.cache.object.GeoQuad;
import software.bernie.geckolib.cache.object.GeoVertex;
import software.bernie.geckolib.renderer.GeoItemRenderer;
import software.bernie.geckolib.util.RenderUtils;

/**
 * The first-person model of the salvaged axe. The two arm bones of the model ("l" and "r", boxes 4 x 16 x 4) are not
 * drawn with the texture of the model but as the arms of the player:
 *  - the skin of the player (the character skin of the mod: AbstractClientPlayer.getSkinTextureLocation), the arm
 *    layer and the sleeve layer, with the UV of a classic (4 px) arm put on the faces of the box;
 *  - the arm parts (armorRightArm / armorLeftArm) of the armor the player wears, laid over the box: the armor models
 *    are in the same GeckoLib space, so the standard arm of the armor (4 x 12 x 4, centre (+-6, 18, 0) px; in the
 *    baked space the right arm is at +x and the left one at -x) is just stretched to the box.
 * Any error stops the drawing for good (the axe is not shown) instead of crashing the game.
 */
public class SalvagedAxeRenderer extends GeoItemRenderer<SalvagedAxeItem> {
    private static final Logger LOG = LogManager.getLogger("RustInventory");
    private static boolean failed;

    // the state of the drawing of an arm
    private boolean armPass;
    private boolean sleevePass;
    private boolean leftArm;
    private float cx;
    private float cy;
    private float cz;
    private float ex;
    private float ey;
    private float ez;

    public SalvagedAxeRenderer() {
        super(new SalvagedAxeModel());
    }

    @Override
    public void renderByItem(ItemStack stack, ItemDisplayContext ctx, PoseStack ps, MultiBufferSource bs, int light,
            int overlay) {
        if (failed) {
            return;
        }
        PoseStack.Pose entry = ps.last();
        try {
            // pass 1: the axe itself (the arm bones are skipped in renderRecursively)
            super.renderByItem(stack, ctx, ps, bs, light, overlay);
            // pass 2: the arms and the armor. All the buffers of a MultiBufferSource share one BufferBuilder, so a
            // buffer of another texture must not be asked for while the axe is still being written (its cubes would end
            // in the buffer of the armor and be drawn with the texture of the armor)
            if (ctx != ItemDisplayContext.GUI && Minecraft.getInstance().player != null) {
                BakedGeoModel model = this.getGeoModel().getBakedModel(
                        this.getGeoModel().getModelResource(this.animatable));
                ps.pushPose();
                ps.translate(0.5D, 0.51D, 0.5D);
                for (String n : new String[] {"l", "r"}) {
                    Optional<GeoBone> arm = model.getBone(n);
                    if (arm.isPresent()) {
                        this.renderArm(ps, arm.get(), n.equals("l"), bs, light, overlay);
                    }
                }
                ps.popPose();
            }
        } catch (Throwable t) {
            failed = true;
            this.armPass = false;
            LOG.error("The model of the salvaged axe cannot be drawn: it is switched off", t);
            while (ps.last() != entry && !ps.clear()) {
                ps.popPose();
            }
        }
    }

    @Override
    public void renderRecursively(PoseStack ps, SalvagedAxeItem animatable, GeoBone bone, RenderType renderType,
            MultiBufferSource bs, VertexConsumer buffer, boolean isReRender, float partialTick, int light,
            int overlay, float red, float green, float blue, float alpha) {
        String n = bone.getName();
        if (n.equals("l") || n.equals("r")) {
            return; // drawn in the second pass, see renderByItem
        }
        super.renderRecursively(ps, animatable, bone, renderType, bs, buffer, isReRender, partialTick, light, overlay,
                red, green, blue, alpha);
    }

    private void renderArm(PoseStack ps, GeoBone bone, boolean left, MultiBufferSource bs, int light, int overlay) {
        if (bone.isHidden() || bone.getCubes().isEmpty()) {
            return;
        }
        AbstractClientPlayer p = Minecraft.getInstance().player;
        ps.pushPose();
        RenderUtils.prepMatrixForBone(ps, bone);
        this.leftArm = left;
        VertexConsumer skin = bs.getBuffer(RenderType.entityCutoutNoCull(p.getSkinTextureLocation()));
        this.armPass = true;
        try {
            this.sleevePass = false;
            this.renderCubesOfBone(ps, bone, skin, light, overlay, 1.0F, 1.0F, 1.0F, 1.0F);
            this.sleevePass = true;
            this.renderCubesOfBone(ps, bone, skin, light, overlay, 1.0F, 1.0F, 1.0F, 1.0F);
        } finally {
            this.armPass = false;
            this.sleevePass = false;
        }
        this.drawArmor(ps, bone, left, bs, light, overlay, p);
        ps.popPose();
    }

    /** the arm parts of the worn armor, stretched from the standard arm (4 x 12 x 4) to the box of the arm bone */
    private void drawArmor(PoseStack ps, GeoBone bone, boolean left, MultiBufferSource bs, int light, int overlay,
            AbstractClientPlayer p) {
        List<ItemStack> worn = FirstPersonWear.worn(p);
        if (worn.isEmpty()) {
            return;
        }
        float[] b = bounds(bone.getCubes().get(0));
        float sx = (b[3] - b[0]) / (4.0F / 16.0F);
        float sy = (b[4] - b[1]) / (12.0F / 16.0F);
        float sz = (b[5] - b[2]) / (4.0F / 16.0F);
        float stdX = (left ? -6.0F : 6.0F) / 16.0F;
        float stdY = 18.0F / 16.0F;
        for (ItemStack st : worn) {
            if (!(st.getItem() instanceof RustArmorItem ai)) {
                continue;
            }
            BakedGeoModel model = GeckoLibCache.getBakedModels()
                    .get(new ResourceLocation(RustInventoryMod.MODID, "geo/" + ai.geoName() + ".geo.json"));
            if (model == null) {
                continue;
            }
            Optional<GeoBone> arm = model.getBone(left ? "armorLeftArm" : "armorRightArm");
            if (arm.isEmpty()) {
                continue;
            }
            VertexConsumer vc = bs.getBuffer(RenderType.armorCutoutNoCull(
                    new ResourceLocation(RustInventoryMod.MODID, "textures/armor/" + ai.textureName() + ".png")));
            ps.pushPose();
            ps.translate((b[0] + b[3]) / 2.0F, (b[1] + b[4]) / 2.0F, (b[2] + b[5]) / 2.0F);
            ps.scale(sx, sy, sz);
            ps.translate(-stdX, -stdY, 0.0F);
            for (GeoCube cube : arm.get().getCubes()) {
                ps.pushPose();
                this.renderCube(ps, cube, vc, light, overlay, 1.0F, 1.0F, 1.0F, 1.0F);
                ps.popPose();
            }
            ps.popPose();
        }
    }

    @Override
    public void renderCube(PoseStack ps, GeoCube cube, VertexConsumer buffer, int light, int overlay, float red,
            float green, float blue, float alpha) {
        if (this.armPass) {
            float[] b = bounds(cube);
            this.cx = (b[0] + b[3]) / 2.0F;
            this.cy = (b[1] + b[4]) / 2.0F;
            this.cz = (b[2] + b[5]) / 2.0F;
            this.ex = b[3] - b[0];
            this.ey = b[4] - b[1];
            this.ez = b[5] - b[2];
        }
        super.renderCube(ps, cube, buffer, light, overlay, red, green, blue, alpha);
    }

    @Override
    public void createVerticesOfQuad(GeoQuad quad, Matrix4f poseState, Vector3f normal, VertexConsumer buffer,
            int light, int overlay, float red, float green, float blue, float alpha) {
        if (!this.armPass) {
            super.createVerticesOfQuad(quad, poseState, normal, buffer, light, overlay, red, green, blue, alpha);
            return;
        }
        // the sleeve layer is the same box a little bigger (half a pixel in all)
        float gx = this.sleevePass ? (this.ex + 0.5F / 16.0F) / this.ex : 1.0F;
        float gy = this.sleevePass ? (this.ey + 0.5F / 16.0F) / this.ey : 1.0F;
        float gz = this.sleevePass ? (this.ez + 0.5F / 16.0F) / this.ez : 1.0F;
        GeoVertex[] vs = quad.vertices();
        for (int i = 0; i < 4; i++) {
            Vector3f p = vs[i].position();
            float x = this.cx + (p.x() - this.cx) * gx;
            float y = this.cy + (p.y() - this.cy) * gy;
            float z = this.cz + (p.z() - this.cz) * gz;
            Vector4f v = poseState.transform(new Vector4f(x, y, z, 1.0F));
            float[] uv = armUv(quad.direction(), i, this.sleevePass, this.leftArm);
            buffer.vertex(v.x(), v.y(), v.z(), red, green, blue, alpha, uv[0], uv[1], overlay, light, normal.x(),
                    normal.y(), normal.z());
        }
    }

    /**
     * The UV of a vertex of a face of the arm box on the 64 x 64 skin (classic arm, 4 x 12 x 4): where the faces lie is
     * the same as in the box UV of Bedrock models. The vertices are ordered as GeckoLib orders them (GeoQuad.build):
     * (end, top), (start, top), (start, bottom), (end, bottom). The top and the bottom faces are written upside down, as
     * Blockbench writes them.
     */
    private static float[] armUv(Direction d, int vertex, boolean sleeve, boolean left) {
        int ou = left ? (sleeve ? 48 : 32) : 40;
        int ov = left ? 48 : (sleeve ? 32 : 16);
        int ru;
        int rv;
        int rh = 12;
        switch (d) {
            case NORTH:
                ru = ou + 4;
                rv = ov + 4;
                break;
            case SOUTH:
                ru = ou + 12;
                rv = ov + 4;
                break;
            case EAST:
                ru = ou;
                rv = ov + 4;
                break;
            case WEST:
                ru = ou + 8;
                rv = ov + 4;
                break;
            case UP:
                ru = ou + 4;
                rv = ov;
                rh = 4;
                break;
            default:
                ru = ou + 8;
                rv = ov;
                rh = 4;
                break;
        }
        float su = ru;
        float sv = rv;
        float sw = 4.0F;
        float sh = rh;
        if (d == Direction.UP || d == Direction.DOWN) {
            su = ru + 4.0F;
            sv = rv + rh;
            sw = -4.0F;
            sh = -rh;
        }
        float uStart = su / 64.0F;
        float uEnd = (su + sw) / 64.0F;
        float vStart = sv / 64.0F;
        float vEnd = (sv + sh) / 64.0F;
        switch (vertex) {
            case 0:
                return new float[] {uEnd, vStart};
            case 1:
                return new float[] {uStart, vStart};
            case 2:
                return new float[] {uStart, vEnd};
            default:
                return new float[] {uEnd, vEnd};
        }
    }

    /** min x, y, z and max x, y, z of the vertices of a cube (in blocks, in the space of the model) */
    private static float[] bounds(GeoCube cube) {
        float[] b = {Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE,
                -Float.MAX_VALUE};
        for (GeoQuad q : cube.quads()) {
            if (q == null) {
                continue;
            }
            for (GeoVertex v : q.vertices()) {
                Vector3f p = v.position();
                b[0] = Math.min(b[0], p.x());
                b[1] = Math.min(b[1], p.y());
                b[2] = Math.min(b[2], p.z());
                b[3] = Math.max(b[3], p.x());
                b[4] = Math.max(b[4], p.y());
                b[5] = Math.max(b[5], p.z());
            }
        }
        return b;
    }
}
