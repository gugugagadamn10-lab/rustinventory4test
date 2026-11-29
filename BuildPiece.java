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
    LADDER("ladder", 0),
    /** wall with a window opening (1 x 1 blocks, 1 block above the floor) */
    WINDOW("window", 35),
    /** wall with a wide (2 blocks) doorway */
    DOUBLE_DOORWAY("double_doorway", 50),
    /** furnace: stands on a foundation / ceiling plate like the large box, smelts ore */
    FURNACE("furnace", 0),
    /** sleeping bag: lies on a foundation / ceiling plate or on a grass block, the player can respawn on it */
    SLEEPING_BAG("sleeping_bag", 0),
    /** low wall: the player can jump onto it and a ceiling plate can lie on it (new pieces go last: ordinals are saved) */
    HALF_WALL("half_wall", 25),
    /** wooden door: goes into a single doorway like the metal door (new pieces go last: ordinals are saved) */
    WOODEN_DOOR("wooden_door", 0);

    /** the building plan, in the order of its wheel (the ordinals are stored in the world, so new pieces go last) */
    private static final BuildPiece[] PLAN = {FOUNDATION, WALL, DOORWAY, FLOOR, STAIRS, WINDOW, DOUBLE_DOORWAY,
            HALF_WALL};

    /** how many pieces the building plan offers (the door is not one of them) */
    public static final int PLAN_COUNT = PLAN.length;

    /** position of this piece on the plan wheel (-1: not on it) */
    public int planIndex() {
        for (int i = 0; i < PLAN.length; i++) {
            if (PLAN[i] == this) {
                return i;
            }
        }
        return -1;
    }

    public boolean isDoor() {
        return this == DOOR || this == MVK_DOOR || this == WOODEN_DOOR;
    }

    /** thickness of a floor / ceiling plate (matches the 2 px thick ceiling models) */
    public static final double FLOOR_T = 0.125D;
    /** the low wall: with a ceiling plate on it the top is exactly 1.5 blocks high (the height the player can jump) */
    public static final double HALF_H = 1.5D - FLOOR_T;
    /** large box: half sizes (x along the front, z depth) and height (14 px) */
    public static final double CHEST_HX = 1.0D;
    public static final double CHEST_HZ = 0.5D;
    public static final double CHEST_H = 0.875D;
    /** furnace: half sizes (x width, z depth) and height (the model is 18.5 x 23 px, 30 px tall) */
    public static final double FURN_HX = 0.6D;
    public static final double FURN_HZ = 0.75D;
    public static final double FURN_H = 1.875D;
    /** sleeping bag: half sizes (x width, z length) and height (the model is 17 x 34.6 px, 3 px thick) */
    public static final double BAG_HX = 0.53D;
    public static final double BAG_HZ = 1.08D;
    public static final double BAG_H = 0.1875D;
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
            case STAIRS -> "U-образная лестница";
            case WINDOW -> "Оконный проём";
            case DOUBLE_DOORWAY -> "Двойной дверной проём";
            case DOOR -> "Металлическая дверь";
            case MVK_DOOR -> "Дверь МВК";
            case WOODEN_DOOR -> "Деревянная дверь";
            case CHEST -> "Большой деревянный сундук";
            case LADDER -> "Настенная лестница";
            case FURNACE -> "Печь";
            case SLEEPING_BAG -> "Спальный мешок";
            case HALF_WALL -> "Полустенка";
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
        return PLAN[Math.floorMod(i, PLAN_COUNT)];
    }

    /** total height of the piece (used to find the aim target) */
    public double height() {
        return switch (this) {
            case FOUNDATION -> 1.0D;
            case FLOOR -> FLOOR_T;
            case WALL, DOORWAY, STAIRS, WINDOW, DOUBLE_DOORWAY -> 3.0D;
            case DOOR, MVK_DOOR, WOODEN_DOOR -> 2.0D;
            case CHEST -> CHEST_H;
            case LADDER -> 2.0D;
            case FURNACE -> FURN_H;
            case SLEEPING_BAG -> BAG_H;
            case HALF_WALL -> HALF_H;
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
        return this == WALL || this == DOORWAY || this == WINDOW || this == DOUBLE_DOORWAY || this == HALF_WALL;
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
            case HALF_WALL -> l.add(box(-1.5, 0, -0.1, 1.5, HALF_H, 0.1));
            case DOORWAY -> {
                l.add(box(-1.5, 0, -0.1, -0.5, 3.0, 0.1));
                l.add(box(0.5, 0, -0.1, 1.5, 3.0, 0.1));
                l.add(box(-0.5, 2.0, -0.1, 0.5, 3.0, 0.1));
            }
            case WINDOW -> {
                l.add(box(-1.5, 0, -0.1, -0.5, 3.0, 0.1));
                l.add(box(0.5, 0, -0.1, 1.5, 3.0, 0.1));
                l.add(box(-0.5, 0, -0.1, 0.5, 1.0, 0.1));
                l.add(box(-0.5, 2.0, -0.1, 0.5, 3.0, 0.1));
            }
            case DOUBLE_DOORWAY -> {
                l.add(box(-1.5, 0, -0.1, -1.0, 3.0, 0.1));
                l.add(box(1.0, 0, -0.1, 1.5, 3.0, 0.1));
                l.add(box(-1.0, 2.0, -0.1, 1.0, 3.0, 0.1));
            }
            case DOOR, MVK_DOOR, WOODEN_DOOR -> l.add(box(-0.5, 0, -0.0625, 0.5, 2.0, 0.0625));
            case CHEST -> l.add(box(-CHEST_HX, 0, -CHEST_HZ, CHEST_HX, CHEST_H, CHEST_HZ));
            case FURNACE -> l.add(box(-FURN_HX, 0, -FURN_HZ, FURN_HX, FURN_H, FURN_HZ));
            case SLEEPING_BAG -> l.add(box(-BAG_HX, 0, -BAG_HZ, BAG_HX, BAG_H, BAG_HZ));
            // local +x is the side the ladder faces (away from the wall)
            case LADDER -> l.add(box(-LADDER_HT, 0, -LADDER_HW, LADDER_HT, 2.0, LADDER_HW));
            case STAIRS -> {
                // U-shaped: a flight up the left side to a landing (1.5), the second flight back down the right side
                // up to 3.0. Every step is a ceiling plate; the walking surface is the top of the plate.
                double d = 0.6D;
                double landing = 0.55D;
                for (int k = 0; k < 3; k++) {
                    double top = 0.5D * (k + 1);
                    l.add(box(-1.25, top - FLOOR_T, -1.25 + d * k, -0.05, top, -1.25 + d * (k + 1)));
                }
                l.add(box(-1.25, 1.5 - FLOOR_T, landing, 1.25, 1.5, 1.25));
                for (int m = 0; m < 3; m++) {
                    double top = 2.0D + 0.5D * m;
                    l.add(box(0.05, top - FLOOR_T, landing - d * (m + 1), 1.25, top, landing - d * m));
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
