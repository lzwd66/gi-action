package giaction.attack.sword_common_1.client;

import giaction.client.CommonPlayerMotion;
import giaction.client.CommonPlayerRig;
import giaction.client.WeaponPreview;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import giaction.movement.ActionMotion;
import giaction.attack.sword_common_1.SwordStage;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;

public final class SwordBlade {
    private SwordBlade() {}

    public static boolean draw(AbstractClientPlayer player, PlayerModel<?> model, ItemInHandRenderer renderer,
                               PoseStack pose, MultiBufferSource buffers, int light, float frame) {
        var motion = CommonPlayerMotion.get(player);
        if (motion == null || motion.attack() == SwordStage.NONE || !CommonPlayerRig.animates(player)) return false;
        if (player.isInvisible()) return true;
        var stage = motion.attack();
        boolean left = motion.leftHanded();
        float side = left ? 1 : -1;
        float time = motion.attackTime(frame);
        float fold = stage.duration == 0 ? 0 : Mth.clamp((time - stage.recover) / (stage.duration - stage.recover), 0, 1);
        float angle = switch (stage) {
            case PLUNGE, IMPACT -> 0;
            case HIT_2, HIT_4 -> -23;
            case HIT_3 -> -5;
            default -> -14;
        };
        pose.pushPose();
        (left ? model.leftArm : model.rightArm).translateAndRotate(pose);
        pose.translate(side * ("slim".equals(player.getModelName()) ? 0.5 : 1) / 16, 0.54, -0.03);
        pose.mulPose(Axis.XP.rotationDegrees(angle + 38 * fold * fold));
        pose.mulPose(Axis.YP.rotationDegrees(side * (35 + 45 * fold)));
        pose.mulPose(Axis.ZP.rotationDegrees(45));
        pose.translate(0.344, 0.344, 0);
        int tier = ActionMotion.of(player).giaction$attackData() >> 4 & 7;
        renderer.renderItem(player, WeaponPreview.sword(tier), ItemDisplayContext.NONE, left, pose, buffers, light);
        if (stage == SwordStage.PLUNGE && time > stage.recover && !player.onGround()) {
            SwordWaves.plunge(player, pose.last().pose(), time - stage.recover);
        }
        pose.popPose();
        return true;
    }
}
