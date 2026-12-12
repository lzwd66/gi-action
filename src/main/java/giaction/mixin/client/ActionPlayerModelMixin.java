package giaction.mixin.client;

import giaction.client.CommonPlayerRig;
import giaction.client.GliderKnee;
import giaction.client.PartyPortrait;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PlayerModel.class)
abstract class ActionPlayerModelMixin {
    @Unique private ModelPart[] giaction$parts;
    @Unique private PartPose[] giaction$vanillaPose;
    @Unique private boolean giaction$hasPose;

    @Inject(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", at = @At("HEAD"))
    private void giaction$restorePose(LivingEntity entity, float stride, float strength, float age,
                                     float headYaw, float headPitch, CallbackInfo callback) {
        if (giaction$hasPose) {
            for (int index = 0; index < giaction$parts.length; index++) {
                var part = giaction$parts[index];
                var pose = giaction$vanillaPose[index];
                part.setPos(pose.x, pose.y, pose.z);
                part.setRotation(pose.xRot, pose.yRot, pose.zRot);
                GliderKnee.setBend(part, 0);
            }
            giaction$hasPose = false;
        }
    }

    @Inject(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", at = @At("TAIL"))
    private void giaction$animate(LivingEntity entity, float stride, float strength, float age,
                                 float headYaw, float headPitch, CallbackInfo callback) {
        if (entity instanceof Player player) {
            float lift = PartyPortrait.weaponLift(player);
            boolean animate = CommonPlayerRig.animates(player);
            if (!animate && lift == 0) {
                return;
            }
            var model = (PlayerModel<?>) (Object) this;
            if (giaction$parts == null) {
                giaction$parts = new ModelPart[]{model.head, model.body, model.rightArm, model.leftArm,
                        model.rightLeg, model.leftLeg, model.hat, model.jacket, model.rightSleeve,
                        model.leftSleeve, model.rightPants, model.leftPants};
                giaction$vanillaPose = new PartPose[giaction$parts.length];
            }
            for (int index = 0; index < giaction$parts.length; index++) {
                giaction$vanillaPose[index] = giaction$parts[index].storePose();
            }
            giaction$hasPose = true;
            if (animate) {
                CommonPlayerRig.apply(model, player, stride, strength, age);
            } else {
                boolean right = player.getMainArm() == HumanoidArm.RIGHT;
                var arm = right ? model.rightArm : model.leftArm;
                arm.xRot -= 1.15F * lift;
                arm.yRot += (right ? 0.18F : -0.18F) * lift;
                arm.zRot += (right ? 0.24F : -0.24F) * lift;
                (right ? model.rightSleeve : model.leftSleeve).copyFrom(arm);
            }
        }
    }
}
