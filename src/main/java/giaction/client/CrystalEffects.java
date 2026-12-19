package giaction.client;

import com.mojang.blaze3d.vertex.*;
import com.mojang.math.Axis;
import giaction.GIAction;
import giaction.element.Crystals;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;
import software.bernie.geckolib.cache.GeckoLibCache;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.renderer.GeoObjectRenderer;
import software.bernie.geckolib.util.RenderUtils;

import java.util.List;

@Mod.EventBusSubscriber(modid = GIAction.MOD_ID, value = Dist.CLIENT)
public final class CrystalEffects {
    private static final ResourceLocation MODEL = ResourceLocation.fromNamespaceAndPath(GIAction.MOD_ID,"geo/crystal_shard.geo.json");
    private static final RenderType MATERIAL = RenderType.entityCutoutNoCull(ResourceLocation.fromNamespaceAndPath(
            GIAction.MOD_ID, "textures/entity/crystal_shard.png"));
    private static final GeoObjectRenderer<CommonPlayerMotion> CUBES = new GeoObjectRenderer<>(CommonPlayerRig.INSTANCE);
    private static final MultiBufferSource.BufferSource BUFFER = MultiBufferSource.immediate(new BufferBuilder(65536));
    private static ClientLevel world;
    private static List<Crystals.Shard> drops = List.of();

    public static void update(List<Crystals.Shard> shards) {
        world = Minecraft.getInstance().level;
        drops = shards;
    }

    @SubscribeEvent
    public static void logout(net.minecraftforge.client.event.ClientPlayerNetworkEvent.LoggingOut event) {
        world = null;
        drops = List.of();
    }

    @SubscribeEvent
    public static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES) return;
        var mc = Minecraft.getInstance();
        if (world != mc.level) update(List.of());
        if (mc.level == null || mc.player == null) return;
        var pose = event.getPoseStack();
        Vec3 camera = event.getCamera().getPosition();
        float partial = event.getPartialTick();
        long now = mc.level.getGameTime();
        if (!drops.isEmpty() && ActionMode.isActive()) {
            var model = GeckoLibCache.getBakedModels().get(MODEL);
            if (model != null) for (var shard : drops) {
                float age = now - shard.born() + partial;
                Vec3 p = shard.pos().subtract(camera);
                if (age >= 300 || p.lengthSqr() > 64*64) continue;
                pose.pushPose();
                pose.translate(p.x, p.y + .065*Mth.sin(age*.12F), p.z);
                pose.mulPose(Axis.YP.rotation(age*.035F));
                float scale = Mth.clamp(Math.min(age/4, (300-age)/8), 0, 1);
                pose.scale(scale, scale, scale);
                pose.translate(0,-.25,0);
                for (var bone : model.topLevelBones()) draw(pose, bone, BUFFER.getBuffer(MATERIAL), shard.element().color());
                pose.popPose();
            }
        }
        for (var player : mc.level.players()) {
            int color = ((Crystals.Access)player).giaction$shieldColor();
            if (color == 0 || player.isInvisibleTo(mc.player) || !player.isAlive()) continue;
            Vec3 center = player.getPosition(partial).add(0, player.getBbHeight()*.5, 0).subtract(camera);
            if (center.lengthSqr() < 1.35*1.35 || center.lengthSqr() > 64*64) continue;
            pose.pushPose();
            pose.translate(center.x, center.y, center.z);
            sphere(BUFFER.getBuffer(ShieldLayer.SURFACE), pose.last().pose(), center, color,
                    .93F + .07F*Mth.sin((player.tickCount+partial)*.13F));
            pose.popPose();
        }
        BUFFER.endBatch();
    }

    static void draw(PoseStack pose, GeoBone bone, VertexConsumer buffer, int color) {
        pose.pushPose();
        RenderUtils.prepMatrixForBone(pose, bone);
        CUBES.renderCubesOfBone(pose, bone, buffer, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY,
                (color>>16&255)/255F, (color>>8&255)/255F, (color&255)/255F, 1);
        for (var child : bone.getChildBones()) draw(pose, child, buffer, color);
        pose.popPose();
    }

    // Preserve terrain and entity occlusion without masking effects inside the translucent shell.
    private abstract static class ShieldLayer extends RenderType {
        private ShieldLayer() {
            super("giaction_crystal_shield", DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS,
                    65536, false, false, () -> {}, () -> {});
        }

        static final RenderType SURFACE = create("giaction_crystal_shield", DefaultVertexFormat.POSITION_COLOR,
                VertexFormat.Mode.QUADS, 65536, false, false, CompositeState.builder()
                        .setShaderState(RENDERTYPE_LIGHTNING_SHADER)
                        .setTransparencyState(LIGHTNING_TRANSPARENCY)
                        .setWriteMaskState(COLOR_WRITE)
                        .createCompositeState(false));
    }

    // A faint surface with a brighter grazing-angle rim. Use world-space normals so
    // the silhouette follows the camera without rotating the geometry.
    private static final int LAT = 24, LON = 48;
    private static final Vec3[] NORMALS = new Vec3[(LAT+1)*LON];
    static {
        for (int i=0; i<=LAT; i++) for (int j=0; j<LON; j++) {
            double a = Math.PI*(i/(double)LAT-.5), b = 2*Math.PI*j/LON;
            NORMALS[i*LON+j] = new Vec3(Math.cos(a)*Math.cos(b), Math.sin(a), Math.cos(a)*Math.sin(b));
        }
    }

    private static void sphere(VertexConsumer v, Matrix4f m, Vec3 center, int rgb, float pulse) {
        for (int i=0; i<LAT; i++) for (int j=0; j<LON; j++) {
            int a = i*LON+j, b = i*LON+(j+1)%LON;
            vertex(v,m,center,rgb,pulse,NORMALS[a]);
            vertex(v,m,center,rgb,pulse,NORMALS[a+LON]);
            vertex(v,m,center,rgb,pulse,NORMALS[b+LON]);
            vertex(v,m,center,rgb,pulse,NORMALS[b]);
        }
    }

    private static void vertex(VertexConsumer v, Matrix4f m, Vec3 c, int rgb, float pulse, Vec3 n) {
        double dot = c.dot(n);
        double cos = Math.abs(dot+1.35)/Math.sqrt(Math.max(.0001,c.lengthSqr()+2.7*dot+1.35*1.35));
        double f = Math.max(0,1-cos);
        int alpha = (int)((6 + 82*f*f*f*f)*pulse);
        v.vertex(m,(float)n.x*1.35F,(float)n.y*1.35F,(float)n.z*1.35F).color((rgb&0xffffff)|(alpha<<24)).endVertex();
    }
}
