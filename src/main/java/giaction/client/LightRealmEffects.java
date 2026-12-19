package giaction.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

import static java.lang.Math.*;

/** World-space light realm motif. Progress follows game ticks, not wall time. */
final class LightRealmEffects {
    private static final int WHITE = 0xFFFEF6, INK = 0x151329, ICE = 0xB7DEFF;
    private static final int[] SPECTRUM = {0xFF94BC,0xFFBC72,0xFFF7A1,0x82FFD9,0x65DFFF,0x998AFF,0xF397FF};
    private static final BufferBuilder MESH = new BufferBuilder(262144);
    private static final double TAU = PI*2;
    private final Matrix4f matrix;
    private final Vec3 right, up;
    private final double time, scale, phase, opacity, opening;
    private final boolean burst;

    static void draw(Matrix4f matrix, Vec3 eye, int radius, float progress, long seed) {
        var fx = new LightRealmEffects(matrix, eye, radius, progress, seed);
        batch(() -> {
            if (radius == 6) fx.shockwave();
            else fx.compose();
        });
    }

    static void batch(Runnable draw) {
        var previous = RenderSystem.getShader();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        try {
            RenderSystem.setShader(GameRenderer::getPositionColorShader);
            MESH.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
            draw.run();
            BufferUploader.drawWithShader(MESH.end());
        } finally {
            RenderSystem.setShader(() -> previous);
            RenderSystem.enableCull();
            RenderSystem.depthMask(true);
            RenderSystem.disableBlend();
        }
    }

    LightRealmEffects(Matrix4f m, Vec3 eye, int radius, float t, long seed) {
        matrix = m;
        Vec3 side = new Vec3(0,1,0).cross(eye);
        right = side.lengthSqr() < 1e-8 ? new Vec3(1,0,0) : side.normalize();
        up = eye.cross(right).normalize();
        time = t;
        burst = radius > 2;
        scale = radius * .5;
        phase = (seed & 65535) * TAU / 65536;
        opacity = smooth(t/.09) * smooth((1-t)/.3);
        opening = 1-pow(1-Mth.clamp((t-.1)/.55,0,1),3);
    }

    private static double smooth(double x) {
        x = Mth.clamp(x,0,1);
        return x*x*(3-2*x);
    }

    static int prism(double angle) {
        double f = (angle/TAU-floor(angle/TAU))*SPECTRUM.length;
        int i = (int)f % SPECTRUM.length;
        int a = SPECTRUM[i], b = SPECTRUM[(i+1)%SPECTRUM.length];
        double u = f-floor(f);
        return (int)Mth.lerp(u,a>>16,b>>16)<<16
                | (int)Mth.lerp(u,a>>8&255,b>>8&255)<<8
                | (int)Mth.lerp(u,a&255,b&255);
    }

    void vertex(Vec3 p, int color, double alpha) {
        MESH.vertex(matrix,(float)(p.x*scale),(float)(p.y*scale),(float)(p.z*scale))
                .color(color>>16&255,color>>8&255,color&255,(int)(255*Mth.clamp(alpha*opacity,0,1))).endVertex();
    }

    void line(Vec3 a, Vec3 b, double width, int rgb, double alpha) {
        var side=b.subtract(a).cross(right.cross(up)).normalize().scale(width);
        vertex(a.add(side),rgb,alpha); vertex(b.add(side),rgb,alpha);
        vertex(b.subtract(side),rgb,alpha); vertex(a.subtract(side),rgb,alpha);
    }

    private Vec3 plane(double x, double y) {
        return right.scale(x).add(up.scale(y));
    }

    void glow(Vec3 p, double x, double y, int color, double alpha) {
        Vec3 prev = p.add(right.scale(x));
        for (int i=1;i<=24;i++) {
            double a = TAU*i/24;
            Vec3 next = p.add(plane(x*cos(a),y*sin(a)));
            vertex(p,color,alpha); vertex(prev,color,0); vertex(next,color,0); vertex(p,color,alpha);
            prev = next;
        }
    }

    // Concave four-point silhouette with a narrow waist and long axial needles.
    void star(Vec3 p, double size, int color, double alpha, int steps) {
        Vec3 prev = p.add(right.scale(.75*size));
        for (int i=1;i<=steps;i++) {
            double a = TAU*i/steps;
            int exponent = steps > 16 ? 7 : 5;
            Vec3 next = p.add(plane(.75*size*pow(cos(a),exponent),size*pow(sin(a),exponent)));
            vertex(p,color,alpha); vertex(prev,color,alpha); vertex(next,color,alpha); vertex(p,color,alpha);
            prev = next;
        }
    }

    private Vec3 orbit(double a, double r, int lane) {
        if (lane < 0) return new Vec3(cos(a)*r,.024*sin(7*a-time*6)*r,sin(a)*r);
        if (lane==0) return plane(cos(a)*r,sin(a)*r);
        double tilt = lane==1 ? .34 : -.42;
        return new Vec3(cos(a)*r, (tilt*sin(a+phase)+.08*sin(a*3-time*7))*r, sin(a)*r);
    }

    private void arc(int lane, double a, double b, double r, double width, int color, double alpha) {
        vertex(orbit(a,r-width,lane),color,alpha); vertex(orbit(a,r+width,lane),color,alpha);
        vertex(orbit(b,r+width,lane),color,alpha); vertex(orbit(b,r-width,lane),color,alpha);
    }

