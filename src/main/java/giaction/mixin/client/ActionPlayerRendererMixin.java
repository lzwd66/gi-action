package giaction.mixin.client;

import giaction.client.ClientActionMotion;
import giaction.client.CommonPlayerMotion;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(LivingEntityRenderer.class)
abstract class ActionPlayerRendererMixin {
    @Redirect(method = "render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At(value = "FIELD", target = "Lnet/minecraft/world/entity/LivingEntity;yBodyRot:F", ordinal = 0))
    private float giaction$currentFacing(LivingEntity entity) {
        return entity instanceof Player player && ClientActionMotion.animates(player)
                ? CommonPlayerMotion.facing(player, 1) : entity.yBodyRot;
    }

    @Redirect(method = "render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At(value = "FIELD", target = "Lnet/minecraft/world/entity/LivingEntity;yBodyRotO:F", ordinal = 0))
    private float giaction$previousFacing(LivingEntity entity) {
        return entity instanceof Player player && ClientActionMotion.animates(player)
                ? CommonPlayerMotion.facing(player, 0) : entity.yBodyRotO;
    }

    @Redirect(method = "render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/model/EntityModel;setupAnim(Lnet/minecraft/world/entity/Entity;FFFFF)V"))
    private void giaction$faceAlongMovement(EntityModel<Entity> model, Entity entity, float stride, float strength,
                                           float age, float headYaw, float headPitch) {
        if (entity instanceof Player player && ClientActionMotion.animates(player)) {
            headYaw = 0;
            headPitch = 0;
        }
        model.setupAnim(entity, stride, strength, age, headYaw, headPitch);
    }
}
