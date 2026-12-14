package giaction.attack.sword_common_1.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import giaction.attack.sword_common_1.SwordStage;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

import java.util.function.ToDoubleFunction;

/** Hand-keyed cuts in local metres (right, up, forward), frozen to the facing at onset.
 * Each key is tick, tail, head, thickness, lateral scale, bow depth, opacity.
 * The bow moves the belly of the curve, never the two ends.
 */
enum SwordArc {
    DROP(new Vec3(1.05, 2.14, .38), new Vec3(.13, 1.58, 2.28), new Vec3(-1.21, .32, .58),
            new Key(0, 0, .02, .02, .82, 0, 0),
            new Key(1, 0, .22, .13, .93, .03, .65),
            new Key(2, .03, .64, .31, 1, .11, 1),
            new Key(3.6, .23, .99, .25, 1.04, .18, .82),
            new Key(6, .99, 1, 0, 1.06, .23, 0)),
    RISE(new Vec3(-1.12, .34, .44), new Vec3(.34, .79, 2.45), new Vec3(1.02, 2.27, .56),
            new Key(0, 0, .02, .01, .9, 0, 0),
            new Key(1.2, .01, .29, .18, .96, .1, .84),
            new Key(2, .09, .61, .27, 1, .16, 1),
            new Key(3, .33, .96, .21, 1.04, .18, .91),
            new Key(5.2, .98, 1, 0, 1.1, .22, 0)),
    THRUST(new Vec3(.37, 1.03, .32), new Vec3(.08, 1.18, 1.46), new Vec3(-.07, 1.29, 2.52),
            new Key(0, 0, .01, .01, .62, 0, 0),
            new Key(1.4, 0, .33, .12, 1, 0, .65),
            new Key(2, .04, .92, .26, 1, .10, 1),
            new Key(2.7, .21, 1, .33, 1.15, .17, .89),
            new Key(4, .55, 1, .11, 1.24, .21, .5),
            new Key(6, .99, 1, 0, 1.25, .23, 0)),
    SWEEP(new Vec3(-1.58, .76, -.14), new Vec3(-.38, .84, 3.34), new Vec3(1.52, 1.34, .06),
            new Key(0, 0, .01, .02, .83, 0, 0),
            new Key(1.3, 0, .32, .15, .94, .03, .79),
            new Key(2, .04, .58, .26, 1, .08, 1),
            new Key(3.5, .19, .96, .28, 1.05, .17, .89),
            new Key(5, .57, 1, .13, 1.1, .21, .51),
            new Key(6.6, .99, 1, 0, 1.13, .22, 0)),
    FINISH(new Vec3(1.84, 1.21, -.43), new Vec3(.18, 1.07, 4.31), new Vec3(-1.86, .99, -.31),
            new Key(0, 0, .01, .04, .72, -.2, 0),
            new Key(1.5, 0, .28, .22, .92, -.11, .81),
            new Key(2, 0, .55, .41, 1, .02, 1),
            new Key(3.4, .04, .95, .48, 1.17, .23, 1),
            new Key(5, .18, 1, .36, 1.32, .46, .82),
            new Key(7, .52, 1, .17, 1.43, .57, .45),
            new Key(9, .96, 1, 0, 1.46, .59, 0)),
    CROSS_DOWN(new Vec3(1.46, 1.96, .03), new Vec3(.31, 1.22, 2.99), new Vec3(-1.45, .42, .26),
            new Key(0, 0, .01, .01, .76, 0, 0),
            new Key(1, 0, .19, .18, .94, .04, .78),
            new Key(2, .02, .62, .34, 1, .14, 1),
            new Key(3.3, .08, 1, .39, 1.1, .43, .99),
            new Key(5.5, .18, .97, .23, 1.29, .98, .73),
            new Key(8, .42, .77, 0, 1.41, 1.17, 0)),
    CROSS_UP(new Vec3(-1.64, .53, .05), new Vec3(-.19, .89, 3.04), new Vec3(1.48, 2.11, .24),
            new Key(0, 0, .02, .01, .78, 0, 0),
            new Key(1.2, 0, .27, .25, .98, .06, .8),
            new Key(2, .01, .59, .41, 1.06, .2, 1),
            new Key(3.8, .04, 1, .47, 1.18, .68, 1),
            new Key(6, .14, .96, .31, 1.41, 1.13, .8),
            new Key(8, .22, .82, .12, 1.55, 1.22, .38),
            new Key(10, .39, .64, 0, 1.58, 1.25, 0));

