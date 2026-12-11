package giaction.mixin;

import giaction.movement.ActionMotion;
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

import java.util.List;

@Mixin(Player.class)
abstract class PlayerMotionMixin implements ActionMotion {
    @Unique private static final EntityDataAccessor<Boolean> giaction$active =
            SynchedEntityData.defineId(Player.class, EntityDataSerializers.BOOLEAN);
    @Unique private static final EntityDataAccessor<Float> giaction$facing =
            SynchedEntityData.defineId(Player.class, EntityDataSerializers.FLOAT);
    @Unique private static final EntityDataAccessor<Byte> giaction$wall =
            SynchedEntityData.defineId(Player.class, EntityDataSerializers.BYTE);
    @Unique private static final EntityDataAccessor<Boolean> giaction$dash =
            SynchedEntityData.defineId(Player.class, EntityDataSerializers.BOOLEAN);
    @Unique private static final EntityDataAccessor<CompoundTag> giaction$mantle =
            SynchedEntityData.defineId(Player.class, EntityDataSerializers.COMPOUND_TAG);
    @Unique private static final EntityDataAccessor<Integer> giaction$climbJump =
            SynchedEntityData.defineId(Player.class, EntityDataSerializers.INT);

    @Inject(method = "defineSynchedData", at = @At("TAIL"))
    private void giaction$defineMotion(CallbackInfo callback) {
        var data = giaction$data();
        data.define(giaction$active, false);
        data.define(giaction$facing, 0F);
        data.define(giaction$wall, (byte) -1);
        data.define(giaction$dash, false);
        data.define(giaction$mantle, new CompoundTag());
        data.define(giaction$climbJump, 0);
    }

    @Inject(method = "travel", at = @At("HEAD"), cancellable = true)
    private void giaction$holdServerClimb(Vec3 input, CallbackInfo callback) {
        if ((Object) this instanceof ServerPlayer player && giaction$wall() != null) {
            // The client sends climbing positions. Do not integrate vanilla gravity between movement packets.
            player.setDeltaMovement(Vec3.ZERO);
            player.resetFallDistance();
            callback.cancel();
        }
    }

    @Override public boolean giaction$active() { return giaction$data().get(giaction$active); }
    @Override public void giaction$setActive(boolean active) { giaction$data().set(giaction$active, active); }
    @Override public float giaction$facing() { return giaction$data().get(giaction$facing); }
    @Override public void giaction$setFacing(float yaw) { giaction$data().set(giaction$facing, yaw); }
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
        giaction$data().set(giaction$climbJump, giaction$climbJumpSequence() + 1);
    }

    @Unique
    private SynchedEntityData giaction$data() {
        return ((Player) (Object) this).getEntityData();
    }
}
