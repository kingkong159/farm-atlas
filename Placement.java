package de.farmatlas.core;

/**
 * Wo und wie gedreht wird eine Farm gebaut?
 * Bauplan-Achsen: x = nach links (vom Spieler aus), y = hoch, z = nach vorne.
 * facing: 0 = Süden (+z), 1 = Westen (-x), 2 = Norden (-z), 3 = Osten (+x)  (wie Minecraft)
 */
public final class Placement {
    public final int ox, oy, oz;     // Welt-Position der Bauplan-Ecke (0,0,0)
    public final int facing;
    public final int sx, sy, sz;

    public Placement(int ox, int oy, int oz, int facing, int sx, int sy, int sz) {
        this.ox = ox; this.oy = oy; this.oz = oz; this.facing = ((facing % 4) + 4) % 4; this.sx = sx; this.sy = sy; this.sz = sz;
    }

    public static int[] forward(int facing) {
        switch (((facing % 4) + 4) % 4) { case 0: return new int[]{0, 1}; case 1: return new int[]{-1, 0}; case 2: return new int[]{0, -1}; default: return new int[]{1, 0}; }
    }
    /** „Links“ vom Spieler aus gesehen. */
    public static int[] left(int facing) {
        switch (((facing % 4) + 4) % 4) { case 0: return new int[]{1, 0}; case 1: return new int[]{0, 1}; case 2: return new int[]{-1, 0}; default: return new int[]{0, -1}; }
    }

    /** Spieler-Blickrichtung (Yaw in Grad) -> facing. */
    public static int facingFromYaw(float yaw) {
        return ((int) Math.floor(yaw / 90.0 + 0.5)) & 3;
    }

    /** Baut die Farm so, dass ihre vordere Mitte bei (bx,by,bz) liegt und sie sich nach vorne erstreckt. */
    public static Placement frontCenter(int bx, int by, int bz, int facing, int sx, int sy, int sz) {
        int[] f = forward(facing), l = left(facing);
        int half = sx / 2;
        return new Placement(bx - l[0] * half, by, bz - l[1] * half, facing, sx, sy, sz);
    }

    public int[] world(int x, int y, int z) {
        int[] f = forward(facing), l = left(facing);
        return new int[]{ox + l[0] * x + f[0] * z, oy + y, oz + l[1] * x + f[1] * z};
    }

    /** Rotation für /place template. */
    public String rotationName() {
        switch (facing) { case 0: return "none"; case 1: return "clockwise_90"; case 2: return "180"; default: return "counterclockwise_90"; }
    }

    /** Begrenzungsbox in Weltkoordinaten: minX,minY,minZ,maxX,maxY,maxZ */
    public int[] box() {
        int[] a = world(0, 0, 0), b = world(sx - 1, sy - 1, sz - 1);
        return new int[]{Math.min(a[0], b[0]), Math.min(a[1], b[1]), Math.min(a[2], b[2]), Math.max(a[0], b[0]), Math.max(a[1], b[1]), Math.max(a[2], b[2])};
    }
}
