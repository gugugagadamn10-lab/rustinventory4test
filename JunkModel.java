package com.rustinv;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.io.Reader;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.GsonHelper;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

/**
 * A Blockbench item/block model (.json) drawn by the mod itself. The game cannot read such a model when some of its
 * elements use the newer rotation format ({"x", "y", "z"}, any angle, as in the barrels): it replaces it with the
 * black-violet "missing" cube. Here every element may be turned around any axis by any angle. The textures names of the
 * file are ignored: the caller gives the sprite. The point (8, 0, 8) of the model is the origin of the drawing.
 */
final class JunkModel {
    private static final String[] FACES = {"down", "up", "north", "south", "west", "east"};
    private static final float[][] NORMALS = {{0, -1, 0}, {0, 1, 0}, {0, 0, -1}, {0, 0, 1}, {-1, 0, 0}, {1, 0, 0}};
    /** per face, per vertex: 0 = min, 1 = max of x, y, z (the vanilla vertex order of every face) */
    private static final int[][][] VERTS = {
            {{0, 0, 1}, {0, 0, 0}, {1, 0, 0}, {1, 0, 1}},
            {{0, 1, 0}, {0, 1, 1}, {1, 1, 1}, {1, 1, 0}},
            {{1, 1, 0}, {1, 0, 0}, {0, 0, 0}, {0, 1, 0}},
            {{0, 1, 1}, {0, 0, 1}, {1, 0, 1}, {1, 1, 1}},
            {{0, 1, 0}, {0, 0, 0}, {0, 0, 1}, {0, 1, 1}},
            {{1, 1, 1}, {1, 0, 1}, {1, 0, 0}, {1, 1, 0}}};

    private static final Map<ResourceLocation, List<float[]>> CACHE = new HashMap<>();

    private JunkModel() {
    }

    /** the quads of the model: 4 vertices x (x, y, z in px, u, v in 0..16), then the normal (3 floats) */
    static List<float[]> get(ResourceLocation id) {
        List<float[]> q = CACHE.get(id);
        if (q == null) {
            q = load(id);
            CACHE.put(id, q);
        }
        return q;
    }

