package giaction.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

public final class GliderKnee {
    private static final float JOINT = 6 / 16F;
    private final List<Quad> quads;

    public interface Part {
        void giaction$setKneeBend(float angle);

        float giaction$kneeBend();
    }

    public static void setBend(ModelPart part, float angle) {
        ((Part) (Object) part).giaction$setKneeBend(angle);
    }

    public GliderKnee(List<ModelPart.Cube> cubes) {
        var capture = new CubeCapture();
        var localPose = new PoseStack().last();
        for (var cube : cubes) {
            cube.compile(localPose, capture, 0, 0, 1, 1, 1, 1);
        }
        quads = List.copyOf(capture.quads);
    }

    public void render(PoseStack.Pose pose, VertexConsumer buffer, int light, int overlay,
                       float red, float green, float blue, float alpha, float angle) {
        var bend = new Bend(angle);
        for (var quad : quads) {
            Vector3f a = bend.position(quad.a);
            Vector3f b = bend.position(quad.b);
            Vector3f c = bend.position(quad.c);
            Vector3f d = bend.position(quad.d);
            Vector3f normal = b.sub(a, new Vector3f()).cross(c.sub(a, new Vector3f()));
            if (normal.lengthSquared() < 0.00000001F) {
                normal.set(quad.normal);
            }
            if (normal.dot(quad.normal) < 0) {
                normal.negate();
            }
            pose.normal().transform(normal).normalize();
            emit(pose, buffer, a, quad.a, normal, light, overlay, red, green, blue, alpha);
            emit(pose, buffer, b, quad.b, normal, light, overlay, red, green, blue, alpha);
            emit(pose, buffer, c, quad.c, normal, light, overlay, red, green, blue, alpha);
            emit(pose, buffer, d, quad.d, normal, light, overlay, red, green, blue, alpha);
        }
    }

    private static void emit(PoseStack.Pose pose, VertexConsumer buffer, Vector3f position, Vertex vertex,
                             Vector3f normal, int light, int overlay, float red, float green, float blue, float alpha) {
        pose.pose().transformPosition(position);
        buffer.vertex(position.x, position.y, position.z, red, green, blue, alpha, vertex.u, vertex.v,
                overlay, light, normal.x, normal.y, normal.z);
    }

    private record Bend(float sin, float cos, float jointSin, float jointCos) {
        Bend(float angle) {
            this(Mth.sin(angle), Mth.cos(angle), Mth.sin(angle * 0.5F), Mth.cos(angle * 0.5F));
        }

        Vector3f position(Vertex vertex) {
            if (vertex.y < JOINT) {
                return new Vector3f(vertex.x, vertex.y, vertex.z);
            }
            // A shared half-angle ring keeps the two sections joined without stretching the skin UVs.
            if (vertex.y == JOINT) {
                return new Vector3f(vertex.x, JOINT - vertex.z * jointSin, vertex.z * jointCos);
            }
            float y = vertex.y - JOINT;
            return new Vector3f(vertex.x, JOINT + y * cos - vertex.z * sin, y * sin + vertex.z * cos);
        }
    }

    private record Vertex(float x, float y, float z, float u, float v) {
        Vertex atJoint(Vertex other) {
            float t = (JOINT - y) / (other.y - y);
            return new Vertex(Mth.lerp(t, x, other.x), JOINT, Mth.lerp(t, z, other.z),
                    Mth.lerp(t, u, other.u), Mth.lerp(t, v, other.v));
        }
    }

    private record Quad(Vertex a, Vertex b, Vertex c, Vertex d, Vector3f normal) {}

    private static final class CubeCapture implements VertexConsumer {
        private final List<Quad> quads = new ArrayList<>();
        private final Vertex[] face = new Vertex[4];
        private int count;

        @Override
        public void vertex(float x, float y, float z, float red, float green, float blue, float alpha,
                           float u, float v, int overlay, int light, float nx, float ny, float nz) {
            face[count++] = new Vertex(x, y, z, u, v);
            if (count == face.length) {
                addFace(new Vector3f(nx, ny, nz));
                count = 0;
            }
        }

        private void addFace(Vector3f normal) {
            for (int i = 0; i < 4; i++) {
                Vertex a = face[i], b = face[(i + 1) % 4], c = face[(i + 2) % 4], d = face[(i + 3) % 4];
                if (a.y < JOINT && b.y < JOINT && c.y > JOINT && d.y > JOINT) {
                    Vertex bc = b.atJoint(c);
                    Vertex ad = a.atJoint(d);
                    quads.add(new Quad(a, b, bc, ad, normal));
                    quads.add(new Quad(ad, bc, c, d, normal));
                    return;
                }
            }
            quads.add(new Quad(face[0], face[1], face[2], face[3], normal));
        }

        // ModelPart.Cube.compile supplies complete vertices via the overload above.
        @Override public VertexConsumer vertex(double x, double y, double z) { return this; }
        @Override public VertexConsumer color(int r, int g, int b, int a) { return this; }
        @Override public VertexConsumer uv(float u, float v) { return this; }
        @Override public VertexConsumer overlayCoords(int u, int v) { return this; }
        @Override public VertexConsumer uv2(int u, int v) { return this; }
        @Override public VertexConsumer normal(float x, float y, float z) { return this; }
        @Override public void endVertex() {}
        @Override public void defaultColor(int r, int g, int b, int a) {}
        @Override public void unsetDefaultColor() {}
    }
}
