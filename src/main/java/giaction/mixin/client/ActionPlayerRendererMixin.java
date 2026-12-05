package giaction.mixin.client;

import giaction.client.ActionPlayerAnimation;
import giaction.client.ClientActionMotion;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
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
                ? ActionPlayerAnimation.facing(player, 1) : entity.yBodyRot;
    }

    @Redirect(method = "render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At(value = "FIELD", target = "Lnet/minecraft/world/entity/LivingEntity;yBodyRotO:F", ordinal = 0))
    private float giaction$previousFacing(LivingEntity entity) {
        return entity instanceof Player player && ClientActionMotion.animates(player)
                ? ActionPlayerAnimation.facing(player, 0) : entity.yBodyRotO;
    }
}
