package giaction.attack.sword_common_1.client;

import giaction.attack.sword_common_1.SwordStage;
import giaction.movement.ActionMotion;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

public final class SwordTravel {
    private SwordTravel() {}

    /** True only while the plunge draw suspends vanilla travel. */
    public static boolean apply(Player entity, int movementUnlock) {
        var combat = ActionMotion.of(entity);
        var stage = combat.giaction$attack();
        int elapsed = entity.tickCount - movementUnlock + stage.recover;
        if (stage.wave > 0 && elapsed <= stage.wave && combat.giaction$targetId() >= 0
                && !combat.giaction$dashing() && entity.onGround()
                && entity.level().getEntity(combat.giaction$targetId()) instanceof net.minecraft.world.entity.LivingEntity target
                && target.isAlive()) {
            float facing = combat.giaction$facing();
            double distance = target.position().subtract(entity.position()).horizontalDistance();
            double speed = stage.stepSpeed(elapsed, distance, target.getBbWidth());
            Vec3 step = ActionMotion.forward(facing).scale(speed);
            entity.setDeltaMovement(step.x, entity.getDeltaMovement().y, step.z);
        }
        if (stage == SwordStage.PLUNGE
                && !entity.onGround() && !entity.isInWater() && !entity.isInLava()) {
            // Suspend travel during the draw without erasing the distance already fallen.
            if (entity.tickCount < movementUnlock) {
                entity.setDeltaMovement(Vec3.ZERO);
                return true;
            }
            Vec3 velocity = entity.getDeltaMovement();
            entity.setDeltaMovement(velocity.x * 0.55, Math.max(-1.65, Math.min(-0.35, velocity.y - 0.19)), velocity.z * 0.55);
        }
        return false;
    }
}