    private record Key(double tick, double tail, double head, double width, double span, double bow, double light) {}
    private final Vec3 start, control, end;
    private final Key[] keys;

    SwordArc(Vec3 start, Vec3 control, Vec3 end, Key... keys) {
        this.start = start;
        this.control = control;
        this.end = end;
        this.keys = keys;
    }

    static SwordArc forAttack(SwordStage attack, boolean second) {
        return switch (attack) {
            case HIT_1 -> DROP;
            case HIT_2 -> RISE;
            case HIT_3 -> THRUST;
            case HIT_4 -> SWEEP;
            case HIT_5 -> FINISH;
            case CHARGED -> second ? CROSS_UP : CROSS_DOWN;
            default -> throw new IllegalArgumentException(attack.name());
        };
    }

    double duration() {
        return 2 + (keys[keys.length - 1].tick - 2) * 1.5;
    }

    private Key frame(double tick) {
        int i = 1;
        while (i < keys.length - 1 && tick > keys[i].tick) i++;
        return new Key(tick, interpolate(i, tick, Key::tail), interpolate(i, tick, Key::head),
                interpolate(i, tick, Key::width), interpolate(i, tick, Key::span),
                interpolate(i, tick, Key::bow), interpolate(i, tick, Key::light));
    }

    // Monotone cubic interpolation keeps velocity continuous without overshooting the keyed extents.
    private double interpolate(int i, double tick, ToDoubleFunction<Key> value) {
        Key a = keys[i - 1], b = keys[i];
        double dt = b.tick - a.tick;
        double t = Mth.clamp((tick - a.tick) / dt, 0, 1);
        double start = value.applyAsDouble(a), end = value.applyAsDouble(b);
        double slope = (end - start) / dt;
        double before = i == 1 ? 0 : (start - value.applyAsDouble(keys[i - 2])) / (a.tick - keys[i - 2].tick);
        double after = i + 1 == keys.length ? 0 : (value.applyAsDouble(keys[i + 1]) - end) / (keys[i + 1].tick - b.tick);
        return Mth.lerp(t * t * (3 - 2 * t), start, end)
                + dt * t * (1 - t) * ((1 - t) * tangent(before, slope) - t * tangent(slope, after));
    }

    private static double tangent(double a, double b) {
        return a * b <= 0 ? 0 : 2 * a * b / (a + b);
    }

    // Cross section from outside to inside. Separate contours have independent timing and taper.
    private record Layer(double offset, double size, int outerGray, int innerGray, double strength) {}
    private static final Layer HAZE = new Layer(-.42, 1.9, 0, 0, .28);
    private static final Layer BODY = new Layer(0, 1, 82, 0, .98);
    private static final Layer EDGE = new Layer(-.06, .28, 255, 152, 1);
    private static final Layer ECHO = new Layer(1.26, .12, 58, 0, .9);

    void draw(VertexConsumer out, Matrix4f matrix, Vec3 origin, Vec3 front, Vec3 right, double tick, int tint) {
        // Keep contact on the original tick, then stretch only the lingering arc.
        if (tick > 2) tick = 2 + (tick - 2) / 1.5;
        Key key = frame(tick);
        layer(out, matrix, origin, front, right, key, tint, HAZE);
        layer(out, matrix, origin, front, right, key, tint, BODY);
        layer(out, matrix, origin, front, right, key, tint, EDGE);
        if (this != DROP && tick > .55) {
            layer(out, matrix, origin, front, right, frame(tick - .55), tint, ECHO);
        }
    }

