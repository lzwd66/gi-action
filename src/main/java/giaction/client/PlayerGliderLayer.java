package giaction.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import giaction.GIAction;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.renderer.GeoObjectRenderer;
import software.bernie.geckolib.util.RenderUtils;

import java.util.EnumSet;

@Mod.EventBusSubscriber(modid = GIAction.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class PlayerGliderLayer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
    private static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath(GIAction.MOD_ID, "textures/entity/player_glider.png");
    private static final RenderType MATERIAL = RenderType.entityCutoutNoCull(TEXTURE);
    private static final GeoObjectRenderer<CommonPlayerMotion> GEOMETRY = new GeoObjectRenderer<>(CommonPlayerRig.INSTANCE);
    private static final ModelPart.Cube STRAP = new ModelPart.Cube(112, 40, -0.18F, 0, -0.18F,
            0.36F, 16, 0.36F, 0, 0, 0, false, 128, 64, EnumSet.allOf(Direction.class));

    private final float gripOffset;

    private PlayerGliderLayer(PlayerRenderer parent, boolean slim) {
        super(parent);
        gripOffset = (slim ? 0.5F : 1) / 16F;
    }

    @SubscribeEvent
    public static void addLayers(EntityRenderersEvent.AddLayers event) {
        for (String skin : event.getSkins()) {
            if (event.getPlayerSkin(skin) instanceof PlayerRenderer renderer) {
                renderer.addLayer(new PlayerGliderLayer(renderer, "slim".equals(skin)));
            }
        }
    }

    @Override
    public void render(PoseStack poses, MultiBufferSource buffers, int light, AbstractClientPlayer player,
                       float stride, float strength, float partialTick, float age, float yaw, float pitch) {
        if (player.isInvisible()) {
            return;
        }
        var parts = CommonPlayerRig.gliderBones(player, stride, strength, age);
        if (parts == null || parts.canopy().getScaleX() < 0.08F) {
            return;
        }

        var vertices = buffers.getBuffer(MATERIAL);
        poses.pushPose();
        toGeckoSpace(poses);
        transformHierarchy(poses, parts.canopy().getParent());
        GEOMETRY.renderRecursively(poses, parts.motion(), parts.canopy(), MATERIAL, buffers, vertices, true,
                partialTick, light, OverlayTexture.NO_OVERLAY, 1, 1, 1, 1);
        poses.popPose();

        float width = Math.min(parts.canopy().getScaleX() * 2, 1);
        var model = getParentModel();
        renderStrap(poses, vertices, light, grip(model.rightArm, -gripOffset), tie(parts.rightTie()), width);
        renderStrap(poses, vertices, light, grip(model.leftArm, gripOffset), tie(parts.leftTie()), width);
    }

    private static Vector3f grip(ModelPart arm, float x) {
        var hand = new PoseStack();
        arm.translateAndRotate(hand);
        return hand.last().pose().transformPosition(new Vector3f(x, 9 / 16F, -0.8F / 16F));
    }

    private static Vector3f tie(GeoBone bone) {
        var pose = new PoseStack();
        toGeckoSpace(pose);
        transformHierarchy(pose, bone);
        return pose.last().pose().transformPosition(new Vector3f(
                bone.getPivotX() / 16F, bone.getPivotY() / 16F, bone.getPivotZ() / 16F));
    }

    private static void toGeckoSpace(PoseStack poses) {
        // The Gecko rig uses feet as its origin and Y-up, while PlayerModel uses Y-down with feet at Y=24.
        poses.translate(0, 24 / 16F, 0);
        poses.scale(-1, -1, 1);
    }

    private static void transformHierarchy(PoseStack poses, GeoBone bone) {
        if (bone.getParent() != null) {
            transformHierarchy(poses, bone.getParent());
        }
        RenderUtils.prepMatrixForBone(poses, bone);
    }

    private static void renderStrap(PoseStack poses, VertexConsumer vertices, int light,
                                    Vector3f hand, Vector3f anchor, float width) {
        Vector3f direction = anchor.sub(hand);
        float length = direction.length();
        if (length < 0.001F) {
            return;
        }
        poses.pushPose();
        poses.translate(hand.x, hand.y, hand.z);
        poses.mulPose(new Quaternionf().rotationTo(0, 1, 0, direction.x / length, direction.y / length, direction.z / length));
        poses.scale(width, length, width);
        STRAP.compile(poses.last(), vertices, light, OverlayTexture.NO_OVERLAY, 1, 1, 1, 1);
        poses.popPose();
    }
}
