package giaction.mixin.client;

import giaction.client.ClientActionMotion;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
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
    @Shadow protected EntityModel<LivingEntity> model;

    @Inject(method = "render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;popPose()V", ordinal = 0))
    private void giaction$ice(LivingEntity entity, float yaw, float partial, PoseStack pose,
                              MultiBufferSource buffers, int light, CallbackInfo ci) {
        if (!giaction.client.ElementEffects.frozen(entity) || entity.isInvisible()) return;
        pose.pushPose();
        pose.translate(0, -.013, 0);
        pose.scale(1.018F, 1.018F, 1.018F);
        var ice = ResourceLocation.fromNamespaceAndPath("minecraft", "textures/block/ice.png");
        model.renderToBuffer(pose, buffers.getBuffer(RenderType.entityTranslucent(ice)),
                0xF000F0, OverlayTexture.NO_OVERLAY, .78F, .98F, 1, .78F);
        pose.popPose();
    }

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