    private void layer(VertexConsumer out, Matrix4f matrix, Vec3 origin, Vec3 front, Vec3 right,
                       Key key, int tint, Layer layer) {
        double dx = end.x - start.x, dy = end.y - start.y;
        double length = Math.hypot(dx, dy);
        Vec3 normal = right.scale(-dy / length).add(0, dx / length, 0);
        if (this == THRUST) normal = layer == ECHO ? right : new Vec3(0, 1, 0);
        double span = switch (this) {
            case CROSS_DOWN -> 2.12;
            case CROSS_UP -> 1.86;
            default -> 1.5;
        };
        int steps = Math.max(6, (int) Math.ceil(48 * (key.head - key.tail)));
        Vec3 lastA = null, lastB = null;
        int lastAlpha = 0;
        for (int i = 0; i <= steps; i++) {
            double u = (double) i / steps;
            double t = Mth.lerp(u, key.tail, key.head);
            double a = (1 - t) * (1 - t), b = 2 * t * (1 - t), c = t * t;
            double x = (a * start.x + b * control.x + c * end.x) * key.span * span;
            double y = a * start.y + b * control.y + c * end.y;
            double z = a * start.z + b * (control.z + 2 * key.bow) + c * end.z;
            double envelope = Math.max(0, Math.sin(Math.PI * u));
            double width = key.width * Math.sqrt(envelope) * (.67 + .66 * u);
            Vec3 center = origin.add(right.scale(x)).add(0, y, 0).add(front.scale(z));
            Vec3 across = normal.scale(width * 1.4).subtract(front.scale(width * .68));
            double offset = this == THRUST ? -layer.size / 2 : layer.offset;
            Vec3 outer = center.add(across.scale(offset));
            Vec3 inner = outer.add(across.scale(layer.size));
            int alpha = (int) (255 * key.light * layer.strength * Math.min(1, envelope * 2.6));
            if (i > 0) {
                vertex(out, matrix, lastA, tint, layer.outerGray, lastAlpha);
                vertex(out, matrix, outer, tint, layer.outerGray, alpha);
                vertex(out, matrix, inner, tint, layer.innerGray, innerAlpha(layer, alpha));
                vertex(out, matrix, lastB, tint, layer.innerGray, innerAlpha(layer, lastAlpha));
            }
            lastA = outer;
            lastB = inner;
            lastAlpha = alpha;
        }
    }

    private static int innerAlpha(Layer layer, int alpha) {
        return layer == BODY || layer == HAZE ? 0 : alpha / 2;
    }

    // The sword supplies only the base point. The trail rises along world Y.
    static void plunge(VertexConsumer out, Matrix4f pose, Vec3 tip, float elapsed, int tint) {
        double grow = Math.sin(Math.min(1, elapsed / 2.5) * Math.PI / 2);
        double length = grow * (6.1 + .18 * Math.sin(elapsed * 1.4));
        if (length <= 0) return;
        Vec3 up = new Vec3(0, 1, 0);
        for (Vec3 axis : new Vec3[]{new Vec3(1, 0, 0), new Vec3(0, 0, 1)}) {
            Vec3 prev = tip, prevSide = Vec3.ZERO;
            int prevAlpha = 0;
            for (int i = 1; i <= 24; i++) {
                double t = i / 24.0;
                double wave = Math.sin(11 * t - elapsed * 1.6);
                double radius = .23 * grow * Math.pow(Math.sin(Math.PI * t), .65)
                        * (1.35 - t) * (1 + .13 * wave);
                Vec3 mid = tip.add(up.scale(t * length));
                Vec3 side = axis.scale(radius);
                int alpha = (int) (235 * Math.min(1, t * 10) * (1 - t * t * t));
                for (int sign = -1; sign <= 1; sign += 2) {
                    Vec3 a = prev.add(prevSide.scale(sign * .28));
                    Vec3 b = mid.add(side.scale(sign * .28));
                    vertex(out, pose, prev, tint, 255, prevAlpha);
                    vertex(out, pose, mid, tint, 255, alpha);
                    vertex(out, pose, b, tint, 44, alpha * 3 / 4);
                    vertex(out, pose, a, tint, 44, prevAlpha * 3 / 4);
                    vertex(out, pose, a, tint, 44, prevAlpha * 3 / 4);
                    vertex(out, pose, b, tint, 44, alpha * 3 / 4);
                    vertex(out, pose, mid.add(side.scale(sign)), tint, 0, 0);
                    vertex(out, pose, prev.add(prevSide.scale(sign)), tint, 0, 0);
                }
                prev = mid;
                prevSide = side;
                prevAlpha = alpha;
            }
        }
    }

    private static void vertex(VertexConsumer out, Matrix4f m, Vec3 point, int tint, int gray, int alpha) {
        out.vertex(m, (float) point.x, (float) point.y, (float) point.z)
                .color(channel(tint, 16, gray), channel(tint, 8, gray), channel(tint, 0, gray), alpha).endVertex();
    }

    private static int channel(int tint, int shift, int gray) {
        return gray + (255 - gray) * ((tint >> shift) & 255) / 255;
    }
}
