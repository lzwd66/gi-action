package giaction.mixin;

import giaction.movement.ActionMotion;
import giaction.attack.sword_common_1.SwordStage;
import giaction.movement.ActionStamina;
import giaction.world.PlayerStagger;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;

@Mixin(Player.class)
abstract class PlayerMotionMixin implements giaction.party.PartyDeath.Access, ActionMotion, PlayerStagger.Access, giaction.element.Crystals.Access {
    @Unique private static final EntityDataAccessor<Long> giaction$down =
            SynchedEntityData.defineId(Player.class, EntityDataSerializers.LONG);
    @Override public long giaction$downUntil() { return giaction$data().get(giaction$down); }
    @Override public void giaction$downUntil(long end) { giaction$data().set(giaction$down,end); }

    @Unique private static final EntityDataAccessor<Integer> giaction$shield =
            SynchedEntityData.defineId(Player.class, EntityDataSerializers.INT);
    @Override public int giaction$shieldColor() { return giaction$data().get(giaction$shield); }
    @Override public void giaction$shieldColor(int color) { giaction$data().set(giaction$shield, color); }

    @Unique private static final EntityDataAccessor<Byte> giaction$feedback =
            SynchedEntityData.defineId(Player.class, EntityDataSerializers.BYTE);

    @Override public byte giaction$hurtFeedback() { return giaction$data().get(giaction$feedback); }
    @Override public void giaction$hurtFeedback(byte feedback) {
        if (giaction$hurtFeedback() == feedback) return;
        giaction$data().set(giaction$feedback, feedback);
        // Send changes before vanilla's damage packet so even the first frame uses the correct flag.
        if ((Object) this instanceof ServerPlayer player) {
            player.connection.send(new ClientboundSetEntityDataPacket(player.getId(), List.of(
                    SynchedEntityData.DataValue.create(giaction$feedback, feedback))));
        }
    }

    @Unique private final PlayerStagger giaction$stagger = new PlayerStagger();

    @Override public PlayerStagger giaction$stagger() { return giaction$stagger; }

    @Unique private static final EntityDataAccessor<Boolean> giaction$active =
            SynchedEntityData.defineId(Player.class, EntityDataSerializers.BOOLEAN);
    @Unique private static final EntityDataAccessor<Float> giaction$facing =
            SynchedEntityData.defineId(Player.class, EntityDataSerializers.FLOAT);
    @Unique private static final EntityDataAccessor<Byte> giaction$wall =
            SynchedEntityData.defineId(Player.class, EntityDataSerializers.BYTE);
    @Unique private static final EntityDataAccessor<Byte> giaction$attack =
            SynchedEntityData.defineId(Player.class, EntityDataSerializers.BYTE);
    @Unique private static final EntityDataAccessor<Integer> giaction$targetId =
            SynchedEntityData.defineId(Player.class, EntityDataSerializers.INT);
    @Unique private static final EntityDataAccessor<Boolean> giaction$dash =
            SynchedEntityData.defineId(Player.class, EntityDataSerializers.BOOLEAN);
    @Unique private static final EntityDataAccessor<CompoundTag> giaction$mantle =
            SynchedEntityData.defineId(Player.class, EntityDataSerializers.COMPOUND_TAG);
    @Unique private static final EntityDataAccessor<Integer> giaction$climbJump =
            SynchedEntityData.defineId(Player.class, EntityDataSerializers.INT);
    @Unique private static final EntityDataAccessor<Integer> giaction$stamina =
            SynchedEntityData.defineId(Player.class, EntityDataSerializers.INT);
    @Unique private static final EntityDataAccessor<Boolean> giaction$glide =
            SynchedEntityData.defineId(Player.class, EntityDataSerializers.BOOLEAN);

    @Inject(method = "defineSynchedData", at = @At("TAIL"))
    private void giaction$defineMotion(CallbackInfo callback) {
        var data = giaction$data();
        data.define(giaction$down,0L);
        data.define(giaction$feedback, PlayerStagger.NORMAL);
        data.define(giaction$active, false);
        data.define(giaction$facing, 0F);
        data.define(giaction$wall, (byte) -1);
        data.define(giaction$attack, (byte) 0);
        data.define(giaction$targetId, -1);
        data.define(giaction$dash, false);
        data.define(giaction$mantle, new CompoundTag());
        data.define(giaction$climbJump, 0);
        data.define(giaction$stamina, ActionStamina.MAX);
        data.define(giaction$glide, false);
        data.define(giaction$shield, 0);
    }

    @Inject(method = "travel", at = @At("HEAD"), cancellable = true)
    private void giaction$holdServerTraversal(Vec3 input, CallbackInfo callback) {
        if ((Object) this instanceof ServerPlayer player && (giaction$wall() != null
                || giaction$gliding() && ActionMotion.canGlide(player, false))) {
            // The owner sends the resulting positions. Avoid integrating gravity twice.
            player.setDeltaMovement(Vec3.ZERO);
            player.resetFallDistance();
            callback.cancel();
        }
    }

    @Inject(method = "tryToStartFallFlying", at = @At("HEAD"), cancellable = true)
    private void giaction$blockElytraAttempt(CallbackInfoReturnable<Boolean> callback) {
        if (giaction$active()) {
            callback.setReturnValue(false);
        }
    }

    @Inject(method = "startFallFlying", at = @At("HEAD"), cancellable = true)
    private void giaction$blockElytraStart(CallbackInfo callback) {
        if (giaction$active()) {
            callback.cancel();
        }
    }

