package gtnhqol.bogosorter.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
//#if >=1.21.1
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.MeshData;
//#endif
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/**
 * World lines and faces for 1.20.1 and 1.21.1, which have no gizmos: drawn with the depth test off, so they show
 * through blocks. Coordinates are world coordinates; the camera position is taken off here.
 */
final class WorldDraw {

    private WorldDraw() {
    }

    /** One batch: lines of two points each, or faces of four. */
    static final class Shapes {
        private final List<float[]> points = new ArrayList<>();
        private final List<Integer> colours = new ArrayList<>();
        private Vec3 camera;
        private int argb;

        private void point(double x, double y, double z) {
            points.add(new float[] {(float) (x - camera.x), (float) (y - camera.y), (float) (z - camera.z)});
            colours.add(argb);
        }

        void line(Vec3 a, Vec3 b, int colour) {
            argb = colour;
            point(a.x, a.y, a.z);
            point(b.x, b.y, b.z);
        }

        /** The 12 edges of a box. */
        void box(AABB b, int colour) {
            double[] xs = {b.minX, b.maxX};
            double[] ys = {b.minY, b.maxY};
            double[] zs = {b.minZ, b.maxZ};
            for (double y : ys) {
                for (double z : zs) line(new Vec3(xs[0], y, z), new Vec3(xs[1], y, z), colour);
            }
            for (double x : xs) {
                for (double z : zs) line(new Vec3(x, ys[0], z), new Vec3(x, ys[1], z), colour);
            }
            for (double x : xs) {
                for (double y : ys) line(new Vec3(x, y, zs[0]), new Vec3(x, y, zs[1]), colour);
            }
        }

        /** The 6 faces of a box. */
        void faces(AABB b, int colour) {
            argb = colour;
            for (double y : new double[] {b.minY, b.maxY}) {
                point(b.minX, y, b.minZ);
                point(b.maxX, y, b.minZ);
                point(b.maxX, y, b.maxZ);
                point(b.minX, y, b.maxZ);
            }
            for (double z : new double[] {b.minZ, b.maxZ}) {
                point(b.minX, b.minY, z);
                point(b.maxX, b.minY, z);
                point(b.maxX, b.maxY, z);
                point(b.minX, b.maxY, z);
            }
            for (double x : new double[] {b.minX, b.maxX}) {
                point(x, b.minY, b.minZ);
                point(x, b.minY, b.maxZ);
                point(x, b.maxY, b.maxZ);
                point(x, b.maxY, b.minZ);
            }
        }
    }

    /**
     * Draws what {@code body} adds, as lines of {@code width} or (when {@code faces}) as quads. {@code pose} is the
     * level's pose (turned by the camera, not moved), {@code camera} the camera's position.
     */
    static void draw(PoseStack pose, Vec3 camera, float width, boolean faces, Consumer<Shapes> body) {
        Shapes shapes = new Shapes();
        shapes.camera = camera;
        body.accept(shapes);
        if (shapes.points.isEmpty()) return;

        PoseStack.Pose last = pose.last();
        Matrix4f matrix = last.pose();
        VertexFormat.Mode mode = faces ? VertexFormat.Mode.QUADS : VertexFormat.Mode.LINES;
        if (faces) {
            RenderSystem.setShader(GameRenderer::getPositionColorShader);
        } else {
            RenderSystem.setShader(GameRenderer::getRendertypeLinesShader);
            RenderSystem.lineWidth(width);
        }
        RenderSystem.disableCull();
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        //#if >=1.21.1
        BufferBuilder out = Tesselator.getInstance().begin(mode,
                faces ? DefaultVertexFormat.POSITION_COLOR : DefaultVertexFormat.POSITION_COLOR_NORMAL);
        //#else
        Tesselator tesselator = Tesselator.getInstance();
        BufferBuilder out = tesselator.getBuilder();
        out.begin(mode, faces ? DefaultVertexFormat.POSITION_COLOR : DefaultVertexFormat.POSITION_COLOR_NORMAL);
        //#endif
        for (int i = 0; i < shapes.points.size(); i++) {
            float[] p = shapes.points.get(i);
            int argb = shapes.colours.get(i);
            float nx = 0, ny = 1, nz = 0;
            if (!faces) {
                // The line shader widens along the normal, which is the line's direction
                float[] q = shapes.points.get(i ^ 1);
                float[] from = (i & 1) == 0 ? p : q;
                float[] to = (i & 1) == 0 ? q : p;
                float dx = to[0] - from[0], dy = to[1] - from[1], dz = to[2] - from[2];
                float length = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
                nx = dx / length;
                ny = dy / length;
                nz = dz / length;
            }
            //#if >=1.21.1
            out.addVertex(matrix, p[0], p[1], p[2]).setColor(argb);
            if (!faces) out.setNormal(last, nx, ny, nz);
            //#else
            out.vertex(matrix, p[0], p[1], p[2]).color(argb >> 16 & 255, argb >> 8 & 255, argb & 255, argb >>> 24);
            if (!faces) out.normal(last.normal(), nx, ny, nz);
            out.endVertex();
            //#endif
        }
        //#if >=1.21.1
        MeshData mesh = out.build();
        if (mesh != null) BufferUploader.drawWithShader(mesh);
        //#else
        tesselator.end();
        //#endif
        RenderSystem.lineWidth(1.0f);
        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
    }
}