    static void draw(List<float[]> quads, TextureAtlasSprite sp, PoseStack ps, VertexConsumer vc, int light) {
        PoseStack.Pose pose = ps.last();
        Matrix4f m = pose.pose();
        Matrix3f n = pose.normal();
        float u0 = sp.getU0();
        float u1 = sp.getU1();
        float v0 = sp.getV0();
        float v1 = sp.getV1();
        for (float[] q : quads) {
            for (int i = 0; i < 4; i++) {
                int o = i * 5;
                float u = u0 + (u1 - u0) * (q[o + 3] / 16.0F);
                float v = v0 + (v1 - v0) * (q[o + 4] / 16.0F);
                vc.vertex(m, (q[o] - 8.0F) / 16.0F, q[o + 1] / 16.0F, (q[o + 2] - 8.0F) / 16.0F)
                        .color(255, 255, 255, 255).uv(u, v).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light)
                        .normal(n, q[20], q[21], q[22]).endVertex();
            }
        }
    }

    private static List<float[]> load(ResourceLocation id) {
        List<float[]> out = new ArrayList<>();
        try (Reader r = Minecraft.getInstance().getResourceManager().getResource(id).orElseThrow().openAsReader()) {
            JsonObject root = GsonHelper.parse(r);
            for (var el : root.getAsJsonArray("elements")) {
                element(el.getAsJsonObject(), out);
            }
        } catch (Exception ex) {
            org.apache.logging.log4j.LogManager.getLogger("RustInventory").error("Cannot read the model " + id, ex);
        }
        return out;
    }

    private static void element(JsonObject el, List<float[]> out) {
        float[] from = arr(el.getAsJsonArray("from"));
        float[] to = arr(el.getAsJsonArray("to"));
        float[] origin = {8.0F, 8.0F, 8.0F};
        float rx = 0.0F;
        float ry = 0.0F;
        float rz = 0.0F;
        if (el.has("rotation")) {
            JsonObject rot = el.getAsJsonObject("rotation");
            if (rot.has("origin")) {
                origin = arr(rot.getAsJsonArray("origin"));
            }
            if (rot.has("axis")) {
                float a = rot.get("angle").getAsFloat();
                String axis = rot.get("axis").getAsString();
                if (axis.equals("x")) {
                    rx = a;
                } else if (axis.equals("y")) {
                    ry = a;
                } else {
                    rz = a;
                }
            } else {
                rx = num(rot, "x");
                ry = num(rot, "y");
                rz = num(rot, "z");
            }
        }
        float[] min = {Math.min(from[0], to[0]), Math.min(from[1], to[1]), Math.min(from[2], to[2])};
        float[] max = {Math.max(from[0], to[0]), Math.max(from[1], to[1]), Math.max(from[2], to[2])};
        JsonObject faces = el.getAsJsonObject("faces");
        float[] zero = {0.0F, 0.0F, 0.0F};
        for (int f = 0; f < 6; f++) {
            if (faces == null || !faces.has(FACES[f])) {
                continue;
            }
            JsonObject face = faces.getAsJsonObject(FACES[f]);
            if (!face.has("uv")) {
                continue;
            }
            float[] uv = arr(face.getAsJsonArray("uv"));
            float[] quad = new float[23];
            for (int i = 0; i < 4; i++) {
                int[] s = VERTS[f][i];
                float[] p = rotate(s[0] == 0 ? min[0] : max[0], s[1] == 0 ? min[1] : max[1],
                        s[2] == 0 ? min[2] : max[2], origin, rx, ry, rz);
                quad[i * 5] = p[0];
                quad[i * 5 + 1] = p[1];
                quad[i * 5 + 2] = p[2];
                quad[i * 5 + 3] = i < 2 ? uv[0] : uv[2];
                quad[i * 5 + 4] = (i == 0 || i == 3) ? uv[1] : uv[3];
            }
            float[] nn = rotate(NORMALS[f][0], NORMALS[f][1], NORMALS[f][2], zero, rx, ry, rz);
            quad[20] = nn[0];
            quad[21] = nn[1];
            quad[22] = nn[2];
            if (area(quad) > 1.0E-4F) {
                out.add(quad);
            }
        }
    }

    /** a face that is a flat line has no area and is not drawn */
    private static float area(float[] q) {
        float ax = q[5] - q[0];
        float ay = q[6] - q[1];
        float az = q[7] - q[2];
        float bx = q[15] - q[0];
        float by = q[16] - q[1];
        float bz = q[17] - q[2];
        float cx = ay * bz - az * by;
        float cy = az * bx - ax * bz;
        float cz = ax * by - ay * bx;
        return (float) Math.sqrt(cx * cx + cy * cy + cz * cz);
    }

    private static float[] rotate(float x, float y, float z, float[] o, float rx, float ry, float rz) {
        double px = x - o[0];
        double py = y - o[1];
        double pz = z - o[2];
        if (rx != 0.0F) {
            double a = Math.toRadians(rx);
            double c = Math.cos(a);
            double s = Math.sin(a);
            double ny = py * c - pz * s;
            double nz = py * s + pz * c;
            py = ny;
            pz = nz;
        }
        if (ry != 0.0F) {
            double a = Math.toRadians(ry);
            double c = Math.cos(a);
            double s = Math.sin(a);
            double nx = px * c + pz * s;
            double nz = -px * s + pz * c;
            px = nx;
            pz = nz;
        }
        if (rz != 0.0F) {
            double a = Math.toRadians(rz);
            double c = Math.cos(a);
            double s = Math.sin(a);
            double nx = px * c - py * s;
            double ny = px * s + py * c;
            px = nx;
            py = ny;
        }
        return new float[] {(float) (px + o[0]), (float) (py + o[1]), (float) (pz + o[2])};
    }

    private static float[] arr(JsonArray a) {
        float[] r = new float[a.size()];
        for (int i = 0; i < r.length; i++) {
            r[i] = a.get(i).getAsFloat();
        }
        return r;
    }

    private static float num(JsonObject o, String key) {
        return o.has(key) ? o.get(key).getAsFloat() : 0.0F;
    }
}