    @Override public boolean giaction$active() { return giaction$data().get(giaction$active); }
    @Override public void giaction$setActive(boolean active) { giaction$data().set(giaction$active, active); }
    @Override public int giaction$stamina() { return giaction$data().get(giaction$stamina); }
    @Override public void giaction$setStamina(int stamina) { giaction$data().set(giaction$stamina, stamina); }
    @Override public float giaction$facing() { return giaction$data().get(giaction$facing); }
    @Override public void giaction$setFacing(float yaw) { giaction$data().set(giaction$facing, yaw); }
    @Override public SwordStage giaction$attack() {
        return SwordStage.byId(giaction$data().get(giaction$attack));
    }

    @Override public int giaction$attackData() {
        return giaction$data().get(giaction$attack) & 255;
    }

    @Override public void giaction$setAttack(SwordStage attack, int rarity) {
        // Low nibble = stage, next three bits = model tier, high bit restarts identical clips.
        int token = attack == SwordStage.NONE ? 0
                : attack.ordinal() | (rarity << 4) | ((giaction$attackData() ^ 128) & 128);
        giaction$data().set(giaction$attack, (byte) token);
    }

    @Override public int giaction$targetId() { return giaction$data().get(giaction$targetId); }
    @Override public void giaction$setTargetId(int id) { giaction$data().set(giaction$targetId, id); }

    @Override public boolean giaction$dashing() { return giaction$data().get(giaction$dash); }
    @Override
    public void giaction$setDashing(boolean dashing) {
        var data = giaction$data();
        if (data.get(giaction$dash) == dashing) {
            return;
        }
        data.set(giaction$dash, dashing);
        if (dashing && (Object) this instanceof ServerPlayer player) {
            // The owner must receive dash state before the Speed III boost can affect the camera.
            player.connection.send(new ClientboundSetEntityDataPacket(player.getId(), List.of(
                    SynchedEntityData.DataValue.create(giaction$dash, true),
                    SynchedEntityData.DataValue.create(giaction$facing, data.get(giaction$facing)))));
        }
    }

    @Override
    public Direction giaction$wall() {
        byte wall = giaction$data().get(giaction$wall);
        return wall < 0 ? null : Direction.from2DDataValue(wall);
    }

    @Override
    public void giaction$setWall(Direction wall) {
        giaction$data().set(giaction$wall, wall == null ? (byte) -1 : (byte) wall.get2DDataValue());
    }

    @Override
    public boolean giaction$mantling() {
        return !giaction$data().get(giaction$mantle).isEmpty();
    }

    @Override
    public Mantle giaction$mantle() {
        var tag = giaction$data().get(giaction$mantle);
        if (tag.isEmpty()) {
            return null;
        }
        return new Mantle(new Vec3(tag.getDouble("StartX"), tag.getDouble("StartY"), tag.getDouble("StartZ")),
                new Vec3(tag.getDouble("EndX"), tag.getDouble("EndY"), tag.getDouble("EndZ")));
    }

    @Override
    public void giaction$setMantle(Mantle mantle) {
        var tag = new CompoundTag();
        if (mantle != null) {
            tag.putDouble("StartX", mantle.start().x);
            tag.putDouble("StartY", mantle.start().y);
            tag.putDouble("StartZ", mantle.start().z);
            tag.putDouble("EndX", mantle.landing().x);
            tag.putDouble("EndY", mantle.landing().y);
            tag.putDouble("EndZ", mantle.landing().z);
        }
        giaction$data().set(giaction$mantle, tag);
    }

    @Override
    public void giaction$syncClimb() {
        if ((Object) this instanceof ServerPlayer player) {
            var data = giaction$data();
            player.connection.send(new ClientboundSetEntityDataPacket(player.getId(), List.of(
                    SynchedEntityData.DataValue.create(giaction$wall, data.get(giaction$wall)),
                    SynchedEntityData.DataValue.create(giaction$facing, data.get(giaction$facing)),
                    SynchedEntityData.DataValue.create(giaction$mantle, data.get(giaction$mantle)))));
        }
    }

    @Override
    public int giaction$climbJumpSequence() {
        return giaction$data().get(giaction$climbJump);
    }

    @Override
    public void giaction$signalClimbJump() {
        int sequence = giaction$climbJumpSequence() + 1;
        giaction$data().set(giaction$climbJump, sequence);
        if ((Object) this instanceof ServerPlayer player && player.connection != null) {
            player.connection.send(new ClientboundSetEntityDataPacket(player.getId(), List.of(
                    SynchedEntityData.DataValue.create(giaction$climbJump, sequence),
                    SynchedEntityData.DataValue.create(giaction$stamina, giaction$stamina()))));
        }
    }

    @Override
    public boolean giaction$gliding() {
        return giaction$data().get(giaction$glide);
    }

    @Override
    public void giaction$setGliding(boolean gliding) {
        if (giaction$gliding() == gliding) {
            return;
        }
        giaction$data().set(giaction$glide, gliding);
        if ((Object) this instanceof ServerPlayer player && player.connection != null) {
            player.connection.send(new ClientboundSetEntityDataPacket(player.getId(), List.of(
                    SynchedEntityData.DataValue.create(giaction$glide, gliding),
                    SynchedEntityData.DataValue.create(giaction$stamina, giaction$stamina()))));
        }
    }

    @Unique
    private SynchedEntityData giaction$data() {
        return ((Player) (Object) this).getEntityData();
    }
}