    private void halo(int lane) {
        double radius = (.32+opening*(lane==0 ? .73 : 1.28)+time*.32)*(lane==2 ? .83 : 1);
        double turn = phase + (lane==2 ? -1 : 1)*time*(lane==0 ? 2.1 : 4.6);
        for (int i=0;i<96;i++) {
            double a = TAU*i/96+turn, b = a+TAU/96;
            double pulse = pow(.5+.5*cos(3*(a-turn)),6);
            double weight = lane==0 ? .53 : .92;
            double power = weight*(.26+.74*pulse)*opening;
            int hue = prism(2*a-turn*3+lane);
            arc(lane,a,b,radius,.075,WHITE,.23*power);
            arc(lane,a,b,radius,.039,WHITE,.29*power);
            arc(lane,a,b,radius+.027,.012,hue,(.32+.48*pow(.5+.5*cos(3*a-12*time),3))*power);
            arc(lane,a,b,radius-.025,.006,ICE,.6*power);
            arc(lane,a,b,radius,.009+.009*pulse,WHITE,1.6*power);
            if (i%32==0) {
                Vec3 point = orbit(a,radius,lane);
                glow(point,.23,.19,hue,.46*opening);
                star(point,.115,WHITE,opening,16);
            }
        }
    }

    // Local units are half the world radius. The white crest leads the spectral wake.
    private void shockwave() {
        double r = 2*(1-pow(1-time,2));
        double strength = 1-time*time;
        for (int i=0;i<112;i++) {
            double a = TAU*i/112, b = TAU*(i+1)/112;
            int hue = prism(2*a+phase-time*5);
            double glint = pow(.5+.5*cos(7*a-time*6),4);
            arc(-1,a,b,r*.91,r*.09,WHITE,.16*strength);
            arc(-1,a,b,r-.025,.018,INK,.38*strength);
            arc(-1,a,b,r,.025,WHITE,.85*strength);
            arc(-1,a,b,r,.011,WHITE,strength);
            arc(-1,a,b,r*.84,.005,WHITE,.48*strength);
            Vec3 point = orbit(a,r,-1);
            glow(point,.09,.06,WHITE,(.28+.5*glint)*strength);
            if (i%8==0) {
                Vec3 spark = point.add(0,.22*sin(PI*time)*(.5+glint),0);
                glow(spark,.075,.17,hue,.75*strength);
                star(spark,.064,WHITE,strength,16);
            }
        }
    }

    private void compose() {
        double flash = exp(-pow((time-.24)*10,2));
        double size = (.15+.66*smooth(time/.23)+.24*flash)*(1-.42*smooth((time-.65)/.35));
        glow(Vec3.ZERO,1.28,1.28,ICE,.22+.22*flash);
        glow(Vec3.ZERO,1.8,.075,WHITE,.33+.45*flash);
        halo(0);
        halo(1);
        if (burst) halo(2);
        // Staggered vertical filaments pass through the rings, with a spectral leading edge.
        int count = burst ? 44 : 22;
        for (int i=0;i<count;i++) {
            double a = phase+i*2.39996, q = time*1.45+i*.618034;
            double u = q-floor(q), flicker = sin(PI*u)*opening;
            double r = (.54+.94*abs(sin(i*13.1)))*(.4+.6*opening);
            Vec3 p = new Vec3(r*cos(a), (u-.6)*2.3, r*sin(a));
            int hue = prism(a+time*4);
            Vec3 edge = right.scale(.007);
            Vec3 tail = p.add(0,-(.12+.63*u),0);
            vertex(tail.subtract(edge),hue,0); vertex(tail.add(edge),hue,0);
            vertex(p.add(edge),WHITE,.69*flicker); vertex(p.subtract(edge),WHITE,.69*flicker);
            glow(p,.065,.088,hue,.68*flicker);
            if (i%4==0) star(p,.073,WHITE,flicker,16);
        }
        // Short diffraction rays separate into spectral tips as the white core opens.
        for (int i=0;i<8;i++) {
            double a = i*TAU/8+.38+time*.24;
            double reach = (.46+.53*flash+.19*cos(i*5+phase))*opening;
            Vec3 tip = plane(cos(a)*reach,sin(a)*reach);
            Vec3 side = plane(-sin(a)*.032,cos(a)*.032);
            int hue = prism(a+time*3);
            vertex(Vec3.ZERO,WHITE,.8); vertex(tip.subtract(side),hue,0);
            vertex(tip.add(side),hue,0); vertex(Vec3.ZERO,WHITE,.8);
            glow(tip,.077,.077,hue,.48*opening);
        }
        glow(Vec3.ZERO,.58,.61,WHITE,.72);
        star(Vec3.ZERO,size*1.37,INK,.88,48);
        star(Vec3.ZERO,size*1.14,prism(phase+time*5),.91,48);
        star(Vec3.ZERO,size,WHITE,1,48);
        glow(Vec3.ZERO,.26,.26,WHITE,.96);
        glow(Vec3.ZERO,size*1.36,.028,WHITE,.76);
        glow(Vec3.ZERO,.046,size*1.6,WHITE,.55);
    }
}
