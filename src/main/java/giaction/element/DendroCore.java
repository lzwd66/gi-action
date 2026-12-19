package giaction.element;

import giaction.GIAction;
import giaction.element.ElementNetwork.Bloom;
import giaction.element.ElementNetwork.BloomStage;
import giaction.element.ReactionDamage.Origin;
import giaction.world.DamageNumbers;
import giaction.world.TargetRules;
import giaction.world.WorldLevel;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.NetworkHooks;
import net.minecraftforge.registries.*;

import java.util.Comparator;

import static giaction.element.ElementGauge.Reaction.*;

public final class DendroCore extends Entity {
    public static final DeferredRegister<EntityType<?>> TYPES = DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, GIAction.MOD_ID);
    public static final RegistryObject<EntityType<DendroCore>> TYPE = TYPES.register("dendro_core", () ->
            EntityType.Builder.<DendroCore>of(DendroCore::new, MobCategory.MISC).sized(.44F, .6F)
                    .clientTrackingRange(5).updateInterval(2).noSummon().fireImmune().build("giaction:dendro_core"));
    private static final EntityDataAccessor<Long> END = SynchedEntityData.defineId(DendroCore.class, EntityDataSerializers.LONG);
    public static final int LIFE = 120;
    private static final int FIELD = 32, SEARCH = 15;
    private Origin source;
    private int targetId = -1;
    private Vec3 destination;
    private boolean spent;

    private DendroCore(EntityType<? extends DendroCore> type, Level level) { super(type, level); }

    @Override protected void defineSynchedData() { entityData.define(END, 0L); }
    @Override public Packet<ClientGamePacketListener> getAddEntityPacket() { return NetworkHooks.getEntitySpawningPacket(this); }
    public long end() { return entityData.get(END); }
    private boolean available() { return !spent && !isRemoved() && end() > 0; }

    static void spawn(LivingEntity victim, Origin origin) {
        if (!(victim.level() instanceof ServerLevel level)) return;
        var core = new DendroCore(TYPE.get(), level);
        core.source = origin;
        core.entityData.set(END, level.getGameTime() + LIFE);
        core.setPos(victim.getX(), victim.getY() + Math.min(.6, victim.getBbHeight() * .45), victim.getZ());
        double a = level.random.nextDouble() * Math.PI * 2;
        core.setDeltaMovement(.13 * Math.cos(a), .16, .13 * Math.sin(a));
        var field = level.getEntitiesOfClass(DendroCore.class, core.getBoundingBox().inflate(FIELD),
                c -> c.available() && c.distanceToSqr(core) <= FIELD * FIELD);
        if (level.addFreshEntity(core) && field.size() >= 5)
            field.stream().min(Comparator.comparingLong(DendroCore::end)
                    .thenComparingInt(Entity::getId)).orElseThrow().detonate(BLOOM, null);
    }

    public void apply(Element element, Origin trigger) {
        if (!available() || level().isClientSide) return;
        if (element == Element.PYRO || element == Element.ELECTRO)
            giaction.character.traveler_light.TravelerCombat.reacted(this, trigger, Element.DENDRO, element);
        if (element == Element.PYRO) detonate(BURGEON, trigger);
        if (element == Element.ELECTRO) detonate(HYPERBLOOM, trigger);
    }

    public static void area(ServerLevel level, Vec3 point, double radius, double height, Element element, Origin origin) {
        if (element != Element.PYRO && element != Element.ELECTRO) return;
        var box = new AABB(point, point).inflate(radius, height, radius);
        for (var core : level.getEntitiesOfClass(DendroCore.class, box, DendroCore::available)) {
            var bounds = core.getBoundingBox();
            double y = height == radius ? point.y : bounds.getCenter().y;
            if (bounds.distanceToSqr(new Vec3(point.x, y, point.z)) <= radius * radius) core.apply(element, origin);
        }
    }

    @Override public boolean isPushable() { return false; }

    @Override public void thunderHit(ServerLevel level, LightningBolt bolt) {
        var cause = bolt.getCause();
        apply(Element.ELECTRO, cause == null ? new Origin(null, "", 20, 50)
                : Origin.player(cause, giaction.party.ServerParty.combatParty(cause)));
    }

    private LivingEntity lock(ServerLevel level, Vec3 point) {
        ServerPlayer caster = source.owner() == null ? null : level.getServer().getPlayerList().getPlayer(source.owner());
        var world = WorldLevel.get(level.getServer());
        LivingEntity enemy = null, fallback = null;
        double closest = Double.MAX_VALUE, alternate = Double.MAX_VALUE;
        for (var mob : level.getEntitiesOfClass(LivingEntity.class, new AABB(point,point).inflate(SEARCH))) {
            double d = mob.getBoundingBox().distanceToSqr(point);
            if (d > SEARCH * SEARCH || !mob.isAlive() || !mob.isAttackable() || mob.isSpectator()
                    || mob instanceof ArmorStand || mob.getUUID().equals(source.owner())
                    || caster != null && caster.isAlliedTo(mob)
                    || world.rules(TargetRules.Group.ATTACK).matches(caster,mob)) continue;
            if (d < closest && !TargetRules.friendly(mob) && !world.rules(TargetRules.Group.LOCK).matches(caster,mob)) {
                enemy = mob;
                closest = d;
            }
            if (d < alternate) {
                fallback = mob;
                alternate = d;
            }
        }
        return enemy != null ? enemy : fallback;
    }

    private void detonate(ElementGauge.Reaction kind, Origin trigger) {
        var level = (ServerLevel) level();
        Vec3 point = getBoundingBox().getCenter();
        if (trigger != null) source = trigger;
        int duration = 0;
        Vec3 launch = Vec3.ZERO;
        if (kind == HYPERBLOOM) {
            var target = lock(level, point);
            targetId = target == null ? -1 : target.getId();
            destination = target == null ? point : target.getBoundingBox().getCenter();
            duration = 13 + (int)Math.ceil(point.distanceTo(destination) * .85);
            // Uniform solid angle within 60 degrees of +Y.
            double y = .5 + random.nextDouble() * .5, a = random.nextDouble() * Math.PI * 2;
            double r = Math.sqrt(1 - y*y);
            launch = new Vec3(Math.cos(a)*r,y,Math.sin(a)*r);
            entityData.set(END, -(level.getGameTime() + duration));
            setDeltaMovement(Vec3.ZERO);
        } else spent = true;
        var event = new Bloom(getId(), BloomStage.valueOf(kind.name()), point, level.getGameTime(), launch, targetId, duration);
        for (var p : level.players()) {
            if (p.distanceToSqr(point) > 64*64) continue;
            ElementNetwork.send(p, event);
            if (kind != BLOOM) DamageNumbers.core(p, point, kind, getId());
        }
        if (kind != HYPERBLOOM) explode(level, point, kind);
    }

    private void explode(ServerLevel level, Vec3 point, ElementGauge.Reaction kind) {
        spent = true;
        discard();
        ReactionDamage.bloom(level, point, kind, source);
    }

    private Vec3 nextPosition;
    private int steps;

    @Override public void lerpTo(double x, double y, double z, float yaw, float pitch, int ticks, boolean teleport) {
        nextPosition = new Vec3(x,y,z);
        steps = 2;
    }

    @Override public void tick() {
        if (!(level() instanceof ServerLevel level)) {
            if (steps > 0) setPos(position().lerp(nextPosition, 1.0 / steps--));
            return;
        }
        long now = level.getGameTime();
        if (end() < 0) {
            var target = level.getEntity(targetId);
            if (target != null && target.isAlive() && distanceToSqr(target) < FIELD*FIELD)
                destination = target.getBoundingBox().getCenter();
            if (now >= -end()) {
                var event = new Bloom(getId(), BloomStage.IMPACT, destination, now, Vec3.ZERO, -1, 0);
                for (var p : level.players()) if (p.distanceToSqr(destination) <= 64*64) ElementNetwork.send(p, event);
                explode(level, destination, HYPERBLOOM);
            }
            return;
        }
        if (getY() < level.getMinBuildHeight() - 2) {
            discard();
            return;
        }
        if (now >= end()) {
            detonate(BLOOM, null);
            return;
        }
        if (onGround() && getDeltaMovement().lengthSqr() < .0001
                && !level.noCollision(getBoundingBox().move(0,-.02,0))) return;
        Vec3 motion = getDeltaMovement().add(0,-.045,0);
        setDeltaMovement(motion);
        move(MoverType.SELF, motion);
        setDeltaMovement(onGround() ? Vec3.ZERO : getDeltaMovement().multiply(.91,.98,.91));
    }

    @Override protected void addAdditionalSaveData(CompoundTag tag) {
        tag.putLong("End",end());
        tag.put("Origin", source.save());
        if (destination != null) {
            tag.putDouble("X", destination.x); tag.putDouble("Y", destination.y); tag.putDouble("Z", destination.z);
        }
    }

    @Override protected void readAdditionalSaveData(CompoundTag tag) {
        entityData.set(END,tag.getLong("End"));
        source = Origin.load(tag.getCompound("Origin"));
        if (end() < 0) destination = new Vec3(tag.getDouble("X"),tag.getDouble("Y"),tag.getDouble("Z"));
    }
}
