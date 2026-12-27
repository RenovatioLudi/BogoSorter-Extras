package gtnhqol.bogosorter.client;

import gtnhqol.bogosorter.Config;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
//#if <=1.21.1
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.world.phys.Vec3;
//#else
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.world.phys.Vec3;
//#endif

/**
 * The outlines around the containers a drop-off looked at (GTNH common/dropoff/render/RendererCube): green where
 * something went in, red where not, seen through walls for three seconds.
 */
public final class Highlights {

    private static final long LIFE_MS = 3000;
    private static final long FADE_MS = 1000;
    private static final double INSET = 0.01;
    private static final float LINE_WIDTH = 1.5f;

    record Target(BlockPos pos, boolean success) {
    }

    private static List<Target> targets = new ArrayList<>();
    private static long started;

    private Highlights() {
    }

    static void show(List<Target> blocks) {
        targets = blocks;
        started = System.currentTimeMillis();
    }

    static void clear() {
        targets = new ArrayList<>();
    }

    private static int alpha() {
        long age = System.currentTimeMillis() - started;
        if (targets.isEmpty() || age >= LIFE_MS) return 0;
        float a = 1f;
        if (Config.dropoffRenderFadeOut && age > LIFE_MS - FADE_MS) a = 1f - (float) (age - (LIFE_MS - FADE_MS)) / FADE_MS;
        return (int) (Math.max(0f, Math.min(1f, a)) * 255);
    }

    private static boolean filled() {
        return Config.dropoffRenderStyle == Config.RenderStyle.FILLED
                || Config.dropoffRenderStyle == Config.RenderStyle.FILLED_CORE;
    }

    private static int colour(Target target, int alpha) {
        int a = filled() ? (int) (alpha * 0.35f) : alpha;
        return a << 24 | (target.success ? 0x00FF00 : 0xFF0000);
    }

    /** The box the style draws: the block, or a half block in its middle. */
    private static AABB box(BlockPos pos) {
        boolean core = Config.dropoffRenderStyle == Config.RenderStyle.SMALL_CUBE
                || Config.dropoffRenderStyle == Config.RenderStyle.FILLED_CORE;
        double min = core ? 0.25 : INSET;
        double max = core ? 0.75 : 1 - INSET;
        return new AABB(pos.getX() + min, pos.getY() + min, pos.getZ() + min,
                pos.getX() + max, pos.getY() + max, pos.getZ() + max);
    }

    private interface Lines {
        void line(Vec3 a, Vec3 b);
    }

    /** BRACE: at each corner, a quarter of a block along each of its three edges. */
    private static void braces(AABB b, Lines out) {
        double length = 0.25;
        for (int i = 0; i < 8; i++) {
            double x = (i & 1) == 0 ? b.minX : b.maxX;
            double y = (i & 2) == 0 ? b.minY : b.maxY;
            double z = (i & 4) == 0 ? b.minZ : b.maxZ;
            Vec3 corner = new Vec3(x, y, z);
            out.line(corner, new Vec3(x + ((i & 1) == 0 ? length : -length), y, z));
            out.line(corner, new Vec3(x, y + ((i & 2) == 0 ? length : -length), z));
            out.line(corner, new Vec3(x, y, z + ((i & 4) == 0 ? length : -length)));
        }
    }

    //#if <=1.21.1
    public static void render(PoseStack pose, Vec3 camera) {
        int alpha = alpha();
        if (alpha < 4) return;
        WorldDraw.draw(pose, camera, LINE_WIDTH, filled(), out -> {
            for (Target target : targets) {
                AABB box = box(target.pos);
                int argb = colour(target, alpha);
                if (filled()) out.faces(box, argb);
                else if (Config.dropoffRenderStyle == Config.RenderStyle.BRACE) braces(box, (a, b) -> out.line(a, b, argb));
                else out.box(box, argb);
            }
        });
    }
    //#else
    public static void collectGizmos() {
        int alpha = alpha();
        if (alpha < 4) return;
        for (Target target : targets) {
            AABB box = box(target.pos);
            int argb = colour(target, alpha);
            if (filled()) {
                Gizmos.cuboid(box, GizmoStyle.fill(argb), false).setAlwaysOnTop();
            } else if (Config.dropoffRenderStyle == Config.RenderStyle.BRACE) {
                braces(box, (a, b) -> Gizmos.line(a, b, argb, LINE_WIDTH).setAlwaysOnTop());
            } else {
                Gizmos.cuboid(box, GizmoStyle.stroke(argb, LINE_WIDTH), false).setAlwaysOnTop();
            }
        }
    }
    //#endif
}
