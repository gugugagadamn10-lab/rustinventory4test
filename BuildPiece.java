package com.rustinv;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.phys.AABB;

/**
 * The pieces of the building plan. Geometry is given in local coordinates (x = width, z = thickness / depth,
 * origin = centre of the piece at its bottom) and is rotated in 90 degree steps around Y.
 * A piece is a list of boxes; every box becomes one BuildPieceEntity (they share a group id).
 */
public enum BuildPiece {
    FOUNDATION("foundation", 50),
    WALL("wall", 50),
    DOORWAY("doorway", 35),
    FLOOR("floor", 25),
    STAIRS("stairs", 40),
    /** not on the plan wheel: placed with the metal door item into a single doorway */
    DOOR("door", 0),
    /** armoured door with a window (shell) that can be opened */
    MVK_DOOR("mvk_door", 0),
    /** large wooden box: stands on a foundation / ceiling plate, 2 x 1 blocks, holds items */
    CHEST("chest", 0),
    /** wall ladder: hangs flat on the side of a wall / foundation, 2 blocks tall */
    LADDER("ladder", 0);

    /** how many pieces the building plan offers (the door is not one of them) */
    public static final int PLAN_COUNT = 5;

    public boolean isDoor() {
        return this == DOOR || this == MVK_DOOR;
    }

    /** thickness of a floor / ceiling plate (matches the 2 px thick ceiling models) */
    public static final double FLOOR_T = 0.125D;
    /** large box: half sizes (x along the front, z depth) and height (14 px) */
    public static final double CHEST_HX = 1.0D;
    public static final double CHEST_HZ = 0.5D;
    public static final double CHEST_H = 0.875D;
    /** ladder: half thickness (rails are 2 px), half width, and the gap to the wall it hangs on */
    public static final double LADDER_HT = 0.0625D;
    public static final double LADDER_HW = 0.35D;
    public static final double LADDER_GAP = 0.02D;

    public final String id;
    /** cost in wood (minecraft:coal is "Дерево" in this pack) */
    public final int cost;

    BuildPiece(String id, int cost) {
        this.id = id;
        this.cost = cost;
    }

    /** Russian name used when the language file has no entry */
    public String fallback() {
        return switch (this) {
            case FOUNDATION -> "Фундамент";
            case WALL -> "Стена";
            case DOORWAY -> "Дверной проём";
            case FLOOR -> "Перекрытие";
            case STAIRS -> "Лестница";
            case DOOR -> "Металлическая дверь";
            case MVK_DOOR -> "Дверь МВК";
            case CHEST -> "Большой деревянный сундук";
            case LADDER -> "Настенная лестница";
        };
    }

    public String langKey() {
        return "build.rustinventory.piece." + id;
    }

    public static BuildPiece byOrdinal(int i) {
        BuildPiece[] v = values();
        return v[Math.floorMod(i, v.length)];
    }

    /** a piece of the building plan (0 .. PLAN_COUNT - 1) */
    public static BuildPiece byPlan(int i) {
        return values()[Math.floorMod(i, PLAN_COUNT)];
    }

    /** total height of the piece (used to find the aim target) */
    public double height() {
        return switch (this) {
            case FOUNDATION -> 1.0D;
            case FLOOR -> FLOOR_T;
            case WALL, DOORWAY, STAIRS -> 3.0D;
            case DOOR, MVK_DOOR -> 2.0D;
            case CHEST -> CHEST_H;
            case LADDER -> 2.0D;
        };
    }

    /** top of the 3x3 slab for foundations / floors */
    public double slab() {
        return this == FOUNDATION ? 1.0D : FLOOR_T;
    }

    public boolean isSlab() {
        return this == FOUNDATION || this == FLOOR;
    }

    public boolean isWall() {
        return this == WALL || this == DOORWAY;
    }

    private static double[] box(double x0, double y0, double z0, double x1, double y1, double z1) {
        return new double[] {x0, y0, z0, x1, y1, z1};
    }

    private static List<double[]> local(BuildPiece p) {
        List<double[]> l = new ArrayList<>();
        switch (p) {
            case FOUNDATION -> l.add(box(-1.5, 0, -1.5, 1.5, 1.0, 1.5));
            case FLOOR -> l.add(box(-1.5, 0, -1.5, 1.5, FLOOR_T, 1.5));
            case WALL -> l.add(box(-1.5, 0, -0.1, 1.5, 3.0, 0.1));
            case DOORWAY -> {
                l.add(box(-1.5, 0, -0.1, -0.5, 3.0, 0.1));
                l.add(box(0.5, 0, -0.1, 1.5, 3.0, 0.1));
                l.add(box(-0.5, 2.0, -0.1, 0.5, 3.0, 0.1));
            }
            case DOOR, MVK_DOOR -> l.add(box(-0.5, 0, -0.0625, 0.5, 2.0, 0.0625));
            case CHEST -> l.add(box(-CHEST_HX, 0, -CHEST_HZ, CHEST_HX, CHEST_H, CHEST_HZ));
            // local +x is the side the ladder faces (away from the wall)
            case LADDER -> l.add(box(-LADDER_HT, 0, -LADDER_HW, LADDER_HT, 2.0, LADDER_HW));
            case STAIRS -> {
                // six half-block steps, rising towards +z; narrower than the cell so that walls on its edges fit
                double d = 2.5D / 6.0D;
                for (int i = 0; i < 6; i++) {
                    l.add(box(-1.25, 0, -1.25 + i * d, 1.25, 0.5 * (i + 1), -1.25 + (i + 1) * d));
                }
            }
        }
        return l;
    }

    /** the boxes of this piece in world space; (cx, y0, cz) = bottom centre, rot = 0..3 quarter turns */
    public List<AABB> boxes(double cx, double y0, double cz, int rot) {
        List<AABB> out = new ArrayList<>();
        for (double[] b : local(this)) {
            double[] a = rotate(b[0], b[2], rot);
            double[] c = rotate(b[3], b[5], rot);
            out.add(new AABB(cx + Math.min(a[0], c[0]), y0 + b[1], cz + Math.min(a[1], c[1]),
                    cx + Math.max(a[0], c[0]), y0 + b[4], cz + Math.max(a[1], c[1])));
        }
        return out;
    }

    static double[] rotate(double x, double z, int rot) {
        return switch (rot & 3) {
            case 1 -> new double[] {-z, x};
            case 2 -> new double[] {-x, -z};
            case 3 -> new double[] {z, -x};
            default -> new double[] {x, z};
        };
    }
}
